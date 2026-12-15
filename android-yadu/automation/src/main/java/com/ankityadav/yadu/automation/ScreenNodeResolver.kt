package com.ankityadav.yadu.automation

import com.ankityadav.yadu.core.OcrTextBlock
import com.ankityadav.yadu.core.ScreenElement
import com.ankityadav.yadu.core.ScreenSnapshot
import com.ankityadav.yadu.core.UiBounds
import java.util.Locale

/**
 * Pure Kotlin semantic matcher for Accessibility nodes + OCR fallback blocks.
 * Always prioritizes Accessibility semantic properties (viewId, text, contentDescription, clickable/editable)
 * before resorting to OCR bounding boxes.
 */
object ScreenNodeResolver {

    fun findBestClickableOrTextTarget(
        snapshot: ScreenSnapshot,
        targetText: String,
        targetViewId: String = ""
    ): ScreenElement? {
        val cleanTarget = targetText.trim()
        val cleanViewId = targetViewId.trim()
        val nodes = snapshot.elements.filter { !it.isPassword && it.enabled }

        if (cleanViewId.isNotBlank()) {
            nodes.firstOrNull {
                it.viewId.equals(cleanViewId, ignoreCase = true) ||
                    it.viewId.endsWith(":id/$cleanViewId", ignoreCase = true) ||
                    it.viewId.contains(cleanViewId, ignoreCase = true)
            }?.let { return it }
        }

        if (cleanTarget.isBlank()) return null

        // 1. Exact clickable label or contentDescription match
        nodes.firstOrNull {
            it.clickable && (
                it.text.equals(cleanTarget, ignoreCase = true) ||
                    it.contentDescription.equals(cleanTarget, ignoreCase = true)
                )
        }?.let { return it }

        // 2. Exact label match (even if clickable parent handles click)
        nodes.firstOrNull {
            it.text.equals(cleanTarget, ignoreCase = true) ||
                it.contentDescription.equals(cleanTarget, ignoreCase = true)
        }?.let { return it }

        // 3. Contains / fuzzy token score
        val targetTokens = tokenize(cleanTarget)
        val scored = nodes.mapNotNull { el ->
            val label = el.primaryLabel()
            if (label.isBlank() || label == "[REDACTED]") return@mapNotNull null
            val lowerLabel = label.lowercase(Locale.ENGLISH)
            val lowerTarget = cleanTarget.lowercase(Locale.ENGLISH)
            var score = 0.0
            if (lowerLabel.contains(lowerTarget)) score += 3.0
            if (lowerTarget.contains(lowerLabel) && lowerLabel.length >= 3) score += 2.0
            val labelTokens = tokenize(label)
            val overlap = targetTokens.count { t -> labelTokens.any { l -> l.contains(t) || t.contains(l) } }
            score += overlap * 1.2
            if (el.clickable) score += 0.6
            if (el.bounds.isValid) score += 0.2
            if (score >= 1.2) el to score else null
        }.maxByOrNull { it.second }

        return scored?.first
    }

    fun findSearchInputOrButton(snapshot: ScreenSnapshot): ScreenElement? {
        val nodes = snapshot.elements.filter { !it.isPassword && it.enabled }
        // First look for already-editable search box
        nodes.firstOrNull { el ->
            el.editable && (
                el.viewId.contains("search", ignoreCase = true) ||
                    el.viewId.contains("url_bar", ignoreCase = true) ||
                    el.viewId.contains("omnibox", ignoreCase = true) ||
                    el.text.contains("search", ignoreCase = true) ||
                    el.contentDescription.contains("search", ignoreCase = true)
                )
        }?.let { return it }

        // Look for clickable search icon / bar (e.g., YouTube or WhatsApp magnifying glass)
        nodes.firstOrNull { el ->
            (el.clickable || el.focused) && (
                el.viewId.contains("search", ignoreCase = true) ||
                    el.viewId.contains("url_bar", ignoreCase = true) ||
                    el.viewId.contains("omnibox", ignoreCase = true) ||
                    el.contentDescription.equals("Search", ignoreCase = true) ||
                    el.contentDescription.contains("search", ignoreCase = true) ||
                    el.text.contains("Search", ignoreCase = true) ||
                    el.text.contains("Ask Meta AI or Search", ignoreCase = true) ||
                    el.text.contains("Search or type", ignoreCase = true)
                )
        }?.let { return it }

        return findEditableInput(snapshot)
    }

    fun findEditableInput(snapshot: ScreenSnapshot, hint: String = ""): ScreenElement? {
        val editables = snapshot.elements.filter { it.editable && !it.isPassword && it.enabled }
        if (editables.isEmpty()) return null
        if (hint.isNotBlank()) {
            editables.firstOrNull {
                it.text.contains(hint, ignoreCase = true) ||
                    it.contentDescription.contains(hint, ignoreCase = true) ||
                    it.viewId.contains(hint, ignoreCase = true)
            }?.let { return it }
        }
        return editables.firstOrNull { it.focused } ?: editables.lastOrNull()
    }

    fun findSendButton(snapshot: ScreenSnapshot): ScreenElement? {
        val nodes = snapshot.elements.filter { !it.isPassword && it.enabled }
        return nodes.firstOrNull { el ->
            (el.clickable || el.viewId.contains("send", ignoreCase = true)) && (
                el.viewId.endsWith("send") ||
                    el.viewId.contains("send_button", ignoreCase = true) ||
                    el.contentDescription.equals("Send", ignoreCase = true) ||
                    el.text.equals("Send", ignoreCase = true)
                )
        }
    }

