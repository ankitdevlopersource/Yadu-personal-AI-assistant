package com.ankityadav.yadu.intelligence

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.util.Log
import com.ankityadav.yadu.automation.RoutineExecutor
import com.ankityadav.yadu.calling.CallingManager
import com.ankityadav.yadu.calling.ContactMatch
import com.ankityadav.yadu.core.BrainResult
import com.ankityadav.yadu.core.DeveloperIdentity
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.devicecontrol.PhoneControlManager
import com.ankityadav.yadu.online.OnlineAssistantBridge
import com.ankityadav.yadu.whatsapp.WhatsAppController
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

sealed interface PendingFlow {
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
    private val routineExecutor: RoutineExecutor = RoutineExecutor(context, phoneControl)
) {
    private var pendingFlow: PendingFlow? = null
    private val localNotesPrefs = context.getSharedPreferences("yadu_local_notes", Context.MODE_PRIVATE)

    fun recommendModelTier(): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorageGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        return when {
            totalRamGb >= 7.5 && freeStorageGb >= 3.0 -> "gemma-2-2b-q4"
            totalRamGb >= 5.5 && freeStorageGb >= 1.5 -> "llama-3.2-1b-q4"
            totalRamGb >= 3.0 && freeStorageGb >= 0.8 -> "qwen2.5-0.5b-q4"
            else -> "yadu-rule-core"
        }
    }

    fun process(input: String, isOnline: Boolean, settings: YaduSettings): BrainResult {
        val raw = cleanSpeechArtifacts(input)
        Log.d(TAG, "process() input='$raw', isOnline=$isOnline")

        if (raw.isEmpty()) {
            return BrainResult(
                intent = "empty",
                displayText = "Please tap the orb and speak a command, Sir.",
                speechText = "Please tap the orb and speak a command, Sir.",
                actionSuccess = false
            )
        }

        val wakeStripped = stripWakeWord(raw, settings.wakeWord)
        if (wakeStripped.wakeOnly) {
            Log.d(TAG, "Wake word activated")
            return BrainResult(
                intent = "wake_word",
                displayText = "Yes Sir, I'm listening.",
                speechText = "Yes Sir, I'm listening.",
                requiresFollowUpListening = settings.permissions.autoFollowUp
            )
        }

        val effectiveRaw = wakeStripped.command
        val lower = effectiveRaw.lowercase(Locale.ENGLISH)
        val isHindi = settings.languageCode == "hi" ||
            Regex("\\b(kya|kisne|batao|kholo|karo|badhao|kam|bhejo|kitni|chalao|kaise|naam|chutkula|tarikh|samay|baje|mausam|gana|gaana|bajao)\\b")
                .containsMatchIn(lower)
        val perms = settings.permissions

        // 1. Multi-turn pending confirmation / WhatsApp drafting
        when (val flow = pendingFlow) {
            is PendingFlow.CallConfirm -> {
                if (lower.startsWith("yes") || lower.startsWith("haan") || lower == "ok" || lower == "sure") {
                    pendingFlow = null
                    if (!perms.phoneCall) {
                        return permissionDeniedResult("phoneCall", "Phone Call permission is turned off in Settings, Sir.")
                    }
                    val placed = callingManager.placeCallOrOpenDialer(flow.phone)
                    val msg = if (placed) "Calling ${flow.contactName}, Sir." else "Opening dialer for ${flow.contactName}, Sir."
                    return BrainResult("call_execute", msg, msg)
                } else if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")) {
                    pendingFlow = null
                    return BrainResult("cancelled", "Call cancelled, Sir.", "Call cancelled, Sir.")
                } else {
                    pendingFlow = null
                }
            }
            is PendingFlow.WhatsAppAskMessage -> {
                if (lower.contains("cancel") || lower == "no" || lower == "nahi") {
                    pendingFlow = null
                    return BrainResult("cancelled", "WhatsApp message cancelled, Sir.", "WhatsApp message cancelled, Sir.")
                }
                pendingFlow = PendingFlow.WhatsAppConfirmSend(flow.contact, effectiveRaw)
                val msg = "Sir, ${flow.contact.displayName} ko ye message bhejna hai: $effectiveRaw. Kya main ise WhatsApp par bhej doon?"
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
                        return permissionDeniedResult("whatsapp", "WhatsApp permission is turned off in Settings, Sir.")
                    }
                    val opened = whatsAppController.openChatWithPreparedMessage(flow.contact.phoneNumber, flow.message)
                    val msg = if (opened) {
                        "WhatsApp opened with your prepared message for ${flow.contact.displayName}, Sir. Please tap Send in WhatsApp."
                    } else {
                        "Could not open WhatsApp, Sir."
                    }
                    return BrainResult("whatsapp_prepared", msg, msg, actionSuccess = opened)
                } else if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")) {
                    pendingFlow = null
                    return BrainResult("cancelled", "WhatsApp message cancelled, Sir.", "WhatsApp message cancelled, Sir.")
                } else {
                    pendingFlow = null
                }
            }
            null -> Unit
        }

        // 2. Developer Identity (Offline)
        if (lower.contains("who developed") || lower.contains("who created") ||
            lower.contains("who made you") || lower.contains("who built you") ||
            lower.contains("your developer") || lower.contains("tumhe kisne banaya") ||
            lower.contains("kisne banaya") || lower.contains("developer kaun")
        ) {
            val reply = if (isHindi) DeveloperIdentity.REPLY_HINDI else DeveloperIdentity.REPLY_ENGLISH
            return BrainResult("developer_identity", reply, reply)
        }

        // 3. Compound YouTube / Song Play & Search Commands (check BEFORE generic app opener!)
        val hasYouTube = Regex("\\b(youtube|you\\s*tube|yt)\\b").containsMatchIn(lower)
        val hasSearchOrPlay = Regex("\\b(search|dhundo|chalao|play|bajao|sunao|video|song|songs|gaana|gana|music|find|look\\s+up)\\b")
            .containsMatchIn(lower)
        if ((hasYouTube && hasSearchOrPlay) || Regex("^(?:play|bajao|sunao)\\s+(?:a\\s+|any\\s+)?(?:song|music|gaana)\\b").containsMatchIn(lower)) {
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings, Sir.")
            }
            if (!perms.appLaunch) {
                return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings, Sir.")
            }
            if (!isOnline) {
                return BrainResult(
                    intent = "offline",
                    displayText = "Offline Mode active, Sir. Connect to internet to play or search YouTube.",
                    speechText = "Offline Mode active, Sir.",
                    actionSuccess = false
                )
            }
            val ytQuery = extractYouTubeSearchQuery(effectiveRaw)
            val wantsPlay = Regex("\\b(play|bajao|sunao)\\b").containsMatchIn(lower)
            val ok = onlineBridge.searchYouTube(ytQuery, autoPlayHint = wantsPlay)
            val msg = if (ok) {
                if (wantsPlay) "Playing $ytQuery on YouTube, Sir." else "Searching YouTube for $ytQuery, Sir."
            } else {
                "Unable to open YouTube right now, Sir."
            }
            return BrainResult("youtube_search", msg, msg, actionSuccess = ok)
        }

        // 4. Compound Chrome / Google Search Commands
        val isGoogleSearch = Regex("\\bchrome\\b.*\\bsearch\\b|\\bgoogle\\b.*\\b(search|par|pe|kya|who|what|find)\\b|^(?:search|find|look\\s+up|google)\\s+")
            .containsMatchIn(lower)
        if (isGoogleSearch && !hasYouTube) {
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings, Sir.")
            }
            if (!perms.appLaunch) {
                return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings, Sir.")
            }
            if (!isOnline) {
                return BrainResult("offline", "Offline Mode active, Sir. Connect to internet for Google search.", "Offline Mode active, Sir.", actionSuccess = false)
            }
            val googleQuery = extractGoogleSearchQuery(effectiveRaw)
            val ok = onlineBridge.searchWeb(googleQuery)
            val msg = if (ok) "Searching Google for $googleQuery, Sir." else "Unable to open browser for search, Sir."
            return BrainResult("google_search", msg, msg, actionSuccess = ok)
        }

        // 5. Maps Navigation
        if (lower.contains("navigate") || lower.contains("directions") || lower.contains("rasta")) {
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search permission is disabled in Settings, Sir.")
            }
            if (!perms.appLaunch) {
                return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings, Sir.")
            }
            val dest = effectiveRaw
                .replace(Regex("(?i)\\b(open|maps|google maps|and|navigate|to|directions|mein|ka|rasta|batao|show)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (dest.isNotBlank()) {
                if (!isOnline) {
                    return BrainResult("offline", "Offline Mode active, Sir. Connect to internet for navigation.", "Offline Mode active, Sir.", actionSuccess = false)
                }
                val ok = onlineBridge.openMaps(dest)
                val msg = if (ok) "Opening Maps navigation to $dest, Sir." else "Google Maps is unavailable on this device, Sir."
                return BrainResult("maps_nav", msg, msg, actionSuccess = ok)
            }
        }

        // 6. Flashlight / Torch (Offline)
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light") || lower.contains("batti")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("bujhao") || lower.contains("disable")
            val on = !turnOff
            val ok = phoneControl.setFlashlight(on)
            val msg = if (ok) {
                if (isHindi) "Sir, torch ${if (on) "on" else "off"} kar di hai." else "Flashlight turned ${if (on) "on" else "off"}, Sir."
            } else {
                "Flashlight unavailable on this device, Sir."
            }
            return BrainResult("flashlight", msg, msg, actionSuccess = ok)
        }

        // 7. Volume Control (Offline)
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
                    if (isHindi) "Sir, volume ${if (isUp) "badha" else "kam kar"} diya hai ($pct%)."
                    else "Volume ${if (isUp) "increased" else "decreased"} to $pct%, Sir."
                } else {
                    "Unable to adjust volume, Sir."
                }
                return BrainResult("volume", msg, msg, actionSuccess = ok)
            }
        }

        // 8. Battery Status (Offline)
        if (lower.contains("battery")) {
            val pct = phoneControl.getBatteryPercentage()
            val msg = if (pct >= 0) {
                if (isHindi) "Sir, battery $pct percent hai." else "Battery level is $pct percent, Sir."
            } else {
                "Unable to read battery percentage, Sir."
            }
            return BrainResult("battery", msg, msg, actionSuccess = pct >= 0)
        }

        // 9. Routines (Offline)
        if (lower.contains("study mode")) {
            val msg = routineExecutor.runStudyMode()
            return BrainResult("routine_study", msg, msg)
        }
        if (lower.contains("good night") || lower.contains("shubh ratri")) {
            val msg = routineExecutor.runGoodNight()
            return BrainResult("routine_night", msg, msg)
        }

        // 10. Alarm & Timer (Offline)
        if (Regex("\\balarm\\b").containsMatchIn(lower)) {
            if (!perms.notifications) {
                return permissionDeniedResult("notifications", "Timers & Alerts permission is turned off in Settings, Sir.")
            }
            val parsedAlarm = parseAlarmTime(lower)
            val ok = phoneControl.setAlarm(parsedAlarm.first, parsedAlarm.second, "YADU Alarm")
            val formattedTime = String.format(Locale.ENGLISH, "%02d:%02d", parsedAlarm.first, parsedAlarm.second)
            val msg = if (ok) {
                "Setting alarm for $formattedTime, Sir."
            } else {
                "No clock app found to set alarm, Sir."
            }
            return BrainResult("alarm", msg, msg, actionSuccess = ok)
        }

        if (lower.contains("timer")) {
            if (!perms.notifications) {
                return permissionDeniedResult("notifications", "Timers & Alerts permission is turned off in Settings, Sir.")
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
            val msg = if (ok) "Timer started for $totalSecs seconds, Sir." else "No clock app found to start timer, Sir."
            return BrainResult("timer", msg, msg, actionSuccess = ok)
        }

        // 11. Local Notes (Offline)
        if (Regex("(?:save|take|write|create|add|likho)\\s+(?:a\\s+)?note\\b").containsMatchIn(lower)) {
            val noteBody = effectiveRaw.replace(Regex("(?i)^.*?(?:save|take|write|create|add|likho)\\s+(?:a\\s+)?note[:\\s-]*"), "").trim()
            if (noteBody.isNotBlank()) {
                saveLocalNote(noteBody)
                val msg = "Note saved locally, Sir: $noteBody"
                return BrainResult("save_note", msg, msg)
            }
        }
        if (Regex("\\b(read|show|list|mere)\\b.*\\bnotes?\\b").containsMatchIn(lower)) {
            val notes = readLocalNotes()
            val msg = if (notes.isEmpty()) {
                "You have no saved notes right now, Sir."
            } else {
                "Your latest notes, Sir: ${notes.takeLast(3).reversed().joinToString(". ")}"
            }
            return BrainResult("read_notes", msg, msg)
        }

        // 12. WhatsApp Voice Workflow
        if (lower.contains("whatsapp") || lower.contains("whats app") || lower.contains("watsapp")) {
            if (!perms.whatsapp) {
                return permissionDeniedResult("whatsapp", "WhatsApp permission is disabled in Settings, Sir.")
            }
            if (!whatsAppController.isWhatsAppInstalled()) {
                return BrainResult("whatsapp_missing", "WhatsApp is not installed on this device, Sir.", "WhatsApp is not installed, Sir.", actionSuccess = false)
            }
            val wantsDirectOpen = (lower.contains("kholo") || lower.contains("open") || lower.contains("chalao") || lower == "whatsapp") &&
                !lower.contains("message") && !lower.contains("bhejo") && !lower.contains("chat")
            if (wantsDirectOpen) {
                if (!perms.appLaunch) {
                    return permissionDeniedResult("appLaunch", "App Launch permission is disabled in Settings, Sir.")
                }
                val ok = whatsAppController.openWhatsApp()
                val msg = if (ok) "Opening WhatsApp, Sir." else "Unable to open WhatsApp, Sir."
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
            if (!perms.contacts) {
                return permissionDeniedResult("contacts", "Contacts permission is disabled in Settings, Sir.")
            }
            if (!callingManager.hasContactsPermission()) {
                return BrainResult("perm", "Please grant Android Contacts permission in Settings, Sir.", "Please grant Contacts permission, Sir.", actionSuccess = false)
            }
            val cleaned = lower
                .replace(Regex("\\b(whats\\s*app|whatsapp|watsapp|message|bhejo|send|ko|to|karo|please)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val matches = callingManager.searchContacts(cleaned)
            if (matches.isEmpty()) {
                return BrainResult("wa_no_contact", "Contact not found in your address book, Sir.", "Contact not found, Sir.", actionSuccess = false)
            }
            pendingFlow = PendingFlow.WhatsAppAskMessage(matches.first())
            val msg = "Sir, ${matches.first().displayName} ko kya message bhejna hai?"
            return BrainResult("wa_ask_msg", msg, msg, requiresFollowUpListening = perms.autoFollowUp)
        }

        // 13. Calling Voice Workflow
        if (Regex("\\b(call|dial|dialer)\\b").containsMatchIn(lower) || lower.contains("phone lagao")) {
            if (lower.contains("dialer")) {
                if (!perms.appLaunch) {
                    return permissionDeniedResult("appLaunch", "App Launch permission is disabled in Settings, Sir.")
                }
                val ok = phoneControl.openInstalledApp("dialer")
                val msg = if (ok) "Opening Dialer, Sir." else "Unable to open Dialer, Sir."
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
            if (!perms.phoneCall) {
                return permissionDeniedResult("phoneCall", "Phone Calling permission is disabled in Settings, Sir.")
            }
            val digitsOnly = Regex("\\b(\\+?\\d[\\d\\s-]{7,14}\\d)\\b").find(effectiveRaw)?.value
                ?.replace(Regex("[\\s-]"), "")
            if (!digitsOnly.isNullOrBlank()) {
                if (!callingManager.isSimReady()) {
                    return BrainResult("no_sim", "No active SIM card detected, Sir.", "No active SIM card detected, Sir.", actionSuccess = false)
                }
                pendingFlow = PendingFlow.CallConfirm(digitsOnly, digitsOnly)
                val msg = "Sir, kya main $digitsOnly par call kar doon?"
                return BrainResult("call_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = perms.autoFollowUp)
            }
            if (!perms.contacts) {
                return permissionDeniedResult("contacts", "Contacts permission is disabled in Settings, Sir.")
            }
            if (!callingManager.isSimReady()) {
                return BrainResult("no_sim", "No active SIM card detected, Sir.", "No active SIM card detected, Sir.", actionSuccess = false)
            }
            if (!callingManager.hasContactsPermission()) {
                return BrainResult("perm", "Contacts permission required, Sir. Open Settings to grant Contacts access.", "Contacts permission required, Sir.", actionSuccess = false)
            }
            val cleaned = lower
                .replace(Regex("\\b(call|karo|lagao|ko|phone|please|to|my)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val matches = callingManager.searchContacts(cleaned)
            if (matches.isEmpty()) {
                return BrainResult("no_contact", "Contact '$cleaned' not found, Sir.", "Contact not found, Sir.", actionSuccess = false)
            }
            val contact = matches.first()
            pendingFlow = PendingFlow.CallConfirm(contact.displayName, contact.phoneNumber)
            val msg = "Sir, kya main ${contact.displayName} ko call kar doon?"
            return BrainResult("call_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = perms.autoFollowUp)
        }

        // 14. Installed Apps & System Settings (Offline + Web Fallback)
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
                    return permissionDeniedResult("appLaunch", "App & Website Launch permission is disabled in Settings, Sir.")
                }
                val ok = phoneControl.openInstalledApp(canonical)
                val label = canonical.split(" ").joinToString(" ") { w ->
                    w.replaceFirstChar { it.uppercase() }
                }
                val msg = if (ok) {
                    if (isHindi) "$label khol raha hoon, Sir." else "Opening $label, Sir."
                } else {
                    "$label is unavailable on this device, Sir."
                }
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
        }

        // 15. Offline Math & Unit Conversions
        evaluateQuickMath(lower)?.let { answer ->
            val msg = "The answer is $answer, Sir."
            return BrainResult("calculator", msg, msg)
        }
        evaluateUnitConversion(lower)?.let { converted ->
            val msg = "$converted, Sir."
            return BrainResult("unit_conversion", msg, msg)
        }

        // 16. Date, Time & Greetings
        if (Regex("\\b(date|tarikh|tareekh|today)\\b").containsMatchIn(lower) && !lower.contains("update")) {
            val dateStr = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Sir, aaj $dateStr hai." else "Today is $dateStr, Sir."
            return BrainResult("date", reply, reply)
        }
        if (Regex("\\b(time|samay|baje)\\b").containsMatchIn(lower) && !lower.contains("timer")) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Sir, abhi $timeStr ho rahe hain." else "It is $timeStr, Sir."
            return BrainResult("time", reply, reply)
        }

        if (Regex("^(hi|hello|hey|namaste|good morning|good afternoon|good evening|siri|yadu)\\b").containsMatchIn(lower)) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val greeting = when {
                lower.contains("morning") || hour in 5..11 -> "Good morning, Sir! How can I help you?"
                lower.contains("afternoon") || hour in 12..16 -> "Good afternoon, Sir! Ready for your command."
                lower.contains("evening") || hour in 17..22 -> "Good evening, Sir! What would you like me to do?"
                isHindi -> "Namaste Sir! Main ${settings.assistantName} hoon. Bataiye kya karna hai?"
                else -> "At your service, Sir. How can I help you?"
            }
            return BrainResult("greeting", greeting, greeting, requiresFollowUpListening = perms.autoFollowUp)
        }

        if (Regex("(how are you|kaise ho|kya haal|what can you do)").containsMatchIn(lower)) {
            val reply = if (lower.contains("what can you do")) {
                "I can launch apps, search and play YouTube, call contacts, prepare WhatsApp messages, toggle flashlight and volume, set alarms or timers, check weather, calculate math, and answer offline—all without any cloud AI API, Sir."
            } else {
                "Main bilkul theek hoon Sir! Aap bataiye, main aapki kya madad kar sakta hoon?"
            }
            return BrainResult("smalltalk", reply, reply)
        }

        if (Regex("\\b(thank you|thanks|shukriya|dhanyavaad)\\b").containsMatchIn(lower)) {
            val reply = if (isHindi) "Aapka swagat hai, Sir!" else "You're welcome, Sir."
            return BrainResult("thanks", reply, reply)
        }

        if (Regex("\\b(joke|funny|chutkula)\\b").containsMatchIn(lower)) {
            val joke = if (isHindi) {
                "Sir, ek coffee aur ek offline AI mein kya common hai? Dono bina internet ke bhi dimaag tezz chalate hain!"
            } else {
                "Why do programmers prefer dark mode? Because light attracts bugs, Sir."
            }
            return BrainResult("joke", joke, joke)
        }

        // 17. Live Public Weather (Free Open-Meteo API, Zero AI Key)
        if (lower.contains("weather") || lower.contains("mausam") || lower.contains("temperature")) {
            if (!perms.onlineAccess) {
                return permissionDeniedResult("onlineAccess", "Online Search & Weather permission is disabled in Settings, Sir.")
            }
            if (!isOnline) {
                return BrainResult("offline", "Offline Mode active, Sir. Connect to internet for weather updates.", "Offline Mode active, Sir.", actionSuccess = false)
            }
            val cityMatch = Regex("(?:in|of|at|ka|ki|for)\\s+([a-zA-Z\\s]{2,24})", RegexOption.IGNORE_CASE).find(effectiveRaw)
            val city = cityMatch?.groupValues?.get(1)?.trim() ?: "Nawada"
            val report = onlineBridge.fetchWeather(city)
            if (report != null) {
                val msg = if (isHindi) {
                    "Sir, ${report.city} mein abhi temperature ${report.temperatureC}°C aur humidity ${report.humidity}% hai."
                } else {
                    "Currently in ${report.city}, it is ${report.temperatureC} degrees Celsius with ${report.humidity}% humidity, Sir."
                }
                return BrainResult("weather", msg, msg)
            }
            val ok = onlineBridge.searchWeb("weather in $city")
            val msg = if (ok) "Opening weather results for $city, Sir." else "Unable to check weather right now, Sir."
            return BrainResult("weather", msg, msg, actionSuccess = ok)
        }

        val fallback = if (isHindi) {
            "Sir, '${effectiveRaw}' samajh nahi aaya. Try karein: 'Open YouTube and search Arijit Singh song', 'Torch on', ya 'Battery batao'."
        } else {
            "I didn't quite catch '$effectiveRaw', Sir. Try 'Open YouTube and search Arijit Singh song', 'Set a 5 minute timer', or 'What's the weather?'"
        }
        Log.w(TAG, "Unmatched command='$effectiveRaw'")
        return BrainResult("unrecognized", fallback, fallback, actionSuccess = false)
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

    private fun evaluateQuickMath(lower: String): String? {
        val pct = Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*of\\s*(\\d+(?:\\.\\d+)?)").find(lower)
        if (pct != null) {
            val a = pct.groupValues[1].toDoubleOrNull() ?: return null
            val b = pct.groupValues[2].toDoubleOrNull() ?: return null
            val v = (a / 100.0) * b
            return if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.ENGLISH, "%.2f", v)
        }
        val bin = Regex("(\\d+(?:\\.\\d+)?)\\s*([+\\-*/x×])\\s*(\\d+(?:\\.\\d+)?)").find(lower) ?: return null
        val a = bin.groupValues[1].toDoubleOrNull() ?: return null
        val op = bin.groupValues[2]
        val b = bin.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*", "x", "×" -> a * b
            "/" -> if (b == 0.0) return null else a / b
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.ENGLISH, "%.2f", res)
    }

    private fun evaluateUnitConversion(lower: String): String? {
        val kmToMi = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:km|kilometers?)\\s*(?:to|in)\\s*(?:miles?|mi)").find(lower)
        if (kmToMi != null) {
            val km = kmToMi.groupValues[1].toDoubleOrNull() ?: return null
            val mi = (km * 0.621371 * 100.0).roundToInt() / 100.0
            return "$km km equals $mi miles"
        }
        val miToKm = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:miles?|mi)\\s*(?:to|in)\\s*(?:km|kilometers?)").find(lower)
        if (miToKm != null) {
            val mi = miToKm.groupValues[1].toDoubleOrNull() ?: return null
            val km = (mi * 1.60934 * 100.0).roundToInt() / 100.0
            return "$mi miles equals $km km"
        }
        val cToF = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:c|celsius)\\s*(?:to|in)\\s*(?:f|fahrenheit)").find(lower)
        if (cToF != null) {
            val c = cToF.groupValues[1].toDoubleOrNull() ?: return null
            val f = ((c * 9.0 / 5.0 + 32.0) * 10.0).roundToInt() / 10.0
            return "$c°C equals $f°F"
        }
        return null
    }

    private data class WakeStripResult(val wakeOnly: Boolean, val command: String)

    private fun stripWakeWord(raw: String, customWake: String): WakeStripResult {
        val wake = Regex.escape(customWake.trim().lowercase().ifEmpty { "yadu" })
        val trimmed = raw.trim()
        val onlyWakeRegex = Regex("^(?:hey|ok|hi|hello)?\\s*$wake[.,!?]*$", RegexOption.IGNORE_CASE)
        if (onlyWakeRegex.matches(trimmed)) {
            return WakeStripResult(wakeOnly = true, command = "")
        }
        val prefixRegex = Regex("^(?:hey|ok|hi|hello)?\\s*$wake[,:\\-!\\s]+", RegexOption.IGNORE_CASE)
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
