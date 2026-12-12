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
            notifications = prefs.getBoolean("perm_notifications", true)
        )
        return YaduSettings(
            themeId = theme,
            backgroundListening = prefs.getBoolean("bg_listen", false),
            languageCode = prefs.getString("language_code", "auto") ?: "auto",
            wakeWordEnabled = prefs.getBoolean("wake_enabled", true),
            activationSoundEnabled = prefs.getBoolean("activation_sound", true),
            speechRate = prefs.getFloat("speech_rate", 1.0f),
            permissions = perms
        )
    }
}
