package com.ankityadav.yadu.memory

import android.content.Context
import com.ankityadav.yadu.core.AutomationTaskRecord
import com.ankityadav.yadu.core.AutomationTaskStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomAutomationTaskStore(context: Context) : AutomationTaskStore {
    private val dao = YaduDatabase.getInstance(context.applicationContext).memoryDao()

    fun observeRecentTasks(limit: Int = 10): Flow<List<AutomationTaskRecord>> {
        return dao.observeAutomationTasks(limit).map { list ->
            list.map { e ->
                AutomationTaskRecord(
                    id = e.id,
                    rawCommand = e.rawCommand,
                    normalizedIntent = e.normalizedIntent,
                    targetApp = e.targetApp,
                    status = e.status,
                    planSummary = e.planSummary,
                    stepCount = e.stepCount,
                    completedSteps = e.completedSteps,
                    errorDetail = e.errorDetail,
                    logsSummary = e.logsSummary,
                    updatedAt = e.updatedAt
                )
            }
        }
    }

    override suspend fun saveTaskRecord(record: AutomationTaskRecord) {
        dao.upsertAutomationTask(
            AutomationTaskEntity(
                id = record.id,
                rawCommand = record.rawCommand,
                normalizedIntent = record.normalizedIntent,
                targetApp = record.targetApp,
                status = record.status,
                planSummary = record.planSummary,
                stepCount = record.stepCount,
                completedSteps = record.completedSteps,
                errorDetail = record.errorDetail,
                logsSummary = record.logsSummary,
                updatedAt = record.updatedAt
            )
        )
    }

    override suspend fun recordShortcutSuccess(
        triggerPhrase: String,
        normalizedIntent: String,
        targetPackage: String,
        preferredLabel: String
    ) {
        val cleanTrigger = triggerPhrase.trim().lowercase()
        if (cleanTrigger.isBlank()) return
        val id = "${normalizedIntent}:${targetPackage}:${cleanTrigger.take(48)}"
        val existing = dao.getAutomationShortcutById(id)
        val now = System.currentTimeMillis()
        dao.upsertAutomationShortcut(
            AutomationShortcutEntity(
                id = id,
                triggerPhrase = cleanTrigger,
                normalizedIntent = normalizedIntent,
                targetPackage = targetPackage,
                preferredLabel = preferredLabel,
                usageCount = (existing?.usageCount ?: 0) + 1,
                lastSucceededAt = now,
                updatedAt = now
            )
        )
    }

    override suspend fun getRecentTasks(limit: Int): List<AutomationTaskRecord> {
        return dao.getRecentAutomationTasksOnce(limit).map { e ->
            AutomationTaskRecord(
                id = e.id,
                rawCommand = e.rawCommand,
                normalizedIntent = e.normalizedIntent,
                targetApp = e.targetApp,
                status = e.status,
                planSummary = e.planSummary,
                stepCount = e.stepCount,
                completedSteps = e.completedSteps,
                errorDetail = e.errorDetail,
                logsSummary = e.logsSummary,
                updatedAt = e.updatedAt
            )
        }
    }
}
