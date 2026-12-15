package com.ankityadav.yadu.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyIntegrationTest {

    @Test
    fun validatesDeveloperDefaultPlaylistUrlAndExtractsIdAndUri() {
        val res = SpotifyPlaylistParser.parseAndValidatePlaylist(SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URL)
        assertTrue(res.isValid)
        assertEquals(SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_ID, res.playlistId)
        assertEquals(SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URI, res.playlistUri)

        val uriRes = SpotifyPlaylistParser.parseAndValidatePlaylist(SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_URI)
        assertTrue(uriRes.isValid)
        assertEquals(SpotifyDefaults.DEFAULT_DEVELOPER_PLAYLIST_ID, uriRes.playlistId)
    }

    @Test
    fun rejectsInvalidOrMaliciousNonSpotifyUrls() {
        val invalidInputs = listOf(
            "",
            "https://evil.example.com/playlist/07laFTXaeXgG9ikqzI2VOs",
            "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC",
            "javascript:alert(1)",
            "https://youtube.com/watch?v=abc123"
        )
        invalidInputs.forEach { bad ->
            val res = SpotifyPlaylistParser.parseAndValidatePlaylist(bad)
            assertFalse("Should reject invalid Spotify URL: $bad", res.isValid)
        }
    }

    @Test
    fun recognizesAllEnglishHindiHinglishMusicCommandsAndYieldsToYouTube() {
        val playPhrases = listOf(
            "Play music",
            "Play my favourite playlist",
            "Play my Spotify playlist",
            "Start my favourite songs",
            "Yadu music chalao",
            "Mere favourite gaane chalao",
            "Meri Spotify playlist play karo",
            "Gaane baja do",
            "Music play karo",
            "Mera favourite playlist chalao"
        )
        playPhrases.forEach { cmd ->
            assertEquals("Expected PLAY_FAVOURITE_PLAYLIST for: $cmd",
                SpotifyVoiceAction.PLAY_FAVOURITE_PLAYLIST,
                SpotifyIntentParser.detectVoiceAction(cmd))
        }

        assertEquals(SpotifyVoiceAction.RESUME_MUSIC, SpotifyIntentParser.detectVoiceAction("Resume music"))
        assertEquals(SpotifyVoiceAction.PAUSE_MUSIC, SpotifyIntentParser.detectVoiceAction("Pause music"))
        assertEquals(SpotifyVoiceAction.PAUSE_MUSIC, SpotifyIntentParser.detectVoiceAction("Music pause karo"))
        assertEquals(SpotifyVoiceAction.STOP_MUSIC, SpotifyIntentParser.detectVoiceAction("Stop music"))
        assertEquals(SpotifyVoiceAction.STOP_MUSIC, SpotifyIntentParser.detectVoiceAction("Gaana band karo"))
        assertEquals(SpotifyVoiceAction.NEXT_SONG, SpotifyIntentParser.detectVoiceAction("Next song"))
        assertEquals(SpotifyVoiceAction.NEXT_SONG, SpotifyIntentParser.detectVoiceAction("Agla gaana chalao"))
        assertEquals(SpotifyVoiceAction.PREVIOUS_SONG, SpotifyIntentParser.detectVoiceAction("Previous song"))
        assertEquals(SpotifyVoiceAction.PREVIOUS_SONG, SpotifyIntentParser.detectVoiceAction("Pichhla gaana chalao"))
        assertEquals(SpotifyVoiceAction.SHUFFLE_PLAYLIST, SpotifyIntentParser.detectVoiceAction("Shuffle my playlist"))

        assertNull("YouTube command must not be hijacked by Spotify",
            SpotifyIntentParser.detectVoiceAction("Open YouTube and play Arjit Singh song"))
        assertNull("Devanagari YouTube command must not be hijacked by Spotify",
            SpotifyIntentParser.detectVoiceAction("यूट्यूब पर अरिजीत सिंह का गाना चलाओ"))
        assertNotNull(SpotifyIntentParser.detectVoiceAction("Play music"))

        val devanagariPlay = listOf(
            "प्ले माय फेवरेट सॉन्ग",
            "प्ले माई फेवरेट सॉन्ग",
            "मेरा फेवरेट गाना चलाओ",
            "मेरा पसंदीदा गाना चलाओ",
            "गाना चलाओ",
            "म्यूजिक प्ले करो",
            "स्पॉटिफाई चलाओ"
        )
        devanagariPlay.forEach { cmd ->
            assertEquals("Expected PLAY_FAVOURITE_PLAYLIST for Devanagari: $cmd",
                SpotifyVoiceAction.PLAY_FAVOURITE_PLAYLIST,
                SpotifyIntentParser.detectVoiceAction(cmd))
        }
        assertEquals(SpotifyVoiceAction.PAUSE_MUSIC, SpotifyIntentParser.detectVoiceAction("पॉज म्यूजिक"))
        assertEquals(SpotifyVoiceAction.STOP_MUSIC, SpotifyIntentParser.detectVoiceAction("गाना बंद करो"))
        assertEquals(SpotifyVoiceAction.NEXT_SONG, SpotifyIntentParser.detectVoiceAction("अगला गाना चलाओ"))
        assertEquals(SpotifyVoiceAction.PREVIOUS_SONG, SpotifyIntentParser.detectVoiceAction("पिछला गाना चलाओ"))
        assertEquals(SpotifyVoiceAction.SHUFFLE_PLAYLIST, SpotifyIntentParser.detectVoiceAction("शफल प्लेलिस्ट"))
    }
}
