package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrclibProtocolTest {

    private val query = LyricsQuery(
        title = "Bohemian Rhapsody",
        artist = "Queen",
        album = "A Night at the Opera",
        durationSeconds = 355,
    )

    @Test
    fun buildsEncodedGetUrl() {
        assertEquals(
            "https://lrclib.net/api/get" +
                "?track_name=Bohemian+Rhapsody" +
                "&artist_name=Queen" +
                "&album_name=A+Night+at+the+Opera" +
                "&duration=355",
            LrclibProtocol.buildGetUrl(query),
        )
    }

    @Test
    fun encodesSpecialCharacters() {
        val url = LrclibProtocol.buildGetUrl(
            query.copy(title = "Rock & Roll", artist = "AC/DC", album = "\u00c4"),
        )
        assertTrue(url.contains("track_name=Rock+%26+Roll"))
        assertTrue(url.contains("artist_name=AC%2FDC"))
        assertTrue(url.contains("album_name=%C3%84"))
    }

    @Test
    fun roundsDurationToNearestSecond() {
        assertEquals(356L, LrclibProtocol.durationSeconds(355_600L))
        assertEquals(355L, LrclibProtocol.durationSeconds(355_400L))
        assertEquals(1L, LrclibProtocol.durationSeconds(500L))
        assertEquals(0L, LrclibProtocol.durationSeconds(0L))
    }

    @Test
    fun prefersSyncedLyricsThenPlain() {
        assertEquals("synced", LrclibProtocol.pickLyrics("synced", "plain", false))
        assertEquals("plain", LrclibProtocol.pickLyrics("  ", "plain", false))
        assertNull(LrclibProtocol.pickLyrics(null, null, false))
        assertNull(LrclibProtocol.pickLyrics("synced", "plain", true))
    }

    @Test
    fun normalizesYouTubeTitleAndTopicArtist() {
        assertEquals(
            "Raiso Ngapusi 2",
            LrclibProtocol.normalizeTitle("Raiso Ngapusi 2 (feat. Ervinsof)"),
        )
        assertEquals(
            "Raiso Ngapusi 2",
            LrclibProtocol.normalizeTitle("  Raiso   Ngapusi 2 [Official Audio] (Official Video)  "),
        )
        assertEquals(
            "Song Name",
            LrclibProtocol.normalizeTitle("Song Name (ft. Guest)"),
        )
        assertEquals("Tekomlaku", LrclibProtocol.normalizeArtist("Tekomlaku - Topic"))
        assertEquals("Tekomlaku", LrclibProtocol.normalizeArtist("Tekomlaku - topic "))
        assertEquals("A Night at the Opera", LrclibProtocol.normalizeAlbum("  A  Night at the Opera "))
        assertEquals("", LrclibProtocol.normalizeArtist("   "))
    }

    @Test
    fun cacheKeyIgnoresCaseAndSurroundingSpaces() {
        assertEquals(
            query.cacheKey,
            query.copy(
                title = "  bohemian rhapsody ",
                artist = "QUEEN",
                album = "a night at the opera",
            ).cacheKey,
        )
        assertNotEquals(query.cacheKey, query.copy(album = "Other").cacheKey)
    }
}
