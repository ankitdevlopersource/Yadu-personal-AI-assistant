package com.ankityadav.yadu.devicecontrol

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log

/**
 * Permitted Android phone operations controller.
 * Checks app availability via PackageManager (with Android 11+ <queries> and OEM package fallbacks)
 * and opens system intents safely with Logcat diagnostics.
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
            Log.d(TAG, "setFlashlight($enable) succeeded on cameraId=$cameraId")
            true
        } catch (e: Exception) {
            Log.e(TAG, "setFlashlight($enable) failed: ${e.message}", e)
            false
        }
    }

    fun adjustVolume(raise: Boolean): Int {
        return try {
            val audio =
                context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    ?: return -1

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

            val level = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            Log.d(TAG, "adjustVolume(raise=$raise) -> $level/$max")
            level
        } catch (e: Exception) {
            Log.e(TAG, "adjustVolume(raise=$raise) failed: ${e.message}", e)
            -1
        }
    }

    fun getVolumePercentage(): Int {
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return -1
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            (current * 100) / max
        } catch (e: Exception) {
            Log.e(TAG, "getVolumePercentage failed: ${e.message}", e)
            -1
        }
    }

    fun getBatteryPercentage(): Int {
        return try {
            val bm =
                context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                    ?: return -1
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            Log.d(TAG, "getBatteryPercentage() -> $pct%")
            pct
        } catch (e: Exception) {
            Log.e(TAG, "getBatteryPercentage failed: ${e.message}", e)
            -1
        }
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens an installed app using its package name.
     * Used by RoutineExecutor.kt and openInstalledApp().
     */
    fun openApp(packageName: String): Boolean {
        return try {
            val pm = context.packageManager
            var launchIntent = pm.getLaunchIntentForPackage(packageName)

            if (launchIntent == null) {
                val query = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setPackage(packageName)
                }
                val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(query, 0)
                }
                val activityInfo = resolved.firstOrNull()?.activityInfo
                if (activityInfo != null) {
                    launchIntent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        component = ComponentName(activityInfo.packageName, activityInfo.name)
                    }
                }
            }

            if (launchIntent == null) {
                Log.w(TAG, "openApp($packageName): no launchable activity found")
                return false
            }

            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(launchIntent)
            Log.d(TAG, "openApp($packageName): launched successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "openApp($packageName) failed: ${e.message}", e)
            false
        }
    }

    private fun openAnyPackage(packages: List<String>): Boolean {
        return packages.any { pkg -> openApp(pkg) }
    }

    fun openWebUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent)
    }

    /**
     * Opens supported apps and Android system settings using friendly names or aliases.
     */
    fun openInstalledApp(appKey: String): Boolean {
        val key = normalizeAppKey(appKey)
        Log.d(TAG, "openInstalledApp(raw='$appKey', normalized='$key')")

        if (key == "youtube") {
            val ytInstalled = isPackageInstalled("com.google.android.youtube")
            Log.d(TAG, "YouTube installed=$ytInstalled")
            if (ytInstalled && openApp("com.google.android.youtube")) {
                return true
            }
            Log.w(TAG, "YouTube app unavailable; opening web URL fallback https://www.youtube.com")
            return openWebUrl("https://www.youtube.com")
        }

        val multiPackageMap: Map<String, List<String>> = mapOf(
            "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "youtube music" to listOf("com.google.android.apps.youtube.music"),
            "gmail" to listOf("com.google.android.gm"),
            "drive" to listOf("com.google.android.apps.docs"),
            "instagram" to listOf("com.instagram.android"),
            "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
            "chrome" to listOf("com.android.chrome", "com.chrome.beta"),
            "google" to listOf("com.google.android.googlequicksearchbox", "com.android.chrome"),
            "maps" to listOf("com.google.android.apps.maps"),
            "calculator" to listOf(
                "com.google.android.calculator",
                "com.sec.android.app.popupcalculator",
                "com.miui.calculator",
                "com.oneplus.calculator",
                "com.coloros.calculator",
                "com.android.calculator2",
                "com.android.bbkcalculator"
            ),
            "gallery" to listOf(
                "com.google.android.apps.photos",
                "com.sec.android.gallery3d",
                "com.miui.gallery",
                "com.coloros.gallery3d",
                "com.oneplus.gallery",
                "com.vivo.gallery"
            )
        )

        val candidates = multiPackageMap[key]
        if (candidates != null && openAnyPackage(candidates)) {
            return true
        }

        return when (key) {
            "youtube music" ->
                openWebUrl("https://music.youtube.com")

            "gmail" ->
                launchIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)) ||
                    openWebUrl("https://mail.google.com")

            "drive" ->
                openWebUrl("https://drive.google.com")

            "instagram" ->
                openWebUrl("https://www.instagram.com")

            "facebook" ->
                openWebUrl("https://www.facebook.com")

            "google" ->
                launchIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)) ||
                    openWebUrl("https://www.google.com")

            "camera" ->
                launchIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ||
                    launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))

            "gallery" ->
                launchIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)) ||
                    launchIntent(Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI))

            "calculator" ->
                launchIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))

            "chrome" ->
                launchIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)) ||
                    openWebUrl("https://www.google.com")

            "maps" ->
                launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))) ||
                    openWebUrl("https://maps.google.com")

            "contacts" ->
                launchIntent(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))

            "dialer" ->
                launchIntent(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))

            "music" ->
                launchIntent(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)) ||
                    openWebUrl("https://music.youtube.com")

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

            else -> {
                Log.w(TAG, "openInstalledApp($key): unsupported or not installed")
                false
            }
        }
    }

    private fun normalizeAppKey(raw: String): String {
        return when (val clean = raw.trim().lowercase()) {
            "yt", "you tube" -> "youtube"
            "yt music", "youtube music" -> "youtube music"
            "email", "mail" -> "gmail"
            "google drive" -> "drive"
            "wa", "whatsup", "whats app" -> "whatsapp"
            "insta", "ig" -> "instagram"
            "fb" -> "facebook"
            "browser", "google chrome" -> "chrome"
            "google app" -> "google"
            "google maps", "map", "navigation" -> "maps"
            "calc", "hisaab" -> "calculator"
            "photos", "google photos", "photo" -> "gallery"
            "phone", "phone dialer" -> "dialer"
            "wifi", "wi-fi" -> "wifi settings"
            "bluetooth" -> "bluetooth settings"
            "location", "gps" -> "location settings"
            else -> clean
        }
    }

    private fun launchIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Log.d(TAG, "launchIntent(action=${intent.action}, data=${intent.data}) succeeded")
            true
        } catch (e: Exception) {
            Log.e(TAG, "launchIntent(${intent.action}) failed: ${e.message}", e)
            false
        }
    }

    fun startTimer(
        seconds: Int,
        message: String = "YADU Timer"
    ): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            Log.d(TAG, "startTimer(${seconds}s, '$message') succeeded")
            true
        } catch (e: Exception) {
            Log.e(TAG, "startTimer(${seconds}s) failed: ${e.message}", e)
            false
        }
    }

    fun setAlarm(
        hour24: Int,
        minute: Int,
        message: String = "YADU Alarm"
    ): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour24.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            Log.d(TAG, "setAlarm($hour24:$minute, '$message') succeeded")
            true
        } catch (e: Exception) {
            Log.e(TAG, "setAlarm($hour24:$minute) failed: ${e.message}", e)
            false
        }
    }

    companion object {
        private const val TAG = "YaduPhoneControl"
    }
}
