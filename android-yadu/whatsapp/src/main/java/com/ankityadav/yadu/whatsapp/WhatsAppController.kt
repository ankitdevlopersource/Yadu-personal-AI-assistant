package com.ankityadav.yadu.whatsapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

/**
 * Supported WhatsApp voice integration.
 * Verifies WhatsApp installation, opens WhatsApp or specific contact chat with
 * prepared message text, and never claims silent background delivery.
 */
class WhatsAppController(private val context: Context) {

    fun isWhatsAppInstalled(): Boolean {
        return getInstalledPackage() != null
    }

    private fun getInstalledPackage(): String? {
        val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
        return packages.firstOrNull { pkg ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openWhatsApp(): Boolean {
        val pkg = getInstalledPackage() ?: return false
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return true
    }

    fun openChatWithPreparedMessage(rawPhone: String, message: String? = null): Boolean {
        val pkg = getInstalledPackage() ?: return false
        val digits = rawPhone.filter { it.isDigit() }
        val normalized = if (digits.length == 10) "91$digits" else digits
        val url = buildString {
            append("https://api.whatsapp.com/send?phone=$normalized")
            if (!message.isNullOrBlank()) {
                append("&text=${Uri.encode(message)}")
            }
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
