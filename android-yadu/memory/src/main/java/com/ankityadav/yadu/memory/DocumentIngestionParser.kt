package com.ankityadav.yadu.memory

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

data class KnowledgeDocumentDomain(
    val id: String,
    val profileScopeId: String,
    val fileName: String,
    val fileType: String,
    val fileSizeBytes: Long,
    val status: String,
    val indexStatus: String,
    val enabled: Boolean,
    val recordCount: Int,
    val worksheetNames: List<String>,
    val uploadedAt: Long,
    val updatedAt: Long
)

data class KnowledgeRecordDomain(
    val id: String,
    val profileScopeId: String,
    val documentId: String,
    val documentName: String,
    val fileType: String,
    val worksheetOrSection: String,
    val rowNumber: Int,
    val fieldKey: String,
    val factKey: String,
    val normalizedCategory: String,
    val entityTitle: String,
    val content: String,
    val structuredFields: Map<String, String>,
    val tags: List<String>,
    val tokens: List<String>,
    val dateHint: String,
    val approved: Boolean,
    val enabled: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

data class KnowledgeConflictDomain(
    val id: String,
    val incomingRecordId: String,
    val existingRecordId: String,
    val factKey: String,
    val existingContent: String,
    val existingSource: String,
    val incomingContent: String,
    val incomingSource: String,
    val newerPreference: String
)

data class ParsedKnowledgePreview(
    val document: KnowledgeDocumentDomain,
    val records: List<KnowledgeRecordDomain>,
    val duplicateCount: Int,
    val skippedEmptyRows: Int,
    val conflicts: List<KnowledgeConflictDomain>
)

/**
 * Pure JVM/Android SAF-safe parser for .xlsx, .csv, .docx, .txt, and text .pdf files.
 * Enforces extension whitelist, 10 MB size guard, ZIP/XML XXE disabling, placeholder skipping,
 * arbitrary/custom Excel headers, duplicate detection, and conflict detection.
 */
object DocumentIngestionParser {

    const val MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L
    val SUPPORTED_EXTENSIONS = setOf("xlsx", "csv", "docx", "txt", "pdf")

    fun detectFileType(fileName: String): String? {
        val ext = fileName.trim().substringAfterLast('.', "").lowercase(Locale.ENGLISH)
        return ext.takeIf { it in SUPPORTED_EXTENSIONS }
    }

    fun tokenize(text: String): List<String> =
        text.lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9+.#\\s-]"), " ")
            .split(Regex("\\s+"))
            .map { it.trim('.', '-') }
            .filter { it.length >= 2 }

    fun isPlaceholderOrEmpty(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return true
        if (Regex("^\\[[^\\]]{3,}]$").matches(trimmed)) return true
        if (Regex("^(n/a|none|null|placeholder|sample|-+)$", RegexOption.IGNORE_CASE).matches(trimmed)) return true
        return false
    }

    fun normalizeCategory(sheetOrSection: String, fallbackText: String = ""): String {
        val s = "$sheetOrSection $fallbackText".lowercase(Locale.ENGLISH)
        return when {
            Regex("\\b(basic\\s*profile|profile|bio|about\\s*me|identity)\\b").containsMatchIn(s) -> "basic_profile"
            Regex("\\b(education|academic|college|university|school|degree|qualification|b\\.?tech|b\\.?ca|m\\.?tech)\\b").containsMatchIn(s) -> "education"
            Regex("\\b(skills?|tech\\s*stack|tools|languages?)\\b").containsMatchIn(s) -> "skills"
            Regex("\\b(projects?|portfolio|github|capstone|builds?)\\b").containsMatchIn(s) -> "projects"
            Regex("\\b(work\\s*experience|experience|employment|internship|career|job|company)\\b").containsMatchIn(s) -> "work_experience"
            Regex("\\b(goals?|plans?|roadmap|targets?|objectives?|milestones?)\\b").containsMatchIn(s) -> "goals_plans"
            Regex("\\b(preferences?|routine|habits?|style)\\b").containsMatchIn(s) -> "preferences"
            Regex("\\b(important|emergency|medical|documents?|certs?|certificates?)\\b").containsMatchIn(s) -> "important_info"
            else -> "general_document"
        }
    }

    fun encodeFieldsMapJson(map: Map<String, String>): String {
        val esc = { s: String ->
            s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
        }
        return map.entries.joinToString(",", "{", "}") { (k, v) ->
            "\"${esc(k)}\":\"${esc(v)}\""
        }
    }

    fun decodeFieldsMapJson(json: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || trimmed.length < 2) return out
        val regex = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        regex.findAll(trimmed).forEach { m ->
            val k = m.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\")
            val v = m.groupValues[2].replace("\\\"", "\"").replace("\\n", "\n").replace("\\\\", "\\")
            out[k] = v
        }
        return out
    }

    fun parseFile(
        fileName: String,
        bytes: ByteArray,
        profileScopeId: String,
        existingRecords: List<KnowledgeRecordDomain> = emptyList(),
        now: Long = System.currentTimeMillis(),
        replacingDocumentId: String? = null
    ): ParsedKnowledgePreview {
        val cleanName = fileName.trim()
        val fileType = detectFileType(cleanName)
            ?: throw IllegalArgumentException("Unsupported file format '$cleanName'. Allowed: .xlsx, .csv, .docx, .txt, .pdf.")
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("File '$cleanName' is empty (0 bytes).")
        }
        if (bytes.size.toLong() > MAX_FILE_SIZE_BYTES) {
            throw IllegalArgumentException("File '$cleanName' exceeds the 10 MB safety limit.")
        }

        val docId = replacingDocumentId ?: "kdoc-$now-${UUID.randomUUID().toString().take(6)}"
        val existingForScope = existingRecords.filter { it.profileScopeId == profileScopeId && it.documentId != docId }
        val existingSigs = existingForScope.mapTo(mutableSetOf()) { "${it.factKey}::${it.content.lowercase(Locale.ENGLISH)}" }

        val records = mutableListOf<KnowledgeRecordDomain>()
        val worksheetNames = mutableListOf<String>()
        val conflicts = mutableListOf<KnowledgeConflictDomain>()
        var duplicateCount = 0
        var skippedEmptyRows = 0

        fun pushRecord(
            worksheetOrSection: String,
            rowNumber: Int,
            fieldKey: String,
            entityTitle: String,
            content: String,
            structuredFields: Map<String, String>
        ) {
            val cleanContent = content.replace(Regex("\\s+"), " ").trim()
            if (cleanContent.isEmpty()) {
                skippedEmptyRows++
                return
            }
            val category = normalizeCategory(worksheetOrSection, cleanContent)
            val factKey = buildFactKey(category, worksheetOrSection, fieldKey, structuredFields)
            val sig = "$factKey::${cleanContent.lowercase(Locale.ENGLISH)}"
            if (sig in existingSigs || records.any { "${it.factKey}::${it.content.lowercase(Locale.ENGLISH)}" == sig }) {
                duplicateCount++
                return
            }

            val dateHint = extractDateHint(structuredFields, cleanContent)
            val tags = (listOf(category) + tokenize(worksheetOrSection) + tokenize(entityTitle)).distinct()
            val tokens = (tokenize(cleanContent) + tokenize(worksheetOrSection) + tokenize(fieldKey)).distinct()

            val rec = KnowledgeRecordDomain(
                id = "krec-$now-${records.size + 1}-${UUID.randomUUID().toString().take(5)}",
                profileScopeId = profileScopeId,
                documentId = docId,
                documentName = cleanName,
                fileType = fileType,
                worksheetOrSection = worksheetOrSection,
                rowNumber = rowNumber,
                fieldKey = fieldKey,
                factKey = factKey,
                normalizedCategory = category,
                entityTitle = entityTitle,
                content = cleanContent,
                structuredFields = structuredFields,
                tags = tags,
                tokens = tokens,
                dateHint = dateHint,
                approved = true,
                enabled = true,
                createdAt = now,
                updatedAt = now
            )

            val conflictExisting = existingForScope.firstOrNull {
                it.factKey == rec.factKey && !it.content.equals(rec.content, ignoreCase = true)
            }
            if (conflictExisting != null) {
                val newerPref = when {
                    rec.dateHint.isNotEmpty() && conflictExisting.dateHint.isNotEmpty() ->
                        if (rec.dateHint >= conflictExisting.dateHint) "incoming" else "existing"
                    else -> "incoming"
                }
                conflicts += KnowledgeConflictDomain(
                    id = "kconf-${rec.id}",
                    incomingRecordId = rec.id,
                    existingRecordId = conflictExisting.id,
                    factKey = rec.factKey,
                    existingContent = conflictExisting.content,
                    existingSource = "${conflictExisting.documentName} · ${conflictExisting.worksheetOrSection} · Row ${conflictExisting.rowNumber}",
                    incomingContent = rec.content,
                    incomingSource = "${rec.documentName} · ${rec.worksheetOrSection} · Row ${rec.rowNumber}",
                    newerPreference = newerPref
                )
            }
            records += rec
        }

        when (fileType) {
            "xlsx", "csv" -> {
                val sheets = if (fileType == "xlsx") {
                    parseXlsxWorkbook(bytes)
                } else {
                    listOf(cleanName.removeSuffix(".csv") to parseCsvRows(String(bytes, StandardCharsets.UTF_8)))
                }
                for ((sheetName, rows) in sheets) {
                    worksheetNames += sheetName
                    if (rows.isEmpty()) continue
                    val headers = rows.first().mapIndexed { idx, h -> h.trim().ifEmpty { "Column ${idx + 1}" } }
                    for (ri in 1 until rows.size) {
                        val rowVals = rows[ri]
                        val rowNum = ri + 1
                        val structuredFields = linkedMapOf<String, String>()
                        val pairs = mutableListOf<String>()

                        headers.forEachIndexed { ci, header ->
                            var cellVal = rowVals.getOrElse(ci) { "" }.trim()
                            if (cellVal.isEmpty() || isPlaceholderOrEmpty(cellVal)) return@forEachIndexed
                            if (header.contains("date", ignoreCase = true) && Regex("^\\d{5}$").matches(cellVal)) {
                                val serial = cellVal.toLongOrNull() ?: 0L
                                if (serial in 20001..69999) {
                                    cellVal = excelSerialToIsoDate(serial)
                                }
                            }
                            structuredFields[header] = cellVal
                            pairs += "$header: $cellVal"
                        }

                        val isFieldValueTemplate =
                            headers.getOrNull(0).equals("field", ignoreCase = true) &&
                                headers.getOrNull(1).equals("value", ignoreCase = true)
                        if (isFieldValueTemplate && structuredFields[headers[1]].isNullOrBlank()) {
                            skippedEmptyRows++
                            continue
                        }
                        if (pairs.isEmpty()) {
                            skippedEmptyRows++
                            continue
                        }

                        val entityTitle = structuredFields[headers[0]] ?: structuredFields.values.firstOrNull() ?: "Row $rowNum"
                        val fieldKey = if (isFieldValueTemplate) (structuredFields[headers[0]] ?: headers[0]) else headers[0]

                        pushRecord(
                            worksheetOrSection = sheetName,
                            rowNumber = rowNum,
                            fieldKey = fieldKey,
                            entityTitle = entityTitle,
                            content = "$sheetName (Row $rowNum) -> ${pairs.joinToString(" | ")}",
                            structuredFields = structuredFields
                        )
                    }
                }
            }
            "docx", "txt", "pdf" -> {
                if (fileType == "txt" && bytes.take(512).any { it.toInt() == 0 }) {
                    throw IllegalArgumentException("File '$cleanName' contains binary bytes, not UTF-8 text.")
                }
                val sections = when (fileType) {
                    "docx" -> parseDocxDocument(bytes)
                    "pdf" -> parsePdfText(bytes)
                    else -> parsePlainText(String(bytes, StandardCharsets.UTF_8))
                }
                val seen = linkedSetOf<String>()
                for (sec in sections) {
                    seen += sec.sectionName
                    pushRecord(
                        worksheetOrSection = sec.sectionName,
                        rowNumber = sec.rowNumber,
                        fieldKey = sec.fieldKey,
                        entityTitle = sec.entityTitle,
                        content = sec.content,
                        structuredFields = sec.structuredFields
                    )
                }
                worksheetNames += seen
            }
        }

        val document = KnowledgeDocumentDomain(
            id = docId,
            profileScopeId = profileScopeId,
            fileName = cleanName,
            fileType = fileType,
            fileSizeBytes = bytes.size.toLong(),
            status = "indexed",
            indexStatus = "indexed",
            enabled = true,
            recordCount = records.size,
            worksheetNames = worksheetNames,
            uploadedAt = now,
            updatedAt = now
        )
        return ParsedKnowledgePreview(
            document = document,
            records = records,
            duplicateCount = duplicateCount,
            skippedEmptyRows = skippedEmptyRows,
            conflicts = conflicts
        )
    }

    private fun newSafeXmlBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        isExpandEntityReferences = false
    }.newDocumentBuilder()

    private fun unzipEntries(bytes: ByteArray, label: String): Map<String, ByteArray> {
        val map = linkedMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var totalUncompressed = 0L
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        if (".." in name) throw SecurityException("Unsafe path traversal entry: $name")
                        val buf = ByteArrayOutputStream()
                        val chunk = ByteArray(4096)
                        while (true) {
                            val read = zis.read(chunk)
                            if (read <= 0) break
                            totalUncompressed += read
                            if (totalUncompressed > 40L * 1024L * 1024L) {
                                throw IllegalArgumentException("$label uncompressed size exceeds safe bounds.")
                            }
                            buf.write(chunk, 0, read)
                        }
                        map[name] = buf.toByteArray()
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: Exception) {
            if (e is IllegalArgumentException || e is SecurityException) throw e
            throw IllegalArgumentException("Malformed or corrupted $label archive.")
        }
        return map
    }

    private fun resolveEntry(entries: Map<String, ByteArray>, path: String): ByteArray? {
        val clean = path.trimStart('/')
        return entries[clean] ?: entries.entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.value
    }

    private fun colLettersToZeroIndex(letters: String): Int {
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch.uppercaseChar().code - 64)
        }
        return idx - 1
    }

    private fun excelSerialToIsoDate(serial: Long): String {
        val utcDays = serial - 25569L
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(utcDays * 86_400_000L))
    }

    private fun parseXlsxWorkbook(bytes: ByteArray): List<Pair<String, List<List<String>>>> {
        val entries = unzipEntries(bytes, "Excel (.xlsx)")
        val wbBytes = resolveEntry(entries, "xl/workbook.xml")
            ?: throw IllegalArgumentException("Invalid Excel (.xlsx) file: missing xl/workbook.xml.")

        val docBuilder = newSafeXmlBuilder()
        val wbDoc = docBuilder.parse(ByteArrayInputStream(wbBytes))

        val relsMap = mutableMapOf<String, String>()
        resolveEntry(entries, "xl/_rels/workbook.xml.rels")?.let { relsBytes ->
            val relsDoc = docBuilder.parse(ByteArrayInputStream(relsBytes))
            val relNodes = relsDoc.getElementsByTagName("Relationship")
            for (i in 0 until relNodes.length) {
                val el = relNodes.item(i) as? Element ?: continue
                val id = el.getAttribute("Id")
                val target = el.getAttribute("Target")
                if (id.isNotBlank() && target.isNotBlank()) {
                    val norm = when {
                        target.startsWith("/") -> target.drop(1)
                        target.startsWith("xl/") -> target
                        else -> "xl/$target"
                    }
                    relsMap[id] = norm
                }
            }
        }

        val sharedStrings = mutableListOf<String>()
        resolveEntry(entries, "xl/sharedStrings.xml")?.let { ssBytes ->
            val ssDoc = docBuilder.parse(ByteArrayInputStream(ssBytes))
            val siNodes = ssDoc.getElementsByTagName("si")
            for (i in 0 until siNodes.length) {
                val siEl = siNodes.item(i) as? Element ?: continue
                val tNodes = siEl.getElementsByTagName("t")
                val sb = StringBuilder()
                for (j in 0 until tNodes.length) {
                    sb.append(tNodes.item(j).textContent ?: "")
                }
                sharedStrings += sb.toString()
            }
        }

        val sheets = mutableListOf<Pair<String, List<List<String>>>>()
        val sheetNodes = wbDoc.getElementsByTagName("sheet")
        for (i in 0 until sheetNodes.length) {
            val el = sheetNodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name").ifBlank { "Sheet ${i + 1}" }
            if (Regex("^instructions?$", RegexOption.IGNORE_CASE).matches(name.trim())) continue
            val rId = el.getAttribute("r:id").ifBlank { el.getAttribute("id") }
            val targetPath = relsMap[rId] ?: "xl/worksheets/sheet${i + 1}.xml"
            val sheetBytes = resolveEntry(entries, targetPath) ?: continue

            val wsDoc = docBuilder.parse(ByteArrayInputStream(sheetBytes))
            val parsedRows = mutableListOf<List<String>>()
            val rowNodes = wsDoc.getElementsByTagName("row")
            for (r in 0 until rowNodes.length) {
                val rowEl = rowNodes.item(r) as? Element ?: continue
                val rowMap = sortedMapOf<Int, String>()
                var fallbackCol = 0
                val cellNodes = rowEl.getElementsByTagName("c")
                for (c in 0 until cellNodes.length) {
                    val cellEl = cellNodes.item(c) as? Element ?: continue
                    val ref = cellEl.getAttribute("r")
                    var colIdx = fallbackCol
                    if (ref.isNotBlank()) {
                        val letters = ref.takeWhile { it.isLetter() }
                        if (letters.isNotEmpty()) colIdx = colLettersToZeroIndex(letters)
                    }
                    fallbackCol = colIdx + 1
                    val cellType = cellEl.getAttribute("t")
                    val text = when (cellType) {
                        "inlineStr" -> {
                            val ts = cellEl.getElementsByTagName("t")
                            (0 until ts.length).joinToString("") { ts.item(it).textContent ?: "" }
                        }
                        else -> {
                            val vs = cellEl.getElementsByTagName("v")
                            val raw = if (vs.length > 0) vs.item(0).textContent ?: "" else ""
                            when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                                "b" -> if (raw == "1") "Yes" else "No"
                                else -> raw
                            }
                        }
                    }.trim()
                    if (text.isNotEmpty()) rowMap[colIdx] = text
                }
                if (rowMap.isNotEmpty()) {
                    val maxCol = rowMap.lastKey()
                    parsedRows += (0..maxCol).map { idx -> rowMap[idx] ?: "" }
                }
            }
            sheets += name to parsedRows
        }

        if (sheets.isEmpty()) {
            throw IllegalArgumentException("Excel workbook contains no readable worksheets.")
        }
        return sheets
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val next = text.getOrNull(i + 1)
            when {
                inQuotes -> {
                    if (ch == '"' && next == '"') {
                        cur.append('"'); i++
                    } else if (ch == '"') {
                        inQuotes = false
                    } else cur.append(ch)
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    row += cur.toString().trim(); cur.clear()
                }
                ch == '\r' && next == '\n' -> {
                    row += cur.toString().trim(); cur.clear()
                    if (row.any { it.isNotEmpty() }) rows += row.toList()
                    row.clear(); i++
                }
                ch == '\n' || ch == '\r' -> {
                    row += cur.toString().trim(); cur.clear()
                    if (row.any { it.isNotEmpty() }) rows += row.toList()
                    row.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        row += cur.toString().trim()
        if (row.any { it.isNotEmpty() }) rows += row.toList()
        return rows
    }

    private data class DocxSection(
        val sectionName: String,
        val rowNumber: Int,
        val fieldKey: String,
        val entityTitle: String,
        val content: String,
        val structuredFields: Map<String, String>
    )

    private fun parseDocxDocument(bytes: ByteArray): List<DocxSection> {
        val entries = unzipEntries(bytes, "Word (.docx)")
        val docBytes = resolveEntry(entries, "word/document.xml")
            ?: throw IllegalArgumentException("Invalid Word (.docx) document: missing word/document.xml.")

        val doc = newSafeXmlBuilder().parse(ByteArrayInputStream(docBytes))
        val bodyNodes = doc.getElementsByTagName("w:body")
        val root: Element = (if (bodyNodes.length > 0) bodyNodes.item(0) as? Element else doc.documentElement)
            ?: return emptyList()

        val results = mutableListOf<DocxSection>()
        var currentHeading = "Document Overview"
        var rowIndex = 1

        fun extractParaText(pEl: Element): String {
            val ts = pEl.getElementsByTagName("w:t")
            return (0 until ts.length).joinToString("") { ts.item(it).textContent ?: "" }
                .replace(Regex("\\s+"), " ").trim()
        }

        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            when (node.tagName) {
                "w:p" -> {
                    val pText = extractParaText(node)
                    if (pText.isEmpty() || isPlaceholderOrEmpty(pText)) continue
                    val pStyleNodes = node.getElementsByTagName("w:pStyle")
                    val styleVal = (0 until pStyleNodes.length)
                        .mapNotNull { (pStyleNodes.item(it) as? Element)?.getAttribute("w:val") }
                        .firstOrNull().orEmpty()
                    val isHeading = Regex("heading|title|subtitle", RegexOption.IGNORE_CASE).containsMatchIn(styleVal) ||
                        (pText.length <= 54 && !pText.endsWith('.') && !pText.endsWith('?') && !pText.contains(':'))
                    if (isHeading) {
                        currentHeading = pText.removeSuffix(":").trim()
                        continue
                    }
                    val kv = Regex("^([^:\\n]{2,36}):\\s+(.+)$").find(pText)
                    if (kv != null) {
                        val k = kv.groupValues[1].trim()
                        val v = kv.groupValues[2].trim()
                        results += DocxSection(currentHeading, rowIndex++, k, k, "$currentHeading -> $k: $v", mapOf(k to v))
                    } else {
                        results += DocxSection(currentHeading, rowIndex++, currentHeading, currentHeading, "$currentHeading: $pText", mapOf("Section" to currentHeading, "Details" to pText))
                    }
                }
                "w:tbl" -> {
                    val tableRows = mutableListOf<List<String>>()
                    val trs = node.getElementsByTagName("w:tr")
                    for (r in 0 until trs.length) {
                        val tr = trs.item(r) as? Element ?: continue
                        val cells = mutableListOf<String>()
                        val tcs = tr.getElementsByTagName("w:tc")
                        for (c in 0 until tcs.length) {
                            val tc = tcs.item(c) as? Element ?: continue
                            val ps = tc.getElementsByTagName("w:p")
                            val cellText = (0 until ps.length).mapNotNull {
                                (ps.item(it) as? Element)?.let(::extractParaText)?.takeIf { t -> t.isNotEmpty() }
                            }.joinToString(" ").trim()
                            cells += cellText
                        }
                        if (cells.any { it.isNotEmpty() }) tableRows += cells
                    }
                    if (tableRows.size >= 2) {
                        val headers = tableRows.first().mapIndexed { idx, h -> h.ifEmpty { "Column ${idx + 1}" } }
                        for (ri in 1 until tableRows.size) {
                            val rowVals = tableRows[ri]
                            val fields = linkedMapOf<String, String>()
                            val parts = mutableListOf<String>()
                            headers.forEachIndexed { ci, h ->
                                val valStr = rowVals.getOrElse(ci) { "" }.trim()
                                if (valStr.isNotEmpty() && !isPlaceholderOrEmpty(valStr)) {
                                    fields[h] = valStr
                                    parts += "$h: $valStr"
                                }
                            }
                            if (parts.isNotEmpty()) {
                                val title = fields.values.firstOrNull() ?: "Table Row ${ri + 1}"
                                results += DocxSection(
                                    sectionName = currentHeading,
                                    rowNumber = rowIndex++,
                                    fieldKey = headers.firstOrNull() ?: currentHeading,
                                    entityTitle = title,
                                    content = "$currentHeading -> ${parts.joinToString(" | ")}",
                                    structuredFields = fields
                                )
                            }
                        }
                    }
                }
            }
        }
        return results
    }

    private fun parsePlainText(text: String): List<DocxSection> {
        val out = mutableListOf<DocxSection>()
        var heading = "Personal Notes"
        var rowIndex = 1
        for (raw in text.split(Regex("\\r?\\n"))) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || isPlaceholderOrEmpty(trimmed)) continue
            if (Regex("^#{1,4}\\s+").containsMatchIn(trimmed) ||
                (Regex("^[A-Z][A-Za-z0-9\\s&/-]{2,42}$").matches(trimmed) && !trimmed.contains(':'))) {
                heading = trimmed.replace(Regex("^#+\\s*"), "").trim()
                continue
            }
            val clean = trimmed.replace(Regex("^[-*•]\\s+"), "")
            val kv = Regex("^([^:]{2,36}):\\s+(.+)$").find(clean)
            if (kv != null) {
                val k = kv.groupValues[1].trim()
                val v = kv.groupValues[2].trim()
                out += DocxSection(heading, rowIndex++, k, k, "$heading -> $k: $v", mapOf(k to v))
            } else {
                out += DocxSection(heading, rowIndex++, heading, heading, "$heading: $clean", mapOf("Details" to clean))
            }
        }
        return out
    }

    private fun extractPdfOps(streamText: String): List<String> {
        val lines = mutableListOf<String>()
        fun unescape(s: String) = s.replace("\\n", " ").replace("\\r", " ").replace("\\t", " ")
            .replace("\\(", "(").replace("\\)", ")").replace("\\\\", "\\")
            .replace(Regex("\\s+"), " ").trim()

        val opRegex = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)\\s*Tj|\\[((?:[^\\[\\]]|\\([^)]*\\))*)\\]\\s*TJ")
        opRegex.findAll(streamText).forEach { m ->
            if (m.groupValues[1].isNotEmpty()) {
                val t = unescape(m.groupValues[1])
                if (t.isNotEmpty()) lines += t
            } else if (m.groupValues[2].isNotEmpty()) {
                val lit = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")
                val joined = lit.findAll(m.groupValues[2]).joinToString("") { unescape(it.groupValues[1]) }.trim()
                if (joined.isNotEmpty()) lines += joined
            }
        }
        return lines
    }

    private fun parsePdfText(bytes: ByteArray): List<DocxSection> {
        val latin1 = String(bytes, StandardCharsets.ISO_8859_1)
        if (!latin1.startsWith("%PDF-")) {
            throw IllegalArgumentException("Malformed PDF file: missing %PDF- header.")
        }
        val lines = mutableListOf<String>()
        val streamRe = Regex("<<([\\s\\S]*?)>>\\s*stream\\r?\\n([\\s\\S]*?)\\r?\\nendstream")
        streamRe.findAll(latin1).forEach { m ->
            val dict = m.groupValues[1]
            val bodyBytes = m.groupValues[2].toByteArray(StandardCharsets.ISO_8859_1)
            val decoded = if (dict.contains("/FlateDecode")) {
                runCatching {
                    InflaterInputStream(ByteArrayInputStream(bodyBytes)).use { String(it.readBytes(), StandardCharsets.UTF_8) }
                }.getOrNull() ?: return@forEach
            } else {
                String(bodyBytes, StandardCharsets.ISO_8859_1)
            }
            lines += extractPdfOps(decoded)
        }
        if (lines.isEmpty()) {
            lines += extractPdfOps(latin1)
        }
        val joined = lines.joinToString("\n").trim()
        if (joined.isEmpty()) {
            throw IllegalArgumentException("No selectable text found in PDF. Scanned image-only or encrypted PDFs are not supported.")
        }
        return parsePlainText(joined)
    }

    private fun buildFactKey(
        category: String,
        sheetOrSection: String,
        fieldKey: String,
        structuredFields: Map<String, String>
    ): String {
        if (category == "basic_profile") {
            val k = (structuredFields["Field"] ?: fieldKey).lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9]+"), "_")
            return "basic_profile.$k"
        }
        val titleCandidate = structuredFields["Project Name"]
            ?: structuredFields["Skill Name"]
            ?: structuredFields["Institution"]
            ?: structuredFields["Company"]
            ?: structuredFields["Goal"]
            ?: structuredFields["Preference"]
            ?: structuredFields["Information Title"]
            ?: structuredFields.values.firstOrNull()
            ?: fieldKey.ifBlank { sheetOrSection }
        val slug = titleCandidate.lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(48)
        return "$category.${slug.ifEmpty { "entry" }}"
    }

    private fun extractDateHint(fields: Map<String, String>, content: String): String {
        for ((k, v) in fields) {
            if (Regex("date|year|updated", RegexOption.IGNORE_CASE).containsMatchIn(k) && Regex("\\d{4}").containsMatchIn(v)) {
                return v.trim()
            }
        }
        return Regex("\\b(20\\d{2}(?:-\\d{2}(?:-\\d{2})?)?)\\b").find(content)?.groupValues?.get(1) ?: ""
    }
}
