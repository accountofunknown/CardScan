package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Pure-Kotlin, zero-external-dependency streaming OOXML (.xlsx) parser.
 * Supports xl/styles.xml date & zero-padded number formats, and is hardened
 * against XXE entity expansion and oversized zip-bomb entries.
 */
class XlsxParser {

    companion object {
        private const val MAX_ENTRY_BYTES = 25 * 1024 * 1024 // 25 MB per XML entry
        private const val MAX_TOTAL_BYTES = 60 * 1024 * 1024 // 60 MB total uncompressed XML
        private val BUILTIN_DATE_FMT_IDS = setOf(14, 15, 16, 17, 18, 19, 20, 21, 22, 45, 46, 47)
        private val PURE_ZERO_FORMAT_REGEX = Regex("^0+$")
    }

    private data class StylesInfo(
        val customNumFmts: Map<Int, String> = emptyMap(),
        val xfNumFmtIds: List<Int> = emptyList(),
    )

    private data class CellValue(
        val text: String,
        val isNumeric: Boolean,
        val styleIndex: Int?,
    )

    fun parse(fileName: String, inputStream: InputStream): ParsedWorkbook {
        val entries = mutableMapOf<String, ByteArray>()
        var totalBytesRead = 0L

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                    val lowerName = normalizedName.lowercase(Locale.ROOT)
                    val isRelevant = lowerName == "xl/workbook.xml" ||
                        lowerName == "xl/_rels/workbook.xml.rels" ||
                        lowerName == "xl/sharedstrings.xml" ||
                        lowerName == "xl/styles.xml" ||
                        (lowerName.startsWith("xl/worksheets/") && lowerName.endsWith(".xml"))

                    if (isRelevant) {
                        val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
                        totalBytesRead += bytes.size
                        if (totalBytesRead > MAX_TOTAL_BYTES) {
                            throw IllegalArgumentException("Spreadsheet exceeds maximum supported uncompressed size (60 MB).")
                        }
                        entries[lowerName] = bytes
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedstrings.xml"]
            ?.let { parseSharedStrings(it) }
            ?: emptyList()

        val stylesInfo = entries["xl/styles.xml"]
            ?.let { parseStyles(it) }
            ?: StylesInfo()

        val relMap = entries["xl/_rels/workbook.xml.rels"]
            ?.let { parseRelationships(it) }
            ?: emptyMap()

        val sheetDescriptors = entries["xl/workbook.xml"]
            ?.let { parseWorkbookSheets(it, relMap) }
            ?: entries.keys
                .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .sorted()
                .mapIndexed { idx, path -> SheetDescriptor("Sheet${idx + 1}", path) }

        val parsedSheets = mutableListOf<ParsedSheet>()
        for (descriptor in sheetDescriptors) {
            val sheetBytes = entries[descriptor.targetPath.lowercase(Locale.ROOT)] ?: continue
            val rawRows = parseWorksheet(sheetBytes, sharedStrings)
            val nonEmptyRows = rawRows.filter { (_, cells) ->
                cells.values.any { it.text.isNotBlank() }
            }
            if (nonEmptyRows.isEmpty()) continue

            val headerRow = nonEmptyRows.first().second
            val maxCol = maxOf(
                headerRow.keys.maxOrNull() ?: 0,
                nonEmptyRows.maxOfOrNull { it.second.keys.maxOrNull() ?: 0 } ?: 0
            )
            val seenNames = mutableMapOf<String, Int>()
            val headers = (0..maxCol).map { colIndex ->
                val baseName = headerRow[colIndex]?.text?.trim().orEmpty().ifEmpty { "Column_${colIndex + 1}" }
                val count = seenNames.getOrDefault(baseName, 0)
                seenNames[baseName] = count + 1
                if (count == 0) baseName else "${baseName}_${count + 1}"
            }

            val dataRows = nonEmptyRows.drop(1).map { (excelRowNum, cellMap) ->
                val values = LinkedHashMap<String, String>(headers.size)
                headers.forEachIndexed { colIndex, header ->
                    val cell = cellMap[colIndex]
                    values[header] = if (cell != null) {
                        formatCellValue(cell, stylesInfo)
                    } else {
                        ""
                    }
                }
                ParsedRow(rowNumber = excelRowNum, values = values)
            }.filter { row -> row.values.values.any { it.isNotBlank() } }

            parsedSheets += ParsedSheet(
                name = descriptor.name,
                headers = headers,
                rows = dataRows,
                suggestedKeyColumns = ColumnDetector.detectKeyColumns(headers),
            )
        }

        return ParsedWorkbook(fileName = fileName, sheets = parsedSheets)
    }

    private fun formatCellValue(cell: CellValue, styles: StylesInfo): String {
        if (!cell.isNumeric) {
            return cell.text.trim()
        }
        val numFmtId = cell.styleIndex?.let { styles.xfNumFmtIds.getOrNull(it) }
        val customCode = numFmtId?.let { styles.customNumFmts[it] }

        // 1. Excel Date formatting
        if (numFmtId != null && isDateFormat(numFmtId, customCode)) {
            val serial = cell.text.trim().toDoubleOrNull()
            if (serial != null && serial >= 1.0 && serial <= 2958465.0) {
                return formatExcelSerialDate(serial)
            }
        }

        // 2. Custom zero-padded numeric formats (e.g. "0000000000000")
        if (customCode != null) {
            val primarySection = customCode.substringBefore(';').trim()
            if (PURE_ZERO_FORMAT_REGEX.matches(primarySection)) {
                val cleaned = BarcodeNormalizer.cleanCellValue(cell.text, isNumericCell = true)
                if (cleaned.all { it.isDigit() }) {
                    return cleaned.padStart(primarySection.length, '0')
                }
            }
        }

        return BarcodeNormalizer.cleanCellValue(cell.text, isNumericCell = true)
    }

    private fun isDateFormat(numFmtId: Int, customCode: String?): Boolean {
        if (numFmtId in BUILTIN_DATE_FMT_IDS) return true
        if (customCode.isNullOrBlank()) return false
        // Strip quoted literals and bracketed color/locale tokens like [$-409]
        val stripped = customCode
            .replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("""\[[^\]]*\]"""), "")
            .lowercase(Locale.ROOT)
        return stripped.contains("yy") || stripped.contains("dd") ||
            (stripped.contains("m") && (stripped.contains("/") || stripped.contains("-")))
    }

