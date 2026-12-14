package com.ankityadav.yadu.memory

import android.content.Context
import kotlinx.coroutines.flow.Flow
import java.util.Locale

data class DeveloperKnowledgeMatch(
    val entryId: String,
    val question: String,
    val answer: String,
    val category: String,
    val language: String,
    val scope: String,
    val score: Double
)

/**
 * Pure local search & retrieval service over YaduDeveloperKnowledge.
 * Works both on-device via Room DAO and directly in JVM unit tests.
 */
object DeveloperKnowledgeSearchService {

    private val QUERY_TRIGGERS = listOf(
        "who developed", "who created", "who made", "who built", "who designed",
        "who founded", "founder", "creator", "developer", "ankit", "yadav",
        "kisne banaya", "kisne develop", "kisne shuru", "kaun hai", "kaun hain",
        "tumhe kisne", "tumhara creator", "yadu ai", "yadu ko kisne",
        "architecture", "technologies", "tech stack", "programming language",
        "vision", "future plan", "achievements", "education", "qualification",
        "college", "university", "degree", "technical skills", "skills kya",
        "offline or online", "offline hai ya online", "why was yadu", "purpose of yadu",
        "developer ke baare", "baare mein batao", "tell me about yadu",
        "डेवलपर", "किसने बनाया"
    )

    private val STOP_WORDS = setOf(
        "the", "is", "are", "was", "were", "a", "an", "of", "for", "to", "in",
        "on", "and", "or", "by", "about", "me", "tell", "can", "you", "your",
        "hai", "hain", "ka", "ki", "ke", "ko", "se", "mein", "me", "kya",
        "batao", "bataiye", "tum", "aap", "ne", "ye", "yeh"
    )

    fun isDeveloperKnowledgeQuery(rawInput: String): Boolean {
        val lower = rawInput.trim().lowercase(Locale.ENGLISH)
        if (lower.isEmpty()) return false
        // Do not hijack personal "my skills / my education / my projects" questions
        if (Regex("\\b(my|mere|meri|mera)\\s+(skills|education|projects|profile|resume|knowledge|playlist|music)\\b")
                .containsMatchIn(lower) && !lower.contains("ankit") && !lower.contains("developer") && !lower.contains("yadu ai")
        ) {
            return false
        }
        return QUERY_TRIGGERS.any { lower.contains(it) }
    }

    fun findBestMatch(
        query: String,
        entries: List<DeveloperKnowledgeEntity>,
        preferHindi: Boolean = false
    ): DeveloperKnowledgeMatch? {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return null

        val queryTokens = tokenize(normQuery)
        val wantsHindi = preferHindi || detectHindiOrHinglish(normQuery)

        var best: DeveloperKnowledgeMatch? = null
        for (entry in entries) {
            // Strict security/privacy boundary: only verified public developer knowledge is returned
            if (!entry.isVerified || !entry.isPublic || entry.scope != DeveloperKnowledgeCatalog.SCOPE_PUBLIC_DEVELOPER) {
                continue
            }
            val score = scoreEntry(normQuery, queryTokens, entry, wantsHindi)
            if (score >= 0.42 && (best == null || score > best.score)) {
                best = DeveloperKnowledgeMatch(
                    entryId = entry.id,
                    question = entry.question,
                    answer = entry.answer,
                    category = entry.category,
                    language = entry.language,
                    scope = entry.scope,
                    score = score
                )
            }
        }
        return best
    }

    fun seedsToEntities(nowMs: Long = System.currentTimeMillis()): List<DeveloperKnowledgeEntity> {
        return DeveloperKnowledgeCatalog.SEEDS.map { seed ->
            DeveloperKnowledgeEntity(
                id = seed.id,
                question = seed.question,
                alternativeQuestions = seed.alternativeQuestions.joinToString(" | "),
                answer = seed.answer,
                category = seed.category,
                language = seed.language,
                isVerified = seed.isVerified,
                isPublic = seed.isPublic,
                scope = DeveloperKnowledgeCatalog.SCOPE_PUBLIC_DEVELOPER,
                createdAt = nowMs,
                updatedAt = nowMs
            )
        }
    }

