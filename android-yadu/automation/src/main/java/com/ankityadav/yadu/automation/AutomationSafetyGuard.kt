package com.ankityadav.yadu.automation

import com.ankityadav.yadu.core.AutomationActionType
import com.ankityadav.yadu.core.AutomationStep
import com.ankityadav.yadu.core.ScreenElement
import com.ankityadav.yadu.core.ScreenSnapshot

/**
 * Enforces strict privacy, anti-capture, and irreversible-action boundaries.
 * Pure Kotlin so it runs identically on Android runtime and JVM unit tests.
 */
object AutomationSafetyGuard {

    private val sensitivePackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM
        "in.amazon.mShop.android.shopping",       // Amazon Pay checkout flows covered below too
        "com.sbi.lotusintouch",                   // SBI YONO
        "com.sbi.SBIFreedomPlus",
        "com.snapwork.hdfc",                      // HDFC Bank
        "com.csam.icici.bank.imobile",            // iMobile Pay
        "com.axis.mobile",                        // Axis Mobile
        "com.msf.kbank.mobile",                   // Kotak Bank
        "com.dreamplug.androidapp",               // CRED
        "com.bitwarden.mobile",                   // Password managers
        "com.x8bit.bitwarden",
        "com.lastpass.lpandroid",
        "com.onepassword.android",
        "keepass2android.keepass2android"
    )

    private val sensitivePackageHints = listOf(
        "bank", "upi", "pay", "wallet", "vault", "keepass", "authenticator", "password"
    )

    private val sensitiveTextRegex = Regex(
        "(?i)\\b(otp|one[\\s-]*time[\\s-]*password|mpin|upi\\s*pin|atm\\s*pin|cvv|card\\s*number|expiry\\s*date|netbanking|net\\s*banking|enter\\s*password|confirm\\s*password|captcha|verify\\s*you\\s*are\\s*human|pay\\s*now|proceed\\s*to\\s*pay|biometric|fingerprint\\s*to\\s*pay)\\b"
    )

    private val irreversibleTextRegex = Regex(
        "(?i)\\b(send|bhejo|pay|transfer|delete|remove|uninstall|checkout|place\\s*order|confirm\\s*payment|submit\\s*payment|confirm\\s*send)\\b"
    )

    fun isSensitivePackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        if (pkg in sensitivePackages) return true
        // Do not accidentally block Chrome/YouTube/Settings/WhatsApp/Instagram
        val allowedNonFinancialPackages = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.google.android.youtube",
            "com.android.settings",
            "com.instagram.android",
            "com.google.android.gm"
        )
        if (pkg in allowedNonFinancialPackages) return false
        return sensitivePackageHints.any { hint ->
            pkg.contains(".$hint") || pkg.contains("${hint}.")
        }
    }

    fun evaluateScreenSensitivity(
        packageName: String,
        elements: List<ScreenElement>,
        isSecureWindow: Boolean
    ): Pair<Boolean, String> {
        if (isSecureWindow) {
            return true to "Protected FLAG_SECURE window detected."
        }
        if (isSensitivePackage(packageName)) {
            return true to "Protected financial or credential app ($packageName)."
        }
        val hasPasswordField = elements.any { it.isPassword || it.viewId.contains("password", ignoreCase = true) || it.viewId.contains("otp", ignoreCase = true) }
        if (hasPasswordField) {
            return true to "Password or OTP input field is active on screen."
        }
        val combinedText = elements.joinToString(" ") {
            "${it.text} ${it.contentDescription}"
        }
        val match = sensitiveTextRegex.find(combinedText)
        if (match != null) {
            return true to "Sensitive credential, OTP, payment, or CAPTCHA content (${match.value}) detected."
        }
        return false to ""
    }

    fun sanitizeElements(elements: List<ScreenElement>): List<ScreenElement> {
        return elements.map { el ->
            val sensitiveLabel = el.isPassword ||
                el.viewId.contains("password", ignoreCase = true) ||
                el.viewId.contains("pin", ignoreCase = true) ||
                el.viewId.contains("otp", ignoreCase = true)
            if (sensitiveLabel) {
                el.copy(
                    text = if (el.text.isNotBlank()) "[REDACTED]" else "",
                    contentDescription = if (el.contentDescription.isNotBlank()) "[REDACTED]" else "",
                    isPassword = true
                )
            } else {
                el
            }
        }
    }

    fun isIrreversibleStep(step: AutomationStep): Boolean {
        if (step.isIrreversible || step.requiresUserConfirmation) return true
        if (step.action == AutomationActionType.TAP_NODE && irreversibleTextRegex.containsMatchIn(step.targetText)) {
            return true
        }
        return false
    }

    fun canSafelyAutomate(snapshot: ScreenSnapshot, step: AutomationStep): Pair<Boolean, String> {
        if (snapshot.isSecureScreen || snapshot.isSensitiveAppOrField) {
            val reason = snapshot.sensitivityReason.ifBlank {
                "Protected or sensitive screen detected."
            }
            return false to "$reason Yadu never captures or automates banking, payment, OTP, password, or CAPTCHA screens."
        }
        if (step.action == AutomationActionType.TYPE_TEXT &&
            sensitiveTextRegex.containsMatchIn(step.targetText)
        ) {
            return false to "Refusing automated credential/OTP input for your safety."
        }
        return true to ""
    }
}
