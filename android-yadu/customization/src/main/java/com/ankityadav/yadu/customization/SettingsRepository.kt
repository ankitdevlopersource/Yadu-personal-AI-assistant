package com.ankityadav.yadu.customization

import android.content.Context
import com.ankityadav.yadu.core.YaduPermissions
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.core.YaduThemeId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("yadu_prefs", Context.MODE_PRIVATE)
    private val _settingsFlow = MutableStateFlow(loadSettings())
    val settingsFlow: StateFlow<YaduSettings> = _settingsFlow

    fun currentSettings(): YaduSettings = _settingsFlow.value

    fun setTheme(themeId: YaduThemeId) {
        prefs.edit().putString("theme_id", themeId.name).apply()
        _settingsFlow.value = _settingsFlow.value.copy(themeId = themeId)
    }

    fun setBackgroundListening(enabled: Boolean) {
        prefs.edit().putBoolean("bg_listen", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(backgroundListening = enabled)
    }

    fun setLanguageCode(languageCode: String) {
        prefs.edit().putString("language_code", languageCode).apply()
        _settingsFlow.value = _settingsFlow.value.copy(languageCode = languageCode)
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("wake_enabled", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(wakeWordEnabled = enabled)
    }

    fun setActivationSound(enabled: Boolean) {
        prefs.edit().putBoolean("activation_sound", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(activationSoundEnabled = enabled)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.5f)
        prefs.edit().putFloat("speech_rate", clamped).apply()
        _settingsFlow.value = _settingsFlow.value.copy(speechRate = clamped)
    }

    fun updatePersonalityAndVoice(
        assistantName: String? = null,
        wakeWord: String? = null,
        preferredGreeting: String? = null,
        voiceStyle: String? = null,
        speechPitch: Float? = null,
        personalityTone: String? = null,
        responseLength: String? = null,
        customWakeupMessage: String? = null,
        customSleepMessage: String? = null,
        customReminderMessage: String? = null
    ) {
        val cur = _settingsFlow.value
        val next = cur.copy(
            assistantName = assistantName?.trim()?.ifEmpty { cur.assistantName } ?: cur.assistantName,
            wakeWord = wakeWord?.trim()?.ifEmpty { cur.wakeWord } ?: cur.wakeWord,
            preferredGreeting = preferredGreeting ?: cur.preferredGreeting,
            voiceStyle = voiceStyle ?: cur.voiceStyle,
            speechPitch = speechPitch?.coerceIn(0.6f, 1.5f) ?: cur.speechPitch,
            personalityTone = personalityTone ?: cur.personalityTone,
            responseLength = responseLength ?: cur.responseLength,
            customWakeupMessage = customWakeupMessage ?: cur.customWakeupMessage,
            customSleepMessage = customSleepMessage ?: cur.customSleepMessage,
            customReminderMessage = customReminderMessage ?: cur.customReminderMessage
        )
        prefs.edit()
            .putString("assistant_name", next.assistantName)
            .putString("wake_word", next.wakeWord)
            .putString("preferred_greeting", next.preferredGreeting)
            .putString("voice_style", next.voiceStyle)
            .putFloat("speech_pitch", next.speechPitch)
            .putString("personality_tone", next.personalityTone)
            .putString("response_length", next.responseLength)
            .putString("custom_wakeup_msg", next.customWakeupMessage)
            .putString("custom_sleep_msg", next.customSleepMessage)
            .putString("custom_reminder_msg", next.customReminderMessage)
            .apply()
        _settingsFlow.value = next
    }

    fun setMemorySettings(enabled: Boolean, approvalRequired: Boolean) {
        prefs.edit()
            .putBoolean("memory_enabled", enabled)
            .putBoolean("memory_approval_req", approvalRequired)
            .apply()
        _settingsFlow.value = _settingsFlow.value.copy(
            memoryEnabled = enabled,
            memoryApprovalRequired = approvalRequired
        )
    }

    fun setPersonalKnowledgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("personal_knowledge_enabled", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(personalKnowledgeEnabled = enabled)
    }

    fun setActiveProfileScopeId(scopeId: String) {
        val cleaned = scopeId.trim().ifEmpty { "default" }
        prefs.edit().putString("active_profile_scope_id", cleaned).apply()
        _settingsFlow.value = _settingsFlow.value.copy(activeProfileScopeId = cleaned)
    }

    fun setOfflineOnlyMode(offlineOnly: Boolean) {
        prefs.edit().putBoolean("offline_only_mode", offlineOnly).apply()
        _settingsFlow.value = _settingsFlow.value.copy(offlineOnlyMode = offlineOnly)
    }

    fun setSelectedModelId(modelId: String) {
        prefs.edit().putString("selected_model_id", modelId).apply()
        _settingsFlow.value = _settingsFlow.value.copy(selectedModelId = modelId)
    }

    fun setScreenAutomationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("screen_automation_enabled", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(screenAutomationEnabled = enabled)
    }

    fun setConfirmBeforeSensitiveActions(enabled: Boolean) {
        prefs.edit().putBoolean("confirm_before_sensitive", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(confirmBeforeSensitiveActions = enabled)
    }

    fun setVoiceOperatorControlEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("voice_operator_control", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(voiceOperatorControlEnabled = enabled)
    }

    fun setLocalOcrFallbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("local_ocr_fallback", enabled).apply()
        _settingsFlow.value = _settingsFlow.value.copy(enableLocalOcrFallback = enabled)
    }

    fun updatePermissions(permissions: YaduPermissions) {
        prefs.edit()
            .putBoolean("perm_mic", permissions.microphone)
            .putBoolean("perm_followup", permissions.autoFollowUp)
            .putBoolean("perm_app_launch", permissions.appLaunch)
            .putBoolean("perm_online", permissions.onlineAccess)
            .putBoolean("perm_contacts", permissions.contacts)
            .putBoolean("perm_phone_call", permissions.phoneCall)
            .putBoolean("perm_whatsapp", permissions.whatsapp)
            .putBoolean("perm_notifications", permissions.notifications)
            .putBoolean("perm_screen_automation", permissions.screenAutomation)
            .apply()
        _settingsFlow.value = _settingsFlow.value.copy(permissions = permissions)
    }

    private fun loadSettings(): YaduSettings {
        val themeName = prefs.getString("theme_id", YaduThemeId.SIRI_PRISM.name)
        val theme = runCatching { YaduThemeId.valueOf(themeName ?: "") }
            .getOrDefault(YaduThemeId.SIRI_PRISM)
        val perms = YaduPermissions(
            microphone = prefs.getBoolean("perm_mic", true),
            autoFollowUp = prefs.getBoolean("perm_followup", true),
            appLaunch = prefs.getBoolean("perm_app_launch", true),
            onlineAccess = prefs.getBoolean("perm_online", true),
            contacts = prefs.getBoolean("perm_contacts", true),
            phoneCall = prefs.getBoolean("perm_phone_call", true),
            whatsapp = prefs.getBoolean("perm_whatsapp", true),
            notifications = prefs.getBoolean("perm_notifications", true),
            screenAutomation = prefs.getBoolean("perm_screen_automation", true)
        )
        return YaduSettings(
            assistantName = prefs.getString("assistant_name", "Yadu") ?: "Yadu",
            wakeWord = prefs.getString("wake_word", "Hey Yadu") ?: "Hey Yadu",
            wakeWordEnabled = prefs.getBoolean("wake_enabled", true),
            voiceStyle = prefs.getString("voice_style", "natural") ?: "natural",
            preferredGreeting = prefs.getString("preferred_greeting", "Yes, I am listening.") ?: "Yes, I am listening.",
            speechRate = prefs.getFloat("speech_rate", 1.0f),
            speechPitch = prefs.getFloat("speech_pitch", 1.0f),
            languageCode = prefs.getString("language_code", "auto") ?: "auto",
            personalityTone = prefs.getString("personality_tone", "friendly") ?: "friendly",
            responseLength = prefs.getString("response_length", "balanced") ?: "balanced",
            themeId = theme,
            backgroundListening = prefs.getBoolean("bg_listen", false),
            activationSoundEnabled = prefs.getBoolean("activation_sound", true),
            memoryEnabled = prefs.getBoolean("memory_enabled", true),
            memoryApprovalRequired = prefs.getBoolean("memory_approval_req", true),
            personalKnowledgeEnabled = prefs.getBoolean("personal_knowledge_enabled", true),
            activeProfileScopeId = prefs.getString("active_profile_scope_id", "default") ?: "default",
            offlineOnlyMode = prefs.getBoolean("offline_only_mode", false),
            selectedModelId = prefs.getString("selected_model_id", "yadu-rule-core") ?: "yadu-rule-core",
            screenAutomationEnabled = prefs.getBoolean("screen_automation_enabled", true),
            confirmBeforeSensitiveActions = prefs.getBoolean("confirm_before_sensitive", true),
            voiceOperatorControlEnabled = prefs.getBoolean("voice_operator_control", true),
            enableLocalOcrFallback = prefs.getBoolean("local_ocr_fallback", true),
            customWakeupMessage = prefs.getString("custom_wakeup_msg", "Good morning! Uth jaao, naya din aur aaj ke goals aapka wait kar rahe hain.") ?: "",
            customSleepMessage = prefs.getString("custom_sleep_msg", "Time to rest. Screen band karo aur achi neend lo.") ?: "",
            customReminderMessage = prefs.getString("custom_reminder_msg", "Focus block ka time ho gaya hai.") ?: "",
            permissions = perms
        )
    }
}
