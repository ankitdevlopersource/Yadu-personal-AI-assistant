package com.ankityadav.yadu.automation

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.ankityadav.yadu.devicecontrol.PhoneControlManager

class RoutineExecutor(
    private val context: Context,
    private val phoneControl: PhoneControlManager
) {
    fun runStudyMode(studyAppPackage: String = "com.google.android.apps.docs", timerSeconds: Int = 1500): String {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        } else {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        phoneControl.openApp(studyAppPackage)
        phoneControl.startTimer(timerSeconds, "YADU Study Mode")
        return "Study Mode active, Sir."
    }

    fun runGoodNight(): String {
        val battery = phoneControl.getBatteryPercentage()
        return "Good night Sir. Battery is currently at $battery%."
    }
}
