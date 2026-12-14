package com.ankityadav.yadu.intelligence

import android.content.Context
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.memory.DecryptedMemoryItem
import com.ankityadav.yadu.memory.DocumentIngestionParser
import com.ankityadav.yadu.memory.KnowledgeDocumentDomain
import com.ankityadav.yadu.memory.KnowledgeRecordDomain
import com.ankityadav.yadu.memory.MemoryExtractionPure
import com.ankityadav.yadu.memory.PersonalKnowledgeEngine
import com.ankityadav.yadu.memory.PersonalMemoryEngine
import com.ankityadav.yadu.memory.UserProfileEntity
import com.ankityadav.yadu.memory.YaduDatabase
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

data class KnowledgeCitationDomain(
    val sourceLabel: String,
    val documentName: String,
    val worksheetOrSection: String,
    val rowNumber: Int,
    val category: String,
    val score: Double,
    val content: String
)

data class PersonalRagResultDomain(
    val matched: Boolean,
    val intent: String,
    val answerText: String,
    val speechText: String,
    val citations: List<KnowledgeCitationDomain>,
    val conflictsDetected: List<String>,
    val usedMemoryFallback: Boolean
)

/**
 * Pure JVM-testable offline Personal Knowledge RAG engine.
 * Supports:
 * - Strict profileScopeId isolation
 * - Exact SQL-like structured counts ("Mere kitne projects hain?", "How many skills?")
 * - Project technology aggregation
 * - TF-IDF + category-boosted retrieval with exact Source/Sheet/Row citations
 * - Conflict detection & recency preference via dateHint/updatedAt
 * - Safe Personal Memory fallback (without inventing missing facts)
 */
object PersonalRagPureEngine {

    private val stopWords = setOf(
        "what", "which", "kya", "hai", "hain", "mera", "meri", "mere", "mein", "kaun",
        "baare", "batao", "about", "tell", "have", "the", "are", "used", "hui", "with", "from"
    )

    fun formatCitation(rec: KnowledgeRecordDomain): String =
        "Source: ${rec.documentName} · Worksheet/Section: ${rec.worksheetOrSection} · Row: ${rec.rowNumber}"

    fun detectQueryCategories(lower: String): Set<String> {
        val cats = linkedSetOf<String>()
        if (Regex("\\b(education|qualification|college|university|degree|study|cgpa|course|school)\\b").containsMatchIn(lower)) {
            cats += "education"
            cats += "basic_profile"
        }
        if (Regex("\\b(skills?|tech\\s*stack|tools|languages?|programming|know|aata)\\b").containsMatchIn(lower)) {
            cats += "skills"
        }
        if (Regex("\\b(projects?|built|banaya|technologies|tech\\s*used|github)\\b").containsMatchIn(lower)) {
            cats += "projects"
        }
        if (Regex("\\b(work|experience|company|job|intern|career|salary|previous)\\b").containsMatchIn(lower)) {
            cats += "work_experience"
        }
        if (Regex("\\b(goals?|plans?|target|aim|banne|sapna|future)\\b").containsMatchIn(lower)) {
            cats += "goals_plans"
        }
        if (Regex("\\b(preferences?|prefer|style|habit|like|pasand)\\b").containsMatchIn(lower)) {
            cats += "preferences"
            cats += "basic_profile"
        }
        if (Regex("\\b(important|emergency|certificate|medical|blood|passport)\\b").containsMatchIn(lower)) {
            cats += "important_info"
        }
        if (Regex("\\b(name|naam|city|country|who am i|mere baare|about me|introduction|profession|profile|background|personal\\s+info(?:rmation)?|details|bio)\\b").containsMatchIn(lower)) {
            cats += "basic_profile"
        }
        if (Regex("\\bbackground\\b").containsMatchIn(lower)) {
            cats += "education"
            cats += "work_experience"
        }
        return cats
    }

    fun isPersonalQuestion(query: String): Boolean {
        val lower = query.lowercase(Locale.ENGLISH).trim()
        val asksAboutUser = Regex("\\b(my|mere|meri|mera|mujhe|me|about me|mere baare|i have|do i|what do you know)\\b")
            .containsMatchIn(lower) ||
            Regex("\\b(education qualification|work experience|current goal|previous work|skills list|kitne projects|how many projects|kitne skills|technologies use hui|technologies used)\\b")
                .containsMatchIn(lower)
        val startsWithAction = Regex("^(?:open|launch|start|kholo|call|dial|whatsapp|set timer|set alarm|flashlight|torch|volume|battery|solve|calculate|convert|weather|navigate)\\b")
            .containsMatchIn(lower)
        return asksAboutUser && !startsWithAction
    }

