package com.ankityadav.yadu.online

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.browser.customtabs.CustomTabsIntent
import com.ankityadav.yadu.core.SpotifyBridge
import com.ankityadav.yadu.core.SpotifyCommandOutcome
import com.ankityadav.yadu.core.SpotifyConnectionStatus
import com.ankityadav.yadu.core.SpotifyDefaults
import com.ankityadav.yadu.core.SpotifyPlaybackSnapshot
import com.ankityadav.yadu.core.SpotifyPlaylistParser
import com.ankityadav.yadu.core.SpotifyVoiceAction
import com.ankityadav.yadu.memory.SpotifyOAuthTokens
import com.ankityadav.yadu.memory.SpotifySettingsEntity
import com.ankityadav.yadu.memory.SpotifySettingsRepository
import com.ankityadav.yadu.memory.SpotifyTokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.lang.reflect.Proxy
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Real Android Spotify controller implementing:
 * 1) Strict playlist validation & multi-user isolated persistence (SpotifySettingsRepository)
 * 2) Hardware-backed Keystore-encrypted OAuth 2.0 PKCE session tokens (no hardcoded client secret)
 * 3) Optional reflection binding to Spotify App Remote SDK (when spotify-app-remote .aar is placed in app/libs/)
 * 4) Spotify Web API playback & track status + native Spotify URI / MediaKey integration
 */
