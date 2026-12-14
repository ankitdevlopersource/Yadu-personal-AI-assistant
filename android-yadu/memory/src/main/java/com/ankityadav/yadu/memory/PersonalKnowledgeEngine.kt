package com.ankityadav.yadu.memory

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Encrypted on-device Personal Knowledge Base repository using Room + Android Keystore AES-256-GCM.
 * Enforces profile scope isolation, staged approval before persistence, cascade replacement/deletion,
 * and local token re-indexing.
 */
class PersonalKnowledgeEngine(context: Context) {

    private val dao = YaduDatabase.getInstance(context).memoryDao()

    fun observeDocuments(scopeId: String): Flow<List<KnowledgeDocumentDomain>> =
        dao.observeKnowledgeDocuments(scopeId).map { list -> list.map { it.toDomain() } }

    fun observeAllDocuments(): Flow<List<KnowledgeDocumentDomain>> =
        dao.observeAllKnowledgeDocuments().map { list -> list.map { it.toDomain() } }

    fun observeRecords(scopeId: String): Flow<List<KnowledgeRecordDomain>> =
        dao.observeKnowledgeRecords(scopeId).map { list -> list.map { it.toDomain() } }

    suspend fun getDocumentsOnce(scopeId: String): List<KnowledgeDocumentDomain> =
        dao.getEnabledKnowledgeDocumentsOnce(scopeId).map { it.toDomain() }

    suspend fun getRecordsOnce(scopeId: String): List<KnowledgeRecordDomain> =
        dao.getKnowledgeRecordsOnce(scopeId).map { it.toDomain() }

    suspend fun parseForPreview(
        fileName: String,
        bytes: ByteArray,
        profileScopeId: String,
        replacingDocumentId: String? = null
    ): ParsedKnowledgePreview {
        val existing = getRecordsOnce(profileScopeId)
        return DocumentIngestionParser.parseFile(
            fileName = fileName,
            bytes = bytes,
            profileScopeId = profileScopeId,
            existingRecords = existing,
            replacingDocumentId = replacingDocumentId
        )
    }

    suspend fun approveAndSave(
        preview: ParsedKnowledgePreview,
        selectedRecordIds: Set<String> = preview.records.mapTo(mutableSetOf()) { it.id },
        replacingDocumentId: String? = null
    ) {
        val chosen = preview.records.filter { it.id in selectedRecordIds }
        val finalDoc = preview.document.copy(recordCount = chosen.size)

        if (!replacingDocumentId.isNullOrBlank()) {
            dao.deleteKnowledgeRecordsByDocument(replacingDocumentId)
            dao.deleteKnowledgeDocument(replacingDocumentId)
        }
        dao.deleteKnowledgeRecordsByDocument(finalDoc.id)
        dao.upsertKnowledgeDocument(finalDoc.toEntity())
        if (chosen.isNotEmpty()) {
            dao.upsertKnowledgeRecords(chosen.map { it.toEntity() })
        }
    }

    suspend fun toggleDocumentEnabled(docId: String, enabled: Boolean) {
        val now = System.currentTimeMillis()
        dao.updateKnowledgeDocumentEnabled(docId, enabled, if (enabled) "indexed" else "disabled", now)
        dao.updateKnowledgeRecordsEnabledByDoc(docId, enabled, now)
    }

    suspend fun reprocessDocument(docId: String) {
        val now = System.currentTimeMillis()
        val recs = dao.getKnowledgeRecordsByDocumentOnce(docId).map { it.toDomain() }
        val reindexed = recs.map { rec ->
            val cat = DocumentIngestionParser.normalizeCategory(rec.worksheetOrSection, rec.content)
            val tags = (listOf(cat) + DocumentIngestionParser.tokenize(rec.worksheetOrSection) + DocumentIngestionParser.tokenize(rec.entityTitle)).distinct()
            val tokens = (DocumentIngestionParser.tokenize(rec.content) + DocumentIngestionParser.tokenize(rec.worksheetOrSection) + DocumentIngestionParser.tokenize(rec.fieldKey)).distinct()
            rec.copy(normalizedCategory = cat, tags = tags, tokens = tokens, updatedAt = now).toEntity()
        }
        if (reindexed.isNotEmpty()) {
            dao.upsertKnowledgeRecords(reindexed)
        }
        dao.updateKnowledgeDocumentIndexStatus(docId, "indexed", now)
    }

    suspend fun deleteDocument(docId: String, deleteDerivedRecords: Boolean = true) {
        dao.deleteKnowledgeDocument(docId)
        if (deleteDerivedRecords) {
            dao.deleteKnowledgeRecordsByDocument(docId)
        }
    }

