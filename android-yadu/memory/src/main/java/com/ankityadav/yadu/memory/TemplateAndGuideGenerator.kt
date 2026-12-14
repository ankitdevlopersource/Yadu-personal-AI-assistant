package com.ankityadav.yadu.memory

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class SheetTemplateSpec(
    val name: String,
    val headerBgRgb: String,
    val headers: List<String>,
    val colWidths: List<Int>,
    val sampleRows: List<List<String>>
)

/**
 * Generates `Yadu_Personal_Profile_Template.xlsx` (8 structured profile sheets + Instructions tab,
 * colored headers, frozen header row, column widths, auto-filters, placeholder hints, zero real PII)
 * and `Yadu_Personal_Data_Guide.pdf` (13 detailed sections including ChatGPT prompt workflow).
 * Pure JVM/Kotlin with zero Android framework dependencies so unit tests execute cleanly anywhere.
 */
object TemplateAndGuideGenerator {

    const val TEMPLATE_FILE_NAME = "Yadu_Personal_Profile_Template.xlsx"
    const val PDF_GUIDE_FILE_NAME = "Yadu_Personal_Data_Guide.pdf"

    val SHEET_SPECS: List<SheetTemplateSpec> = listOf(
        SheetTemplateSpec(
            name = "Basic Profile",
            headerBgRgb = "FF1E3A8A",
            headers = listOf("Field", "Value", "Description"),
            colWidths = listOf(28, 42, 46),
            sampleRows = listOf(
                listOf("Full Name", "[Enter your full name]", "Your full name (example: Priya Sharma)"),
                listOf("Preferred Name", "[How YADU should address you]", "Short name or nickname YADU uses when replying"),
                listOf("Date of Birth (optional)", "[YYYY-MM-DD (optional)]", "Optional birth date for age or birthday queries"),
                listOf("City", "[Enter your city]", "Current city where you live or study"),
                listOf("Country", "[Enter your country]", "Current country of residence"),
                listOf("Profession", "[e.g. Software Developer / Student]", "Current role, profession, or major"),
                listOf("Education", "[Highest degree or ongoing study]", "Summary of your academic qualification"),
                listOf("Languages", "[e.g. English, Hindi]", "Languages you speak and understand"),
                listOf("Introduction", "[Write 2-3 sentences about yourself]", "Brief personal introduction for YADU context"),
                listOf("Personal Preferences", "[e.g. Practical Hinglish explanations]", "How you prefer YADU to communicate with you")
            )
        ),
        SheetTemplateSpec(
            name = "Education",
            headerBgRgb = "FF0F766E",
            headers = listOf("Institution", "Course", "Specialization", "Start Year", "End Year", "Status", "Achievements", "Additional Information"),
            colWidths = listOf(28, 22, 24, 14, 14, 16, 30, 32),
            sampleRows = listOf(
                listOf("[University / College Name]", "[e.g. B.Tech / BCA / B.Sc]", "[e.g. Computer Science & AI]", "[2022]", "[2026]", "[Ongoing / Completed]", "[CGPA, honors, scholarships]", "[Add more education rows below as needed]")
            )
        ),
        SheetTemplateSpec(
            name = "Skills",
            headerBgRgb = "FF4338CA",
            headers = listOf("Skill Name", "Category", "Proficiency", "Experience", "Description"),
            colWidths = listOf(24, 20, 18, 18, 44),
            sampleRows = listOf(
                listOf("[e.g. Python]", "[Programming / AI / Design]", "[Beginner / Intermediate / Advanced]", "[e.g. 2 years]", "[Briefly describe where you applied this skill]")
            )
        ),
        SheetTemplateSpec(
            name = "Projects",
            headerBgRgb = "FF6D28D9",
            headers = listOf("Project Name", "Project Description", "Technologies Used", "Role", "Start Date", "End Date", "Current Status", "Achievements", "GitHub URL", "Project URL"),
            colWidths = listOf(24, 38, 28, 18, 14, 14, 18, 28, 28, 28),
            sampleRows = listOf(
                listOf("[Enter Project Name]", "[Describe what the project solves and key features]", "[e.g. Kotlin, React, Python, Room DB]", "[Lead Developer / Solo]", "[YYYY-MM]", "[YYYY-MM or Ongoing]", "[Active / Completed / Planned]", "[Users, hackathon wins, key milestones]", "[https://github.com/username/repo]", "[https://example.com]")
            )
        ),
        SheetTemplateSpec(
            name = "Work Experience",
            headerBgRgb = "FF0369A1",
            headers = listOf("Company", "Job Title", "Responsibilities", "Start Date", "End Date", "Salary (optional)", "Experience", "Additional Notes"),
            colWidths = listOf(24, 24, 38, 14, 14, 18, 16, 30),
            sampleRows = listOf(
                listOf("[Company / Organization]", "[e.g. Android Developer Intern]", "[Key responsibilities and deliverables]", "[YYYY-MM]", "[YYYY-MM or Present]", "[Optional]", "[e.g. 6 months]", "[Mentors, tools, or promotions]")
            )
        ),
        SheetTemplateSpec(
            name = "Goals and Plans",
            headerBgRgb = "FFB45309",
            headers = listOf("Goal", "Category", "Description", "Target Date", "Status", "Priority"),
            colWidths = listOf(26, 18, 40, 16, 16, 14),
            sampleRows = listOf(
                listOf("[Enter a personal or career goal]", "[Career / Learning / Health / Finance]", "[Concrete milestones and why it matters]", "[YYYY-MM-DD]", "[In Progress / Planned / Completed]", "[High / Medium / Low]")
            )
        ),
        SheetTemplateSpec(
            name = "Preferences",
            headerBgRgb = "FFBE185D",
            headers = listOf("Preference Category", "Preference", "Description"),
            colWidths = listOf(24, 30, 46),
            sampleRows = listOf(
                listOf("[Communication / Routine / Diet / Learning]", "[e.g. Concise bullet answers in Hinglish]", "[Details so YADU adapts to your style]")
            )
        ),
        SheetTemplateSpec(
            name = "Important Information",
            headerBgRgb = "FF15803D",
            headers = listOf("Category", "Information Title", "Details", "Date", "Notes"),
            colWidths = listOf(20, 26, 42, 16, 32),
            sampleRows = listOf(
                listOf("[Emergency / Medical / Academic / Document]", "[Title for quick recall]", "[Important factual details stored locally only]", "[YYYY-MM-DD]", "[Extra reminders - avoid passwords or PINs]")
            )
        ),
        SheetTemplateSpec(
            name = "Instructions",
            headerBgRgb = "FF334155",
            headers = listOf("Step", "Topic", "Guidance"),
            colWidths = listOf(12, 28, 72),
            sampleRows = listOf(
                listOf("1", "Privacy & Local Storage", "All files uploaded to YADU stay encrypted on your device and are never uploaded to external AI servers."),
                listOf("2", "Placeholder Text", "Replace any text inside [square brackets] with your real details, or delete sample rows you do not need."),
                listOf("3", "Adding Extra Rows", "Add as many rows as you want in Education, Skills, Projects, Work Experience, Goals and Plans, Preferences, or Important Information."),
                listOf("4", "Keep Sheet Names Intact", "Do not rename the 8 main sheet tabs or their column headers so YADU maps categories accurately."),
                listOf("5", "Custom Sheets Supported", "If you upload another custom Excel file, YADU automatically detects headers on row 1 and indexes every non-empty row."),
                listOf("6", "AI-Assisted Filling", "Download Yadu_Personal_Data_Guide.pdf from Settings and upload both this Excel template and the PDF into ChatGPT to fill your data automatically.")
            )
        )
    )

