package com.ankityadav.yadu.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ankityadav.yadu.core.ActionExecutionResult
import com.ankityadav.yadu.core.ScreenElement
import com.ankityadav.yadu.core.ScreenSnapshot
import com.ankityadav.yadu.core.UiBounds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Yadu AccessibilityService for reading UI node hierarchies and performing real semantic UI actions
 * and touch gestures. Never collects passwords/OTP/banking content and supports instant emergency stop.
 */
class YaduAccessibilityService : AccessibilityService() {

    @Volatile
    private var activePackage: String = ""

    @Volatile
    private var activeClassName: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _serviceConnectedFlow.value = true
        Log.i(TAG, "YaduAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()?.trim().orEmpty()
        if (pkg.isNotEmpty()) {
            activePackage = pkg
        }
        val cls = event.className?.toString()?.trim().orEmpty()
        if (cls.isNotEmpty() && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            activeClassName = cls
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "YaduAccessibilityService interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        _serviceConnectedFlow.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _serviceConnectedFlow.value = false
        super.onDestroy()
    }

    fun captureScreenSnapshot(): ScreenSnapshot {
        val (widthPx, heightPx) = getDisplayDimensions()
        val rawNodes = mutableListOf<Pair<AccessibilityNodeInfo, ScreenElement>>()
        var rootPkg = activePackage
        var rootUnavailable = false

        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        }

        if (root == null) {
            rootUnavailable = true
        } else {
            val rPkg = root.packageName?.toString()?.trim().orEmpty()
            if (rPkg.isNotEmpty()) rootPkg = rPkg
            traverseNode(root, depth = 0, out = rawNodes, maxElements = MAX_TRAVERSED_NODES)
        }

        // Also inspect additional interactive windows if root had sparse nodes
        if (rawNodes.size < 15) {
            runCatching {
                val winList = windows
                winList?.forEach { win ->
                    val wRoot = win.root
                    if (wRoot != null && wRoot != root) {
                        traverseNode(wRoot, depth = 0, out = rawNodes, maxElements = MAX_TRAVERSED_NODES)
                    }
                }
            }
        }

        val extracted = rawNodes.map { it.second }
        val isSecureHeuristic = (rootUnavailable && activePackage.isNotBlank() &&
            activePackage != packageName)
        val (isSensitive, reason) = AutomationSafetyGuard.evaluateScreenSensitivity(
            packageName = rootPkg,
            elements = extracted,
            isSecureWindow = isSecureHeuristic
        )
        val safeElements = if (isSensitive) emptyList() else AutomationSafetyGuard.sanitizeElements(extracted)

        val snapshot = ScreenSnapshot(
            timestampMs = System.currentTimeMillis(),
            packageName = rootPkg,
            activityOrWindowTitle = activeClassName,
            windowCount = runCatching { windows?.size ?: if (root != null) 1 else 0 }.getOrDefault(1),
            isSecureScreen = isSecureHeuristic,
            isSensitiveAppOrField = isSensitive,
            sensitivityReason = reason,
            elements = safeElements,
            hasAccessibilityAccess = true,
            hasScreenCaptureConsent = ScreenCaptureConsentStore.hasConsent(),
            screenWidthPx = widthPx,
            screenHeightPx = heightPx
        )
        return snapshot.copy(
            visibleTextSummary = ScreenNodeResolver.summarizeSnapshot(snapshot)
        )
    }

