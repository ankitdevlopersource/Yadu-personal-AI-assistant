package com.ankityadav.yadu.automation

import android.content.Context
import com.ankityadav.yadu.core.ScreenElement
import com.ankityadav.yadu.core.ScreenOperatorObserver
import com.ankityadav.yadu.core.ScreenSnapshot

/**
 * Phase 1 unified Screen Intelligence Engine.
 * Reads Accessibility Node Tree first and augments with local ML Kit OCR when Accessibility text is sparse
 * and user-approved MediaProjection consent is active.
 */
class ScreenIntelligenceEngine(
    private val context: Context,
    private val captureManager: ScreenCaptureManager = ScreenCaptureManager(context)
) : ScreenOperatorObserver {

    override fun hasAccessibilityAccess(): Boolean = YaduAccessibilityService.isEnabled(context)

    override fun hasScreenCaptureConsent(): Boolean = captureManager.hasConsent()

    fun isAccessibilityServiceConnected(): Boolean = YaduAccessibilityService.instance != null

    override suspend fun observeScreen(includeOcrFallback: Boolean): ScreenSnapshot {
        val service = YaduAccessibilityService.instance
        if (service == null) {
            return ScreenSnapshot(
                hasAccessibilityAccess = hasAccessibilityAccess(),
                hasScreenCaptureConsent = hasScreenCaptureConsent()
            )
        }

        val base = service.captureScreenSnapshot()
        if (base.isSecureScreen || base.isSensitiveAppOrField) {
            return base
        }

        val readableNodeCount = base.elements.count { it.primaryLabel().isNotBlank() }
        val shouldRunOcr = includeOcrFallback &&
            captureManager.hasActiveCaptureSession() &&
            readableNodeCount < 5

        if (!shouldRunOcr) {
            return base
        }

        val ocrBlocks = captureManager.extractTextBlocksLocally(
            targetWidthPx = base.screenWidthPx,
            targetHeightPx = base.screenHeightPx,
            isSensitiveScreen = false
        )
        if (ocrBlocks.isEmpty()) return base

        val ocrAsElements = ocrBlocks.mapIndexed { idx, block ->
            ScreenElement(
                id = "ocr-$idx",
                text = block.text,
                bounds = block.bounds,
                clickable = true,
                enabled = true,
                source = "OCR"
            )
        }
        val merged = base.copy(
            ocrBlocks = ocrBlocks,
            elements = base.elements + ocrAsElements
        )
        return merged.copy(visibleTextSummary = ScreenNodeResolver.summarizeSnapshot(merged))
    }
}
