package com.ankityadav.yadu.intelligence

import com.ankityadav.yadu.memory.DocumentIngestionParser
import com.ankityadav.yadu.memory.KnowledgeRecordDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class PersonalRagEngineTest {

    private fun buildSampleRecords(): Pair<List<com.ankityadav.yadu.memory.KnowledgeDocumentDomain>, List<KnowledgeRecordDomain>> {
        val docs = mutableListOf<com.ankityadav.yadu.memory.KnowledgeDocumentDomain>()
        val recs = mutableListOf<KnowledgeRecordDomain>()

        val eduCsv = """
            Institution,Course,Specialization,Start Year,End Year,Status,Achievements
            NIT Patna,B.Tech,Computer Science & Engineering,2022,2026,Ongoing,CGPA 8.9
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val p1 = DocumentIngestionParser.parseFile("Education.csv", eduCsv, "default", now = 1000L)
        docs += p1.document; recs += p1.records

        val projCsv = """
            Project Name,Project Description,Technologies Used,Role,Current Status
            YADU AI,Offline personal assistant,Kotlin Jetpack Compose Room Vosk,Lead Developer,Active
            Health Heaven,Personal wellness tracker,React TypeScript Node.js,Full-Stack Developer,Completed
            Spark KHOJ,Campus discovery network,Python FastAPI PostgreSQL,Backend Lead,Active
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val p2 = DocumentIngestionParser.parseFile("Projects.csv", projCsv, "default", now = 2000L)
        docs += p2.document; recs += p2.records

        val goalCsv = """
            Goal,Category,Target Timeline,Priority,Current Progress
            Crack Principal AI Architect role and ship offline-first apps,Career,2026-12,High,In Progress
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val p3 = DocumentIngestionParser.parseFile("Goals and Plans.csv", goalCsv, "default", now = 3000L)
        docs += p3.document; recs += p3.records

        val workCsv = """
            Company,Job Title,Responsibilities,Start Date,End Date
            Apex Systems,Android Developer Intern,Built Jetpack Compose voice modules,2025-05,2025-08
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val p4 = DocumentIngestionParser.parseFile("Work Experience.csv", workCsv, "default", now = 4000L)
        docs += p4.document; recs += p4.records

        return docs to recs
    }

    @Test
    fun `answers structured counts, project technologies, education, goals and work experience with citations`() {
        val (docs, recs) = buildSampleRecords()

        val edu = PersonalRagPureEngine.query("Yadu, meri education qualification kya hai?", "default", true, docs, recs, isHindi = true)
        assertTrue(edu.matched)
        assertTrue(edu.answerText.contains("NIT Patna"))
        assertTrue(edu.answerText.contains("Source: Education.csv"))

        val count = PersonalRagPureEngine.query("Mere kitne projects hain?", "default", true, docs, recs, isHindi = true)
        assertTrue(count.matched)
        assertEquals("knowledge_structured_count", count.intent)
        assertTrue(count.answerText.contains("3"))

        val tech = PersonalRagPureEngine.query("Mere projects mein kaun-kaun si technologies use hui hain?", "default", true, docs, recs, isHindi = true)
        assertTrue(tech.matched)
        assertEquals("knowledge_project_technologies", tech.intent)
        assertTrue(tech.answerText.contains("Kotlin Jetpack Compose Room Vosk"))

        val goal = PersonalRagPureEngine.query("Mera current goal kya hai?", "default", true, docs, recs, isHindi = true)
        assertTrue(goal.matched)
        assertTrue(goal.answerText.contains("Principal AI Architect"))

        val work = PersonalRagPureEngine.query("Tell me about my previous work experience", "default", true, docs, recs)
        assertTrue(work.matched)
        assertTrue(work.answerText.contains("Apex Systems"))
    }

    @Test
    fun `never hallucinates missing personal facts and enforces profile scope isolation`() {
        val (docs, recs) = buildSampleRecords()

        val missing = PersonalRagPureEngine.query("What is my passport number?", "default", true, docs, recs)
        assertFalse(missing.matched)
        assertEquals("knowledge_not_found", missing.intent)
        assertTrue(missing.answerText.contains("could not find"))

        // Scope user_b must NOT read default profile records
        val isolated = PersonalRagPureEngine.query("What is my education qualification?", "user_b", true, docs, recs)
        assertFalse(isolated.matched)
        assertEquals("knowledge_not_found", isolated.intent)
    }

    @Test
    fun `prefers newer dated update and flags conflicting records`() {
        val oldCsv = "Field,Value,Updated Date\nCity,Jaipur,2024-01-10".toByteArray(StandardCharsets.UTF_8)
        val newCsv = "Field,Value,Updated Date\nCity,Bengaluru,2026-09-15".toByteArray(StandardCharsets.UTF_8)
        val pOld = DocumentIngestionParser.parseFile("Basic Profile.csv", oldCsv, "default", now = 1000L)
        val pNew = DocumentIngestionParser.parseFile("Basic Profile.csv", newCsv, "default", existingRecords = pOld.records, now = 2000L)

        val docs = listOf(pOld.document, pNew.document)
        val recs = pOld.records + pNew.records

        val ans = PersonalRagPureEngine.query("What is my current city?", "default", true, docs, recs)
        assertTrue(ans.matched)
        assertTrue(ans.answerText.contains("Bengaluru"))
        assertTrue(ans.conflictsDetected.isNotEmpty())
    }
}
