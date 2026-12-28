package com.cardscan.app.data.parser

import java.util.Locale

data class ParsedSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<ParsedRow>,
    val suggestedKeyColumns: Set<String>,
    val lossyScientificKeyCount: Int = 0,
)

data class ParsedRow(
    val rowNumber: Int,
    val values: Map<String, String>,
)

data class ParsedWorkbook(
    val fileName: String,
    val sheets: List<ParsedSheet>,
) {
    val totalLossyScientificKeys: Int
        get() = sheets.sumOf { it.lossyScientificKeyCount }
}

data class ImportResult(
    val workbookId: Long,
    val fileName: String,
    val totalRows: Int,
    val sheetCount: Int,
    val lossyScientificKeyCount: Int = 0,
)

enum class ImportConflictStrategy {
    REPLACE_EXISTING,
    KEEP_BOTH,
}

object ColumnDetector {
    private val keyTokens = setOf(
        "barcode", "qr", "qrcode", "ean", "ean13", "ean8", "upc", "upca",
        "sku", "code", "gtin", "isbn", "asin", "pallet", "article", "serial"
    )
    private val tokenSplitRegex = Regex("[^a-z0-9]+")
    private val camelSplitRegex = Regex("([a-z])([A-Z])")

    fun detectKeyColumns(headers: List<String>): Set<String> {
        val detected = headers.filter { header ->
            val spaced = camelSplitRegex.replace(header, "$1 $2").lowercase(Locale.ROOT)
            val tokens = spaced.split(tokenSplitRegex).filter { it.isNotEmpty() }
            tokens.any { it in keyTokens }
        }.toSet()
        return if (detected.isNotEmpty()) detected else headers.take(1).toSet()
    }
}

/**
 * Detects whether a spreadsheet starts with one or more single-cell title/banner rows
 * above the real table header row, returning a 1-based suggested header row index.
 */
object HeaderRowDetector {
    fun suggestHeaderRow(previewRows: List<List<String>>): Int {
        if (previewRows.size <= 1) return 1
        val maxCols = previewRows.maxOf { row -> row.count { it.isNotBlank() } }
        if (maxCols <= 1) return 1

        val firstNonBlank = previewRows.first().count { it.isNotBlank() }
        // If row 1 already has multiple populated columns (at least half the table width), treat it as headers
        if (firstNonBlank >= 2 && firstNonBlank * 2 >= maxCols) {
            return 1
        }

        // Otherwise look for the first row with multiple columns that resembles a header row
        for (idx in 1 until minOf(previewRows.size, 8)) {
            val nonBlank = previewRows[idx].count { it.isNotBlank() }
            if (nonBlank >= 2 && nonBlank * 2 >= maxCols) {
                return idx + 1
            }
        }
        return 1
    }
}

/**
 * Generates a unique workbook filename when the user chooses "Keep both" on a filename collision.
 */
object FilenameCollisionResolver {
    fun uniqueFileName(desiredName: String, existingNames: Set<String>): String {
        if (desiredName !in existingNames) return desiredName
        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 2
        while (true) {
            val candidate = "$base ($counter)$ext"
            if (candidate !in existingNames) return candidate
            counter++
        }
    }
}