    fun performClickOnElement(element: ScreenElement): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val node = findMatchingLiveNode(element)
        if (node != null) {
            var current: AccessibilityNodeInfo? = node
            var hops = 0
            while (current != null && hops < 5) {
                if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return ActionExecutionResult(true, "ACCESSIBILITY_ACTION_CLICK", "Clicked '${element.primaryLabel()}'.")
                }
                current = current.parent
                hops++
            }
        }
        return ActionExecutionResult(false, "ACCESSIBILITY_ACTION_CLICK", "Node '${element.primaryLabel()}' not clickable directly.")
    }

    fun performLongClickOnElement(element: ScreenElement): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val node = findMatchingLiveNode(element)
        if (node != null) {
            var current: AccessibilityNodeInfo? = node
            var hops = 0
            while (current != null && hops < 5) {
                if (current.isLongClickable && current.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
                    return ActionExecutionResult(true, "ACCESSIBILITY_LONG_CLICK", "Long-clicked '${element.primaryLabel()}'.")
                }
                current = current.parent
                hops++
            }
        }
        return ActionExecutionResult(false, "ACCESSIBILITY_LONG_CLICK", "Node '${element.primaryLabel()}' not long-clickable.")
    }

    fun performSetTextOnElement(element: ScreenElement, text: String): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val node = findMatchingLiveNode(element)
            ?: return ActionExecutionResult(false, "ACCESSIBILITY_SET_TEXT", "Input node no longer visible.")

        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) {
            ActionExecutionResult(true, "ACCESSIBILITY_SET_TEXT", "Typed text into '${element.viewId.ifBlank { "input field" }}'.")
        } else {
            ActionExecutionResult(false, "ACCESSIBILITY_SET_TEXT", "Failed to set text on target field.")
        }
    }

    fun performImeSubmit(element: ScreenElement?): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val node = element?.let { findMatchingLiveNode(it) } ?: findFocusedEditableNode()
        if (node != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val imeOk = node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            if (imeOk) {
                return ActionExecutionResult(true, "ACCESSIBILITY_IME_ENTER", "Submitted via keyboard IME action.")
            }
        }
        return ActionExecutionResult(false, "ACCESSIBILITY_IME_ENTER", "IME Enter action unavailable.")
    }

    fun performScroll(forward: Boolean): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val root = rootInActiveWindow
            ?: return ActionExecutionResult(false, "ACCESSIBILITY_SCROLL", "Active window unavailable.")
        val scrollable = findFirstScrollableNode(root)
        if (scrollable != null) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (scrollable.performAction(action)) {
                return ActionExecutionResult(true, "ACCESSIBILITY_SCROLL", if (forward) "Scrolled forward." else "Scrolled backward.")
            }
        }
        return ActionExecutionResult(false, "ACCESSIBILITY_SCROLL", "No scrollable container responded to semantic scroll.")
    }

    fun performGlobalBack(): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
        return ActionExecutionResult(ok, "GLOBAL_ACTION_BACK", if (ok) "Navigated back." else "Global back action failed.")
    }

    fun performGlobalHome(): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, "ACCESSIBILITY", "Automation stopped by user.")
        }
        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
        return ActionExecutionResult(ok, "GLOBAL_ACTION_HOME", if (ok) "Returned to Home screen." else "Global home action failed.")
    }

    suspend fun dispatchTap(x: Float, y: Float): ActionExecutionResult {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        return dispatchPathGesture(path, durationMs = 70L, label = "GESTURE_TAP")
    }

    suspend fun dispatchDoubleTap(x: Float, y: Float): ActionExecutionResult {
        val first = dispatchTap(x, y)
        if (!first.succeeded) return first
        kotlinx.coroutines.delay(95L)
        return dispatchPathGesture(
            Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) },
            durationMs = 70L,
            label = "GESTURE_DOUBLE_TAP"
        )
    }

    suspend fun dispatchLongPress(x: Float, y: Float): ActionExecutionResult {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        return dispatchPathGesture(path, durationMs = 680L, label = "GESTURE_LONG_PRESS")
    }

    suspend fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 320L
    ): ActionExecutionResult {
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(1f), startY.coerceAtLeast(1f))
            lineTo(endX.coerceAtLeast(1f), endY.coerceAtLeast(1f))
        }
        return dispatchPathGesture(path, durationMs = durationMs.coerceIn(120L, 1200L), label = "GESTURE_SWIPE")
    }

    private suspend fun dispatchPathGesture(path: Path, durationMs: Long, label: String): ActionExecutionResult {
        if (emergencyStopped.get()) {
            return ActionExecutionResult(false, label, "Automation stopped by user.")
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val deferred = CompletableDeferred<Boolean>()
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    deferred.complete(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    deferred.complete(false)
                }
            },
            null
        )
        if (!dispatched) {
            return ActionExecutionResult(false, label, "System rejected gesture dispatch.")
        }
        val completed = withTimeoutOrNull(durationMs + 1500L) { deferred.await() } ?: false
        return ActionExecutionResult(completed, label, if (completed) "Gesture completed." else "Gesture cancelled or timed out.")
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        out: MutableList<Pair<AccessibilityNodeInfo, ScreenElement>>,
        maxElements: Int
    ) {
        if (depth > MAX_TREE_DEPTH || out.size >= maxElements) return
        if (node.isVisibleToUser) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val vid = node.viewIdResourceName?.trim().orEmpty()
            val isInteresting = text.isNotEmpty() || desc.isNotEmpty() || node.isClickable ||
                node.isEditable || node.isScrollable || node.isCheckable || vid.isNotEmpty()
            if (isInteresting) {
                val id = "n-${out.size}"
                out.add(
                    node to ScreenElement(
                        id = id,
                        text = if (node.isPassword && text.isNotEmpty()) "[REDACTED]" else text,
                        contentDescription = if (node.isPassword && desc.isNotEmpty()) "[REDACTED]" else desc,
                        viewId = vid,
                        className = node.className?.toString().orEmpty(),
                        bounds = UiBounds(rect.left, rect.top, rect.right, rect.bottom),
                        clickable = node.isClickable,
                        longClickable = node.isLongClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        checkable = node.isCheckable,
                        checked = node.isChecked,
                        focused = node.isFocused,
                        enabled = node.isEnabled,
                        isPassword = node.isPassword,
                        source = "ACCESSIBILITY"
                    )
                )
            }
        }
        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= maxElements) break
            val child = node.getChild(i) ?: continue
            traverseNode(child, depth + 1, out, maxElements)
        }
    }

    private fun findMatchingLiveNode(target: ScreenElement): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var bestFallback: AccessibilityNodeInfo? = null
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_TRAVERSED_NODES) {
            val cur = queue.removeFirst()
            visited++
            val rect = Rect()
            cur.getBoundsInScreen(rect)
            val vid = cur.viewIdResourceName.orEmpty()
            val txt = cur.text?.toString().orEmpty()
            val desc = cur.contentDescription?.toString().orEmpty()

            val sameBounds = rect.left == target.bounds.left &&
                rect.top == target.bounds.top &&
                rect.right == target.bounds.right &&
                rect.bottom == target.bounds.bottom
            if (sameBounds && (vid == target.viewId || txt == target.text || desc == target.contentDescription)) {
                return cur
            }
            if (target.viewId.isNotBlank() && vid == target.viewId && cur.isVisibleToUser) {
                bestFallback = cur
            } else if (target.text.isNotBlank() && txt.equals(target.text, ignoreCase = true) && cur.isVisibleToUser) {
                if (bestFallback == null) bestFallback = cur
            } else if (target.contentDescription.isNotBlank() && desc.equals(target.contentDescription, ignoreCase = true) && cur.isVisibleToUser) {
                if (bestFallback == null) bestFallback = cur
            }
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return bestFallback
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        val focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focus != null && focus.isEditable) return focus
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur.isEditable && cur.isVisibleToUser) return cur
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return null
    }

    private fun findFirstScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur.isScrollable && cur.isVisibleToUser) return cur
            for (i in 0 until cur.childCount) {
                cur.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return null
    }

    fun getDisplayDimensions(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            return bounds.width().coerceAtLeast(720) to bounds.height().coerceAtLeast(1280)
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.getRealMetrics(metrics)
        return metrics.widthPixels.coerceAtLeast(720) to metrics.heightPixels.coerceAtLeast(1280)
    }

    companion object {
        private const val TAG = "YaduA11yService"
        private const val MAX_TRAVERSED_NODES = 260
        private const val MAX_TREE_DEPTH = 24

        @Volatile
        var instance: YaduAccessibilityService? = null
            private set

        private val _serviceConnectedFlow = MutableStateFlow(false)
        val serviceConnectedFlow: StateFlow<Boolean> = _serviceConnectedFlow.asStateFlow()

        val emergencyStopped = AtomicBoolean(false)

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            return try {
                val enabled = Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0
                ) == 1
                if (!enabled) return false
                val expected = ComponentName(context, YaduAccessibilityService::class.java).flattenToString()
                val services = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val splitter = TextUtils.SimpleStringSplitter(':')
                splitter.setString(services)
                while (splitter.hasNext()) {
                    if (splitter.next().equals(expected, ignoreCase = true)) {
                        return true
                    }
                }
                false
            } catch (_: Exception) {
                false
            }
        }
    }
}
