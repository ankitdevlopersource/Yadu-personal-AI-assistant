package com.ankityadav.yadu.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.ankityadav.yadu.core.YaduSettings
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.Locale

class OfflineSpeechRecognizer(private val context: Context) {
    private var model: Model? = null
    private var recognizer: Recognizer? = null

    fun isModelInstalled(): Boolean {
        val dir = File(context.filesDir, "models/vosk-model-small-en-in")
        return dir.exists() && dir.isDirectory
    }

    fun initIfAvailable(): Boolean {
        val dir = File(context.filesDir, "models/vosk-model-small-en-in")
        if (!dir.exists()) return false
        return try {
            model = Model(dir.absolutePath)
            recognizer = Recognizer(model, 16000.0f)
            Log.d(TAG, "Vosk offline speech model loaded from ${dir.absolutePath}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load Vosk model: ${e.message}", e)
            false
        }
    }

    fun acceptPcm(data: ByteArray, length: Int): String? {
        val rec = recognizer ?: return null
        return if (rec.acceptWaveForm(data, length)) rec.result else rec.partialResult
    }

    fun release() {
        recognizer?.close()
        model?.close()
        recognizer = null
        model = null
    }

    companion object {
        private const val TAG = "YaduVoskSpeech"
    }
}

class YaduTextToSpeech(
    context: Context,
    private val onSpeechStateChanged: (Boolean) -> Unit = {}
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var initFailed = false
    private var pendingText: String? = null
    private var pendingSettings: YaduSettings? = null

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        initFailed = !ready
        Log.d(TAG, "TTS initialized: ready=$ready, status=$status")
        if (!ready) {
            pendingText = null
            pendingSettings = null
            mainHandler.post { onSpeechStateChanged(false) }
            return
        }

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { onSpeechStateChanged(true) }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post { onSpeechStateChanged(false) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { onSpeechStateChanged(false) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.e(TAG, "TTS utterance errorCode=$errorCode")
                mainHandler.post { onSpeechStateChanged(false) }
            }
        })

        val queued = pendingText
        val queuedSettings = pendingSettings
        if (!queued.isNullOrBlank() && queuedSettings != null) {
            pendingText = null
            pendingSettings = null
            speak(queued, queuedSettings)
        }
    }

    fun speak(text: String, settings: YaduSettings) {
        if (text.isBlank()) {
            mainHandler.post { onSpeechStateChanged(false) }
            return
        }
        if (initFailed) {
            Log.w(TAG, "TTS engine unavailable; skipping speech")
            mainHandler.post { onSpeechStateChanged(false) }
            return
        }
        if (!ready) {
            pendingText = text
            pendingSettings = settings
            Log.d(TAG, "TTS not ready yet; queued response")
            return
        }

        val targetLocale = selectLocale(text, settings.languageCode)
        val langSupport = tts.setLanguage(targetLocale)
        if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale("en", "IN"))
        }

        tts.setSpeechRate(settings.speechRate.coerceIn(0.6f, 1.6f))
        tts.setPitch(settings.speechPitch.coerceIn(0.6f, 1.5f))
        val id = "yadu-${System.currentTimeMillis()}"
        Log.d(TAG, "TTS speak($targetLocale): $text")
        val speakResult = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (speakResult == TextToSpeech.ERROR) {
            Log.e(TAG, "tts.speak returned ERROR")
            mainHandler.post { onSpeechStateChanged(false) }
        }
    }

    private fun selectLocale(text: String, languageCode: String): Locale {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val lower = text.lowercase()
        val looksHindi = hasDevanagari || languageCode == "hi" ||
            lower.contains("mujhe ") || lower.contains("kya ") || lower.contains("aaj ")
        return if (looksHindi) Locale("hi", "IN") else Locale("en", "IN")
    }

    fun stop() {
        pendingText = null
        pendingSettings = null
        if (ready) {
            tts.stop()
        }
        mainHandler.post { onSpeechStateChanged(false) }
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    companion object {
        private const val TAG = "YaduTTS"
    }
}

/**
 * Android SpeechRecognizer wrapper executed strictly on Main Looper.
 * Supports online & on-device offline recognition (Android 12+ / downloaded packs),
 * English, Hindi, and Hinglish, and never reports LISTENING unless onReadyForSpeech fires.
 */
