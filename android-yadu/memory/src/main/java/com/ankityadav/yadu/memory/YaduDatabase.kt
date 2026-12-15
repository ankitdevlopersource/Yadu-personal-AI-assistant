package com.ankityadav.yadu.memory

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val message: String,
    val intent: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val completed: Boolean = false
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val triggerPhrase: String,
    val actionsJson: String,
    val enabled: Boolean = true
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val role: String = "",
    val skillsCsv: String = "",
    val projectsCsv: String = "",
    val learningFocusCsv: String = "",
    val preferredLanguage: String = "auto",
    val preferredStyle: String = "Practical step-by-step",
    val isOwnerPreset: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "personal_memories")
data class PersonalMemoryEntity(
    @PrimaryKey val id: String,
    val category: String, // profile, conversation, knowledge, behavior, task, episodic
    val memoryKey: String,
    val encryptedContent: String,
    val confidence: Float,
    val relevanceScore: Float,
    val sensitive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_memories")
data class PendingMemoryEntity(
    @PrimaryKey val id: String,
    val category: String,
    val memoryKey: String,
    val content: String,
    val confidence: Float,
    val sensitive: Boolean,
    val reason: String,
    val conflictWithId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "trusted_contacts")
data class TrustedContactEntity(
    @PrimaryKey val id: String,
    val name: String,
    val nickname: String = "",
    val phone: String,
    val hasWhatsApp: Boolean = true,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "personal_alarms")
data class PersonalAlarmEntity(
    @PrimaryKey val id: String,
    val hour: Int,
    val minute: Int,
    val label: String,
    val category: String = "wakeup", // wakeup, sleep, study, work, announcement
    val daysCsv: String = "0,1,2,3,4,5,6",
    val repeatDaily: Boolean = true,
    val customVoiceMessage: String = "",
    val snoozeMinutes: Int = 5,
    val volume: Int = 85,
    val speechRate: Float = 1.0f,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val sizeMb: Int,
    val minRamMb: Int,
    val quantization: String,
    val localFilePath: String = "",
    val sha256: String = "",
    val downloaded: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge_documents")
data class KnowledgeDocumentEntity(
    @PrimaryKey val id: String,
    val profileScopeId: String = "default",
    val fileName: String,
    val fileType: String, // xlsx, csv, docx, txt, pdf
    val fileSizeBytes: Long,
    val status: String = "indexed", // indexed, error, disabled
    val indexStatus: String = "indexed", // indexed, stale, pending
    val enabled: Boolean = true,
    val recordCount: Int = 0,
    val worksheetNamesCsv: String = "",
    val errorMessage: String = "",
    val uploadedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge_records")
data class KnowledgeRecordEntity(
    @PrimaryKey val id: String,
    val profileScopeId: String = "default",
    val documentId: String,
    val documentName: String,
    val fileType: String,
    val worksheetOrSection: String,
    val rowNumber: Int,
    val fieldKey: String,
    val factKey: String,
    val normalizedCategory: String,
    val entityTitle: String,
    val encryptedContent: String,
    val encryptedFieldsJson: String,
    val tagsCsv: String,
    val tokensCsv: String,
    val dateHint: String = "",
    val approved: Boolean = true,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "developer_knowledge")
data class DeveloperKnowledgeEntity(
    @PrimaryKey val id: String,
    val question: String,
    val alternativeQuestions: String,
    val answer: String,
    val category: String,
    val language: String,
    val isVerified: Boolean = true,
    val isPublic: Boolean = true,
    val scope: String = "PUBLIC_DEVELOPER_KNOWLEDGE",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "spotify_settings")
data class SpotifySettingsEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val playlistUrl: String,
    val playlistUri: String,
    val playlistId: String,
    val playlistName: String = "",
    val isDefault: Boolean = false,
    val isEnabled: Boolean = true,
    val connectionStatus: String = "DISCONNECTED",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automation_tasks")
data class AutomationTaskEntity(
    @PrimaryKey val id: String,
    val rawCommand: String,
    val normalizedIntent: String,
    val targetApp: String,
    val status: String,
    val planSummary: String,
    val stepCount: Int,
    val completedSteps: Int,
    val errorDetail: String = "",
    val logsSummary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automation_shortcuts")
data class AutomationShortcutEntity(
    @PrimaryKey val id: String,
    val triggerPhrase: String,
    val normalizedIntent: String,
    val targetPackage: String,
    val preferredLabel: String,
    val usageCount: Int = 1,
    val lastSucceededAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface YaduMemoryDao {
    @Query("SELECT * FROM conversations ORDER BY timestamp DESC LIMIT 200")
    fun observeHistory(): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(item: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    @Query("DELETE FROM conversations")
    suspend fun clearHistory()

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    // Profile
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1")
    suspend fun getProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    // Personal Memory (6 categories)
    @Query("SELECT * FROM personal_memories ORDER BY updatedAt DESC")
    fun observePersonalMemories(): Flow<List<PersonalMemoryEntity>>

    @Query("SELECT * FROM personal_memories ORDER BY updatedAt DESC")
    suspend fun getPersonalMemoriesOnce(): List<PersonalMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPersonalMemory(item: PersonalMemoryEntity)

    @Query("DELETE FROM personal_memories WHERE id = :id")
    suspend fun deletePersonalMemory(id: String)

    @Query("DELETE FROM personal_memories")
    suspend fun clearPersonalMemories()

    // Pending Memory Suggestions
    @Query("SELECT * FROM pending_memories ORDER BY createdAt DESC")
    fun observePendingMemories(): Flow<List<PendingMemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingMemory(item: PendingMemoryEntity)

    @Query("DELETE FROM pending_memories WHERE id = :id")
    suspend fun deletePendingMemory(id: String)

    @Query("DELETE FROM pending_memories")
    suspend fun clearPendingMemories()

    // Trusted Contacts
    @Query("SELECT * FROM trusted_contacts ORDER BY name ASC")
    fun observeTrustedContacts(): Flow<List<TrustedContactEntity>>

    @Query("SELECT * FROM trusted_contacts WHERE enabled = 1 ORDER BY name ASC")
    suspend fun getEnabledTrustedContactsOnce(): List<TrustedContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrustedContact(contact: TrustedContactEntity)

    @Query("DELETE FROM trusted_contacts WHERE id = :id")
    suspend fun deleteTrustedContact(id: String)

    // Personal Alarms & Routines
    @Query("SELECT * FROM personal_alarms ORDER BY hour ASC, minute ASC")
    fun observePersonalAlarms(): Flow<List<PersonalAlarmEntity>>

    @Query("SELECT * FROM personal_alarms WHERE enabled = 1")
    suspend fun getEnabledAlarmsOnce(): List<PersonalAlarmEntity>

    @Query("SELECT * FROM personal_alarms WHERE id = :id")
    suspend fun getAlarmById(id: String): PersonalAlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlarm(alarm: PersonalAlarmEntity)

    @Query("DELETE FROM personal_alarms WHERE id = :id")
    suspend fun deleteAlarm(id: String)

    // Local Offline Models
    @Query("SELECT * FROM local_models ORDER BY sizeMb ASC")
    fun observeLocalModels(): Flow<List<LocalModelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalModel(model: LocalModelEntity)

    @Query("DELETE FROM local_models WHERE id = :id")
    suspend fun deleteLocalModel(id: String)

    // Personal Knowledge Base Documents & Records
    @Query("SELECT * FROM knowledge_documents WHERE profileScopeId = :scopeId ORDER BY uploadedAt DESC")
    fun observeKnowledgeDocuments(scopeId: String): Flow<List<KnowledgeDocumentEntity>>

    @Query("SELECT * FROM knowledge_documents ORDER BY uploadedAt DESC")
    fun observeAllKnowledgeDocuments(): Flow<List<KnowledgeDocumentEntity>>

    @Query("SELECT * FROM knowledge_documents WHERE profileScopeId = :scopeId AND enabled = 1")
    suspend fun getEnabledKnowledgeDocumentsOnce(scopeId: String): List<KnowledgeDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledgeDocument(doc: KnowledgeDocumentEntity)

    @Query("UPDATE knowledge_documents SET enabled = :enabled, status = :status, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun updateKnowledgeDocumentEnabled(docId: String, enabled: Boolean, status: String, updatedAt: Long)

    @Query("UPDATE knowledge_documents SET indexStatus = :indexStatus, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun updateKnowledgeDocumentIndexStatus(docId: String, indexStatus: String, updatedAt: Long)

    @Query("UPDATE knowledge_documents SET recordCount = :count, updatedAt = :updatedAt WHERE id = :docId")
    suspend fun updateKnowledgeDocumentRecordCount(docId: String, count: Int, updatedAt: Long)

    @Query("DELETE FROM knowledge_documents WHERE id = :docId")
    suspend fun deleteKnowledgeDocument(docId: String)

    @Query("DELETE FROM knowledge_documents WHERE profileScopeId = :scopeId")
    suspend fun clearKnowledgeDocumentsByScope(scopeId: String)

    @Query("SELECT * FROM knowledge_records WHERE profileScopeId = :scopeId ORDER BY updatedAt DESC")
    fun observeKnowledgeRecords(scopeId: String): Flow<List<KnowledgeRecordEntity>>

    @Query("SELECT * FROM knowledge_records WHERE profileScopeId = :scopeId ORDER BY updatedAt DESC")
    suspend fun getKnowledgeRecordsOnce(scopeId: String): List<KnowledgeRecordEntity>

    @Query("SELECT * FROM knowledge_records WHERE documentId = :docId")
    suspend fun getKnowledgeRecordsByDocumentOnce(docId: String): List<KnowledgeRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledgeRecords(records: List<KnowledgeRecordEntity>)

    @Query("UPDATE knowledge_records SET enabled = :enabled, updatedAt = :updatedAt WHERE documentId = :docId")
    suspend fun updateKnowledgeRecordsEnabledByDoc(docId: String, enabled: Boolean, updatedAt: Long)

    @Query("DELETE FROM knowledge_records WHERE documentId = :docId")
    suspend fun deleteKnowledgeRecordsByDocument(docId: String)

    @Query("DELETE FROM knowledge_records WHERE id = :recordId")
    suspend fun deleteKnowledgeRecordById(recordId: String)

    @Query("DELETE FROM knowledge_records WHERE profileScopeId = :scopeId")
    suspend fun clearKnowledgeRecordsByScope(scopeId: String)

    // Permanent Public Developer Knowledge Database (YaduDeveloperKnowledge)
    @Query("SELECT * FROM developer_knowledge WHERE isPublic = 1 AND isVerified = 1 ORDER BY id ASC")
    fun observeDeveloperKnowledge(): Flow<List<DeveloperKnowledgeEntity>>

    @Query("SELECT * FROM developer_knowledge WHERE isPublic = 1 AND isVerified = 1 AND scope = :scope ORDER BY id ASC")
    suspend fun getVerifiedPublicDeveloperKnowledgeOnce(scope: String): List<DeveloperKnowledgeEntity>

    @Query("SELECT * FROM developer_knowledge WHERE isPublic = 1 AND isVerified = 1 AND category = :category ORDER BY id ASC")
    suspend fun getDeveloperKnowledgeByCategoryOnce(category: String): List<DeveloperKnowledgeEntity>

    @Query("SELECT * FROM developer_knowledge WHERE isPublic = 1 AND isVerified = 1 AND (question LIKE :pattern OR alternativeQuestions LIKE :pattern OR answer LIKE :pattern)")
    suspend fun searchDeveloperKnowledge(pattern: String): List<DeveloperKnowledgeEntity>

    @Query("SELECT COUNT(*) FROM developer_knowledge")
    suspend fun getDeveloperKnowledgeCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeveloperKnowledgeAll(items: List<DeveloperKnowledgeEntity>)

    // Multi-User Isolated Spotify Favourite Playlist Settings
    @Query("SELECT * FROM spotify_settings WHERE userId = :userId LIMIT 1")
    fun observeSpotifySettings(userId: String): Flow<SpotifySettingsEntity?>

    @Query("SELECT * FROM spotify_settings WHERE userId = :userId LIMIT 1")
    suspend fun getSpotifySettingsOnce(userId: String): SpotifySettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpotifySettings(settings: SpotifySettingsEntity)

    @Query("DELETE FROM spotify_settings WHERE userId = :userId")
    suspend fun deleteSpotifySettings(userId: String)

    // Screen Automation Task History & Learned Shortcuts
    @Query("SELECT * FROM automation_tasks ORDER BY updatedAt DESC LIMIT :limit")
    fun observeAutomationTasks(limit: Int = 20): Flow<List<AutomationTaskEntity>>

    @Query("SELECT * FROM automation_tasks ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getRecentAutomationTasksOnce(limit: Int = 10): List<AutomationTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAutomationTask(task: AutomationTaskEntity)

    @Query("DELETE FROM automation_tasks")
    suspend fun clearAutomationTasks()

    @Query("SELECT * FROM automation_shortcuts ORDER BY usageCount DESC, updatedAt DESC")
    suspend fun getAutomationShortcutsOnce(): List<AutomationShortcutEntity>

    @Query("SELECT * FROM automation_shortcuts WHERE id = :id LIMIT 1")
    suspend fun getAutomationShortcutById(id: String): AutomationShortcutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAutomationShortcut(shortcut: AutomationShortcutEntity)
}

@Database(
    entities = [
        ConversationEntity::class,
        NoteEntity::class,
        TaskEntity::class,
        RoutineEntity::class,
        UserProfileEntity::class,
        PersonalMemoryEntity::class,
        PendingMemoryEntity::class,
        TrustedContactEntity::class,
        PersonalAlarmEntity::class,
        LocalModelEntity::class,
        KnowledgeDocumentEntity::class,
        KnowledgeRecordEntity::class,
        DeveloperKnowledgeEntity::class,
        SpotifySettingsEntity::class,
        AutomationTaskEntity::class,
        AutomationShortcutEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class YaduDatabase : RoomDatabase() {
    abstract fun memoryDao(): YaduMemoryDao

    companion object {
        @Volatile
        private var INSTANCE: YaduDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS automation_tasks (
                        id TEXT NOT NULL PRIMARY KEY,
                        rawCommand TEXT NOT NULL,
                        normalizedIntent TEXT NOT NULL,
                        targetApp TEXT NOT NULL,
                        status TEXT NOT NULL,
                        planSummary TEXT NOT NULL,
                        stepCount INTEGER NOT NULL,
                        completedSteps INTEGER NOT NULL,
                        errorDetail TEXT NOT NULL,
                        logsSummary TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS automation_shortcuts (
                        id TEXT NOT NULL PRIMARY KEY,
                        triggerPhrase TEXT NOT NULL,
                        normalizedIntent TEXT NOT NULL,
                        targetPackage TEXT NOT NULL,
                        preferredLabel TEXT NOT NULL,
                        usageCount INTEGER NOT NULL,
                        lastSucceededAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS developer_knowledge (
                        id TEXT NOT NULL PRIMARY KEY,
                        question TEXT NOT NULL,
                        alternativeQuestions TEXT NOT NULL,
                        answer TEXT NOT NULL,
                        category TEXT NOT NULL,
                        language TEXT NOT NULL,
                        isVerified INTEGER NOT NULL,
                        isPublic INTEGER NOT NULL,
                        scope TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS spotify_settings (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        playlistUrl TEXT NOT NULL,
                        playlistUri TEXT NOT NULL,
                        playlistId TEXT NOT NULL,
                        playlistName TEXT NOT NULL,
                        isDefault INTEGER NOT NULL,
                        isEnabled INTEGER NOT NULL,
                        connectionStatus TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS knowledge_documents (
                        id TEXT NOT NULL PRIMARY KEY,
                        profileScopeId TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        fileType TEXT NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        indexStatus TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        recordCount INTEGER NOT NULL,
                        worksheetNamesCsv TEXT NOT NULL,
                        errorMessage TEXT NOT NULL,
                        uploadedAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS knowledge_records (
                        id TEXT NOT NULL PRIMARY KEY,
                        profileScopeId TEXT NOT NULL,
                        documentId TEXT NOT NULL,
                        documentName TEXT NOT NULL,
                        fileType TEXT NOT NULL,
                        worksheetOrSection TEXT NOT NULL,
                        rowNumber INTEGER NOT NULL,
                        fieldKey TEXT NOT NULL,
                        factKey TEXT NOT NULL,
                        normalizedCategory TEXT NOT NULL,
                        entityTitle TEXT NOT NULL,
                        encryptedContent TEXT NOT NULL,
                        encryptedFieldsJson TEXT NOT NULL,
                        tagsCsv TEXT NOT NULL,
                        tokensCsv TEXT NOT NULL,
                        dateHint TEXT NOT NULL,
                        approved INTEGER NOT NULL,
                        enabled INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_profile (
                        id INTEGER NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        role TEXT NOT NULL,
                        skillsCsv TEXT NOT NULL,
                        projectsCsv TEXT NOT NULL,
                        learningFocusCsv TEXT NOT NULL,
                        preferredLanguage TEXT NOT NULL,
                        preferredStyle TEXT NOT NULL,
                        isOwnerPreset INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personal_memories (
                        id TEXT NOT NULL PRIMARY KEY,
                        category TEXT NOT NULL,
                        memoryKey TEXT NOT NULL,
                        encryptedContent TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        relevanceScore REAL NOT NULL,
                        sensitive INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_memories (
                        id TEXT NOT NULL PRIMARY KEY,
                        category TEXT NOT NULL,
                        memoryKey TEXT NOT NULL,
                        content TEXT NOT NULL,
                        confidence REAL NOT NULL,
                        sensitive INTEGER NOT NULL,
                        reason TEXT NOT NULL,
                        conflictWithId TEXT,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS trusted_contacts (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        nickname TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        hasWhatsApp INTEGER NOT NULL,
                        enabled INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS personal_alarms (
                        id TEXT NOT NULL PRIMARY KEY,
                        hour INTEGER NOT NULL,
                        minute INTEGER NOT NULL,
                        label TEXT NOT NULL,
                        category TEXT NOT NULL,
                        daysCsv TEXT NOT NULL,
                        repeatDaily INTEGER NOT NULL,
                        customVoiceMessage TEXT NOT NULL,
                        snoozeMinutes INTEGER NOT NULL,
                        volume INTEGER NOT NULL,
                        speechRate REAL NOT NULL,
                        enabled INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_models (
                        id TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        sizeMb INTEGER NOT NULL,
                        minRamMb INTEGER NOT NULL,
                        quantization TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        sha256 TEXT NOT NULL,
                        downloaded INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): YaduDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YaduDatabase::class.java,
                    "yadu_local_memory.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
