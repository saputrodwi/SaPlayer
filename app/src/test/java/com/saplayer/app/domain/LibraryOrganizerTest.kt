package com.saplayer.app.domain

import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSortField
import com.saplayer.app.domain.model.SongSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryOrganizerTest {

    private fun song(
        uri: String,
        title: String,
        artist: String? = null,
        album: String? = null,
        genre: String? = null,
        folderKey: String = "Music",
        durationMs: Long = 180_000L,
        dateAddedMs: Long = 0L,
        playCount: Int = 0,
        isFavorite: Boolean = false,
    ) = Song(
        uri = uri,
        source = SongSource.MEDIASTORE,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        folderKey = folderKey,
        displayName = "$title.mp3",
        durationMs = durationMs,
        trackNumber = null,
        year = null,
        dateAddedMs = dateAddedMs,
        sizeBytes = 0L,
        lastModifiedMs = 0L,
        playCount = playCount,
        isFavorite = isFavorite,
    )

    @Test
    fun filterSongs_matchesTitleArtistAlbumFolderAndName() {
        val songs = listOf(
            song("1", "Morning Wave", artist = "North", album = "Daily", genre = "Indie", folderKey = "Music/Rock"),
            song("2", "Night Drive", artist = "Ayu", album = "Evening", genre = "Jazz", folderKey = "Music/Jazz"),
            song("3", "Rain", artist = "North", album = "Evening", folderKey = "Ringtones"),
        )

        assertEquals(3, LibraryOrganizer.filterSongs(songs, "  ").size)
        assertEquals(listOf("1"), LibraryOrganizer.filterSongs(songs, "MORNING").map { it.uri })
        assertEquals(listOf("1", "3"), LibraryOrganizer.filterSongs(songs, "north").map { it.uri })
        assertEquals(listOf("2", "3"), LibraryOrganizer.filterSongs(songs, "evening").map { it.uri })
        assertEquals(listOf("2"), LibraryOrganizer.filterSongs(songs, "jazz").map { it.uri })
        assertEquals(listOf("2"), LibraryOrganizer.filterSongs(songs, "night drive").map { it.uri })
        assertEquals(listOf("1"), LibraryOrganizer.filterSongs(songs, "indie").map { it.uri })
    }

    @Test
    fun groupAlbums_countsSongsDurationAndSingleArtist() {
        val songs = listOf(
            song("1", "A", artist = "North", album = "Daily", durationMs = 100_000L),
            song("2", "B", artist = "North", album = "daily", durationMs = 50_000L),
            song("3", "C", artist = null, album = null, durationMs = 20_000L),
            song("4", "D", artist = "Ayu", album = "Mix", durationMs = 10_000L),
            song("5", "E", artist = "Bima", album = "Mix", durationMs = 10_000L),
        )

        val albums = LibraryOrganizer.groupAlbums(songs)
        assertEquals(3, albums.size)
        val daily = albums.first { it.key == "daily" }
        assertEquals("Daily", daily.title)
        assertEquals("North", daily.artist)
        assertEquals(2, daily.songCount)
        assertEquals(150_000L, daily.durationMs)
        assertEquals("1", daily.artworkRef?.uri)
        val unknown = albums.first { it.key.isEmpty() }
        assertEquals("", unknown.title)
        assertEquals(1, unknown.songCount)
        val mix = albums.first { it.key == "mix" }
        assertEquals(null, mix.artist)
        assertEquals(2, mix.songCount)
        assertEquals("4", mix.artworkRef?.uri)
    }

    @Test
    fun groupArtists_countsSongsAndDistinctAlbums() {
        val songs = listOf(
            song("1", "A", artist = "North", album = "Daily"),
            song("2", "B", artist = "north", album = "Night"),
            song("3", "C", artist = "North", album = "Night"),
            song("4", "D", artist = null, album = null),
        )

        val artists = LibraryOrganizer.groupArtists(songs)
        assertEquals(2, artists.size)
        val north = artists.first { it.key == "north" }
        assertEquals("North", north.name)
        assertEquals(3, north.songCount)
        assertEquals(2, north.albumCount)
        val unknown = artists.first { it.key.isEmpty() }
        assertEquals("", unknown.name)
        assertEquals(1, unknown.songCount)
        assertEquals(0, unknown.albumCount)
    }

    @Test
    fun buildFolderTree_ordersHierarchyAndCountsSubtreeTotals() {
        val songs = listOf(
            song("1", "A", folderKey = "Music/Rock"),
            song("2", "B", folderKey = "Music/Rock"),
            song("3", "C", folderKey = "Music/Jazz"),
            song("4", "D", folderKey = "Podcasts"),
            song("5", "E", folderKey = ""),
        )

        val tree = LibraryOrganizer.buildFolderTree(songs)
        assertEquals(
            listOf("", "Music", "Music/Jazz", "Music/Rock", "Podcasts"),
            tree.map { it.path },
        )
        val root = tree.first { it.path == "" }
        assertEquals(0, root.depth)
        assertEquals(1, root.directSongCount)
        assertEquals(1, root.totalSongCount)

        val music = tree.first { it.path == "Music" }
        assertEquals(0, music.depth)
        assertEquals(0, music.directSongCount)
        assertEquals(3, music.totalSongCount)

        val rock = tree.first { it.path == "Music/Rock" }
        assertEquals(1, rock.depth)
        assertEquals(2, rock.directSongCount)
        assertEquals(2, rock.totalSongCount)

        val podcasts = tree.first { it.path == "Podcasts" }
        assertEquals(0, podcasts.depth)
        assertEquals(1, podcasts.totalSongCount)
    }

    @Test
    fun songsInGroupAndFolder_filterCorrectly() {
        val songs = listOf(
            song("1", "A", artist = "North", album = "Daily", folderKey = "Music/Rock"),
            song("2", "B", artist = "North", album = "Night", folderKey = "Music/Rock/Sub"),
            song("3", "C", artist = "Ayu", album = "Daily", folderKey = "Music/Jazz"),
            song("4", "D", artist = null, album = null, folderKey = ""),
        )

        assertEquals(
            listOf("1", "3"),
            LibraryOrganizer.songsInAlbum(songs, LibraryOrganizer.albumKey(songs[0])).map { it.uri },
        )
        assertEquals(
            listOf("1", "2"),
            LibraryOrganizer.songsInArtist(songs, LibraryOrganizer.artistKey(songs[0])).map { it.uri },
        )
        assertEquals(
            listOf("1", "2"),
            LibraryOrganizer.songsInFolder(songs, "Music/Rock").map { it.uri },
        )
        assertEquals(
            listOf("3"),
            LibraryOrganizer.songsInFolder(songs, "Music/Jazz").map { it.uri },
        )
        assertEquals(
            listOf("4"),
            LibraryOrganizer.songsInFolder(songs, "").map { it.uri },
        )
        assertTrue(LibraryOrganizer.songsInFolder(songs, "Missing").isEmpty())
    }

    @Test
    fun applyFilter_keepsAllOrOnlyFavorites() {
        val songs = listOf(
            song("1", "A", isFavorite = true),
            song("2", "B"),
            song("3", "C", isFavorite = true),
        )

        assertEquals(listOf("1", "2", "3"), LibraryOrganizer.applyFilter(songs, LibraryFilter.ALL).map { it.uri })
        assertEquals(listOf("1", "3"), LibraryOrganizer.applyFilter(songs, LibraryFilter.FAVORITES).map { it.uri })
    }

    @Test
    fun sortSongs_supportsAllSixFields() {
        val songs = listOf(
            song(
                uri = "1",
                title = "Bravo",
                artist = "Zed",
                album = "Late",
                durationMs = 200_000L,
                dateAddedMs = 300L,
                playCount = 1,
            ),
            song(
                uri = "2",
                title = "alpha",
                artist = "Ayu",
                album = "Early",
                durationMs = 450_000L,
                dateAddedMs = 100L,
                playCount = 5,
            ),
            song(
                uri = "3",
                title = "Charlie",
                artist = "Mika",
                album = "Late",
                durationMs = 100_000L,
                dateAddedMs = 500L,
                playCount = 3,
            ),
        )

        assertEquals(
            listOf("2", "1", "3"),
            LibraryOrganizer.sortSongs(songs, SongSortField.TITLE).map { it.uri },
        )
        assertEquals(
            listOf("2", "3", "1"),
            LibraryOrganizer.sortSongs(songs, SongSortField.ARTIST).map { it.uri },
        )
        assertEquals(
            listOf("2", "1", "3"),
            LibraryOrganizer.sortSongs(songs, SongSortField.ALBUM).map { it.uri },
        )
        assertEquals(
            listOf("3", "1", "2"),
            LibraryOrganizer.sortSongs(songs, SongSortField.DATE_ADDED).map { it.uri },
        )
        assertEquals(
            listOf("3", "1", "2"),
            LibraryOrganizer.sortSongs(songs, SongSortField.DURATION).map { it.uri },
        )
        assertEquals(
            listOf("2", "3", "1"),
            LibraryOrganizer.sortSongs(songs, SongSortField.PLAY_COUNT).map { it.uri },
        )
    }

    @Test
    fun sortSongs_directionAndTieBreakersAreDeterministic() {
        val songs = listOf(
            song("2", "Same", artist = "Beta", album = "Mix"),
            song("1", "Same", artist = "Alpha", album = "Mix"),
            song("4", "Bravo", artist = "Gamma", album = "Mix"),
            song("3", "Zed", artist = null, album = "Mix"),
        )

        // Blank artist stays last even in descending order.
        assertEquals(
            listOf("4", "2", "1", "3"),
            LibraryOrganizer.sortSongs(songs, SongSortField.ARTIST, descending = true).map { it.uri },
        )
        assertEquals(
            listOf("3", "1", "2", "4"),
            LibraryOrganizer.sortSongs(songs, SongSortField.TITLE, descending = true).map { it.uri },
        )
    }

    @Test
    fun groupGenres_countsSongsSortsNamesAndKeepsUnknownLast() {
        val songs = listOf(
            song("1", "A", genre = "Rock"),
            song("2", "B", genre = "rock"),
            song("3", "C", genre = "Jazz"),
            song("4", "D", genre = null),
            song("5", "E", genre = "  "),
        )

        val genres = LibraryOrganizer.groupGenres(songs)
        assertEquals(3, genres.size)
        assertEquals(listOf("jazz", "rock", ""), genres.map { it.key })
        val rock = genres.first { it.key == "rock" }
        assertEquals("Rock", rock.name)
        assertEquals(2, rock.songCount)
        val unknown = genres.first { it.key.isEmpty() }
        assertEquals("", unknown.name)
        assertEquals(2, unknown.songCount)

        assertEquals(
            listOf("1", "2"),
            LibraryOrganizer.songsInGenre(songs, LibraryOrganizer.genreKey(songs[0])).map { it.uri },
        )
        assertEquals(
            listOf("4", "5"),
            LibraryOrganizer.songsInGenre(songs, "").map { it.uri },
        )
    }
}
