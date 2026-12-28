package com.cardscan.app

import com.cardscan.app.domain.LookupMatcher
import com.cardscan.app.domain.MatchedRow
import com.cardscan.app.domain.ReimportConfigResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookupMatcherTest {

    @Test
    fun exactMatchBeatsLeadingZeroFallbackRegardlessOfRowOrder() {
        val paddedRow = MatchedRow(
            rowId = 1L,
            workbookId = 1L,
            sheetName = "Stock",
            rowNumber = 2,
            values = mapOf("Barcode" to "00123", "Item" to "Zero Padded Item"),
        )
        val strippedRow = MatchedRow(
            rowId = 2L,
            workbookId = 1L,
            sheetName = "Stock",
            rowNumber = 3,
            values = mapOf("Barcode" to "123", "Item" to "Exact 123 Item"),
        )
        val keyCols = mapOf("Stock" to setOf("Barcode"))
        val order = mapOf("Stock" to 0)

        // Scanning "123" must return Exact 123 Item first even though "00123" is on an earlier row
        val for123 = LookupMatcher.prioritizeExactMatches(
            exactCanonicalKey = "123",
            candidates = listOf(paddedRow, strippedRow),
            keyColumnsBySheet = keyCols,
            sheetOrder = order,
        )
        assertEquals(1, for123.size)
        assertEquals("Exact 123 Item", for123.first().values["Item"])

        // Scanning "00123" must return Zero Padded Item first
        val for00123 = LookupMatcher.prioritizeExactMatches(
            exactCanonicalKey = "00123",
            candidates = listOf(strippedRow, paddedRow),
            keyColumnsBySheet = keyCols,
            sheetOrder = order,
        )
        assertEquals(1, for00123.size)
        assertEquals("Zero Padded Item", for00123.first().values["Item"])
    }

    @Test
    fun fallsBackToLeadingZeroMatchWhenNoExactMatchExists() {
        val strippedRow = MatchedRow(
            rowId = 2L,
            workbookId = 1L,
            sheetName = "Stock",
            rowNumber = 3,
            values = mapOf("Barcode" to "123", "Item" to "Stripped Fallback"),
        )
        val result = LookupMatcher.prioritizeExactMatches(
            exactCanonicalKey = "00123",
            candidates = listOf(strippedRow),
            keyColumnsBySheet = mapOf("Stock" to setOf("Barcode")),
            sheetOrder = mapOf("Stock" to 0),
        )
        assertEquals(1, result.size)
        assertEquals("Stripped Fallback", result.first().values["Item"])
    }

    @Test
    fun preservesUserKeyColumnsAndActiveFlagOnSameFilenameReimport() {
        val resolved = ReimportConfigResolver.resolve(
            previousKeyColumns = setOf("Custom_ID", "Removed_Col"),
            previousIsActive = false,
            newHeaders = listOf("Barcode", "Custom_ID", "Item_Name"),
            suggestedKeyColumns = setOf("Barcode"),
        )
        assertEquals(setOf("Custom_ID"), resolved.keyColumns)
        assertFalse(resolved.isActive)
    }

    @Test
    fun fallsBackToSuggestedKeysWhenAllPriorKeyColumnsWereRemoved() {
        val resolved = ReimportConfigResolver.resolve(
            previousKeyColumns = setOf("Old_Code"),
            previousIsActive = true,
            newHeaders = listOf("Barcode_EAN", "Item_Name"),
            suggestedKeyColumns = setOf("Barcode_EAN"),
        )
        assertEquals(setOf("Barcode_EAN"), resolved.keyColumns)
        assertTrue(resolved.isActive)
    }
}
