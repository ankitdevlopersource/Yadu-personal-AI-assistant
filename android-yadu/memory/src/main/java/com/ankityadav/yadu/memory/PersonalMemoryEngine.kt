package com.ankityadav.yadu.memory

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.sqrt

data class DecryptedMemoryItem(
    val id: String,
    val category: String,
    val key: String,
    val content: String,
    val confidence: Float,
    val relevanceScore: Float,
    val sensitive: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Local-first Personal Memory Engine for Android.
 * Supports 6 memory categories (profile, conversation, knowledge, behavior, task, episodic),
 * Keystore AES-GCM encryption, deduplication, conflict detection, permission-gated suggestions,
 * semantic keyword-overlap retrieval, and optional Owner Preset (Ankit) initialization.
 */
class PersonalMemoryEngine(context: Context) {

    private val dao = YaduDatabase.getInstance(context).memoryDao()

    val profileFlow: Flow<UserProfileEntity?> = dao.observeProfile()

    val memoriesFlow: Flow<List<DecryptedMemoryItem>> = dao.observePersonalMemories().map { list ->
        list.map { it.toDecrypted() }
    }

    val pendingSuggestionsFlow: Flow<List<PendingMemoryEntity>> = dao.observePendingMemories()

    suspend fun saveProfile(profile: UserProfileEntity) {
        dao.upsertProfile(profile.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun installAnkitOwnerPreset() {
        val now = System.currentTimeMillis()
        dao.upsertProfile(
            UserProfileEntity(
                id = 1,
                name = "Ankit",
                role = "Computer Science Engineering Student & AI/Full-Stack Builder",
                skillsCsv = "Python, JavaScript, C++, DSA, React, Node.js, ML/AI, Data Analytics, SQL, Excel, Power BI, Arduino & Robotics",
                projectsCsv = "Spark KHOJ, Health Heaven, YADU AI, Arduino & IoT Builds",
                learningFocusCsv = "Local AI Systems, System Design, DSA, Full-Stack Architecture",
                preferredLanguage = "hi",
                preferredStyle = "Hinglish, practical step-by-step explanations with core logic and working code",
                isOwnerPreset = true,
                updatedAt = now
            )
        )
        val presets = listOf(
            DecryptedMemoryItem(
                id = "mem-owner-profile",
                category = "profile",
                key = "user.identity",
                content = "User is Ankit, a Computer Science engineering student building practical software and robotics systems.",
                confidence = 0.98f,
                relevanceScore = 0.96f,
                sensitive = false,
                createdAt = now,
                updatedAt = now
            ),
            DecryptedMemoryItem(
                id = "mem-owner-skills",
                category = "knowledge",
                key = "user.tech_stack",
                content = "Skills: Python, JavaScript, C++, DSA, React, Node.js, ML/AI, Data Analytics, SQL, Excel, Power BI, Arduino and robotics.",
                confidence = 0.97f,
                relevanceScore = 0.94f,
                sensitive = false,
                createdAt = now,
                updatedAt = now
            ),
            DecryptedMemoryItem(
                id = "mem-owner-projects",
                category = "episodic",
                key = "user.projects",
                content = "Active engineering projects: Spark KHOJ, Health Heaven, YADU AI, and Arduino/IoT experiments.",
                confidence = 0.96f,
                relevanceScore = 0.92f,
                sensitive = false,
                createdAt = now,
                updatedAt = now
            ),
            DecryptedMemoryItem(
                id = "mem-owner-behavior",
                category = "behavior",
                key = "user.explanation_style",
                content = "Prefers practical step-by-step Hinglish explanations focused on core logic and working code.",
                confidence = 0.98f,
                relevanceScore = 0.95f,
                sensitive = false,
                createdAt = now,
                updatedAt = now
            )
        )
        presets.forEach { saveDecryptedMemory(it) }
    }

    suspend fun resetProfileToFresh() {
        dao.upsertProfile(UserProfileEntity(id = 1, updatedAt = System.currentTimeMillis()))
    }

    suspend fun saveDecryptedMemory(item: DecryptedMemoryItem) {
        val cipherText = KeystoreCryptoManager.encrypt(item.content)
        dao.upsertPersonalMemory(
            PersonalMemoryEntity(
                id = item.id,
                category = item.category,
                memoryKey = item.key,
                encryptedContent = cipherText,
                confidence = item.confidence,
                relevanceScore = item.relevanceScore,
                sensitive = item.sensitive,
                createdAt = item.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(id: String) {
        dao.deletePersonalMemory(id)
    }

    suspend fun approvePending(suggestion: PendingMemoryEntity) {
        suggestion.conflictWithId?.let { dao.deletePersonalMemory(it) }
        saveDecryptedMemory(
            DecryptedMemoryItem(
                id = "mem-${UUID.randomUUID()}",
                category = suggestion.category,
                key = suggestion.memoryKey,
                content = suggestion.content,
                confidence = suggestion.confidence,
                relevanceScore = 0.85f,
                sensitive = suggestion.sensitive,
                createdAt = suggestion.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.deletePendingMemory(suggestion.id)
    }

    suspend fun rejectPending(id: String) {
        dao.deletePendingMemory(id)
    }

    suspend fun clearAllPersonalData() {
        dao.clearPersonalMemories()
        dao.clearPendingMemories()
        dao.clearHistory()
        resetProfileToFresh()
    }

    suspend fun processTurnForMemory(rawTurn: String, memoryEnabled: Boolean) {
        if (!memoryEnabled) return
        val existing = dao.getPersonalMemoriesOnce().map { it.toDecrypted() }
        val analysis = MemoryExtractionPure.analyzeTurn(rawTurn, existing)
        analysis.autoSaved.forEach { saveDecryptedMemory(it) }
        analysis.pending.forEach { dao.upsertPendingMemory(it) }
    }

    suspend fun retrieveRelevant(query: String, limit: Int = 4): List<DecryptedMemoryItem> {
        val all = dao.getPersonalMemoriesOnce().map { it.toDecrypted() }
        return MemoryExtractionPure.retrieveRelevant(query, all, limit)
    }

    suspend fun exportEncryptedOrPlainJson(encryptExport: Boolean = false): String {
        val profile = dao.getProfileOnce()
        val memories = dao.getPersonalMemoriesOnce().map { it.toDecrypted() }
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("encrypted", encryptExport)
        val memArr = JSONArray()
        memories.forEach { m ->
            memArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("category", m.category)
                    .put("key", m.key)
                    .put("content", m.content)
                    .put("confidence", m.confidence)
                    .put("sensitive", m.sensitive)
            )
        }
        root.put("memories", memArr)
        if (profile != null) {
            root.put(
                "profile",
                JSONObject()
                    .put("name", profile.name)
                    .put("role", profile.role)
                    .put("skillsCsv", profile.skillsCsv)
                    .put("projectsCsv", profile.projectsCsv)
                    .put("preferredLanguage", profile.preferredLanguage)
                    .put("preferredStyle", profile.preferredStyle)
            )
        }
        val raw = root.toString(2)
        return if (encryptExport) KeystoreCryptoManager.encrypt(raw) else raw
    }

    private fun PersonalMemoryEntity.toDecrypted(): DecryptedMemoryItem = DecryptedMemoryItem(
        id = id,
        category = category,
        key = memoryKey,
        content = KeystoreCryptoManager.decrypt(encryptedContent),
        confidence = confidence,
        relevanceScore = relevanceScore,
        sensitive = sensitive,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

/**
 * Pure JVM-testable memory extraction, deduplication, conflict detection, and retrieval logic.
 */
object MemoryExtractionPure {

    data class AnalysisOutcome(
        val autoSaved: List<DecryptedMemoryItem>,
        val pending: List<PendingMemoryEntity>,
        val ignoredEphemeral: Boolean
    )

    private val ephemeralRegex = listOf(
        Regex("^(hi|hello|hey|namaste|ok|okay|yes|no|haan|nahi|thanks|thank you|stop|cancel)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(weather|mausam|time|date|samay|battery|flashlight|torch|volume|open youtube|open chrome)\\b", RegexOption.IGNORE_CASE)
    )

    fun tokenize(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }

    fun jaccardSimilarity(a: String, b: String): Double {
        val sa = tokenize(a).toSet()
        val sb = tokenize(b).toSet()
        if (sa.isEmpty() || sb.isEmpty()) return 0.0
        val inter = sa.intersect(sb).size
        return inter.toDouble() / (sa.size + sb.size - inter).toDouble()
    }

    fun analyzeTurn(rawTurn: String, existing: List<DecryptedMemoryItem>): AnalysisOutcome {
        val trimmed = rawTurn.trim()
        if (trimmed.length < 6 || ephemeralRegex.any { it.containsMatchIn(trimmed) }) {
            return AnalysisOutcome(emptyList(), emptyList(), ignoredEphemeral = true)
        }

        data class Cand(
            val category: String,
            val key: String,
            val content: String,
            val confidence: Float,
            val sensitive: Boolean,
            val reason: String
        )

        val candidates = mutableListOf<Cand>()

        Regex("(?:my\\s+name\\s+is|mera\\s+naam)\\s+([a-zA-Z\\s]{2,24}?)(?:\\s+hai|[.,!]|$)", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                candidates += Cand(
                    category = "profile",
                    key = "user.name",
                    content = "User's name is ${m.groupValues[1].trim()}.",
                    confidence = 0.94f,
                    sensitive = false,
                    reason = "Explicit user name declaration"
                )
            }

        Regex("(?:remember\\s+that|remember|yaad\\s+rakhna\\s+ki|yaad\\s+rakhna)\\s+(.+)", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val fact = m.groupValues[1].trim()
                val sensitive = Regex("\\b(password|pin|otp|bank|card|aadhaar|pan|address|salary|medical|health)\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(fact)
                candidates += Cand(
                    category = if (sensitive) "profile" else "knowledge",
                    key = "note.${tokenize(fact).take(3).joinToString("_").ifEmpty { "fact" }}",
                    content = fact,
                    confidence = if (sensitive) 0.72f else 0.9f,
                    sensitive = sensitive,
                    reason = if (sensitive) "Sensitive details require explicit permission" else "User explicitly asked to remember"
                )
            }

        if (Regex("\\b(prefer|always\\s+explain|explain\\s+in|hinglish|english\\s+only|step\\s+by\\s+step|short\\s+answers)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(trimmed)
        ) {
            candidates += Cand(
                category = "behavior",
                key = "user.style_preference",
                content = "Communication preference: $trimmed",
                confidence = 0.86f,
                sensitive = false,
                reason = "Detected communication/learning preference"
            )
        }

        Regex("(?:i\\s+am\\s+building|working\\s+on|my\\s+project\\s+is|learning|preparing\\s+for)\\s+(.+)", RegexOption.IGNORE_CASE)
            .find(trimmed)?.let { m ->
                val subj = m.groupValues[1].trim()
                candidates += Cand(
                    category = "episodic",
                    key = "project.${tokenize(subj).take(3).joinToString("_").ifEmpty { "work" }}",
                    content = "Working on / learning: $subj",
                    confidence = 0.81f,
                    sensitive = false,
                    reason = "Detected active project or learning focus"
                )
            }

        val now = System.currentTimeMillis()
        val autoSaved = mutableListOf<DecryptedMemoryItem>()
        val pending = mutableListOf<PendingMemoryEntity>()

        for (c in candidates) {
            val duplicate = existing.any { jaccardSimilarity(it.content, c.content) >= 0.82 }
            if (duplicate) continue
            val conflict = existing.firstOrNull { it.key == c.key && jaccardSimilarity(it.content, c.content) < 0.75 }
            if (c.sensitive || c.confidence < 0.84f || conflict != null) {
                pending += PendingMemoryEntity(
                    id = "memsug-${UUID.randomUUID()}",
                    category = c.category,
                    memoryKey = c.key,
                    content = c.content,
                    confidence = c.confidence,
                    sensitive = c.sensitive,
                    reason = if (conflict != null) "Conflicts with saved memory: ${conflict.content}" else c.reason,
                    conflictWithId = conflict?.id,
                    createdAt = now
                )
            } else {
                autoSaved += DecryptedMemoryItem(
                    id = "mem-${UUID.randomUUID()}",
                    category = c.category,
                    key = c.key,
                    content = c.content,
                    confidence = c.confidence,
                    relevanceScore = 0.85f,
                    sensitive = false,
                    createdAt = now,
                    updatedAt = now
                )
            }
        }
        return AnalysisOutcome(autoSaved, pending, ignoredEphemeral = false)
    }

    fun retrieveRelevant(query: String, all: List<DecryptedMemoryItem>, limit: Int = 4): List<DecryptedMemoryItem> {
        val qTokens = tokenize(query).toSet()
        return all.sortedByDescending { item ->
            val mTokens = tokenize("${item.key} ${item.content}")
            val overlap = mTokens.count { it in qTokens }
            val lexical = if (qTokens.isNotEmpty()) {
                overlap.toDouble() / sqrt(qTokens.size.toDouble() * mTokens.size.coerceAtLeast(1).toDouble())
            } else 0.0
            val catBoost = if (item.category == "profile" || item.category == "behavior") 0.2 else 0.0
            lexical * 0.65 + item.confidence * 0.2 + item.relevanceScore * 0.15 + catBoost
        }.take(limit)
    }
}
