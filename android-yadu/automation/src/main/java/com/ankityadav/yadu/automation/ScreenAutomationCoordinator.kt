package com.ankityadav.yadu.automation

import android.content.Context
import com.ankityadav.yadu.core.AutomationAgentState
import com.ankityadav.yadu.core.AutomationOutcome
import com.ankityadav.yadu.core.AutomationTaskStore
import com.ankityadav.yadu.core.BrainResult
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.devicecontrol.PhoneControlManager
import com.ankityadav.yadu.memory.RoomAutomationTaskStore
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Facade wiring ScreenIntelligenceEngine, TouchAutomationEngine, ScreenCaptureManager,
 * VoiceOperatorParser, and ScreenAgentLoop together for LocalIntelligenceEngine and YaduViewModel.
 */
class ScreenAutomationCoordinator(
    private val context: Context,
    phoneControl: PhoneControlManager = PhoneControlManager(context),
    val captureManager: ScreenCaptureManager = ScreenCaptureManager(context),
    val intelligenceEngine: ScreenIntelligenceEngine = ScreenIntelligenceEngine(context, captureManager),
    val touchEngine: TouchAutomationEngine = TouchAutomationEngine(context, phoneControl),
    taskStore: AutomationTaskStore = RoomAutomationTaskStore(context)
) {
    val agentLoop = ScreenAgentLoop(
        observer = intelligenceEngine,
        performer = touchEngine,
        taskStore = taskStore
    )

    val statusFlow: StateFlow<AutomationAgentStatusSnapshot> = agentLoop.statusFlow

    fun isAccessibilityEnabled(): Boolean = intelligenceEngine.hasAccessibilityAccess()

    fun isAccessibilityConnected(): Boolean = intelligenceEngine.isAccessibilityServiceConnected()

    fun hasScreenCaptureConsent(): Boolean = captureManager.hasConsent()

    fun isScreenCaptureSessionActive(): Boolean = captureManager.hasActiveCaptureSession()

    fun hasPendingInteraction(): Boolean = agentLoop.hasPendingInteraction()

    fun isRunning(): Boolean = agentLoop.isRunning()

    suspend fun stopAutomation(): AutomationOutcome = agentLoop.stop()

    suspend fun handleVoiceCommand(
        rawCommand: String,
        settings: YaduSettings,
        knownGithubRepoUrl: String = ""
    ): BrainResult? {
        val lower = rawCommand.trim().lowercase(Locale.ENGLISH)

        // 1. Immediate emergency stop always takes top priority
        if (VoiceOperatorParser.isStopCommand(rawCommand) && (agentLoop.isRunning() || agentLoop.hasPendingInteraction() || lower.contains("automation"))) {
            val out = agentLoop.stop()
            return toBrainResult(out, autoFollowUp = false)
        }

        // 2. Continue pending confirmation or disambiguation turn
        if (agentLoop.hasPendingInteraction()) {
            val status = statusFlow.value.state
            if (status == AutomationAgentState.AWAITING_CONFIRMATION) {
                val yes = lower.startsWith("yes") || lower.startsWith("haan") || lower.startsWith("ha") ||
                    lower == "ok" || lower == "sure" || lower.contains("bhej do") || lower.contains("send")
                val no = lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")
                if (yes || no) {
                    val out = agentLoop.resumeAfterConfirmation(approved = yes && !no, settings = settings)
                    return toBrainResult(out, autoFollowUp = false)
                }
            } else if (status == AutomationAgentState.DISAMBIGUATING) {
                if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel")) {
                    val out = agentLoop.stop()
                    return toBrainResult(out, autoFollowUp = false)
                }
                val out = agentLoop.resumeAfterDisambiguation(rawCommand, settings)
                return toBrainResult(out, autoFollowUp = settings.permissions.autoFollowUp)
            }
        }

        if (!settings.screenAutomationEnabled || !settings.voiceOperatorControlEnabled) {
            return null
        }

        val plan = VoiceOperatorParser.parseCommandToPlan(rawCommand, knownGithubRepoUrl) ?: return null

        // For commands that ALSO have non-accessibility intent handlers (like YouTube search, Wi-Fi settings, WhatsApp quick open),
        // only intercept via ScreenAgentLoop when either:
        // - the command strictly requires screen observation/gestures (READ_SCREEN, TAP, SCROLL, SWIPE, BACK, HOME, TYPE, LONG_PRESS, INSTAGRAM_NOTIFICATIONS, CHROME_OPEN_GITHUB_REPO, SETTINGS_WIFI_TOGGLE, WHATSAPP_SEND_MESSAGE), OR
        // - Accessibility Service is currently active so full multi-step UI verification runs!
        val strictlyScreenOp = plan.normalizedIntent in setOf(
            "READ_SCREEN",
            "SCROLL_DOWN",
            "SCROLL_UP",
            "SWIPE_LEFT",
            "SWIPE_RIGHT",
            "GO_BACK",
            "GO_HOME",
            "TAP_ELEMENT",
            "LONG_PRESS_TARGET",
            "TYPE_ON_SCREEN",
            "INSTAGRAM_NOTIFICATIONS",
            "CHROME_OPEN_GITHUB_REPO",
            "SETTINGS_WIFI_TOGGLE"
        )
        val a11yReady = isAccessibilityEnabled()
        if (!strictlyScreenOp && !a11yReady) {
            // Let LocalIntelligenceEngine's existing permitted intent handlers run when Accessibility isn't enabled
            return null
        }

        val outcome = agentLoop.executePlan(plan, settings)
        return toBrainResult(outcome, autoFollowUp = settings.permissions.autoFollowUp)
    }

    private fun toBrainResult(outcome: AutomationOutcome, autoFollowUp: Boolean): BrainResult {
        val needsInput = outcome.status == AutomationAgentState.AWAITING_CONFIRMATION ||
            outcome.status == AutomationAgentState.DISAMBIGUATING
        val ok = outcome.status != AutomationAgentState.ERROR
        return BrainResult(
            intent = "screen_automation_${outcome.status.name.lowercase(Locale.ENGLISH)}",
            displayText = outcome.messageDisplay,
            speechText = outcome.messageSpeech,
            requiresConfirmation = outcome.status == AutomationAgentState.AWAITING_CONFIRMATION,
            requiresFollowUpListening = needsInput && autoFollowUp,
            actionSuccess = ok,
            missingPermission = outcome.missingPermission
        )
    }
}