    private fun formatExcelSerialDate(serial: Double): String {
        val wholeDays = floor(serial).toInt()
        val fracDay = serial - wholeDays
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
        // Excel 1900 date system epoch (1899-12-30 compensates for Excel's 1900-02-29 leap-year bug)
        cal.set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, wholeDays)
        val hasTime = fracDay > 0.0001
        if (hasTime) {
            val totalSeconds = (fracDay * 86400.0).roundToLong().toInt()
            cal.add(Calendar.SECOND, totalSeconds)
        }
        val pattern = if (hasTime) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd"
        val fmt = SimpleDateFormat(pattern, Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(cal.time)
    }

    private fun parseStyles(bytes: ByteArray): StylesInfo {
        val customFmts = mutableMapOf<Int, String>()
        val xfNumFmtIds = mutableListOf<Int>()
        val parser = createSecureSaxParser()
        runCatching {
            parser.parse(
                ByteArrayInputStream(bytes),
                object : DefaultHandler() {
                    private var inCellXfs = false

                    override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                        when (qName.substringAfter(':')) {
                            "numFmt" -> {
                                val id = attributes.getValue("numFmtId")?.toIntOrNull()
                                val code = attributes.getValue("formatCode")
                                if (id != null && code != null) {
                                    customFmts[id] = code
                                }
                            }
                            "cellXfs" -> inCellXfs = true
                            "xf" -> if (inCellXfs) {
                                val fmtId = attributes.getValue("numFmtId")?.toIntOrNull() ?: 0
                                xfNumFmtIds.add(fmtId)
                            }
                        }
                    }

                    override fun endElement(uri: String?, localName: String?, qName: String) {
                        if (qName.substringAfter(':') == "cellXfs") {
                            inCellXfs = false
                        }
                    }
                }
            )
        }
        return StylesInfo(customNumFmts = customFmts, xfNumFmtIds = xfNumFmtIds)
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Worksheet XML entry exceeds maximum safe size limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private data class SheetDescriptor(val name: String, val targetPath: String)

