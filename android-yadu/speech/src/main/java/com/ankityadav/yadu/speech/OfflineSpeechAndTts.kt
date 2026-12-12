package com.ankityadav.yadu.speech

import android.content.Context
import android.speech.tts.TextToSpeech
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
            true
        } catch (_: Exception) {
            false
        }
    }

    fun acceptPcm(data: ByteArray, length: Int): String? {
        val rec = recognizer ?: return null
        return if (rec.acceptWaveForm(data, length)) rec.result else null
    }

    fun release() {
        recognizer?.close()
        model?.close()
        recognizer = null
        model = null
    }
}

class YaduTextToSpeech(context: Context) : TextToSpeech.OnInitListener {
    private val tts: TextToSpeech = TextToSpeech(context, this)
    private var ready = false

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            tts.language = Locale("en", "IN")
        }
    }

    fun speak(text: String, settings: YaduSettings) {
        if (!ready || text.isBlank()) return
        tts.setSpeechRate(settings.speechRate.coerceIn(0.6f, 1.6f))
        tts.setPitch(settings.speechPitch.coerceIn(0.6f, 1.5f))
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "yadu-${System.currentTimeMillis()}")
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
