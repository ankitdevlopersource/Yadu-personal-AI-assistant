package com.ankityadav.yadu

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ankityadav.yadu.ui.YaduMainScreen
import com.ankityadav.yadu.voice.YaduForegroundService

class MainActivity : ComponentActivity() {

    private val viewModel: YaduViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.onPermissionsResult(results)
    }

    private val speechDialogFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        viewModel.onSystemSpeechDialogResult(matches?.firstOrNull())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    viewModel.events.collect { event ->
                        when (event) {
                            YaduUiEvent.RequestPermissions -> requestPermissions()
                            is YaduUiEvent.ToggleForegroundService -> {
                                if (event.enable) startVoiceForegroundService()
                                else stopVoiceForegroundService()
                            }
                            is YaduUiEvent.LaunchSystemSpeechDialog -> {
                                runCatching { speechDialogFallbackLauncher.launch(event.intent) }
                                    .onFailure { viewModel.onSystemSpeechDialogResult(null) }
                            }
                        }
                    }
                }
            }

            YaduMainScreen(
                uiState = uiState,
                onCoreOrMicClick = { viewModel.onCoreOrMicClicked() },
                onConfirmYes = { viewModel.submitCommand("Yes") },
                onConfirmNo = { viewModel.submitCommand("No") },
                onRequestPermissions = { viewModel.requestPermissionsExplicitly() },
                onUpdatePermissions = { perms -> viewModel.updatePermissions(perms) },
                onToggleBackgroundListening = { enable -> viewModel.toggleBackgroundListening(enable) },
                onToggleActivationSound = { enable -> viewModel.toggleActivationSound(enable) },
                onUpdateSpeechRate = { rate -> viewModel.updateSpeechRate(rate) },
                onUpdateLanguage = { code -> viewModel.updateLanguage(code) },
                onUpdateTheme = { themeId -> viewModel.updateTheme(themeId) }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionsAndStatus()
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
}
