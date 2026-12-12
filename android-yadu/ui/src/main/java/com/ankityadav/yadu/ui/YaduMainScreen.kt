package com.ankityadav.yadu.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankityadav.yadu.core.AssistantMode
import com.ankityadav.yadu.core.BrainResult
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.core.YaduThemeId
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun YaduMainScreen(
    settings: YaduSettings,
    micPermissionGranted: Boolean,
    contactsPermissionGranted: Boolean,
    isOnline: Boolean,
    onRequestPermissions: () -> Unit,
    onToggleBackgroundListening: (Boolean) -> Unit,
    onUpdateTheme: (YaduThemeId) -> Unit,
    onSubmitCommand: (String) -> BrainResult
) {
    var mode by remember { mutableStateOf(if (isOnline) AssistantMode.SLEEPING else AssistantMode.OFFLINE) }
    var showSettings by remember { mutableStateOf(false) }
    var commandText by remember { mutableStateOf("") }
    var responseText by remember { mutableStateOf("Say \"Yadu\" or speak a command, Sir.") }

    val accent = when (settings.themeId) {
        YaduThemeId.CLASSIC_JARVIS_BLUE -> Color(0xFF00D2FF)
        YaduThemeId.NEON_CYAN -> Color(0xFF22D3EE)
        YaduThemeId.PURPLE_AI -> Color(0xFFA855F7)
        YaduThemeId.RED_IRON_CORE -> Color(0xFFF43F5E)
        YaduThemeId.GREEN_MATRIX -> Color(0xFF10B981)
        YaduThemeId.CUSTOM -> Color(0xFF00D2FF)
    }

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
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("YADU Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { showSettings = false }) { Text("Done", color = accent) }
            }

            if (!micPermissionGranted || !contactsPermissionGranted) {
                Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                    Text("Grant Mic, Contacts & Phone Permissions")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Wake-Word Background Service", color = Color(0xFFCBD5E1), fontSize = 14.sp)
                Switch(checked = settings.backgroundListening, onCheckedChange = onToggleBackgroundListening)
            }

            Text("Theme", color = Color(0xFF94A3B8), fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onUpdateTheme(YaduThemeId.CLASSIC_JARVIS_BLUE) }) { Text("JARVIS Blue") }
                TextButton(onClick = { onUpdateTheme(YaduThemeId.PURPLE_AI) }) { Text("Purple AI") }
                TextButton(onClick = { onUpdateTheme(YaduThemeId.RED_IRON_CORE) }) { Text("Red Core") }
            }
        }
        return
    }

    // Minimal Full-Screen JARVIS Interface
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF02040A))
            .padding(24.dp),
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
                Text(
                    text = "${mode.name} · ${if (isOnline) "ONLINE" else "OFFLINE"}",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp
                )
            }
            TextButton(onClick = { showSettings = true }) {
                Text("Settings", color = Color(0xFFCBD5E1))
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(
                modifier = Modifier
                    .size(280.dp)
                    .clickable {
                        mode = if (mode == AssistantMode.LISTENING) {
                            if (isOnline) AssistantMode.SLEEPING else AssistantMode.OFFLINE
                        } else AssistantMode.LISTENING
                    }
            ) {
                val radius = size.minDimension / 2.3f
                drawCircle(color = accent.copy(alpha = 0.28f), radius = radius * 1.12f, style = Stroke(width = 6f))
                drawCircle(color = accent, radius = radius * 0.85f, style = Stroke(width = 3f))
                if (mode == AssistantMode.LISTENING || mode == AssistantMode.SPEAKING) {
                    for (i in 0 until 28) {
                        val ang = Math.toRadians((i * (360.0 / 28.0)) + phase)
                        val start = Offset(
                            center.x + (cos(ang) * radius * 0.9f).toFloat(),
                            center.y + (sin(ang) * radius * 0.9f).toFloat()
                        )
                        val end = Offset(
                            center.x + (cos(ang) * radius * 1.18f).toFloat(),
                            center.y + (sin(ang) * radius * 1.18f).toFloat()
                        )
                        drawLine(color = accent, start = start, end = end, strokeWidth = 4f)
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(responseText, color = Color(0xFFE2F1FF), fontSize = 16.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = commandText,
                onValueChange = { commandText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Say \"Yadu\" or speak...") }
            )
            Button(onClick = {
                if (commandText.isNotBlank()) {
                    mode = AssistantMode.PROCESSING
                    val result = onSubmitCommand(commandText)
                    responseText = result.displayText
                    mode = AssistantMode.SPEAKING
                    commandText = ""
                }
            }) {
                Text("Send")
            }
        }
    }
}