    suspend fun deleteRecord(recordId: String, documentId: String) {
        dao.deleteKnowledgeRecordById(recordId)
        val remaining = dao.getKnowledgeRecordsByDocumentOnce(documentId).size
        dao.updateKnowledgeDocumentRecordCount(documentId, remaining, System.currentTimeMillis())
    }

    suspend fun rebuildIndex(profileScopeId: String) {
        val now = System.currentTimeMillis()
        val docs = dao.getEnabledKnowledgeDocumentsOnce(profileScopeId)
        val recs = dao.getKnowledgeRecordsOnce(profileScopeId).map { it.toDomain() }
        val updated = recs.map { rec ->
            val cat = DocumentIngestionParser.normalizeCategory(rec.worksheetOrSection, rec.content)
            val tags = (listOf(cat) + DocumentIngestionParser.tokenize(rec.worksheetOrSection) + DocumentIngestionParser.tokenize(rec.entityTitle)).distinct()
            val tokens = (DocumentIngestionParser.tokenize(rec.content) + DocumentIngestionParser.tokenize(rec.worksheetOrSection) + DocumentIngestionParser.tokenize(rec.fieldKey)).distinct()
            rec.copy(normalizedCategory = cat, tags = tags, tokens = tokens, updatedAt = now).toEntity()
        }
        if (updated.isNotEmpty()) {
            dao.upsertKnowledgeRecords(updated)
        }
        docs.forEach { d -> dao.updateKnowledgeDocumentIndexStatus(d.id, "indexed", now) }
    }

    suspend fun clearKnowledgeBase(profileScopeId: String) {
        dao.clearKnowledgeRecordsByScope(profileScopeId)
        dao.clearKnowledgeDocumentsByScope(profileScopeId)
    }

    private fun KnowledgeDocumentEntity.toDomain() = KnowledgeDocumentDomain(
        id = id,
        profileScopeId = profileScopeId,
        fileName = fileName,
        fileType = fileType,
        fileSizeBytes = fileSizeBytes,
        status = status,
        indexStatus = indexStatus,
        enabled = enabled,
        recordCount = recordCount,
        worksheetNames = worksheetNamesCsv.split("|").filter { it.isNotBlank() },
        uploadedAt = uploadedAt,
        updatedAt = updatedAt
    )

    private fun KnowledgeDocumentDomain.toEntity() = KnowledgeDocumentEntity(
        id = id,
        profileScopeId = profileScopeId,
        fileName = fileName,
        fileType = fileType,
        fileSizeBytes = fileSizeBytes,
        status = status,
        indexStatus = indexStatus,
        enabled = enabled,
        recordCount = recordCount,
        worksheetNamesCsv = worksheetNames.joinToString("|"),
        uploadedAt = uploadedAt,
        updatedAt = updatedAt
    )

    private fun KnowledgeRecordEntity.toDomain() = KnowledgeRecordDomain(
        id = id,
        profileScopeId = profileScopeId,
        documentId = documentId,
        documentName = documentName,
        fileType = fileType,
        worksheetOrSection = worksheetOrSection,
        rowNumber = rowNumber,
        fieldKey = fieldKey,
        factKey = factKey,
        normalizedCategory = normalizedCategory,
        entityTitle = entityTitle,
        content = KeystoreCryptoManager.decrypt(encryptedContent),
        structuredFields = DocumentIngestionParser.decodeFieldsMapJson(
            KeystoreCryptoManager.decrypt(encryptedFieldsJson)
        ),
        tags = tagsCsv.split("|").filter { it.isNotBlank() },
        tokens = tokensCsv.split("|").filter { it.isNotBlank() },
        dateHint = dateHint,
        approved = approved,
        enabled = enabled,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun KnowledgeRecordDomain.toEntity() = KnowledgeRecordEntity(
        id = id,
        profileScopeId = profileScopeId,
        documentId = documentId,
        documentName = documentName,
        fileType = fileType,
        worksheetOrSection = worksheetOrSection,
        rowNumber = rowNumber,
        fieldKey = fieldKey,
        factKey = factKey,
        normalizedCategory = normalizedCategory,
        entityTitle = entityTitle,
        encryptedContent = KeystoreCryptoManager.encrypt(content),
        encryptedFieldsJson = KeystoreCryptoManager.encrypt(
            DocumentIngestionParser.encodeFieldsMapJson(structuredFields)
        ),
        tagsCsv = tags.joinToString("|"),
        tokensCsv = tokens.joinToString("|"),
        dateHint = dateHint,
        approved = approved,
        enabled = enabled,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
