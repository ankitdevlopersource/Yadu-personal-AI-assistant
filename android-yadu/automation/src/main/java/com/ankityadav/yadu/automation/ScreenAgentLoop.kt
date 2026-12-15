package com.ankityadav.yadu.automation

import com.ankityadav.yadu.core.ActionExecutionResult
import com.ankityadav.yadu.core.AutomationActionType
import com.ankityadav.yadu.core.AutomationAgentState
import com.ankityadav.yadu.core.AutomationOutcome
import com.ankityadav.yadu.core.AutomationPlan
import com.ankityadav.yadu.core.AutomationStep
import com.ankityadav.yadu.core.AutomationTaskRecord
import com.ankityadav.yadu.core.AutomationTaskStore
import com.ankityadav.yadu.core.ScreenOperatorObserver
import com.ankityadav.yadu.core.ScreenOperatorPerformer
import com.ankityadav.yadu.core.ScreenSnapshot
import com.ankityadav.yadu.core.StepExecutionLog
import com.ankityadav.yadu.core.YaduSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class AutomationAgentStatusSnapshot(
    val state: AutomationAgentState = AutomationAgentState.IDLE,
    val activePlanSummary: String = "",
    val currentStepLabel: String = "",
    val completedSteps: Int = 0,
    val totalSteps: Int = 0,
    val lastResultMessage: String = ""
)

/**
 * Phase 3 Controlled Agentic Execution Loop:
 * UNDERSTAND -> PLAN -> OBSERVE -> ACT -> VERIFY -> CONTINUE
 *
 * Pure coroutine engine driven by ScreenOperatorObserver + ScreenOperatorPerformer interfaces so
 * all multi-step workflows, confirmation gates, contact disambiguation, verification, error recovery,
 * and emergency stop run identically on device and in JVM unit tests.
 */
