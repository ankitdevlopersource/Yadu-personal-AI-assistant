package com.ankityadav.yadu.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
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
import com.ankityadav.yadu.core.WakeWordBus
import com.ankityadav.yadu.core.YaduSettings
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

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
    private var completionWatchdog: Runnable? = null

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

        try {
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        } catch (_: Exception) {
        }

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { onSpeechStateChanged(true) }
            }

            override fun onDone(utteranceId: String?) {
                cancelWatchdog()
                mainHandler.post { onSpeechStateChanged(false) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                cancelWatchdog()
                mainHandler.post { onSpeechStateChanged(false) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.e(TAG, "TTS utterance errorCode=$errorCode")
                cancelWatchdog()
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

        applyBestLocale(text, settings.languageCode)
        tts.setSpeechRate(settings.speechRate.coerceIn(0.6f, 1.6f))
        tts.setPitch(settings.speechPitch.coerceIn(0.6f, 1.5f))

        val id = "yadu-${System.currentTimeMillis()}"
        Log.d(TAG, "TTS speak: $text")
        mainHandler.post { onSpeechStateChanged(true) }
        scheduleWatchdog(text)

        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        val speakResult = tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
        if (speakResult == TextToSpeech.ERROR) {
            Log.e(TAG, "tts.speak returned ERROR")
            cancelWatchdog()
            mainHandler.post { onSpeechStateChanged(false) }
        }
    }

    private fun applyBestLocale(text: String, languageCode: String) {
        val preferred = selectLocale(text, languageCode)
        val candidates = listOf(
            preferred,
            Locale("en", "IN"),
            Locale.US,
            Locale.ENGLISH,
            Locale.getDefault()
        )
        for (loc in candidates) {
            val res = tts.setLanguage(loc)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                return
            }
        }
    }

    private fun selectLocale(text: String, languageCode: String): Locale {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val lower = text.lowercase()
        val looksHindi = hasDevanagari || languageCode == "hi" ||
            lower.contains("mujhe ") || lower.contains("kya ") || lower.contains("aaj ")
        return if (looksHindi) Locale("hi", "IN") else Locale("en", "IN")
    }

    private fun scheduleWatchdog(text: String) {
        cancelWatchdog()
        val words = text.trim().split(Regex("\\s+")).size.coerceAtLeast(2)
        val timeoutMs = (words * 650L + 3500L).coerceIn(4500L, 18000L)
        val runnable = Runnable {
            Log.w(TAG, "TTS watchdog triggered after ${timeoutMs}ms; resetting speaking state")
            onSpeechStateChanged(false)
        }
        completionWatchdog = runnable
        mainHandler.postDelayed(runnable, timeoutMs)
    }

    private fun cancelWatchdog() {
        completionWatchdog?.let { mainHandler.removeCallbacks(it) }
        completionWatchdog = null
    }

    fun stop() {
        pendingText = null
        pendingSettings = null
        cancelWatchdog()
        if (ready) {
            try {
                tts.stop()
            } catch (_: Exception) {
            }
        }
        mainHandler.post { onSpeechStateChanged(false) }
    }

    fun shutdown() {
        cancelWatchdog()
        try {
            tts.stop()
            tts.shutdown()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "YaduTTS"
    }
}

/**
 * Android SpeechRecognizer wrapper executed strictly on Main Looper.
 * Plays activation chime *before* opening SpeechRecognizer so mic audio isn't polluted,
 * waits cleanly for background wake service AudioRecord release, deduplicates stuttered partials,
 * auto-retries transient client/busy errors once, and triggers system speech dialog fallback
 * on strict OEM devices when inline SpeechRecognizer fails.
 */
class YaduVoiceRecognizer(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onRmsChangedLevel: (Float) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onResultText: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit,
    private val onPermissionRequired: () -> Unit,
    private val onSystemDialogFallback: (Intent) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private val sessionActive = AtomicBoolean(false)
    private var activeSessionId = 0L
    private var lastPartialTranscript = ""
    private var pendingStartRunnable: Runnable? = null
    private var retryUsedForSession = false
    private var sessionStartTimeMs = 0L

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

    fun buildSpeechIntent(languageCode: String, isOnline: Boolean): Intent {
        val localeTag = when (languageCode) {
            "hi" -> "hi-IN"
            "en" -> "en-US"
            else -> "en-IN"
        }
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            if (!isOnline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
    }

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

        retryUsedForSession = false
        beginListeningInternal(languageCode, isOnline, playChime)
    }

    private fun beginListeningInternal(languageCode: String, isOnline: Boolean, playChime: Boolean) {
        mainHandler.post {
            pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingStartRunnable = null

            if (!isAvailable()) {
                Log.w(TAG, "Inline SpeechRecognizer unavailable; trying system speech prompt fallback")
                sessionActive.set(false)
                onSystemDialogFallback(buildSpeechIntent(languageCode, isOnline))
                return@post
            }

            WakeWordBus.setForegroundMicPaused(true)
            destroyRecognizerInternal(cancelFirst = true)

            if (playChime) {
                playActivationChime()
            }

            val delayMs = if (playChime) 180L else 80L
            val sessionId = ++activeSessionId
            lastPartialTranscript = ""

            val starter = Runnable {
                if (sessionId != activeSessionId || !sessionActive.get()) return@Runnable
                launchSpeechRecognizerSession(sessionId, languageCode, isOnline)
            }
            pendingStartRunnable = starter
            mainHandler.postDelayed(starter, delayMs)
        }
    }

    private fun launchSpeechRecognizerSession(
        sessionId: Long,
        languageCode: String,
        isOnline: Boolean
    ) {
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
            WakeWordBus.setForegroundMicPaused(false)
            onSystemDialogFallback(buildSpeechIntent(languageCode, isOnline))
            return
        }

        sessionStartTimeMs = System.currentTimeMillis()
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (sessionId != activeSessionId) return
                Log.d(TAG, "Session[$sessionId]: onReadyForSpeech -> microphone active")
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
                val fallbackPartial = sanitizeRecognizedSpeech(lastPartialTranscript)
                lastPartialTranscript = ""
                destroyRecognizerInternal(cancelFirst = false)

                val recoverableWithPartial = (error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_CLIENT) && fallbackPartial.isNotEmpty()
                if (recoverableWithPartial) {
                    sessionActive.set(false)
                    WakeWordBus.setForegroundMicPaused(false)
                    Log.d(TAG, "Session[$sessionId]: onError($error) recovered via partial='$fallbackPartial'")
                    onResultText(fallbackPartial)
                    return
                }

                val elapsed = System.currentTimeMillis() - sessionStartTimeMs
                val transientFailure = error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_AUDIO
                if (transientFailure && !retryUsedForSession && elapsed < 1800L) {
                    retryUsedForSession = true
                    Log.w(TAG, "Session[$sessionId]: transient speech error($error), retrying cleanly once")
                    mainHandler.postDelayed({
                        if (sessionActive.get()) {
                            beginListeningInternal(languageCode, isOnline, playChime = false)
                        }
                    }, 220L)
                    return
                }

                sessionActive.set(false)
                WakeWordBus.setForegroundMicPaused(false)

                if (transientFailure && SpeechRecognizer.isRecognitionAvailable(appContext)) {
                    Log.w(TAG, "Session[$sessionId]: inline SpeechRecognizer failed ($error); invoking system voice prompt")
                    onSystemDialogFallback(buildSpeechIntent(languageCode, isOnline))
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
                val rawBest = matches?.firstOrNull()?.trim().orEmpty()
                    .ifEmpty { lastPartialTranscript.trim() }
                val best = sanitizeRecognizedSpeech(rawBest)
                lastPartialTranscript = ""
                Log.d(TAG, "Session[$sessionId]: onResults recognized='$best' (candidates=${matches?.size ?: 0})")
                destroyRecognizerInternal(cancelFirst = false)
                WakeWordBus.setForegroundMicPaused(false)
                if (best.isNotEmpty()) {
                    onResultText(best)
                } else {
                    onErrorMessage("I didn't catch that, Sir. Tap the orb and speak clearly.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (sessionId != activeSessionId) return
                val rawPartial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                val cleanedPartial = sanitizeRecognizedSpeech(rawPartial)
                if (cleanedPartial.isNotEmpty()) {
                    lastPartialTranscript = cleanedPartial
                    onPartialText(cleanedPartial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = buildSpeechIntent(languageCode, isOnline)
        try {
            Log.d(TAG, "Session[$sessionId]: SpeechRecognizer.startListening(lang=$languageCode, online=$isOnline)")
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Session[$sessionId]: startListening exception: ${e.message}", e)
            activeSessionId++
            sessionActive.set(false)
            destroyRecognizerInternal(cancelFirst = false)
            WakeWordBus.setForegroundMicPaused(false)
            onSystemDialogFallback(intent)
        }
    }

    fun stopListening() {
        mainHandler.post {
            pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingStartRunnable = null
            val capturedPartial = sanitizeRecognizedSpeech(lastPartialTranscript)
            Log.d(TAG, "stopListening() requested (sessionActive=${sessionActive.get()}, hasPartial=${capturedPartial.isNotEmpty()})")
            if (!sessionActive.get()) return@post
            activeSessionId++
            sessionActive.set(false)
            lastPartialTranscript = ""
            destroyRecognizerInternal(cancelFirst = true)
            WakeWordBus.setForegroundMicPaused(false)
            if (capturedPartial.isNotEmpty()) {
                onResultText(capturedPartial)
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingStartRunnable = null
            activeSessionId++
            sessionActive.set(false)
            lastPartialTranscript = ""
            destroyRecognizerInternal(cancelFirst = true)
            WakeWordBus.setForegroundMicPaused(false)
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
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 110)
            mainHandler.postDelayed({
                try {
                    tg.release()
                } catch (_: Exception) {
                }
            }, 170L)
        } catch (_: Exception) {
        }
    }

    private fun mapSpeechError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability."
        SpeechRecognizer.ERROR_CLIENT -> "Microphone session interrupted. Tap the orb to speak again."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Offline speech pack unavailable; connect to internet or download Google offline speech data."
        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that, Sir. Tap the orb and speak clearly."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone was busy; ready now. Tap to speak."
        SpeechRecognizer.ERROR_SERVER -> "Speech service temporarily unavailable."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No voice detected. Tap the orb to speak."
        else -> "Speech recognition error ($error)."
    }

    companion object {
        private const val TAG = "YaduVoiceRecognizer"

        /**
         * Cleans stuttered/glued Android STT partial tokens such as
         * "Open youtuopen youtube and search..." -> "Open youtube and search..."
         */
        fun sanitizeRecognizedSpeech(raw: String): String {
            val normalized = raw.trim().replace(Regex("\\s+"), " ")
            if (normalized.isEmpty()) return ""
            val tokens = normalized.split(" ").toMutableList()
            val cleaned = mutableListOf<String>()
            var i = 0
            while (i < tokens.size) {
                val cur = tokens[i]
                val next = tokens.getOrNull(i + 1)
                if (next != null) {
                    val cLow = cur.lowercase()
                    val nLow = next.lowercase()
                    // Example: "youtuopen" before "youtube" or "open" before "open"
                    if (cLow == nLow) {
                        i++
                        continue
                    }
                    // Glue artifact: prev prefix + partial ("youtuopen" followed by "youtube")
                    if (cLow.length >= 4 && (cLow.startsWith(nLow.take(4)) || cLow.endsWith("open")) && nLow.startsWith(cLow.take(3))) {
                        i++
                        continue
                    }
                }
                cleaned.add(cur)
                i++
            }
            var result = cleaned.joinToString(" ")
            // Also collapse inline stuttered phrase prefix like "open youtuopen youtube"
            result = result.replace(Regex("(?i)\\b([a-z]{3,12})open\\s+\\1([a-z]*)"), "$1$2")
            return result.replace(Regex("\\s+"), " ").trim()
        }
    }
}
