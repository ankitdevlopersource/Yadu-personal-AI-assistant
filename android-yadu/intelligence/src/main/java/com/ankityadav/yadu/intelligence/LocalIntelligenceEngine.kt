package com.ankityadav.yadu.intelligence

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.ankityadav.yadu.calling.CallingManager
import com.ankityadav.yadu.calling.ContactMatch
import com.ankityadav.yadu.core.BrainResult
import com.ankityadav.yadu.core.DeveloperIdentity
import com.ankityadav.yadu.core.YaduSettings
import com.ankityadav.yadu.devicecontrol.PhoneControlManager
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
    private val whatsAppController: WhatsAppController = WhatsAppController(context)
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
        val lower = raw.lowercase()
        val isHindi = lower.contains("kya") || lower.contains("kisne") ||
            lower.contains("batao") || lower.contains("kholo") || lower.contains("karo")

        // Handle multi-turn pending confirmation / WhatsApp drafting
        when (val flow = pendingFlow) {
            is PendingFlow.CallConfirm -> {
                if (lower.startsWith("yes") || lower.startsWith("haan")) {
                    pendingFlow = null
                    callingManager.placeCallOrOpenDialer(flow.phone)
                    val msg = "Calling ${flow.contactName}."
                    return BrainResult("call_execute", msg, msg)
                } else if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")) {
                    pendingFlow = null
                    return BrainResult("cancelled", "Call cancelled, Sir.", "Call cancelled, Sir.")
                }
            }
            is PendingFlow.WhatsAppAskMessage -> {
                pendingFlow = PendingFlow.WhatsAppConfirmSend(flow.contact, raw)
                val msg = "Sir, ${flow.contact.displayName} ko ye message bhejna hai: $raw. Kya main ise WhatsApp par bhej doon?"
                return BrainResult("whatsapp_confirm", msg, msg, requiresConfirmation = true)
            }
            is PendingFlow.WhatsAppConfirmSend -> {
                if (lower.startsWith("yes") || lower.startsWith("haan") || lower.contains("send")) {
                    pendingFlow = null
                    val opened = whatsAppController.openChatWithPreparedMessage(flow.contact.phoneNumber, flow.message)
                    val msg = if (opened) {
                        "WhatsApp opened with your prepared message for ${flow.contact.displayName}, Sir. Please tap Send in WhatsApp."
                    } else {
                        "Could not open WhatsApp, Sir."
                    }
                    return BrainResult("whatsapp_prepared", msg, msg)
                } else if (lower.startsWith("no") || lower.startsWith("nahi") || lower.contains("cancel") || lower.contains("ruko")) {
                    pendingFlow = null
                    return BrainResult("cancelled", "WhatsApp message cancelled, Sir.", "WhatsApp message cancelled, Sir.")
                }
            }
            null -> Unit
        }

        // Wake word
        val wake = settings.wakeWord.lowercase().ifEmpty { "yadu" }
        if (lower == wake || lower == "hey $wake") {
            return BrainResult("wake_word", "Yes Sir, I'm listening.", "Yes Sir, I'm listening.")
        }

        // Developer Identity
        if (lower.contains("who developed") || lower.contains("who created") || lower.contains("tumhe kisne banaya")) {
            val reply = if (isHindi) DeveloperIdentity.REPLY_HINDI else DeveloperIdentity.REPLY_ENGLISH
            return BrainResult("developer_identity", reply, reply)
        }

        // Flashlight
        if (lower.contains("flashlight")) {
            val on = !lower.contains("off") && !lower.contains("band")
            val ok = phoneControl.setFlashlight(on)
            val msg = if (ok) "Flashlight ${if (on) "on" else "off"}, Sir." else "Flashlight unavailable on this device, Sir."
            return BrainResult("flashlight", msg, msg)
        }

        // WhatsApp voice workflow
        if (lower.contains("whatsapp")) {
            if (!whatsAppController.isWhatsAppInstalled()) {
                return BrainResult("whatsapp_missing", "WhatsApp is not installed, Sir.", "WhatsApp is not installed, Sir.")
            }
            if (lower.contains("kholo") || lower.contains("open") || lower.contains("chalao")) {
                if (!lower.contains("message") && !lower.contains("chat")) {
                    val ok = whatsAppController.openWhatsApp()
                    val msg = if (ok) "Opening WhatsApp, Sir." else "Unable to open WhatsApp, Sir."
                    return BrainResult("whatsapp_open", msg, msg)
                }
            }
            if (!callingManager.hasContactsPermission()) {
                return BrainResult("perm", "Please grant Contacts permission in Settings, Sir.", "Please grant Contacts permission, Sir.")
            }
            val cleaned = lower.replace("whatsapp", "").replace("message", "").replace("bhejo", "").replace("ko", "").trim()
            val matches = callingManager.searchContacts(cleaned)
            if (matches.isEmpty()) {
                return BrainResult("wa_no_contact", "Contact not found, Sir.", "Contact not found, Sir.")
            }
            pendingFlow = PendingFlow.WhatsAppAskMessage(matches.first())
            return BrainResult("wa_ask_msg", "Sir, kya message bhejna hai?", "Sir, kya message bhejna hai?")
        }

        // Calling voice workflow
        if (lower.contains("call") || lower.contains("phone lagao")) {
            if (!callingManager.isSimReady()) {
                return BrainResult("no_sim", "No active SIM card detected, Sir.", "No active SIM card detected, Sir.")
            }
            if (!callingManager.hasContactsPermission()) {
                return BrainResult("perm", "Contacts permission required, Sir.", "Contacts permission required, Sir.")
            }
            val cleaned = lower.replace("call", "").replace("karo", "").replace("ko", "").replace("phone", "").trim()
            val matches = callingManager.searchContacts(cleaned)
            if (matches.isEmpty()) {
                return BrainResult("no_contact", "Contact not found, Sir.", "Contact not found, Sir.")
            }
            val contact = matches.first()
            pendingFlow = PendingFlow.CallConfirm(contact.displayName, contact.phoneNumber)
            val msg = "Sir, kya main ${contact.displayName} ko call kar doon?"
            return BrainResult("call_confirm", msg, msg, requiresConfirmation = true)
        }

        // Installed apps
        listOf("youtube", "instagram", "facebook", "chrome", "maps", "camera", "gallery", "calculator", "settings").forEach { app ->
            if (lower.contains(app)) {
                val ok = phoneControl.openInstalledApp(app)
                val msg = if (ok) "Opening $app, Sir." else "$app is not installed on this device, Sir."
                return BrainResult("open_app", msg, msg)
            }
        }

        // Date
        if (lower.contains("date")) {
            val dateStr = SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH).format(Date())
            val reply = if (isHindi) "Sir, aaj $dateStr hai." else "Today is $dateStr, Sir."
            return BrainResult("date", reply, reply)
        }

        // Online check
        if ((lower.contains("weather") || lower.contains("google")) && !isOnline) {
            return BrainResult("offline", "Offline Mode active, Sir. Connect to internet for online searches.", "Offline Mode active, Sir.")
        }

        val fallback = "Command processed locally, Sir."
        return BrainResult("local_fallback", fallback, fallback)
    }
}
