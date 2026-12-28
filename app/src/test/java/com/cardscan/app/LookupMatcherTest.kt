package com.cardscan.app

import com.cardscan.app.data.parser.FilenameCollisionResolver
import com.cardscan.app.data.parser.HeaderRowDetector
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

        val for123 = LookupMatcher.prioritizeExactMatches(
            exactCanonicalKey = "123",
            candidates = listOf(paddedRow, strippedRow),
            keyColumnsBySheet = keyCols,
            sheetOrder = order,
        )
        assertEquals(1, for123.size)
        assertEquals("Exact 123 Item", for123.first().values["Item"])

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

    @Test
    fun detectsTitleBannerAboveRealHeaderRow() {
        val withBanner = listOf(
            listOf("Q4 Warehouse Stock Report"),
            listOf("Barcode", "Item_Name", "Bin_Location", "Qty"),
            listOf("8901234567890", "Crate 48L", "A-01", "12"),
        )
        assertEquals(2, HeaderRowDetector.suggestHeaderRow(withBanner))

        val normalTable = listOf(
            listOf("Barcode", "Item_Name", "Qty"),
            listOf("8901234567890", "Crate 48L", "12"),
        )
        assertEquals(1, HeaderRowDetector.suggestHeaderRow(normalTable))
    }

    @Test
    fun generatesUniqueFilenameWhenKeepingBothOnCollision() {
        assertEquals(
            "inventory.xlsx",
            FilenameCollisionResolver.uniqueFileName("inventory.xlsx", emptySet()),
        )
        assertEquals(
            "inventory (2).xlsx",
            FilenameCollisionResolver.uniqueFileName("inventory.xlsx", setOf("inventory.xlsx")),
        )
        assertEquals(
            "inventory (3).xlsx",
            FilenameCollisionResolver.uniqueFileName(
                "inventory.xlsx",
                setOf("inventory.xlsx", "inventory (2).xlsx"),
            ),
        )
    }
}
