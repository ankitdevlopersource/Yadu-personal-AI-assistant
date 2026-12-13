package com.ankityadav.yadu

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ankityadav.yadu.automation.YaduAlarmScheduler
import com.ankityadav.yadu.calling.CallingManager
import com.ankityadav.yadu.core.AssistantMode
import com.ankityadav.yadu.core.WakeWordBus
import com.ankityadav.yadu.core.YaduPermissions
import com.ankityadav.yadu.core.YaduThemeId
import com.ankityadav.yadu.customization.SettingsRepository
import com.ankityadav.yadu.intelligence.LocalIntelligenceEngine
import com.ankityadav.yadu.intelligence.LocalModelManager
import com.ankityadav.yadu.memory.PersonalAlarmEntity
import com.ankityadav.yadu.memory.PersonalMemoryEngine
import com.ankityadav.yadu.memory.TrustedContactEntity
import com.ankityadav.yadu.memory.UserProfileEntity
import com.ankityadav.yadu.memory.YaduDatabase
import com.ankityadav.yadu.online.OnlineAssistantBridge
import com.ankityadav.yadu.speech.YaduTextToSpeech
import com.ankityadav.yadu.speech.YaduVoiceRecognizer
import com.ankityadav.yadu.ui.LocalModelUi
import com.ankityadav.yadu.ui.PendingMemoryUi
import com.ankityadav.yadu.ui.PersonalAlarmUi
import com.ankityadav.yadu.ui.PersonalMemoryUi
import com.ankityadav.yadu.ui.TrustedContactUi
import com.ankityadav.yadu.ui.UserProfileUi
import com.ankityadav.yadu.ui.YaduUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface YaduUiEvent {
    data object RequestPermissions : YaduUiEvent
    data object LaunchContactPicker : YaduUiEvent
    data class ToggleForegroundService(val enable: Boolean) : YaduUiEvent
    data class LaunchSystemSpeechDialog(val intent: Intent) : YaduUiEvent
}

class YaduViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepo = SettingsRepository(appContext)
    private val memoryDao = YaduDatabase.getInstance(appContext).memoryDao()
    private val memoryEngine = PersonalMemoryEngine(appContext)
    private val modelManager = LocalModelManager(appContext)
    private val callingManager = CallingManager(appContext)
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
            settings = settingsRepo.currentSettings(),
            exactAlarmAllowed = YaduAlarmScheduler.canScheduleExactAlarms(appContext),
            llamaNativeReady = modelManager.isLlamaNativeRuntimeLoaded()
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
            if (pendingFollowUpListening && settingsRepo.currentSettings().permissions.autoFollowUp) {
                pendingFollowUpListening = false
                startVoiceListeningInternal()
            } else {
                pendingFollowUpListening = false
            }
        }
    }

    private val voiceRecognizer = YaduVoiceRecognizer(
        context = appContext,
        onReady = {
            _uiState.update {
                it.copy(
                    mode = AssistantMode.LISTENING,
                    partialText = "",
                    hasError = false,
                    blockedPermission = null,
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
            _uiState.update { it.copy(recognizedText = recognized, partialText = "", hasError = false) }
            submitCommand(recognized)
        },
        onErrorMessage = { err ->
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
                    blockedPermission = "microphone",
                    responseText = "Microphone permission is required to listen.",
                    statusDetail = "Grant Microphone permission to enable voice commands."
                )
            }
            _events.tryEmit(YaduUiEvent.RequestPermissions)
        },
        onSystemDialogFallback = { speechIntent ->
            _uiState.update {
                it.copy(
                    mode = AssistantMode.LISTENING,
                    hasError = false,
                    statusDetail = "Listening via system voice sheet..."
                )
            }
            _events.tryEmit(YaduUiEvent.LaunchSystemSpeechDialog(speechIntent))
        }
    )

    private val connectivityManager =
        appContext.getSystemService(ConnectivityManager::class.java)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateNetworkStatus(true)
        override fun onLost(network: Network) = updateNetworkStatus(onlineBridge.isNetworkAvailable())
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            updateNetworkStatus(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        }
    }

    init {
        refreshPermissionsAndStatus()
        refreshLocalModels()
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register NetworkCallback: ${e.message}")
        }

        viewModelScope.launch(Dispatchers.IO) {
            YaduAlarmScheduler.rescheduleAllEnabled(appContext)
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { latestSettings ->
                _uiState.update { it.copy(settings = latestSettings) }
            }
        }

        viewModelScope.launch {
            memoryDao.observeTrustedContacts().collect { list ->
                _uiState.update { state ->
                    state.copy(
                        trustedContacts = list.map {
                            TrustedContactUi(it.id, it.name, it.nickname, it.phone, it.enabled)
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            memoryDao.observePersonalAlarms().collect { list ->
                _uiState.update { state ->
                    state.copy(
                        alarms = list.map {
                            PersonalAlarmUi(
                                id = it.id,
                                hour = it.hour,
                                minute = it.minute,
                                label = it.label,
                                category = it.category,
                                daysCsv = it.daysCsv,
                                repeatDaily = it.repeatDaily,
                                customVoiceMessage = it.customVoiceMessage,
                                snoozeMinutes = it.snoozeMinutes,
                                enabled = it.enabled
                            )
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            memoryEngine.memoriesFlow.collect { list ->
                _uiState.update { state ->
                    state.copy(
                        memories = list.map {
                            PersonalMemoryUi(it.id, it.category, it.key, it.content, it.confidence)
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            memoryEngine.pendingSuggestionsFlow.collect { list ->
                _uiState.update { state ->
                    state.copy(
                        pendingMemories = list.map {
                            PendingMemoryUi(it.id, it.category, it.content, it.reason)
                        }
                    )
                }
            }
        }

        viewModelScope.launch {
            memoryEngine.profileFlow.collect { prof ->
                if (prof != null) {
                    _uiState.update {
                        it.copy(
                            userProfile = UserProfileUi(
                                name = prof.name,
                                role = prof.role,
                                skillsCsv = prof.skillsCsv,
                                projectsCsv = prof.projectsCsv,
                                preferredStyle = prof.preferredStyle,
                                isOwnerPreset = prof.isOwnerPreset
                            )
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            WakeWordBus.events.collect {
                startVoiceListeningInternal()
            }
        }
    }

    private fun refreshLocalModels() {
        viewModelScope.launch(Dispatchers.IO) {
            val evals = modelManager.evaluateAllModels()
            _uiState.update { state ->
                state.copy(
                    localModels = evals.map {
                        LocalModelUi(
                            id = it.spec.id,
                            displayName = it.spec.displayName,
                            quantization = it.spec.quantization,
                            sizeMb = it.spec.sizeMb,
                            minRamMb = it.spec.minRamMb,
                            compatible = it.compatible,
                            installed = it.installed,
                            compatibilityNote = it.compatibilityNote,
                            description = it.spec.description
                        )
                    }
                )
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
                exactAlarmAllowed = YaduAlarmScheduler.canScheduleExactAlarms(appContext),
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
                    blockedPermission = "microphone",
                    responseText = "Microphone permission is required to speak with Yadu.",
                    statusDetail = "Grant Microphone in Settings to continue"
                )
            }
        }
    }

    fun onSystemSpeechDialogResult(recognized: String?) {
        val cleaned = YaduVoiceRecognizer.sanitizeRecognizedSpeech(recognized.orEmpty())
        val online = onlineBridge.isNetworkAvailable()
        if (cleaned.isNotEmpty()) {
            _uiState.update { it.copy(recognizedText = cleaned, partialText = "", hasError = false) }
            submitCommand(cleaned)
        } else {
            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    statusDetail = "Tap the orb to speak"
                )
            }
        }
    }

    fun onCoreOrMicClicked() {
        if (_uiState.value.mode == AssistantMode.LISTENING || voiceRecognizer.isSessionActive()) {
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
        val currentSettings = settingsRepo.currentSettings()
        val online = onlineBridge.isNetworkAvailable()

        if (!currentSettings.permissions.microphone) {
            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    hasError = true,
                    blockedPermission = "microphone",
                    responseText = "Microphone Voice Input is turned off in Settings.",
                    statusDetail = "Customize Permissions in Settings"
                )
            }
            return
        }

        if (voiceRecognizer.isSessionActive()) return
        tts.stop()
        pendingFollowUpListening = false

        if (!voiceRecognizer.hasAudioPermission()) {
            pendingStartMicAfterPermission = true
            _uiState.update {
                it.copy(
                    mode = if (online) AssistantMode.SLEEPING else AssistantMode.OFFLINE,
                    hasError = true,
                    blockedPermission = "microphone",
                    responseText = "Please allow Microphone permission so I can listen.",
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
                blockedPermission = null,
                statusDetail = "Starting microphone..."
            )
        }
        voiceRecognizer.startListening(
            languageCode = currentSettings.languageCode,
            isOnline = online && !currentSettings.offlineOnlyMode,
            playChime = currentSettings.activationSoundEnabled
        )
    }

    fun submitCommand(rawText: String) {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return

        val currentSettings = settingsRepo.currentSettings()
        val online = onlineBridge.isNetworkAvailable()

        _uiState.update {
            it.copy(
                mode = AssistantMode.PROCESSING,
                isOnline = online,
                recognizedText = cleaned,
                partialText = "",
                hasError = false,
                blockedPermission = null,
                statusDetail = "Processing..."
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

            pendingFollowUpListening = result.requiresFollowUpListening && currentSettings.permissions.autoFollowUp

            _uiState.update {
                it.copy(
                    mode = AssistantMode.SPEAKING,
                    isOnline = online,
                    responseText = result.displayText,
                    hasError = !result.actionSuccess,
                    blockedPermission = result.missingPermission,
                    requiresConfirmation = result.requiresConfirmation,
                    statusDetail = if (result.actionSuccess) "" else "Action blocked or unavailable"
                )
            }

            tts.speak(result.speechText, currentSettings)
        }
    }

    fun requestPermissionsExplicitly() {
        _events.tryEmit(YaduUiEvent.RequestPermissions)
    }

    fun updatePermissions(permissions: YaduPermissions) {
        settingsRepo.updatePermissions(permissions)
        _uiState.update { state ->
            val cleared = if (state.blockedPermission != null) null else state.blockedPermission
            state.copy(blockedPermission = cleared)
        }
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

    fun toggleActivationSound(enable: Boolean) = settingsRepo.setActivationSound(enable)
    fun updateSpeechRate(rate: Float) = settingsRepo.setSpeechRate(rate)
    fun updateLanguage(languageCode: String) = settingsRepo.setLanguageCode(languageCode)
    fun updateTheme(themeId: YaduThemeId) = settingsRepo.setTheme(themeId)

    // Trusted Contacts
    fun addTrustedContact(name: String, nickname: String, phone: String) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryDao.upsertTrustedContact(
                TrustedContactEntity(
                    id = "tc-${UUID.randomUUID()}",
                    name = name,
                    nickname = nickname,
                    phone = phone,
                    enabled = true
                )
            )
        }
    }

    fun requestSystemContactPicker() {
        if (!callingManager.hasContactsPermission()) {
            _events.tryEmit(YaduUiEvent.RequestPermissions)
            return
        }
        _events.tryEmit(YaduUiEvent.LaunchContactPicker)
    }

    fun onSystemContactPicked(uri: Uri?) {
        uri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val match = callingManager.parsePickedContact(uri) ?: return@launch
            memoryDao.upsertTrustedContact(
                TrustedContactEntity(
                    id = match.id,
                    name = match.displayName,
                    nickname = "",
                    phone = match.phoneNumber,
                    enabled = true
                )
            )
        }
    }

    fun toggleTrustedContact(id: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = memoryDao.observeTrustedContacts().firstOrNull().orEmpty()
            val target = list.firstOrNull { it.id == id } ?: return@launch
            memoryDao.upsertTrustedContact(target.copy(enabled = enabled, updatedAt = System.currentTimeMillis()))
        }
    }

    fun deleteTrustedContact(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryDao.deleteTrustedContact(id)
        }
    }

    // Alarms & Smart Routines
    fun upsertAlarm(
        hour: Int,
        minute: Int,
        label: String,
        category: String,
        voiceMsg: String,
        repeatDaily: Boolean,
        daysCsv: String,
        snoozeMins: Int
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = PersonalAlarmEntity(
                id = "alarm-${UUID.randomUUID()}",
                hour = hour,
                minute = minute,
                label = label,
                category = category,
                daysCsv = daysCsv,
                repeatDaily = repeatDaily,
                customVoiceMessage = voiceMsg,
                snoozeMinutes = snoozeMins,
                speechRate = settingsRepo.currentSettings().speechRate,
                enabled = true
            )
            memoryDao.upsertAlarm(entity)
            YaduAlarmScheduler.scheduleAlarm(appContext, entity)
        }
    }

    fun toggleAlarm(id: String, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = memoryDao.getAlarmById(id) ?: return@launch
            val updated = existing.copy(enabled = enabled, updatedAt = System.currentTimeMillis())
            memoryDao.upsertAlarm(updated)
            if (enabled) YaduAlarmScheduler.scheduleAlarm(appContext, updated)
            else YaduAlarmScheduler.cancelAlarm(appContext, id)
        }
    }

    fun deleteAlarm(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            YaduAlarmScheduler.cancelAlarm(appContext, id)
            memoryDao.deleteAlarm(id)
        }
    }

    // Personality & Voice
    fun savePersonality(
        name: String,
        wakeWord: String,
        greeting: String,
        pitch: Float,
        tone: String,
        length: String,
        wakeupMsg: String,
        sleepMsg: String
    ) {
        settingsRepo.updatePersonalityAndVoice(
            assistantName = name,
            wakeWord = wakeWord,
            preferredGreeting = greeting,
            speechPitch = pitch,
            personalityTone = tone,
            responseLength = length,
            customWakeupMessage = wakeupMsg,
            customSleepMessage = sleepMsg
        )
    }

    fun previewVoice() {
        val s = settingsRepo.currentSettings()
        val msg = "Hello! I am ${s.assistantName}. ${s.preferredGreeting}"
        tts.speak(msg, s)
    }

    // Personal Memory & Profile
    fun toggleMemory(enabled: Boolean, approvalRequired: Boolean) {
        settingsRepo.setMemorySettings(enabled, approvalRequired)
    }

    fun saveUserProfile(profile: UserProfileUi) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryEngine.saveProfile(
                UserProfileEntity(
                    id = 1,
                    name = profile.name,
                    role = profile.role,
                    skillsCsv = profile.skillsCsv,
                    projectsCsv = profile.projectsCsv,
                    preferredStyle = profile.preferredStyle,
                    isOwnerPreset = profile.isOwnerPreset
                )
            )
        }
    }

    fun installOwnerPreset() {
        viewModelScope.launch(Dispatchers.IO) {
            memoryEngine.installAnkitOwnerPreset()
        }
    }

    fun resetFreshProfile() {
        viewModelScope.launch(Dispatchers.IO) {
            memoryEngine.resetProfileToFresh()
        }
    }

    fun approvePendingMemory(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val item = memoryEngine.pendingSuggestionsFlow.firstOrNull()?.firstOrNull { it.id == id } ?: return@launch
            memoryEngine.approvePending(item)
        }
    }

    fun rejectPendingMemory(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryEngine.rejectPending(id)
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryEngine.deleteMemory(id)
        }
    }

    fun clearAllPersonalData() {
        viewModelScope.launch(Dispatchers.IO) {
            memoryEngine.clearAllPersonalData()
        }
    }

    // Local Models & Privacy
    fun downloadModel(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(modelDownloadProgress = 0, modelStatusMessage = "Downloading $id...") }
            val res = modelManager.downloadModel(id) { pct ->
                _uiState.update { it.copy(modelDownloadProgress = pct) }
            }
            _uiState.update {
                it.copy(
                    modelDownloadProgress = null,
                    modelStatusMessage = res.getOrElse { err -> "Download failed: ${err.message}" }
                )
            }
            refreshLocalModels()
        }
    }

    fun selectModel(id: String) = settingsRepo.setSelectedModelId(id)

    fun deleteModel(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            modelManager.deleteModel(id)
            if (settingsRepo.currentSettings().selectedModelId == id) {
                settingsRepo.setSelectedModelId("yadu-rule-core")
            }
            refreshLocalModels()
        }
    }

    fun toggleOfflineOnly(enabled: Boolean) = settingsRepo.setOfflineOnlyMode(enabled)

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
