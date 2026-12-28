package com.cardscan.app

import com.cardscan.app.domain.BarcodeNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BarcodeNormalizerTest {

    @Test
    fun cleansTrailingDotZeroFromExcelNumbers() {
        assertEquals("8901425004812", BarcodeNormalizer.cleanCellValue("8901425004812.0"))
        assertEquals("12345", BarcodeNormalizer.cleanCellValue(" 12345.00 "))
    }

    @Test
    fun expandsScientificNotationBarcodes() {
        assertEquals("8901425004812", BarcodeNormalizer.cleanCellValue("8.901425004812E12"))
    }

    @Test
    fun detectsLossyScientificBarcodesAndRefusesFakeZeroExpansion() {
        assertTrue(BarcodeNormalizer.isLossyScientificNotation("8.90143E+12"))
        assertTrue(BarcodeNormalizer.isLossyScientificNotation("1.2345E11"))
        assertFalse(BarcodeNormalizer.isLossyScientificNotation("8.901425004812E12"))
        assertFalse(BarcodeNormalizer.isLossyScientificNotation("12E4"))

        // Lossy value must NOT expand to fabricated trailing zeros like 8901430000000
        assertEquals("8.90143E+12", BarcodeNormalizer.cleanCellValue("8.90143E+12"))
        assertEquals(emptyList<String>(), BarcodeNormalizer.lookupCandidates("8.90143E+12"))

        // Lossless value still expands and produces a valid lookup candidate
        assertEquals(listOf("8901425004812"), BarcodeNormalizer.lookupCandidates("8.901425004812E12"))
    }

    @Test
    fun ignoresExtremeScientificExponentsWithoutCrashing() {
        assertEquals("1E9999999", BarcodeNormalizer.cleanCellValue("1E9999999"))
    }

    @Test
    fun generatesLeadingZeroFallbackCandidates() {
        val candidates = BarcodeNormalizer.lookupCandidates("001234567890")
        assertEquals(listOf("001234567890", "1234567890"), candidates)
    }

    @Test
    fun canonicalKeyIsLocaleIndependentUnderTurkishLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("ITEM-001", BarcodeNormalizer.canonicalKey("item-001"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun preservesAlphanumericLotCodesLike12E4() {
        assertEquals("12E4", BarcodeNormalizer.cleanCellValue("12E4"))
        assertEquals("100E2", BarcodeNormalizer.cleanCellValue("100E2"))
        assertEquals("12E4", BarcodeNormalizer.canonicalKey("12e4"))
    }
}