class ScreenAgentLoop(
    private val observer: ScreenOperatorObserver,
    private val performer: ScreenOperatorPerformer,
    private val taskStore: AutomationTaskStore? = null,
    private val postActionSettleDelayMs: Long = 350L,
    private val appLaunchSettleDelayMs: Long = 650L
) {
    private val _statusFlow = MutableStateFlow(AutomationAgentStatusSnapshot())
    val statusFlow: StateFlow<AutomationAgentStatusSnapshot> = _statusFlow.asStateFlow()

    @Volatile
    private var activePlan: AutomationPlan? = null
    @Volatile
    private var nextStepIndex: Int = 0
    private val currentLogs: MutableList<StepExecutionLog> =
        java.util.Collections.synchronizedList(mutableListOf())
    @Volatile
    private var disambiguationCandidates: List<String> = emptyList()

    private fun snapshotLogs(): List<StepExecutionLog> =
        synchronized(currentLogs) { currentLogs.toList() }

    fun hasPendingInteraction(): Boolean {
        val s = _statusFlow.value.state
        return s == AutomationAgentState.AWAITING_CONFIRMATION || s == AutomationAgentState.DISAMBIGUATING
    }

    fun isRunning(): Boolean {
        val s = _statusFlow.value.state
        return s == AutomationAgentState.OBSERVING ||
            s == AutomationAgentState.EXECUTING ||
            s == AutomationAgentState.VERIFYING ||
            s == AutomationAgentState.PLANNING
    }

    suspend fun stop(): AutomationOutcome {
        performer.requestEmergencyStop()
        val plan = activePlan
        activePlan = null
        nextStepIndex = 0
        disambiguationCandidates = emptyList()
        val logs = snapshotLogs()
        _statusFlow.value = AutomationAgentStatusSnapshot(
            state = AutomationAgentState.STOPPED,
            activePlanSummary = plan?.summary.orEmpty(),
            currentStepLabel = "Stopped by user",
            completedSteps = logs.count { it.succeeded },
            totalSteps = plan?.steps?.size ?: 0,
            lastResultMessage = "Automation stopped immediately."
        )
        if (plan != null) {
            persistTask(plan, AutomationAgentState.STOPPED, "Stopped by user")
        }
        return AutomationOutcome(
            status = AutomationAgentState.STOPPED,
            messageDisplay = "Screen automation stopped immediately.",
            messageSpeech = "Automation rok diya hai.",
            plan = plan,
            stepLogs = logs
        )
    }

    suspend fun executePlan(plan: AutomationPlan, settings: YaduSettings): AutomationOutcome {
        performer.resetEmergencyStop()
        activePlan = plan
        nextStepIndex = 0
        currentLogs.clear()
        disambiguationCandidates = emptyList()

        // Gate 1: User toggle & permission check
        if (!settings.screenAutomationEnabled || !settings.permissions.screenAutomation) {
            return failWith(
                plan = plan,
                state = AutomationAgentState.ERROR,
                display = "Screen Automation is disabled in YADU Settings.",
                speech = "Screen Automation Settings mein band hai.",
                missingPermission = "screenAutomation"
            )
        }
        if (plan.requiresAppLaunch && !settings.permissions.appLaunch) {
            return failWith(
                plan = plan,
                state = AutomationAgentState.ERROR,
                display = "App & Website Launch permission is disabled in Settings.",
                speech = "App launch permission Settings mein band hai.",
                missingPermission = "appLaunch"
            )
        }
        if (plan.requiresAccessibility && !observer.hasAccessibilityAccess()) {
            return failWith(
                plan = plan,
                state = AutomationAgentState.ERROR,
                display = "Accessibility Service permission is required for screen automation. Open Settings -> Yadu Screen Intelligence & Automation to enable it.",
                speech = "Screen control ke liye Accessibility permission chahiye. Settings se Yadu Accessibility on karein.",
                missingPermission = "accessibility"
            )
        }

        return runFromCurrentStep(settings)
    }

    suspend fun resumeAfterConfirmation(approved: Boolean, settings: YaduSettings): AutomationOutcome {
        val plan = activePlan ?: return AutomationOutcome(
            status = AutomationAgentState.IDLE,
            messageDisplay = "No pending screen automation task.",
            messageSpeech = "Koi pending task nahi hai."
        )
        if (!approved) {
            currentLogs.add(
                StepExecutionLog(
                    stepIndex = nextStepIndex,
                    action = AutomationActionType.ASK_CONFIRMATION,
                    description = "User cancelled confirmation",
                    succeeded = false,
                    verified = true,
                    methodUsed = "USER_CONFIRMATION",
                    detail = "Cancelled by user"
                )
            )
            activePlan = null
            _statusFlow.value = AutomationAgentStatusSnapshot(
                state = AutomationAgentState.STOPPED,
                activePlanSummary = plan.summary,
                currentStepLabel = "Cancelled",
                completedSteps = currentLogs.count { it.succeeded },
                totalSteps = plan.steps.size,
                lastResultMessage = "Action cancelled before execution."
            )
            persistTask(plan, AutomationAgentState.STOPPED, "Cancelled at confirmation")
            return AutomationOutcome(
                status = AutomationAgentState.STOPPED,
                messageDisplay = "Action cancelled. Nothing was sent.",
                messageSpeech = "Theek hai, cancel kar diya hai.",
                plan = plan,
                stepLogs = currentLogs.toList()
            )
        }

        // Record approval and advance past ASK_CONFIRMATION step
        currentLogs.add(
            StepExecutionLog(
                stepIndex = nextStepIndex,
                action = AutomationActionType.ASK_CONFIRMATION,
                description = "User confirmed action",
                succeeded = true,
                verified = true,
                methodUsed = "USER_CONFIRMATION",
                detail = "Approved by user"
            )
        )
        nextStepIndex++
        return runFromCurrentStep(settings)
    }

    suspend fun resumeAfterDisambiguation(selection: String, settings: YaduSettings): AutomationOutcome {
        val plan = activePlan ?: return AutomationOutcome(
            status = AutomationAgentState.IDLE,
            messageDisplay = "No disambiguation pending.",
            messageSpeech = "Koi option pending nahi hai."
        )
        val cleanSel = selection.trim()
        val matched = disambiguationCandidates.firstOrNull {
            it.equals(cleanSel, ignoreCase = true) || it.contains(cleanSel, ignoreCase = true)
        }
        if (matched == null) {
            return AutomationOutcome(
                status = AutomationAgentState.DISAMBIGUATING,
                messageDisplay = "Please pick one contact: ${disambiguationCandidates.joinToString(", ")}.",
                messageSpeech = "Inmein se ek chunein: ${disambiguationCandidates.joinToString(" ya ")}.",
                plan = plan,
                stepLogs = currentLogs.toList(),
                disambiguationOptions = disambiguationCandidates
            )
        }

        // Update current step's targetText with exact resolved contact label
        val updatedSteps = plan.steps.toMutableList()
        if (nextStepIndex in updatedSteps.indices) {
            updatedSteps[nextStepIndex] = updatedSteps[nextStepIndex].copy(
                targetText = matched,
                expectedTextOnScreen = matched,
                disambiguateMultipleMatches = false
            )
        }
        activePlan = plan.copy(steps = updatedSteps)
        disambiguationCandidates = emptyList()
        return runFromCurrentStep(settings)
    }

    private suspend fun runFromCurrentStep(settings: YaduSettings): AutomationOutcome {
        val plan = activePlan ?: return AutomationOutcome(
            status = AutomationAgentState.IDLE,
            messageDisplay = "No active plan.",
            messageSpeech = "No active plan."
        )
        val isHindi = plan.language == "hi"
        var lastScreenReading: String? = null

        while (nextStepIndex < plan.steps.size) {
            if (performer.isEmergencyStopped()) {
                return stop()
            }

            val step = plan.steps[nextStepIndex]

            // Confirmation gate BEFORE irreversible steps (never auto-send messages/payments)
            if (step.action == AutomationActionType.ASK_CONFIRMATION) {
                if (settings.confirmBeforeSensitiveActions) {
                    val prompt = if (isHindi) {
                        "${step.targetText} ko '${step.inputText}' bhejna hai. Kya main Send kar doon?"
                    } else {
                        "Ready to send '${step.inputText}' to ${step.targetText}. Should I tap Send?"
                    }
                    _statusFlow.value = AutomationAgentStatusSnapshot(
                        state = AutomationAgentState.AWAITING_CONFIRMATION,
                        activePlanSummary = plan.summary,
                        currentStepLabel = step.description,
                        completedSteps = currentLogs.count { it.succeeded },
                        totalSteps = plan.steps.size,
                        lastResultMessage = prompt
                    )
                    return AutomationOutcome(
                        status = AutomationAgentState.AWAITING_CONFIRMATION,
                        messageDisplay = prompt,
                        messageSpeech = prompt,
                        plan = plan,
                        stepLogs = currentLogs.toList(),
                        awaitingConfirmationPrompt = prompt,
                        confirmationStepIndex = nextStepIndex
                    )
                } else {
                    nextStepIndex++
                    continue
                }
            }

            // OBSERVE
            _statusFlow.value = AutomationAgentStatusSnapshot(
                state = AutomationAgentState.OBSERVING,
                activePlanSummary = plan.summary,
                currentStepLabel = step.description,
                completedSteps = currentLogs.count { it.succeeded },
                totalSteps = plan.steps.size
            )

            var snapshot = if (step.action != AutomationActionType.OPEN_APP &&
                step.action != AutomationActionType.OPEN_SETTINGS_PANEL &&
                observer.hasAccessibilityAccess()
            ) {
                observer.observeScreen(includeOcrFallback = settings.enableLocalOcrFallback)
            } else {
                ScreenSnapshot(
                    hasAccessibilityAccess = observer.hasAccessibilityAccess(),
                    hasScreenCaptureConsent = observer.hasScreenCaptureConsent()
                )
            }

            if (performer.isEmergencyStopped()) return stop()

            // Safety Guard Check
            val (safe, safetyReason) = AutomationSafetyGuard.canSafelyAutomate(snapshot, step)
            if (!safe) {
                return failWith(plan, AutomationAgentState.ERROR, safetyReason, safetyReason)
            }

            // Disambiguation check (e.g. multiple "Rahul" contacts in WhatsApp)
            if (step.disambiguateMultipleMatches) {
                val matches = ScreenNodeResolver.findMatchingContactRows(snapshot, step.targetText)
                if (matches.size > 1) {
                    val options = matches.take(4).map { it.primaryLabel() }
                    disambiguationCandidates = options
                    val prompt = if (isHindi) {
                        "${options.size} contacts mile: ${options.joinToString(" ya ")}. Kisko select karoon?"
                    } else {
                        "Multiple contacts found: ${options.joinToString(", ")}. Which one should I select?"
                    }
                    _statusFlow.value = AutomationAgentStatusSnapshot(
                        state = AutomationAgentState.DISAMBIGUATING,
                        activePlanSummary = plan.summary,
                        currentStepLabel = prompt,
                        completedSteps = currentLogs.count { it.succeeded },
                        totalSteps = plan.steps.size,
                        lastResultMessage = prompt
                    )
                    return AutomationOutcome(
                        status = AutomationAgentState.DISAMBIGUATING,
                        messageDisplay = prompt,
                        messageSpeech = prompt,
                        plan = plan,
                        stepLogs = currentLogs.toList(),
                        disambiguationOptions = options
                    )
                }
            }

            // READ_SCREEN handles observation output cleanly without extra retries
            if (step.action == AutomationActionType.READ_SCREEN) {
                val summary = ScreenNodeResolver.summarizeSnapshot(snapshot, preferHindi = isHindi)
                lastScreenReading = summary
                currentLogs.add(
                    StepExecutionLog(
                        stepIndex = step.stepIndex,
                        action = step.action,
                        description = step.description,
                        succeeded = true,
                        verified = true,
                        methodUsed = if (snapshot.ocrBlocks.isNotEmpty()) "ACCESSIBILITY+MLKIT_OCR" else "ACCESSIBILITY_TREE",
                        detail = summary
                    )
                )
                nextStepIndex++
                continue
            }

            // ACT + VERIFY with safe retry/recovery (never auto-retry irreversible taps)
            _statusFlow.value = AutomationAgentStatusSnapshot(
                state = AutomationAgentState.EXECUTING,
                activePlanSummary = plan.summary,
                currentStepLabel = step.description,
                completedSteps = currentLogs.count { it.succeeded },
                totalSteps = plan.steps.size
            )

            var stepSuccess = false
            var stepVerified = false
            var lastExecResult = ActionExecutionResult(false, "NONE", "Not executed")
            val attemptsAllowed = if (AutomationSafetyGuard.isIrreversibleStep(step)) 1 else (step.maxRetries + 1).coerceAtLeast(1)

            for (attempt in 0 until attemptsAllowed) {
                if (performer.isEmergencyStopped()) return stop()
                if (attempt > 0) {
                    if (postActionSettleDelayMs > 0) delay(postActionSettleDelayMs)
                    if (observer.hasAccessibilityAccess()) {
                        snapshot = observer.observeScreen(includeOcrFallback = settings.enableLocalOcrFallback)
                    }
                }

                lastExecResult = executeSingleStep(
                    step = step,
                    snapshot = snapshot,
                    isHindi = isHindi,
                    targetPackage = plan.targetPackage
                )
                if (!lastExecResult.succeeded) {
                    continue
                }

                // Wait for UI settle before VERIFY
                val settleMs = if (step.action == AutomationActionType.OPEN_APP || step.action == AutomationActionType.OPEN_SETTINGS_PANEL) {
                    appLaunchSettleDelayMs
                } else {
                    postActionSettleDelayMs
                }
                if (settleMs > 0) delay(settleMs)

                _statusFlow.value = AutomationAgentStatusSnapshot(
                    state = AutomationAgentState.VERIFYING,
                    activePlanSummary = plan.summary,
                    currentStepLabel = "Verifying: ${step.description}",
                    completedSteps = currentLogs.count { it.succeeded },
                    totalSteps = plan.steps.size
                )

                val verified = verifyStepOutcome(step, settings)
                if (verified) {
                    stepSuccess = true
                    stepVerified = true
                    break
                }
                // Irreversible step executed — never repeat automatically even if UI hasn't reflected text yet
                if (AutomationSafetyGuard.isIrreversibleStep(step)) {
                    stepSuccess = true
                    stepVerified = false
                    break
                }
            }

            currentLogs.add(
                StepExecutionLog(
                    stepIndex = step.stepIndex,
                    action = step.action,
                    description = step.description,
                    succeeded = stepSuccess,
                    verified = stepVerified,
                    methodUsed = lastExecResult.methodUsed,
                    detail = lastExecResult.detail
                )
            )

            if (!stepSuccess) {
                return failWith(
                    plan = plan,
                    state = AutomationAgentState.ERROR,
                    display = "Stopped at '${step.description}': ${lastExecResult.detail}",
                    speech = if (isHindi) {
                        "Step fail ho gaya: ${lastExecResult.detail}"
                    } else {
                        "Could not complete '${step.description}': ${lastExecResult.detail}"
                    }
                )
            }

            nextStepIndex++
        }

        // COMPLETED
        activePlan = null
        disambiguationCandidates = emptyList()
        val reading = lastScreenReading
        val finalMsg = when {
            !reading.isNullOrBlank() -> reading
            isHindi -> "Task poora ho gaya: ${plan.summary}"
            else -> "Completed: ${plan.summary}"
        }
        _statusFlow.value = AutomationAgentStatusSnapshot(
            state = AutomationAgentState.COMPLETED,
            activePlanSummary = plan.summary,
            currentStepLabel = "Done",
            completedSteps = currentLogs.count { it.succeeded },
            totalSteps = plan.steps.size,
            lastResultMessage = finalMsg
        )
        persistTask(plan, AutomationAgentState.COMPLETED, "")
        if (plan.targetPackage.isNotBlank()) {
            taskStore?.recordShortcutSuccess(
                triggerPhrase = plan.rawCommand,
                normalizedIntent = plan.normalizedIntent,
                targetPackage = plan.targetPackage,
                preferredLabel = plan.targetAppName
            )
        }
        return AutomationOutcome(
            status = AutomationAgentState.COMPLETED,
            messageDisplay = finalMsg,
            messageSpeech = finalMsg,
            plan = plan,
            stepLogs = currentLogs.toList(),
            screenReadingText = lastScreenReading
        )
    }

    private suspend fun executeSingleStep(
        step: AutomationStep,
        snapshot: ScreenSnapshot,
        isHindi: Boolean,
        targetPackage: String
    ): ActionExecutionResult {
        return when (step.action) {
            AutomationActionType.OPEN_APP -> {
                val ok = performer.openApp(step.targetText)
                ActionExecutionResult(
                    succeeded = ok,
                    methodUsed = "PACKAGE_MANAGER_LAUNCH",
                    detail = if (ok) "Launched ${step.targetText}." else "App '${step.targetText}' is unavailable or not installed on this device."
                )
            }
            AutomationActionType.OPEN_URL -> {
                val ok = performer.openUrl(step.inputText, targetPackage)
                ActionExecutionResult(
                    succeeded = ok,
                    methodUsed = "INTENT_VIEW_URL",
                    detail = if (ok) "Opened ${step.inputText}." else "Unable to open URL ${step.inputText}."
                )
            }
            AutomationActionType.OPEN_SETTINGS_PANEL -> {
                val ok = performer.openSettingsPanel(step.targetText)
                ActionExecutionResult(
                    succeeded = ok,
                    methodUsed = "ANDROID_SETTINGS_PANEL",
                    detail = if (ok) "Opened ${step.targetText} settings." else "Unable to open ${step.targetText} settings."
                )
            }
            AutomationActionType.TAP_NODE -> {
                // Special handling for system toggles (e.g. Wi-Fi on/off)
                if (step.inputText.equals("on", ignoreCase = true) || step.inputText.equals("off", ignoreCase = true)) {
                    val toggle = ScreenNodeResolver.findToggleSwitch(snapshot, step.targetText)
                    if (toggle != null) {
                        val wantChecked = step.inputText.equals("on", ignoreCase = true)
                        if (toggle.checkable && toggle.checked == wantChecked) {
                            return ActionExecutionResult(
                                succeeded = true,
                                methodUsed = "VERIFY_EXISTING_STATE",
                                detail = "${step.targetText} is already ${step.inputText.uppercase(Locale.ENGLISH)}."
                            )
                        }
                        return performer.clickElement(toggle)
                    }
                }
                if (step.targetViewId.equals("send", ignoreCase = true)) {
                    ScreenNodeResolver.findSendButton(snapshot)?.let { sendNode ->
                        return performer.clickElement(sendNode)
                    }
                }
                val node = ScreenNodeResolver.findBestClickableOrTextTarget(snapshot, step.targetText, step.targetViewId)
                if (node != null) {
                    return performer.clickElement(node)
                }
                val ocrHit = ScreenNodeResolver.findOcrTarget(snapshot, step.targetText)
                if (ocrHit != null) {
                    return performer.tapCoordinate(ocrHit.bounds.centerX, ocrHit.bounds.centerY)
                }
                ActionExecutionResult(
                    succeeded = false,
                    methodUsed = "NODE_LOOKUP",
                    detail = "Target '${step.targetText}' not visible on current screen."
                )
            }
            AutomationActionType.LONG_PRESS_NODE -> {
                val node = ScreenNodeResolver.findBestClickableOrTextTarget(snapshot, step.targetText, step.targetViewId)
                if (node != null) {
                    performer.longClickElement(node)
                } else {
                    val ocrHit = ScreenNodeResolver.findOcrTarget(snapshot, step.targetText)
                    if (ocrHit != null) {
                        performer.longPressCoordinate(ocrHit.bounds.centerX, ocrHit.bounds.centerY)
                    } else {
                        ActionExecutionResult(false, "NODE_LOOKUP", "Target '${step.targetText}' not found for long press.")
                    }
                }
            }
            AutomationActionType.TAP_COORDINATE -> performer.tapCoordinate(step.x, step.y)
            AutomationActionType.DOUBLE_TAP_COORDINATE -> performer.doubleTapCoordinate(step.x, step.y)
            AutomationActionType.LONG_PRESS_COORDINATE -> performer.longPressCoordinate(step.x, step.y)
            AutomationActionType.TYPE_TEXT -> {
                val editable = ScreenNodeResolver.findEditableInput(snapshot, step.targetText)
                    ?: ScreenNodeResolver.findSearchInputOrButton(snapshot)
                if (editable != null && editable.editable) {
                    performer.setText(editable, step.inputText)
                } else if (editable != null && editable.clickable) {
                    performer.clickElement(editable)
                    ActionExecutionResult(false, "FOCUS_INPUT", "Tapped input trigger; awaiting editable field.")
                } else {
                    ActionExecutionResult(false, "TYPE_TEXT", "No active editable text box found on screen.")
                }
            }
            AutomationActionType.SUBMIT_SEARCH -> {
                val editable = ScreenNodeResolver.findEditableInput(snapshot, step.targetText)
                performer.submitSearch(editable)
            }
            AutomationActionType.SCROLL_FORWARD -> performer.scroll(forward = true)
            AutomationActionType.SCROLL_BACKWARD -> performer.scroll(forward = false)
            AutomationActionType.SWIPE_UP,
            AutomationActionType.SWIPE_DOWN,
            AutomationActionType.SWIPE_LEFT,
            AutomationActionType.SWIPE_RIGHT -> {
                val dir = when (step.action) {
                    AutomationActionType.SWIPE_UP -> "up"
                    AutomationActionType.SWIPE_DOWN -> "down"
                    AutomationActionType.SWIPE_LEFT -> "left"
                    else -> "right"
                }
                val (startCoord, endCoord) = if (step.x >= 0f && step.endX >= 0f) {
                    (step.x to step.y) to (step.endX to step.endY)
                } else {
                    ScreenNodeResolver.computeDefaultSwipeCoordinates(dir, snapshot.screenWidthPx, snapshot.screenHeightPx)
                }
                performer.swipe(startCoord.first, startCoord.second, endCoord.first, endCoord.second)
            }
            AutomationActionType.GO_BACK -> performer.goBack()
            AutomationActionType.GO_HOME -> performer.goHome()
            AutomationActionType.READ_SCREEN -> {
                val summary = ScreenNodeResolver.summarizeSnapshot(snapshot, preferHindi = isHindi)
                ActionExecutionResult(true, "READ_SCREEN", summary)
            }
            AutomationActionType.WAIT_FOR_UI,
            AutomationActionType.VERIFY_STATE,
            AutomationActionType.ASK_CONFIRMATION -> ActionExecutionResult(true, "NOOP", "Checked state.")
        }
    }

    private suspend fun verifyStepOutcome(step: AutomationStep, settings: YaduSettings): Boolean {
        if (!observer.hasAccessibilityAccess()) {
            // Without accessibility window inspection (e.g. non-UI app launch only), trust package launch result
            return step.action == AutomationActionType.OPEN_APP || step.action == AutomationActionType.OPEN_SETTINGS_PANEL
        }
        val after = observer.observeScreen(includeOcrFallback = settings.enableLocalOcrFallback)

        if (step.expectedPackage.isNotBlank() && after.packageName.isNotBlank()) {
            val exp = step.expectedPackage.lowercase(Locale.ENGLISH)
            val actual = after.packageName.lowercase(Locale.ENGLISH)
            val packageMatches = actual == exp ||
                (exp == "com.whatsapp" && actual == "com.whatsapp.w4b") ||
                (exp == "com.android.chrome" && (actual.contains("chrome") || actual.contains("browser")))
            if (!packageMatches) return false
        }

        if (step.expectedTextOnScreen.isNotBlank()) {
            val expected = step.expectedTextOnScreen.trim().lowercase(Locale.ENGLISH)
            val allText = after.allVisibleLabels().joinToString(" ").lowercase(Locale.ENGLISH)
            if (allText.isNotEmpty() && !allText.contains(expected)) {
                // Allow partial token match for search queries / multi-word phrases
                val tokens = expected.split(Regex("\\s+")).filter { it.length >= 3 }
                if (tokens.isNotEmpty() && tokens.none { allText.contains(it) }) {
                    return false
                }
            }
        }
        return true
    }

    private suspend fun failWith(
        plan: AutomationPlan,
        state: AutomationAgentState,
        display: String,
        speech: String,
        missingPermission: String? = null
    ): AutomationOutcome {
        activePlan = null
        disambiguationCandidates = emptyList()
        val logs = snapshotLogs()
        _statusFlow.value = AutomationAgentStatusSnapshot(
            state = state,
            activePlanSummary = plan.summary,
            currentStepLabel = display,
            completedSteps = logs.count { it.succeeded },
            totalSteps = plan.steps.size,
            lastResultMessage = display
        )
        persistTask(plan, state, display)
        return AutomationOutcome(
            status = state,
            messageDisplay = display,
            messageSpeech = speech,
            plan = plan,
            stepLogs = logs,
            missingPermission = missingPermission
        )
    }

    private suspend fun persistTask(plan: AutomationPlan, state: AutomationAgentState, errorDetail: String) {
        val store = taskStore ?: return
        val logs = snapshotLogs()
        val logsSummary = logs.joinToString(" | ") {
            "#${it.stepIndex}:${it.action.name}=${if (it.succeeded) "OK" else "FAIL"}"
        }
        runCatching {
            store.saveTaskRecord(
                AutomationTaskRecord(
                    id = plan.planId,
                    rawCommand = plan.rawCommand,
                    normalizedIntent = plan.normalizedIntent,
                    targetApp = plan.targetAppName,
                    status = state.name,
                    planSummary = plan.summary,
                    stepCount = plan.steps.size,
                    completedSteps = logs.count { it.succeeded },
                    errorDetail = errorDetail,
                    logsSummary = logsSummary
                )
            )
        }
    }
}
