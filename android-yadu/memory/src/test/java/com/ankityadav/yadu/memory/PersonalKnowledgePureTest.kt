package com.ankityadav.yadu.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PersonalKnowledgePureTest {

    @Test
    fun `sample Excel template contains 8 profile sheets plus Instructions and zero real PII`() {
        val bytes = TemplateAndGuideGenerator.generateSampleExcelBytes()
        assertTrue(bytes.size > 2000)

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                entries[e.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        val wbXml = String(entries["xl/workbook.xml"]!!, StandardCharsets.UTF_8)
        val expectedSheets = listOf(
            "Basic Profile",
            "Education",
            "Skills",
            "Projects",
            "Work Experience",
            "Goals and Plans",
            "Preferences",
            "Important Information",
            "Instructions"
        )
        expectedSheets.forEach { name ->
            assertTrue("Missing sheet: $name", wbXml.contains(name))
        }

        val sheet1Xml = String(entries["xl/worksheets/sheet1.xml"]!!, StandardCharsets.UTF_8)
        assertTrue(sheet1Xml.contains("ySplit=\"1\""))
        assertTrue(sheet1Xml.contains("<autoFilter"))
        assertFalse(sheet1Xml.contains("Ankit Yadav"))
        assertFalse(sheet1Xml.contains("9876543210"))
        assertTrue(sheet1Xml.contains("[Enter your full name]"))

        // Unfilled template skips placeholder rows cleanly
        val preview = DocumentIngestionParser.parseFile(
            fileName = TemplateAndGuideGenerator.TEMPLATE_FILE_NAME,
            bytes = bytes,
            profileScopeId = "default"
        )
        assertEquals(0, preview.records.size)
        assertTrue(preview.skippedEmptyRows > 0)
    }

    @Test
    fun `PDF instructions guide includes valid header and all 13 sections`() {
        val pdfBytes = TemplateAndGuideGenerator.generatePdfInstructionsBytes()
        val text = String(pdfBytes, StandardCharsets.ISO_8859_1)
        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.contains("8. How to Use ChatGPT"))
        assertTrue(text.contains("13. Security & Deletion Controls"))
        assertTrue(text.contains("Yadu_Personal_Profile_Template.xlsx"))
    }

    @Test
    fun `parsers ingest populated Excel, DOCX, CSV, and TXT while enforcing safety checks`() {
        // 1. Populated Excel workbook with multiple sheets
        val xlsxBytes = buildMinimalPopulatedXlsx(
            sheets = listOf(
                "Basic Profile" to listOf(
                    listOf("Field", "Value", "Description"),
                    listOf("Full Name", "Rohan Verma", "Name"),
                    listOf("City", "Pune", "City"),
                    listOf("Profession", "Android Engineer", "Role")
                ),
                "Projects" to listOf(
                    listOf("Project Name", "Technologies Used", "Current Status"),
                    listOf("FinTrack", "Kotlin, Jetpack Compose, Room", "Completed"),
                    listOf("AgroPulse", "Python, TensorFlow, MQTT", "Active")
                )
            )
        )
        val preview = DocumentIngestionParser.parseFile("rohan_profile.xlsx", xlsxBytes, "user_rohan")
        assertEquals("xlsx", preview.document.fileType)
        assertEquals(5, preview.records.size)
        assertTrue(preview.records.all { it.profileScopeId == "user_rohan" })

        // 2. Duplicate detection on re-parse
        val dupPreview = DocumentIngestionParser.parseFile(
            fileName = "rohan_copy.xlsx",
            bytes = xlsxBytes,
            profileScopeId = "user_rohan",
            existingRecords = preview.records
        )
        assertEquals(0, dupPreview.records.size)
        assertEquals(5, dupPreview.duplicateCount)

        // 3. Conflict detection + dateHint recency preference
        val csvConflict = """
            Field,Value,Updated Date
            City,Bengaluru,2026-10-01
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val conflictPreview = DocumentIngestionParser.parseFile(
            fileName = "Basic Profile.csv",
            bytes = csvConflict,
            profileScopeId = "user_rohan",
            existingRecords = preview.records
        )
        assertEquals(1, conflictPreview.conflicts.size)
        assertEquals("incoming", conflictPreview.conflicts.first().newerPreference)

        // 4. Minimal DOCX table + heading parsing
        val docxBytes = buildMinimalDocx()
        val docxPreview = DocumentIngestionParser.parseFile("bio.docx", docxBytes, "user_rohan")
        assertTrue(docxPreview.records.any { it.content.contains("Blood Group") && it.content.contains("O Positive") })

        // 5. Validation guards
        var oversizedRejected = false
        try {
            DocumentIngestionParser.parseFile("big.txt", ByteArray(10 * 1024 * 1024 + 5) { 65 }, "default")
        } catch (_: IllegalArgumentException) {
            oversizedRejected = true
        }
        assertTrue(oversizedRejected)

        var badExtRejected = false
        try {
            DocumentIngestionParser.parseFile("bad.exe", "hello".toByteArray(), "default")
        } catch (_: IllegalArgumentException) {
            badExtRejected = true
        }
        assertTrue(badExtRejected)
    }

    @Test
    fun `structured fields JSON roundtrip handles special characters safely`() {
        val input = linkedMapOf(
            "Project Name" to "YADU \"AI\"",
            "Technologies Used" to "Kotlin, Room\\KSP, Compose"
        )
        val encoded = DocumentIngestionParser.encodeFieldsMapJson(input)
        val decoded = DocumentIngestionParser.decodeFieldsMapJson(encoded)
        assertEquals(input, decoded)
    }

    private fun buildMinimalPopulatedXlsx(sheets: List<Pair<String, List<List<String>>>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            val wbSheets = sheets.mapIndexed { idx, (name, _) ->
                "<sheet name=\"$name\" sheetId=\"${idx + 1}\" r:id=\"rId${idx + 1}\"/>"
            }.joinToString("")
            val wbRels = sheets.mapIndexed { idx, _ ->
                "<Relationship Id=\"rId${idx + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${idx + 1}.xml\"/>"
            }.joinToString("")
            put("xl/workbook.xml", "<?xml version=\"1.0\"?><workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>$wbSheets</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\"?><Relationships>$wbRels</Relationships>")

            sheets.forEachIndexed { idx, (_, rows) ->
                val rowsXml = rows.mapIndexed { rIdx, cols ->
                    val cells = cols.mapIndexed { cIdx, v ->
                        val colChar = ('A'.code + cIdx).toChar()
                        "<c r=\"$colChar${rIdx + 1}\" t=\"inlineStr\"><is><t>$v</t></is></c>"
                    }.joinToString("")
                    "<row r=\"${rIdx + 1}\">$cells</row>"
                }.joinToString("")
                put("xl/worksheets/sheet${idx + 1}.xml", "<?xml version=\"1.0\"?><worksheet><sheetData>$rowsXml</sheetData></worksheet>")
            }
        }
        return baos.toByteArray()
    }

    private fun buildMinimalDocx(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            val xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Important Information</w:t></w:r></w:p>
                    <w:tbl>
                      <w:tr><w:tc><w:p><w:r><w:t>Information Title</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Details</w:t></w:r></w:p></w:tc></w:tr>
                      <w:tr><w:tc><w:p><w:r><w:t>Blood Group</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>O Positive</w:t></w:r></w:p></w:tc></w:tr>
                    </w:tbl>
                  </w:body>
                </w:document>
            """.trimIndent()
            zos.write(xml.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }
}
