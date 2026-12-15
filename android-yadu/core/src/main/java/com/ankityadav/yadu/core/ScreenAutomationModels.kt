package com.ankityadav.yadu.core

enum class AutomationAgentState {
    IDLE,
    UNDERSTANDING,
    PLANNING,
    OBSERVING,
    EXECUTING,
    VERIFYING,
    AWAITING_CONFIRMATION,
    DISAMBIGUATING,
    STOPPED,
    COMPLETED,
    ERROR
}

enum class AutomationActionType {
    OPEN_APP,
    OPEN_URL,
    OPEN_SETTINGS_PANEL,
    TAP_NODE,
    LONG_PRESS_NODE,
    TAP_COORDINATE,
    DOUBLE_TAP_COORDINATE,
    LONG_PRESS_COORDINATE,
    TYPE_TEXT,
    SUBMIT_SEARCH,
    SCROLL_FORWARD,
    SCROLL_BACKWARD,
    SWIPE_UP,
    SWIPE_DOWN,
    SWIPE_LEFT,
    SWIPE_RIGHT,
    GO_BACK,
    GO_HOME,
    READ_SCREEN,
    WAIT_FOR_UI,
    ASK_CONFIRMATION,
    VERIFY_STATE
}

data class UiBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
    val isValid: Boolean get() = right > left && bottom > top
}

data class ScreenElement(
    val id: String,
    val text: String = "",
    val contentDescription: String = "",
    val viewId: String = "",
    val className: String = "",
    val bounds: UiBounds = UiBounds(0, 0, 0, 0),
    val clickable: Boolean = false,
    val longClickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val focused: Boolean = false,
    val enabled: Boolean = true,
    val isPassword: Boolean = false,
    val source: String = "ACCESSIBILITY"
) {
    fun primaryLabel(): String {
        if (isPassword) return "[REDACTED]"
        return text.ifBlank { contentDescription }.trim()
    }
}

data class OcrTextBlock(
    val text: String,
    val bounds: UiBounds,
    val confidence: Float = 1.0f
)

data class ScreenSnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val packageName: String = "",
    val activityOrWindowTitle: String = "",
    val windowCount: Int = 0,
    val isSecureScreen: Boolean = false,
    val isSensitiveAppOrField: Boolean = false,
    val sensitivityReason: String = "",
    val elements: List<ScreenElement> = emptyList(),
    val ocrBlocks: List<OcrTextBlock> = emptyList(),
    val visibleTextSummary: String = "",
    val hasAccessibilityAccess: Boolean = false,
    val hasScreenCaptureConsent: Boolean = false,
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400
) {
    fun allVisibleLabels(): List<String> {
        val nodeTexts = elements
            .filter { !it.isPassword }
            .map { it.primaryLabel() }
            .filter { it.isNotBlank() }
        val ocrTexts = ocrBlocks
            .map { it.text.trim() }
            .filter { it.isNotBlank() }
        return (nodeTexts + ocrTexts).distinct()
    }
}

data class AutomationStep(
    val stepIndex: Int,
    val action: AutomationActionType,
    val description: String,
    val targetText: String = "",
    val targetViewId: String = "",
    val inputText: String = "",
    val expectedPackage: String = "",
    val expectedTextOnScreen: String = "",
    val x: Float = -1f,
    val y: Float = -1f,
    val endX: Float = -1f,
    val endY: Float = -1f,
    val isIrreversible: Boolean = false,
    val requiresUserConfirmation: Boolean = false,
    val disambiguateMultipleMatches: Boolean = false,
    val maxRetries: Int = 2
)

data class AutomationPlan(
    val planId: String,
    val rawCommand: String,
    val normalizedIntent: String,
    val summary: String,
    val language: String = "en",
    val steps: List<AutomationStep>,
    val requiresAccessibility: Boolean = true,
    val requiresAppLaunch: Boolean = false,
    val targetAppName: String = "",
    val targetPackage: String = "",
    val isMultiStep: Boolean = true
)

data class StepExecutionLog(
    val stepIndex: Int,
    val action: AutomationActionType,
    val description: String,
    val succeeded: Boolean,
    val verified: Boolean,
    val methodUsed: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AutomationOutcome(
    val status: AutomationAgentState,
    val messageDisplay: String,
    val messageSpeech: String,
    val plan: AutomationPlan? = null,
    val stepLogs: List<StepExecutionLog> = emptyList(),
    val awaitingConfirmationPrompt: String? = null,
    val confirmationStepIndex: Int? = null,
    val disambiguationOptions: List<String> = emptyList(),
    val screenReadingText: String? = null,
    val missingPermission: String? = null
)

data class AutomationTaskRecord(
    val id: String,
    val rawCommand: String,
    val normalizedIntent: String,
    val targetApp: String,
    val status: String,
    val planSummary: String,
    val stepCount: Int,
    val completedSteps: Int,
    val errorDetail: String = "",
    val logsSummary: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class ActionExecutionResult(
    val succeeded: Boolean,
    val methodUsed: String,
    val detail: String
)

interface ScreenOperatorObserver {
    fun hasAccessibilityAccess(): Boolean
    fun hasScreenCaptureConsent(): Boolean
    suspend fun observeScreen(includeOcrFallback: Boolean = true): ScreenSnapshot
}

interface ScreenOperatorPerformer {
    fun openApp(appKeyOrPackage: String): Boolean
    fun openUrl(url: String, targetPackage: String = ""): Boolean
    fun openSettingsPanel(panelKey: String): Boolean
    suspend fun clickElement(element: ScreenElement): ActionExecutionResult
    suspend fun longClickElement(element: ScreenElement): ActionExecutionResult
    suspend fun setText(element: ScreenElement, text: String): ActionExecutionResult
    suspend fun submitSearch(element: ScreenElement?): ActionExecutionResult
    suspend fun scroll(forward: Boolean): ActionExecutionResult
    suspend fun tapCoordinate(x: Float, y: Float): ActionExecutionResult
    suspend fun doubleTapCoordinate(x: Float, y: Float): ActionExecutionResult
    suspend fun longPressCoordinate(x: Float, y: Float): ActionExecutionResult
    suspend fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 320L): ActionExecutionResult
    suspend fun goBack(): ActionExecutionResult
    suspend fun goHome(): ActionExecutionResult
    fun isEmergencyStopped(): Boolean
    fun resetEmergencyStop()
    fun requestEmergencyStop()
}

interface AutomationTaskStore {
    suspend fun saveTaskRecord(record: AutomationTaskRecord)
    suspend fun recordShortcutSuccess(triggerPhrase: String, normalizedIntent: String, targetPackage: String, preferredLabel: String)
    suspend fun getRecentTasks(limit: Int = 10): List<AutomationTaskRecord>
}
