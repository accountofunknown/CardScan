package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * RFC-4180 compliant CSV and TSV parser with:
 * - Full-file UTF-8 validation + automatic Windows-1252 / ISO-8859-1 fallback (zero 64 KB blind spot)
 * - Auto-detection of semicolon (;) vs comma (,) CSV delimiters
 * - Verbatim preservation of display values (e.g. "12.00", "1.0")
 * - Streaming stray-quote recovery so an unmatched quote never swallows trailing rows
 * - Configurable 1-based header row index for sheets with title banners
 * - 25 MB safety guard
 */
class DelimitedParser {

    companion object {
        private const val MAX_FILE_BYTES = 25 * 1024 * 1024 // 25 MB limit
    }

    fun parse(
        fileName: String,
        inputStream: InputStream,
        delimiter: Char = ',',
        headerRowNumber: Int = 1,
    ): ParsedWorkbook {
        val rawBytes = readBoundedBytes(inputStream, MAX_FILE_BYTES)
        val rawText = decodeText(rawBytes).removePrefix("\uFEFF")

        val effectiveDelimiter = if (delimiter == ',') {
            detectDelimiter(rawText)
        } else {
            delimiter
        }

        val records = parseRecords(rawText, effectiveDelimiter)
            .filter { row -> row.any { it.isNotBlank() } }

        val safeHeaderIdx = (headerRowNumber - 1).coerceAtLeast(0)
        if (records.size <= safeHeaderIdx) {
            return ParsedWorkbook(fileName = fileName, sheets = emptyList())
        }

        val headers = buildUniqueHeaders(records[safeHeaderIdx])
        val suggestedKeys = ColumnDetector.detectKeyColumns(headers)
        var lossyScientificCount = 0

        val rows = records.drop(safeHeaderIdx + 1).mapIndexedNotNull { idx, cells ->
            val values = LinkedHashMap<String, String>(headers.size)
            headers.forEachIndexed { colIndex, header ->
                val trimmed = cells.getOrNull(colIndex)?.trim().orEmpty()
                values[header] = trimmed
                if (header in suggestedKeys && BarcodeNormalizer.isLossyScientificNotation(trimmed)) {
                    lossyScientificCount++
                }
            }
            if (values.values.any { it.isNotBlank() }) {
                ParsedRow(rowNumber = safeHeaderIdx + idx + 2, values = values)
            } else {
                null
            }
        }

        val sheetName = fileName.substringBeforeLast('.').ifBlank { "Sheet1" }
        val sheet = ParsedSheet(
            name = sheetName,
            headers = headers,
            rows = rows,
            suggestedKeyColumns = suggestedKeys,
            lossyScientificKeyCount = lossyScientificCount,
        )
        return ParsedWorkbook(fileName = fileName, sheets = listOf(sheet))
    }

    /**
     * Reads up to [maxRows] non-empty rows from the start of a CSV/TSV stream for
     * header-row auto-detection and previewing without loading the full file.
     */
    fun previewRows(
        inputStream: InputStream,
        delimiter: Char = ',',
        maxRows: Int = 8,
    ): List<List<String>> {
        val sample = readUpToBytes(inputStream, 64 * 1024)
        if (sample.isEmpty()) return emptyList()
        val text = decodeText(sample).removePrefix("\uFEFF")
        val effectiveDelimiter = if (delimiter == ',') detectDelimiter(text) else delimiter
        return parseRecords(text, effectiveDelimiter)
            .asSequence()
            .filter { row -> row.any { it.isNotBlank() } }
            .take(maxRows)
            .map { row -> row.map { it.trim() } }
            .toList()
    }

