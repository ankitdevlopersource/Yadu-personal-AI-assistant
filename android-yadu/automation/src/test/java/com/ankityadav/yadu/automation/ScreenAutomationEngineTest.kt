package com.ankityadav.yadu.automation

import com.ankityadav.yadu.core.ActionExecutionResult
import com.ankityadav.yadu.core.AutomationAgentState
import com.ankityadav.yadu.core.AutomationTaskRecord
import com.ankityadav.yadu.core.AutomationTaskStore
import com.ankityadav.yadu.core.OcrTextBlock
import com.ankityadav.yadu.core.ScreenElement
import com.ankityadav.yadu.core.ScreenOperatorObserver
import com.ankityadav.yadu.core.ScreenOperatorPerformer
import com.ankityadav.yadu.core.ScreenSnapshot
import com.ankityadav.yadu.core.UiBounds
import com.ankityadav.yadu.core.YaduPermissions
import com.ankityadav.yadu.core.YaduSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeScreenEnvironment(
    var accessibilityGranted: Boolean = true,
    var captureGranted: Boolean = true,
    var installedApps: Set<String> = setOf("youtube", "chrome", "whatsapp", "instagram", "wifi")
) : ScreenOperatorObserver, ScreenOperatorPerformer, AutomationTaskStore {

    val observerQueue = ArrayDeque<ScreenSnapshot>()
    var defaultSnapshot: ScreenSnapshot = ScreenSnapshot(hasAccessibilityAccess = true, hasScreenCaptureConsent = true)
    val recordedActions = mutableListOf<String>()
    val savedTasks = mutableListOf<AutomationTaskRecord>()
    var emergencyStopFlag = false
    var onActionHook: ((String) -> Unit)? = null

    override fun hasAccessibilityAccess(): Boolean = accessibilityGranted
    override fun hasScreenCaptureConsent(): Boolean = captureGranted

    override suspend fun observeScreen(includeOcrFallback: Boolean): ScreenSnapshot {
        return if (observerQueue.isNotEmpty()) observerQueue.removeFirst() else defaultSnapshot
    }

    override fun openApp(appKeyOrPackage: String): Boolean {
        recordedActions.add("OPEN_APP:$appKeyOrPackage")
        val key = appKeyOrPackage.trim().lowercase()
        val ok = installedApps.any { key.contains(it) }
        if (ok) onActionHook?.invoke("OPEN_APP:$appKeyOrPackage")
        return ok
    }

    override fun openUrl(url: String, targetPackage: String): Boolean {
        recordedActions.add("OPEN_URL:$url")
        return true
    }

    override fun openSettingsPanel(panelKey: String): Boolean {
        recordedActions.add("OPEN_SETTINGS:$panelKey")
        onActionHook?.invoke("OPEN_SETTINGS:$panelKey")
        return true
    }

    override suspend fun clickElement(element: ScreenElement): ActionExecutionResult {
        recordedActions.add("CLICK:${element.primaryLabel()}:${element.viewId}")
        onActionHook?.invoke("CLICK:${element.primaryLabel()}")
        return ActionExecutionResult(true, "ACCESSIBILITY_ACTION_CLICK", "Clicked ${element.primaryLabel()}")
    }

    override suspend fun longClickElement(element: ScreenElement): ActionExecutionResult {
        recordedActions.add("LONG_CLICK:${element.primaryLabel()}")
        return ActionExecutionResult(true, "ACCESSIBILITY_LONG_CLICK", "Long clicked ${element.primaryLabel()}")
    }

    override suspend fun setText(element: ScreenElement, text: String): ActionExecutionResult {
        recordedActions.add("SET_TEXT:${element.viewId}=$text")
        onActionHook?.invoke("SET_TEXT:$text")
        return ActionExecutionResult(true, "ACCESSIBILITY_SET_TEXT", "Typed $text")
    }

    override suspend fun submitSearch(element: ScreenElement?): ActionExecutionResult {
        recordedActions.add("SUBMIT_SEARCH")
        onActionHook?.invoke("SUBMIT_SEARCH")
        return ActionExecutionResult(true, "ACCESSIBILITY_IME_ENTER", "Submitted search")
    }

    override suspend fun scroll(forward: Boolean): ActionExecutionResult {
        recordedActions.add(if (forward) "SCROLL_FORWARD" else "SCROLL_BACKWARD")
        return ActionExecutionResult(true, "ACCESSIBILITY_SCROLL", "Scrolled")
    }

    override suspend fun tapCoordinate(x: Float, y: Float): ActionExecutionResult {
        recordedActions.add("TAP_COORD:$x,$y")
        return ActionExecutionResult(true, "GESTURE_TAP", "Tapped ($x,$y)")
    }

    override suspend fun doubleTapCoordinate(x: Float, y: Float): ActionExecutionResult {
        recordedActions.add("DOUBLE_TAP:$x,$y")
        return ActionExecutionResult(true, "GESTURE_DOUBLE_TAP", "Double tapped ($x,$y)")
    }

    override suspend fun longPressCoordinate(x: Float, y: Float): ActionExecutionResult {
        recordedActions.add("LONG_PRESS_COORD:$x,$y")
        return ActionExecutionResult(true, "GESTURE_LONG_PRESS", "Long pressed ($x,$y)")
    }

    override suspend fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long): ActionExecutionResult {
        recordedActions.add("SWIPE:$startX,$startY->$endX,$endY")
        return ActionExecutionResult(true, "GESTURE_SWIPE", "Swiped")
    }

    override suspend fun goBack(): ActionExecutionResult {
        recordedActions.add("GO_BACK")
        return ActionExecutionResult(true, "GLOBAL_ACTION_BACK", "Back")
    }

    override suspend fun goHome(): ActionExecutionResult {
        recordedActions.add("GO_HOME")
        return ActionExecutionResult(true, "GLOBAL_ACTION_HOME", "Home")
    }

    override fun isEmergencyStopped(): Boolean = emergencyStopFlag
    override fun resetEmergencyStop() { emergencyStopFlag = false }
    override fun requestEmergencyStop() { emergencyStopFlag = true }

    override suspend fun saveTaskRecord(record: AutomationTaskRecord) {
        savedTasks.add(record)
    }

    override suspend fun recordShortcutSuccess(
        triggerPhrase: String,
        normalizedIntent: String,
        targetPackage: String,
        preferredLabel: String
    ) = Unit

    override suspend fun getRecentTasks(limit: Int): List<AutomationTaskRecord> = savedTasks.takeLast(limit)
}

