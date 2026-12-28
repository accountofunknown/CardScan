package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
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
 * Supports xl/styles.xml date (1900 & 1904 systems) and zero-padded number formats,
 * configurable header rows, true SAX chunked streaming with temp-file worksheet spooling,
 * and XXE/zip-bomb hardening.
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

    private data class SheetDescriptor(val name: String, val targetPath: String)

    private data class WorkbookMetadata(
        val sheets: List<SheetDescriptor>,
        val use1904DateSystem: Boolean,
    )

    private class PreviewStopException : SAXException("Preview row limit reached")

    fun parse(
        fileName: String,
        inputStream: InputStream,
        headerRowNumber: Int = 1,
    ): ParsedWorkbook {
        val sheets = mutableListOf<ParsedSheet>()
        val sheetHeaders = LinkedHashMap<String, List<String>>()
        val sheetKeys = LinkedHashMap<String, Set<String>>()
        val sheetRows = LinkedHashMap<String, MutableList<ParsedRow>>()

        parseStreaming(
            fileName = fileName,
            inputStream = inputStream,
            chunkSize = 500,
            headerRowNumber = headerRowNumber,
            onSheetMeta = { name, headers, suggestedKeys ->
                sheetHeaders[name] = headers
                sheetKeys[name] = suggestedKeys
                sheetRows[name] = mutableListOf()
            },
            onRowChunk = { name, chunk ->
                sheetRows[name]?.addAll(chunk)
            },
        )

        for ((name, headers) in sheetHeaders) {
            val keys = sheetKeys[name].orEmpty()
            val rows = sheetRows[name].orEmpty()
            var lossyCount = 0
            for (row in rows) {
                for (keyCol in keys) {
                    if (BarcodeNormalizer.isLossyScientificNotation(row.values[keyCol])) {
                        lossyCount++
                    }
                }
            }
            sheets += ParsedSheet(
                name = name,
                headers = headers,
                rows = rows,
                suggestedKeyColumns = keys,
                lossyScientificKeyCount = lossyCount,
            )
        }
        return ParsedWorkbook(fileName = fileName, sheets = sheets)
    }

    /**
     * Extracts up to [maxRows] non-empty rows from the first worksheet for header-row previewing.
     */
    fun previewFirstSheetRows(inputStream: InputStream, maxRows: Int = 8): List<List<String>> {
        val metaEntries = mutableMapOf<String, ByteArray>()
        val sheetTempFiles = mutableMapOf<String, File>()
        var totalBytesRead = 0L

        try {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        val lowerName = normalizedName.lowercase(Locale.ROOT)
                        val isMeta = lowerName == "xl/workbook.xml" ||
                            lowerName == "xl/_rels/workbook.xml.rels" ||
                            lowerName == "xl/sharedstrings.xml" ||
                            lowerName == "xl/styles.xml"
                        val isWorksheet = lowerName.startsWith("xl/worksheets/") && lowerName.endsWith(".xml")

                        if (isMeta) {
                            val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
                            totalBytesRead += bytes.size
                            if (totalBytesRead > MAX_TOTAL_BYTES) {
                                throw IllegalArgumentException("Spreadsheet exceeds maximum supported uncompressed size (60 MB).")
                            }
                            metaEntries[lowerName] = bytes
                        } else if (isWorksheet) {
                            val tempFile = File.createTempFile("cardscan_prev_", ".xml")
                            sheetTempFiles[lowerName] = tempFile
                            val written = spoolBoundedToFile(zis, tempFile, MAX_ENTRY_BYTES)
                            totalBytesRead += written
                            if (totalBytesRead > MAX_TOTAL_BYTES) {
                                throw IllegalArgumentException("Spreadsheet exceeds maximum supported uncompressed size (60 MB).")
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val sharedStrings = metaEntries["xl/sharedstrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
            val stylesInfo = metaEntries["xl/styles.xml"]?.let { parseStyles(it) } ?: StylesInfo()
            val relMap = metaEntries["xl/_rels/workbook.xml.rels"]?.let { parseRelationships(it) } ?: emptyMap()
            val workbookMeta = metaEntries["xl/workbook.xml"]?.let { parseWorkbookMetadata(it, relMap) }
                ?: WorkbookMetadata(
                    sheets = sheetTempFiles.keys.sorted().mapIndexed { idx, path ->
                        SheetDescriptor("Sheet${idx + 1}", path)
                    },
                    use1904DateSystem = false,
                )

            val firstSheet = workbookMeta.sheets.firstOrNull() ?: return emptyList()
            val sheetFile = sheetTempFiles[firstSheet.targetPath.lowercase(Locale.ROOT)] ?: return emptyList()
            return readPreviewRowsFromSheetFile(
                sheetFile = sheetFile,
                sharedStrings = sharedStrings,
                stylesInfo = stylesInfo,
                use1904DateSystem = workbookMeta.use1904DateSystem,
                maxRows = maxRows,
            )
        } finally {
            sheetTempFiles.values.forEach { runCatching { it.delete() } }
        }
    }

    /**
     * Truly streams parsed XLSX rows in fixed-size chunks directly from SAX row events.
     * Worksheet XML entries are spooled to temporary files so large sheets never occupy heap
     * simultaneously, and each worksheet is streamed in [chunkSize] batches before cleanup.
     */
    fun parseStreaming(
        fileName: String,
        inputStream: InputStream,
        chunkSize: Int = 500,
        headerRowNumber: Int = 1,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val safeChunk = chunkSize.coerceAtLeast(1)
        val safeHeaderNumber = headerRowNumber.coerceAtLeast(1)
        val metaEntries = mutableMapOf<String, ByteArray>()
        val sheetTempFiles = mutableMapOf<String, File>()
        var totalBytesRead = 0L

        try {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        val lowerName = normalizedName.lowercase(Locale.ROOT)
                        val isMeta = lowerName == "xl/workbook.xml" ||
                            lowerName == "xl/_rels/workbook.xml.rels" ||
                            lowerName == "xl/sharedstrings.xml" ||
                            lowerName == "xl/styles.xml"
                        val isWorksheet = lowerName.startsWith("xl/worksheets/") && lowerName.endsWith(".xml")

                        if (isMeta) {
                            val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
                            totalBytesRead += bytes.size
                            if (totalBytesRead > MAX_TOTAL_BYTES) {
                                throw IllegalArgumentException("Spreadsheet exceeds maximum supported uncompressed size (60 MB).")
                            }
                            metaEntries[lowerName] = bytes
                        } else if (isWorksheet) {
                            val tempFile = File.createTempFile("cardscan_sheet_", ".xml")
                            sheetTempFiles[lowerName] = tempFile
                            val written = spoolBoundedToFile(zis, tempFile, MAX_ENTRY_BYTES)
                            totalBytesRead += written
                            if (totalBytesRead > MAX_TOTAL_BYTES) {
                                throw IllegalArgumentException("Spreadsheet exceeds maximum supported uncompressed size (60 MB).")
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val sharedStrings = metaEntries["xl/sharedstrings.xml"]
                ?.let { parseSharedStrings(it) }
                ?: emptyList()

            val stylesInfo = metaEntries["xl/styles.xml"]
                ?.let { parseStyles(it) }
                ?: StylesInfo()

            val relMap = metaEntries["xl/_rels/workbook.xml.rels"]
                ?.let { parseRelationships(it) }
                ?: emptyMap()

            val workbookMeta = metaEntries["xl/workbook.xml"]
                ?.let { parseWorkbookMetadata(it, relMap) }
                ?: WorkbookMetadata(
                    sheets = sheetTempFiles.keys.sorted().mapIndexed { idx, path ->
                        SheetDescriptor("Sheet${idx + 1}", path)
                    },
                    use1904DateSystem = false,
                )

            for (descriptor in workbookMeta.sheets) {
                val sheetFile = sheetTempFiles[descriptor.targetPath.lowercase(Locale.ROOT)] ?: continue
                streamWorksheetFile(
                    sheetFile = sheetFile,
                    sheetName = descriptor.name,
                    sharedStrings = sharedStrings,
                    stylesInfo = stylesInfo,
                    use1904DateSystem = workbookMeta.use1904DateSystem,
                    chunkSize = safeChunk,
                    headerRowNumber = safeHeaderNumber,
                    onSheetMeta = onSheetMeta,
                    onRowChunk = onRowChunk,
                )
            }
        } finally {
            sheetTempFiles.values.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    private fun readPreviewRowsFromSheetFile(
        sheetFile: File,
        sharedStrings: List<String>,
        stylesInfo: StylesInfo,
        use1904DateSystem: Boolean,
        maxRows: Int,
    ): List<List<String>> {
        val result = mutableListOf<List<String>>()
        val parser = createSecureSaxParser()
        try {
            FileInputStream(sheetFile).buffered().use { fis ->
                parser.parse(
                    fis,
                    object : DefaultHandler() {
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
                                    currentRowCells = mutableMapOf()
                                    currentColIndex = -1
                                }
                                "c" -> {
                                    val ref = attributes.getValue("r")
                                    currentColIndex = if (ref != null) columnLettersToIndex(ref) else currentColIndex + 1
                                    currentCellType = attributes.getValue("t") ?: ""
                                    currentStyleIndex = attributes.getValue("s")?.toIntOrNull()
                                    valueBuffer.clear()
                                }
                                "v" -> inValue = true
                                "t" -> if (currentCellType == "inlineStr") inInlineText = true
                            }
                        }

                        override fun characters(ch: CharArray, start: Int, length: Int) {
                            if (inValue || inInlineText) valueBuffer.append(ch, start, length)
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
                                            "e" -> ""
                                            else -> raw
                                        }
                                        if (resolved.isNotEmpty()) {
                                            currentRowCells[currentColIndex] = CellValue(resolved, isNumeric, currentStyleIndex)
                                        }
                                    }
                                }
                                "row" -> {
                                    if (currentRowCells.values.none { it.text.isNotBlank() }) return
                                    val maxCol = (currentRowCells.keys.maxOrNull() ?: 0).coerceAtMost(24)
                                    val rowList = (0..maxCol).map { idx ->
                                        val cell = currentRowCells[idx]
                                        if (cell != null) formatCellValue(cell, stylesInfo, use1904DateSystem) else ""
                                    }
                                    result.add(rowList)
                                    if (result.size >= maxRows) {
                                        throw PreviewStopException()
                                    }
                                }
                            }
                        }
                    }
                )
            }
        } catch (_: PreviewStopException) {
            // Normal early termination once preview rows are collected
        }
        return result
    }

    private fun streamWorksheetFile(
        sheetFile: File,
        sheetName: String,
        sharedStrings: List<String>,
        stylesInfo: StylesInfo,
        use1904DateSystem: Boolean,
        chunkSize: Int,
        headerRowNumber: Int,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val parser = createSecureSaxParser()
        val chunkBuffer = ArrayList<ParsedRow>(chunkSize)
        var resolvedHeaders: List<String>? = null
        var nonEmptySeen = 0
        var rowCounter = 0

        FileInputStream(sheetFile).buffered().use { fis ->
            parser.parse(
                fis,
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
                                rowCounter++
                                currentRowNum = attributes.getValue("r")?.toIntOrNull() ?: rowCounter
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
                                if (currentRowCells.values.none { it.text.isNotBlank() }) return
                                nonEmptySeen++
                                if (nonEmptySeen < headerRowNumber) return

                                val headers = resolvedHeaders
                                if (headers == null) {
                                    val maxCol = currentRowCells.keys.maxOrNull() ?: 0
                                    val seenNames = mutableMapOf<String, Int>()
                                    val builtHeaders = (0..maxCol).map { colIndex ->
                                        val baseName = currentRowCells[colIndex]?.text?.trim().orEmpty()
                                            .ifEmpty { "Column_${colIndex + 1}" }
                                        val count = seenNames.getOrDefault(baseName, 0)
                                        seenNames[baseName] = count + 1
                                        if (count == 0) baseName else "${baseName}_${count + 1}"
                                    }
                                    resolvedHeaders = builtHeaders
                                    onSheetMeta(sheetName, builtHeaders, ColumnDetector.detectKeyColumns(builtHeaders))
                                } else {
                                    val values = LinkedHashMap<String, String>(headers.size)
                                    headers.forEachIndexed { colIndex, header ->
                                        val cell = currentRowCells[colIndex]
                                        values[header] = if (cell != null) {
                                            formatCellValue(cell, stylesInfo, use1904DateSystem)
                                        } else {
                                            ""
                                        }
                                    }
                                    if (values.values.any { it.isNotBlank() }) {
                                        chunkBuffer.add(ParsedRow(rowNumber = currentRowNum, values = values))
                                        if (chunkBuffer.size >= chunkSize) {
                                            onRowChunk(sheetName, chunkBuffer.toList())
                                            chunkBuffer.clear()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            )
        }

        if (chunkBuffer.isNotEmpty()) {
            onRowChunk(sheetName, chunkBuffer.toList())
            chunkBuffer.clear()
        }
    }

    private fun formatCellValue(cell: CellValue, styles: StylesInfo, use1904DateSystem: Boolean): String {
        if (!cell.isNumeric) {
            return cell.text.trim()
        }
        val numFmtId = cell.styleIndex?.let { styles.xfNumFmtIds.getOrNull(it) }
        val customCode = numFmtId?.let { styles.customNumFmts[it] }

        // 1. Excel Date formatting (supports both 1900 and 1904 workbook date systems)
        if (numFmtId != null && isDateFormat(numFmtId, customCode)) {
            val serial = cell.text.trim().toDoubleOrNull()
            val minSerial = if (use1904DateSystem) 0.0 else 1.0
            val maxSerial = if (use1904DateSystem) 2957003.0 else 2958465.0
            if (serial != null && serial >= minSerial && serial <= maxSerial) {
                return formatExcelSerialDate(serial, use1904DateSystem)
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
        val stripped = customCode
            .replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("""\[[^\]]*\]"""), "")
            .lowercase(Locale.ROOT)
        return stripped.contains("yy") || stripped.contains("dd") ||
            (stripped.contains("m") && (stripped.contains("/") || stripped.contains("-")))
    }

    private fun formatExcelSerialDate(serial: Double, use1904DateSystem: Boolean): String {
        val wholeDays = floor(serial).toInt()
        val fracDay = serial - wholeDays
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
        if (use1904DateSystem) {
            cal.set(1904, Calendar.JANUARY, 1, 0, 0, 0)
        } else {
            cal.set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
        }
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

    private fun spoolBoundedToFile(stream: InputStream, target: File, maxBytes: Int): Long {
        val buffer = ByteArray(8192)
        var total = 0L
        FileOutputStream(target).buffered().use { out ->
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Worksheet XML entry exceeds maximum safe size limit.")
                }
                out.write(buffer, 0, read)
            }
        }
        return total
    }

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

    private fun parseWorkbookMetadata(bytes: ByteArray, relMap: Map<String, String>): WorkbookMetadata {
        val sheets = mutableListOf<SheetDescriptor>()
        var use1904 = false
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    when (qName.substringAfter(':')) {
                        "workbookPr" -> {
                            val date1904 = attributes.getValue("date1904")?.trim()?.lowercase(Locale.ROOT)
                            if (date1904 == "1" || date1904 == "true") {
                                use1904 = true
                            }
                        }
                        "sheet" -> {
                            val name = attributes.getValue("name") ?: return
                            val rId = attributes.getValue("r:id") ?: attributes.getValue("id") ?: return
                            val target = relMap[rId] ?: return
                            sheets.add(SheetDescriptor(name = name, targetPath = target))
                        }
                    }
                }
            }
        )
        return WorkbookMetadata(sheets = sheets, use1904DateSystem = use1904)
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
}