    /**
     * Streams CSV/TSV rows in fixed-size chunks with bounded heap usage:
     * - Spools bounded stream to a temp file (deleted in finally)
     * - Validates UTF-8 across the entire file in 16 KB chunks (falling back to Windows-1252 if any byte fails)
     * - Checks quote balance in O(1) RAM and automatically falls back to lenient line-by-line parsing
     *   if a stray unclosed quote appears, preventing silent row loss
     */
    fun parseStreaming(
        fileName: String,
        inputStream: InputStream,
        delimiter: Char = ',',
        chunkSize: Int = 500,
        headerRowNumber: Int = 1,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val safeChunk = chunkSize.coerceAtLeast(1)
        val safeHeaderNumber = headerRowNumber.coerceAtLeast(1)
        val tempFile = File.createTempFile("cardscan_csv_", ".tmp")
        try {
            val totalBytes = spoolBoundedToFile(inputStream, tempFile, MAX_FILE_BYTES)
            if (totalBytes == 0L) return

            val charset = detectFullFileCharset(tempFile)
            val firstLine = readFirstNonBlankLine(tempFile, charset)?.removePrefix("\uFEFF").orEmpty()
            val effectiveDelimiter = if (delimiter == ',') {
                detectDelimiter(firstLine)
            } else {
                delimiter
            }
            val useLenientFallback = hasUnclosedRfc4180Quote(tempFile, charset, effectiveDelimiter)

            val sheetName = fileName.substringBeforeLast('.').ifBlank { "Sheet1" }
            var nonEmptySeen = 0
            var headers: List<String>? = null
            var dataRowIndex = 0
            val chunkBuffer = ArrayList<ParsedRow>(safeChunk)

            val handleRecord: (List<String>) -> Unit = { rawCells ->
                if (rawCells.any { it.isNotBlank() }) {
                    nonEmptySeen++
                    val cleanedCells = if (nonEmptySeen == 1) {
                        rawCells.mapIndexed { idx, cell ->
                            if (idx == 0) cell.removePrefix("\uFEFF") else cell
                        }
                    } else {
                        rawCells
                    }

                    if (nonEmptySeen == safeHeaderNumber) {
                        val resolvedHeaders = buildUniqueHeaders(cleanedCells)
                        val suggestedKeys = ColumnDetector.detectKeyColumns(resolvedHeaders)
                        headers = resolvedHeaders
                        onSheetMeta(sheetName, resolvedHeaders, suggestedKeys)
                    } else if (nonEmptySeen > safeHeaderNumber) {
                        val currentHeaders = headers
                        if (currentHeaders != null) {
                            dataRowIndex++
                            val values = LinkedHashMap<String, String>(currentHeaders.size)
                            currentHeaders.forEachIndexed { colIndex, header ->
                                values[header] = cleanedCells.getOrNull(colIndex)?.trim().orEmpty()
                            }
                            if (values.values.any { it.isNotBlank() }) {
                                chunkBuffer.add(
                                    ParsedRow(
                                        rowNumber = safeHeaderNumber + dataRowIndex,
                                        values = values,
                                    )
                                )
                                if (chunkBuffer.size >= safeChunk) {
                                    onRowChunk(sheetName, chunkBuffer.toList())
                                    chunkBuffer.clear()
                                }
                            }
                        }
                    }
                }
            }

            BufferedReader(InputStreamReader(FileInputStream(tempFile), charset), 16 * 1024).use { reader ->
                if (useLenientFallback) {
                    var line = reader.readLine()
                    while (line != null) {
                        if (line.isNotEmpty()) {
                            handleRecord(parseSingleLineLenient(line, effectiveDelimiter))
                        }
                        line = reader.readLine()
                    }
                } else {
                    streamRfc4180Records(reader, effectiveDelimiter, handleRecord)
                }
            }

            if (chunkBuffer.isNotEmpty()) {
                onRowChunk(sheetName, chunkBuffer.toList())
                chunkBuffer.clear()
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun spoolBoundedToFile(stream: InputStream, target: File, maxBytes: Int): Long {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        FileOutputStream(target).buffered().use { out ->
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("File exceeds maximum supported size (25 MB).")
                }
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    /**
     * Streams the entire file in 16 KB chunks to verify strict UTF-8 validity without
     * loading the file into RAM. Falls back to Windows-1252 if any invalid UTF-8 sequence exists.
     */
    private fun detectFullFileCharset(file: File): Charset {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val inBuf = ByteBuffer.allocate(16 * 1024)
        val outBuf = CharBuffer.allocate(16 * 1024)
        val raw = ByteArray(16 * 1024)

        val isValidUtf8 = runCatching {
            FileInputStream(file).use { fis ->
                var valid = true
                var leftover = 0
                while (true) {
                    val read = fis.read(raw, leftover, raw.size - leftover)
                    val endOfInput = read == -1
                    val total = if (endOfInput) leftover else leftover + read
                    inBuf.clear()
                    inBuf.put(raw, 0, total)
                    inBuf.flip()

                    while (true) {
                        outBuf.clear()
                        val res = decoder.decode(inBuf, outBuf, endOfInput)
                        if (res.isError) {
                            valid = false
                            break
                        }
                        if (res.isUnderflow) break
                    }

                    if (!valid) break

                    if (endOfInput) {
                        outBuf.clear()
                        val flushRes = decoder.flush(outBuf)
                        valid = !flushRes.isError
                        break
                    }

                    leftover = inBuf.remaining()
                    if (leftover > 0) {
                        inBuf.get(raw, 0, leftover)
                    }
                }
                valid
            }
        }.getOrDefault(false)

        if (isValidUtf8) return StandardCharsets.UTF_8
        return runCatching { Charset.forName("windows-1252") }
            .getOrDefault(StandardCharsets.ISO_8859_1)
    }

    private fun readFirstNonBlankLine(file: File, charset: Charset): String? {
        BufferedReader(InputStreamReader(FileInputStream(file), charset), 8192).use { reader ->
            var line = reader.readLine()
            while (line != null) {
                if (line.isNotBlank()) return line
                line = reader.readLine()
            }
        }
        return null
    }

    /**
     * Checks in O(1) memory whether strict RFC-4180 parsing of [file] would end inside an unclosed quote.
     */
    private fun hasUnclosedRfc4180Quote(file: File, charset: Charset, delimiter: Char): Boolean {
        BufferedReader(InputStreamReader(FileInputStream(file), charset), 16 * 1024).use { reader ->
            var inQuotes = false
            var atFieldStart = true
            while (true) {
                val code = reader.read()
                if (code == -1) break
                val ch = code.toChar()
                if (inQuotes) {
                    if (ch == '"') {
                        reader.mark(1)
                        val next = reader.read()
                        if (next != '"'.code) {
                            if (next != -1) reader.reset()
                            inQuotes = false
                            atFieldStart = false
                        }
                    }
                } else {
                    when (ch) {
                        '"' -> if (atFieldStart) {
                            inQuotes = true
                            atFieldStart = false
                        }
                        delimiter, '\r', '\n' -> atFieldStart = true
                        else -> atFieldStart = false
                    }
                }
            }
            return inQuotes
        }
    }

    private fun buildUniqueHeaders(headerRow: List<String>): List<String> {
        val seen = mutableMapOf<String, Int>()
        return headerRow.mapIndexed { idx, raw ->
            val base = raw.trim().ifEmpty { "Column_${idx + 1}" }
            val count = seen.getOrDefault(base, 0)
            seen[base] = count + 1
            if (count == 0) base else "${base}_${count + 1}"
        }
    }

    private fun decodeText(bytes: ByteArray): String {
        val strictUtf8 = runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        }.getOrNull()
        if (strictUtf8 != null) return strictUtf8

        val fallbackCharset = runCatching { Charset.forName("windows-1252") }
            .getOrDefault(StandardCharsets.ISO_8859_1)
        return String(bytes, fallbackCharset)
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        var commas = 0
        var semicolons = 0
        var inQuotes = false
        for (ch in firstLine) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                !inQuotes && ch == ',' -> commas++
                !inQuotes && ch == ';' -> semicolons++
            }
        }
        return if (semicolons > 0 && commas == 0) ';' else ','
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
                throw IllegalArgumentException("File exceeds maximum supported size (25 MB).")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun readUpToBytes(stream: InputStream, limit: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        while (out.size() < limit) {
            val toRead = minOf(buffer.size, limit - out.size())
            val read = stream.read(buffer, 0, toRead)
            if (read == -1) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun streamRfc4180Records(
        reader: BufferedReader,
        delimiter: Char,
        onRecord: (List<String>) -> Unit,
    ) {
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var pendingCr = false

        while (true) {
            val code = reader.read()
            if (code == -1) break
            val ch = code.toChar()

            if (pendingCr) {
                pendingCr = false
                if (ch == '\n') continue
            }

            if (inQuotes) {
                if (ch == '"') {
                    reader.mark(1)
                    val next = reader.read()
                    if (next == '"'.code) {
                        currentField.append('"')
                    } else {
                        if (next != -1) reader.reset()
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (currentField.isEmpty()) inQuotes = true else currentField.append(ch)
                    delimiter -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        onRecord(currentRow)
                        currentRow = mutableListOf()
                        pendingCr = true
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        onRecord(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(ch)
                }
            }
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            onRecord(currentRow)
        }
    }

    private fun parseRecords(text: String, delimiter: Char): List<List<String>> {
        val (strictRows, endedInQuotes) = parseStrictRfc4180(text, delimiter)
        if (!endedInQuotes) return strictRows
        // Fallback: stray unclosed quote swallowed trailing rows — recover line-by-line
        return text.lineSequence()
            .filter { it.isNotEmpty() }
            .map { parseSingleLineLenient(it, delimiter) }
            .toList()
    }

    private fun parseStrictRfc4180(text: String, delimiter: Char): Pair<List<List<String>>, Boolean> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        currentField.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (currentField.isEmpty()) inQuotes = true else currentField.append(ch)
                    delimiter -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                        if (i + 1 < n && text[i + 1] == '\n') i++
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow)
        }
        return rows to inQuotes
    }

    private fun parseSingleLineLenient(line: String, delimiter: Char): List<String> {
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = line.length
        while (i < n) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && line[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append(ch)
                    delimiter -> {
                        row.add(field.toString())
                        field.clear()
                    }
                    '\r' -> Unit
                    else -> field.append(ch)
                }
            }
            i++
        }
        row.add(field.toString())
        return row
    }
}
