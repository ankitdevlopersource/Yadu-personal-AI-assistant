package com.ankityadav.yadu.automation

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android 14+ compliant foreground service holding user-approved MediaProjection session.
 * Never persists screenshots to disk; renders on-demand single frames directly into RAM for local ML Kit OCR.
 */
class ScreenCaptureForegroundService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by user or system")
            cleanupProjection()
            ScreenCaptureConsentStore.clear()
            stopSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        val thread = HandlerThread("yadu_screen_ocr").apply { start() }
        captureThread = thread
        captureHandler = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            cleanupProjection()
            ScreenCaptureConsentStore.clear()
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }

        val (resultCode, data) = ScreenCaptureConsentStore.peekConsent()
        if (resultCode != Activity.RESULT_OK || data == null) {
            Log.w(TAG, "No active MediaProjection consent token; stopping capture service")
            stopSelf()
            return START_NOT_STICKY
        }

        if (mediaProjection == null) {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            try {
                val projection = mpm?.getMediaProjection(resultCode, data)
                if (projection == null) {
                    ScreenCaptureConsentStore.clear()
                    stopSelf()
                    return START_NOT_STICKY
                }
                projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
                mediaProjection = projection
                Log.i(TAG, "MediaProjection session active for on-demand local OCR")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize MediaProjection: ${e.message}", e)
                ScreenCaptureConsentStore.clear()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        return START_NOT_STICKY
    }

    suspend fun captureSingleFrameBitmap(): Bitmap? {
        val projection = mediaProjection ?: return null
        val handler = captureHandler ?: return null
        val (width, height, densityDpi) = readDisplayMetrics()
        // Downscale modestly for fast, memory-safe ML Kit OCR (e.g. max width 720px)
        val scale = if (width > 720) 720f / width.toFloat() else 1f
        val targetW = (width * scale).toInt().coerceAtLeast(360)
        val targetH = (height * scale).toInt().coerceAtLeast(640)

        val reader = ImageReader.newInstance(targetW, targetH, PixelFormat.RGBA_8888, 2)
        val deferred = CompletableDeferred<Bitmap?>()
        var virtualDisplay: VirtualDisplay? = null

        reader.setOnImageAvailableListener({ imgReader ->
            if (deferred.isCompleted) return@setOnImageAvailableListener
            val image = try {
                imgReader.acquireLatestImage()
            } catch (_: Exception) {
                null
            }
            if (image == null) return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride.coerceAtLeast(1)
                val rowStride = plane.rowStride
                val rowPadding = (rowStride - pixelStride * targetW).coerceAtLeast(0)
                val padded = Bitmap.createBitmap(
                    targetW + rowPadding / pixelStride,
                    targetH,
                    Bitmap.Config.ARGB_8888
                )
                padded.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(padded, 0, 0, targetW, targetH)
                if (cropped !== padded) padded.recycle()
                deferred.complete(cropped)
            } catch (e: Exception) {
                Log.e(TAG, "Bitmap frame extraction failed: ${e.message}", e)
                deferred.complete(null)
            } finally {
                image.close()
            }
        }, handler)

        return try {
            virtualDisplay = projection.createVirtualDisplay(
                "YaduScreenCapture",
                targetW,
                targetH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            withTimeoutOrNull(1400L) { deferred.await() }
        } catch (e: Exception) {
            Log.e(TAG, "createVirtualDisplay failed: ${e.message}", e)
            null
        } finally {
            runCatching { virtualDisplay?.release() }
            runCatching { reader.setOnImageAvailableListener(null, null) }
            runCatching { reader.close() }
        }
    }

    private fun readDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val density = resources.displayMetrics.densityDpi.coerceAtLeast(160)
        if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            return Triple(b.width().coerceAtLeast(720), b.height().coerceAtLeast(1280), density)
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.getRealMetrics(metrics)
        return Triple(
            metrics.widthPixels.coerceAtLeast(720),
            metrics.heightPixels.coerceAtLeast(1280),
            metrics.densityDpi.coerceAtLeast(160)
        )
    }

    private fun cleanupProjection() {
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
        } catch (_: Exception) {
        }
        try {
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        cleanupProjection()
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "YADU Screen Intelligence",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while local on-demand screen OCR consent is enabled."
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val openPi = launchIntent?.let {
            PendingIntent.getActivity(
                this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val stopIntent = Intent(this, ScreenCaptureForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("YADU Screen Capture Active")
            .setContentText("On-device OCR ready · Zero cloud uploads")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openPi)
            .addAction(0, "Stop Capture", stopPi)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "YaduScreenCaptureSvc"
        private const val CHANNEL_ID = "yadu_screen_capture_channel"
        private const val NOTIF_ID = 2095
        const val ACTION_STOP = "com.ankityadav.yadu.action.STOP_SCREEN_CAPTURE"

        @Volatile
        var instance: ScreenCaptureForegroundService? = null
            private set
    }
}