    fun query(
        query: String,
        profileScopeId: String,
        personalKnowledgeEnabled: Boolean,
        documents: List<KnowledgeDocumentDomain>,
        records: List<KnowledgeRecordDomain>,
        memories: List<DecryptedMemoryItem> = emptyList(),
        userProfile: UserProfileEntity? = null,
        memoryEnabled: Boolean = true,
        isHindi: Boolean = false
    ): PersonalRagResultDomain {
        if (!personalKnowledgeEnabled) {
            val msg = "Personal Knowledge Base is turned off in Settings."
            return PersonalRagResultDomain(false, "knowledge_disabled", msg, msg, emptyList(), emptyList(), false)
        }

        val enabledDocIds = documents
            .filter { it.profileScopeId == profileScopeId && it.enabled && it.status != "disabled" }
            .mapTo(mutableSetOf()) { it.id }

        val scopedRecords = records.filter {
            it.profileScopeId == profileScopeId && it.approved && it.enabled && it.documentId in enabledDocIds
        }

        val lower = query.lowercase(Locale.ENGLISH)
        val targetCats = detectQueryCategories(lower)

        // 1. Structured count queries
        if (Regex("\\b(how many|kitne|count|total)\\b").containsMatchIn(lower) &&
            Regex("\\b(projects?|skills?|goals?|jobs?|experiences?)\\b").containsMatchIn(lower)
        ) {
            val targetCat = when {
                Regex("\\bskills?\\b").containsMatchIn(lower) -> "skills"
                Regex("\\bgoals?\\b").containsMatchIn(lower) -> "goals_plans"
                Regex("\\b(jobs?|experiences?)\\b").containsMatchIn(lower) -> "work_experience"
                else -> "projects"
            }
            val matched = scopedRecords.filter { it.normalizedCategory == targetCat }
            if (matched.isNotEmpty()) {
                val names = matched.joinToString(", ") { it.entityTitle }
                val citations = matched.map {
                    KnowledgeCitationDomain(
                        sourceLabel = formatCitation(it),
                        documentName = it.documentName,
                        worksheetOrSection = it.worksheetOrSection,
                        rowNumber = it.rowNumber,
                        category = it.normalizedCategory,
                        score = 1.0,
                        content = it.content
                    )
                }
                val answer = if (isHindi) {
                    "Aapke Personal Knowledge Base mein ${matched.size} ${targetCat.replace('_', ' ')} records saved hain: $names. (${citations.first().sourceLabel})"
                } else {
                    "You have ${matched.size} ${targetCat.replace('_', ' ')} records in your Personal Knowledge Base: $names. (${citations.first().sourceLabel})"
                }
                return PersonalRagResultDomain(true, "knowledge_structured_count", answer, answer, citations, emptyList(), false)
            }
        }

        // 2. Project technologies aggregation
        if (Regex("\\b(technologies|tech|stack|tools)\\b").containsMatchIn(lower) &&
            Regex("\\b(projects?|use|used)\\b").containsMatchIn(lower)
        ) {
            val projRecs = scopedRecords.filter { it.normalizedCategory == "projects" }
            if (projRecs.isNotEmpty()) {
                val techSummaries = projRecs.joinToString(" ; ") { r ->
                    val tech = r.structuredFields["Technologies Used"]
                        ?: r.structuredFields["Technologies"]
                        ?: r.structuredFields["Tech Stack"]
                        ?: r.content
                    "${r.entityTitle}: $tech (${formatCitation(r)})"
                }
                val answer = if (isHindi) {
                    "Aapke projects mein ye technologies use hui hain: $techSummaries"
                } else {
                    "Technologies used across your projects: $techSummaries"
                }
                val citations = projRecs.map {
                    KnowledgeCitationDomain(formatCitation(it), it.documentName, it.worksheetOrSection, it.rowNumber, it.normalizedCategory, 0.98, it.content)
                }
                return PersonalRagResultDomain(true, "knowledge_project_technologies", answer, answer, citations, emptyList(), false)
            }
        }

        // 3. Semantic TF-IDF + category-boost retrieval
        val qTokens = DocumentIngestionParser.tokenize(query).filter { it !in stopWords }.toSet()
        val totalDocs = max(1, scopedRecords.size).toDouble()
        val docFreq = mutableMapOf<String, Int>()
        scopedRecords.forEach { rec ->
            rec.tokens.toSet().forEach { tok -> docFreq[tok] = (docFreq[tok] ?: 0) + 1 }
        }

        data class Scored(val rec: KnowledgeRecordDomain, val totalScore: Double, val lexicalScore: Double)

        val scored = scopedRecords.mapNotNull { rec ->
            val recTokens = rec.tokens.toSet()
            var tfidfOverlap = 0.0
            qTokens.forEach { qt ->
                if (qt in recTokens) {
                    val df = (docFreq[qt] ?: 1).toDouble()
                    tfidfOverlap += ln(1.0 + totalDocs / df)
                }
            }
            val normFactor = max(1.0, sqrt(max(1, qTokens.size).toDouble() * max(1, recTokens.size).toDouble()))
            val lexical = if (qTokens.isNotEmpty()) tfidfOverlap / normFactor else 0.0
            val catBoost = if (rec.normalizedCategory in targetCats) 0.55 else 0.0
            val recencyBoost = (rec.updatedAt.toDouble() / 1e15).coerceAtMost(0.05)
            val total = lexical + catBoost + recencyBoost
            if (total >= 0.35 || lexical > 0.14) Scored(rec, total, lexical) else null
        }.sortedWith { a, b ->
            val diff = b.totalScore - a.totalScore
            if (kotlin.math.abs(diff) > 0.05) {
                diff.compareTo(0.0)
            } else if (a.rec.dateHint != b.rec.dateHint) {
                b.rec.dateHint.compareTo(a.rec.dateHint)
            } else {
                b.rec.updatedAt.compareTo(a.rec.updatedAt)
            }
        }

        // Conflict detection across matching records sharing factKey
        val conflicts = mutableListOf<String>()
        scored.groupBy { it.rec.factKey }.forEach { (fk, group) ->
            if (group.size > 1) {
                val sortedLatest = group.map { it.rec }.sortedWith { a, b ->
                    val dCmp = b.dateHint.compareTo(a.dateHint)
                    if (dCmp != 0) dCmp else b.updatedAt.compareTo(a.updatedAt)
                }
                conflicts += "Multiple sources for \"$fk\": newest is [${formatCitation(sortedLatest[0])}] vs earlier [${formatCitation(sortedLatest[1])}]"
            }
        }

        if (scored.isNotEmpty()) {
            val top = scored.take(4)
            val citations = top.map {
                KnowledgeCitationDomain(
                    sourceLabel = formatCitation(it.rec),
                    documentName = it.rec.documentName,
                    worksheetOrSection = it.rec.worksheetOrSection,
                    rowNumber = it.rec.rowNumber,
                    category = it.rec.normalizedCategory,
                    score = kotlin.math.round(it.totalScore * 1000.0) / 1000.0,
                    content = it.rec.content
                )
            }
            val bullets = top.joinToString(" ; ") { "${it.rec.content} [${formatCitation(it.rec)}]" }
            val conflictNote = if (conflicts.isNotEmpty()) " Note: Conflicting entries found (${conflicts.first()})." else ""
            val answer = if (isHindi) {
                "Aapke Personal Knowledge Base ke mutabik: $bullets.$conflictNote"
            } else {
                "From your Personal Knowledge Base: $bullets.$conflictNote"
            }
            return PersonalRagResultDomain(true, "knowledge_rag_answer", answer, answer, citations, conflicts, false)
        }

        // 4. Optional Personal Memory fallback ONLY if relevant
        if (memoryEnabled) {
            val memHits = MemoryExtractionPure.retrieveRelevant(query, memories, 3).filter { m ->
                val mToks = DocumentIngestionParser.tokenize(m.content).toSet()
                qTokens.any { it in mToks }
            }
            if (memHits.isNotEmpty()) {
                val answer = "From Personal Memory (no matching uploaded file entry): ${memHits.joinToString(" ; ") { it.content }}"
                return PersonalRagResultDomain(true, "memory_rag_fallback", answer, answer, emptyList(), emptyList(), true)
            }
            if (userProfile != null && userProfile.name.isNotBlank() &&
                Regex("\\b(who am i|my name|mera naam|my profile)\\b").containsMatchIn(lower)
            ) {
                val roleNote = if (userProfile.role.isNotBlank()) " (${userProfile.role})" else ""
                val answer = "From Personal Profile: Name is ${userProfile.name}$roleNote."
                return PersonalRagResultDomain(true, "memory_rag_fallback", answer, answer, emptyList(), emptyList(), true)
            }
        }

        // 5. Never hallucinate missing details
        val missingMsg = if (isHindi) {
            "Is sawaal ke baare mein aapke Personal Knowledge Base mein koi saved jaankari nahi mili. Aap Settings -> Personal Yadu Customization mein updated Excel ya DOCX file upload kar sakte hain."
        } else {
            "I could not find this information in your Personal Knowledge Base. You can add it via Settings -> Personal Yadu Customization."
        }
        return PersonalRagResultDomain(false, "knowledge_not_found", missingMsg, missingMsg, emptyList(), emptyList(), false)
    }
}

