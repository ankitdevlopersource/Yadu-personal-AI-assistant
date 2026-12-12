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
import java.util.Date
import java.util.Locale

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
        val raw = input.trim()
        Log.d(TAG, "process() input='$raw', isOnline=$isOnline")

        if (raw.isEmpty()) {
            return BrainResult("empty", "Please say or type a command, Sir.", "Please say or type a command, Sir.", actionSuccess = false)
        }

        val wakeStripped = stripWakeWord(raw, settings.wakeWord)
        if (wakeStripped.wakeOnly) {
            Log.d(TAG, "Wake word activated")
            return BrainResult(
                intent = "wake_word",
                displayText = "Yes Sir, I'm listening.",
                speechText = "Yes Sir, I'm listening.",
                requiresFollowUpListening = true
            )
        }

        val effectiveRaw = wakeStripped.command
        val lower = effectiveRaw.lowercase()
        val isHindi = settings.languageCode == "hi" ||
            lower.contains("kya") || lower.contains("kisne") ||
            lower.contains("batao") || lower.contains("kholo") ||
            lower.contains("karo") || lower.contains("badhao") ||
            lower.contains("kam") || lower.contains("bhejo") ||
            lower.contains("kitni") || lower.contains("chalao")

        // 1. Multi-turn pending confirmation / WhatsApp drafting
        when (val flow = pendingFlow) {
            is PendingFlow.CallConfirm -> {
                if (lower.startsWith("yes") || lower.startsWith("haan") || lower == "ok") {
                    pendingFlow = null
                    val placed = callingManager.placeCallOrOpenDialer(flow.phone)
                    val msg = if (placed) "Calling ${flow.contactName}." else "Opening dialer for ${flow.contactName}, Sir."
                    Log.d(TAG, "CallConfirm executed: placed=$placed")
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
                return BrainResult("whatsapp_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = true)
            }
            is PendingFlow.WhatsAppConfirmSend -> {
                if (lower.startsWith("yes") || lower.startsWith("haan") || lower.contains("send") || lower == "ok") {
                    pendingFlow = null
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
            lower.contains("your developer") || lower.contains("tumhe kisne banaya") ||
            lower.contains("kisne banaya") || lower.contains("developer kaun")
        ) {
            val reply = if (isHindi) DeveloperIdentity.REPLY_HINDI else DeveloperIdentity.REPLY_ENGLISH
            return BrainResult("developer_identity", reply, reply)
        }

        // 3. Flashlight / Torch (Offline)
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("flash light") || lower.contains("batti")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("bujhao") || lower.contains("disable")
            val on = !turnOff
            val ok = phoneControl.setFlashlight(on)
            val msg = if (ok) {
                if (isHindi) "Sir, torch ${if (on) "on" else "off"} kar di hai." else "Flashlight ${if (on) "on" else "off"}, Sir."
            } else {
                "Flashlight unavailable on this device, Sir."
            }
            Log.d(TAG, "Action=flashlight($on) result=$ok")
            return BrainResult("flashlight", msg, msg, actionSuccess = ok)
        }

        // 4. Volume Control (Offline)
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
                Log.d(TAG, "Action=volume(up=$isUp) level=$level pct=$pct")
                return BrainResult("volume", msg, msg, actionSuccess = ok)
            }
        }

        // 5. Battery Status (Offline)
        if (lower.contains("battery")) {
            val pct = phoneControl.getBatteryPercentage()
            val msg = if (pct >= 0) {
                if (isHindi) "Sir, battery $pct percent hai." else "Battery level is $pct percent, Sir."
            } else {
                "Unable to read battery percentage, Sir."
            }
            Log.d(TAG, "Action=battery pct=$pct")
            return BrainResult("battery", msg, msg, actionSuccess = pct >= 0)
        }

        // 6. Routines (Offline)
        if (lower.contains("study mode")) {
            val msg = routineExecutor.runStudyMode()
            return BrainResult("routine_study", msg, msg)
        }
        if (lower.contains("good night")) {
            val msg = routineExecutor.runGoodNight()
            return BrainResult("routine_night", msg, msg)
        }

        // 7. Timer (Offline)
        if (lower.contains("timer")) {
            val mins = Regex("(\\d+)\\s*(min|minute|minutes|minat)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val secs = Regex("(\\d+)\\s*(sec|second|seconds)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val totalSecs = when {
                mins != null -> mins * 60
                secs != null -> secs
                else -> 60
            }
            val ok = phoneControl.startTimer(totalSecs, "YADU Timer")
            val msg = if (ok) "Timer set for $totalSecs seconds, Sir." else "No clock app found to start timer, Sir."
            return BrainResult("timer", msg, msg, actionSuccess = ok)
        }

        // 8. Online Search: YouTube search / Google search / Maps navigation
        if ((lower.contains("search") || lower.contains("dhundo") || lower.contains("chalao") || lower.contains("play")) && lower.contains("youtube")) {
            val query = effectiveRaw
                .replace(Regex("(?i)\\b(youtube|par|pe|on|in|search|karo|play|chalao|dhundo)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (query.isNotBlank()) {
                if (!isOnline) {
                    return BrainResult("offline", "Offline Mode active, Sir. Connect to internet to search YouTube.", "Offline Mode active, Sir.", actionSuccess = false)
                }
                val ok = onlineBridge.searchYouTube(query)
                val msg = if (ok) "Searching YouTube for $query, Sir." else "Unable to open YouTube search, Sir."
                return BrainResult("youtube_search", msg, msg, actionSuccess = ok)
            }
        }

        if (lower.contains("google") && (lower.contains("search") || lower.contains("kya") || lower.contains("who") || lower.contains("what"))) {
            val query = effectiveRaw
                .replace(Regex("(?i)\\b(google|search|karo|on|par)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (!isOnline) {
                return BrainResult("offline", "Offline Mode active, Sir. Connect to internet for Google search.", "Offline Mode active, Sir.", actionSuccess = false)
            }
            val finalQuery = query.ifBlank { effectiveRaw }
            val ok = onlineBridge.searchWeb(finalQuery)
            val msg = if (ok) "Searching Google for $finalQuery, Sir." else "Unable to open browser for search, Sir."
            return BrainResult("google_search", msg, msg, actionSuccess = ok)
        }

        if (lower.contains("navigate") || lower.contains("directions") || lower.contains("rasta")) {
            val dest = effectiveRaw
                .replace(Regex("(?i)\\b(navigate|to|directions|maps|mein|ka|rasta|batao)\\b"), " ")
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

        // 9. WhatsApp Voice Workflow
        if (lower.contains("whatsapp") || lower.contains("whats app")) {
            if (!whatsAppController.isWhatsAppInstalled()) {
                return BrainResult("whatsapp_missing", "WhatsApp is not installed on this device, Sir.", "WhatsApp is not installed, Sir.", actionSuccess = false)
            }
            val wantsDirectOpen = (lower.contains("kholo") || lower.contains("open") || lower.contains("chalao") || lower == "whatsapp") &&
                !lower.contains("message") && !lower.contains("bhejo") && !lower.contains("chat")
            if (wantsDirectOpen) {
                Log.d(TAG, "Command parsed -> intent=OPEN_APP target=whatsapp")
                val ok = whatsAppController.openWhatsApp()
                val msg = if (ok) "Opening WhatsApp, Sir." else "Unable to open WhatsApp, Sir."
                Log.d(TAG, "Action=OPEN_APP(whatsapp) result=$ok")
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
            if (!callingManager.hasContactsPermission()) {
                return BrainResult("perm", "Please grant Contacts permission in Settings, Sir.", "Please grant Contacts permission, Sir.", actionSuccess = false)
            }
            val cleaned = lower
                .replace(Regex("\\b(whats\\s*app|whatsapp|message|bhejo|send|ko|to|karo|please)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val matches = callingManager.searchContacts(cleaned)
            if (matches.isEmpty()) {
                return BrainResult("wa_no_contact", "Contact not found in your address book, Sir.", "Contact not found, Sir.", actionSuccess = false)
            }
            pendingFlow = PendingFlow.WhatsAppAskMessage(matches.first())
            return BrainResult(
                intent = "wa_ask_msg",
                displayText = "Sir, ${matches.first().displayName} ko kya message bhejna hai?",
                speechText = "Sir, ${matches.first().displayName} ko kya message bhejna hai?",
                requiresFollowUpListening = true
            )
        }

        // 10. Calling Voice Workflow
        if (lower.contains("call") || lower.contains("phone lagao") || lower.contains("dial")) {
            if (lower.contains("dialer")) {
                val ok = phoneControl.openInstalledApp("dialer")
                val msg = if (ok) "Opening Dialer, Sir." else "Unable to open Dialer, Sir."
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
            val digitsOnly = Regex("\\b(\\+?\\d[\\d\\s-]{7,14}\\d)\\b").find(effectiveRaw)?.value
                ?.replace(Regex("[\\s-]"), "")
            if (!digitsOnly.isNullOrBlank()) {
                if (!callingManager.isSimReady()) {
                    return BrainResult("no_sim", "No active SIM card detected, Sir.", "No active SIM card detected, Sir.", actionSuccess = false)
                }
                pendingFlow = PendingFlow.CallConfirm(digitsOnly, digitsOnly)
                val msg = "Sir, kya main $digitsOnly par call kar doon?"
                return BrainResult("call_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = true)
            }
            if (!callingManager.isSimReady()) {
                return BrainResult("no_sim", "No active SIM card detected, Sir.", "No active SIM card detected, Sir.", actionSuccess = false)
            }
            if (!callingManager.hasContactsPermission()) {
                return BrainResult("perm", "Contacts permission required, Sir. Open Settings to grant Contacts access.", "Contacts permission required, Sir.", actionSuccess = false)
            }
            val cleaned = lower
                .replace(Regex("\\b(call|karo|lagao|ko|phone|please|to)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val matches = callingManager.searchContacts(cleaned)
            if (matches.isEmpty()) {
                return BrainResult("no_contact", "Contact '$cleaned' not found, Sir.", "Contact not found, Sir.", actionSuccess = false)
            }
            val contact = matches.first()
            pendingFlow = PendingFlow.CallConfirm(contact.displayName, contact.phoneNumber)
            val msg = "Sir, kya main ${contact.displayName} ko call kar doon?"
            return BrainResult("call_confirm", msg, msg, requiresConfirmation = true, requiresFollowUpListening = true)
        }

        // 11. Installed Apps & System Settings (Offline + Web Fallback for YouTube/Google)
        val appAliases = listOf(
            "youtube" to listOf("youtube", "you tube", "yt"),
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
            "music" to listOf("music"),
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
                Log.d(TAG, "Command parsed -> intent=OPEN_APP target=$canonical")
                val ok = phoneControl.openInstalledApp(canonical)
                val label = canonical.replaceFirstChar { it.uppercase() }
                val msg = if (ok) {
                    if (isHindi) "$label khol raha hoon, Sir." else "Opening $label, Sir."
                } else {
                    "$label is not installed or unavailable on this device, Sir."
                }
                Log.d(TAG, "Action=OPEN_APP($canonical) result=$ok")
                return BrainResult("OPEN_APP", msg, msg, actionSuccess = ok)
            }
        }

        // 12. Date & Time (Offline)
        if (lower.contains("date") || lower.contains("tarikh")) {
            val dateStr = SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Sir, aaj $dateStr hai." else "Today is $dateStr, Sir."
            return BrainResult("date", reply, reply)
        }
        if (lower.contains("time") || lower.contains("samay") || lower.contains("baje")) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Sir, abhi $timeStr ho rahe hain." else "It is $timeStr, Sir."
            return BrainResult("time", reply, reply)
        }

        // 13. Weather / Online fallback check
        if ((lower.contains("weather") || lower.contains("mausam")) && !isOnline) {
            return BrainResult("offline", "Offline Mode active, Sir. Connect to internet for weather updates.", "Offline Mode active, Sir.", actionSuccess = false)
        } else if (lower.contains("weather") || lower.contains("mausam")) {
            val ok = onlineBridge.searchWeb(effectiveRaw)
            val msg = if (ok) "Opening weather results for you, Sir." else "Unable to open browser for weather, Sir."
            return BrainResult("weather", msg, msg, actionSuccess = ok)
        }

        val fallback = if (isHindi) {
            "Sir, '${effectiveRaw}' samajh nahi aaya. Try karein: 'YouTube kholo', 'Torch on karo', 'Volume badhao', ya 'Battery batao'."
        } else {
            "I didn't recognize '$effectiveRaw', Sir. Try 'Open YouTube', 'Torch on', 'Volume up', or 'Battery percentage'."
        }
        Log.w(TAG, "Unmatched command='$effectiveRaw'")
        return BrainResult("unrecognized", fallback, fallback, actionSuccess = false)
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
    }
}
