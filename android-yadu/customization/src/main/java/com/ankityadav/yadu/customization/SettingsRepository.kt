package com.ankityadav.yadu.customization

import android.content.Context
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

    private fun loadSettings(): YaduSettings {
        val themeName = prefs.getString("theme_id", YaduThemeId.CLASSIC_JARVIS_BLUE.name)
        val theme = runCatching { YaduThemeId.valueOf(themeName ?: "") }
            .getOrDefault(YaduThemeId.CLASSIC_JARVIS_BLUE)
        return YaduSettings(
            themeId = theme,
            backgroundListening = prefs.getBoolean("bg_listen", false)
        )
    }
}
