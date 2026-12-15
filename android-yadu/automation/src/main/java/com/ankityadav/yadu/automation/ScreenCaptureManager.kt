package com.ankityadav.yadu.automation

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.ankityadav.yadu.core.OcrTextBlock
import com.ankityadav.yadu.core.UiBounds
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * Coordinates user-approved MediaProjection capture and strictly offline ML Kit Text Recognition
 * (Latin + Devanagari). Never retains bitmaps or writes images to external storage.
 */
class ScreenCaptureManager(private val context: Context) {

    private val latinRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    fun hasActiveCaptureSession(): Boolean =
        ScreenCaptureConsentStore.hasConsent() && ScreenCaptureForegroundService.instance != null

    fun hasConsent(): Boolean = ScreenCaptureConsentStore.hasConsent()

    fun startCaptureService() {
        if (!ScreenCaptureConsentStore.hasConsent()) return
        val intent = Intent(context, ScreenCaptureForegroundService::class.java)
        runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure { Log.e(TAG, "Unable to start ScreenCaptureForegroundService: ${it.message}") }
    }

    fun stopAndRevokeCapture() {
        ScreenCaptureConsentStore.clear()
        val intent = Intent(context, ScreenCaptureForegroundService::class.java).apply {
            action = ScreenCaptureForegroundService.ACTION_STOP
        }
        runCatching { context.stopService(intent) }
    }

    suspend fun extractTextBlocksLocally(
        targetWidthPx: Int,
        targetHeightPx: Int,
        isSensitiveScreen: Boolean
    ): List<OcrTextBlock> {
        if (isSensitiveScreen) {
            Log.w(TAG, "OCR skipped on sensitive/secure screen")
            return emptyList()
        }
        val svc = ScreenCaptureForegroundService.instance ?: return emptyList()
        val bitmap = svc.captureSingleFrameBitmap() ?: return emptyList()
        val scaleX = targetWidthPx.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
        val scaleY = targetHeightPx.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()

        return try {
            val input = InputImage.fromBitmap(bitmap, 0)
            val latinResult = runCatching { latinRecognizer.process(input).await() }.getOrNull()
            val blocks = mutableListOf<OcrTextBlock>()

            latinResult?.textBlocks?.forEach { block ->
                val text = block.text.trim()
                val rect = block.boundingBox
                if (text.isNotEmpty() && rect != null) {
                    blocks.add(
                        OcrTextBlock(
                            text = text,
                            bounds = UiBounds(
                                left = (rect.left * scaleX).toInt(),
                                top = (rect.top * scaleY).toInt(),
                                right = (rect.right * scaleX).toInt(),
                                bottom = (rect.bottom * scaleY).toInt()
                            )
                        )
                    )
                }
            }

            // Also run Devanagari recognizer when Latin OCR yielded few blocks (Hindi UI support)
            if (blocks.size < 4) {
                val devResult = runCatching { devanagariRecognizer.process(input).await() }.getOrNull()
                devResult?.textBlocks?.forEach { block ->
                    val text = block.text.trim()
                    val rect = block.boundingBox
                    if (text.isNotEmpty() && rect != null &&
                        blocks.none { it.text.equals(text, ignoreCase = true) }
                    ) {
                        blocks.add(
                            OcrTextBlock(
                                text = text,
                                bounds = UiBounds(
                                    left = (rect.left * scaleX).toInt(),
                                    top = (rect.top * scaleY).toInt(),
                                    right = (rect.right * scaleX).toInt(),
                                    bottom = (rect.bottom * scaleY).toInt()
                                )
                            )
                        )
                    }
                }
            }

            blocks
        } catch (e: Exception) {
            Log.e(TAG, "ML Kit OCR processing error: ${e.message}", e)
            emptyList()
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        private const val TAG = "YaduScreenOCR"
    }
}