class PersonalRagEngine(
    context: Context,
    private val knowledgeEngine: PersonalKnowledgeEngine = PersonalKnowledgeEngine(context),
    private val memoryEngine: PersonalMemoryEngine = PersonalMemoryEngine(context)
) {
    private val dao = YaduDatabase.getInstance(context).memoryDao()

    suspend fun hasDocumentsForScope(scopeId: String): Boolean =
        knowledgeEngine.getDocumentsOnce(scopeId).isNotEmpty()

    suspend fun answerQuestion(query: String, settings: YaduSettings, isHindi: Boolean): PersonalRagResultDomain {
        val scopeId = settings.activeProfileScopeId.ifBlank { "default" }
        val docs = knowledgeEngine.getDocumentsOnce(scopeId)
        val records = knowledgeEngine.getRecordsOnce(scopeId)
        val memories = if (settings.memoryEnabled) memoryEngine.retrieveRelevant(query, 8) else emptyList()
        val profile = if (settings.memoryEnabled) dao.getProfileOnce() else null

        return PersonalRagPureEngine.query(
            query = query,
            profileScopeId = scopeId,
            personalKnowledgeEnabled = settings.personalKnowledgeEnabled,
            documents = docs,
            records = records,
            memories = memories,
            userProfile = profile,
            memoryEnabled = settings.memoryEnabled,
            isHindi = isHindi
        )
    }
}
