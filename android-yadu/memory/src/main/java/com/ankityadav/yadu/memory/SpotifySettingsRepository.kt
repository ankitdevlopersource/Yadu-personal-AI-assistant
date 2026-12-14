package com.ankityadav.yadu.memory

import android.content.Context
import com.ankityadav.yadu.core.SpotifyConnectionStatus
import com.ankityadav.yadu.core.SpotifyDefaults
import kotlinx.coroutines.flow.Flow

/**
 * Multi-user isolated Room repository for Spotify Favourite Playlist settings.
 * Each user/profile scope owns its independent playlist URL, default toggle, and connection state.
 * The developer's preconfigured playlist is seeded ONLY for the default/developer scope when unset.
 */
class SpotifySettingsRepository(context: Context) {
    private val dao = YaduDatabase.getInstance(context).memoryDao()

    fun observeForUser(userId: String): Flow<SpotifySettingsEntity?> =
        dao.observeSpotifySettings(normalizeUserId(userId))

    suspend fun getOrInitForUser(
        userId: String,
        allowDeveloperPreload: Boolean = isDeveloperDefaultScope(userId)
    ): SpotifySettingsEntity {
        val scope = normalizeUserId(userId)
        val existing = dao.getSpotifySettingsOnce(scope)
        if (existing != null) return existing

        val now = System.currentTimeMillis()
        val seeded = if (allowDeveloperPreload) {
            SpotifySettingsEntity(
                id = "spotify_$scope",
                userId = scope,
                playlistUrl = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URL,
                playlistUri = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URI,
                playlistId = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_ID,
                playlistName = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_NAME,
                isDefault = true,
                isEnabled = true,
                connectionStatus = SpotifyConnectionStatus.DISCONNECTED.name,
                createdAt = now,
                updatedAt = now
            )
        } else {
            SpotifySettingsEntity(
                id = "spotify_$scope",
                userId = scope,
                playlistUrl = "",
                playlistUri = "",
                playlistId = "",
                playlistName = "",
                isDefault = false,
                isEnabled = true,
                connectionStatus = SpotifyConnectionStatus.DISCONNECTED.name,
                createdAt = now,
                updatedAt = now
            )
        }
        dao.upsertSpotifySettings(seeded)
        return seeded
    }

    suspend fun savePlaylist(
        userId: String,
        playlistUrl: String,
        playlistUri: String,
        playlistId: String,
        playlistName: String,
        isDefault: Boolean
    ): SpotifySettingsEntity {
        val current = getOrInitForUser(userId)
        val updated = current.copy(
            playlistUrl = playlistUrl,
            playlistUri = playlistUri,
            playlistId = playlistId,
            playlistName = playlistName.ifBlank { current.playlistName.ifBlank { "My Favourite Playlist" } },
            isDefault = isDefault,
            isEnabled = true,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertSpotifySettings(updated)
        return updated
    }

    suspend fun setDefaultFlag(userId: String, isDefault: Boolean): SpotifySettingsEntity {
        val current = getOrInitForUser(userId)
        val updated = if (isDefault && current.playlistId.isBlank()) {
            current.copy(
                playlistUrl = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URL,
                playlistUri = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URI,
                playlistId = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_ID,
                playlistName = SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_NAME,
                isDefault = true,
                isEnabled = true,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            current.copy(isDefault = isDefault, updatedAt = System.currentTimeMillis())
        }
        dao.upsertSpotifySettings(updated)
        return updated
    }

    suspend fun updateConnectionStatus(
        userId: String,
        status: SpotifyConnectionStatus,
        playlistNameOverride: String? = null
    ): SpotifySettingsEntity {
        val current = getOrInitForUser(userId)
        val updated = current.copy(
            connectionStatus = status.name,
            playlistName = playlistNameOverride?.takeIf { it.isNotBlank() } ?: current.playlistName,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertSpotifySettings(updated)
        return updated
    }

    suspend fun removePlaylist(userId: String): SpotifySettingsEntity {
        val current = getOrInitForUser(userId)
        val updated = current.copy(
            playlistUrl = "",
            playlistUri = "",
            playlistId = "",
            playlistName = "",
            isDefault = false,
            updatedAt = System.currentTimeMillis()
        )
        dao.upsertSpotifySettings(updated)
        return updated
    }

    companion object {
        fun normalizeUserId(userId: String): String =
            userId.trim().ifEmpty { "default" }

        fun isDeveloperDefaultScope(userId: String): Boolean {
            val clean = normalizeUserId(userId).lowercase()
            return clean == "default" || clean == "ankit" || clean == "developer"
        }
    }
}
