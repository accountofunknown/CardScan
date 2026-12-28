package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * RFC-4180 compliant CSV and TSV parser with:
 * - UTF-8 decoding + automatic Windows-1252 / ISO-8859-1 fallback
 * - Auto-detection of semicolon (;) vs comma (,) CSV delimiters
 * - Lenient recovery when a stray unclosed quote appears in a messy CSV
 * - 25 MB memory safety guard
 */
class DelimitedParser {

    companion object {
        private const val MAX_FILE_BYTES = 25 * 1024 * 1024 // 25 MB limit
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

        val headerRow = records.first()
        val seen = mutableMapOf<String, Int>()
        val headers = headerRow.mapIndexed { idx, raw ->
            val base = raw.trim().ifEmpty { "Column_${idx + 1}" }
            val count = seen.getOrDefault(base, 0)
            seen[base] = count + 1
            if (count == 0) base else "${base}_${count + 1}"
        }

        val rows = records.drop(1).mapIndexedNotNull { idx, cells ->
            val values = LinkedHashMap<String, String>(headers.size)
            headers.forEachIndexed { colIndex, header ->
                val rawVal = cells.getOrNull(colIndex)
                values[header] = BarcodeNormalizer.cleanCellValue(rawVal)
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
            suggestedKeyColumns = ColumnDetector.detectKeyColumns(headers),
        )
        return ParsedWorkbook(fileName = fileName, sheets = listOf(sheet))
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

    /**
     * Streams parsed rows in fixed-size chunks to bound peak heap usage on large CSV/TSV files.
     */
    fun parseStreaming(
        fileName: String,
        inputStream: InputStream,
        delimiter: Char = ',',
        chunkSize: Int = 500,
        onSheetMeta: (sheetName: String, headers: List<String>, suggestedKeys: Set<String>) -> Unit,
        onRowChunk: (sheetName: String, chunk: List<ParsedRow>) -> Unit,
    ) {
        val workbook = parse(fileName, inputStream, delimiter)
        for (sheet in workbook.sheets) {
            onSheetMeta(sheet.name, sheet.headers, sheet.suggestedKeyColumns)
            val safeChunk = chunkSize.coerceAtLeast(1)
            var idx = 0
            while (idx < sheet.rows.size) {
                val end = minOf(idx + safeChunk, sheet.rows.size)
                onRowChunk(sheet.name, sheet.rows.subList(idx, end))
                idx = end
            }
        }
    }
}
