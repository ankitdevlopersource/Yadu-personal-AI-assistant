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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.ankityadav.yadu.core.YaduPermissions
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.core.YaduThemeId
import kotlin.math.PI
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
    val responseText: String = "How can I help you?",
    val statusDetail: String = "",
    val hasError: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val blockedPermission: String? = null,
    val settings: YaduSettings = YaduSettings()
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
    onUpdateTheme: (YaduThemeId) -> Unit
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
                onUpdateTheme = onUpdateTheme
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
            // Subtle Apple Intelligence screen-edge aura during listening / speaking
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
                // Top minimal Siri bar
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
                            AssistantMode.SLEEPING -> if (uiState.isOnline && settings.permissions.onlineAccess) "Ready · Online" else "Ready · Local"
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

                // Center Apple Siri Luminous Fluid Orb + Transcript & Reply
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
                }

                // Pure Voice-First Siri Footer (No Chat Input Bar)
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

        // Outer ambient atmospheric halo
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

        // Deep obsidian glass core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF0E162B), Color(0xFF040711)),
                center = center,
                radius = orbR
            ),
            radius = orbR,
            center = center
        )

        // Multi-lobe iridescent fluid blobs (Apple Siri prism effect)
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

        // Flowing internal Siri voice wave ribbons when active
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

        // Subtle glass rim + upper specular crescent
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
    onUpdateTheme: (YaduThemeId) -> Unit
) {
    val settings = uiState.settings
    val perms = settings.permissions

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF03040A))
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
            Column {
                Text("YADU Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (uiState.isOnline) "Online Ready · Zero Cloud AI Keys" else "Offline Mode · On-Device Core",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
            TextButton(onClick = onBack) {
                Text("Done", color = accent, fontWeight = FontWeight.SemiBold)
            }
        }

        // Section 1: Customizable Assistant Permissions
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
                            notifications = true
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
                            notifications = true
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

        // Section 2: Voice & Wake Service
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

        // Section 3: Orb Themes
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
    }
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