    private fun escapeXml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun colIndexToLetter(zeroBased: Int): String {
        var n = zeroBased + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    fun generateSampleExcelBytes(): ByteArray {
        val sharedStrings = mutableListOf<String>()
        val sharedIdx = mutableMapOf<String, Int>()

        fun intern(text: String): Int {
            return sharedIdx.getOrPut(text) {
                val i = sharedStrings.size
                sharedStrings.add(text)
                i
            }
        }

        SHEET_SPECS.forEach { sheet ->
            sheet.headers.forEach { intern(it) }
            sheet.sampleRows.forEach { r -> r.forEach { intern(it) } }
        }

        val fillsXml = buildString {
            append("<fill><patternFill patternType=\"none\"/></fill>")
            append("<fill><patternFill patternType=\"gray125\"/></fill>")
            append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF8FAFC\"/></patternFill></fill>")
            SHEET_SPECS.forEach { s ->
                append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"${s.headerBgRgb}\"/></patternFill></fill>")
            }
        }

        val xfsXml = buildString {
            append("<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>")
            append("<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>")
            append("<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>")
            SHEET_SPECS.indices.forEach { idx ->
                append("<xf numFmtId=\"0\" fontId=\"1\" fillId=\"${idx + 3}\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/></xf>")
            }
        }

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="3">
    <font><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><i/><sz val="10"/><color rgb="FF475569"/><name val="Calibri"/></font>
  </fonts>
  <fills count="${3 + SHEET_SPECS.size}">$fillsXml</fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="${3 + SHEET_SPECS.size}">$xfsXml</cellXfs>
</styleSheet>"""

        val sharedStringsXml = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
            append("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"${sharedStrings.size}\" uniqueCount=\"${sharedStrings.size}\">\n")
            sharedStrings.forEach { s ->
                append("  <si><t xml:space=\"preserve\">${escapeXml(s)}</t></si>\n")
            }
            append("</sst>")
        }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putText(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }

            val contentTypes = buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">\n")
                append("  <Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>\n")
                append("  <Default Extension=\"xml\" ContentType=\"application/xml\"/>\n")
                append("  <Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>\n")
                append("  <Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>\n")
                append("  <Override PartName=\"/xl/sharedStrings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml\"/>\n")
                SHEET_SPECS.indices.forEach { i ->
                    append("  <Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>\n")
                }
                append("</Types>")
            }
            putText("[Content_Types].xml", contentTypes)

            putText(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            val workbookXml = buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">\n  <sheets>\n")
                SHEET_SPECS.forEachIndexed { idx, s ->
                    append("    <sheet name=\"${escapeXml(s.name)}\" sheetId=\"${idx + 1}\" r:id=\"rId${idx + 1}\"/>\n")
                }
                append("  </sheets>\n</workbook>")
            }
            putText("xl/workbook.xml", workbookXml)

            val relsXml = buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
                append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">\n")
                SHEET_SPECS.indices.forEach { i ->
                    append("  <Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${i + 1}.xml\"/>\n")
                }
                append("  <Relationship Id=\"rId${SHEET_SPECS.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>\n")
                append("  <Relationship Id=\"rId${SHEET_SPECS.size + 2}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings\" Target=\"sharedStrings.xml\"/>\n")
                append("</Relationships>")
            }
            putText("xl/_rels/workbook.xml.rels", relsXml)
            putText("xl/styles.xml", stylesXml)
            putText("xl/sharedStrings.xml", sharedStringsXml)

            SHEET_SPECS.forEachIndexed { sheetIdx, sheet ->
                val headerStyleId = 3 + sheetIdx
                val colsXml = sheet.colWidths.mapIndexed { ci, w ->
                    "<col min=\"${ci + 1}\" max=\"${ci + 1}\" width=\"$w\" customWidth=\"1\"/>"
                }.joinToString("")
                val lastCol = colIndexToLetter(sheet.headers.size - 1)
                val totalRows = 1 + sheet.sampleRows.size

                val headerCells = sheet.headers.mapIndexed { ci, h ->
                    "<c r=\"${colIndexToLetter(ci)}1\" t=\"s\" s=\"$headerStyleId\"><v>${intern(h)}</v></c>"
                }.joinToString("")
                val rowsXml = mutableListOf("<row r=\"1\" ht=\"24\" customHeight=\"1\">$headerCells</row>")

                sheet.sampleRows.forEachIndexed { ri, rowVals ->
                    val rNum = ri + 2
                    val cells = sheet.headers.indices.joinToString("") { ci ->
                        val valStr = rowVals.getOrElse(ci) { "" }
                        val sId = if (valStr.startsWith("[")) 2 else 1
                        "<c r=\"${colIndexToLetter(ci)}$rNum\" t=\"s\" s=\"$sId\"><v>${intern(valStr)}</v></c>"
                    }
                    rowsXml.add("<row r=\"$rNum\" ht=\"22\" customHeight=\"1\">$cells</row>")
                }

                val wsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews>
    <sheetView tabSelected="${if (sheetIdx == 0) 1 else 0}" workbookViewId="0">
      <pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>
    </sheetView>
  </sheetViews>
  <sheetFormatPr defaultRowHeight="20"/>
  <cols>$colsXml</cols>
  <sheetData>
    ${rowsXml.joinToString("\n    ")}
  </sheetData>
  <autoFilter ref="A1:${lastCol}${maxOf(2, totalRows)}"/>
</worksheet>"""
                putText("xl/worksheets/sheet${sheetIdx + 1}.xml", wsXml)
            }
        }
        return baos.toByteArray()
    }

    private data class PdfLine(
        val text: String,
        val bold: Boolean = false,
        val size: Float = 10f,
        val indent: Int = 0,
        val spaceBefore: Int = 1
    )

    private val PDF_SECTIONS: List<Pair<String, List<String>>> = listOf(
        "1. What is Personal Yadu Customization?" to listOf(
            "Personal Yadu Customization upgrades YADU AI with an offline-first, document-based Personal Knowledge Base. By uploading your structured Excel (.xlsx / .csv) or DOCX/TXT/PDF files, YADU learns your education, skills, projects, experience, goals, and preferences locally.",
            "Every record stores exact source citations (file name, worksheet or section, and row number) so YADU answers accurately without inventing facts."
        ),
        "2. Privacy and Local Storage Guarantee" to listOf(
            "100% On-Device Privacy: YADU NEVER uploads your uploaded Excel, DOCX, PDF, or text files to external AI servers or cloud APIs.",
            "On Android, extracted facts are encrypted inside a local Room SQLite database using Android Keystore AES-256-GCM hardware-backed keys."
        ),
        "3. Supported File Types" to listOf(
            "- Microsoft Excel (.xlsx) - Multi-sheet workbooks (recommended).",
            "- Comma-Separated Values (.csv) - Structured tables.",
            "- Microsoft Word (.docx) - Headings, paragraphs, and tables.",
            "- Plain Text (.txt) - Key: Value lists and personal notes.",
            "- Text PDF (.pdf) - Selectable text PDFs."
        ),
        "4. How to Fill Yadu_Personal_Profile_Template.xlsx" to listOf(
            "Download Yadu_Personal_Profile_Template.xlsx from Settings -> Personal Yadu Customization -> Download Sample Excel. Replace bracketed hints such as [Enter your full name] with your real details.",
            "Do not rename the 8 core worksheet tabs or header row columns. Add as many extra rows as needed."
        ),
        "5. Detailed Explanation of All 8 Excel Sheets" to listOf(
            "- Basic Profile: Field, Value, Description (Full Name, Preferred Name, Date of Birth (optional), City, Country, Profession, Education, Languages, Introduction, Personal Preferences).",
            "- Education: Institution, Course, Specialization, Start Year, End Year, Status, Achievements, Additional Information.",
            "- Skills: Skill Name, Category, Proficiency, Experience, Description.",
            "- Projects: Project Name, Project Description, Technologies Used, Role, Start Date, End Date, Current Status, Achievements, GitHub URL, Project URL.",
            "- Work Experience: Company, Job Title, Responsibilities, Start Date, End Date, Salary (optional), Experience, Additional Notes.",
            "- Goals and Plans: Goal, Category, Description, Target Date, Status, Priority.",
            "- Preferences: Preference Category, Preference, Description.",
            "- Important Information: Category, Information Title, Details, Date, Notes."
        ),
        "6. How to Create and Format Personal DOCX Documents" to listOf(
            "Use clear headings (Education, Projects, Goals, Preferences) and Key: Value lines or Word tables so YADU indexes each topic cleanly."
        ),
        "7. Rules for Best AI Understanding" to listOf(
            "- Keep one project, skill, or job per Excel row.",
            "- Use ISO dates (YYYY-MM or YYYY-MM-DD) so YADU prioritizes newer updates.",
            "- Avoid storing raw banking passwords, ATM PINs, or OTPs."
        ),
        "8. How to Use ChatGPT or Any AI Assistant to Fill Your Excel or DOCX File" to listOf(
            "Step 1: Download BOTH Yadu_Personal_Data_Guide.pdf and Yadu_Personal_Profile_Template.xlsx from YADU Settings.",
            "Step 2: Open ChatGPT or your AI assistant and upload BOTH files.",
            "Step 3: Paste this prompt: \"Use the uploaded PDF instructions and fill the uploaded Yadu_Personal_Profile_Template.xlsx file using the details I share below. Keep all 8 sheet names, column headers, and workbook structure completely unchanged. Ask questions if anything is missing and return a clean downloadable Excel (.xlsx) or structured DOCX file.\"",
            "Step 4: Review the filled output carefully, then upload it inside YADU Settings -> Personal Yadu Customization."
        ),
        "9. Step-by-Step Guide to Uploading Files into YADU" to listOf(
            "Open Settings -> Personal Yadu Customization -> Review Privacy Notice -> Tap Upload Personal Excel or Upload DOCX Document and pick your file via Android SAF."
        ),
        "10. Previewing & Approving Extracted Information" to listOf(
            "Inspect all extracted rows, duplicate skips, and detected conflicts inside Preview Extracted Information before approving them into local encrypted storage."
        ),
        "11. Managing, Replacing & Deleting Files" to listOf(
            "Inside My Knowledge Files, toggle documents ON/OFF, Preview extracted facts, Reprocess, Replace older versions cleanly, or Delete files along with all derived records."
        ),
        "12. Example Questions Users Can Ask YADU" to listOf(
            "- \"Yadu, meri education qualification kya hai?\"",
            "- \"Mere projects mein kaun-kaun si technologies use hui hain?\"",
            "- \"Mere kitne projects hain?\"",
            "- \"Mera current goal kya hai?\"",
            "- \"Mere previous work experience ke baare mein batao.\""
        ),
        "13. Security & Deletion Controls & Privacy Best Practices" to listOf(
            "Keep user profiles isolated, rebuild index after bulk edits, delete files or derived records anytime from Settings, and never share private credentials inside personal knowledge documents."
        )
    )

    private fun wrapParagraph(text: String, maxChars: Int): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (w in words) {
            if (cur.isEmpty()) cur.append(w)
            else if (cur.length + 1 + w.length <= maxChars) cur.append(' ').append(w)
            else {
                out.add(cur.toString())
                cur.clear()
                cur.append(w)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun escapePdf(text: String): String {
        val ascii = text
            .replace('\u2018', '\'').replace('\u2019', '\'')
            .replace('\u201C', '"').replace('\u201D', '"')
            .replace('\u2013', '-').replace('\u2014', '-')
            .map { ch -> if (ch.code in 32..126) ch else ' ' }
            .joinToString("")
        return ascii.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    }

    fun generatePdfInstructionsBytes(): ByteArray {
        val lines = mutableListOf(
            PdfLine("YADU AI - Personal Data Guide & Setup Instructions", bold = true, size = 15f, spaceBefore = 0),
            PdfLine("Offline-First Personal Knowledge Base - Local Encryption - User Control", bold = false, size = 10f, spaceBefore = 4)
        )
        for ((title, paras) in PDF_SECTIONS) {
            lines += PdfLine(title, bold = true, size = 11.5f, spaceBefore = 12)
            for (p in paras) {
                val wrapped = wrapParagraph(p, 84)
                wrapped.forEachIndexed { idx, wLine ->
                    lines += PdfLine(
                        text = wLine,
                        bold = false,
                        size = 9.8f,
                        indent = if (p.startsWith("-") || p.startsWith("\"")) 10 else 0,
                        spaceBefore = if (idx == 0) 4 else 1
                    )
                }
            }
        }

        val pageWidth = 595
        val pageHeight = 842
        val topY = 790f
        val bottomY = 55f
        val leftX = 48

        val pagesContent = mutableListOf<String>()
        val ops = mutableListOf<String>()
        var y = topY
        var pageNum = 1

        fun flushPage() {
            ops += "BT /F1 8 Tf $leftX 28 Td (YADU AI Personal Knowledge Guide - 100% Local & Private - Page $pageNum) Tj ET"
            pagesContent += ops.joinToString("\n")
            ops.clear()
            y = topY
            pageNum++
        }

        for (line in lines) {
            val lineH = line.size + 4f
            val needed = line.spaceBefore + lineH
            if (y - needed < bottomY) flushPage()
            y -= line.spaceBefore
            val font = if (line.bold) "/F2" else "/F1"
            val x = leftX + line.indent
            val yFmt = String.format(Locale.ENGLISH, "%.1f", y)
            ops += "BT $font ${line.size} Tf $x $yFmt Td (${escapePdf(line.text)}) Tj ET"
            y -= lineH
        }
        if (ops.isNotEmpty()) flushPage()

        val objects = mutableListOf<String>()
        val pageObjIds = pagesContent.indices.map { 5 + it * 2 }
        objects += "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
        objects += "2 0 obj\n<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pagesContent.size} >>\nendobj\n"
        objects += "3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        objects += "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n"

        pagesContent.forEachIndexed { idx, streamText ->
            val pageId = 5 + idx * 2
            val contentId = pageId + 1
            objects += "$pageId 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidth $pageHeight] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentId 0 R >>\nendobj\n"
            objects += "$contentId 0 obj\n<< /Length ${streamText.length} >>\nstream\n$streamText\nendstream\nendobj\n"
        }

        val out = ByteArrayOutputStream()
        val header = "%PDF-1.4\n%YADU\n".toByteArray(StandardCharsets.US_ASCII)
        out.write(header)
        var offset = header.size
        val offsets = mutableListOf(0)
        for (obj in objects) {
            offsets += offset
            val bytes = obj.toByteArray(StandardCharsets.US_ASCII)
            out.write(bytes)
            offset += bytes.size
        }
        val xrefOffset = offset
        val xref = buildString {
            append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
            for (i in 1 until offsets.size) {
                append(String.format(Locale.ENGLISH, "%010d 00000 n \n", offsets[i]))
            }
            append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        }
        out.write(xref.toByteArray(StandardCharsets.US_ASCII))
        return out.toByteArray()
    }
}