class SpotifyController(
    private val context: Context,
    private val settingsRepo: SpotifySettingsRepository = SpotifySettingsRepository(context),
    private val tokenStore: SpotifyTokenStore = SpotifyTokenStore(context),
    private val onlineBridge: OnlineAssistantBridge = OnlineAssistantBridge(context),
    private val buildConfigClientId: String = ""
) : SpotifyBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clientPrefs = context.getSharedPreferences("yadu_spotify_client_cfg", Context.MODE_PRIVATE)
    private var appRemoteInstance: Any? = null

    private val _stateFlow = MutableStateFlow(
        SpotifyPlaybackSnapshot(spotifyInstalled = isSpotifyInstalled())
    )
    override val stateFlow: StateFlow<SpotifyPlaybackSnapshot> = _stateFlow.asStateFlow()

    init {
        refreshUserState("default")
    }

    fun getConfiguredClientId(): String {
        val localSaved = clientPrefs.getString("spotify_client_id", "")?.trim().orEmpty()
        return localSaved.ifBlank { buildConfigClientId.trim() }
    }

    fun saveClientId(clientId: String) {
        clientPrefs.edit().putString("spotify_client_id", clientId.trim()).apply()
    }

    override fun setActiveUser(userId: String) {
        refreshUserState(userId)
    }

    fun refreshUserState(userId: String) {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        scope.launch {
            val entity = settingsRepo.getOrInitForUser(scopeId)
            val tokens = tokenStore.getTokens(scopeId)
            val effectiveConn = resolveConnectionStatus(entity, tokens)
            _stateFlow.update {
                it.copy(
                    userId = scopeId,
                    playlistUrl = entity.playlistUrl,
                    playlistUri = entity.playlistUri,
                    playlistId = entity.playlistId,
                    playlistName = entity.playlistName,
                    isDefaultPlaylist = entity.isDefault,
                    isEnabled = entity.isEnabled,
                    connectionStatus = effectiveConn,
                    spotifyInstalled = isSpotifyInstalled(),
                    statusMessage = statusHint(entity, effectiveConn, isSpotifyInstalled())
                )
            }
        }
    }

    override fun isSpotifyInstalled(): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(SpotifyDefaults.SPOTIFY_PACKAGE_NAME, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(SpotifyDefaults.SPOTIFY_PACKAGE_NAME, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openInstallSpotifyPage(): Boolean {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=${SpotifyDefaults.SPOTIFY_PACKAGE_NAME}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (tryStartActivity(marketIntent)) return true

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=${SpotifyDefaults.SPOTIFY_PACKAGE_NAME}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return tryStartActivity(webIntent)
    }

    override fun savePlaylistUrl(userId: String, rawUrl: String, isDefault: Boolean): SpotifyCommandOutcome {
        val parsed = SpotifyPlaylistParser.parseAndValidatePlaylist(rawUrl)
        if (!parsed.isValid) {
            _stateFlow.update { it.copy(statusMessage = parsed.errorMessage) }
            return SpotifyCommandOutcome(
                success = false,
                displayText = parsed.errorMessage,
                speechText = parsed.errorMessage
            )
        }
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        val saved = runBlocking(Dispatchers.IO) {
            settingsRepo.savePlaylist(
                userId = scopeId,
                playlistUrl = parsed.canonicalUrl,
                playlistUri = parsed.playlistUri,
                playlistId = parsed.playlistId,
                playlistName = "",
                isDefault = isDefault
            )
        }
        val tokens = tokenStore.getTokens(scopeId)
        val conn = resolveConnectionStatus(saved, tokens)
        _stateFlow.update {
            it.copy(
                userId = scopeId,
                playlistUrl = saved.playlistUrl,
                playlistUri = saved.playlistUri,
                playlistId = saved.playlistId,
                playlistName = saved.playlistName,
                isDefaultPlaylist = saved.isDefault,
                isEnabled = saved.isEnabled,
                connectionStatus = conn,
                spotifyInstalled = isSpotifyInstalled(),
                statusMessage = "Saved playlist (${saved.playlistId})."
            )
        }
        // Best-effort metadata fetch if connected
        if (tokens != null && !tokens.isExpired() && onlineBridge.isNetworkAvailable()) {
            scope.launch {
                val metaName = fetchPlaylistName(tokens.accessToken, saved.playlistId)
                if (!metaName.isNullOrBlank()) {
                    settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.CONNECTED, metaName)
                    _stateFlow.update { it.copy(playlistName = metaName) }
                }
            }
        }
        return SpotifyCommandOutcome(
            success = true,
            displayText = "Saved favourite Spotify playlist.",
            speechText = "Saved your favourite Spotify playlist."
        )
    }

    override fun setDefaultPlaylistEnabled(userId: String, enabled: Boolean): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        val updated = runBlocking(Dispatchers.IO) { settingsRepo.setDefaultFlag(scopeId, enabled) }
        _stateFlow.update {
            it.copy(
                userId = scopeId,
                playlistUrl = updated.playlistUrl,
                playlistUri = updated.playlistUri,
                playlistId = updated.playlistId,
                playlistName = updated.playlistName,
                isDefaultPlaylist = updated.isDefault,
                statusMessage = if (enabled) "Default playlist enabled." else "Default playlist disabled."
            )
        }
        return SpotifyCommandOutcome(
            success = true,
            displayText = if (enabled) "Default favourite playlist enabled." else "Default playlist disabled.",
            speechText = if (enabled) "Default playlist enabled." else "Default playlist disabled."
        )
    }

    override fun removePlaylist(userId: String): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        runBlocking(Dispatchers.IO) { settingsRepo.removePlaylist(scopeId) }
        _stateFlow.update {
            it.copy(
                userId = scopeId,
                playlistUrl = "",
                playlistUri = "",
                playlistId = "",
                playlistName = "",
                isDefaultPlaylist = false,
                isPlaying = false,
                currentTrackTitle = "",
                currentTrackArtist = "",
                statusMessage = "Playlist removed. Add a Spotify playlist in Settings."
            )
        }
        return SpotifyCommandOutcome(
            success = true,
            displayText = "Spotify playlist removed.",
            speechText = "Spotify playlist removed."
        )
    }

    /**
     * Initiates real Spotify OAuth 2.0 + PKCE Authorization via Custom Tabs / Browser (zero client secret).
     */
    fun startSpotifyAuth(userId: String): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        if (!onlineBridge.isNetworkAvailable()) {
            val msg = "No internet connection. Connect to internet before signing in to Spotify."
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg)
        }

        val clientId = getConfiguredClientId()
        if (clientId.isBlank()) {
            val msg = "Spotify Client ID is not configured. Add YADU_SPOTIFY_CLIENT_ID in Gradle/Settings (see SPOTIFY_SETUP.md)."
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg, requiresConnectPrompt = true)
        }

        val pkce = tokenStore.createAndPersistPkce(scopeId)
        runBlocking(Dispatchers.IO) {
            settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.CONNECTING)
        }
        _stateFlow.update {
            it.copy(
                userId = scopeId,
                connectionStatus = SpotifyConnectionStatus.CONNECTING,
                statusMessage = "Opening Spotify authorization..."
            )
        }

        val scopes = "app-remote-control user-read-playback-state user-modify-playback-state playlist-read-private"
        val authUri = Uri.Builder()
            .scheme("https")
            .authority("accounts.spotify.com")
            .appendPath("authorize")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", SpotifyDefaults.REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", pkce.codeChallenge)
            .appendQueryParameter("state", pkce.state)
            .appendQueryParameter("scope", scopes)
            .appendQueryParameter("show_dialog", "true")
            .build()

        val launched = runCatching {
            val customTabs = CustomTabsIntent.Builder().build()
            customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTabs.launchUrl(context, authUri)
            true
        }.getOrElse {
            tryStartActivity(Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        if (!launched) {
            val err = "Unable to open browser for Spotify login."
            runBlocking(Dispatchers.IO) { settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.ERROR) }
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = err) }
            return SpotifyCommandOutcome(false, err, err)
        }
        return SpotifyCommandOutcome(true, "Waiting for Spotify authorization...", "Opening Spotify login.")
    }

    /**
     * Completes PKCE token exchange when yadu://spotify-callback redirects back to MainActivity.
     */
    fun handleAuthRedirect(userId: String, uri: Uri): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        val errorParam = uri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            val msg = "Spotify authorization failed: $errorParam"
            runBlocking(Dispatchers.IO) { settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.ERROR) }
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg)
        }

        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        if (code.isNullOrBlank()) {
            val msg = "Spotify callback did not contain an authorization code."
            return SpotifyCommandOutcome(false, msg, msg)
        }

        val verifier = tokenStore.consumePkceVerifier(scopeId, state)
        val clientId = getConfiguredClientId()
        if (verifier.isNullOrBlank() || clientId.isBlank()) {
            val msg = "Spotify PKCE verification failed or Client ID missing."
            runBlocking(Dispatchers.IO) { settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.ERROR) }
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg)
        }

        val tokens = runBlocking(Dispatchers.IO) {
            exchangeCodeForToken(clientId = clientId, code = code, codeVerifier = verifier)
        } ?: run {
            val msg = "Unable to exchange Spotify authorization code for session token."
            runBlocking(Dispatchers.IO) { settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.ERROR) }
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg)
        }

        tokenStore.saveTokens(scopeId, tokens)
        val entity = runBlocking(Dispatchers.IO) { settingsRepo.getOrInitForUser(scopeId) }
        val metaName = if (entity.playlistId.isNotBlank()) {
            runBlocking(Dispatchers.IO) { fetchPlaylistName(tokens.accessToken, entity.playlistId) }
        } else null

        val updated = runBlocking(Dispatchers.IO) {
            settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.CONNECTED, metaName)
        }

        if (isSpotifyInstalled()) {
            connectAppRemoteIfAvailable(clientId)
        }

        _stateFlow.update {
            it.copy(
                userId = scopeId,
                playlistName = updated.playlistName,
                connectionStatus = SpotifyConnectionStatus.CONNECTED,
                spotifyInstalled = isSpotifyInstalled(),
                statusMessage = "Connected to Spotify."
            )
        }
        return SpotifyCommandOutcome(true, "Spotify connected.", "Connected to Spotify.")
    }

    override fun disconnect(userId: String): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        disconnectAppRemoteIfConnected()
        tokenStore.clearTokens(scopeId)
        runBlocking(Dispatchers.IO) {
            settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.DISCONNECTED)
        }
        _stateFlow.update {
            it.copy(
                userId = scopeId,
                connectionStatus = SpotifyConnectionStatus.DISCONNECTED,
                isPlaying = false,
                currentTrackTitle = "",
                currentTrackArtist = "",
                statusMessage = "Disconnected Spotify account."
            )
        }
        return SpotifyCommandOutcome(true, "Spotify disconnected.", "Spotify disconnected.")
    }

    override fun testPlaylist(userId: String): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        val entity = runBlocking(Dispatchers.IO) { settingsRepo.getOrInitForUser(scopeId) }
        val parsed = SpotifyPlaylistParser.parseAndValidatePlaylist(entity.playlistUrl.ifBlank { entity.playlistUri })
        if (!parsed.isValid) {
            val msg = "Please add your favourite Spotify playlist in Settings."
            return SpotifyCommandOutcome(false, msg, msg, requiresPlaylistPrompt = true)
        }
        if (!isSpotifyInstalled()) {
            val msg = "Playlist URI ${parsed.playlistUri} is valid, but Spotify is not installed on this device."
            _stateFlow.update { it.copy(statusMessage = msg, spotifyInstalled = false) }
            return SpotifyCommandOutcome(false, msg, msg, requiresInstallPrompt = true)
        }
        val tokens = ensureValidToken(scopeId)
        val label = if (tokens != null && onlineBridge.isNetworkAvailable()) {
            runBlocking(Dispatchers.IO) { fetchPlaylistName(tokens.accessToken, parsed.playlistId) }
        } else null
        if (!label.isNullOrBlank()) {
            runBlocking(Dispatchers.IO) {
                settingsRepo.updateConnectionStatus(scopeId, SpotifyConnectionStatus.CONNECTED, label)
            }
            _stateFlow.update { it.copy(playlistName = label, statusMessage = "Verified playlist: $label") }
        } else {
            _stateFlow.update { it.copy(statusMessage = "Playlist link valid (${parsed.playlistId}).") }
        }
        val namePart = label ?: entity.playlistName.ifBlank { parsed.playlistId }
        return SpotifyCommandOutcome(true, "Playlist verified: $namePart", "Your Spotify playlist is ready.")
    }

    override fun handleVoiceAction(
        userId: String,
        action: SpotifyVoiceAction,
        isOnline: Boolean
    ): SpotifyCommandOutcome {
        val scopeId = SpotifySettingsRepository.normalizeUserId(userId)
        val entity = runBlocking(Dispatchers.IO) { settingsRepo.getOrInitForUser(scopeId) }
        val parsed = SpotifyPlaylistParser.parseAndValidatePlaylist(entity.playlistUrl.ifBlank { entity.playlistUri })

        // Playback controls for already active Spotify/media session
        if (action == SpotifyVoiceAction.PAUSE_MUSIC || action == SpotifyVoiceAction.STOP_MUSIC) {
            val paused = pausePlayback(scopeId)
            return if (paused) {
                _stateFlow.update { it.copy(isPlaying = false, statusMessage = "Playback paused.") }
                SpotifyCommandOutcome(true, "Paused Spotify music.", "Paused music.", intentTag = "spotify_pause")
            } else {
                val msg = "Please connect your Spotify account first."
                SpotifyCommandOutcome(false, msg, msg, intentTag = "spotify_error", requiresConnectPrompt = true)
            }
        }

        if (action == SpotifyVoiceAction.RESUME_MUSIC) {
            if (!isSpotifyInstalled()) {
                val msg = "Spotify app is not installed on this device."
                return SpotifyCommandOutcome(false, msg, msg, requiresInstallPrompt = true)
            }
            val resumed = resumePlayback(scopeId)
            if (resumed) {
                _stateFlow.update { it.copy(isPlaying = true, statusMessage = "Resumed Spotify music.") }
                return SpotifyCommandOutcome(true, "Resuming your music.", "Resuming your music.", intentTag = "spotify_resume")
            }
            // Fall through to playlist start if nothing is queued yet
        }

        if (action == SpotifyVoiceAction.NEXT_SONG) {
            val ok = skipTrack(scopeId, next = true)
            return if (ok) {
                SpotifyCommandOutcome(true, "Skipping to next song.", "Next song.", intentTag = "spotify_next")
            } else {
                val msg = "Please connect your Spotify account first."
                SpotifyCommandOutcome(false, msg, msg, requiresConnectPrompt = true)
            }
        }

        if (action == SpotifyVoiceAction.PREVIOUS_SONG) {
            val ok = skipTrack(scopeId, next = false)
            return if (ok) {
                SpotifyCommandOutcome(true, "Playing previous song.", "Previous song.", intentTag = "spotify_previous")
            } else {
                val msg = "Please connect your Spotify account first."
                SpotifyCommandOutcome(false, msg, msg, requiresConnectPrompt = true)
            }
        }

        // Play / Shuffle Favourite Playlist validation pipeline
        if (!parsed.isValid || entity.playlistId.isBlank()) {
            val msg = "Please add your favourite Spotify playlist in Settings."
            _stateFlow.update { it.copy(statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg, intentTag = "spotify_missing_playlist", requiresPlaylistPrompt = true)
        }

        val installed = isSpotifyInstalled()
        if (!installed) {
            val msg = "Spotify is not installed on this device. Install Spotify to play your favourite playlist."
            _stateFlow.update { it.copy(spotifyInstalled = false, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg, intentTag = "spotify_not_installed", requiresInstallPrompt = true)
        }

        if (!isOnline) {
            val msg = "No internet connection. Connect to internet to stream your Spotify playlist."
            _stateFlow.update { it.copy(statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg, intentTag = "spotify_offline")
        }

        val tokens = ensureValidToken(scopeId)
        val isConnected = tokens != null || entity.connectionStatus == SpotifyConnectionStatus.CONNECTED.name
        if (!isConnected) {
            val msg = "Please connect your Spotify account first."
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.DISCONNECTED, statusMessage = msg) }
            return SpotifyCommandOutcome(false, msg, msg, intentTag = "spotify_disconnected", requiresConnectPrompt = true)
        }

        val snap = _stateFlow.value
        val shuffleRequested = action == SpotifyVoiceAction.SHUFFLE_PLAYLIST
        if (snap.isPlaying && snap.playlistId == parsed.playlistId && !shuffleRequested) {
            val msg = "Your favourite playlist is already playing."
            return SpotifyCommandOutcome(true, msg, msg, intentTag = "spotify_already_playing")
        }

        val started = startPlaylistPlayback(
            userId = scopeId,
            playlistUri = parsed.playlistUri,
            accessToken = tokens?.accessToken,
            shuffle = shuffleRequested
        )

        return if (started) {
            _stateFlow.update {
                it.copy(
                    isPlaying = true,
                    isShuffled = shuffleRequested || it.isShuffled,
                    statusMessage = if (shuffleRequested) "Shuffling your favourite playlist." else "Playing your favourite playlist."
                )
            }
            if (tokens != null) {
                scope.launch { refreshCurrentPlaybackTrack(tokens.accessToken) }
            }
            val spoken = if (shuffleRequested) "Shuffling your favourite playlist." else "Playing your favourite playlist."
            SpotifyCommandOutcome(true, spoken, spoken, intentTag = "spotify_playing")
        } else {
            val err = "Unable to start Spotify playback right now. Open Spotify and check your account connection."
            _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.ERROR, statusMessage = err) }
            SpotifyCommandOutcome(false, err, err, intentTag = "spotify_playback_failed")
        }
    }

    private fun startPlaylistPlayback(
        userId: String,
        playlistUri: String,
        accessToken: String?,
        shuffle: Boolean
    ): Boolean {
        // 1) Try Spotify App Remote SDK if spotify-app-remote .aar is bundled
        if (tryAppRemotePlay(playlistUri, shuffle)) return true

        // 2) Try Spotify Web API Playback Control when connected via PKCE
        if (!accessToken.isNullOrBlank()) {
            if (shuffle) {
                webApiPut(accessToken, "https://api.spotify.com/v1/me/player/shuffle?state=true", null)
            }
            val payload = JSONObject().put("context_uri", playlistUri).toString()
            if (webApiPut(accessToken, "https://api.spotify.com/v1/me/player/play", payload)) {
                return true
            }
        }

        // 3) Launch Spotify app directly with spotify:playlist:{id} URI + Media Play hint
        val uriIntent = Intent(Intent.ACTION_VIEW, Uri.parse(playlistUri)).apply {
            setPackage(SpotifyDefaults.SPOTIFY_PACKAGE_NAME)
            putExtra("android.intent.extra.REFERRER", Uri.parse("android-app://${context.packageName}"))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(uriIntent)
    }

    private fun pausePlayback(userId: String): Boolean {
        if (tryAppRemoteSimple("pause")) return true
        val token = ensureValidToken(userId)?.accessToken
        if (!token.isNullOrBlank() && webApiPut(token, "https://api.spotify.com/v1/me/player/pause", null)) {
            return true
        }
        if (isSpotifyInstalled()) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            return true
        }
        return false
    }

    private fun resumePlayback(userId: String): Boolean {
        if (tryAppRemoteSimple("resume")) return true
        val token = ensureValidToken(userId)?.accessToken
        if (!token.isNullOrBlank() && webApiPut(token, "https://api.spotify.com/v1/me/player/play", null)) {
            return true
        }
        if (isSpotifyInstalled()) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            return true
        }
        return false
    }

    private fun skipTrack(userId: String, next: Boolean): Boolean {
        if (tryAppRemoteSimple(if (next) "skipNext" else "skipPrevious")) return true
        val token = ensureValidToken(userId)?.accessToken
        if (!token.isNullOrBlank()) {
            val endpoint = if (next) "https://api.spotify.com/v1/me/player/next" else "https://api.spotify.com/v1/me/player/previous"
            if (webApiPost(token, endpoint)) {
                scope.launch { refreshCurrentPlaybackTrack(token) }
                return true
            }
        }
        if (isSpotifyInstalled()) {
            sendMediaKey(if (next) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return true
        }
        return false
    }

    private fun sendMediaKey(keyCode: Int) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    /**
     * Optional reflection binding to official Spotify App Remote SDK (when AAR is added to app/libs/).
     * Keeps GitHub Actions & Gradle builds green even before user drops the proprietary AAR.
     */
    private fun connectAppRemoteIfAvailable(clientId: String) {
        if (clientId.isBlank()) return
        runCatching {
            val paramsBuilderCls = Class.forName("com.spotify.android.appremote.api.ConnectionParams\$Builder")
            val builder = paramsBuilderCls.getConstructor(String::class.java).newInstance(clientId)
            val setRedirect = paramsBuilderCls.getMethod("setRedirectUri", String::class.java)
            setRedirect.invoke(builder, SpotifyDefaults.REDIRECT_URI)
            val showAuth = paramsBuilderCls.getMethod("showAuthView", Boolean::class.javaPrimitiveType)
            showAuth.invoke(builder, true)
            val params = paramsBuilderCls.getMethod("build").invoke(builder)

            val remoteCls = Class.forName("com.spotify.android.appremote.api.SpotifyAppRemote")
            val listenerCls = Class.forName("com.spotify.android.appremote.api.Connector\$ConnectionListener")
            val proxy = Proxy.newProxyInstance(
                remoteCls.classLoader,
                arrayOf(listenerCls)
            ) { _, method, args ->
                when (method.name) {
                    "onConnected" -> {
                        appRemoteInstance = args?.firstOrNull()
                        _stateFlow.update { it.copy(connectionStatus = SpotifyConnectionStatus.CONNECTED) }
                    }
                    "onFailure" -> {
                        appRemoteInstance = null
                    }
                }
                null
            }
            val connectMethod = remoteCls.getMethod(
                "connect",
                Context::class.java,
                Class.forName("com.spotify.android.appremote.api.ConnectionParams"),
                listenerCls
            )
            connectMethod.invoke(null, context, params, proxy)
        }
    }

    private fun disconnectAppRemoteIfConnected() {
        val remote = appRemoteInstance ?: return
        runCatching {
            val remoteCls = Class.forName("com.spotify.android.appremote.api.SpotifyAppRemote")
            remoteCls.getMethod("disconnect", remoteCls).invoke(null, remote)
        }
        appRemoteInstance = null
    }

    private fun tryAppRemotePlay(playlistUri: String, shuffle: Boolean): Boolean {
        val remote = appRemoteInstance ?: return false
        return runCatching {
            val playerApi = remote.javaClass.getMethod("getPlayerApi").invoke(remote) ?: return false
            if (shuffle) {
                playerApi.javaClass.getMethod("setShuffle", Boolean::class.javaPrimitiveType).invoke(playerApi, true)
            }
            playerApi.javaClass.getMethod("play", String::class.java).invoke(playerApi, playlistUri)
            true
        }.getOrDefault(false)
    }

    private fun tryAppRemoteSimple(methodName: String): Boolean {
        val remote = appRemoteInstance ?: return false
        return runCatching {
            val playerApi = remote.javaClass.getMethod("getPlayerApi").invoke(remote) ?: return false
            playerApi.javaClass.getMethod(methodName).invoke(playerApi)
            true
        }.getOrDefault(false)
    }

    private fun ensureValidToken(userId: String): SpotifyOAuthTokens? {
        val current = tokenStore.getTokens(userId) ?: return null
        if (!current.isExpired()) return current
        if (current.refreshToken.isBlank() || !onlineBridge.isNetworkAvailable()) return null
        val clientId = getConfiguredClientId()
        if (clientId.isBlank()) return null
        val refreshed = runBlocking(Dispatchers.IO) {
            refreshAccessToken(clientId, current.refreshToken)
        } ?: return null
        tokenStore.saveTokens(userId, refreshed)
        return refreshed
    }

    private fun exchangeCodeForToken(clientId: String, code: String, codeVerifier: String): SpotifyOAuthTokens? {
        val body = listOf(
            "client_id" to clientId,
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to SpotifyDefaults.REDIRECT_URI,
            "code_verifier" to codeVerifier
        ).joinToString("&") { (k, v) -> "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}" }
        return postTokenForm(body)
    }

    private fun refreshAccessToken(clientId: String, refreshToken: String): SpotifyOAuthTokens? {
        val body = listOf(
            "client_id" to clientId,
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken
        ).joinToString("&") { (k, v) -> "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}" }
        return postTokenForm(body, fallbackRefresh = refreshToken)
    }

    private fun postTokenForm(formBody: String, fallbackRefresh: String = ""): SpotifyOAuthTokens? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            OutputStreamWriter(conn.outputStream).use { it.write(formBody); it.flush() }
            if (conn.responseCode !in 200..299) return null
            val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val access = obj.optString("access_token", "")
            if (access.isBlank()) return null
            val expiresIn = obj.optLong("expires_in", 3600L)
            SpotifyOAuthTokens(
                accessToken = access,
                refreshToken = obj.optString("refresh_token", fallbackRefresh).ifBlank { fallbackRefresh },
                expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                scope = obj.optString("scope", ""),
                tokenType = obj.optString("token_type", "Bearer")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Spotify PKCE token call failed: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchPlaylistName(accessToken: String, playlistId: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://api.spotify.com/v1/playlists/$playlistId?fields=name").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            if (conn.responseCode !in 200..299) return null
            val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            obj.optString("name", "").ifBlank { null }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun refreshCurrentPlaybackTrack(accessToken: String) {
        var conn: HttpURLConnection? = null
        runCatching {
            conn = (URL("https://api.spotify.com/v1/me/player").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val activeConn = conn
            if (activeConn?.responseCode == 200) {
                val obj = JSONObject(activeConn.inputStream.bufferedReader().use { it.readText() })
                val item = obj.optJSONObject("item")
                val title = item?.optString("name", "").orEmpty()
                val artists = item?.optJSONArray("artists")
                val artistName = if (artists != null && artists.length() > 0) {
                    artists.getJSONObject(0).optString("name", "")
                } else ""
                val isPlaying = obj.optBoolean("is_playing", true)
                _stateFlow.update {
                    it.copy(
                        isPlaying = isPlaying,
                        currentTrackTitle = title,
                        currentTrackArtist = artistName
                    )
                }
            }
        }
        conn?.disconnect()
    }

    private fun webApiPut(accessToken: String, urlStr: String, jsonBody: String?): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $accessToken")
                if (jsonBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (jsonBody != null) {
                OutputStreamWriter(conn.outputStream).use { it.write(jsonBody); it.flush() }
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun webApiPost(accessToken: String, urlStr: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun resolveConnectionStatus(
        entity: SpotifySettingsEntity,
        tokens: SpotifyOAuthTokens?
    ): SpotifyConnectionStatus {
        if (tokens != null && !tokens.isExpired()) return SpotifyConnectionStatus.CONNECTED
        return runCatching { SpotifyConnectionStatus.valueOf(entity.connectionStatus) }
            .getOrDefault(SpotifyConnectionStatus.DISCONNECTED)
    }

    private fun statusHint(
        entity: SpotifySettingsEntity,
        conn: SpotifyConnectionStatus,
        installed: Boolean
    ): String {
        if (entity.playlistId.isBlank()) return "Add your favourite Spotify playlist URL."
        if (!installed) return "Spotify app not installed on device."
        return when (conn) {
            SpotifyConnectionStatus.CONNECTED -> "Connected · Ready to play."
            SpotifyConnectionStatus.CONNECTING -> "Connecting to Spotify..."
            SpotifyConnectionStatus.ERROR -> "Connection issue — reconnect Spotify."
            SpotifyConnectionStatus.DISCONNECTED -> "Playlist saved · Tap Connect Spotify."
        }
    }

    private fun tryStartActivity(intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Intent start failed: ${e.message}")
            false
        }
    }

    companion object {
        private const val TAG = "YaduSpotifyController"
    }
}
