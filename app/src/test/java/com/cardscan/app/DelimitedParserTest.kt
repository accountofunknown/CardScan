package com.cardscan.app

import com.cardscan.app.data.parser.ColumnDetector
import com.cardscan.app.data.parser.DelimitedParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class DelimitedParserTest {

    private val parser = DelimitedParser()

    @Test
    fun parsesQuotedCsvWithBomAndCommas() {
        val csv = "\uFEFFBarcode,Item Name,Notes\r\n" +
            "\"0012345\",\"Widget, Deluxe\",\"Line 1\nLine 2\"\r\n"
        val wb = parser.parse("inventory.csv", ByteArrayInputStream(csv.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(1, wb.sheets.size)
        val sheet = wb.sheets.first()
        assertEquals(1, sheet.rows.size)
        assertEquals("0012345", sheet.rows.first().values["Barcode"])
        assertEquals("Widget, Deluxe", sheet.rows.first().values["Item Name"])
    }

    @Test
    fun autoDetectsSemicolonDelimitedCsv() {
        val csv = "Barcode;Product_Name;Price\n8901234567890;Espresso Beans;14.50\n"
        val wb = parser.parse("eu_stock.csv", ByteArrayInputStream(csv.toByteArray(StandardCharsets.UTF_8)))
        val sheet = wb.sheets.first()
        assertEquals(listOf("Barcode", "Product_Name", "Price"), sheet.headers)
        assertEquals("Espresso Beans", sheet.rows.first().values["Product_Name"])
    }

    @Test
    fun decodesWindows1252AccentCharactersCleanly() {
        val csv = "Barcode,Name\n1001,Café Latte\n"
        val bytes = csv.toByteArray(Charset.forName("windows-1252"))
        val wb = parser.parse("latin.csv", ByteArrayInputStream(bytes))
        assertEquals("Café Latte", wb.sheets.first().rows.first().values["Name"])
    }

    @Test
    fun recoversAllRowsWhenStrayQuoteAppears() {
        val csv = "Barcode,Name\nA1,\"Broken quote\nA2,Second Item\nA3,Third Item\n"
        val wb = parser.parse("messy.csv", ByteArrayInputStream(csv.toByteArray(StandardCharsets.UTF_8)))
        assertEquals(3, wb.sheets.first().rows.size)
        assertEquals("Third Item", wb.sheets.first().rows[2].values["Name"])
    }

    @Test
    fun columnDetectorIgnoresSubstringFalsePositives() {
        val headers = listOf("Cleaning Fee", "Mean Weight", "Barcode_EAN", "SKU_Code")
        val detected = ColumnDetector.detectKeyColumns(headers)
        assertFalse(detected.contains("Cleaning Fee"))
        assertFalse(detected.contains("Mean Weight"))
        assertTrue(detected.contains("Barcode_EAN"))
        assertTrue(detected.contains("SKU_Code"))
    }
}
