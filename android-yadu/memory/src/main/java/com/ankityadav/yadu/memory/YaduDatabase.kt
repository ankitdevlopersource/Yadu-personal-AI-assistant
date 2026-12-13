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
        LocalModelEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class YaduDatabase : RoomDatabase() {
    abstract fun memoryDao(): YaduMemoryDao

    companion object {
        @Volatile
        private var INSTANCE: YaduDatabase? = null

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
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