    private fun scoreEntry(
        normQuery: String,
        queryTokens: Set<String>,
        entry: DeveloperKnowledgeEntity,
        wantsHindi: Boolean
    ): Double {
        val candidates = buildList {
            add(entry.question)
            if (entry.alternativeQuestions.isNotBlank()) {
                entry.alternativeQuestions.split("|").forEach { alt ->
                    val clean = alt.trim()
                    if (clean.isNotEmpty()) add(clean)
                }
            }
        }

        var maxSim = 0.0
        for (cand in candidates) {
            val normCand = normalize(cand)
            if (normCand == normQuery) {
                maxSim = 1.0
                break
            }
            if (normCand.isNotEmpty() && (normQuery.contains(normCand) || normCand.contains(normQuery))) {
                val lenRatio = minOf(normCand.length, normQuery.length).toDouble() /
                    maxOf(normCand.length, normQuery.length).toDouble()
                maxSim = maxOf(maxSim, 0.72 + 0.23 * lenRatio)
            }
            val candTokens = tokenize(normCand)
            if (queryTokens.isNotEmpty() && candTokens.isNotEmpty()) {
                val overlap = queryTokens.intersect(candTokens).size.toDouble()
                val denom = maxOf(queryTokens.size, candTokens.size).toDouble()
                val jaccard = overlap / (queryTokens.size + candTokens.size - overlap).coerceAtLeast(1.0)
                val recall = overlap / queryTokens.size.toDouble()
                val tokenScore = 0.55 * (overlap / denom) + 0.30 * recall + 0.15 * jaccard
                maxSim = maxOf(maxSim, tokenScore)
            }
        }

        // Category boost for key concepts
        val catLower = entry.category.lowercase(Locale.ENGLISH)
        var bonus = 0.0
        if (normQuery.contains("ankit") && catLower.contains("ankit")) bonus += 0.08
        if ((normQuery.contains("education") || normQuery.contains("college") || normQuery.contains("degree") || normQuery.contains("padhai")) && catLower == "education") bonus += 0.12
        if ((normQuery.contains("skill") || normQuery.contains("tech")) && catLower == "technical skills") bonus += 0.08
        if (normQuery.contains("language") && catLower == "programming languages") bonus += 0.10
        if (normQuery.contains("achievement") && catLower == "achievements") bonus += 0.10
        if ((normQuery.contains("vision") || normQuery.contains("future")) && catLower == "vision and future plans") bonus += 0.10
        if ((normQuery.contains("architecture") || normQuery.contains("offline") || normQuery.contains("online")) && catLower == "technology and architecture") bonus += 0.10

        val isEntryHindi = entry.language == "hi" || entry.language == "hinglish"
        val langBonus = if (wantsHindi == isEntryHindi) 0.06 else 0.0

        return maxSim + bonus + langBonus
    }

    private fun detectHindiOrHinglish(text: String): Boolean {
        if (Regex("[\\u0900-\\u097F]").containsMatchIn(text)) return true
        return Regex("\\b(tumhe|tumhara|kisne|kaun|kya|batao|baare|mein|banaya|kiya|kyun|hain|hai|kaise|kaunse)\\b")
            .containsMatchIn(text)
    }

    private fun normalize(text: String): String {
        return text.trim()
            .lowercase(Locale.ENGLISH)
            .replace(Regex("[?!.,;:\"'()\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun tokenize(norm: String): Set<String> {
        return norm.split(" ")
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }
}

class DeveloperKnowledgeRepository(context: Context) {
    private val dao = YaduDatabase.getInstance(context).memoryDao()

    fun observeAll(): Flow<List<DeveloperKnowledgeEntity>> = dao.observeDeveloperKnowledge()

    suspend fun ensureSeeded() {
        val existingCount = dao.getDeveloperKnowledgeCount()
        val seeds = DeveloperKnowledgeSearchService.seedsToEntities()
        if (existingCount < seeds.size) {
            dao.upsertDeveloperKnowledgeAll(seeds)
        }
    }

    suspend fun getAllVerifiedPublic(): List<DeveloperKnowledgeEntity> {
        ensureSeeded()
        return dao.getVerifiedPublicDeveloperKnowledgeOnce(DeveloperKnowledgeCatalog.SCOPE_PUBLIC_DEVELOPER)
    }

    suspend fun getByCategory(category: String): List<DeveloperKnowledgeEntity> {
        ensureSeeded()
        return dao.getDeveloperKnowledgeByCategoryOnce(category)
    }

    suspend fun searchRaw(query: String): List<DeveloperKnowledgeEntity> {
        ensureSeeded()
        return dao.searchDeveloperKnowledge("%${query.trim()}%")
    }
}

class DeveloperKnowledgeEngine(
    context: Context,
    private val repository: DeveloperKnowledgeRepository = DeveloperKnowledgeRepository(context)
) {
    suspend fun ensureReady() {
        repository.ensureSeeded()
    }

    suspend fun answerQuestion(query: String, preferHindi: Boolean = false): DeveloperKnowledgeMatch? {
        if (!DeveloperKnowledgeSearchService.isDeveloperKnowledgeQuery(query)) {
            return null
        }
        val entries = repository.getAllVerifiedPublic()
        return DeveloperKnowledgeSearchService.findBestMatch(query, entries, preferHindi)
    }
}
