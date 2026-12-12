package com.ankityadav.yadu.online

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class WeatherReport(
    val city: String,
    val temperatureC: Int,
    val humidity: Int
)

/**
 * Optional online utilities (Google web search, YouTube app/web search, Maps navigation,
 * and free Open-Meteo public weather lookup). Zero cloud AI API keys required.
 */
class OnlineAssistantBridge(private val context: Context) {

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun searchWeb(query: String): Boolean {
        val url = "https://www.google.com/search?q=${Uri.encode(query)}"
        return openUrl(url)
    }

    /**
     * Searches inside the native YouTube app when installed (supporting play/search),
     * or falls back cleanly to YouTube search URL in the browser.
     */
    fun searchYouTube(query: String, autoPlayHint: Boolean = false): Boolean {
        val cleanQuery = query.trim().ifEmpty { "trending music" }
        if (isPackageInstalled("com.google.android.youtube")) {
            if (autoPlayHint) {
                val mediaPlayIntent = Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH").apply {
                    setPackage("com.google.android.youtube")
                    putExtra(SearchManager.QUERY, cleanQuery)
                    putExtra("android.intent.extra.focus", "vnd.android.cursor.item/*")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStartActivity(mediaPlayIntent, "YouTube MEDIA_PLAY_FROM_SEARCH")) {
                    return true
                }
            }

            val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", cleanQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(ytSearchIntent, "YouTube ACTION_SEARCH")) {
                return true
            }

            val ytAppUrlIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
            ).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStartActivity(ytAppUrlIntent, "YouTube app results VIEW")) {
                return true
            }
        }

        val url = "https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}"
        return openUrl(url)
    }

    fun openMaps(destination: String): Boolean {
        val uri = Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (tryStartActivity(intent, "Maps geo intent")) {
            return true
        }
        return openUrl("https://www.google.com/maps/search/?api=1&query=${Uri.encode(destination)}")
    }

    fun fetchWeather(cityInput: String): WeatherReport? {
        val city = cityInput.trim().ifEmpty { "Nawada" }
        return try {
            val geoJson = httpGetJson(
                "https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(city)}&count=1&language=en&format=json"
            ) ?: return null
            val results = geoJson.optJSONArray("results") ?: return null
            if (results.length() == 0) return null
            val place = results.getJSONObject(0)
            val resolvedName = place.optString("name", city)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")

            val wxJson = httpGetJson(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m"
            ) ?: return null
            val current = wxJson.optJSONObject("current") ?: return null
            val temp = Math.round(current.optDouble("temperature_2m", 25.0)).toInt()
            val humidity = Math.round(current.optDouble("relative_humidity_2m", 50.0)).toInt()
            WeatherReport(resolvedName, temp, humidity)
        } catch (e: Exception) {
            Log.w(TAG, "fetchWeather('$city') failed: ${e.message}")
            null
        }
    }

    fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return tryStartActivity(intent, "openUrl")
    }

    private fun isPackageInstalled(packageName: String): Boolean {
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

    private fun tryStartActivity(intent: Intent, label: String): Boolean {
        return try {
            context.startActivity(intent)
            Log.d(TAG, "$label succeeded")
            true
        } catch (e: Exception) {
            Log.w(TAG, "$label failed: ${e.message}")
            false
        }
    }

    private fun httpGetJson(urlString: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(text)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        private const val TAG = "YaduOnlineBridge"
    }
}
