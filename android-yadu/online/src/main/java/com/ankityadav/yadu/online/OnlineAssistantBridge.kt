package com.ankityadav.yadu.online

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log

/**
 * Optional online utilities (Google web search, YouTube search, Maps navigation).
 * Uses zero paid or cloud AI APIs.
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

    fun searchYouTube(query: String): Boolean {
        val url = "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
        return openUrl(url)
    }

    fun openMaps(destination: String): Boolean {
        val uri = Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            Log.d(TAG, "openMaps('$destination') succeeded")
            true
        } catch (e: Exception) {
            Log.e(TAG, "openMaps('$destination') failed: ${e.message}", e)
            false
        }
    }

    private fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            Log.d(TAG, "openUrl succeeded")
            true
        } catch (e: Exception) {
            Log.e(TAG, "openUrl failed: ${e.message}", e)
            false
        }
    }

    companion object {
        private const val TAG = "YaduOnlineBridge"
    }
}
