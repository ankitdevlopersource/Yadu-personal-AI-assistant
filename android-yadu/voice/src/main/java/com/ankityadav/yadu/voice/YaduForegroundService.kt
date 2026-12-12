package com.ankityadav.yadu.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ankityadav.yadu.core.WakeWordBus
import com.ankityadav.yadu.speech.OfflineSpeechRecognizer
import com.ankityadav.yadu.wakeword.WakeWordEngine
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Permitted Android microphone foreground service for wake-word detection.
 * Completely releases AudioRecord whenever YaduVoiceRecognizer takes foreground control
 * so OEM audio HALs never suffer microphone contention.
 */
class YaduForegroundService : Service() {

    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private lateinit var wakeWordEngine: WakeWordEngine
    private lateinit var offlineSpeech: OfflineSpeechRecognizer
    private var voskReady = false
    private var lastWakeEmitMs = 0L

    override fun onCreate() {
        super.onCreate()
        wakeWordEngine = WakeWordEngine(this)
        wakeWordEngine.initialize(0.75f)
        offlineSpeech = OfflineSpeechRecognizer(this)
        voskReady = offlineSpeech.initIfAvailable()
        Log.d(TAG, "ForegroundService created (voskReady=$voskReady)")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "RECORD_AUDIO not granted; stopping foreground service")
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
            val buffer = ShortArray(minBuf)
            val pcmBytes = ByteArray(minBuf * 2)
            var recorder: AudioRecord? = null

            fun releaseRecorder() {
                try {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder?.stop()
                    }
                    recorder?.release()
                } catch (_: Exception) {
                }
                recorder = null
            }

            fun ensureRecorder(): AudioRecord? {
                if (recorder != null) return recorder
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    return null
                }
                val created = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (created.state != AudioRecord.STATE_INITIALIZED) {
                    created.release()
                    return null
                }
                created.startRecording()
                recorder = created
                return created
            }

            try {
                Log.d(TAG, "Background microphone audio loop started")
                while (running.get()) {
                    if (WakeWordBus.isForegroundMicPaused()) {
                        releaseRecorder()
                        try {
                            Thread.sleep(60)
                        } catch (_: InterruptedException) {
                            break
                        }
                        continue
                    }

                    val activeRec = ensureRecorder()
                    if (activeRec == null) {
                        try {
                            Thread.sleep(250)
                        } catch (_: InterruptedException) {
                            break
                        }
                        continue
                    }

                    val read = activeRec.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val voiceActive = wakeWordEngine.isVoiceEnergyActive(buffer, read)
                        if (voskReady) {
                            for (i in 0 until read) {
                                val s = buffer[i].toInt()
                                pcmBytes[i * 2] = (s and 0xFF).toByte()
                                pcmBytes[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
                            }
                            val text = offlineSpeech.acceptPcm(pcmBytes, read * 2)
                            if (!text.isNullOrBlank() && wakeWordEngine.matchesWakePhrase(text, "yadu")) {
                                val now = System.currentTimeMillis()
                                if (now - lastWakeEmitMs > 2500L) {
                                    lastWakeEmitMs = now
                                    Log.d(TAG, "Wake-word detected via offline Vosk: $text")
                                    WakeWordBus.emitWakeDetected("yadu")
                                }
                            }
                        } else if (voiceActive) {
                            Log.v(TAG, "Voice energy detected in background service")
                        }
                    }
                }
            } catch (se: SecurityException) {
                Log.e(TAG, "SecurityException in audio loop: ${se.message}", se)
                stopSelf()
            } finally {
                releaseRecorder()
                running.set(false)
            }
        }.apply { start() }
    }

    override fun onDestroy() {
        running.set(false)
        workerThread?.interrupt()
        wakeWordEngine.release()
        offlineSpeech.release()
        Log.d(TAG, "ForegroundService destroyed")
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
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("YADU Wake-Word Active")
            .setContentText("Tap to open YADU · Local microphone service running")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "YaduForegroundSvc"
        private const val CHANNEL_ID = "yadu_voice_channel"
        private const val NOTIF_ID = 1001
    }
}
