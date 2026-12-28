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

    @Test
    fun streamsCsvIncrementallyBeforeEofAndPreservesDecimals() {
        val sb = StringBuilder("Barcode_EAN,Price,Version\n")
        for (i in 1..4000) {
            sb.append("EAN-$i,12.00,1.0\n")
        }
        val bytes = sb.toString().toByteArray(StandardCharsets.UTF_8)
        var reachedEof = false
        val trackingStream = object : java.io.InputStream() {
            private var pos = 0
            override fun read(): Int {
                if (pos >= bytes.size) {
                    reachedEof = true
                    return -1
                }
                return bytes[pos++].toInt() and 0xFF
            }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= bytes.size) {
                    reachedEof = true
                    return -1
                }
                val count = minOf(len, bytes.size - pos)
                System.arraycopy(bytes, pos, b, off, count)
                pos += count
                return count
            }
        }

        var firstChunkBeforeEof = false
        var firstChunkPrice = ""
        var totalRows = 0

        DelimitedParser().parseStreaming(
            fileName = "streaming_prices.csv",
            inputStream = trackingStream,
            chunkSize = 500,
            onSheetMeta = { _, _, _ -> },
            onRowChunk = { _, chunk ->
                if (totalRows == 0) {
                    firstChunkBeforeEof = !reachedEof
                    firstChunkPrice = chunk.first().values["Price"].orEmpty()
                }
                totalRows += chunk.size
            },
        )

        assertTrue("First chunk must be emitted before input stream hits EOF", firstChunkBeforeEof)
        assertEquals("12.00", firstChunkPrice)
        assertEquals(4000, totalRows)
    }
}
