package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsQuery
import com.saplayer.app.domain.model.OnlineLyricsCandidate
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
    @Test
    fun buildsFallbackPlanInOrderAndEncodesSearchQueries() {
        val plan = LrclibProtocol.buildPlan(query)
        assertEquals(5, plan.size)
        assertEquals(
            listOf(
                LrclibRequestKind.GET_WITH_ALBUM,
                LrclibRequestKind.GET_WITHOUT_ALBUM,
                LrclibRequestKind.SEARCH_TRACK,
                LrclibRequestKind.SEARCH_QUERY,
                LrclibRequestKind.SEARCH_TITLE,
            ),
            plan.map { it.kind },
        )
        assertTrue(plan[0].url.contains("album_name=A+Night+at+the+Opera"))
        assertTrue(!plan[1].url.contains("album_name="))
        assertEquals(
            "https://lrclib.net/api/search?track_name=Bohemian+Rhapsody&artist_name=Queen",
            LrclibProtocol.buildSearchTrackUrl(query),
        )
        assertEquals(
            "https://lrclib.net/api/search?q=Bohemian+Rhapsody+Queen",
            LrclibProtocol.buildSearchQueryUrl(query),
        )
        assertEquals(
            "https://lrclib.net/api/search?q=Bohemian+Rhapsody",
            LrclibProtocol.buildSearchTitleUrl(query),
        )
        assertEquals(
            "https://lrclib.net/api/search?q=Bohemian+Rhapsody+Queen",
            LrclibProtocol.buildSearchTextUrl("  Bohemian Rhapsody Queen  "),
        )
        assertEquals(
            "Bohemian Rhapsody Queen",
            LrclibProtocol.manualSearchQuery("Bohemian Rhapsody", "Queen"),
        )
        assertEquals(
            listOf(LrclibRequestKind.SEARCH_TITLE),
            LrclibProtocol.buildPlan(query.copy(artist = "")).map { it.kind },
        )
        val special = query.copy(title = "Rock & Roll", artist = "AC/DC")
        assertTrue(LrclibProtocol.buildSearchTrackUrl(special).contains("track_name=Rock+%26+Roll"))
        assertTrue(LrclibProtocol.buildSearchQueryUrl(special).contains("q=Rock+%26+Roll+AC%2FDC"))
    }

    @Test
    fun picksClosestDurationThenMostSimilarTitleWithinTolerance() {
        val query = LyricsQuery(
            title = "Raiso Ngapusi 2",
            artist = "Tekomlaku",
            album = "Raiso Ngapusi 2",
            durationSeconds = 340,
        )
        fun candidate(
            id: Long,
            title: String = "Raiso Ngapusi 2",
            duration: Long,
            synced: Boolean = true,
        ) = OnlineLyricsCandidate(
            id = id,
            title = title,
            artist = "Tekomlaku",
            album = "Raiso Ngapusi 2",
            durationSeconds = duration,
            lyrics = "lyrics-$id",
            synced = synced,
        )
        val candidates = listOf(
            candidate(id = 1, title = "Raiso Ngapusi 2", duration = 350),
            candidate(id = 2, title = "Raiso Ngapusi 2 (Live)", duration = 340),
            candidate(id = 3, title = "Raiso Ngapusi 2", duration = 343),
            candidate(id = 4, title = "Raiso Ngapusi 2", duration = 340, synced = false),
            candidate(id = 5, title = "Raiso Ngapusi 2", duration = 340, synced = true),
            candidate(id = 6, title = "Other Song", duration = 341),
        )

        val picked = LrclibProtocol.pickSearchCandidate(query, candidates)
        assertEquals(5L, picked?.id)
        assertTrue(
            LrclibProtocol.titleSimilarity("Raiso Ngapusi 2", "Raiso Ngapusi 2") >
                LrclibProtocol.titleSimilarity("Other Song", "Raiso Ngapusi 2"),
        )
        assertEquals(
            listOf(5L, 4L, 2L, 6L),
            LrclibProtocol.searchCandidatesWithin(query, candidates, 2L).map { it.id },
        )
        assertEquals(
            listOf(5L, 4L, 2L, 6L, 3L, 1L),
            LrclibProtocol.searchCandidatesWithin(query, candidates, 10L).map { it.id },
        )
    }

}
