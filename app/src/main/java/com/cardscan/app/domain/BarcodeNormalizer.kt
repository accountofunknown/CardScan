package com.cardscan.app.domain

import java.math.BigDecimal
import java.util.Locale

/**
 * Normalizes barcode and QR code values coming from Excel cells, CSV files,
 * camera scans, or Bluetooth/USB handheld scanners.
 */
object BarcodeNormalizer {

    // Full scientific notation (safe for typed Excel numeric cells)
    private val numericScientificRegex = Regex("""^[+-]?\d+(\.\d+)?[eE][+-]?\d+$""")
    // Strict Excel CSV scientific notation (requires decimal point & exponent >= 7 so codes like 12E4 stay untouched)
    private val excelCsvScientificRegex = Regex("""^[+-]?\d+\.\d+[eE]\+?(\d+)$""")
    private val trailingZeroDecimalRegex = Regex("""^(\d+)\.0+$""")

    /**
     * Cleans raw cell values from spreadsheets:
     * - Trims leading/trailing whitespace
     * - Expands Excel scientific notation on numeric cells (or long decimal exponents like 8.901425004812E12)
     *   without corrupting alphanumeric lot/SKU codes like "12E4"
     * - Strips redundant ".0" suffix on integer-like numeric cells
     */
    fun cleanCellValue(raw: String?, isNumericCell: Boolean = false): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()

        val shouldExpandScientific = if (isNumericCell) {
            numericScientificRegex.matches(trimmed)
        } else {
            val match = excelCsvScientificRegex.matchEntire(trimmed)
            val exp = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            exp != null && exp >= 7
        }

        if (shouldExpandScientific) {
            return runCatching {
                val bd = BigDecimal(trimmed)
                if (bd.scale() in -30..30 && bd.precision() <= 40) {
                    bd.stripTrailingZeros().toPlainString()
                } else {
                    trimmed
                }
            }.getOrDefault(trimmed)
        }

        val decimalMatch = trailingZeroDecimalRegex.matchEntire(trimmed)
        if (decimalMatch != null) {
            return decimalMatch.groupValues[1]
        }
        return trimmed
    }

    /**
     * Produces the canonical lookup key (uppercase, trimmed, cleaned, locale-independent).
     */
    fun canonicalKey(raw: String?): String = cleanCellValue(raw).uppercase(Locale.ROOT)

    /**
     * Produces candidate lookup keys for matching barcodes where leading zeros
     * may have been dropped by Excel (e.g., UPC-A / EAN-13).
     */
    fun lookupCandidates(raw: String?): List<String> {
        val primary = canonicalKey(raw)
        if (primary.isEmpty()) return emptyList()
        val stripped = primary.trimStart('0')
        return if (stripped.isNotEmpty() && stripped != primary && stripped.all { it.isDigit() }) {
            listOf(primary, stripped)
        } else {
            listOf(primary)
        }
    }
}
