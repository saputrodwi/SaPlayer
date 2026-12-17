package com.saplayer.app.domain

import com.saplayer.app.domain.model.AutoPlaylist
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistOrganizerTest {

    private fun song(
        uri: String,
        title: String,
        favorite: Boolean = false,
        dateAddedMs: Long = 0L,
        playCount: Int = 0,
        lastPlayedAtMs: Long? = null,
    ) = Song(
        uri = uri,
        source = SongSource.MEDIASTORE,
        title = title,
        artist = "Artist",
        album = "Album",
        folderKey = "Music",
        displayName = "$uri.mp3",
        durationMs = 180_000L,
        trackNumber = null,
        year = null,
        dateAddedMs = dateAddedMs,
        sizeBytes = 0L,
        lastModifiedMs = 0L,
        playCount = playCount,
        lastPlayedAtMs = lastPlayedAtMs,
        isFavorite = favorite,
    )

    @Test
    fun buildsAutoPlaylists() {
        val songs = listOf(
            song("1", "Beta", favorite = true, dateAddedMs = 100L, playCount = 2, lastPlayedAtMs = 500L),
            song("2", "Alpha", favorite = true, dateAddedMs = 300L, playCount = 0, lastPlayedAtMs = null),
            song("3", "Gamma", dateAddedMs = 200L, playCount = 5, lastPlayedAtMs = 900L),
        )
        assertEquals(
            listOf("2", "1"),
            PlaylistOrganizer.songsFor(AutoPlaylist.FAVORITES, songs).map { it.uri },
        )
        assertEquals(
            listOf("2", "3", "1"),
            PlaylistOrganizer.songsFor(AutoPlaylist.RECENTLY_ADDED, songs).map { it.uri },
        )
        assertEquals(
            listOf("3", "1"),
            PlaylistOrganizer.songsFor(AutoPlaylist.MOST_PLAYED, songs).map { it.uri },
        )
        assertEquals(
            listOf("3", "1"),
            PlaylistOrganizer.songsFor(AutoPlaylist.RECENTLY_PLAYED, songs).map { it.uri },
        )
    }

    @Test
    fun movesItemsSafely() {
        val uris = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), PlaylistOrganizer.moveItem(uris, 0, 1))
        assertEquals(listOf("b", "c", "a"), PlaylistOrganizer.moveItem(uris, 0, 2))
        assertEquals(uris, PlaylistOrganizer.moveItem(uris, -1, 2))
        assertEquals(uris, PlaylistOrganizer.moveItem(uris, 0, 9))
    }
}
