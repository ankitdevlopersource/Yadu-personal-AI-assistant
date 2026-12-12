package com.ankityadav.yadu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.ankityadav.yadu.customization.SettingsRepository
import com.ankityadav.yadu.intelligence.LocalIntelligenceEngine
import com.ankityadav.yadu.online.OnlineAssistantBridge
import com.ankityadav.yadu.speech.YaduTextToSpeech
import com.ankityadav.yadu.ui.YaduMainScreen
import com.ankityadav.yadu.voice.YaduForegroundService
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepo: SettingsRepository
    private lateinit var intelligence: LocalIntelligenceEngine
    private lateinit var tts: YaduTextToSpeech
    private lateinit var onlineBridge: OnlineAssistantBridge

    private val hasMicPermission = MutableStateFlow(false)
    private val hasContactsPermission = MutableStateFlow(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission.value = results[Manifest.permission.RECORD_AUDIO] == true
        hasContactsPermission.value = results[Manifest.permission.READ_CONTACTS] == true
        if (hasMicPermission.value && settingsRepo.currentSettings().wakeWordEnabled) {
            startVoiceForegroundService()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        settingsRepo = SettingsRepository(this)
        intelligence = LocalIntelligenceEngine(this)
        tts = YaduTextToSpeech(this)
        onlineBridge = OnlineAssistantBridge(this)

        checkPermissions()

        setContent {
            val settings by settingsRepo.settingsFlow.collectAsState()
            val micReady by hasMicPermission.collectAsState()
            val contactsReady by hasContactsPermission.collectAsState()

            YaduMainScreen(
                settings = settings,
                micPermissionGranted = micReady,
                contactsPermissionGranted = contactsReady,
                isOnline = onlineBridge.isNetworkAvailable(),
                onRequestPermissions = { requestPermissions() },
                onToggleBackgroundListening = { enable ->
                    settingsRepo.setBackgroundListening(enable)
                    if (enable && micReady) startVoiceForegroundService()
                    else stopVoiceForegroundService()
                },
                onUpdateTheme = { themeId -> settingsRepo.setTheme(themeId) },
                onSubmitCommand = { rawText ->
                    val response = intelligence.process(
                        input = rawText,
                        isOnline = onlineBridge.isNetworkAvailable(),
                        settings = settings
                    )
                    tts.speak(response.speechText, settings)
                    response
                }
            )
        }
    }

    private fun checkPermissions() {
        hasMicPermission.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasContactsPermission.value = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun startVoiceForegroundService() {
        val intent = Intent(this, YaduForegroundService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopVoiceForegroundService() {
        stopService(Intent(this, YaduForegroundService::class.java))
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
