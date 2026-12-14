package com.ankityadav.yadu.core

import kotlinx.coroutines.flow.StateFlow

object SpotifyDefaults {
    const val DEFAULT_DEVELOPER_PLAYLIST_ID = "07laFTXaeXgG9ikqzI2VOs"
    const val DEFAULT_DEVELOPER_PLAYLIST_URL =
        "https://open.spotify.com/playlist/07laFTXaeXgG9ikqzI2VOs?si=YDcr69zVRDC5F3T_pCQZxg&utm_source=copy-link"
    const val DEFAULT_DEVELOPER_PLAYLIST_URI = "spotify:playlist:07laFTXaeXgG9ikqzI2VOs"
    const val DEFAULT_DEVELOPER_PLAYLIST_NAME = "Yadu Favourite Mix"
    const val SPOTIFY_PACKAGE_NAME = "com.spotify.music"
    const val REDIRECT_URI = "yadu://spotify-callback"
}

enum class SpotifyConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class SpotifyPlaylistParseResult(
    val isValid: Boolean,
    val playlistId: String = "",
    val playlistUri: String = "",
    val canonicalUrl: String = "",
    val originalInput: String = "",
    val errorMessage: String = ""
)

object SpotifyPlaylistParser {
    private val HTTPS_PLAYLIST_REGEX = Regex(
        """^https://open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?playlist/([A-Za-z0-9]{15,32})(?:\?[^#\s]*)?/?$"""
    )
    private val URI_PLAYLIST_REGEX = Regex(
        """^spotify:playlist:([A-Za-z0-9]{15,32})$"""
    )

    fun parseAndValidatePlaylist(rawInput: String): SpotifyPlaylistParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return SpotifyPlaylistParseResult(
                isValid = false,
                originalInput = trimmed,
                errorMessage = "Please enter a valid Spotify playlist URL or URI."
            )
        }

        HTTPS_PLAYLIST_REGEX.matchEntire(trimmed)?.let { match ->
            val id = match.groupValues[1]
            return SpotifyPlaylistParseResult(
                isValid = true,
                playlistId = id,
                playlistUri = "spotify:playlist:$id",
                canonicalUrl = trimmed,
                originalInput = trimmed
            )
        }

        URI_PLAYLIST_REGEX.matchEntire(trimmed)?.let { match ->
            val id = match.groupValues[1]
            return SpotifyPlaylistParseResult(
                isValid = true,
                playlistId = id,
                playlistUri = "spotify:playlist:$id",
                canonicalUrl = "https://open.spotify.com/playlist/$id",
                originalInput = trimmed
            )
        }

        return SpotifyPlaylistParseResult(
            isValid = false,
            originalInput = trimmed,
            errorMessage = "Invalid Spotify playlist link. Use https://open.spotify.com/playlist/{id} or spotify:playlist:{id}."
        )
    }
}

enum class SpotifyVoiceAction {
    PLAY_FAVOURITE_PLAYLIST,
    RESUME_MUSIC,
    PAUSE_MUSIC,
    STOP_MUSIC,
    NEXT_SONG,
    PREVIOUS_SONG,
    SHUFFLE_PLAYLIST
}

