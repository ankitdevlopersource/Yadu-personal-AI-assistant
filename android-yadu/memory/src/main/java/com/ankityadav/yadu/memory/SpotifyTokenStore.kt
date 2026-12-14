package com.ankityadav.yadu.memory

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

data class SpotifyOAuthTokens(
    val accessToken: String,
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val scope: String = "",
    val tokenType: String = "Bearer"
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        accessToken.isBlank() || (expiresAtMs > 0L && nowMs >= expiresAtMs - 30_000L)
}

data class PkceChallengePair(
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String
)

/**
 * Hardware-backed encrypted local token & PKCE session storage per user scope.
 * Never embeds client secrets or stores raw passwords.
 */
class SpotifyTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("yadu_spotify_secure_store", Context.MODE_PRIVATE)

    fun saveTokens(userId: String, tokens: SpotifyOAuthTokens) {
        val cleanUser = sanitizeScope(userId)
        val json = JSONObject().apply {
            put("accessToken", tokens.accessToken)
            put("refreshToken", tokens.refreshToken)
            put("expiresAtMs", tokens.expiresAtMs)
            put("scope", tokens.scope)
            put("tokenType", tokens.tokenType)
        }.toString()
        val encrypted = KeystoreCryptoManager.encrypt(json)
        prefs.edit().putString("tok_$cleanUser", encrypted).apply()
    }

    fun getTokens(userId: String): SpotifyOAuthTokens? {
        val cleanUser = sanitizeScope(userId)
        val raw = prefs.getString("tok_$cleanUser", null) ?: return null
        val decrypted = KeystoreCryptoManager.decrypt(raw)
        if (decrypted.isBlank()) return null
        return runCatching {
            val obj = JSONObject(decrypted)
            val access = obj.optString("accessToken", "")
            if (access.isBlank()) return null
            SpotifyOAuthTokens(
                accessToken = access,
                refreshToken = obj.optString("refreshToken", ""),
                expiresAtMs = obj.optLong("expiresAtMs", 0L),
                scope = obj.optString("scope", ""),
                tokenType = obj.optString("tokenType", "Bearer")
            )
        }.getOrNull()
    }

    fun clearTokens(userId: String) {
        val cleanUser = sanitizeScope(userId)
        prefs.edit()
            .remove("tok_$cleanUser")
            .remove("pkce_$cleanUser")
            .apply()
    }

    fun createAndPersistPkce(userId: String): PkceChallengePair {
        val cleanUser = sanitizeScope(userId)
        val random = SecureRandom()
        val verifierBytes = ByteArray(48)
        random.nextBytes(verifierBytes)
        val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val stateBytes = ByteArray(18)
        random.nextBytes(stateBytes)
        val state = Base64.encodeToString(stateBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val json = JSONObject().apply {
            put("verifier", verifier)
            put("state", state)
            put("createdAt", System.currentTimeMillis())
        }.toString()
        prefs.edit().putString("pkce_$cleanUser", KeystoreCryptoManager.encrypt(json)).apply()
        return PkceChallengePair(codeVerifier = verifier, codeChallenge = challenge, state = state)
    }

    fun consumePkceVerifier(userId: String, returnedState: String?): String? {
        val cleanUser = sanitizeScope(userId)
        val raw = prefs.getString("pkce_$cleanUser", null) ?: return null
        val decrypted = KeystoreCryptoManager.decrypt(raw)
        if (decrypted.isBlank()) return null
        return runCatching {
            val obj = JSONObject(decrypted)
            val expectedState = obj.optString("state", "")
            if (expectedState.isNotBlank() && !returnedState.isNullOrBlank() && expectedState != returnedState) {
                return null
            }
            prefs.edit().remove("pkce_$cleanUser").apply()
            obj.optString("verifier", "").ifBlank { null }
        }.getOrNull()
    }

    private fun sanitizeScope(userId: String): String =
        userId.trim().ifEmpty { "default" }.replace(Regex("[^A-Za-z0-9_-]"), "_")
}
