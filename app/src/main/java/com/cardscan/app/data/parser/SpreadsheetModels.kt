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
    val totalRows: Int,
    val sheetCount: Int,
    val lossyScientificKeyCount: Int = 0,
)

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
