package com.ankityadav.yadu

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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

    private val pickContactLauncher = registerForActivityResult(
        ActivityResultContracts.PickContact()
    ) { contactUri ->
        viewModel.onSystemContactPicked(contactUri)
    }

    private val openExcelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.handlePickedKnowledgeUri(uri, replaceMode = false)
        }
    }

    private val openDocxLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.handlePickedKnowledgeUri(uri, replaceMode = false)
        }
    }

    private val replaceDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.handlePickedKnowledgeUri(uri, replaceMode = true)
        }
    }

    private val createExcelTemplateLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        viewModel.writeSampleExcelToUri(uri)
    }

    private val createPdfGuideLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        viewModel.writePdfGuideToUri(uri)
    }

    private val screenCaptureConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenCaptureConsentResult(result.resultCode, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        viewModel.handleSpotifyAuthRedirect(intent?.data)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    viewModel.events.collect { event ->
                        when (event) {
                            YaduUiEvent.RequestPermissions -> requestPermissions()
                            YaduUiEvent.LaunchContactPicker -> {
                                runCatching { pickContactLauncher.launch(null) }
                            }
                            is YaduUiEvent.ToggleForegroundService -> {
                                if (event.enable) startVoiceForegroundService()
                                else stopVoiceForegroundService()
                            }
                            is YaduUiEvent.LaunchSystemSpeechDialog -> {
                                runCatching { speechDialogFallbackLauncher.launch(event.intent) }
                                    .onFailure { viewModel.onSystemSpeechDialogResult(null) }
                            }
                            YaduUiEvent.LaunchExcelPicker -> {
                                runCatching {
                                    openExcelLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "*/*"
                                        )
                                    )
                                }
                            }
                            YaduUiEvent.LaunchDocumentPicker -> {
                                runCatching {
                                    openDocxLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                            "text/plain",
                                            "application/pdf",
                                            "*/*"
                                        )
                                    )
                                }
                            }
                            is YaduUiEvent.LaunchReplaceDocPicker -> {
                                runCatching {
                                    replaceDocLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                            "text/csv",
                                            "text/plain",
                                            "application/pdf",
                                            "*/*"
                                        )
                                    )
                                }
                            }
                            is YaduUiEvent.CreateTemplateExcel -> {
                                runCatching { createExcelTemplateLauncher.launch(event.suggestedName) }
                            }
                            is YaduUiEvent.CreatePdfGuide -> {
                                runCatching { createPdfGuideLauncher.launch(event.suggestedName) }
                            }
                            YaduUiEvent.OpenAccessibilitySettings -> {
                                runCatching {
                                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            }
                            YaduUiEvent.RequestScreenCaptureConsent -> {
                                runCatching {
                                    val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                    val captureIntent = mpm?.createScreenCaptureIntent()
                                    if (captureIntent != null) {
                                        screenCaptureConsentLauncher.launch(captureIntent)
                                    }
                                }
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
                onUpdateTheme = { themeId -> viewModel.updateTheme(themeId) },
                onAddTrustedContact = { n, nick, p -> viewModel.addTrustedContact(n, nick, p) },
                onPickSystemContact = { viewModel.requestSystemContactPicker() },
                onToggleTrustedContact = { id, en -> viewModel.toggleTrustedContact(id, en) },
                onDeleteTrustedContact = { id -> viewModel.deleteTrustedContact(id) },
                onUpsertAlarm = { h, m, lbl, cat, msg, rep, days, sn ->
                    viewModel.upsertAlarm(h, m, lbl, cat, msg, rep, days, sn)
                },
                onToggleAlarm = { id, en -> viewModel.toggleAlarm(id, en) },
                onDeleteAlarm = { id -> viewModel.deleteAlarm(id) },
                onSavePersonality = { n, w, g, p, t, l, wm, sm ->
                    viewModel.savePersonality(n, w, g, p, t, l, wm, sm)
                },
                onPreviewVoice = { viewModel.previewVoice() },
                onToggleMemory = { en, app -> viewModel.toggleMemory(en, app) },
                onSaveProfile = { prof -> viewModel.saveUserProfile(prof) },
                onInstallOwnerPreset = { viewModel.installOwnerPreset() },
                onResetFreshProfile = { viewModel.resetFreshProfile() },
                onApprovePendingMemory = { id -> viewModel.approvePendingMemory(id) },
                onRejectPendingMemory = { id -> viewModel.rejectPendingMemory(id) },
                onDeleteMemory = { id -> viewModel.deleteMemory(id) },
                onClearAllPersonalData = { viewModel.clearAllPersonalData() },
                onDownloadModel = { id -> viewModel.downloadModel(id) },
                onSelectModel = { id -> viewModel.selectModel(id) },
                onDeleteModel = { id -> viewModel.deleteModel(id) },
                onToggleOfflineOnly = { en -> viewModel.toggleOfflineOnly(en) },
                onTriggerRoutine = { cmd -> viewModel.submitCommand(cmd) },
                onTogglePersonalKnowledge = { en -> viewModel.togglePersonalKnowledge(en) },
                onChangeProfileScope = { scope -> viewModel.changeProfileScope(scope) },
                onUploadExcel = { viewModel.requestUploadExcel() },
                onUploadDocx = { viewModel.requestUploadDocument() },
                onDownloadSampleExcel = { viewModel.requestDownloadSampleExcel() },
                onDownloadPdfInstructions = { viewModel.requestDownloadPdfInstructions() },
                onApproveStagedPreview = { ids -> viewModel.approveStagedPreview(ids) },
                onCancelStagedPreview = { viewModel.cancelStagedPreview() },
                onToggleKnowledgeDoc = { id, en -> viewModel.toggleKnowledgeDocumentEnabled(id, en) },
                onReprocessKnowledgeDoc = { id -> viewModel.reprocessKnowledgeDocument(id) },
                onReplaceKnowledgeDoc = { id -> viewModel.requestReplaceKnowledgeDocument(id) },
                onDeleteKnowledgeDoc = { id -> viewModel.deleteKnowledgeDocument(id) },
                onDeleteKnowledgeRecord = { recId, docId -> viewModel.deleteKnowledgeRecord(recId, docId) },
                onRebuildKnowledgeIndex = { viewModel.rebuildKnowledgeIndex() },
                onClearKnowledgeBase = { viewModel.clearKnowledgeBase() },
                onSaveSpotifyPlaylist = { url, def -> viewModel.saveSpotifyPlaylist(url, def) },
                onSaveSpotifyClientId = { cid -> viewModel.saveSpotifyClientId(cid) },
                onConnectSpotify = { viewModel.connectSpotify() },
                onTestSpotifyPlaylist = { viewModel.testSpotifyPlaylist() },
                onPlaySpotifyPlaylist = { viewModel.playSpotifyFavouritePlaylist() },
                onPauseSpotifyPlayback = { viewModel.pauseSpotifyPlayback() },
                onNextSpotifyTrack = { viewModel.nextSpotifyTrack() },
                onPreviousSpotifyTrack = { viewModel.previousSpotifyTrack() },
                onDisconnectSpotify = { viewModel.disconnectSpotify() },
                onRemoveSpotifyPlaylist = { viewModel.removeSpotifyPlaylist() },
                onToggleDefaultSpotifyPlaylist = { def -> viewModel.toggleDefaultSpotifyPlaylist(def) },
                onInstallSpotifyApp = { viewModel.installSpotifyApp() },
                onToggleScreenAutomation = { en -> viewModel.toggleScreenAutomation(en) },
                onToggleVoiceOperator = { en -> viewModel.toggleVoiceOperator(en) },
                onToggleConfirmSensitiveActions = { en -> viewModel.toggleConfirmSensitiveActions(en) },
                onToggleLocalOcrFallback = { en -> viewModel.toggleLocalOcrFallback(en) },
                onOpenAccessibilitySettings = { viewModel.requestOpenAccessibilitySettings() },
                onRequestScreenCaptureConsent = { viewModel.requestScreenCaptureConsent() },
                onRevokeScreenCaptureConsent = { viewModel.revokeScreenCaptureConsent() },
                onStopAutomation = { viewModel.stopScreenAutomation() }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleSpotifyAuthRedirect(intent.data)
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
