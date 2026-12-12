package com.ankityadav.yadu

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ankityadav.yadu.core.AssistantMode
import com.ankityadav.yadu.core.WakeWordBus
import com.ankityadav.yadu.core.YaduThemeId
import com.ankityadav.yadu.customization.SettingsRepository
import com.ankityadav.yadu.intelligence.LocalIntelligenceEngine
import com.ankityadav.yadu.online.OnlineAssistantBridge
import com.ankityadav.yadu.speech.YaduTextToSpeech
import com.ankityadav.yadu.speech.YaduVoiceRecognizer
import com.ankityadav.yadu.ui.YaduUiState
import com.ankityadav.yadu.voice.YaduForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface YaduUiEvent {
    data object RequestPermissions : YaduUiEvent
    data class ToggleForegroundService(val enable: Boolean) : YaduUiEvent
}

class YaduViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepo = SettingsRepository(appContext)
    private val intelligence = LocalIntelligenceEngine(appContext)
    private val onlineBridge = OnlineAssistantBridge(appContext)

    private var pendingFollowUpListening = false
    private var pendingStartMicAfterPermission = false

    private val _events = MutableSharedFlow<YaduUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<YaduUiEvent> = _events.asSharedFlow()

    private val _uiState = MutableStateFlow(
        YaduUiState(
            isOnline = onlineBridge.isNetworkAvailable(),
            mode = if (onlineBridge.isNetworkAvailable()) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
            settings = settingsRepo.currentSettings()
        )
    )
    val uiState: StateFlow<YaduUiState> = _uiState.asStateFlow()

    private val tts: YaduTextToSpeech = YaduTextToSpeech(appContext) { speaking ->
        val online = onlineBridge.isNetworkAvailable()
        if (speaking) {
            _uiState.update { it.copy(mode = AssistantMode.SPEAKING, isOnline = online) }
        } else {
            _uiState.update {
                val nextMode = if (it.mode == AssistantMode.LISTENING) {
                    AssistantMode.LISTENING
                } else if (online) {
                    AssistantMode.SLEEPING
                } else {
                    AssistantMode.OFFLINE
                }
                it.copy(mode = nextMode, isOnline = online)
            }
            if (pendingFollowUpListening) {
                pendingFollowUpListening = false
                startVoiceListeningInternal()
            }
        }
    }

    private val voiceRecognizer = YaduVoiceRecognizer(
        context = appContext,
        onReady = {
            Log.d(TAG, "Voice recognizer ready -> LISTENING")
            _uiState.update {
                it.copy(
                    mode = AssistantMode.LISTENING,
                    partialText = "",
                    hasError = false,
                    statusDetail = "Listening · Speak now"
                )
            }
        },
        onRmsChangedLevel = { level ->
            _uiState.update { it.copy(rmsLevel = level) }
        },
        onPartialText = { partial ->
            _uiState.update { it.copy(partialText = partial) }
        },
        onResultText = { recognized ->
            Log.d(TAG, "Voice recognizer final text: '$recognized'")
            _uiState.update { it.copy(recognizedText = recognized, partialText = "", hasError = false) }
            submitCommand(recognized)
        },
        onErrorMessage = { err ->
            Log.w(TAG, "Voice recognizer error: $err")
            val online = onlineBridge.isNetworkAvailable()
            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    partialText = "",
                    hasError = true,
                    statusDetail = err
                )
            }
        },
        onPermissionRequired = {
            pendingStartMicAfterPermission = true
            _uiState.update {
                val online = onlineBridge.isNetworkAvailable()
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    hasError = true,
                    responseText = "Microphone permission is required to listen, Sir.",
                    statusDetail = "Grant Microphone permission to enable voice commands."
                )
            }
            _events.tryEmit(YaduUiEvent.RequestPermissions)
        }
    )

    private val connectivityManager =
        appContext.getSystemService(ConnectivityManager::class.java)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateNetworkStatus(true)
        }

        override fun onLost(network: Network) {
            updateNetworkStatus(onlineBridge.isNetworkAvailable())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasNet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            updateNetworkStatus(hasNet)
        }
    }

    init {
        refreshPermissionsAndStatus()
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register NetworkCallback: ${e.message}")
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { latestSettings ->
                _uiState.update { it.copy(settings = latestSettings) }
            }
        }

        viewModelScope.launch {
            WakeWordBus.events.collect { phrase ->
                Log.d(TAG, "WakeWordBus event received: $phrase")
                startVoiceListeningInternal()
            }
        }
    }

    private fun updateNetworkStatus(online: Boolean) {
        _uiState.update { state ->
            val nextMode = when (state.mode) {
                AssistantMode.SLEEPING, AssistantMode.OFFLINE ->
                    if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE
                else -> state.mode
            }
            state.copy(isOnline = online, mode = nextMode)
        }
    }

    fun refreshPermissionsAndStatus() {
        val mic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val contacts = ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        val call = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val online = onlineBridge.isNetworkAvailable()
        val speechReady = voiceRecognizer.isAvailable()

        _uiState.update { state ->
            val idleMode = if (state.mode == AssistantMode.SLEEPING || state.mode == AssistantMode.OFFLINE) {
                if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE
            } else state.mode

            state.copy(
                isOnline = online,
                mode = idleMode,
                micPermissionGranted = mic,
                contactsPermissionGranted = contacts,
                callPermissionGranted = call,
                speechAvailable = speechReady
            )
        }
    }

    fun onPermissionsResult(results: Map<String, Boolean>) {
        refreshPermissionsAndStatus()
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (micGranted && settingsRepo.currentSettings().backgroundListening) {
            _events.tryEmit(YaduUiEvent.ToggleForegroundService(true))
        }
        if (micGranted && pendingStartMicAfterPermission) {
            pendingStartMicAfterPermission = false
            startVoiceListeningInternal()
        } else if (!micGranted && pendingStartMicAfterPermission) {
            pendingStartMicAfterPermission = false
            _uiState.update {
                it.copy(
                    hasError = true,
                    responseText = "Microphone permission denied. You can type commands below or enable Microphone in Settings.",
                    statusDetail = "Microphone permission denied"
                )
            }
        }
    }

    fun onCoreOrMicClicked() {
        Log.d(TAG, "Mic/Core button clicked (mode=${_uiState.value.mode}, sessionActive=${voiceRecognizer.isSessionActive()})")
        if (_uiState.value.mode == AssistantMode.LISTENING || voiceRecognizer.isSessionActive()) {
            Log.d(TAG, "Stopping active listening session")
            voiceRecognizer.stopListening()
            val online = onlineBridge.isNetworkAvailable()
            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    hasError = false,
                    statusDetail = "Listening stopped"
                )
            }
            return
        }
        startVoiceListeningInternal()
    }

    private fun startVoiceListeningInternal() {
        if (voiceRecognizer.isSessionActive()) {
            Log.d(TAG, "startVoiceListeningInternal skipped: session already active")
            return
        }
        tts.stop()
        pendingFollowUpListening = false
        val state = _uiState.value
        val online = onlineBridge.isNetworkAvailable()

        if (!voiceRecognizer.hasAudioPermission()) {
            pendingStartMicAfterPermission = true
            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    hasError = true,
                    responseText = "Please allow Microphone permission so I can listen, Sir.",
                    statusDetail = "Requesting Microphone permission..."
                )
            }
            _events.tryEmit(YaduUiEvent.RequestPermissions)
            return
        }

        _uiState.update {
            it.copy(
                mode = AssistantMode.LISTENING,
                isOnline = online,
                hasError = false,
                statusDetail = "Starting microphone..."
            )
        }
        voiceRecognizer.startListening(
            languageCode = state.settings.languageCode,
            isOnline = online,
            playChime = state.settings.activationSoundEnabled
        )
    }

    fun submitCommand(rawText: String) {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return

        Log.d(TAG, "Pipeline start -> recognized/typed input='$cleaned'")
        val currentSettings = settingsRepo.currentSettings()
        val online = onlineBridge.isNetworkAvailable()

        _uiState.update {
            it.copy(
                mode = AssistantMode.PROCESSING,
                isOnline = online,
                recognizedText = cleaned,
                partialText = "",
                hasError = false,
                statusDetail = "Processing command..."
            )
        }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                intelligence.process(
                    input = cleaned,
                    isOnline = online,
                    settings = currentSettings
                )
            }

            Log.d(
                TAG,
                "Pipeline result -> intent=${result.intent}, success=${result.actionSuccess}, display='${result.displayText}'"
            )

            pendingFollowUpListening = result.requiresFollowUpListening

            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    isOnline = online,
                    responseText = result.displayText,
                    hasError = !result.actionSuccess,
                    requiresConfirmation = result.requiresConfirmation,
                    statusDetail = if (result.actionSuccess) "Executed: ${result.intent}" else "Failed: ${result.intent}"
                )
            }

            tts.speak(result.speechText, currentSettings)
        }
    }

    fun requestPermissionsExplicitly() {
        _events.tryEmit(YaduUiEvent.RequestPermissions)
    }

    fun toggleBackgroundListening(enable: Boolean) {
        settingsRepo.setBackgroundListening(enable)
        val micReady = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (enable && !micReady) {
            _events.tryEmit(YaduUiEvent.RequestPermissions)
        } else {
            _events.tryEmit(YaduUiEvent.ToggleForegroundService(enable))
        }
    }

    fun toggleActivationSound(enable: Boolean) {
        settingsRepo.setActivationSound(enable)
    }

    fun updateLanguage(languageCode: String) {
        settingsRepo.setLanguageCode(languageCode)
    }

    fun updateTheme(themeId: YaduThemeId) {
        settingsRepo.setTheme(themeId)
    }

    override fun onCleared() {
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        voiceRecognizer.destroy()
        tts.shutdown()
        super.onCleared()
    }

    companion object {
        private const val TAG = "YaduViewModel"
    }
}