class ScreenAutomationEngineTest {

    private fun enabledSettings() = YaduSettings(
        screenAutomationEnabled = true,
        confirmBeforeSensitiveActions = true,
        voiceOperatorControlEnabled = true,
        enableLocalOcrFallback = true,
        permissions = YaduPermissions(screenAutomation = true, appLaunch = true, onlineAccess = true)
    )

    // Scenario 1 & 3: Open YouTube & search a topic (Hinglish & English)
    @Test
    fun scenario1_and_3_youtubeOpenAndSearchMultiStepVerified() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Yadu, YouTube open karo aur Python tutorial search karo")
        assertNotNull(plan)
        assertEquals("YOUTUBE_SEARCH", plan?.normalizedIntent)

        // Snapshots: after OPEN_APP -> YouTube home; observe+verify search icon; observe+verify search box; verify results
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.google.android.youtube", elements = listOf(ScreenElement("s1", contentDescription = "Search", viewId = "menu_search", clickable = true))),
                ScreenSnapshot(packageName = "com.google.android.youtube", elements = listOf(ScreenElement("s1", contentDescription = "Search", viewId = "menu_search", clickable = true))),
                ScreenSnapshot(packageName = "com.google.android.youtube"),
                ScreenSnapshot(packageName = "com.google.android.youtube", elements = listOf(ScreenElement("e1", viewId = "search_edit_text", editable = true, focused = true))),
                ScreenSnapshot(packageName = "com.google.android.youtube", elements = listOf(ScreenElement("e1", text = "Python tutorial", viewId = "search_edit_text", editable = true))),
                ScreenSnapshot(packageName = "com.google.android.youtube", elements = listOf(ScreenElement("e1", text = "Python tutorial", viewId = "search_edit_text", editable = true))),
                ScreenSnapshot(packageName = "com.google.android.youtube", elements = listOf(ScreenElement("r1", text = "Python tutorial for beginners")))
            )
        )

        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan!!, enabledSettings())

        assertEquals(AutomationAgentState.COMPLETED, outcome.status)
        assertTrue(env.recordedActions.contains("OPEN_APP:youtube"))
        assertTrue(env.recordedActions.any { it.startsWith("SET_TEXT:") && it.contains("Python tutorial") })
        assertTrue(env.recordedActions.contains("SUBMIT_SEARCH"))
        assertEquals("COMPLETED", env.savedTasks.last().status)
    }

    // Scenario 2 & 4: Open Chrome & GitHub repository
    @Test
    fun scenario2_and_4_openChromeAndGithubRepositoryVerified() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan(
            "Yadu, Chrome kholo aur meri GitHub repository open karo",
            knownGithubRepoUrl = "https://github.com/ankityadav/yadu-ai"
        )
        assertNotNull(plan)
        assertEquals("CHROME_OPEN_GITHUB_REPO", plan?.normalizedIntent)

        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.android.chrome"),
                ScreenSnapshot(packageName = "com.android.chrome", elements = listOf(ScreenElement("u1", text = "Search or type URL", viewId = "url_bar", clickable = true))),
                ScreenSnapshot(packageName = "com.android.chrome", elements = listOf(ScreenElement("u1", viewId = "url_bar", editable = true, focused = true))),
                ScreenSnapshot(packageName = "com.android.chrome", elements = listOf(ScreenElement("u1", viewId = "url_bar", editable = true, focused = true))),
                ScreenSnapshot(packageName = "com.android.chrome", elements = listOf(ScreenElement("u1", text = "https://github.com/ankityadav/yadu-ai", viewId = "url_bar", editable = true))),
                ScreenSnapshot(packageName = "com.android.chrome", elements = listOf(ScreenElement("u1", text = "https://github.com/ankityadav/yadu-ai", viewId = "url_bar", editable = true))),
                ScreenSnapshot(packageName = "com.android.chrome", elements = listOf(ScreenElement("g1", text = "github.com · ankityadav/yadu-ai")))
            )
        )

        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan!!, enabledSettings())

        assertEquals(AutomationAgentState.COMPLETED, outcome.status)
        assertTrue(env.recordedActions.contains("OPEN_APP:chrome"))
        assertTrue(env.recordedActions.any { it.contains("https://github.com/ankityadav/yadu-ai") })
    }

    // Scenario 5: Read visible screen content including OCR fallback
    @Test
    fun scenario5_readVisibleScreenIncludesAccessibilityAndOcr() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Screen par kya hai?")
        assertNotNull(plan)
        assertEquals("READ_SCREEN", plan?.normalizedIntent)

        env.observerQueue.add(
            ScreenSnapshot(
                packageName = "com.instagram.android",
                elements = listOf(ScreenElement("n1", text = "Notifications", clickable = true)),
                ocrBlocks = listOf(OcrTextBlock("Rahul liked your reel", UiBounds(40, 220, 620, 290))),
                hasAccessibilityAccess = true,
                hasScreenCaptureConsent = true
            )
        )

        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan!!, enabledSettings())

        assertEquals(AutomationAgentState.COMPLETED, outcome.status)
        assertTrue(outcome.messageDisplay.contains("Instagram"))
        assertTrue(outcome.messageDisplay.contains("Notifications"))
        assertTrue(outcome.messageDisplay.contains("Rahul liked your reel"))
    }

    // Scenario 6: Tap visible button & OCR fallback + Swipe gesture
    @Test
    fun scenario6_tapButtonViaOcrFallbackAndPerformSwipe() = runBlocking {
        val env = FakeScreenEnvironment()
        val tapPlan = VoiceOperatorParser.parseCommandToPlan("Tap Continue")!!
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(
                    packageName = "com.example.app",
                    elements = emptyList(),
                    ocrBlocks = listOf(OcrTextBlock("Continue", UiBounds(100, 1200, 500, 1300)))
                ),
                ScreenSnapshot(packageName = "com.example.app", elements = listOf(ScreenElement("ok", text = "Welcome")))
            )
        )
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val tapOut = loop.executePlan(tapPlan, enabledSettings())
        assertEquals(AutomationAgentState.COMPLETED, tapOut.status)
        assertTrue(env.recordedActions.contains("TAP_COORD:300.0,1250.0"))

        val swipePlan = VoiceOperatorParser.parseCommandToPlan("Swipe left")!!
        env.observerQueue.addAll(listOf(ScreenSnapshot(packageName = "com.example.app"), ScreenSnapshot(packageName = "com.example.app")))
        val swipeOut = loop.executePlan(swipePlan, enabledSettings())
        assertEquals(AutomationAgentState.COMPLETED, swipeOut.status)
        assertTrue(env.recordedActions.any { it.startsWith("SWIPE:") })
    }

    // Scenario 7: Enter text into active input field
    @Test
    fun scenario7_typeTextIntoInputFieldVerified() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Type Meeting at 5 PM")!!
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.example.notes", elements = listOf(ScreenElement("ed", viewId = "note_body", editable = true, focused = true))),
                ScreenSnapshot(packageName = "com.example.notes", elements = listOf(ScreenElement("ed", text = "Meeting at 5 PM", viewId = "note_body", editable = true)))
            )
        )
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val out = loop.executePlan(plan, enabledSettings())
        assertEquals(AutomationAgentState.COMPLETED, out.status)
        assertTrue(env.recordedActions.contains("SET_TEXT:note_body=Meeting at 5 PM"))
    }

    // Scenario 8 & 9 & 10: WhatsApp open, search contact, disambiguate, ask confirmation before sending, verify sent
    @Test
    fun scenario8_9_10_whatsappDisambiguationAndMandatorySendConfirmation() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Yadu, WhatsApp kholo aur Rahul ko Hello message bhejo")!!
        assertEquals("WHATSAPP_SEND_MESSAGE", plan.normalizedIntent)
        assertEquals("Rahul", plan.steps.first { it.disambiguateMultipleMatches }.targetText)

        // Step 0 OPEN_APP verify; Step 1 TAP Search observe+verify; Step 2 TYPE Rahul observe+verify;
        // Step 3 TAP Rahul -> returns TWO matches ("Rahul Sharma", "Rahul Verma") -> triggers DISAMBIGUATING!
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.whatsapp"),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("s", contentDescription = "Search", viewId = "search", clickable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("se", viewId = "search_src_text", editable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("se", viewId = "search_src_text", editable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("c1", text = "Rahul Sharma"), ScreenElement("c2", text = "Rahul Verma"))),
                ScreenSnapshot(
                    packageName = "com.whatsapp",
                    elements = listOf(
                        ScreenElement("c1", text = "Rahul Sharma", clickable = true),
                        ScreenElement("c2", text = "Rahul Verma", clickable = true)
                    )
                )
            )
        )

        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val disambigOut = loop.executePlan(plan, enabledSettings())
        assertEquals(AutomationAgentState.DISAMBIGUATING, disambigOut.status)
        assertEquals(listOf("Rahul Sharma", "Rahul Verma"), disambigOut.disambiguationOptions)

        // User chooses "Rahul Sharma" -> proceeds to type "Hello", then PAUSES for confirmation BEFORE tapping Send!
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("c1", text = "Rahul Sharma", clickable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("title", text = "Rahul Sharma"))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("entry", viewId = "entry", editable = true, focused = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("entry", text = "Hello", viewId = "entry", editable = true)))
            )
        )
        val confirmOut = loop.resumeAfterDisambiguation("Rahul Sharma", enabledSettings())
        assertEquals(AutomationAgentState.AWAITING_CONFIRMATION, confirmOut.status)
        assertFalse(env.recordedActions.any { it.contains("Send") })

        // User confirms -> taps Send & verifies "Hello" visible in chat!
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("send", contentDescription = "Send", viewId = "send", clickable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("msg", text = "Hello")))
            )
        )
        val finalOut = loop.resumeAfterConfirmation(approved = true, settings = enabledSettings())
        assertEquals(AutomationAgentState.COMPLETED, finalOut.status)
        assertTrue(env.recordedActions.any { it.contains("CLICK:Send") })
    }

    // Scenario 9 (negative): Cancel at confirmation never taps Send
    @Test
    fun scenario9b_cancelAtConfirmationPreventsSending() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Open WhatsApp and send Hi to Priya")!!
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.whatsapp"),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("s", contentDescription = "Search", viewId = "search", clickable = true))),
                ScreenSnapshot(packageName = "com.whatsapp"),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("se", viewId = "search_src_text", editable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("c1", text = "Priya", clickable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("c1", text = "Priya", clickable = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("title", text = "Priya"))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("entry", viewId = "entry", editable = true, focused = true))),
                ScreenSnapshot(packageName = "com.whatsapp", elements = listOf(ScreenElement("entry", text = "Hi", viewId = "entry", editable = true)))
            )
        )
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val confirmOut = loop.executePlan(plan, enabledSettings())
        assertEquals(AutomationAgentState.AWAITING_CONFIRMATION, confirmOut.status)

        val cancelledOut = loop.resumeAfterConfirmation(approved = false, settings = enabledSettings())
        assertEquals(AutomationAgentState.STOPPED, cancelledOut.status)
        assertFalse(env.recordedActions.any { it.contains("Send") })
    }

    // Scenario 10b: Wi-Fi toggle respects Android Q+ panel & verifies existing switch state
    @Test
    fun scenario10b_wifiToggleChecksCurrentStateBeforeClicking() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Settings mein jaakar Wi-Fi on karo")!!
        assertEquals("SETTINGS_WIFI_TOGGLE", plan.normalizedIntent)

        // Wi-Fi switch is OFF (checked = false) -> clicks switch -> verified ON
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.android.settings"),
                ScreenSnapshot(
                    packageName = "com.android.settings",
                    elements = listOf(
                        ScreenElement("l1", text = "Wi-Fi", bounds = UiBounds(40, 200, 400, 260)),
                        ScreenElement("sw", viewId = "switch_widget", checkable = true, checked = false, clickable = true, bounds = UiBounds(820, 200, 980, 260))
                    )
                ),
                ScreenSnapshot(
                    packageName = "com.android.settings",
                    elements = listOf(ScreenElement("l1", text = "Wi-Fi"), ScreenElement("sw", viewId = "switch_widget", checkable = true, checked = true))
                )
            )
        )
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val out = loop.executePlan(plan, enabledSettings())
        assertEquals(AutomationAgentState.COMPLETED, out.status)
        assertTrue(env.recordedActions.contains("OPEN_SETTINGS:wifi"))
        assertTrue(env.recordedActions.any { it.contains("switch_widget") })
    }

    // Scenario 11: Missing accessibility permission handled clearly
    @Test
    fun scenario11_missingAccessibilityPermissionHandledClearly() = runBlocking {
        val env = FakeScreenEnvironment(accessibilityGranted = false)
        val plan = VoiceOperatorParser.parseCommandToPlan("Read the screen")!!
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan, enabledSettings())

        assertEquals(AutomationAgentState.ERROR, outcome.status)
        assertEquals("accessibility", outcome.missingPermission)
        assertTrue(outcome.messageDisplay.contains("Accessibility", ignoreCase = true))
    }

    // Scenario 12: App unavailable on device fails honestly
    @Test
    fun scenario12_unavailableAppFailsHonestlyWithoutFakingSuccess() = runBlocking {
        val env = FakeScreenEnvironment(installedApps = setOf("youtube", "chrome"))
        val plan = VoiceOperatorParser.parseCommandToPlan("Open UnknownAppXYZ")!!
        assertEquals("OPEN_APP_VERIFIED", plan.normalizedIntent)

        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan, enabledSettings())

        assertEquals(AutomationAgentState.ERROR, outcome.status)
        assertTrue(outcome.messageDisplay.contains("unavailable", ignoreCase = true) || outcome.messageDisplay.contains("not installed", ignoreCase = true))
    }

    // Scenario 13: Unexpected screen recovery via safe re-observe retry
    @Test
    fun scenario13_unexpectedScreenRecoversOnRetry() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Tap Continue")!!
        // Attempt 1 sees unexpected splash/loading ad; Attempt 2 re-observes & finds "Continue"
        env.observerQueue.addAll(
            listOf(
                ScreenSnapshot(packageName = "com.example.app", elements = listOf(ScreenElement("ad", text = "Loading please wait"))),
                ScreenSnapshot(packageName = "com.example.app", elements = listOf(ScreenElement("btn", text = "Continue", clickable = true))),
                ScreenSnapshot(packageName = "com.example.app", elements = listOf(ScreenElement("home", text = "Dashboard")))
            )
        )
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan, enabledSettings())

        assertEquals(AutomationAgentState.COMPLETED, outcome.status)
        assertTrue(env.recordedActions.any { it.contains("CLICK:Continue") })
    }

    // Scenario 14: Stop automation immediately mid-flight
    @Test
    fun scenario14_stopAutomationImmediatelyHaltsExecution() = runBlocking {
        assertTrue(VoiceOperatorParser.isStopCommand("Stop automation"))
        assertTrue(VoiceOperatorParser.isStopCommand("Ruk jao"))

        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Open YouTube and search Android compose")!!
        env.onActionHook = { action ->
            if (action == "OPEN_APP:youtube") {
                env.requestEmergencyStop()
            }
        }
        env.defaultSnapshot = ScreenSnapshot(packageName = "com.google.android.youtube")

        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val outcome = loop.executePlan(plan, enabledSettings())

        assertEquals(AutomationAgentState.STOPPED, outcome.status)
        assertTrue(env.isEmergencyStopped())
        assertFalse(env.recordedActions.contains("SUBMIT_SEARCH"))
    }

    // Privacy & Security guard tests: banking/OTP/password/FLAG_SECURE blocked & redacted
    @Test
    fun privacyGuardBlocksBankingOtpPasswordAndFlagSecureScreens() = runBlocking {
        val env = FakeScreenEnvironment()
        val plan = VoiceOperatorParser.parseCommandToPlan("Read the screen")!!
        env.observerQueue.add(
            ScreenSnapshot(
                packageName = "com.phonepe.app",
                isSensitiveAppOrField = true,
                sensitivityReason = "Protected financial or credential app (com.phonepe.app)."
            )
        )
        val loop = ScreenAgentLoop(env, env, env, postActionSettleDelayMs = 0L, appLaunchSettleDelayMs = 0L)
        val out = loop.executePlan(plan, enabledSettings())
        assertEquals(AutomationAgentState.ERROR, out.status)
        assertTrue(out.messageDisplay.contains("never captures", ignoreCase = true))

        val redacted = AutomationSafetyGuard.sanitizeElements(
            listOf(ScreenElement("p1", text = "secret123", viewId = "password_input", isPassword = true))
        )
        assertEquals("[REDACTED]", redacted.first().text)
    }

    @Test
    fun whatsappVoiceParsingExtractsCleanContactNames() {
        val cases = listOf(
            "Yadu, WhatsApp kholo aur Rahul ko Hello message bhejo" to ("Rahul" to "Hello"),
            "WhatsApp open karo aur Priya Verma ko Good Morning send karo" to ("Priya Verma" to "Good Morning"),
            "WhatsApp par Rahul ko message bhejo ki Hello" to ("Rahul" to "Hello"),
            "WhatsApp khol kar Ankit ko Hi bhej do" to ("Ankit" to "Hi"),
            "Open WhatsApp and send Hi to Priya" to ("Priya" to "Hi")
        )
        cases.forEach { (cmd, expected) ->
            val plan = VoiceOperatorParser.parseCommandToPlan(cmd)
            assertNotNull("Expected plan for: $cmd", plan)
            assertEquals("WHATSAPP_SEND_MESSAGE", plan!!.normalizedIntent)
            val contactStep = plan.steps.first { it.disambiguateMultipleMatches }
            val msgStep = plan.steps.first { it.targetViewId == "entry" }
            assertEquals("Clean contact for '$cmd'", expected.first, contactStep.targetText)
            assertEquals("Clean message for '$cmd'", expected.second, msgStep.inputText)
        }
    }
}
