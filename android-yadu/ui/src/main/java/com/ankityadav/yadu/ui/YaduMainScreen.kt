package com.ankityadav.yadu.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankityadav.yadu.core.AssistantMode
import com.ankityadav.yadu.core.DeveloperIdentity
import com.ankityadav.yadu.core.YaduPermissions
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.core.YaduThemeId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class TrustedContactUi(
    val id: String,
    val name: String,
    val nickname: String,
    val phone: String,
    val enabled: Boolean
)

data class PersonalAlarmUi(
    val id: String,
    val hour: Int,
    val minute: Int,
    val label: String,
    val category: String,
    val daysCsv: String,
    val repeatDaily: Boolean,
    val customVoiceMessage: String,
    val snoozeMinutes: Int,
    val enabled: Boolean
)

data class PersonalMemoryUi(
    val id: String,
    val category: String,
    val key: String,
    val content: String,
    val confidence: Float
)

data class PendingMemoryUi(
    val id: String,
    val category: String,
    val content: String,
    val reason: String
)

data class UserProfileUi(
    val name: String = "",
    val role: String = "",
    val skillsCsv: String = "",
    val projectsCsv: String = "",
    val preferredStyle: String = "Practical step-by-step",
    val isOwnerPreset: Boolean = false
)

data class LocalModelUi(
    val id: String,
    val displayName: String,
    val quantization: String,
    val sizeMb: Int,
    val minRamMb: Int,
    val compatible: Boolean,
    val installed: Boolean,
    val compatibilityNote: String,
    val description: String
)

data class KnowledgeDocumentUi(
    val id: String,
    val profileScopeId: String,
    val fileName: String,
    val fileType: String,
    val fileSizeBytes: Long,
    val status: String,
    val indexStatus: String,
    val enabled: Boolean,
    val recordCount: Int,
    val worksheetNames: List<String>
)

data class KnowledgeRecordUi(
    val id: String,
    val documentId: String,
    val documentName: String,
    val worksheetOrSection: String,
    val rowNumber: Int,
    val normalizedCategory: String,
    val entityTitle: String,
    val content: String
)

data class KnowledgeConflictUi(
    val id: String,
    val factKey: String,
    val existingContent: String,
    val existingSource: String,
    val incomingContent: String,
    val incomingSource: String
)

data class KnowledgePreviewUi(
    val document: KnowledgeDocumentUi,
    val records: List<KnowledgeRecordUi>,
    val duplicateCount: Int,
    val skippedEmptyRows: Int,
    val conflicts: List<KnowledgeConflictUi>,
    val replacingDocumentId: String? = null
)

data class SpotifyMusicUiState(
    val userId: String = "default",
    val playlistUrl: String = "",
    val playlistUri: String = "",
    val playlistId: String = "",
    val playlistName: String = "",
    val isDefaultPlaylist: Boolean = false,
    val connectionStatus: String = "DISCONNECTED",
    val spotifyInstalled: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrackTitle: String = "",
    val currentTrackArtist: String = "",
    val clientId: String = "",
    val statusMessage: String = ""
)

data class AutomationTaskUi(
    val id: String,
    val rawCommand: String,
    val normalizedIntent: String,
    val status: String,
    val planSummary: String,
    val completedSteps: Int,
    val stepCount: Int
)

data class ScreenAutomationUiState(
    val accessibilityEnabled: Boolean = false,
    val accessibilityConnected: Boolean = false,
    val screenCaptureGranted: Boolean = false,
    val agentState: String = "IDLE",
    val currentStepLabel: String = "",
    val lastResultMessage: String = "",
    val completedSteps: Int = 0,
    val totalSteps: Int = 0,
    val recentTasks: List<AutomationTaskUi> = emptyList()
)

data class YaduUiState(
    val mode: AssistantMode = AssistantMode.SLEEPING,
    val isOnline: Boolean = true,
    val micPermissionGranted: Boolean = false,
    val contactsPermissionGranted: Boolean = false,
    val callPermissionGranted: Boolean = false,
    val exactAlarmAllowed: Boolean = true,
    val speechAvailable: Boolean = true,
    val rmsLevel: Float = 0.2f,
    val recognizedText: String = "",
    val partialText: String = "",
    val responseText: String = "How can I help you?",
    val statusDetail: String = "",
    val hasError: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val blockedPermission: String? = null,
    val settings: YaduSettings = YaduSettings(),
    val trustedContacts: List<TrustedContactUi> = emptyList(),
    val alarms: List<PersonalAlarmUi> = emptyList(),
    val memories: List<PersonalMemoryUi> = emptyList(),
    val pendingMemories: List<PendingMemoryUi> = emptyList(),
    val userProfile: UserProfileUi = UserProfileUi(),
    val localModels: List<LocalModelUi> = emptyList(),
    val modelDownloadProgress: Int? = null,
    val modelStatusMessage: String = "",
    val llamaNativeReady: Boolean = false,
    val knowledgeDocuments: List<KnowledgeDocumentUi> = emptyList(),
    val knowledgeRecords: List<KnowledgeRecordUi> = emptyList(),
    val stagedKnowledgePreview: KnowledgePreviewUi? = null,
    val knowledgeStatusMessage: String = "",
    val knowledgeErrorMessage: String = "",
    val spotifyMusic: SpotifyMusicUiState = SpotifyMusicUiState(),
    val screenAutomation: ScreenAutomationUiState = ScreenAutomationUiState()
)

