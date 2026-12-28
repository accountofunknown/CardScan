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

    // Excel CSV scientific notation with exponent >= 7 (captures fractional digits and exponent)
    private val excelScientificPartsRegex = Regex("""^[+-]?\d+(?:\.(\d+))?[eE]\+?(\d+)$""")

    private val trailingZeroDecimalRegex = Regex("""^(\d+)\.0+$""")

    /**
     * Returns true when [raw] looks like an Excel-truncated scientific-notation barcode
     * (e.g. "8.90143E+12") whose exponent exceeds its fractional digit count, meaning
     * trailing digits were lost during CSV export and expanding it would fabricate zeros.
     *
     * Lossless scientific values such as "8.901425004812E12" (12 fractional digits, exp 12)
     * return false because all digits are intact.
     */
    fun isLossyScientificNotation(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val trimmed = raw.trim()
        val match = excelScientificPartsRegex.matchEntire(trimmed) ?: return false
        val fracDigits = match.groupValues[1].length
        val exp = match.groupValues[2].toIntOrNull() ?: return false
        return exp >= 7 && fracDigits < exp
    }

    /**
     * Cleans raw cell values for numeric Excel cells or barcode key normalization:
     * - Trims leading/trailing whitespace
     * - Expands lossless Excel scientific notation (without fabricating digits for lossy CSV exports
     *   and without corrupting alphanumeric lot/SKU codes like "12E4")
     * - Strips redundant ".0" suffix on integer-like numeric values
     */
    fun cleanCellValue(raw: String?, isNumericCell: Boolean = false): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()

        val shouldExpandScientific = if (isNumericCell) {
            numericScientificRegex.matches(trimmed) && !isLossyScientificNotation(trimmed)
        } else {
            val match = excelScientificPartsRegex.matchEntire(trimmed)
            val exp = match?.groupValues?.getOrNull(2)?.toIntOrNull()
            val fracDigits = match?.groupValues?.getOrNull(1)?.length ?: 0
            exp != null && exp >= 7 && fracDigits >= exp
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
     *
     * Returns an empty list for lossy scientific-notation strings so truncated values
     * (e.g. "8.90143E+12") never fabricate phantom matches.
     */
    fun lookupCandidates(raw: String?): List<String> {
        if (isLossyScientificNotation(raw)) return emptyList()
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