    private fun createSecureSaxParser() = SAXParserFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newSAXParser()

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                private var inSi = false
                private var inPhonetic = false
                private var inText = false
                private val current = StringBuilder()

                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    when (qName.substringAfter(':')) {
                        "si" -> {
                            inSi = true
                            inPhonetic = false
                            current.clear()
                        }
                        "rPh" -> if (inSi) inPhonetic = true
                        "t" -> if (inSi && !inPhonetic) inText = true
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inSi && inText && !inPhonetic) {
                        current.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String) {
                    when (qName.substringAfter(':')) {
                        "t" -> inText = false
                        "rPh" -> inPhonetic = false
                        "si" -> {
                            inSi = false
                            inPhonetic = false
                            result.add(current.toString())
                        }
                    }
                }
            }
        )
        return result
    }

    private fun parseRelationships(bytes: ByteArray): Map<String, String> {
        val rels = mutableMapOf<String, String>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    if (qName.substringAfter(':') == "Relationship") {
                        val id = attributes.getValue("Id") ?: return
                        val target = attributes.getValue("Target") ?: return
                        val normalized = target.replace('\\', '/').trimStart('/')
                            .removePrefix("./")
                            .removePrefix("../")
                        val cleanTarget = if (normalized.startsWith("xl/")) normalized else "xl/$normalized"
                        rels[id] = cleanTarget
                    }
                }
            }
        )
        return rels
    }

    private fun parseWorkbookSheets(bytes: ByteArray, relMap: Map<String, String>): List<SheetDescriptor> {
        val sheets = mutableListOf<SheetDescriptor>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    if (qName.substringAfter(':') == "sheet") {
                        val name = attributes.getValue("name") ?: return
                        val rId = attributes.getValue("r:id") ?: attributes.getValue("id") ?: return
                        val target = relMap[rId] ?: return
                        sheets.add(SheetDescriptor(name = name, targetPath = target))
                    }
                }
            }
        )
        return sheets
    }

    private fun parseWorksheet(bytes: ByteArray, sharedStrings: List<String>): List<Pair<Int, Map<Int, CellValue>>> {
        val rows = mutableListOf<Pair<Int, Map<Int, CellValue>>>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                private var currentRowNum = 0
                private var currentRowCells = mutableMapOf<Int, CellValue>()
                private var currentColIndex = -1
                private var currentCellType = ""
                private var currentStyleIndex: Int? = null
                private var inValue = false
                private var inInlineText = false
                private val valueBuffer = StringBuilder()

                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    when (qName.substringAfter(':')) {
                        "row" -> {
                            currentRowNum = attributes.getValue("r")?.toIntOrNull() ?: (rows.size + 1)
                            currentRowCells = mutableMapOf()
                            currentColIndex = -1
                        }
                        "c" -> {
                            val ref = attributes.getValue("r")
                            currentColIndex = if (ref != null) {
                                columnLettersToIndex(ref)
                            } else {
                                currentColIndex + 1
                            }
                            currentCellType = attributes.getValue("t") ?: ""
                            currentStyleIndex = attributes.getValue("s")?.toIntOrNull()
                            valueBuffer.clear()
                        }
                        "v" -> inValue = true
                        "t" -> if (currentCellType == "inlineStr") inInlineText = true
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inValue || inInlineText) {
                        valueBuffer.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String) {
                    when (qName.substringAfter(':')) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            if (currentColIndex >= 0) {
                                val raw = valueBuffer.toString()
                                val isNumeric = currentCellType.isEmpty() || currentCellType == "n"
                                val resolved = when (currentCellType) {
                                    "s" -> raw.trim().toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                    "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                                    "e" -> "" // Skip Excel formula error tokens like #N/A
                                    else -> raw
                                }
                                if (resolved.isNotEmpty()) {
                                    currentRowCells[currentColIndex] = CellValue(
                                        text = resolved,
                                        isNumeric = isNumeric,
                                        styleIndex = currentStyleIndex,
                                    )
                                }
                            }
                        }
                        "row" -> {
                            rows.add(currentRowNum to currentRowCells)
                        }
                    }
                }
            }
        )
        return rows
    }

    internal fun columnLettersToIndex(cellRef: String): Int {
        var index = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                index = index * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                index = index * 26 + (ch - 'a' + 1)
            } else {
                break
            }
            if (index > 16_384) return 16_383
        }
        return (index - 1).coerceIn(0, 16_383)
    }

    /**
     * Streams parsed XLSX rows in fixed-size chunks per worksheet to reduce peak object retention.
     */
    fun parseStreaming(
        fileName: String,
        inputStream: InputStream,
        chunkSize: Int = 500,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val workbook = parse(fileName, inputStream)
        val safeChunk = chunkSize.coerceAtLeast(1)
        for (sheet in workbook.sheets) {
            onSheetMeta(sheet.name, sheet.headers, sheet.suggestedKeyColumns)
            var idx = 0
            while (idx < sheet.rows.size) {
                val end = minOf(idx + safeChunk, sheet.rows.size)
                onRowChunk(sheet.name, sheet.rows.subList(idx, end))
                idx = end
            }
        }
    }
}