@Composable
fun YaduMainScreen(
    uiState: YaduUiState,
    onCoreOrMicClick: () -> Unit,
    onConfirmYes: () -> Unit,
    onConfirmNo: () -> Unit,
    onRequestPermissions: () -> Unit,
    onUpdatePermissions: (YaduPermissions) -> Unit,
    onToggleBackgroundListening: (Boolean) -> Unit,
    onToggleActivationSound: (Boolean) -> Unit,
    onUpdateSpeechRate: (Float) -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onUpdateTheme: (YaduThemeId) -> Unit,
    onAddTrustedContact: (name: String, nickname: String, phone: String) -> Unit = { _, _, _ -> },
    onPickSystemContact: () -> Unit = {},
    onToggleTrustedContact: (id: String, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteTrustedContact: (id: String) -> Unit = {},
    onUpsertAlarm: (hour: Int, minute: Int, label: String, category: String, voiceMsg: String, repeatDaily: Boolean, daysCsv: String, snoozeMins: Int) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onToggleAlarm: (id: String, enabled: Boolean) -> Unit = { _, _ -> },
    onDeleteAlarm: (id: String) -> Unit = {},
    onSavePersonality: (name: String, wakeWord: String, greeting: String, pitch: Float, tone: String, length: String, wakeupMsg: String, sleepMsg: String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onPreviewVoice: () -> Unit = {},
    onToggleMemory: (enabled: Boolean, approvalRequired: Boolean) -> Unit = { _, _ -> },
    onSaveProfile: (UserProfileUi) -> Unit = {},
    onInstallOwnerPreset: () -> Unit = {},
    onResetFreshProfile: () -> Unit = {},
    onApprovePendingMemory: (id: String) -> Unit = {},
    onRejectPendingMemory: (id: String) -> Unit = {},
    onDeleteMemory: (id: String) -> Unit = {},
    onClearAllPersonalData: () -> Unit = {},
    onDownloadModel: (id: String) -> Unit = {},
    onSelectModel: (id: String) -> Unit = {},
    onDeleteModel: (id: String) -> Unit = {},
    onToggleOfflineOnly: (Boolean) -> Unit = {},
    onTriggerRoutine: (String) -> Unit = {},
    onTogglePersonalKnowledge: (Boolean) -> Unit = {},
    onChangeProfileScope: (String) -> Unit = {},
    onUploadExcel: () -> Unit = {},
    onUploadDocx: () -> Unit = {},
    onDownloadSampleExcel: () -> Unit = {},
    onDownloadPdfInstructions: () -> Unit = {},
    onApproveStagedPreview: (Set<String>) -> Unit = {},
    onCancelStagedPreview: () -> Unit = {},
    onToggleKnowledgeDoc: (String, Boolean) -> Unit = { _, _ -> },
    onReprocessKnowledgeDoc: (String) -> Unit = {},
    onReplaceKnowledgeDoc: (String) -> Unit = {},
    onDeleteKnowledgeDoc: (String) -> Unit = {},
    onDeleteKnowledgeRecord: (String, String) -> Unit = { _, _ -> },
    onRebuildKnowledgeIndex: () -> Unit = {},
    onClearKnowledgeBase: () -> Unit = {},
    onSaveSpotifyPlaylist: (String, Boolean) -> Unit = { _, _ -> },
    onSaveSpotifyClientId: (String) -> Unit = {},
    onConnectSpotify: () -> Unit = {},
    onTestSpotifyPlaylist: () -> Unit = {},
    onPlaySpotifyPlaylist: () -> Unit = {},
    onPauseSpotifyPlayback: () -> Unit = {},
    onNextSpotifyTrack: () -> Unit = {},
    onPreviousSpotifyTrack: () -> Unit = {},
    onDisconnectSpotify: () -> Unit = {},
    onRemoveSpotifyPlaylist: () -> Unit = {},
    onToggleDefaultSpotifyPlaylist: (Boolean) -> Unit = {},
    onInstallSpotifyApp: () -> Unit = {},
    onToggleScreenAutomation: (Boolean) -> Unit = {},
    onToggleVoiceOperator: (Boolean) -> Unit = {},
    onToggleConfirmSensitiveActions: (Boolean) -> Unit = {},
    onToggleLocalOcrFallback: (Boolean) -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onRequestScreenCaptureConsent: () -> Unit = {},
    onRevokeScreenCaptureConsent: () -> Unit = {},
    onStopAutomation: () -> Unit = {}
) {
    val settings = uiState.settings
    val mode = uiState.mode
    var showSettings by remember { mutableStateOf(false) }

    val (accent, accentSecondary) = when (settings.themeId) {
        YaduThemeId.SIRI_PRISM -> Color(0xFF60A5FA) to Color(0xFFC084FC)
        YaduThemeId.CLASSIC_JARVIS_BLUE -> Color(0xFF00D2FF) to Color(0xFF2563EB)
        YaduThemeId.NEON_CYAN -> Color(0xFF22D3EE) to Color(0xFF06B6D4)
        YaduThemeId.PURPLE_AI -> Color(0xFFA855F7) to Color(0xFFEC4899)
        YaduThemeId.RED_IRON_CORE -> Color(0xFFFB7185) to Color(0xFFF97316)
        YaduThemeId.GREEN_MATRIX -> Color(0xFF34D399) to Color(0xFF06B6D4)
        YaduThemeId.CUSTOM -> Color(0xFF60A5FA) to Color(0xFFC084FC)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            background = Color(0xFF03040A),
            surface = Color(0xFF0B0E18),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF8FAFC)
        )
    ) {
        val transition = rememberInfiniteTransition(label = "siri_orb")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )

        if (showSettings) {
            YaduSettingsScreen(
                uiState = uiState,
                accent = accent,
                onBack = { showSettings = false },
                onRequestPermissions = onRequestPermissions,
                onUpdatePermissions = onUpdatePermissions,
                onToggleBackgroundListening = onToggleBackgroundListening,
                onToggleActivationSound = onToggleActivationSound,
                onUpdateSpeechRate = onUpdateSpeechRate,
                onUpdateLanguage = onUpdateLanguage,
                onUpdateTheme = onUpdateTheme,
                onAddTrustedContact = onAddTrustedContact,
                onPickSystemContact = onPickSystemContact,
                onToggleTrustedContact = onToggleTrustedContact,
                onDeleteTrustedContact = onDeleteTrustedContact,
                onUpsertAlarm = onUpsertAlarm,
                onToggleAlarm = onToggleAlarm,
                onDeleteAlarm = onDeleteAlarm,
                onSavePersonality = onSavePersonality,
                onPreviewVoice = onPreviewVoice,
                onToggleMemory = onToggleMemory,
                onSaveProfile = onSaveProfile,
                onInstallOwnerPreset = onInstallOwnerPreset,
                onResetFreshProfile = onResetFreshProfile,
                onApprovePendingMemory = onApprovePendingMemory,
                onRejectPendingMemory = onRejectPendingMemory,
                onDeleteMemory = onDeleteMemory,
                onClearAllPersonalData = onClearAllPersonalData,
                onDownloadModel = onDownloadModel,
                onSelectModel = onSelectModel,
                onDeleteModel = onDeleteModel,
                onToggleOfflineOnly = onToggleOfflineOnly,
                onTriggerRoutine = onTriggerRoutine,
                onTogglePersonalKnowledge = onTogglePersonalKnowledge,
                onChangeProfileScope = onChangeProfileScope,
                onUploadExcel = onUploadExcel,
                onUploadDocx = onUploadDocx,
                onDownloadSampleExcel = onDownloadSampleExcel,
                onDownloadPdfInstructions = onDownloadPdfInstructions,
                onApproveStagedPreview = onApproveStagedPreview,
                onCancelStagedPreview = onCancelStagedPreview,
                onToggleKnowledgeDoc = onToggleKnowledgeDoc,
                onReprocessKnowledgeDoc = onReprocessKnowledgeDoc,
                onReplaceKnowledgeDoc = onReplaceKnowledgeDoc,
                onDeleteKnowledgeDoc = onDeleteKnowledgeDoc,
                onDeleteKnowledgeRecord = onDeleteKnowledgeRecord,
                onRebuildKnowledgeIndex = onRebuildKnowledgeIndex,
                onClearKnowledgeBase = onClearKnowledgeBase,
                onSaveSpotifyPlaylist = onSaveSpotifyPlaylist,
                onSaveSpotifyClientId = onSaveSpotifyClientId,
                onConnectSpotify = onConnectSpotify,
                onTestSpotifyPlaylist = onTestSpotifyPlaylist,
                onPlaySpotifyPlaylist = onPlaySpotifyPlaylist,
                onPauseSpotifyPlayback = onPauseSpotifyPlayback,
                onNextSpotifyTrack = onNextSpotifyTrack,
                onPreviousSpotifyTrack = onPreviousSpotifyTrack,
                onDisconnectSpotify = onDisconnectSpotify,
                onRemoveSpotifyPlaylist = onRemoveSpotifyPlaylist,
                onToggleDefaultSpotifyPlaylist = onToggleDefaultSpotifyPlaylist,
                onInstallSpotifyApp = onInstallSpotifyApp,
                onToggleScreenAutomation = onToggleScreenAutomation,
                onToggleVoiceOperator = onToggleVoiceOperator,
                onToggleConfirmSensitiveActions = onToggleConfirmSensitiveActions,
                onToggleLocalOcrFallback = onToggleLocalOcrFallback,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onRequestScreenCaptureConsent = onRequestScreenCaptureConsent,
                onRevokeScreenCaptureConsent = onRevokeScreenCaptureConsent,
                onStopAutomation = onStopAutomation
            )
            return@MaterialTheme
        }

        val isListening = mode == AssistantMode.LISTENING
        val isSpeaking = mode == AssistantMode.SPEAKING
        val isActiveEdge = isListening || isSpeaking

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF03040A))
        ) {
            if (isActiveEdge) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val glowWidth = 28f
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accent.copy(alpha = 0.26f), Color.Transparent),
                            startX = 0f,
                            endX = glowWidth * 2.5f
                        )
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, accentSecondary.copy(alpha = 0.26f)),
                            startX = size.width - glowWidth * 2.5f,
                            endX = size.width
                        )
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(accentSecondary.copy(alpha = 0.22f), Color.Transparent),
                            startY = 0f,
                            endY = glowWidth * 2.5f
                        )
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, accent.copy(alpha = 0.24f)),
                            startY = size.height - glowWidth * 2.5f,
                            endY = size.height
                        )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = settings.assistantName,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val modeLabel = when (mode) {
                            AssistantMode.LISTENING -> "Listening"
                            AssistantMode.PROCESSING -> "Thinking"
                            AssistantMode.SPEAKING -> "Speaking"
                            AssistantMode.OFFLINE -> "Local"
                            AssistantMode.SLEEPING -> if (uiState.isOnline && settings.permissions.onlineAccess && !settings.offlineOnlyMode) "Ready · Online" else "Ready · Local"
                        }
                        Text(
                            text = modeLabel,
                            color = if (uiState.hasError) Color(0xFFFB7185) else Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                            .clickable { showSettings = true }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text("Settings", color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SiriPrismOrbCanvas(
                        mode = mode,
                        rmsLevel = uiState.rmsLevel,
                        phase = phase,
                        accent = accent,
                        accentSecondary = accentSecondary,
                        useRainbowPrism = settings.themeId == YaduThemeId.SIRI_PRISM,
                        modifier = Modifier
                            .size(256.dp)
                            .clip(CircleShape)
                            .clickable { onCoreOrMicClick() }
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    val transcriptToShow = uiState.partialText.ifBlank { uiState.recognizedText }
                    if (transcriptToShow.isNotBlank()) {
                        Text(
                            text = "\"$transcriptToShow\"",
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Text(
                        text = uiState.responseText,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 25.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )

                    if (uiState.statusDetail.isNotBlank()) {
                        Text(
                            text = uiState.statusDetail,
                            color = if (uiState.hasError) Color(0xFFFB7185) else accent,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    if (uiState.blockedPermission != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { showSettings = true },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color(0xFF03040A)
                            )
                        ) {
                            Text("Customize Permissions", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }

                    if (uiState.requiresConfirmation) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(top = 14.dp)
                        ) {
                            Button(
                                onClick = onConfirmYes,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = Color(0xFF03040A)
                                )
                            ) {
                                Text("Yes, Confirm", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = onConfirmNo,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Cancel", color = Color(0xFFCBD5E1))
                            }
                        }
                    }

                    val isAgentBusy = uiState.screenAutomation.agentState in setOf(
                        "OBSERVING", "EXECUTING", "VERIFYING", "AWAITING_CONFIRMATION", "DISAMBIGUATING"
                    )
                    if (isAgentBusy) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onStopAutomation,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("Stop Automation", color = Color(0xFFFB7185), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    val micBrush = if (isListening) {
                        Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFFEC4899)))
                    } else {
                        Brush.linearGradient(listOf(accent, accentSecondary))
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(micBrush)
                            .clickable { onCoreOrMicClick() }
                    ) {
                        Canvas(modifier = Modifier.size(26.dp)) {
                            val fg = Color.White
                            val w = size.width
                            val h = size.height
                            drawRoundRect(
                                color = fg,
                                topLeft = Offset(w * 0.34f, h * 0.1f),
                                size = Size(w * 0.32f, h * 0.48f),
                                cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                            )
                            drawArc(
                                color = fg,
                                startAngle = 0f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = Offset(w * 0.22f, h * 0.22f),
                                size = Size(w * 0.56f, h * 0.48f),
                                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                            )
                            drawLine(fg, Offset(w * 0.5f, h * 0.7f), Offset(w * 0.5f, h * 0.9f), strokeWidth = 2.6f, cap = StrokeCap.Round)
                            drawLine(fg, Offset(w * 0.32f, h * 0.9f), Offset(w * 0.68f, h * 0.9f), strokeWidth = 2.6f, cap = StrokeCap.Round)
                        }
                    }

                    Text(
                        text = if (isListening) "Listening… tap to stop" else "Tap to speak",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SiriPrismOrbCanvas(
    mode: AssistantMode,
    rmsLevel: Float,
    phase: Float,
    accent: Color,
    accentSecondary: Color,
    useRainbowPrism: Boolean,
    modifier: Modifier = Modifier
) {
    val reactiveBoost = when (mode) {
        AssistantMode.LISTENING -> 0.45f + rmsLevel * 0.65f
        AssistantMode.SPEAKING -> 0.55f + 0.25f * sin(phase * 3f)
        AssistantMode.PROCESSING -> 0.5f
        AssistantMode.OFFLINE -> 0.18f
        AssistantMode.SLEEPING -> 0.22f
    }

    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.37f
        val pulse = 1f + sin(phase * 2f) * (if (mode == AssistantMode.LISTENING || mode == AssistantMode.SPEAKING) 0.055f else 0.025f)
        val orbR = r * pulse

        val cCyan = if (useRainbowPrism) Color(0xFF38BDF8) else accent
        val cViolet = if (useRainbowPrism) Color(0xFFC084FC) else accentSecondary
        val cPink = if (useRainbowPrism) Color(0xFFFB7185) else accentSecondary.copy(alpha = 0.85f)
        val cIndigo = if (useRainbowPrism) Color(0xFF6366F1) else accent.copy(alpha = 0.85f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    cCyan.copy(alpha = 0.26f * reactiveBoost + 0.08f),
                    cViolet.copy(alpha = 0.15f),
                    Color.Transparent
                ),
                center = center,
                radius = orbR * 1.55f
            ),
            radius = orbR * 1.55f,
            center = center
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF0E162B), Color(0xFF040711)),
                center = center,
                radius = orbR
            ),
            radius = orbR,
            center = center
        )

        val lobes = listOf(
            Triple(0f, cCyan, 0.30f),
            Triple(2.094f, cViolet, 0.34f),
            Triple(4.188f, cPink, 0.28f),
            Triple(1.047f, cIndigo, 0.26f)
        )
        for ((offsetAngle, lobeColor, orbitScale) in lobes) {
            val angle = phase + offsetAngle
            val lobeCenter = Offset(
                center.x + cos(angle) * orbR * orbitScale * (0.7f + reactiveBoost * 0.35f),
                center.y + sin(angle * 1.3f) * orbR * orbitScale * (0.7f + reactiveBoost * 0.35f)
            )
            val lobeRadius = orbR * (0.72f + reactiveBoost * 0.18f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lobeColor.copy(alpha = (0.58f + reactiveBoost * 0.22f).coerceAtMost(0.9f)),
                        lobeColor.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = lobeCenter,
                    radius = lobeRadius
                ),
                radius = lobeRadius,
                center = lobeCenter,
                blendMode = BlendMode.Screen
            )
        }

        if (mode == AssistantMode.LISTENING || mode == AssistantMode.SPEAKING || mode == AssistantMode.PROCESSING) {
            val ribbonColors = listOf(cCyan.copy(alpha = 0.9f), cViolet.copy(alpha = 0.85f), cPink.copy(alpha = 0.78f))
            ribbonColors.forEachIndexed { idx, color ->
                val wavePath = Path()
                val amp = orbR * (0.14f + reactiveBoost * 0.22f) * (1f - idx * 0.22f)
                val freq = 2.2f + idx * 0.85f
                val step = 6
                val startX = center.x - orbR * 0.78f
                val endX = center.x + orbR * 0.78f
                var first = true
                var x = startX
                while (x <= endX) {
                    val normX = (x - startX) / (endX - startX)
                    val envelope = sin(normX * PI).toFloat()
                    val y = center.y + sin(normX * freq * PI.toFloat() + phase * (2f + idx * 0.6f)) * amp * envelope
                    if (first) {
                        wavePath.moveTo(x, y)
                        first = false
                    } else {
                        wavePath.lineTo(x, y)
                    }
                    x += step
                }
                drawPath(
                    path = wavePath,
                    color = color,
                    style = Stroke(width = 4.2f - idx * 0.8f, cap = StrokeCap.Round),
                    blendMode = BlendMode.Screen
                )
            }
        }

        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.42f),
                    cCyan.copy(alpha = 0.35f),
                    cViolet.copy(alpha = 0.35f)
                )
            ),
            radius = orbR,
            center = center,
            style = Stroke(width = 2.4f)
        )

        drawArc(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
            ),
            startAngle = 215f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(center.x - orbR * 0.78f, center.y - orbR * 0.82f),
            size = Size(orbR * 1.56f, orbR * 1.56f),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun YaduSettingsScreen(
    uiState: YaduUiState,
    accent: Color,
    onBack: () -> Unit,
    onRequestPermissions: () -> Unit,
    onUpdatePermissions: (YaduPermissions) -> Unit,
    onToggleBackgroundListening: (Boolean) -> Unit,
    onToggleActivationSound: (Boolean) -> Unit,
    onUpdateSpeechRate: (Float) -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onUpdateTheme: (YaduThemeId) -> Unit,
    onAddTrustedContact: (name: String, nickname: String, phone: String) -> Unit,
    onPickSystemContact: () -> Unit,
    onToggleTrustedContact: (id: String, enabled: Boolean) -> Unit,
    onDeleteTrustedContact: (id: String) -> Unit,
    onUpsertAlarm: (hour: Int, minute: Int, label: String, category: String, voiceMsg: String, repeatDaily: Boolean, daysCsv: String, snoozeMins: Int) -> Unit,
    onToggleAlarm: (id: String, enabled: Boolean) -> Unit,
    onDeleteAlarm: (id: String) -> Unit,
    onSavePersonality: (name: String, wakeWord: String, greeting: String, pitch: Float, tone: String, length: String, wakeupMsg: String, sleepMsg: String) -> Unit,
    onPreviewVoice: () -> Unit,
    onToggleMemory: (enabled: Boolean, approvalRequired: Boolean) -> Unit,
    onSaveProfile: (UserProfileUi) -> Unit,
    onInstallOwnerPreset: () -> Unit,
    onResetFreshProfile: () -> Unit,
    onApprovePendingMemory: (id: String) -> Unit,
    onRejectPendingMemory: (id: String) -> Unit,
    onDeleteMemory: (id: String) -> Unit,
    onClearAllPersonalData: () -> Unit,
    onDownloadModel: (id: String) -> Unit,
    onSelectModel: (id: String) -> Unit,
    onDeleteModel: (id: String) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onTriggerRoutine: (String) -> Unit,
    onTogglePersonalKnowledge: (Boolean) -> Unit,
    onChangeProfileScope: (String) -> Unit,
    onUploadExcel: () -> Unit,
    onUploadDocx: () -> Unit,
    onDownloadSampleExcel: () -> Unit,
    onDownloadPdfInstructions: () -> Unit,
    onApproveStagedPreview: (Set<String>) -> Unit,
    onCancelStagedPreview: () -> Unit,
    onToggleKnowledgeDoc: (String, Boolean) -> Unit,
    onReprocessKnowledgeDoc: (String) -> Unit,
    onReplaceKnowledgeDoc: (String) -> Unit,
    onDeleteKnowledgeDoc: (String) -> Unit,
    onDeleteKnowledgeRecord: (String, String) -> Unit,
    onRebuildKnowledgeIndex: () -> Unit,
    onClearKnowledgeBase: () -> Unit,
    onSaveSpotifyPlaylist: (String, Boolean) -> Unit,
    onSaveSpotifyClientId: (String) -> Unit,
    onConnectSpotify: () -> Unit,
    onTestSpotifyPlaylist: () -> Unit,
    onPlaySpotifyPlaylist: () -> Unit,
    onPauseSpotifyPlayback: () -> Unit,
    onNextSpotifyTrack: () -> Unit,
    onPreviousSpotifyTrack: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onRemoveSpotifyPlaylist: () -> Unit,
    onToggleDefaultSpotifyPlaylist: (Boolean) -> Unit,
    onInstallSpotifyApp: () -> Unit,
    onToggleScreenAutomation: (Boolean) -> Unit,
    onToggleVoiceOperator: (Boolean) -> Unit,
    onToggleConfirmSensitiveActions: (Boolean) -> Unit,
    onToggleLocalOcrFallback: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestScreenCaptureConsent: () -> Unit,
    onRevokeScreenCaptureConsent: () -> Unit,
    onStopAutomation: () -> Unit
) {
    val settings = uiState.settings
    val perms = settings.permissions

    var expandContacts by remember { mutableStateOf(false) }
    var expandAlarms by remember { mutableStateOf(false) }
    var expandPersonality by remember { mutableStateOf(false) }
    var expandMemory by remember { mutableStateOf(false) }
    var expandKnowledge by remember { mutableStateOf(false) }
    var expandModels by remember { mutableStateOf(false) }
    var expandRoutines by remember { mutableStateOf(false) }
    var expandPrivacy by remember { mutableStateOf(false) }
    var expandSpotify by remember { mutableStateOf(false) }
    var expandScreenAutomation by remember { mutableStateOf(false) }
    var spotifyUrlDraft by remember(uiState.spotifyMusic.playlistUrl) { mutableStateOf(uiState.spotifyMusic.playlistUrl) }
    var spotifyClientIdDraft by remember(uiState.spotifyMusic.clientId) { mutableStateOf(uiState.spotifyMusic.clientId) }
    var showKnowledgeRecords by remember { mutableStateOf(false) }
    var knowledgeSearch by remember { mutableStateOf("") }
    var scopeDraft by remember(settings.activeProfileScopeId) { mutableStateOf(settings.activeProfileScopeId) }
    var selectedPreviewIds by remember(uiState.stagedKnowledgePreview?.document?.id) {
        mutableStateOf<Set<String>>(
            uiState.stagedKnowledgePreview?.records?.map { it.id }?.toSet() ?: emptySet()
        )
    }

    // Contact form state
    var contactName by remember { mutableStateOf("") }
    var contactNick by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var contactSearch by remember { mutableStateOf("") }

    // Alarm form state
    var alarmHour by remember { mutableIntStateOf(6) }
    var alarmMinute by remember { mutableIntStateOf(30) }
    var alarmLabel by remember { mutableStateOf("Morning Wake-Up") }
    var alarmCat by remember { mutableStateOf("wakeup") }
    var alarmMsg by remember { mutableStateOf(settings.customWakeupMessage) }

    // Personality draft state
    var draftName by remember { mutableStateOf(settings.assistantName) }
    var draftWake by remember { mutableStateOf(settings.wakeWord) }
    var draftGreet by remember { mutableStateOf(settings.preferredGreeting) }
    var draftTone by remember { mutableStateOf(settings.personalityTone) }
    var draftLength by remember { mutableStateOf(settings.responseLength) }
    var draftPitch by remember { mutableStateOf(settings.speechPitch) }
    var draftWakeMsg by remember { mutableStateOf(settings.customWakeupMessage) }
    var draftSleepMsg by remember { mutableStateOf(settings.customSleepMessage) }

    // Profile draft state
    var profName by remember(uiState.userProfile.name) { mutableStateOf(uiState.userProfile.name) }
    var profRole by remember(uiState.userProfile.role) { mutableStateOf(uiState.userProfile.role) }
    var profSkills by remember(uiState.userProfile.skillsCsv) { mutableStateOf(uiState.userProfile.skillsCsv) }
    var profProjects by remember(uiState.userProfile.projectsCsv) { mutableStateOf(uiState.userProfile.projectsCsv) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF03040A))
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ============================================================
        // PRESERVED TOP HEADER & EXISTING SETTINGS (UNCHANGED LAYOUT)
        // ============================================================
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("YADU Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (uiState.isOnline && !settings.offlineOnlyMode) "Online Ready · Zero Cloud AI Keys" else "Offline Mode · On-Device Core",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
            TextButton(onClick = onBack) {
                Text("Done", color = accent, fontWeight = FontWeight.SemiBold)
            }
        }

        Text("CUSTOMIZE PERMISSIONS", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    onUpdatePermissions(
                        YaduPermissions(
                            microphone = true,
                            autoFollowUp = true,
                            appLaunch = true,
                            onlineAccess = true,
                            contacts = true,
                            phoneCall = true,
                            whatsapp = true,
                            notifications = true,
                            screenAutomation = true
                        )
                    )
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("Allow All", fontSize = 12.sp, color = Color.White) }

            OutlinedButton(
                onClick = {
                    onUpdatePermissions(
                        YaduPermissions(
                            microphone = true,
                            autoFollowUp = true,
                            appLaunch = false,
                            onlineAccess = false,
                            contacts = false,
                            phoneCall = false,
                            whatsapp = false,
                            notifications = true,
                            screenAutomation = false
                        )
                    )
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("Voice Only", fontSize = 12.sp, color = Color.White) }

            OutlinedButton(
                onClick = {
                    onUpdatePermissions(
                        perms.copy(
                            microphone = true,
                            onlineAccess = false,
                            appLaunch = true
                        )
                    )
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("Offline Only", fontSize = 12.sp, color = Color.White) }
        }

        if (!uiState.micPermissionGranted || !uiState.contactsPermissionGranted || !uiState.callPermissionGranted) {
            Button(
                onClick = onRequestPermissions,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A))
            ) {
                Text("Grant Android Mic, Contacts & Phone Access", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        } else {
            Text(
                "Android System Permissions Granted: Microphone, Contacts, Phone",
                color = Color(0xFF34D399),
                fontSize = 12.sp
            )
        }

        PermissionToggleRow(
            title = "Microphone Voice Input",
            subtitle = "Listen to spoken commands from the Siri orb",
            checked = perms.microphone,
            onCheckedChange = { onUpdatePermissions(perms.copy(microphone = it)) }
        )
        PermissionToggleRow(
            title = "Hands-Free Follow-Up",
            subtitle = "Automatically listen for follow-up replies",
            checked = perms.autoFollowUp,
            onCheckedChange = { onUpdatePermissions(perms.copy(autoFollowUp = it)) }
        )
        PermissionToggleRow(
            title = "Open Apps & Websites",
            subtitle = "Launch YouTube, Chrome, Gmail, Maps & system apps",
            checked = perms.appLaunch,
            onCheckedChange = { onUpdatePermissions(perms.copy(appLaunch = it)) }
        )
        PermissionToggleRow(
            title = "Online Search & Weather",
            subtitle = "Allow YouTube/Google searches & live weather",
            checked = perms.onlineAccess,
            onCheckedChange = { onUpdatePermissions(perms.copy(onlineAccess = it)) }
        )
        PermissionToggleRow(
            title = "Contacts Access",
            subtitle = "Look up saved contacts by voice",
            checked = perms.contacts,
            onCheckedChange = { onUpdatePermissions(perms.copy(contacts = it)) }
        )
        PermissionToggleRow(
            title = "Phone Calling",
            subtitle = "Initiate phone calls after voice confirmation",
            checked = perms.phoneCall,
            onCheckedChange = { onUpdatePermissions(perms.copy(phoneCall = it)) }
        )
        PermissionToggleRow(
            title = "WhatsApp Messaging",
            subtitle = "Prepare & open WhatsApp messages by voice",
            checked = perms.whatsapp,
            onCheckedChange = { onUpdatePermissions(perms.copy(whatsapp = it)) }
        )
        PermissionToggleRow(
            title = "Timers, Alarms & Alerts",
            subtitle = "Allow voice timers & alarm clock setup",
            checked = perms.notifications,
            onCheckedChange = { onUpdatePermissions(perms.copy(notifications = it)) }
        )

        Text("VOICE & WAKE SERVICE", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

        PermissionToggleRow(
            title = "Background Wake-Word Service",
            subtitle = "Keep local microphone foreground listener active",
            checked = settings.backgroundListening,
            onCheckedChange = onToggleBackgroundListening
        )
        PermissionToggleRow(
            title = "Activation Chime Sound",
            subtitle = "Play soft acoustic chime before listening",
            checked = settings.activationSoundEnabled,
            onCheckedChange = onToggleActivationSound
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B0E18))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text("Speech Speed: ${String.format(java.util.Locale.ENGLISH, "%.1fx", settings.speechRate)}", color = Color.White, fontSize = 13.sp)
            Slider(
                value = settings.speechRate,
                onValueChange = onUpdateSpeechRate,
                valueRange = 0.6f..1.5f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
        }

        Text("Speech & Reply Language", color = Color(0xFF94A3B8), fontSize = 12.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("auto" to "Auto", "hi" to "Hindi / Hinglish", "en" to "English").forEach { (code, label) ->
                val selected = settings.languageCode == code
                OutlinedButton(
                    onClick = { onUpdateLanguage(code) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
                        contentColor = if (selected) accent else Color(0xFFCBD5E1)
                    )
                ) {
                    Text(label, fontSize = 12.sp)
                }
            }
        }

        Text("ORB SPECTRUM THEME", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                YaduThemeId.SIRI_PRISM to "Siri Prism",
                YaduThemeId.CLASSIC_JARVIS_BLUE to "Ocean Blue",
                YaduThemeId.NEON_CYAN to "Aqua Cyan",
                YaduThemeId.PURPLE_AI to "Orchid Violet",
                YaduThemeId.RED_IRON_CORE to "Sunset Coral",
                YaduThemeId.GREEN_MATRIX to "Mint Aurora"
            ).forEach { (themeId, label) ->
                val selected = settings.themeId == themeId
                OutlinedButton(
                    onClick = { onUpdateTheme(themeId) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
                        contentColor = if (selected) accent else Color(0xFFCBD5E1)
                    )
                ) {
                    Text(label, fontSize = 12.sp)
                }
            }
        }

        // ============================================================
        // APPENDED SETTINGS CARDS (MATCHING EXACT #0B0E18 CARD STYLE)
        // ============================================================

        Text("ADVANCED CONTROLS & PERSONALIZATION", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

        // 1. Trusted Contacts & Voice Calling
        ExpandableSettingsCard(
            title = "Trusted Contacts (${uiState.trustedContacts.size})",
            subtitle = "Add, nickname, import from phone, toggle & confirm voice calls",
            expanded = expandContacts,
            accent = accent,
            onToggleExpand = { expandContacts = !expandContacts }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickSystemContact, modifier = Modifier.weight(1f)) {
                    Text("Import from Phone", fontSize = 12.sp, color = Color.White)
                }
            }
            YaduInputField(value = contactName, onValueChange = { contactName = it }, label = "Name (e.g. Mummy)")
            YaduInputField(value = contactNick, onValueChange = { contactNick = it }, label = "Nickname (optional)")
            YaduInputField(value = contactPhone, onValueChange = { contactPhone = it }, label = "Mobile Number (+91...)")
            Button(
                onClick = {
                    if (contactName.isNotBlank() && contactPhone.isNotBlank()) {
                        onAddTrustedContact(contactName.trim(), contactNick.trim(), contactPhone.trim())
                        contactName = ""; contactNick = ""; contactPhone = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save Trusted Contact", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            YaduInputField(value = contactSearch, onValueChange = { contactSearch = it }, label = "Search trusted contacts...")
            val filtered = uiState.trustedContacts.filter {
                contactSearch.isBlank() ||
                    it.name.contains(contactSearch, ignoreCase = true) ||
                    it.nickname.contains(contactSearch, ignoreCase = true) ||
                    it.phone.contains(contactSearch)
            }
            filtered.forEach { tc ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060812))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (tc.nickname.isNotBlank()) "${tc.name} (${tc.nickname})" else tc.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(tc.phone, color = Color(0xFF64748B), fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = tc.enabled, onCheckedChange = { onToggleTrustedContact(tc.id, it) })
                        TextButton(onClick = { onDeleteTrustedContact(tc.id) }) {
                            Text("Del", color = Color(0xFFFB7185), fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // 2. Personal Alarms, Sleep & Daily Reminders
        ExpandableSettingsCard(
            title = "Personal Alarms & Sleep Reminders (${uiState.alarms.size})",
            subtitle = "Custom TTS wake-up speech, sleep reminder, study & work schedules",
            expanded = expandAlarms,
            accent = accent,
            onToggleExpand = { expandAlarms = !expandAlarms }
        ) {
            if (!uiState.exactAlarmAllowed) {
                Text(
                    "Note: Exact Alarm permission is disabled in Android Settings. Schedules use approximate battery-friendly timing.",
                    color = Color(0xFFFBBF24),
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { alarmHour = (alarmHour + 1) % 24 }) {
                    Text("Hour: ${String.format(java.util.Locale.ENGLISH, "%02d", alarmHour)}", fontSize = 12.sp, color = Color.White)
                }
                OutlinedButton(onClick = { alarmMinute = (alarmMinute + 15) % 60 }) {
                    Text("Min: ${String.format(java.util.Locale.ENGLISH, "%02d", alarmMinute)}", fontSize = 12.sp, color = Color.White)
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("wakeup" to "Wake-Up", "sleep" to "Sleep", "study" to "Study", "work" to "Work").forEach { (cat, lbl) ->
                    OutlinedButton(
                        onClick = {
                            alarmCat = cat
                            if (cat == "sleep") { alarmHour = 22; alarmMinute = 30; alarmLabel = "Sleep Reminder"; alarmMsg = settings.customSleepMessage }
                            if (cat == "study") { alarmHour = 17; alarmMinute = 0; alarmLabel = "Study Reminder"; alarmMsg = settings.customReminderMessage }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (alarmCat == cat) accent.copy(alpha = 0.2f) else Color.Transparent
                        )
                    ) { Text(lbl, fontSize = 11.sp, color = Color.White) }
                }
            }
            YaduInputField(value = alarmLabel, onValueChange = { alarmLabel = it }, label = "Alarm Label")
            YaduInputField(value = alarmMsg, onValueChange = { alarmMsg = it }, label = "Spoken TTS Voice Message")
            Button(
                onClick = {
                    onUpsertAlarm(alarmHour, alarmMinute, alarmLabel.ifBlank { "Yadu Alarm" }, alarmCat, alarmMsg, true, "0,1,2,3,4,5,6", 5)
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Schedule Alarm / Routine", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            uiState.alarms.forEach { al ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060812))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${String.format(java.util.Locale.ENGLISH, "%02d:%02d", al.hour, al.minute)} · ${al.label}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(al.customVoiceMessage.ifBlank { al.category }, color = Color(0xFF64748B), fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = al.enabled, onCheckedChange = { onToggleAlarm(al.id, it) })
                        TextButton(onClick = { onDeleteAlarm(al.id) }) {
                            Text("Del", color = Color(0xFFFB7185), fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // 3. Personality & Voice Customization
        ExpandableSettingsCard(
            title = "Personality & Voice Customization",
            subtitle = "Assistant name, wake phrase, greeting, tone, pitch & voice preview",
            expanded = expandPersonality,
            accent = accent,
            onToggleExpand = { expandPersonality = !expandPersonality }
        ) {
            YaduInputField(value = draftName, onValueChange = { draftName = it }, label = "Assistant Name (default: Yadu)")
            YaduInputField(value = draftWake, onValueChange = { draftWake = it }, label = "Wake Word (e.g. Hey Yadu)")
            YaduInputField(value = draftGreet, onValueChange = { draftGreet = it }, label = "Preferred Greeting")
            Text("Pitch: ${String.format(java.util.Locale.ENGLISH, "%.1f", draftPitch)}", color = Color.White, fontSize = 12.sp)
            Slider(
                value = draftPitch,
                onValueChange = { draftPitch = it },
                valueRange = 0.6f..1.5f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("friendly", "formal", "respectful", "concise").forEach { t ->
                    OutlinedButton(
                        onClick = { draftTone = t },
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (draftTone == t) accent.copy(alpha = 0.2f) else Color.Transparent)
                    ) { Text(t.replaceFirstChar { it.uppercase() }, fontSize = 11.sp, color = Color.White) }
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("brief", "balanced", "detailed").forEach { len ->
                    OutlinedButton(
                        onClick = { draftLength = len },
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (draftLength == len) accent.copy(alpha = 0.2f) else Color.Transparent)
                    ) { Text(len.replaceFirstChar { it.uppercase() }, fontSize = 11.sp, color = Color.White) }
                }
            }
            YaduInputField(value = draftWakeMsg, onValueChange = { draftWakeMsg = it }, label = "Custom Wake-Up Speech")
            YaduInputField(value = draftSleepMsg, onValueChange = { draftSleepMsg = it }, label = "Custom Sleep Reminder Speech")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSavePersonality(draftName, draftWake, draftGreet, draftPitch, draftTone, draftLength, draftWakeMsg, draftSleepMsg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A))
                ) { Text("Save Personality", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                OutlinedButton(onClick = onPreviewVoice) {
                    Text("Preview Voice", fontSize = 12.sp, color = Color.White)
                }
            }
        }

        // 4. Personal Memory
        ExpandableSettingsCard(
            title = "Personal Memory (${uiState.memories.size} saved)",
            subtitle = "Encrypted on-device memory, pending approvals & owner profile",
            expanded = expandMemory,
            accent = accent,
            onToggleExpand = { expandMemory = !expandMemory }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Personal Memory Active", color = Color.White, fontSize = 13.sp)
                Switch(
                    checked = settings.memoryEnabled,
                    onCheckedChange = { onToggleMemory(it, settings.memoryApprovalRequired) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onInstallOwnerPreset, modifier = Modifier.weight(1f)) {
                    Text("Load Owner Profile (Ankit)", fontSize = 11.sp, color = Color.White)
                }
                OutlinedButton(onClick = onResetFreshProfile, modifier = Modifier.weight(1f)) {
                    Text("Fresh Profile", fontSize = 11.sp, color = Color.White)
                }
            }
            YaduInputField(value = profName, onValueChange = { profName = it }, label = "Your Name")
            YaduInputField(value = profRole, onValueChange = { profRole = it }, label = "Role / Study Focus")
            YaduInputField(value = profSkills, onValueChange = { profSkills = it }, label = "Skills (comma separated)")
            YaduInputField(value = profProjects, onValueChange = { profProjects = it }, label = "Projects (comma separated)")
            Button(
                onClick = {
                    onSaveProfile(
                        uiState.userProfile.copy(
                            name = profName.trim(),
                            role = profRole.trim(),
                            skillsCsv = profSkills.trim(),
                            projectsCsv = profProjects.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A))
            ) { Text("Save Profile", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }

            if (uiState.pendingMemories.isNotEmpty()) {
                Text("Pending Approval (${uiState.pendingMemories.size})", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                uiState.pendingMemories.forEach { sug ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF060812))
                            .padding(10.dp)
                    ) {
                        Text("[${sug.category}] ${sug.content}", color = Color.White, fontSize = 12.sp)
                        Text(sug.reason, color = Color(0xFF94A3B8), fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onApprovePendingMemory(sug.id) }) {
                                Text("Approve", color = Color(0xFF34D399), fontSize = 11.sp)
                            }
                            TextButton(onClick = { onRejectPendingMemory(sug.id) }) {
                                Text("Reject", color = Color(0xFFFB7185), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            uiState.memories.take(8).forEach { m ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060812))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("[${m.category}] ${m.key}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(m.content, color = Color.White, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onDeleteMemory(m.id) }) {
                        Text("Del", color = Color(0xFFFB7185), fontSize = 11.sp)
                    }
                }
            }

            OutlinedButton(onClick = onClearAllPersonalData) {
                Text("Clear All Personal Data", color = Color(0xFFFB7185), fontSize = 12.sp)
            }
        }

        // 5. Local AI Models
        ExpandableSettingsCard(
            title = "Local AI Models (Offline Open-Weight)",
            subtitle = "Hardware check, GGUF downloads & active model (${settings.selectedModelId})",
            expanded = expandModels,
            accent = accent,
            onToggleExpand = { expandModels = !expandModels }
        ) {
            Text(
                text = if (uiState.llamaNativeReady) {
                    "Native llama.cpp JNI engine ready."
                } else {
                    "Deterministic Intent + Math Engine active. Optional GGUF LLM runtime activates when libyadu_llama.so is present."
                },
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
            uiState.modelDownloadProgress?.let { pct ->
                Text("Downloading model: $pct%", color = accent, fontSize = 12.sp)
            }
            if (uiState.modelStatusMessage.isNotBlank()) {
                Text(uiState.modelStatusMessage, color = Color(0xFF34D399), fontSize = 11.sp)
            }
            uiState.localModels.forEach { m ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060812))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${m.displayName} (${m.sizeMb} MB · ${m.quantization})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(m.compatibilityNote, color = if (m.compatible) Color(0xFF34D399) else Color(0xFFFBBF24), fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (m.installed) {
                            OutlinedButton(onClick = { onSelectModel(m.id) }) {
                                Text(if (settings.selectedModelId == m.id) "Active" else "Select", fontSize = 11.sp, color = accent)
                            }
                            if (m.id != "yadu-rule-core") {
                                TextButton(onClick = { onDeleteModel(m.id) }) {
                                    Text("Delete", color = Color(0xFFFB7185), fontSize = 11.sp)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onDownloadModel(m.id) },
                                enabled = m.compatible
                            ) {
                                Text(if (m.compatible) "Download GGUF" else "Insufficient RAM/Storage", fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 6. Smart Routines
        ExpandableSettingsCard(
            title = "Smart Routines",
            subtitle = "Study Mode, Good Night & Morning Wake routines",
            expanded = expandRoutines,
            accent = accent,
            onToggleExpand = { expandRoutines = !expandRoutines }
        ) {
            listOf(
                "study mode" to "Study Mode (25 min focus + DND)",
                "good night" to "Good Night (Battery check + Sleep mode)"
            ).forEach { (cmd, desc) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060812))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(desc, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onTriggerRoutine(cmd); onBack() }) {
                        Text("Run", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 7. Privacy & Security
        ExpandableSettingsCard(
            title = "Privacy & Security",
            subtitle = "Offline-Only Mode & Android Keystore AES-256-GCM encryption",
            expanded = expandPrivacy,
            accent = accent,
            onToggleExpand = { expandPrivacy = !expandPrivacy }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Offline-Only Privacy Mode", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("Block all web searches & weather network calls", color = Color(0xFF64748B), fontSize = 11.sp)
                }
                Switch(checked = settings.offlineOnlyMode, onCheckedChange = onToggleOfflineOnly)
            }
            Text(
                "Sensitive local memories are encrypted on-device with Android Keystore AES-256-GCM. Zero cloud AI keys and zero background audio upload.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
        }

        // 8. Personal Yadu Customization (Document-Based Local Knowledge Base & RAG)
        ExpandableSettingsCard(
            title = "Personal Yadu Customization (${uiState.knowledgeDocuments.size} files)",
            subtitle = "Upload Excel/DOCX/PDF/TXT, download template & PDF guide, preview & manage encrypted personal knowledge",
            expanded = expandKnowledge,
            accent = accent,
            onToggleExpand = { expandKnowledge = !expandKnowledge }
        ) {
            Text(
                "Your personal documents remain offline on your device, encrypted via Android Keystore AES-256-GCM, and are never uploaded externally.",
                color = Color(0xFF34D399),
                fontSize = 11.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Personal Knowledge", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("Use approved Excel/DOCX facts in local YADU answers", color = Color(0xFF64748B), fontSize = 11.sp)
                }
                Switch(checked = settings.personalKnowledgeEnabled, onCheckedChange = onTogglePersonalKnowledge)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    YaduInputField(value = scopeDraft, onValueChange = { scopeDraft = it }, label = "Profile Scope ID (default, work)")
                }
                OutlinedButton(onClick = { onChangeProfileScope(scopeDraft.trim().ifEmpty { "default" }) }) {
                    Text("Apply", fontSize = 11.sp, color = accent)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDownloadSampleExcel, modifier = Modifier.weight(1f)) {
                    Text("Download Sample Excel", fontSize = 11.sp, color = Color.White)
                }
                OutlinedButton(onClick = onDownloadPdfInstructions, modifier = Modifier.weight(1f)) {
                    Text("Download PDF Instructions", fontSize = 11.sp, color = Color.White)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onUploadExcel,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Upload Personal Excel", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onUploadDocx,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Upload DOCX Document", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (uiState.knowledgeStatusMessage.isNotBlank()) {
                Text(uiState.knowledgeStatusMessage, color = Color(0xFF34D399), fontSize = 11.sp)
            }
            if (uiState.knowledgeErrorMessage.isNotBlank()) {
                Text(uiState.knowledgeErrorMessage, color = Color(0xFFFB7185), fontSize = 11.sp)
            }

            // Preview Extracted Information (Approval Stage)
            uiState.stagedKnowledgePreview?.let { preview ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF060812))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Preview Extracted Information (${preview.document.fileName})",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${preview.records.size} entries ready · ${preview.duplicateCount} duplicates skipped · ${preview.skippedEmptyRows} blank/placeholder rows skipped",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    if (preview.conflicts.isNotEmpty()) {
                        Text(
                            "Conflict Alert: ${preview.conflicts.size} entry updates differ from existing records (newer entry prioritized).",
                            color = Color(0xFFFBBF24),
                            fontSize = 11.sp
                        )
                    }
                    preview.records.take(15).forEach { rec ->
                        val isChecked = rec.id in selectedPreviewIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPreviewIds = if (isChecked) selectedPreviewIds - rec.id else selectedPreviewIds + rec.id
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isChecked) "[✓] " else "[ ] ", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.worksheetOrSection} · Row ${rec.rowNumber} · ${rec.entityTitle}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                Text(rec.content, color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApproveStagedPreview(selectedPreviewIds) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A))
                        ) {
                            Text("Approve & Save (${selectedPreviewIds.size})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(onClick = onCancelStagedPreview) {
                            Text("Cancel", fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
            }

            // My Knowledge Files
            Text("My Knowledge Files (${uiState.knowledgeDocuments.size})", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            if (uiState.knowledgeDocuments.isEmpty()) {
                Text("No knowledge files uploaded for scope '${settings.activeProfileScopeId}'.", color = Color(0xFF64748B), fontSize = 11.sp)
            } else {
                uiState.knowledgeDocuments.forEach { doc ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF060812))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.fileName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("${doc.fileType.uppercase()} · ${doc.recordCount} facts · ${doc.indexStatus}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                            }
                            Switch(checked = doc.enabled, onCheckedChange = { onToggleKnowledgeDoc(doc.id, it) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { onReprocessKnowledgeDoc(doc.id) }) {
                                Text("Reprocess", color = accent, fontSize = 11.sp)
                            }
                            TextButton(onClick = { onReplaceKnowledgeDoc(doc.id) }) {
                                Text("Replace", color = Color.White, fontSize = 11.sp)
                            }
                            TextButton(onClick = { onDeleteKnowledgeDoc(doc.id) }) {
                                Text("Delete", color = Color(0xFFFB7185), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Manage Knowledge Base (Facts Inspector + Rebuild + Clear)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showKnowledgeRecords = !showKnowledgeRecords }, modifier = Modifier.weight(1f)) {
                    Text(if (showKnowledgeRecords) "Hide Records" else "Manage Knowledge Base (${uiState.knowledgeRecords.size})", fontSize = 11.sp, color = Color.White)
                }
                OutlinedButton(onClick = onRebuildKnowledgeIndex) {
                    Text("Rebuild Knowledge Index", fontSize = 11.sp, color = accent)
                }
            }

            if (showKnowledgeRecords) {
                YaduInputField(value = knowledgeSearch, onValueChange = { knowledgeSearch = it }, label = "Search extracted records...")
                val filteredRecs = uiState.knowledgeRecords.filter {
                    knowledgeSearch.isBlank() ||
                        it.content.contains(knowledgeSearch, ignoreCase = true) ||
                        it.worksheetOrSection.contains(knowledgeSearch, ignoreCase = true) ||
                        it.documentName.contains(knowledgeSearch, ignoreCase = true)
                }
                filteredRecs.take(12).forEach { rec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF060812))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.documentName} · ${rec.worksheetOrSection} · Row ${rec.rowNumber}", color = accent, fontSize = 10.sp)
                            Text(rec.content, color = Color.White, fontSize = 11.sp)
                        }
                        TextButton(onClick = { onDeleteKnowledgeRecord(rec.id, rec.documentId) }) {
                            Text("Del", color = Color(0xFFFB7185), fontSize = 11.sp)
                        }
                    }
                }
            }

            if (uiState.knowledgeDocuments.isNotEmpty() || uiState.knowledgeRecords.isNotEmpty()) {
                OutlinedButton(onClick = onClearKnowledgeBase) {
                    Text("Delete Uploaded Documents & Clear KB", color = Color(0xFFFB7185), fontSize = 11.sp)
                }
            }
        }

        // 9. My Favourite Music (Spotify Integration)
        val spotify = uiState.spotifyMusic
        ExpandableSettingsCard(
            title = "My Favourite Music (${spotify.connectionStatus})",
            subtitle = if (spotify.playlistName.isNotBlank()) {
                "${spotify.playlistName} · ${if (spotify.isPlaying) "Playing" else "Spotify Ready"}"
            } else if (spotify.playlistId.isNotBlank()) {
                "Playlist configured · ${spotify.connectionStatus}"
            } else {
                "Connect Spotify & save your favourite playlist URL"
            },
            expanded = expandSpotify,
            accent = accent,
            onToggleExpand = { expandSpotify = !expandSpotify }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF060812))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "Connection: ${spotify.connectionStatus} · Spotify App: ${if (spotify.spotifyInstalled) "Installed" else "Not Installed"}",
                    color = if (spotify.connectionStatus == "CONNECTED") Color(0xFF34D399) else Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Playlist: ${spotify.playlistName.ifBlank { if (spotify.playlistId.isNotBlank()) "Playlist ${spotify.playlistId}" else "Not Configured" }}",
                    color = Color.White,
                    fontSize = 12.sp
                )
                if (spotify.playlistUrl.isNotBlank()) {
                    Text("Saved URL: ${spotify.playlistUrl}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                }
                Text(
                    "Playback: ${if (spotify.isPlaying) "Playing" else "Idle"}${if (spotify.currentTrackTitle.isNotBlank()) " · ${spotify.currentTrackTitle}${if (spotify.currentTrackArtist.isNotBlank()) " — ${spotify.currentTrackArtist}" else ""}" else ""}",
                    color = accent,
                    fontSize = 11.sp
                )
                if (spotify.statusMessage.isNotBlank()) {
                    Text(spotify.statusMessage, color = Color(0xFFCBD5E1), fontSize = 10.sp)
                }
            }

            PermissionToggleRow(
                title = "Default Favourite Playlist",
                subtitle = "Use saved/default playlist for 'Play music' & 'Gaane baja do'",
                checked = spotify.isDefaultPlaylist,
                onCheckedChange = onToggleDefaultSpotifyPlaylist
            )

            YaduInputField(
                value = spotifyUrlDraft,
                onValueChange = { spotifyUrlDraft = it },
                label = "Spotify Playlist URL (https://open.spotify.com/playlist/...)"
            )
            YaduInputField(
                value = spotifyClientIdDraft,
                onValueChange = { spotifyClientIdDraft = it },
                label = "Spotify App Client ID (PKCE, optional if set in build)"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (spotifyClientIdDraft.isNotBlank()) onSaveSpotifyClientId(spotifyClientIdDraft)
                        onSaveSpotifyPlaylist(spotifyUrlDraft, spotify.isDefaultPlaylist)
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A))
                ) {
                    Text("Save Playlist", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = {
                        if (spotifyClientIdDraft.isNotBlank()) onSaveSpotifyClientId(spotifyClientIdDraft)
                        onConnectSpotify()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (spotify.connectionStatus == "CONNECTED") "Reconnect Spotify" else "Connect Spotify",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTestSpotifyPlaylist, modifier = Modifier.weight(1f)) {
                    Text("Test Playlist", color = accent, fontSize = 11.sp)
                }
                Button(
                    onClick = onPlaySpotifyPlaylist,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DB954), contentColor = Color(0xFF03040A))
                ) {
                    Text("Play Favourite Playlist", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (spotify.isPlaying || spotify.connectionStatus == "CONNECTED") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPreviousSpotifyTrack, modifier = Modifier.weight(1f)) {
                        Text("Previous", color = Color.White, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onPauseSpotifyPlayback, modifier = Modifier.weight(1f)) {
                        Text("Pause", color = Color.White, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onNextSpotifyTrack, modifier = Modifier.weight(1f)) {
                        Text("Next", color = Color.White, fontSize = 11.sp)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!spotify.spotifyInstalled) {
                    OutlinedButton(onClick = onInstallSpotifyApp, modifier = Modifier.weight(1f)) {
                        Text("Install Spotify", color = Color(0xFF1DB954), fontSize = 11.sp)
                    }
                }
                if (spotify.connectionStatus == "CONNECTED") {
                    OutlinedButton(onClick = onDisconnectSpotify, modifier = Modifier.weight(1f)) {
                        Text("Disconnect Spotify", color = Color(0xFFFBBF24), fontSize = 11.sp)
                    }
                }
                OutlinedButton(onClick = onRemoveSpotifyPlaylist, modifier = Modifier.weight(1f)) {
                    Text("Remove Playlist", color = Color(0xFFFB7185), fontSize = 11.sp)
                }
            }
        }

        // 10. Yadu Screen Intelligence & Automation
        val autoState = uiState.screenAutomation
        ExpandableSettingsCard(
            title = "Yadu Screen Intelligence & Automation",
            subtitle = "Accessibility: ${if (autoState.accessibilityEnabled) "ON" else "OFF"} · Capture: ${if (autoState.screenCaptureGranted) "GRANTED" else "OFF"} · Status: ${autoState.agentState}",
            expanded = expandScreenAutomation,
            accent = accent,
            onToggleExpand = { expandScreenAutomation = !expandScreenAutomation }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF060812))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "Accessibility Permission: ${if (autoState.accessibilityConnected) "ACTIVE & CONNECTED" else if (autoState.accessibilityEnabled) "ENABLED" else "NOT GRANTED"}",
                    color = if (autoState.accessibilityEnabled) Color(0xFF34D399) else Color(0xFFFBBF24),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Screen Capture (MediaProjection): ${if (autoState.screenCaptureGranted) "GRANTED (On-Device OCR Ready)" else "NOT GRANTED"}",
                    color = if (autoState.screenCaptureGranted) Color(0xFF34D399) else Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
                Text(
                    "Automation Status: ${autoState.agentState}${if (autoState.totalSteps > 0) " (${autoState.completedSteps}/${autoState.totalSteps} steps)" else ""}",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                if (autoState.currentStepLabel.isNotBlank()) {
                    Text("Step: ${autoState.currentStepLabel}", color = Color.White, fontSize = 11.sp)
                }
                if (autoState.lastResultMessage.isNotBlank()) {
                    Text(autoState.lastResultMessage, color = Color(0xFFCBD5E1), fontSize = 10.sp)
                }
            }

            PermissionToggleRow(
                title = "Enable Screen Automation",
                subtitle = "Allow Yadu to observe non-sensitive UI & execute approved touch steps",
                checked = settings.screenAutomationEnabled && perms.screenAutomation,
                onCheckedChange = { enabled ->
                    onToggleScreenAutomation(enabled)
                    onUpdatePermissions(perms.copy(screenAutomation = enabled))
                }
            )
            PermissionToggleRow(
                title = "Voice Command Control",
                subtitle = "Trigger screen tasks & touch gestures via Hindi/Hinglish/English voice",
                checked = settings.voiceOperatorControlEnabled,
                onCheckedChange = onToggleVoiceOperator
            )
            PermissionToggleRow(
                title = "Confirm Before Sending & Sensitive Actions",
                subtitle = "Always require explicit approval before tapping Send or irreversible actions",
                checked = settings.confirmBeforeSensitiveActions,
                onCheckedChange = onToggleConfirmSensitiveActions
            )
            PermissionToggleRow(
                title = "Local On-Device OCR Fallback (ML Kit)",
                subtitle = "Use offline ML Kit text recognition when UI nodes lack readable labels",
                checked = settings.enableLocalOcrFallback,
                onCheckedChange = onToggleLocalOcrFallback
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF03040A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (autoState.accessibilityEnabled) "Accessibility Settings" else "Enable Accessibility",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (autoState.screenCaptureGranted) {
                    OutlinedButton(onClick = onRevokeScreenCaptureConsent, modifier = Modifier.weight(1f)) {
                        Text("Revoke Screen Capture", color = Color(0xFFFBBF24), fontSize = 11.sp)
                    }
                } else {
                    OutlinedButton(onClick = onRequestScreenCaptureConsent, modifier = Modifier.weight(1f)) {
                        Text("Grant Screen Capture", color = Color.White, fontSize = 11.sp)
                    }
                }
            }

            OutlinedButton(
                onClick = onStopAutomation,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Stop Automation Immediately", color = Color(0xFFFB7185), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            Text(
                "Offline-first privacy: Passwords, OTPs, banking/payment apps, and FLAG_SECURE screens are strictly skipped and never captured or transmitted.",
                color = Color(0xFF34D399),
                fontSize = 10.sp
            )

            if (autoState.recentTasks.isNotEmpty()) {
                Text("Recent Operator Tasks (${autoState.recentTasks.size})", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                autoState.recentTasks.take(5).forEach { task ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF060812))
                            .padding(8.dp)
                    ) {
                        Text("${task.normalizedIntent} · ${task.status} (${task.completedSteps}/${task.stepCount})", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        Text(task.rawCommand, color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }

        // ============================================================
        // VERY LAST SETTINGS SECTION: DEVELOPER INFORMATION
        // ============================================================
        Text("DEVELOPER INFORMATION", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0B0E18))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(DeveloperIdentity.DEVELOPER_NAME, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("${DeveloperIdentity.ROLE} · ${DeveloperIdentity.APP_NAME} (${DeveloperIdentity.ASSISTANT_NAME})", color = accent, fontSize = 12.sp)
            Text(DeveloperIdentity.CATEGORY, color = Color(0xFF94A3B8), fontSize = 12.sp)
            Text(DeveloperIdentity.STACK, color = Color(0xFF64748B), fontSize = 11.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ExpandableSettingsCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    accent: Color,
    onToggleExpand: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0B0E18))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = Color(0xFF64748B), fontSize = 11.sp)
            }
            Text(if (expanded) "Hide" else "Open", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (expanded) {
            content()
        }
    }
}

@Composable
private fun YaduInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = false,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFF60A5FA),
            unfocusedBorderColor = Color(0xFF1E293B),
            focusedLabelColor = Color(0xFF94A3B8),
            unfocusedLabelColor = Color(0xFF64748B)
        )
    )
}

@Composable
private fun PermissionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0B0E18))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color(0xFF64748B), fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
