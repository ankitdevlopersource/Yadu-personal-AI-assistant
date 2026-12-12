package com.ankityadav.yadu.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ankityadav.yadu.wakeword.WakeWordEngine
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Permitted Android microphone foreground service for wake-word detection.
 * Displays a persistent notification, respects RECORD_AUDIO permission, and
 * releases audio hardware cleanly on stop or failure.
 */
class YaduForegroundService : Service() {

    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private lateinit var wakeWordEngine: WakeWordEngine

    override fun onCreate() {
        super.onCreate()
        wakeWordEngine = WakeWordEngine(this)
        wakeWordEngine.initialize(0.75f)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildPersistentNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }

        startAudioLoop()
        return START_STICKY
    }

    private fun startAudioLoop() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (running.getAndSet(true)) return
        workerThread = Thread {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                running.set(false)
                return@Thread
            }
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    running.set(false)
                    return@Thread
                }
                val buffer = ShortArray(minBuf)
                recorder.startRecording()
                while (running.get()) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        wakeWordEngine.isVoiceEnergyActive(buffer, read)
                    }
                }
            } catch (_: SecurityException) {
                stopSelf()
            } finally {
                try {
                    recorder?.stop()
                    recorder?.release()
                } catch (_: Exception) {
                }
            }
        }.apply { start() }
    }

    override fun onDestroy() {
        running.set(false)
        workerThread?.interrupt()
        wakeWordEngine.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "YADU Voice Listening",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent indicator while YADU listens locally for its wake word."
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildPersistentNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("YADU Wake-Word Active")
            .setContentText("Listening locally on-device for \"Yadu\"")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "yadu_voice_channel"
        private const val NOTIF_ID = 1001
    }
}
