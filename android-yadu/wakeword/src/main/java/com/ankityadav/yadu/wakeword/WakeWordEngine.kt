package com.ankityadav.yadu.wakeword

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import kotlin.math.sqrt

/**
 * Local wake-word detector supporting "Hey Yadu", "Hello Yadu", "Yadu",
 * and customizable wake phrases using ONNX Runtime Mobile + low-CPU energy gating.
 */
class WakeWordEngine(private val context: Context) {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var sensitivity: Float = 0.75f

    fun initialize(sensitivity: Float) {
        this.sensitivity = sensitivity.coerceIn(0.1f, 1.0f)
        val modelFile = File(context.filesDir, "models/yadu_wakeword.onnx")
        if (modelFile.exists()) {
            try {
                ortEnv = OrtEnvironment.getEnvironment()
                ortSession = ortEnv?.createSession(modelFile.absolutePath)
            } catch (_: Exception) {
                ortSession = null
            }
        }
    }

    fun isVoiceEnergyActive(pcm16: ShortArray, length: Int): Boolean {
        if (length <= 0) return false
        var sumSq = 0.0
        for (i in 0 until length) {
            val sample = pcm16[i] / 32768.0
            sumSq += sample * sample
        }
        val rms = sqrt(sumSq / length)
        val threshold = (1.05 - sensitivity) * 0.06
        return rms > threshold
    }

    fun matchesWakePhrase(transcript: String, wakeWord: String): Boolean {
        val clean = transcript.trim().lowercase()
        val rawTarget = wakeWord.trim().lowercase().ifEmpty { "yadu" }
        val baseName = rawTarget
            .removePrefix("hey ")
            .removePrefix("hello ")
            .removePrefix("ok ")
            .trim()
            .ifEmpty { "yadu" }
        val candidates = setOf(
            rawTarget,
            baseName,
            "hey $baseName",
            "hello $baseName",
            "ok $baseName",
            "hey yadu",
            "hello yadu",
            "yadu"
        )
        return candidates.any { phrase ->
            clean == phrase || clean.startsWith("$phrase ") || clean.contains(phrase)
        }
    }

    fun release() {
        ortSession?.close()
        ortSession = null
    }
}
