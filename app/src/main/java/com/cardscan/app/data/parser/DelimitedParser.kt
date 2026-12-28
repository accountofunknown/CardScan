package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * RFC-4180 compliant CSV and TSV parser with:
 * - UTF-8 decoding + automatic Windows-1252 / ISO-8859-1 fallback
 * - Auto-detection of semicolon (;) vs comma (,) CSV delimiters
 * - Verbatim preservation of display values (e.g. "12.00", "1.0")
 * - True streaming chunked parsing that never loads large files fully into heap
 * - 25 MB safety guard
 */
class DelimitedParser {

    companion object {
        private const val MAX_FILE_BYTES = 25 * 1024 * 1024 // 25 MB limit
        private const val PROBE_BYTES = 64 * 1024 // 64 KB probe for charset & delimiter detection
    }

    fun parse(
        fileName: String,
        inputStream: InputStream,
        delimiter: Char = ',',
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

        if (records.isEmpty()) {
            return ParsedWorkbook(fileName = fileName, sheets = emptyList())
        }

        val headers = buildUniqueHeaders(records.first())
        val suggestedKeys = ColumnDetector.detectKeyColumns(headers)
        var lossyScientificCount = 0

        val rows = records.drop(1).mapIndexedNotNull { idx, cells ->
            val values = LinkedHashMap<String, String>(headers.size)
            headers.forEachIndexed { colIndex, header ->
                val trimmed = cells.getOrNull(colIndex)?.trim().orEmpty()
                values[header] = trimmed
                if (header in suggestedKeys && BarcodeNormalizer.isLossyScientificNotation(trimmed)) {
                    lossyScientificCount++
                }
            }
            if (values.values.any { it.isNotBlank() }) {
                ParsedRow(rowNumber = idx + 2, values = values)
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
     * Truly streams CSV/TSV rows in fixed-size chunks directly from [inputStream]
     * without loading the entire file or full row list into memory.
     */
    fun parseStreaming(
        fileName: String,
        inputStream: InputStream,
        delimiter: Char = ',',
        chunkSize: Int = 500,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val safeChunk = chunkSize.coerceAtLeast(1)
        val bounded = BoundedInputStream(inputStream, MAX_FILE_BYTES)

        // Read a small probe window to detect charset (UTF-8 vs Windows-1252) and delimiter
        val probeBuffer = ByteArrayOutputStream()
        val tmp = ByteArray(8192)
        while (probeBuffer.size() < PROBE_BYTES) {
            val toRead = minOf(tmp.size, PROBE_BYTES - probeBuffer.size())
            val read = bounded.read(tmp, 0, toRead)
            if (read == -1) break
            probeBuffer.write(tmp, 0, read)
        }
        val probeBytes = probeBuffer.toByteArray()
        if (probeBytes.isEmpty()) return

        val charset = detectCharset(probeBytes)
        val probeText = String(probeBytes, charset).removePrefix("\uFEFF")
        val effectiveDelimiter = if (delimiter == ',') {
            detectDelimiter(probeText)
        } else {
            delimiter
        }

        val combinedStream = SequenceInputStream(ByteArrayInputStream(probeBytes), bounded)
        val reader = BufferedReader(InputStreamReader(combinedStream, charset), 16 * 1024)
        val sheetName = fileName.substringBeforeLast('.').ifBlank { "Sheet1" }

        var headers: List<String>? = null
        var dataRowIndex = 0
        val chunkBuffer = ArrayList<ParsedRow>(safeChunk)

        streamRfc4180Records(reader, effectiveDelimiter) { rawCells ->
            if (rawCells.none { it.isNotBlank() }) return@streamRfc4180Records

            val currentHeaders = headers
            if (currentHeaders == null) {
                val cleanedFirst = rawCells.mapIndexed { idx, cell ->
                    if (idx == 0) cell.removePrefix("\uFEFF") else cell
                }
                val resolvedHeaders = buildUniqueHeaders(cleanedFirst)
                val suggestedKeys = ColumnDetector.detectKeyColumns(resolvedHeaders)
                headers = resolvedHeaders
                onSheetMeta(sheetName, resolvedHeaders, suggestedKeys)
            } else {
                dataRowIndex++
                val values = LinkedHashMap<String, String>(currentHeaders.size)
                currentHeaders.forEachIndexed { colIndex, header ->
                    values[header] = rawCells.getOrNull(colIndex)?.trim().orEmpty()
                }
                if (values.values.any { it.isNotBlank() }) {
                    chunkBuffer.add(ParsedRow(rowNumber = dataRowIndex + 1, values = values))
                    if (chunkBuffer.size >= safeChunk) {
                        onRowChunk(sheetName, chunkBuffer.toList())
                        chunkBuffer.clear()
                    }
                }
            }
        }

        if (chunkBuffer.isNotEmpty()) {
            onRowChunk(sheetName, chunkBuffer.toList())
            chunkBuffer.clear()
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

    private fun detectCharset(sampleBytes: ByteArray): Charset {
        // Trim up to 3 trailing bytes in case the probe window split a multi-byte UTF-8 sequence
        var end = sampleBytes.size
        var trimmed = 0
        while (end > 0 && trimmed < 3 && (sampleBytes[end - 1].toInt() and 0xC0) == 0x80) {
            end--
            trimmed++
        }
        if (end > 0 && (sampleBytes[end - 1].toInt() and 0x80) != 0 && trimmed < 3) {
            end--
        }
        val sliceLen = if (end > 0) end else sampleBytes.size
        val isValidUtf8 = runCatching {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(sampleBytes, 0, sliceLen))
            true
        }.getOrDefault(false)
        if (isValidUtf8) return StandardCharsets.UTF_8

        return runCatching { Charset.forName("windows-1252") }
            .getOrDefault(StandardCharsets.ISO_8859_1)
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

    private class BoundedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Int,
    ) : InputStream() {
        private var totalRead = 0

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) {
                totalRead++
                if (totalRead > maxBytes) {
                    throw IllegalArgumentException("File exceeds maximum supported size (25 MB).")
                }
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) {
                totalRead += count
                if (totalRead > maxBytes) {
                    throw IllegalArgumentException("File exceeds maximum supported size (25 MB).")
                }
            }
            return count
        }

        override fun close() {
            delegate.close()
        }
    }
}
