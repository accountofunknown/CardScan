package com.cardscan.app

import com.cardscan.app.data.parser.DelimitedParser
import com.cardscan.app.data.parser.SpreadsheetImporter
import com.cardscan.app.data.parser.XlsxParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StreamingImportTest {

    @Test
    fun streamsCsvInExactFixedSizeChunksWithoutDataLoss() {
        val sb = StringBuilder("Barcode_EAN,Item_Name,Qty\n")
        for (i in 1..1250) {
            sb.append("EAN-$i,Item $i,$i\n")
        }
        val chunkSizes = mutableListOf<Int>()
        var capturedHeaders: List<String> = emptyList()
        var lastCode = ""

        DelimitedParser().parseStreaming(
            fileName = "large.csv",
            inputStream = ByteArrayInputStream(sb.toString().toByteArray(StandardCharsets.UTF_8)),
            chunkSize = 500,
            onSheetMeta = { _, headers, _ -> capturedHeaders = headers },
            onRowChunk = { _, chunk ->
                chunkSizes.add(chunk.size)
                lastCode = chunk.last().values["Barcode_EAN"].orEmpty()
            },
        )

        assertEquals(listOf("Barcode_EAN", "Item_Name", "Qty"), capturedHeaders)
        assertEquals(listOf(500, 500, 250), chunkSizes)
        assertEquals("EAN-1250", lastCode)
    }

    @Test
    fun streamsCsvPreservingDecimalsVerbatim() {
        val sb = StringBuilder("Barcode_EAN,Price,Version\n")
        for (i in 1..1200) {
            sb.append("EAN-$i,12.00,1.0\n")
        }
        var firstPrice = ""
        var firstVersion = ""
        var totalRows = 0

        DelimitedParser().parseStreaming(
            fileName = "streaming_prices.csv",
            inputStream = ByteArrayInputStream(sb.toString().toByteArray(StandardCharsets.UTF_8)),
            chunkSize = 500,
            onSheetMeta = { _, _, _ -> },
            onRowChunk = { _, chunk ->
                if (totalRows == 0) {
                    firstPrice = chunk.first().values["Price"].orEmpty()
                    firstVersion = chunk.first().values["Version"].orEmpty()
                }
                totalRows += chunk.size
            },
        )

        assertEquals("12.00", firstPrice)
        assertEquals("1.0", firstVersion)
        assertEquals(1200, totalRows)
    }

    @Test
    fun streamsCsvRecoversAllRowsWhenStrayUnclosedQuoteAppears() {
        val csv = "Barcode,Name\nA1,\"Broken unclosed quote\nA2,Second Item\nA3,Third Item\n"
        val names = mutableListOf<String>()

        DelimitedParser().parseStreaming(
            fileName = "messy_stream.csv",
            inputStream = ByteArrayInputStream(csv.toByteArray(StandardCharsets.UTF_8)),
            chunkSize = 2,
            onSheetMeta = { _, _, _ -> },
            onRowChunk = { _, chunk ->
                chunk.forEach { names.add(it.values["Name"].orEmpty()) }
            },
        )

        assertEquals(3, names.size)
        assertEquals("Second Item", names[1])
        assertEquals("Third Item", names[2])
    }

    @Test
    fun streamsCsvDetectsWindows1252PastFirst64Kb() {
        val sb = StringBuilder("Barcode,Item_Name\n")
        // Write > 75 KB of pure ASCII rows before introducing a Windows-1252 accented character
        for (i in 1..2500) {
            sb.append("SKU-${"%05d".format(i)},Standard Warehouse Item Number $i\n")
        }
        sb.append("SKU-99999,Café Latte Reserve\n")

        val bytes = sb.toString().toByteArray(Charset.forName("windows-1252"))
        assertTrue("Test payload should exceed 64 KB", bytes.size > 65_536)

        var lastItemName = ""
        DelimitedParser().parseStreaming(
            fileName = "late_latin.csv",
            inputStream = ByteArrayInputStream(bytes),
            chunkSize = 500,
            onSheetMeta = { _, _, _ -> },
            onRowChunk = { _, chunk ->
                lastItemName = chunk.last().values["Item_Name"].orEmpty()
            },
        )

        assertEquals("Café Latte Reserve", lastItemName)
    }

    @Test
    fun streamsCsvAndXlsxWithCustomHeaderRowSkippingTitleBanner() {
        val csv = "Q4 Warehouse Inventory Report\nBarcode,Item_Name\nB-100,Thermal Label Roll\n"
        var csvHeaders = emptyList<String>()
        var csvFirstItem = ""
        DelimitedParser().parseStreaming(
            fileName = "titled.csv",
            inputStream = ByteArrayInputStream(csv.toByteArray(StandardCharsets.UTF_8)),
            headerRowNumber = 2,
            onSheetMeta = { _, headers, _ -> csvHeaders = headers },
            onRowChunk = { _, chunk -> csvFirstItem = chunk.first().values["Item_Name"].orEmpty() },
        )
        assertEquals(listOf("Barcode", "Item_Name"), csvHeaders)
        assertEquals("Thermal Label Roll", csvFirstItem)

        val xlsxBytes = buildSyntheticXlsxWithTitleRow()
        var xlsxHeaders = emptyList<String>()
        var xlsxFirstItem = ""
        XlsxParser().parseStreaming(
            fileName = "titled.xlsx",
            inputStream = ByteArrayInputStream(xlsxBytes),
            headerRowNumber = 2,
            onSheetMeta = { _, headers, _ -> xlsxHeaders = headers },
            onRowChunk = { _, chunk -> xlsxFirstItem = chunk.first().values["Item_Name"].orEmpty() },
        )
        assertEquals(listOf("SKU", "Item_Name"), xlsxHeaders)
        assertEquals("Industrial Scanner", xlsxFirstItem)
    }

    @Test
    fun streamsXlsxInExactChunksWithoutDataLoss() {
        val xlsxBytes = buildSyntheticXlsx(rowCount = 620)
        val chunkSizes = mutableListOf<Int>()
        var sheetSeen = ""

        XlsxParser().parseStreaming(
            fileName = "stream.xlsx",
            inputStream = ByteArrayInputStream(xlsxBytes),
            chunkSize = 250,
            onSheetMeta = { name, _, _ -> sheetSeen = name },
            onRowChunk = { _, chunk -> chunkSizes.add(chunk.size) },
        )

        assertEquals("Inventory", sheetSeen)
        assertEquals(listOf(250, 250, 120), chunkSizes)
    }

    @Test
    fun importsLocalCsvFileViaSpreadsheetImporter() = runBlocking {
        val temp = File.createTempFile("cardscan_test_", ".csv")
        try {
            temp.writeText("SKU;Product\nA-100;Industrial Scanner\n", StandardCharsets.UTF_8)
            val wb = SpreadsheetImporter().importFile(temp)
            assertEquals(1, wb.sheets.size)
            assertEquals("Industrial Scanner", wb.sheets.first().rows.first().values["Product"])
        } finally {
            temp.delete()
        }
    }

    @Test
    fun importsLocalXlsxFileViaSpreadsheetImporter() = runBlocking {
        val temp = File.createTempFile("cardscan_test_", ".xlsx")
        try {
            temp.writeBytes(buildSyntheticXlsx(rowCount = 15))
            val wb = SpreadsheetImporter().importFile(temp)
            assertEquals(1, wb.sheets.size)
            assertEquals(15, wb.sheets.first().rows.size)
            assertTrue(wb.sheets.first().suggestedKeyColumns.contains("SKU"))
        } finally {
            temp.delete()
        }
    }

    private fun buildSyntheticXlsx(rowCount: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, body: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            add(
                "xl/workbook.xml",
                """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Inventory" sheetId="1" r:id="rId1"/></sheets></workbook>"""
            )
            add(
                "xl/_rels/workbook.xml.rels",
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
            )
            val rowsXml = StringBuilder()
            rowsXml.append("""<row r="1"><c r="A1" t="inlineStr"><is><t>SKU</t></is></c><c r="B1" t="inlineStr"><is><t>Name</t></is></c></row>""")
            for (i in 1..rowCount) {
                val r = i + 1
                rowsXml.append("""<row r="$r"><c r="A$r" t="inlineStr"><is><t>SKU-$i</t></is></c><c r="B$r" t="inlineStr"><is><t>Part $i</t></is></c></row>""")
            }
            add(
                "xl/worksheets/sheet1.xml",
                """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rowsXml</sheetData></worksheet>"""
            )
        }
        return baos.toByteArray()
    }

    private fun buildSyntheticXlsxWithTitleRow(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, body: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            add(
                "xl/workbook.xml",
                """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Report" sheetId="1" r:id="rId1"/></sheets></workbook>"""
            )
            add(
                "xl/_rels/workbook.xml.rels",
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
            )
            add(
                "xl/worksheets/sheet1.xml",
                """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Monthly Inventory Export</t></is></c></row><row r="2"><c r="A2" t="inlineStr"><is><t>SKU</t></is></c><c r="B2" t="inlineStr"><is><t>Item_Name</t></is></c></row><row r="3"><c r="A3" t="inlineStr"><is><t>SKU-01</t></is></c><c r="B3" t="inlineStr"><is><t>Industrial Scanner</t></is></c></row></sheetData></worksheet>"""
            )
        }
        return baos.toByteArray()
    }
}
