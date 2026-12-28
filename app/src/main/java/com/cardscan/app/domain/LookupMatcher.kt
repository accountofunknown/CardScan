package com.cardscan.app.domain

/**
 * Prioritizes exact canonical barcode matches over leading-zero fallback matches
 * so rows matching the exact scanned key always win regardless of sheet or row order.
 */
object LookupMatcher {

    fun prioritizeExactMatches(
        exactCanonicalKey: String,
        candidates: List<MatchedRow>,
        keyColumnsBySheet: Map<String, Set<String>>,
        sheetOrder: Map<String, Int>,
    ): List<MatchedRow> {
        if (candidates.isEmpty()) return emptyList()
        val comparator = compareBy<MatchedRow>(
            { sheetOrder[it.sheetName] ?: Int.MAX_VALUE },
            { it.rowNumber },
        )
        val exactMatches = candidates.filter { row ->
            val keyCols = keyColumnsBySheet[row.sheetName].orEmpty()
            keyCols.any { col ->
                BarcodeNormalizer.canonicalKey(row.values[col]) == exactCanonicalKey
            }
        }
        return if (exactMatches.isNotEmpty()) {
            exactMatches.sortedWith(comparator)
        } else {
            candidates.sortedWith(comparator)
        }
    }
}

data class SheetReimportConfig(
    val keyColumns: Set<String>,
    val isActive: Boolean,
)

/**
 * Preserves user-selected key columns (intersected with updated headers) and active-sheet
 * toggles when re-importing an updated version of the same workbook filename.
 */
object ReimportConfigResolver {

    fun resolve(
        previousKeyColumns: Set<String>?,
        previousIsActive: Boolean?,
        newHeaders: List<String>,
        suggestedKeyColumns: Set<String>,
    ): SheetReimportConfig {
        val headerSet = newHeaders.toSet()
        val preservedKeys = previousKeyColumns
            ?.filterTo(LinkedHashSet()) { it in headerSet }
            .orEmpty()
        return SheetReimportConfig(
            keyColumns = preservedKeys.ifEmpty { suggestedKeyColumns },
            isActive = previousIsActive ?: true,
        )
    }
}
