package com.ankityadav.yadu.automation

import android.app.Activity
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds ephemeral user-approved MediaProjection consent token in RAM only (never persisted to disk).
 * Android 14+ requires explicit consent dialog approval before screen capture starts.
 */
object ScreenCaptureConsentStore {
    @Volatile
    private var consentResultCode: Int = Activity.RESULT_CANCELED

    @Volatile
    private var consentData: Intent? = null

    private val _consentGrantedFlow = MutableStateFlow(false)
    val consentGrantedFlow: StateFlow<Boolean> = _consentGrantedFlow.asStateFlow()

    fun setConsent(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            consentResultCode = resultCode
            consentData = Intent(data)
            _consentGrantedFlow.value = true
        } else {
            clear()
        }
    }

    fun hasConsent(): Boolean = consentResultCode == Activity.RESULT_OK && consentData != null

    fun peekConsent(): Pair<Int, Intent?> = consentResultCode to consentData

    fun clear() {
        consentResultCode = Activity.RESULT_CANCELED
        consentData = null
        _consentGrantedFlow.value = false
    }
}
