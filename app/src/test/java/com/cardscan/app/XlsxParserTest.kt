package com.cardscan.app

import com.cardscan.app.data.parser.XlsxParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxParserTest {

    @Test
    fun parsesMinimalXlsxWorkbookWithSharedStringsAndSparseCells() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="Outbound_Pallets" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                </Relationships>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <si><t>Pallet_QR</t></si>
                  <si><t>Item_Name</t></si>
                  <si><t>Bin_Location</t></si>
                  <si><t>QR-8841-PAL</t></si>
                  <si><t>Cold-Chain Crate 48L</t></si>
                  <si><t>B-14-02</t></si>
                </sst>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                      <c r="B1" t="s"><v>1</v></c>
                      <c r="C1" t="s"><v>2</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="s"><v>3</v></c>
                      <c r="B2" t="s"><v>4</v></c>
                      <c r="C2" t="s"><v>5</v></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }

        val workbook = XlsxParser().parse("Warehouse.xlsx", ByteArrayInputStream(baos.toByteArray()))
        assertEquals(1, workbook.sheets.size)
        val sheet = workbook.sheets.first()
        assertEquals("Outbound_Pallets", sheet.name)
        assertEquals(listOf("Pallet_QR", "Item_Name", "Bin_Location"), sheet.headers)
        assertEquals(1, sheet.rows.size)
        assertEquals("QR-8841-PAL", sheet.rows[0].values["Pallet_QR"])
        assertEquals("Cold-Chain Crate 48L", sheet.rows[0].values["Item_Name"])
        assertEquals("B-14-02", sheet.rows[0].values["Bin_Location"])
    }

    @Test
    fun parsesMultiWorksheetWorkbookWithScientificNotation() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="Outbound_Pallets" sheetId="1" r:id="rId1"/>
                    <sheet name="Receiving_Dock" sheetId="2" r:id="rId2"/>
                  </sheets>
                </workbook>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Target="worksheets/sheet2.xml"/>
                </Relationships>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="inlineStr"><is><t>Barcode_EAN</t></is></c>
                      <c r="B1" t="inlineStr"><is><t>Item_Name</t></is></c>
                    </row>
                    <row r="2">
                      <c r="A2"><v>8.901425004812E12</v></c>
                      <c r="B2" t="inlineStr"><is><t>Pallet Alpha</t></is></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="inlineStr"><is><t>UPC_Code</t></is></c>
                      <c r="B1" t="inlineStr"><is><t>Status</t></is></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="inlineStr"><is><t>001234567890</t></is></c>
                      <c r="B2" t="inlineStr"><is><t>Cleared</t></is></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }

        val workbook = XlsxParser().parse("MultiSheet.xlsx", ByteArrayInputStream(baos.toByteArray()))
        assertEquals(2, workbook.sheets.size)
        assertEquals("Outbound_Pallets", workbook.sheets[0].name)
        assertEquals("8901425004812", workbook.sheets[0].rows[0].values["Barcode_EAN"])
        assertEquals("Receiving_Dock", workbook.sheets[1].name)
        assertEquals("001234567890", workbook.sheets[1].rows[0].values["UPC_Code"])
    }

    @Test
    fun formatsExcelDatesAndZeroPaddedNumbersFromStylesXml() {
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            fun add(name: String, body: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(name))
                zos.write(body.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            add("xl/workbook.xml", """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Dates" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            add("xl/_rels/workbook.xml.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
            add("xl/styles.xml", """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="00000000"/></numFmts><cellXfs count="3"><xf numFmtId="0"/><xf numFmtId="14"/><xf numFmtId="164"/></cellXfs></styleSheet>""")
            add("xl/worksheets/sheet1.xml", """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Code</t></is></c><c r="B1" t="inlineStr"><is><t>Expiry</t></is></c><c r="C1" t="inlineStr"><is><t>Lot</t></is></c></row><row r="2"><c r="A2" s="2"><v>12345</v></c><c r="B2" s="1"><v>46388</v></c><c r="C2" t="inlineStr"><is><t>12E4</t></is></c></row></sheetData></worksheet>""")
        }
        val wb = com.cardscan.app.data.parser.XlsxParser().parse("styled.xlsx", java.io.ByteArrayInputStream(baos.toByteArray()))
        val row = wb.sheets.first().rows.first().values
        org.junit.Assert.assertEquals("00012345", row["Code"])
        org.junit.Assert.assertEquals("2027-01-01", row["Expiry"])
        org.junit.Assert.assertEquals("12E4", row["Lot"])
    }

    @Test
    fun formatsExcel1904DateSystemCorrectly() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun add(name: String, body: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            add(
                "xl/workbook.xml",
                """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><workbookPr date1904="1"/><sheets><sheet name="MacDates" sheetId="1" r:id="rId1"/></sheets></workbook>"""
            )
            add(
                "xl/_rels/workbook.xml.rels",
                """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
            )
            add(
                "xl/styles.xml",
                """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cellXfs count="2"><xf numFmtId="0"/><xf numFmtId="14"/></cellXfs></styleSheet>"""
            )
            add(
                "xl/worksheets/sheet1.xml",
                """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="inlineStr"><is><t>Code</t></is></c><c r="B1" t="inlineStr"><is><t>Epoch</t></is></c><c r="C1" t="inlineStr"><is><t>Expiry</t></is></c></row><row r="2"><c r="A2" t="inlineStr"><is><t>MAC-01</t></is></c><c r="B2" s="1"><v>0</v></c><c r="C2" s="1"><v>44926</v></c></row></sheetData></worksheet>"""
            )
        }
        val wb = XlsxParser().parse("mac_1904.xlsx", ByteArrayInputStream(baos.toByteArray()))
        val row = wb.sheets.first().rows.first().values
        assertEquals("1904-01-01", row["Epoch"])
        assertEquals("2027-01-01", row["Expiry"])
    }
}
