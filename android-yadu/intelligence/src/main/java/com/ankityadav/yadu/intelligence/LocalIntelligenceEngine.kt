package com.ankityadav.yadu.intelligence

import android.content.Context
import android.util.Log
import com.ankityadav.yadu.automation.RoutineExecutor
import com.ankityadav.yadu.automation.ScreenAutomationCoordinator
import com.ankityadav.yadu.automation.VoiceOperatorParser
import com.ankityadav.yadu.automation.YaduAlarmScheduler
import com.ankityadav.yadu.calling.CallingManager
import com.ankityadav.yadu.calling.ContactMatch
import com.ankityadav.yadu.core.BrainResult
import com.ankityadav.yadu.core.DeveloperIdentity
import com.ankityadav.yadu.core.SpotifyBridge
import com.ankityadav.yadu.core.SpotifyIntentParser
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.devicecontrol.PhoneControlManager
import com.ankityadav.yadu.memory.DeveloperKnowledgeEngine
import com.ankityadav.yadu.memory.PersonalAlarmEntity
import com.ankityadav.yadu.memory.PersonalKnowledgeEngine
import com.ankityadav.yadu.memory.PersonalMemoryEngine
import com.ankityadav.yadu.memory.YaduDatabase
import com.ankityadav.yadu.online.OnlineAssistantBridge
import com.ankityadav.yadu.online.SpotifyController
import com.ankityadav.yadu.whatsapp.WhatsAppController
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface PendingFlow {
    data class CallDisambiguate(val matches: List<ContactMatch>) : PendingFlow
    data class CallConfirm(val contactName: String, val phone: String) : PendingFlow
    data class WhatsAppAskMessage(val contact: ContactMatch) : PendingFlow
    data class WhatsAppConfirmSend(val contact: ContactMatch, val message: String) : PendingFlow
}

