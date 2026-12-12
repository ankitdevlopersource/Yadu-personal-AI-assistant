package com.ankityadav.yadu.devicecontrol

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings

/**
 * Permitted Android phone operations controller.
 * Checks app availability via PackageManager and opens system intents safely.
 */
class PhoneControlManager(private val context: Context) {

    fun setFlashlight(enable: Boolean): Boolean {
        return try {
            val camManager =
                context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                    ?: return false

            val cameraId = camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false

            camManager.setTorchMode(cameraId, enable)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun adjustVolume(raise: Boolean): Int {
        val audio =
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return 0

        val direction = if (raise) {
            AudioManager.ADJUST_RAISE
        } else {
            AudioManager.ADJUST_LOWER
        }

        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )

        return audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    fun getBatteryPercentage(): Int {
        val bm =
            context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                ?: return -1

        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    /**
     * Opens an installed app using its package name.
     * Used by RoutineExecutor.kt
     */
    fun openApp(packageName: String): Boolean {
        return try {
            val launchIntent =
                context.packageManager.getLaunchIntentForPackage(packageName)
                    ?: return false

            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens supported apps and Android system settings.
     */
    fun openInstalledApp(appKey: String): Boolean {

        val packageMap = mapOf(
            "youtube" to "com.google.android.youtube",
            "instagram" to "com.instagram.android",
            "facebook" to "com.facebook.katana",
            "chrome" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "calculator" to "com.google.android.calculator"
        )

        val pkg = packageMap[appKey.lowercase()]

        if (pkg != null && openApp(pkg)) {
            return true
        }

        return when (appKey.lowercase()) {
            "camera" ->
                launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))

            "gallery" ->
                launchIntent(
                    Intent(Intent.ACTION_VIEW).setType("image/*")
                )

            "contacts" ->
                launchIntent(
                    Intent(
                        Intent.ACTION_VIEW,
                        ContactsContract.Contacts.CONTENT_URI
                    )
                )

            "dialer" ->
                launchIntent(
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
                )

            "music" ->
                launchIntent(
                    Intent.makeMainSelectorActivity(
                        Intent.ACTION_MAIN,
                        Intent.CATEGORY_APP_MUSIC
                    )
                )

            "wifi settings" ->
                launchIntent(Intent(Settings.ACTION_WIFI_SETTINGS))

            "bluetooth settings" ->
                launchIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

            "location settings" ->
                launchIntent(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

            "display settings" ->
                launchIntent(Intent(Settings.ACTION_DISPLAY_SETTINGS))

            "sound settings" ->
                launchIntent(Intent(Settings.ACTION_SOUND_SETTINGS))

            "app settings" ->
                launchIntent(Intent(Settings.ACTION_APPLICATION_SETTINGS))

            "settings" ->
                launchIntent(Intent(Settings.ACTION_SETTINGS))

            else -> false
        }
    }

    private fun launchIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun startTimer(
        seconds: Int,
        message: String = "YADU Timer"
    ) {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
