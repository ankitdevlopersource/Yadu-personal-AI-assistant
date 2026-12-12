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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankityadav.yadu.core.AssistantMode
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.core.YaduThemeId
import kotlin.math.cos
import kotlin.math.sin

data class YaduUiState(
    val mode: AssistantMode = AssistantMode.SLEEPING,
    val isOnline: Boolean = true,
    val micPermissionGranted: Boolean = false,
    val contactsPermissionGranted: Boolean = false,
    val callPermissionGranted: Boolean = false,
    val speechAvailable: Boolean = true,
    val rmsLevel: Float = 0.2f,
    val recognizedText: String = "",
    val partialText: String = "",
    val responseText: String = "Tap the core or speak \"Yadu\", Sir.",
    val statusDetail: String = "",
    val hasError: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val settings: YaduSettings = YaduSettings()
)

@Composable
fun YaduMainScreen(
    uiState: YaduUiState,
    onCoreOrMicClick: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onConfirmYes: () -> Unit,
    onConfirmNo: () -> Unit,
    onRequestPermissions: () -> Unit,
    onToggleBackgroundListening: (Boolean) -> Unit,
    onToggleActivationSound: (Boolean) -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onUpdateTheme: (YaduThemeId) -> Unit
) {
    val settings = uiState.settings
    val mode = uiState.mode
    var showSettings by remember { mutableStateOf(false) }
    var commandText by remember { mutableStateOf("") }

    val accent = when (settings.themeId) {
        YaduThemeId.CLASSIC_JARVIS_BLUE -> Color(0xFF00D2FF)
        YaduThemeId.NEON_CYAN -> Color(0xFF22D3EE)
        YaduThemeId.PURPLE_AI -> Color(0xFFA855F7)
        YaduThemeId.RED_IRON_CORE -> Color(0xFFF43F5E)
        YaduThemeId.GREEN_MATRIX -> Color(0xFF10B981)
        YaduThemeId.CUSTOM -> Color(0xFF00D2FF)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            background = Color(0xFF02040A),
            surface = Color(0xFF080D18),
            onBackground = Color(0xFFF1F5F9),
            onSurface = Color(0xFFF1F5F9)
        )
    ) {
        val transition = rememberInfiniteTransition(label = "yadu_core")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )

        if (showSettings) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF02040A))
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("YADU Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showSettings = false }) { Text("Done", color = accent) }
                }

                if (!uiState.micPermissionGranted || !uiState.contactsPermissionGranted || !uiState.callPermissionGranted) {
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF02040A))
                    ) {
                        Text("Grant Mic, Contacts & Phone Permissions", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text(
                        "Permissions active: Microphone, Contacts, Phone",
                        color = Color(0xFF34D399),
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wake-Word Background Service", color = Color(0xFFE2E8F0), fontSize = 14.sp)
                        Text("Keeps local microphone foreground service active", color = Color(0xFF64748B), fontSize = 11.sp)
                    }
                    Switch(checked = settings.backgroundListening, onCheckedChange = onToggleBackgroundListening)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Activation Chime Sound", color = Color(0xFFE2E8F0), fontSize = 14.sp)
                    Switch(checked = settings.activationSoundEnabled, onCheckedChange = onToggleActivationSound)
                }

                Text("Speech & Response Language", color = Color(0xFF94A3B8), fontSize = 12.sp)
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
                                containerColor = if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
                                contentColor = if (selected) accent else Color(0xFFCBD5E1)
                            )
                        ) {
                            Text(label, fontSize = 12.sp)
                        }
                    }
                }

                Text("Core Theme", color = Color(0xFF94A3B8), fontSize = 12.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        YaduThemeId.CLASSIC_JARVIS_BLUE to "JARVIS Blue",
                        YaduThemeId.PURPLE_AI to "Purple AI",
                        YaduThemeId.RED_IRON_CORE to "Red Core"
                    ).forEach { (themeId, label) ->
                        val selected = settings.themeId == themeId
                        OutlinedButton(
                            onClick = { onUpdateTheme(themeId) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
                                contentColor = if (selected) accent else Color(0xFFCBD5E1)
                            )
                        ) {
                            Text(label, fontSize = 12.sp)
                        }
                    }
                }
            }
            return@MaterialTheme
        }

        // Minimal Full-Screen JARVIS Interface with Edge-to-Edge & Keyboard Safety
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF02040A))
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(settings.assistantName, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val stateLabel = if (uiState.hasError && mode != AssistantMode.LISTENING && mode != AssistantMode.PROCESSING) {
                        "ERROR"
                    } else {
                        mode.name
                    }
                    Text(
                        text = "$stateLabel · ${if (uiState.isOnline) "ONLINE" else "OFFLINE"}",
                        color = if (uiState.hasError) Color(0xFFF43F5E) else Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                TextButton(onClick = { showSettings = true }) {
                    Text("Settings", color = Color(0xFFCBD5E1))
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(250.dp)
                        .clip(CircleShape)
                        .clickable { onCoreOrMicClick() }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2.35f
                        val boost = if (mode == AssistantMode.LISTENING) 1f + uiState.rmsLevel * 0.14f else 1f
                        drawCircle(
                            color = accent.copy(alpha = if (mode == AssistantMode.OFFLINE) 0.2f else 0.3f),
                            radius = radius * 1.12f * boost,
                            style = Stroke(width = 6f)
                        )
                        drawCircle(
                            color = accent,
                            radius = radius * 0.85f * boost,
                            style = Stroke(width = 3f)
                        )
                        if (mode == AssistantMode.LISTENING || mode == AssistantMode.SPEAKING || mode == AssistantMode.PROCESSING) {
                            val rayCount = 28
                            for (i in 0 until rayCount) {
                                val ang = Math.toRadians((i * (360.0 / rayCount)) + phase)
                                val rayBoost = if (mode == AssistantMode.LISTENING) (0.14f + uiState.rmsLevel * 0.22f) else 0.18f
                                val start = Offset(
                                    center.x + (cos(ang) * radius * 0.9f).toFloat(),
                                    center.y + (sin(ang) * radius * 0.9f).toFloat()
                                )
                                val end = Offset(
                                    center.x + (cos(ang) * radius * (1.02f + rayBoost)).toFloat(),
                                    center.y + (sin(ang) * radius * (1.02f + rayBoost)).toFloat()
                                )
                                drawLine(color = accent, start = start, end = end, strokeWidth = 4f)
                            }
                        }
                    }

                    Text(
                        text = when (mode) {
                            AssistantMode.LISTENING -> "LISTENING"
                            AssistantMode.PROCESSING -> "THINKING"
                            AssistantMode.SPEAKING -> "SPEAKING"
                            AssistantMode.OFFLINE -> "OFFLINE\nCORE"
                            AssistantMode.SLEEPING -> settings.assistantName
                        },
                        color = Color(0xFFE0F2FE),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                val transcriptToShow = uiState.partialText.ifBlank { uiState.recognizedText }
                if (transcriptToShow.isNotBlank()) {
                    Text(
                        text = "\"$transcriptToShow\"",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                Text(
                    text = uiState.responseText,
                    color = Color(0xFFE2F1FF),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                if (uiState.statusDetail.isNotBlank()) {
                    Text(
                        text = uiState.statusDetail,
                        color = if (uiState.hasError) Color(0xFFF43F5E) else accent,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (uiState.requiresConfirmation) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        Button(
                            onClick = onConfirmYes,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF02040A))
                        ) {
                            Text("Yes, Confirm", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(onClick = onConfirmNo) {
                            Text("Cancel", color = Color(0xFFCBD5E1))
                        }
                    }
                }
            }

            // Bottom Mic + Command Input + Send Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF080D18))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isListening = mode == AssistantMode.LISTENING
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (isListening) Color(0xFFF43F5E) else accent)
                        .clickable { onCoreOrMicClick() }
                ) {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        val fg = Color(0xFF02040A)
                        val w = size.width
                        val h = size.height
                        // Mic capsule
                        drawRoundRect(
                            color = fg,
                            topLeft = Offset(w * 0.34f, h * 0.1f),
                            size = Size(w * 0.32f, h * 0.48f),
                            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                        )
                        // Mic stand arc (drawArc avoids Path API version differences)
                        drawArc(
                            color = fg,
                            startAngle = 0f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(w * 0.22f, h * 0.22f),
                            size = Size(w * 0.56f, h * 0.48f),
                            style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                        )
                        drawLine(fg, Offset(w * 0.5f, h * 0.7f), Offset(w * 0.5f, h * 0.9f), strokeWidth = 2.4f, cap = StrokeCap.Round)
                        drawLine(fg, Offset(w * 0.32f, h * 0.9f), Offset(w * 0.68f, h * 0.9f), strokeWidth = 2.4f, cap = StrokeCap.Round)
                    }
                }

                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Say \"Yadu\" or type...", color = Color(0xFF64748B), fontSize = 14.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        cursorColor = accent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val trimmed = commandText.trim()
                            if (trimmed.isNotEmpty()) {
                                commandText = ""
                                onSubmitCommand(trimmed)
                            }
                        }
                    )
                )

                Button(
                    onClick = {
                        val trimmed = commandText.trim()
                        if (trimmed.isNotEmpty()) {
                            commandText = ""
                            onSubmitCommand(trimmed)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = accent)
                ) {
                    Text("Send", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
