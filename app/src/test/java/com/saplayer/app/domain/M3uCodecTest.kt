package com.saplayer.app.domain

import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import org.junit.Assert.assertEquals
import org.junit.Test

class M3uCodecTest {

    private fun song(
        uri: String,
        title: String,
        artist: String? = "Artist",
        folderKey: String = "Music",
        displayName: String = "${title.lowercase()}.mp3",
        durationMs: Long = 185_000L,
    ) = Song(
        uri = uri,
        source = SongSource.MEDIASTORE,
        title = title,
        artist = artist,
        album = "Album",
        folderKey = folderKey,
        displayName = displayName,
        durationMs = durationMs,
        trackNumber = null,
        year = null,
        dateAddedMs = 0L,
        sizeBytes = 0L,
        lastModifiedMs = 0L,
    )

    @Test
    fun encodesAndParsesExtendedM3u() {
        val songs = listOf(
            song("content://media/1", "Morning Wave", "Artist"),
            song("content://media/2", "Night Drive", artist = null, durationMs = 0L),
        )
        val encoded = M3uCodec.encode(songs)
        val entries = M3uCodec.parse(encoded)
        assertEquals(2, entries.size)
        assertEquals("content://media/1", entries[0].location)
        assertEquals(185_000L, entries[0].durationMs)
        assertEquals("Artist - Morning Wave", entries[0].title)
        assertEquals("content://media/2", entries[1].location)
        assertEquals(0L, entries[1].durationMs)
        assertEquals("Night Drive", entries[1].title)
    }

    @Test
    fun parsesExternalPathsAndMatchesSongs() {
        val songs = listOf(
            song("content://media/10", "Morning Wave", displayName = "Morning Wave.mp3"),
            song("content://media/20", "Night Drive", displayName = "Night Drive.flac"),
        )
        val entries = M3uCodec.parse(
            """
            #EXTM3U
            #EXTINF:180,Somebody - Morning Wave
            /storage/emulated/0/Music/Morning Wave.mp3
            #EXTINF:-1,Night Drive
            file:///storage/emulated/0/Other/night drive.FLAC
            /missing/Unknown.mp3
            """.trimIndent(),
        )
        val matched = M3uCodec.matchSongs(entries, songs)
        assertEquals(listOf("content://media/10", "content://media/20"), matched.map { it.uri })
    }

    @Test
    fun matchesExactContentUriAndAvoidsDuplicates() {
        val songs = listOf(song("content://media/1", "One"))
        val entries = listOf(
            M3uEntry("content://media/1"),
            M3uEntry("content://media/1"),
        )
        assertEquals(1, M3uCodec.matchSongs(entries, songs).size)
    }
}