object SpotifyIntentParser {
    fun detectVoiceAction(rawInput: String): SpotifyVoiceAction? {
        val lower = rawInput
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .replace(Regex("[.?!।,]+$"), "")
            .trim()
        if (lower.isEmpty()) return null

        // Explicit YouTube requests stay routed to YouTube search
        if (Regex("""\b(youtube|you\s*tube|yt)\b""").containsMatchIn(lower)) {
            return null
        }

        // Next song / track
        if (
            Regex("""^(?:play\s+)?(?:the\s+)?next\s+(?:song|track|music|gaana)$""").matches(lower) ||
            Regex("""\b(?:agla\s+(?:gaana|gana|song)|next\s+(?:song|track))\b""").containsMatchIn(lower)
        ) {
            return SpotifyVoiceAction.NEXT_SONG
        }

        // Previous song / track
        if (
            Regex("""^(?:play\s+)?(?:the\s+)?(?:previous|prev|last)\s+(?:song|track|music|gaana)$""").matches(lower) ||
            Regex("""\b(?:pichhla\s+(?:gaana|gana|song)|pichla\s+(?:gaana|gana)|previous\s+(?:song|track))\b""").containsMatchIn(lower)
        ) {
            return SpotifyVoiceAction.PREVIOUS_SONG
        }

        // Shuffle playlist
        if (
            Regex("""\bshuffle\s+(?:my\s+)?(?:favourite\s+|favorite\s+|spotify\s+)?(?:playlist|music|songs?|gaane)\b""").containsMatchIn(lower)
        ) {
            return SpotifyVoiceAction.SHUFFLE_PLAYLIST
        }

        // Pause music
        if (
            Regex("""^(?:pause|ruk|roko)\s+(?:the\s+)?(?:music|song|songs|gaana|gana|spotify|playback)$""").matches(lower) ||
            Regex("""\b(?:music|gaana|gana|spotify)\s+(?:pause|band)\s*(?:karo|kardo|kar\s+do)?$""").matches(lower)
        ) {
            return if (lower.contains("band")) SpotifyVoiceAction.STOP_MUSIC else SpotifyVoiceAction.PAUSE_MUSIC
        }

        // Stop music
        if (
            Regex("""^(?:stop|band\s+karo)\s+(?:the\s+)?(?:music|song|songs|gaana|gana|spotify|playlist)$""").matches(lower) ||
            Regex("""^(?:gaana|gana|music)\s+band\s+karo$""").matches(lower)
        ) {
            return SpotifyVoiceAction.STOP_MUSIC
        }

        // Resume music
        if (
            Regex("""^(?:resume|continue|unpause)\s+(?:the\s+)?(?:music|song|songs|gaana|spotify|playlist)$""").matches(lower) ||
            Regex("""^(?:music|gaana)\s+(?:resume|dobara\s+chalao)$""").matches(lower)
        ) {
            return SpotifyVoiceAction.RESUME_MUSIC
        }

        // Play favourite playlist / Spotify / music (EN + HI/Hinglish)
        val explicitFavouritePlaylist = Regex(
            """\b(?:play|start|chalao|chalu\s+karo|baja\s+do|bajao|sunao)\b.*\b(?:favourite|favorite|spotify|playlist|gaane|gane|gaana|music|songs?)\b"""
        ).containsMatchIn(lower) || Regex(
            """\b(?:mere|meri|mera|my)\s+(?:favourite|favorite|spotify)\s+(?:gaane|gane|playlist|songs?)\s*(?:chalao|play\s+karo|baja\s+do|bajao|play)?\b"""
        ).containsMatchIn(lower) || Regex(
            """^(?:gaane\s+baja\s+do|music\s+play\s+karo|music\s+chalao|play\s+music|yadu\s+music\s+chalao|start\s+my\s+favourite\s+songs|play\s+my\s+favourite\s+playlist|play\s+my\s+spotify\s+playlist|mere\s+favourite\s+gaane\s+chalao|meri\s+spotify\s+playlist\s+play\s+karo|mera\s+favourite\s+playlist\s+chalao)$"""
        ).matches(lower)

        if (explicitFavouritePlaylist) {
            // Avoid intercepting "play <artist name> song on spotify/generic" unless it actually refers to playlist/music/favourite/songs
            val asksSpecificArtist = Regex(
                """^play\s+(?!my\b|favourite\b|favorite\b|spotify\b|music\b|the\s+music\b|songs?\b|gaane\b)[a-z]+\s+.*\b(song|gaana)\b"""
            ).containsMatchIn(lower)
            if (!asksSpecificArtist) {
                return SpotifyVoiceAction.PLAY_FAVOURITE_PLAYLIST
            }
        }

        return null
    }
}

data class SpotifyPlaybackSnapshot(
    val userId: String = "default",
    val playlistUrl: String = "",
    val playlistUri: String = "",
    val playlistId: String = "",
    val playlistName: String = "",
    val isDefaultPlaylist: Boolean = false,
    val isEnabled: Boolean = true,
    val connectionStatus: SpotifyConnectionStatus = SpotifyConnectionStatus.DISCONNECTED,
    val spotifyInstalled: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrackTitle: String = "",
    val currentTrackArtist: String = "",
    val isShuffled: Boolean = false,
    val statusMessage: String = ""
)

data class SpotifyCommandOutcome(
    val success: Boolean,
    val displayText: String,
    val speechText: String,
    val intentTag: String = "spotify_music",
    val requiresInstallPrompt: Boolean = false,
    val requiresConnectPrompt: Boolean = false,
    val requiresPlaylistPrompt: Boolean = false
)

interface SpotifyBridge {
    val stateFlow: StateFlow<SpotifyPlaybackSnapshot>
    fun setActiveUser(userId: String)
    fun isSpotifyInstalled(): Boolean
    fun savePlaylistUrl(userId: String, rawUrl: String, isDefault: Boolean = false): SpotifyCommandOutcome
    fun setDefaultPlaylistEnabled(userId: String, enabled: Boolean): SpotifyCommandOutcome
    fun removePlaylist(userId: String): SpotifyCommandOutcome
    fun disconnect(userId: String): SpotifyCommandOutcome
    fun testPlaylist(userId: String): SpotifyCommandOutcome
    fun handleVoiceAction(userId: String, action: SpotifyVoiceAction, isOnline: Boolean): SpotifyCommandOutcome
}
