package com.ankityadav.yadu.core

enum class AssistantMode {
    SLEEPING,
    LISTENING,
    PROCESSING,
    SPEAKING,
    OFFLINE
}

enum class YaduThemeId {
    CLASSIC_JARVIS_BLUE,
    NEON_CYAN,
    PURPLE_AI,
    RED_IRON_CORE,
    GREEN_MATRIX,
    CUSTOM
}

object DeveloperIdentity {
    const val DEVELOPER_NAME = "Ankit Yadav"
    const val ORIGIN = "Nawada district, Bihar, India"
    const val REPLY_HINDI =
        "Mujhe Ankit Yadav ne develop kiya hai. Woh ek smart aur genius developer hain, jo Bihar ke Nawada district se hain."
    const val REPLY_ENGLISH =
        "I was developed by Ankit Yadav, a smart and talented developer from Nawada district, Bihar, India."
}

data class YaduSettings(
    val assistantName: String = "YADU",
    val wakeWord: String = "Yadu",
    val wakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: Float = 0.75f,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val languageCode: String = "auto",
    val themeId: YaduThemeId = YaduThemeId.CLASSIC_JARVIS_BLUE,
    val backgroundListening: Boolean = false,
    val activationSoundEnabled: Boolean = true,
    val memoryEnabled: Boolean = true,
    val selectedModelId: String = "yadu-rule-core"
)

data class BrainResult(
    val intent: String,
    val displayText: String,
    val speechText: String,
    val requiresConfirmation: Boolean = false,
    val pendingActionPayload: String? = null
)