    fun findToggleSwitch(snapshot: ScreenSnapshot, targetLabel: String): ScreenElement? {
        val nodes = snapshot.elements.filter { !it.isPassword && it.enabled }
        // Direct checkable node whose label/viewId matches
        nodes.firstOrNull { el ->
            el.checkable && (
                el.text.contains(targetLabel, ignoreCase = true) ||
                    el.contentDescription.contains(targetLabel, ignoreCase = true) ||
                    el.viewId.contains(targetLabel.replace("-", "").replace(" ", ""), ignoreCase = true)
                )
        }?.let { return it }

        // Android Settings often places label TextView next to a Switch/CheckBox in the same row Y band
        val labelNode = nodes.firstOrNull { el ->
            el.text.contains(targetLabel, ignoreCase = true) ||
                el.contentDescription.contains(targetLabel, ignoreCase = true)
        }
        val checkables = nodes.filter { it.checkable || it.className.contains("Switch", ignoreCase = true) }
        if (labelNode != null && checkables.isNotEmpty()) {
            val rowAligned = checkables.minByOrNull { sw ->
                kotlin.math.abs(sw.bounds.centerY - labelNode.bounds.centerY)
            }
            if (rowAligned != null && kotlin.math.abs(rowAligned.bounds.centerY - labelNode.bounds.centerY) < 220f) {
                return rowAligned
            }
        }
        return checkables.firstOrNull()
    }

    /**
     * Detects matching contact candidates on screen (e.g., WhatsApp search results).
     * Returns multiple items so the agent can ask for disambiguation rather than picking blindly.
     */
    fun findMatchingContactRows(snapshot: ScreenSnapshot, query: String): List<ScreenElement> {
        val clean = query.trim().lowercase(Locale.ENGLISH)
        if (clean.isEmpty()) return emptyList()
        return snapshot.elements
            .filter { el ->
                !el.isPassword &&
                    !el.editable &&
                    el.enabled &&
                    el.primaryLabel().isNotBlank() &&
                    !el.viewId.contains("search", ignoreCase = true) &&
                    el.primaryLabel().lowercase(Locale.ENGLISH).contains(clean)
            }
            .distinctBy { it.primaryLabel().lowercase(Locale.ENGLISH) }
    }

    fun findOcrTarget(snapshot: ScreenSnapshot, targetText: String): OcrTextBlock? {
        val clean = targetText.trim().lowercase(Locale.ENGLISH)
        if (clean.isEmpty()) return null
        return snapshot.ocrBlocks.firstOrNull {
            it.text.trim().equals(clean, ignoreCase = true) && it.bounds.isValid
        } ?: snapshot.ocrBlocks.firstOrNull {
            it.text.trim().lowercase(Locale.ENGLISH).contains(clean) && it.bounds.isValid
        }
    }

    fun computeDefaultSwipeCoordinates(
        direction: String,
        widthPx: Int,
        heightPx: Int
    ): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        val w = widthPx.coerceAtLeast(720).toFloat()
        val h = heightPx.coerceAtLeast(1280).toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        return when (direction.lowercase(Locale.ENGLISH)) {
            "up" -> (cx to h * 0.72f) to (cx to h * 0.28f)
            "down" -> (cx to h * 0.28f) to (cx to h * 0.72f)
            "left" -> (w * 0.82f to cy) to (w * 0.18f to cy)
            "right" -> (w * 0.18f to cy) to (w * 0.82f to cy)
            else -> (cx to h * 0.72f) to (cx to h * 0.28f)
        }
    }

    fun summarizeSnapshot(snapshot: ScreenSnapshot, preferHindi: Boolean = false): String {
        if (snapshot.isSecureScreen || snapshot.isSensitiveAppOrField) {
            return if (preferHindi) {
                "Screen par sensitive ya protected content hai, isliye security ke liye Yadu ise read nahi karega."
            } else {
                "This screen contains sensitive or protected content, so I will not read or capture it for your privacy."
            }
        }
        val labels = snapshot.allVisibleLabels()
            .filter { it.length in 2..140 }
            .distinct()
            .take(10)
        val appLabel = friendlyPackageLabel(snapshot.packageName)
        if (labels.isEmpty()) {
            return if (preferHindi) {
                "Abhi $appLabel khula hai, lekin screen par koi readable text nahi mila."
            } else {
                "$appLabel is currently open, but no readable text elements were detected on screen."
            }
        }
        val joined = labels.joinToString("; ")
        return if (preferHindi) {
            "Abhi $appLabel khula hai. Screen par yeh dikh raha hai: $joined."
        } else {
            "$appLabel is currently open. Visible on screen: $joined."
        }
    }

    fun friendlyPackageLabel(packageName: String): String {
        return when (packageName.lowercase(Locale.ENGLISH)) {
            "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
            "com.google.android.youtube" -> "YouTube"
            "com.android.chrome", "com.chrome.beta" -> "Chrome"
            "com.android.settings" -> "Settings"
            "com.instagram.android" -> "Instagram"
            "com.google.android.gm" -> "Gmail"
            "com.ankityadav.yadu", "com.ankityadav.yadu.debug" -> "Yadu"
            "" -> "the current app"
            else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun findBestScrollableBounds(snapshot: ScreenSnapshot): UiBounds? {
        return snapshot.elements.firstOrNull { it.scrollable && it.bounds.isValid }?.bounds
    }

    private fun tokenize(input: String): List<String> {
        return input.lowercase(Locale.ENGLISH)
            .split(Regex("[^a-z0-9\\u0900-\\u097F]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
    }
}
