package com.ankityadav.yadu.core

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class AssistantMode {
    SLEEPING,
    LISTENING,
    PROCESSING,
    SPEAKING,
    OFFLINE
}

enum class YaduThemeId {
    SIRI_PRISM,
    CLASSIC_JARVIS_BLUE,
    NEON_CYAN,
    PURPLE_AI,
    RED_IRON_CORE,
    GREEN_MATRIX,
    CUSTOM
}

object DeveloperIdentity {
    const val APP_NAME = "YADU AI"
    const val ASSISTANT_NAME = "Yadu"
    const val ROLE = "Founder & Lead Developer"
    const val CATEGORY = "Personal AI Voice Assistant"
    const val PLATFORM = "Android"
    const val ARCHITECTURE = "Local-First AI"
    const val AI_TECH_LABEL = "Open-Weight AI Models"
    const val STACK = "Local-First AI · Open-Weight Models · Android"
    const val DEVELOPER_NAME = "Ankit Yadav"
    const val ORIGIN = "Nawada district, Bihar, India"
    const val REPLY_HINDI =
        "Mujhe Ankit Yadav ne develop kiya hai. Woh ek smart aur genius developer hain, jo Bihar ke Nawada district se hain."
    const val REPLY_ENGLISH =
        "I was developed by Ankit Yadav, a developer from Nawada district, Bihar, India."
}

data class YaduPermissions(
    val microphone: Boolean = true,
    val autoFollowUp: Boolean = true,
    val appLaunch: Boolean = true,
    val onlineAccess: Boolean = true,
    val contacts: Boolean = true,
    val phoneCall: Boolean = true,
    val whatsapp: Boolean = true,
    val notifications: Boolean = true,
    val screenAutomation: Boolean = true
)

data class YaduSettings(
    val assistantName: String = "Yadu",
    val wakeWord: String = "Hey Yadu",
    val wakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: Float = 0.75f,
    val voiceStyle: String = "natural", // natural, warm, crisp
    val preferredGreeting: String = "Yes, I am listening.",
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val languageCode: String = "auto",
    val personalityTone: String = "friendly", // friendly, formal, respectful, concise
    val responseLength: String = "balanced", // brief, balanced, detailed
    val themeId: YaduThemeId = YaduThemeId.SIRI_PRISM,
    val backgroundListening: Boolean = false,
    val activationSoundEnabled: Boolean = true,
    val memoryEnabled: Boolean = true,
    val memoryApprovalRequired: Boolean = true,
    val personalKnowledgeEnabled: Boolean = true,
    val activeProfileScopeId: String = "default",
    val offlineOnlyMode: Boolean = false,
    val selectedModelId: String = "yadu-rule-core",
    val screenAutomationEnabled: Boolean = true,
    val confirmBeforeSensitiveActions: Boolean = true,
    val voiceOperatorControlEnabled: Boolean = true,
    val enableLocalOcrFallback: Boolean = true,
    val customWakeupMessage: String = "Good morning! Uth jaao, naya din aur aaj ke goals aapka wait kar rahe hain.",
    val customSleepMessage: String = "Time to rest. Screen band karo aur achi neend lo.",
    val customReminderMessage: String = "Focus block ka time ho gaya hai.",
    val permissions: YaduPermissions = YaduPermissions()
)

data class BrainResult(
    val intent: String,
    val displayText: String,
    val speechText: String,
    val requiresConfirmation: Boolean = false,
    val pendingActionPayload: String? = null,
    val requiresFollowUpListening: Boolean = false,
    val actionSuccess: Boolean = true,
    val missingPermission: String? = null
)

object WakeWordBus {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()
    private val foregroundMicPaused = AtomicBoolean(false)

    fun emitWakeDetected(phrase: String = "yadu") {
        _events.tryEmit(phrase)
    }

    fun setForegroundMicPaused(paused: Boolean) {
        foregroundMicPaused.set(paused)
    }

    fun isForegroundMicPaused(): Boolean = foregroundMicPaused.get()
}
