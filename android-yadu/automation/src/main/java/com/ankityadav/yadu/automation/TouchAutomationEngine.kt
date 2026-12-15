package com.ankityadav.yadu.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.ankityadav.yadu.core.ActionExecutionResult
import com.ankityadav.yadu.core.ScreenElement
import com.ankityadav.yadu.core.ScreenOperatorPerformer
import com.ankityadav.yadu.devicecontrol.PhoneControlManager

/**
 * Phase 2 Touch Automation & Action Executor.
 * Prioritizes Accessibility semantic actions (performAction) over coordinate gestures,
 * falling back to GestureDescription strokes only when semantic clicks are unsupported.
 */
class TouchAutomationEngine(
    private val context: Context,
    private val phoneControl: PhoneControlManager = PhoneControlManager(context)
) : ScreenOperatorPerformer {

    override fun openApp(appKeyOrPackage: String): Boolean {
        val clean = appKeyOrPackage.trim()
        if (clean.isEmpty()) return false
        if (clean.contains('.')) {
            return phoneControl.openApp(clean)
        }
        return phoneControl.openInstalledApp(clean)
    }

    override fun openUrl(url: String, targetPackage: String): Boolean {
        val safeUrl = if (url.startsWith("http://") || url.startsWith("https://")) {
            url
        } else {
            "https://$url"
        }
        if (targetPackage.isNotBlank() && phoneControl.isPackageInstalled(targetPackage)) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                setPackage(targetPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
            if (ok) return true
        }
        return phoneControl.openWebUrl(safeUrl)
    }

    override fun openSettingsPanel(panelKey: String): Boolean {
        val key = panelKey.trim().lowercase()
        val intent = when (key) {
            "wifi", "wi-fi", "wifi settings" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
            }
            "internet", "mobile data" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                } else {
                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                }
            }
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "volume", "sound" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_VOLUME)
                } else {
                    Intent(Settings.ACTION_SOUND_SETTINGS)
                }
            }
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse { err ->
            Log.w(TAG, "openSettingsPanel($panelKey) panel failed (${err.message}); falling back to Wi-Fi settings")
            if (key.contains("wifi") || key.contains("wi-fi")) {
                phoneControl.openInstalledApp("wifi settings")
            } else {
                phoneControl.openInstalledApp("settings")
            }
        }
    }

    override suspend fun clickElement(element: ScreenElement): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        if (isEmergencyStopped()) {
            return ActionExecutionResult(false, "STOPPED", "Automation stopped by user.")
        }

        if (element.source == "ACCESSIBILITY") {
            val semantic = service.performClickOnElement(element)
            if (semantic.succeeded) return semantic
        }

        if (element.bounds.isValid) {
            return service.dispatchTap(element.bounds.centerX, element.bounds.centerY)
        }
        return ActionExecutionResult(false, "TAP", "Element '${element.primaryLabel()}' has no clickable target or valid bounds.")
    }

    override suspend fun longClickElement(element: ScreenElement): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        if (isEmergencyStopped()) {
            return ActionExecutionResult(false, "STOPPED", "Automation stopped by user.")
        }

        if (element.source == "ACCESSIBILITY") {
            val semantic = service.performLongClickOnElement(element)
            if (semantic.succeeded) return semantic
        }

        if (element.bounds.isValid) {
            return service.dispatchLongPress(element.bounds.centerX, element.bounds.centerY)
        }
        return ActionExecutionResult(false, "LONG_PRESS", "Element '${element.primaryLabel()}' has no valid bounds.")
    }

    override suspend fun setText(element: ScreenElement, text: String): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        if (isEmergencyStopped()) {
            return ActionExecutionResult(false, "STOPPED", "Automation stopped by user.")
        }
        return service.performSetTextOnElement(element, text)
    }

    override suspend fun submitSearch(element: ScreenElement?): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        if (isEmergencyStopped()) {
            return ActionExecutionResult(false, "STOPPED", "Automation stopped by user.")
        }
        val imeRes = service.performImeSubmit(element)
        if (imeRes.succeeded) return imeRes

        // Fallback: check if current window exposes a clickable Search/Go button
        val snapshot = service.captureScreenSnapshot()
        val searchBtn = snapshot.elements.firstOrNull { el ->
            el.clickable && !el.editable && (
                el.text.equals("Search", ignoreCase = true) ||
                    el.contentDescription.equals("Search", ignoreCase = true) ||
                    el.viewId.contains("search_button", ignoreCase = true) ||
                    el.viewId.contains("search_go_btn", ignoreCase = true)
                )
        }
        if (searchBtn != null) {
            return clickElement(searchBtn)
        }
        return imeRes
    }

    override suspend fun scroll(forward: Boolean): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        if (isEmergencyStopped()) {
            return ActionExecutionResult(false, "STOPPED", "Automation stopped by user.")
        }
        val semantic = service.performScroll(forward)
        if (semantic.succeeded) return semantic

        val (w, h) = service.getDisplayDimensions()
        val (startCoord, endCoord) = ScreenNodeResolver.computeDefaultSwipeCoordinates(
            direction = if (forward) "up" else "down",
            widthPx = w,
            heightPx = h
        )
        return service.dispatchSwipe(startCoord.first, startCoord.second, endCoord.first, endCoord.second)
    }

    override suspend fun tapCoordinate(x: Float, y: Float): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        return service.dispatchTap(x, y)
    }

    override suspend fun doubleTapCoordinate(x: Float, y: Float): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        return service.dispatchDoubleTap(x, y)
    }

    override suspend fun longPressCoordinate(x: Float, y: Float): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        return service.dispatchLongPress(x, y)
    }

    override suspend fun swipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        return service.dispatchSwipe(startX, startY, endX, endY, durationMs)
    }

    override suspend fun goBack(): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        return service.performGlobalBack()
    }

    override suspend fun goHome(): ActionExecutionResult {
        val service = YaduAccessibilityService.instance
            ?: return ActionExecutionResult(false, "ACCESSIBILITY", "Accessibility Service is not active.")
        return service.performGlobalHome()
    }

    override fun isEmergencyStopped(): Boolean = YaduAccessibilityService.emergencyStopped.get()

    override fun resetEmergencyStop() {
        YaduAccessibilityService.emergencyStopped.set(false)
    }

    override fun requestEmergencyStop() {
        YaduAccessibilityService.emergencyStopped.set(true)
    }

    companion object {
        private const val TAG = "YaduTouchEngine"
    }
}