class LocalIntelligenceEngine(
    private val context: Context,
    private val phoneControl: PhoneControlManager = PhoneControlManager(context),
    private val callingManager: CallingManager = CallingManager(context),
    private val whatsAppController: WhatsAppController = WhatsAppController(context),
    private val onlineBridge: OnlineAssistantBridge = OnlineAssistantBridge(context),
    private val routineExecutor: RoutineExecutor = RoutineExecutor(context, phoneControl),
    private val memoryEngine: PersonalMemoryEngine = PersonalMemoryEngine(context),
    private val knowledgeEngine: PersonalKnowledgeEngine = PersonalKnowledgeEngine(context),
    private val developerKnowledge: DeveloperKnowledgeEngine = DeveloperKnowledgeEngine(context),
    private val spotifyBridge: SpotifyBridge = SpotifyController(context),
    private val ragEngine: PersonalRagEngine = PersonalRagEngine(context, knowledgeEngine, memoryEngine),
    private val modelManager: LocalModelManager = LocalModelManager(context),
    private val screenOperator: ScreenAutomationCoordinator = ScreenAutomationCoordinator(context, phoneControl)
) {
    private var pendingFlow: PendingFlow? = null
    private val localNotesPrefs = context.getSharedPreferences("yadu_local_notes", Context.MODE_PRIVATE)
    private val dao = YaduDatabase.getInstance(context).memoryDao()

    fun recommendModelTier(): String {
        val evals = modelManager.evaluateAllModels()
        return evals.lastOrNull { it.compatible && !it.spec.isBuiltIn }?.spec?.id ?: "yadu-rule-core"
    }

    fun process(input: String, isOnline: Boolean, settings: YaduSettings): BrainResult {
        val raw = cleanSpeechArtifacts(input)
        Log.d(TAG, "process() input='$raw', isOnline=$isOnline")

        if (raw.isEmpty()) {
            return BrainResult(
                intent = "empty",
                displayText = "Please tap the orb and speak a command.",
                speechText = "Please tap the orb and speak a command.",
                actionSuccess = false
            )
        }

        val wakeStripped = stripWakeWord(raw, settings.wakeWord)
        if (wakeStripped.wakeOnly) {
            val greet = settings.preferredGreeting.ifBlank { "Yes, I am listening." }
            return BrainResult(
                intent = "wake_word",
                displayText = greet,
                speechText = greet,
                requiresFollowUpListening = settings.permissions.autoFollowUp
            )
        }

        val effectiveRaw = wakeStripped.command
        val lower = effectiveRaw.lowercase(Locale.ENGLISH)
        val isHindi = settings.languageCode == "hi" ||
            Regex("\\b(kya|kisne|batao|kholo|karo|badhao|kam|bhejo|kitni|chalao|kaise|naam|chutkula|tarikh|samay|baje|mausam|gana|gaana|bajao)\\b")
                .containsMatchIn(lower)
        val perms = settings.permissions
        val effectiveOnline = isOnline && !settings.offlineOnlyMode

        // 0. Immediate emergency stop & active screen-operator disambiguation/confirmation turns
        if (screenOperator.hasPendingInteraction() ||
            (VoiceOperatorParser.isStopCommand(effectiveRaw) &&
                (screenOperator.isRunning() || lower.contains("automation")))
        ) {
            val opRes = runBlocking {
                screenOperator.handleVoiceCommand(
                    rawCommand = effectiveRaw,
                    settings = settings,
                    knownGithubRepoUrl = resolveKnownGithubRepoUrl(settings.activeProfileScopeId)
                )
            }
            if (opRes != null) return opRes
        }

        // Record & extract personal memories locally (no cloud upload)
        if (settings.memoryEnabled && pendingFlow == null) {
            runBlocking {
                runCatching { memoryEngine.processTurnForMemory(effectiveRaw, settings.memoryEnabled) }
            }
        }

        // 1. Multi-turn pending confirmation / disambiguation / WhatsApp drafting
        when (val flow = pendingFlow) {
            is PendingFlow.CallDisambiguate -> {
                val picked = flow.matches.filter {
                    it.displayName.lowercase().contains(lower) ||
                        (it.nickname.isNotBlank() && it.nickname.lowercase().contains(lower))
                }
                if (picked.size == 1) {
                    val chosen = picked.first()
                    pendingFlow = PendingFlow.CallConfirm(chosen.displayName, chosen.phoneNumber)
                    val msg = "Kya main ${chosen.displayName} (${chosen.phoneNumber}) ko call kar doon?"
                    return BrainResult(
                        intent = "call_confirm",
                        displayText = msg,
                        speechText = msg,
                        requiresConfirmation = true,
                        requiresFollowUpListening = perms.autoFollowUp
                    )
                }
                pendingFlow = null
            }
            is PendingFlow.CallConfirm -> {
                if (lower.startsWith("yes") || lower.startsWith("haan") || lower == "ok" || lower == "sure") {
                    pendingFlow = null
                    if (!perms.phoneCall) {
                        return permissionDeniedResult("phoneCall", "Phone Call permission is turned off in Settings.")
                    }
                    val placed = callingManager.placeCallOrOpenDialer(flow.phone)
                    val msg = if (placed) "Calling ${flow.contactName}." else "Opening dialer for ${flow.contactName}."
                    return BrainResult("call_execute", msg, msg)
                } else if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")) {
                    pendingFlow = null
                    return BrainResult("cancelled", "Call cancelled.", "Call cancelled.")
                } else {
                    pendingFlow = null
                }
            }
            is PendingFlow.WhatsAppAskMessage -> {
                if (lower.contains("cancel") || lower == "no" || lower == "nahi") {
                    pendingFlow = null
                    return BrainResult("cancelled", "WhatsApp message cancelled.", "WhatsApp message cancelled.")
                }
                pendingFlow = PendingFlow.WhatsAppConfirmSend(flow.contact, effectiveRaw)
                val msg = "${flow.contact.displayName} ko ye message bhejna hai: $effectiveRaw. Kya main ise WhatsApp par bhej doon?"
                return BrainResult(
                    intent = "whatsapp_confirm",
                    displayText = msg,
                    speechText = msg,
                    requiresConfirmation = true,
                    requiresFollowUpListening = perms.autoFollowUp
                )
            }
            is PendingFlow.WhatsAppConfirmSend -> {
                if (lower.startsWith("yes") || lower.startsWith("haan") || lower.contains("send") || lower == "ok") {
                    pendingFlow = null
                    if (!perms.whatsapp) {
                        return permissionDeniedResult("whatsapp", "WhatsApp permission is turned off in Settings.")
                    }
                    val opened = whatsAppController.openChatWithPreparedMessage(flow.contact.phoneNumber, flow.message)
                    val msg = if (opened) {
                        "WhatsApp opened with your prepared message for ${flow.contact.displayName}. Please tap Send in WhatsApp."
                    } else {
                        "Could not open WhatsApp."
                    }
                    return BrainResult("whatsapp_prepared", msg, msg, actionSuccess = opened)
                } else if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")) {
                    pendingFlow = null
                    return BrainResult("cancelled", "WhatsApp message cancelled.", "WhatsApp message cancelled.")
                } else {
                    pendingFlow = null
                }
            }
            null -> Unit
        }

        // 2. Permanent Local Developer Knowledge Database (YaduDeveloperKnowledge - Verified Only)
        val devMatch = runBlocking {
            runCatching { developerKnowledge.answerQuestion(effectiveRaw, preferHindi = isHindi) }.getOrNull()
        }
        if (devMatch != null) {
            return BrainResult("developer_knowledge", devMatch.answer, devMatch.answer)
        }
        if (lower.contains("who developed") || lower.contains("who created") ||
            lower.contains("who made you") || lower.contains("who built you") ||
            lower.contains("your developer") || lower.contains("tumhe kisne banaya") ||
            lower.contains("kisne banaya") || lower.contains("developer kaun")
        ) {
            val reply = if (isHindi) DeveloperIdentity.REPLY_HINDI else DeveloperIdentity.REPLY_ENGLISH
            return BrainResult("developer_identity", reply, reply)
        }

        // 2.5 High-Priority Spotify Favourite Playlist & Music Playback Control
        // Runs BEFORE YouTube song search so "Play music" / "Gaane baja do" never triggers random YouTube results.
        SpotifyIntentParser.detectVoiceAction(effectiveRaw)?.let { musicAction ->
            if (settings.offlineOnlyMode) {
                return BrainResult(
                    "offline_only",
                    "Offline-Only Mode is active in Privacy Settings.",
                    "Offline-Only Mode is active.",
                    actionSuccess = false
                )
            }
            val scopeId = settings.activeProfileScopeId.ifBlank { "default" }
            val outcome = spotifyBridge.handleVoiceAction(
                userId = scopeId,
                action = musicAction,
                isOnline = effectiveOnline
            )
            return BrainResult(
                intent = outcome.intentTag,
                displayText = outcome.displayText,
                speechText = outcome.speechText,
                actionSuccess = outcome.success
            )
        }

        // 3. Personal Memory & Knowledge Queries (Offline)
        if (Regex("\\b(what do you remember|what do you know about me|mere baare mein|my profile|my projects|my skills|my education|my college|my background|my personal information|my personal info)\\b").containsMatchIn(lower)) {
            if (settings.personalKnowledgeEnabled &&
                !Regex("\\bwhat do you remember\\b").containsMatchIn(lower)
            ) {
                val ragOutcome = runBlocking {
                    runCatching {
                        if (ragEngine.hasDocumentsForScope(settings.activeProfileScopeId)) {
                            ragEngine.answerQuestion(effectiveRaw, settings, isHindi)
                        } else null
                    }.getOrNull()
                }
                if (ragOutcome != null && ragOutcome.matched) {
                    return BrainResult(ragOutcome.intent, ragOutcome.answerText, ragOutcome.speechText)
                }
            }
            if (!settings.memoryEnabled) {
                val msg = "Personal Memory is turned off in Settings."
                return BrainResult("memory_disabled", msg, msg)
            }
            val summary = runBlocking {
                val prof = dao.getProfileOnce()
                val relevant = memoryEngine.retrieveRelevant(effectiveRaw, 3)
                buildString {
                    if (prof != null && prof.name.isNotBlank()) {
                        append("Profile: ${prof.name}")
                        if (prof.role.isNotBlank()) append(" (${prof.role})")
                        if (prof.projectsCsv.isNotBlank()) append(". Projects: ${prof.projectsCsv}")
                    } else if (relevant.isNotEmpty()) {
                        append(relevant.joinToString(" · ") { it.content })
                    } else {
                        append("No personal memories saved yet. Add or approve memories in Settings.")
                    }
                }
            }
            return BrainResult("memory_recall", summary, summary)
        }

        // 3.5 Yadu Screen Intelligence & Multi-Step Operator Engine (Accessibility + Local OCR)
        if (settings.screenAutomationEnabled && settings.voiceOperatorControlEnabled) {
            val previewPlan = VoiceOperatorParser.parseCommandToPlan(
                effectiveRaw,
                resolveKnownGithubRepoUrl(settings.activeProfileScopeId)
            )
            if (previewPlan != null && previewPlan.normalizedIntent != "OPEN_APP_VERIFIED") {
                val requiresOnline = previewPlan.normalizedIntent in setOf(
                    "YOUTUBE_SEARCH",
                    "CHROME_OPEN_GITHUB_REPO",
                    "CHROME_OPEN_URL",
                    "CHROME_SEARCH",
                    "INSTAGRAM_NOTIFICATIONS"
                )
                if (requiresOnline && settings.offlineOnlyMode) {
                    return BrainResult(
                        "offline_only",
                        "Offline-Only Mode is active in Privacy Settings.",
                        "Offline-Only Mode is active.",
                        actionSuccess = false
                    )
                }
                if (requiresOnline && !perms.onlineAccess) {
                    return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings.")
                }
                val opResult = runBlocking {
                    screenOperator.handleVoiceCommand(
                        rawCommand = effectiveRaw,
                        settings = settings,
                        knownGithubRepoUrl = resolveKnownGithubRepoUrl(settings.activeProfileScopeId)
                    )
                }
                if (opResult != null) {
                    return opResult
                }
            }
        }

        // 4. Compound YouTube / Specific Song Play & Search Commands
        val hasYouTube = Regex("\\b(youtube|you\\s*tube|yt)\\b").containsMatchIn(lower)
        val hasSearchOrPlay = Regex("\\b(search|dhundo|chalao|play|bajao|sunao|video|song|songs|gaana|gana|music|find|look\\s+up)\\b")
            .containsMatchIn(lower)
        val specificYouTubeSongRequest = !lower.contains("spotify") &&
            !lower.contains("playlist") &&
            !lower.contains("favourite") &&
            !lower.contains("favorite") &&
            Regex("^(?:play|bajao|sunao)\\s+(?!my\\b|music\\b|songs?\\b|gaane\\b|gaana\\b)[a-z0-9\\s]{2,40}\\b(?:song|songs|gaana|video)\\b")
                .containsMatchIn(lower)
        if ((hasYouTube && hasSearchOrPlay) || specificYouTubeSongRequest) {
            if (settings.offlineOnlyMode) {
                return BrainResult("offline_only", "Offline-Only Mode is active in Privacy Settings.", "Offline-Only Mode is active.", actionSuccess = false)
            }
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings.")
            }
            if (!perms.appLaunch) {
                return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings.")
            }
            if (!effectiveOnline) {
                return BrainResult("offline", "Offline Mode active. Connect to internet to search YouTube.", "Offline Mode active.", actionSuccess = false)
            }
            val ytQuery = extractYouTubeSearchQuery(effectiveRaw)
            val wantsPlay = Regex("\\b(play|bajao|sunao)\\b").containsMatchIn(lower)
            val ok = onlineBridge.searchYouTube(ytQuery, autoPlayHint = wantsPlay)
            val msg = if (ok) {
                if (wantsPlay) "Playing $ytQuery on YouTube." else "Searching YouTube for $ytQuery."
            } else {
                "Unable to open YouTube right now."
            }
            return BrainResult("youtube_search", msg, msg, actionSuccess = ok)
        }

        // 5. Compound Chrome / Google Search Commands
        val isGoogleSearch = Regex("\\bchrome\\b.*\\bsearch\\b|\\bgoogle\\b.*\\b(search|par|pe|kya|who|what|find)\\b|^(?:search|find|look\\s+up|google)\\s+")
            .containsMatchIn(lower)
        if (isGoogleSearch && !hasYouTube) {
            if (settings.offlineOnlyMode) {
                return BrainResult("offline_only", "Offline-Only Mode is active in Privacy Settings.", "Offline-Only Mode is active.", actionSuccess = false)
            }
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings.")
            }
            if (!perms.appLaunch) {
                return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings.")
            }
            if (!effectiveOnline) {
                return BrainResult("offline", "Offline Mode active. Connect to internet for Google search.", "Offline Mode active.", actionSuccess = false)
            }
            val googleQuery = extractGoogleSearchQuery(effectiveRaw)
            val ok = onlineBridge.searchWeb(googleQuery)
            val msg = if (ok) "Searching Google for $googleQuery." else "Unable to open browser for search."
            return BrainResult("google_search", msg, msg, actionSuccess = ok)
        }

        // 6. Maps Navigation
        if (lower.contains("navigate") || lower.contains("directions") || lower.contains("rasta")) {
            if (settings.offlineOnlyMode) {
                return BrainResult("offline_only", "Offline-Only Mode is active in Privacy Settings.", "Offline-Only Mode is active.", actionSuccess = false)
            }
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings.")
            }
            if (!perms.appLaunch) {
                return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings.")
            }
            val dest = effectiveRaw
                .replace(Regex("(?i)\\b(open|maps|google maps|and|navigate|to|directions|mein|ka|rasta|batao|show)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (dest.isNotBlank()) {
                if (!effectiveOnline) {
                    return BrainResult("offline", "Offline Mode active. Connect to internet for navigation.", "Offline Mode active.", actionSuccess = false)
                }
                val ok = onlineBridge.openMaps(dest)
                val msg = if (ok) "Opening Maps navigation to $dest." else "Google Maps is unavailable on this device."
                return BrainResult("maps_nav", msg, msg, actionSuccess = ok)
            }
        }

        // 7. Flashlight / Torch (Offline)
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light") || lower.contains("batti")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("bujhao") || lower.contains("disable")
            val on = !turnOff
            val ok = phoneControl.setFlashlight(on)
            val msg = if (ok) {
                if (isHindi) "Torch ${if (on) "on" else "off"} kar di hai." else "Flashlight turned ${if (on) "on" else "off"}."
            } else {
                "Flashlight unavailable on this device."
            }
            return BrainResult("flashlight", msg, msg, actionSuccess = ok)
        }

        // 8. Volume Control (Offline)
        if (lower.contains("volume") || lower.contains("awaaz") || lower.contains("awaz") || lower.contains("sound")) {
            val isDown = lower.contains("down") || lower.contains("decrease") || lower.contains("kam") ||
                lower.contains("low") || lower.contains("slow") || lower.contains("ghatao") || lower.contains("reduce")
            val isUp = lower.contains("up") || lower.contains("increase") || lower.contains("badhao") ||
                lower.contains("badao") || lower.contains("zyada") || lower.contains("tez") || lower.contains("raise") || lower.contains("high")

            if (isDown || isUp) {
                val level = phoneControl.adjustVolume(raise = isUp && !isDown)
                val pct = phoneControl.getVolumePercentage()
                val ok = level >= 0
                val msg = if (ok) {
                    if (isHindi) "Volume ${if (isUp) "badha" else "kam kar"} diya hai ($pct%)."
                    else "Volume ${if (isUp) "increased" else "decreased"} to $pct%."
                } else {
                    "Unable to adjust volume."
                }
                return BrainResult("volume", msg, msg, actionSuccess = ok)
            }
        }

        // 9. Battery Status (Offline)
        if (lower.contains("battery")) {
            val pct = phoneControl.getBatteryPercentage()
            val msg = if (pct >= 0) {
                if (isHindi) "Battery $pct percent hai." else "Battery level is $pct percent."
            } else {
                "Unable to read battery percentage."
            }
            return BrainResult("battery", msg, msg, actionSuccess = pct >= 0)
        }

        // 10. Routines (Offline)
        if (lower.contains("study mode")) {
            val msg = routineExecutor.runStudyMode()
            return BrainResult("routine_study", msg, msg)
        }
        if (lower.contains("good night") || lower.contains("shubh ratri")) {
            val msg = routineExecutor.runGoodNight()
            return BrainResult("routine_night", msg, msg)
        }

        // 11. Smart Personal Alarm, Sleep Reminder & Study/Work Reminders
        if (Regex("\\b(alarm|sleep reminder|study reminder|work reminder)\\b").containsMatchIn(lower)) {
            if (!perms.notifications) {
                return permissionDeniedResult("notifications", "Timers & Alerts permission is turned off in Settings.")
            }
            val parsedAlarm = parseAlarmTime(lower)
            val category = when {
                lower.contains("sleep") -> "sleep"
                lower.contains("study") -> "study"
                lower.contains("work") -> "work"
                else -> "wakeup"
            }
            val label = when (category) {
                "sleep" -> "Sleep Reminder"
                "study" -> "Study Reminder"
                "work" -> "Work Reminder"
                else -> "Yadu Alarm"
            }
            val voiceMsg = when (category) {
                "sleep" -> settings.customSleepMessage
                "study", "work" -> settings.customReminderMessage
                else -> settings.customWakeupMessage
            }
            val entity = PersonalAlarmEntity(
                id = "alarm-${UUID.randomUUID()}",
                hour = parsedAlarm.first,
                minute = parsedAlarm.second,
                label = label,
                category = category,
                customVoiceMessage = voiceMsg,
                speechRate = settings.speechRate,
                enabled = true
            )
            runBlocking {
                dao.upsertAlarm(entity)
                YaduAlarmScheduler.scheduleAlarm(context, entity)
            }
            val exactOk = YaduAlarmScheduler.canScheduleExactAlarms(context)
            val formattedTime = String.format(Locale.ENGLISH, "%02d:%02d", parsedAlarm.first, parsedAlarm.second)
            val msg = if (exactOk) {
                "$label scheduled for $formattedTime."
            } else {
                "$label scheduled for $formattedTime (enable Exact Alarms in Settings for precise timing)."
            }
            return BrainResult("alarm", msg, msg, actionSuccess = true)
        }

        if (lower.contains("timer")) {
            if (!perms.notifications) {
                return permissionDeniedResult("notifications", "Timers & Alerts permission is turned off in Settings.")
            }
            val hours = Regex("(\\d+)\\s*(hour|hours|hr|hrs|ghanta|ghante)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val mins = Regex("(\\d+)\\s*(min|minute|minutes|minat)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val secs = Regex("(\\d+)\\s*(sec|second|seconds)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val totalSecs = when {
                hours != null -> hours * 3600
                mins != null -> mins * 60
                secs != null -> secs
                else -> 60
            }
            val ok = phoneControl.startTimer(totalSecs, "YADU Timer")
            val msg = if (ok) "Timer started for $totalSecs seconds." else "No clock app found to start timer."
            return BrainResult("timer", msg, msg, actionSuccess = ok)
        }

        // 12. Local Notes (Offline)
        if (Regex("(?:save|take|write|create|add|likho)\\s+(?:a\\s+)?note\\b").containsMatchIn(lower)) {
            val noteBody = effectiveRaw.replace(Regex("(?i)^.*?(?:save|take|write|create|add|likho)\\s+(?:a\\s+)?note[:\\s-]*"), "").trim()
            if (noteBody.isNotBlank()) {
                saveLocalNote(noteBody)
                val msg = "Note saved locally: $noteBody"
                return BrainResult("save_note", msg, msg)
            }
        }
        if (Regex("\\b(read|show|list|mere)\\b.*\\bnotes?\\b").containsMatchIn(lower)) {
            val notes = readLocalNotes()
            val msg = if (notes.isEmpty()) {
                "You have no saved notes right now."
            } else {
                "Your latest notes: ${notes.takeLast(3).reversed().joinToString(". ")}"
            }
            return BrainResult("read_notes", msg, msg)
        }

        // 13. WhatsApp Voice Workflow (Trusted + Contacts)
        if (lower.contains("whatsapp") || lower.contains("whats app") || lower.contains("watsapp")) {
            if (!perms.whatsapp) {
                return permissionDeniedResult("whatsapp", "WhatsApp permission is disabled in Settings.")
            }
            if (!whatsAppController.isWhatsAppInstalled()) {
                return BrainResult("whatsapp_missing", "WhatsApp is not installed on this device.", "WhatsApp is not installed.", actionSuccess = false)
            }
            val wantsDirectOpen = (lower.contains("kholo") || lower.contains("open") || lower.contains("chalao") || lower == "whatsapp") &&
                !lower.contains("message") && !lower.contains("bhejo") && !lower.contains("chat")
            if (wantsDirectOpen) {
                if (!perms.appLaunch) {
                    return permissionDeniedResult("appLaunch", "App Launch permission is disabled in Settings.")
                }
                val ok = whatsAppController.openWhatsApp()
                val msg = if (ok) "Opening WhatsApp." else "Unable to open WhatsApp."
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
            if (!perms.contacts) {
                return permissionDeniedResult("contacts", "Contacts permission is disabled in Settings.")
            }
            val trustedList = loadEnabledTrustedContacts()
            val multiStepParsed = VoiceOperatorParser.parseCommandToPlan(effectiveRaw)
                ?.takeIf { it.normalizedIntent == "WHATSAPP_SEND_MESSAGE" }
            val parsedContact = multiStepParsed?.steps?.firstOrNull { it.disambiguateMultipleMatches }?.targetText
            val parsedMessage = multiStepParsed?.steps?.firstOrNull { it.action.name == "TYPE_TEXT" && it.targetViewId == "entry" }?.inputText

            val queryName = parsedContact ?: lower
                .replace(Regex("\\b(whats\\s*app|whatsapp|watsapp|message|bhejo|send|ko|to|karo|please|kholo|aur)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val matches = callingManager.searchContacts(queryName, trustedList)
            if (matches.isEmpty()) {
                return BrainResult("wa_no_contact", "Contact not found in Trusted Contacts or address book.", "Contact not found.", actionSuccess = false)
            }
            if (!parsedMessage.isNullOrBlank()) {
                pendingFlow = PendingFlow.WhatsAppConfirmSend(matches.first(), parsedMessage)
                val msg = "${matches.first().displayName} ko ye message bhejna hai: $parsedMessage. Kya main ise WhatsApp par bhej doon?"
                return BrainResult(
                    intent = "whatsapp_confirm",
                    displayText = msg,
                    speechText = msg,
                    requiresConfirmation = true,
                    requiresFollowUpListening = perms.autoFollowUp
                )
            }
            pendingFlow = PendingFlow.WhatsAppAskMessage(matches.first())
            val msg = "${matches.first().displayName} ko kya message bhejna hai?"
            return BrainResult("wa_ask_msg", msg, msg, requiresFollowUpListening = perms.autoFollowUp)
        }

        // 14. Calling Voice Workflow (Trusted Contacts + Duplicate Clarification + Safe Confirm)
        if (Regex("\\b(call|dial|dialer)\\b").containsMatchIn(lower) || lower.contains("phone lagao")) {
            if (lower.contains("dialer")) {
                if (!perms.appLaunch) {
                    return permissionDeniedResult("appLaunch", "App Launch permission is disabled in Settings.")
                }
                val ok = phoneControl.openInstalledApp("dialer")
                val msg = if (ok) "Opening Dialer." else "Unable to open Dialer."
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
            if (!perms.phoneCall) {
                return permissionDeniedResult("phoneCall", "Phone Calling permission is disabled in Settings.")
            }
            val digitsOnly = Regex("\\b(\\+?\\d[\\d\\s-]{7,14}\\d)\\b").find(effectiveRaw)?.value
                ?.replace(Regex("[\\s-]"), "")
            if (!digitsOnly.isNullOrBlank()) {
                if (!callingManager.isSimReady()) {
                    return BrainResult("no_sim", "No active SIM card detected.", "No active SIM card detected.", actionSuccess = false)
                }
                pendingFlow = PendingFlow.CallConfirm(digitsOnly, digitsOnly)
                val msg = "Kya main $digitsOnly par call kar doon?"
                return BrainResult("call_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = perms.autoFollowUp)
            }
            if (!perms.contacts) {
                return permissionDeniedResult("contacts", "Contacts permission is disabled in Settings.")
            }
            if (!callingManager.isSimReady()) {
                return BrainResult("no_sim", "No active SIM card detected.", "No active SIM card detected.", actionSuccess = false)
            }
            val cleaned = lower
                .replace(Regex("\\b(call|karo|lagao|ko|phone|please|to|my)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val trustedList = loadEnabledTrustedContacts()
            val matches = callingManager.searchContacts(cleaned, trustedList)
            if (matches.isEmpty()) {
                return BrainResult("no_contact", "Contact '$cleaned' not found in Trusted Contacts or address book.", "Contact not found.", actionSuccess = false)
            }
            if (matches.size > 1) {
                pendingFlow = PendingFlow.CallDisambiguate(matches)
                val names = matches.take(3).joinToString(" ya ") { it.displayName }
                val msg = "${matches.size} contacts mile: $names. Kisko call karoon?"
                return BrainResult("call_disambiguate", msg, msg, requiresFollowUpListening = perms.autoFollowUp)
            }
            val contact = matches.first()
            pendingFlow = PendingFlow.CallConfirm(contact.displayName, contact.phoneNumber)
            val msg = "Kya main ${contact.displayName} (${contact.phoneNumber}) ko call kar doon?"
            return BrainResult("call_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = perms.autoFollowUp)
        }

        // 15. Installed Apps & System Settings (Offline + Web Fallback)
        val appAliases = listOf(
            "youtube music" to listOf("youtube music", "yt music"),
            "youtube" to listOf("youtube", "you tube", "yt"),
            "gmail" to listOf("gmail", "email", "mail"),
            "drive" to listOf("google drive", "drive"),
            "instagram" to listOf("instagram", "insta"),
            "facebook" to listOf("facebook", "fb"),
            "chrome" to listOf("chrome", "google chrome", "browser"),
            "maps" to listOf("google maps", "maps"),
            "google" to listOf("google"),
            "camera" to listOf("camera"),
            "gallery" to listOf("gallery", "photos"),
            "calculator" to listOf("calculator", "calc"),
            "contacts" to listOf("contacts"),
            "dialer" to listOf("dialer"),
            "music" to listOf("music", "spotify"),
            "wifi settings" to listOf("wifi settings", "wi-fi settings", "wifi"),
            "bluetooth settings" to listOf("bluetooth settings", "bluetooth"),
            "location settings" to listOf("location settings", "gps settings"),
            "display settings" to listOf("display settings"),
            "sound settings" to listOf("sound settings"),
            "app settings" to listOf("app settings"),
            "settings" to listOf("settings")
        )

        for ((canonical, aliases) in appAliases) {
            if (aliases.any { alias -> Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(lower) }) {
                if (!perms.appLaunch) {
                    return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings.")
                }
                val ok = phoneControl.openInstalledApp(canonical)
                val label = canonical.split(" ").joinToString(" ") { w ->
                    w.replaceFirstChar { it.uppercase() }
                }
                val msg = if (ok) {
                    if (isHindi) "$label khol raha hoon." else "Opening $label."
                } else {
                    "$label is unavailable on this device."
                }
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
        }

        // 16. Deterministic Smart Mathematics & Unit Conversions (Zero LLM token usage)
        SmartMathEngine.convertUnits(effectiveRaw)?.let { converted ->
            return BrainResult("unit_conversion", converted, converted)
        }
        SmartMathEngine.solve(effectiveRaw)?.let { mathRes ->
            val msg = when {
                settings.responseLength == "brief" -> "Answer: ${mathRes.shortAnswer}"
                isHindi -> mathRes.explanationHi
                else -> mathRes.explanationEn
            }
            return BrainResult("math_${mathRes.category}", msg, msg)
        }

        // 17. Date, Time & Greetings
        if (Regex("\\b(date|tarikh|tareekh|today)\\b").containsMatchIn(lower) && !lower.contains("update")) {
            val dateStr = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Aaj $dateStr hai." else "Today is $dateStr."
            return BrainResult("date", reply, reply)
        }
        if (Regex("\\b(time|samay|baje)\\b").containsMatchIn(lower) && !lower.contains("timer")) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Abhi $timeStr ho rahe hain." else "It is $timeStr."
            return BrainResult("time", reply, reply)
        }

        if (Regex("^(hi|hello|hey|namaste|good morning|good afternoon|good evening|yadu)\\b").containsMatchIn(lower)) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val greeting = when {
                lower.contains("morning") || hour in 5..11 -> "Good morning! How can I help?"
                lower.contains("afternoon") || hour in 12..16 -> "Good afternoon! Ready for your command."
                lower.contains("evening") || hour in 17..22 -> "Good evening! What would you like me to do?"
                isHindi -> "Namaste! Main ${settings.assistantName} hoon. Bataiye kya karna hai?"
                else -> settings.preferredGreeting.ifBlank { "${settings.assistantName} is ready." }
            }
            return BrainResult("greeting", greeting, greeting, requiresFollowUpListening = perms.autoFollowUp)
        }

        if (Regex("(how are you|kaise ho|kya haal|what can you do)").containsMatchIn(lower)) {
            val reply = if (lower.contains("what can you do")) {
                "I am ${settings.assistantName}. I can launch apps, search YouTube, call trusted contacts, prepare WhatsApp messages, manage personal memory, schedule alarms and sleep reminders, and solve algebra or calculus math offline."
            } else {
                "Main bilkul theek hoon! Bataiye, main aapki kya madad kar sakta hoon?"
            }
            return BrainResult("smalltalk", reply, reply)
        }

        if (Regex("\\b(thank you|thanks|shukriya|dhanyavaad)\\b").containsMatchIn(lower)) {
            val reply = if (isHindi) "Aapka swagat hai!" else "You're welcome."
            return BrainResult("thanks", reply, reply)
        }

        if (Regex("\\b(joke|funny|chutkula)\\b").containsMatchIn(lower)) {
            val joke = if (isHindi) {
                "Ek coffee aur ek offline AI mein kya common hai? Dono bina internet ke bhi dimaag tezz chalate hain!"
            } else {
                "Why do programmers prefer dark mode? Because light attracts bugs."
            }
            return BrainResult("joke", joke, joke)
        }

        // 18. Live Public Weather
        if (lower.contains("weather") || lower.contains("mausam") || lower.contains("temperature")) {
            if (settings.offlineOnlyMode) {
                return BrainResult("offline_only", "Offline-Only Mode is active in Privacy Settings.", "Offline-Only Mode is active.", actionSuccess = false)
            }
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search & Weather permission is disabled in Settings.")
            }
            if (!effectiveOnline) {
                return BrainResult("offline", "Offline Mode active. Connect to internet for weather updates.", "Offline Mode active.", actionSuccess = false)
            }
            val cityMatch = Regex("(?:in|of|at|ka|ki|for)\\s+([a-zA-Z\\s]{2,24})", RegexOption.IGNORE_CASE).find(effectiveRaw)
            val city = cityMatch?.groupValues?.get(1)?.trim() ?: "Nawada"
            val report = onlineBridge.fetchWeather(city)
            if (report != null) {
                val msg = if (isHindi) {
                    "${report.city} mein abhi temperature ${report.temperatureC}°C aur humidity ${report.humidity}% hai."
                } else {
                    "Currently in ${report.city}, it is ${report.temperatureC} degrees Celsius with ${report.humidity}% humidity."
                }
                return BrainResult("weather", msg, msg)
            }
            val ok = onlineBridge.searchWeb("weather in $city")
            val msg = if (ok) "Opening weather results for $city." else "Unable to check weather right now."
            return BrainResult("weather", msg, msg, actionSuccess = ok)
        }

        // 19. Personal Knowledge Base RAG (Offline-first document intelligence)
        if (PersonalRagPureEngine.isPersonalQuestion(effectiveRaw)) {
            val rag = runBlocking {
                runCatching { ragEngine.answerQuestion(effectiveRaw, settings, isHindi) }.getOrNull()
            }
            if (rag != null) {
                val hasDocs = runBlocking {
                    runCatching { ragEngine.hasDocumentsForScope(settings.activeProfileScopeId) }.getOrDefault(false)
                }
                if (rag.matched || hasDocs) {
                    return BrainResult(
                        intent = rag.intent,
                        displayText = rag.answerText,
                        speechText = rag.speechText,
                        actionSuccess = rag.matched
                    )
                }
            }
        }

        if (settings.screenAutomationEnabled && settings.voiceOperatorControlEnabled) {
            val openPlan = VoiceOperatorParser.parseCommandToPlan(effectiveRaw)
            if (openPlan != null && openPlan.normalizedIntent == "OPEN_APP_VERIFIED") {
                val opResult = runBlocking {
                    screenOperator.handleVoiceCommand(effectiveRaw, settings)
                }
                if (opResult != null) return opResult
            }
        }

        val fallback = if (isHindi) {
            "'${effectiveRaw}' samajh nahi aaya. Try karein: 'Solve 2x + 5 = 15', 'Open YouTube', 'Torch on', ya 'My profile'."
        } else {
            "I didn't quite catch '$effectiveRaw'. Try 'Solve x^2 - 5x + 6 = 0', 'Open YouTube', or 'What do you remember about me?'."
        }
        Log.w(TAG, "Unmatched command='$effectiveRaw'")
        return BrainResult("unrecognized", fallback, fallback, actionSuccess = false)
    }

    private fun resolveKnownGithubRepoUrl(scopeId: String): String {
        return runBlocking {
            runCatching {
                val prof = dao.getProfileOnce()
                val profUrl = Regex("https?://github\\.com/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)?")
                    .find("${prof?.projectsCsv.orEmpty()} ${prof?.skillsCsv.orEmpty()}")?.value
                if (!profUrl.isNullOrBlank()) return@runCatching profUrl

                if (ragEngine.hasDocumentsForScope(scopeId)) {
                    val rag = ragEngine.answerQuestion("my github repository link", YaduSettings(activeProfileScopeId = scopeId), false)
                    val docUrl = Regex("https?://github\\.com/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)?")
                        .find(rag.answerText)?.value
                    if (!docUrl.isNullOrBlank()) return@runCatching docUrl
                }
                ""
            }.getOrDefault("")
        }
    }

    private fun loadEnabledTrustedContacts(): List<ContactMatch> = runBlocking {
        runCatching {
            dao.getEnabledTrustedContactsOnce().map {
                ContactMatch(
                    id = it.id,
                    displayName = it.name,
                    phoneNumber = it.phone,
                    nickname = it.nickname,
                    fromTrustedList = true
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun permissionDeniedResult(permissionKey: String, message: String): BrainResult =
        BrainResult(
            intent = "permission_required",
            displayText = message,
            speechText = message,
            actionSuccess = false,
            missingPermission = permissionKey
        )

    private fun parseAlarmTime(lower: String): Pair<Int, Int> {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
        if (m == null) return 7 to 0
        var hour = m.groupValues[1].toIntOrNull() ?: 7
        val minute = m.groupValues[2].toIntOrNull() ?: 0
        val mer = m.groupValues[3].lowercase()
        if (mer == "pm" && hour in 1..11) hour += 12
        if (mer == "am" && hour == 12) hour = 0
        return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
    }

    private fun saveLocalNote(text: String) {
        val existing = readLocalNotes().toMutableList()
        existing.add(text)
        val trimmed = existing.takeLast(15).joinToString("\n")
        localNotesPrefs.edit().putString("notes_list", trimmed).apply()
    }

    private fun readLocalNotes(): List<String> {
        val raw = localNotesPrefs.getString("notes_list", "") ?: ""
        return raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private data class WakeStripResult(val wakeOnly: Boolean, val command: String)

    private fun stripWakeWord(raw: String, customWake: String): WakeStripResult {
        val base = customWake.trim().lowercase()
            .removePrefix("hey ").removePrefix("hello ").removePrefix("ok ").trim()
            .ifEmpty { "yadu" }
        val wake = if (base == "yadu") "(?:${Regex.escape(base)}|यदु|यादु)" else Regex.escape(base)
        val trimmed = raw.trim()
        val onlyWakeRegex = Regex("^(?:hey|ok|hi|hello|हे|ओके|हाय|हेलो)?\\s*$wake[.,!?।]*$", RegexOption.IGNORE_CASE)
        if (onlyWakeRegex.matches(trimmed)) {
            return WakeStripResult(wakeOnly = true, command = "")
        }
        val prefixRegex = Regex("^(?:hey|ok|hi|hello|हे|ओके|हाय|हेलो)?\\s*$wake[,:\\-!\\s।]+", RegexOption.IGNORE_CASE)
        val stripped = trimmed.replaceFirst(prefixRegex, "").trim()
        return WakeStripResult(wakeOnly = false, command = stripped.ifEmpty { trimmed })
    }

    companion object {
        private const val TAG = "YaduBrain"

        fun cleanSpeechArtifacts(raw: String): String {
            var text = raw.trim().replace(Regex("\\s+"), " ")
            if (text.isEmpty()) return ""
            text = text.replace(Regex("(?i)\\b([a-z]{3,12})open\\s+\\1([a-z]*)"), "$1$2")
            return text.replace(Regex("\\s+"), " ").trim()
        }

        fun extractYouTubeSearchQuery(raw: String): String {
            var cleaned = raw
                .replace(Regex("(?i)\\b(and|then|than)\\s+play\\s+(?:any\\s+)?(?:one|first|a|the)?\\s*(?:video|song|songs|music)?\\b"), " ")
                .replace(Regex("(?i)^(?:please\\s+)?(?:open|launch|start|kholo)\\s+(?:my\\s+)?(?:youtube|you\\s*tube|yt)\\s*(?:and|&|then|than)?\\s*"), " ")
                .replace(Regex("(?i)\\b(youtube|you\\s*tube|yt|search|karo|dhundo|dikhao|bajao|sunao|chalao|kholo|open|on|in|par|pe|for|and|then|than|please)\\b"), " ")
                .replace(Regex("(?i)^\\s*play\\s+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isBlank()) cleaned = "trending music"
            return cleaned
        }

        fun extractGoogleSearchQuery(raw: String): String {
            val cleaned = raw
                .replace(Regex("(?i)^(?:please\\s+)?(?:open|launch|kholo)\\s+(?:google\\s+)?(?:chrome|google|browser)\\s*(?:and|&|then|than|mein|par)?\\s*"), " ")
                .replace(Regex("(?i)\\b(google|chrome|browser|search|karo|find|look\\s+up|on|in|par|pe|mein|for|and)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned.ifBlank { raw.trim() }
        }
    }
}