class YaduVoiceRecognizer(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onRmsChangedLevel: (Float) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onResultText: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit,
    private val onPermissionRequired: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private val sessionActive = java.util.concurrent.atomic.AtomicBoolean(false)
    private var activeSessionId = 0L
    private var lastPartialTranscript = ""

    fun isAvailable(): Boolean {
        val standard = SpeechRecognizer.isRecognitionAvailable(appContext)
        val onDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        } else false
        return standard || onDevice
    }

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isSessionActive(): Boolean = sessionActive.get()

    fun startListening(languageCode: String, isOnline: Boolean, playChime: Boolean) {
        if (!hasAudioPermission()) {
            Log.w(TAG, "RECORD_AUDIO permission missing; requesting runtime permission")
            sessionActive.set(false)
            mainHandler.post { onPermissionRequired() }
            return
        }

        if (!sessionActive.compareAndSet(false, true)) {
            Log.w(TAG, "startListening ignored: microphone session already active")
            return
        }

        mainHandler.post {
            if (!isAvailable()) {
                Log.e(TAG, "SpeechRecognizer unavailable on this device")
                sessionActive.set(false)
                onErrorMessage("Speech recognition service is unavailable on this device. You can type commands below.")
                return@post
            }

            com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(true)
            destroyRecognizerInternal(cancelFirst = true)

            val sessionId = ++activeSessionId
            lastPartialTranscript = ""

            val useOnDevice = !isOnline &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)

            recognizer = try {
                if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Log.d(TAG, "Session[$sessionId]: creating on-device offline SpeechRecognizer")
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                } else {
                    Log.d(TAG, "Session[$sessionId]: creating system SpeechRecognizer (isOnline=$isOnline)")
                    SpeechRecognizer.createSpeechRecognizer(appContext)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Session[$sessionId]: createSpeechRecognizer failed: ${e.message}", e)
                sessionActive.set(false)
                com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(false)
                onErrorMessage("Could not start speech recognizer: ${e.message}")
                return@post
            }

            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (sessionId != activeSessionId) return
                    Log.d(TAG, "Session[$sessionId]: onReadyForSpeech -> microphone active")
                    if (playChime) playActivationChime()
                    onReady()
                }

                override fun onBeginningOfSpeech() {
                    if (sessionId != activeSessionId) return
                    Log.d(TAG, "Session[$sessionId]: onBeginningOfSpeech")
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (sessionId != activeSessionId) return
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                    onRmsChangedLevel(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (sessionId != activeSessionId) return
                    Log.d(TAG, "Session[$sessionId]: onEndOfSpeech")
                }

                override fun onError(error: Int) {
                    if (sessionId != activeSessionId) return
                    activeSessionId++
                    sessionActive.set(false)
                    val fallbackPartial = lastPartialTranscript.trim()
                    lastPartialTranscript = ""
                    destroyRecognizerInternal(cancelFirst = false)
                    com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(false)

                    val recoverableWithPartial = (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && fallbackPartial.isNotEmpty()
                    if (recoverableWithPartial) {
                        Log.d(TAG, "Session[$sessionId]: onError($error) recovered via partial='$fallbackPartial'")
                        onResultText(fallbackPartial)
                        return
                    }

                    val message = mapSpeechError(error)
                    Log.w(TAG, "Session[$sessionId]: onError($error) -> $message")
                    onErrorMessage(message)
                }

                override fun onResults(results: Bundle?) {
                    if (sessionId != activeSessionId) return
                    activeSessionId++
                    sessionActive.set(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                        .ifEmpty { lastPartialTranscript.trim() }
                    lastPartialTranscript = ""
                    Log.d(TAG, "Session[$sessionId]: onResults recognized='$best' (candidates=${matches?.size ?: 0})")
                    destroyRecognizerInternal(cancelFirst = false)
                    com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(false)
                    if (best.isNotEmpty()) {
                        onResultText(best)
                    } else {
                        onErrorMessage("I didn't catch that, Sir. Please try again.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (sessionId != activeSessionId) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        lastPartialTranscript = partial
                        Log.v(TAG, "Session[$sessionId]: onPartialResults='$partial'")
                        onPartialText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val localeTag = when (languageCode) {
                "hi" -> "hi-IN"
                "en" -> "en-US"
                else -> "en-IN"
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !isOnline)
            }

            try {
                Log.d(TAG, "Session[$sessionId]: SpeechRecognizer.startListening(locale=$localeTag, preferOffline=${!isOnline})")
                recognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Session[$sessionId]: startListening exception: ${e.message}", e)
                activeSessionId++
                sessionActive.set(false)
                destroyRecognizerInternal(cancelFirst = false)
                com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(false)
                onErrorMessage("Microphone could not start: ${e.message}")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            val capturedPartial = lastPartialTranscript.trim()
            Log.d(TAG, "stopListening() requested (sessionActive=${sessionActive.get()}, hasPartial=${capturedPartial.isNotEmpty()})")
            if (!sessionActive.get()) return@post
            activeSessionId++
            sessionActive.set(false)
            lastPartialTranscript = ""
            destroyRecognizerInternal(cancelFirst = true)
            com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(false)
            if (capturedPartial.isNotEmpty()) {
                Log.d(TAG, "stopListening() dispatching captured partial='$capturedPartial'")
                onResultText(capturedPartial)
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            activeSessionId++
            sessionActive.set(false)
            lastPartialTranscript = ""
            destroyRecognizerInternal(cancelFirst = true)
            com.ankityadav.yadu.core.WakeWordBus.setForegroundMicPaused(false)
        }
    }

    private fun destroyRecognizerInternal(cancelFirst: Boolean) {
        try {
            recognizer?.setRecognitionListener(null)
            if (cancelFirst) {
                recognizer?.cancel()
            }
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun playActivationChime() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 130)
            mainHandler.postDelayed({
                try {
                    tg.release()
                } catch (_: Exception) {
                }
            }, 220L)
        } catch (_: Exception) {
        }
    }

    private fun mapSpeechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error. Please retry."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Offline voice pack unavailable for system speech; connect to internet or install offline speech data."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched, Sir. Tap the core and speak clearly."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy; resetting microphone."
        SpeechRecognizer.ERROR_SERVER -> "Speech service unavailable right now."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out with no voice input."
        else -> "Speech recognition error ($error)."
    }

    companion object {
        private const val TAG = "YaduVoiceRecognizer"
    }
}
