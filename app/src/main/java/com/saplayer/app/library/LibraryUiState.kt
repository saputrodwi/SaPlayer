package com.saplayer.app.library

import androidx.compose.runtime.Immutable
import com.saplayer.app.domain.model.AlbumSummary
import com.saplayer.app.domain.model.ArtworkSize
import com.saplayer.app.domain.model.ArtistSummary
import com.saplayer.app.domain.model.FolderNode
import com.saplayer.app.domain.model.GenreSummary
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.LibraryLayout
import com.saplayer.app.domain.model.Playlist
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSortField

enum class LibraryFailure {
    SCAN_FAILED,
    FOLDER_ACCESS,
    PLAYLIST_IMPORT_FAILED,
    PLAYLIST_EXPORT_FAILED,
}

@Immutable
data class LibraryUiState(
    val query: String = "",
    val songs: List<Song> = emptyList(),
    val querySongs: List<Song> = emptyList(),
    val allSongs: List<Song> = emptyList(),
    val songSort: SongSortField = SongSortField.TITLE,
    val songSortDescending: Boolean = false,
    val songFilter: LibraryFilter = LibraryFilter.ALL,
    val albumLayout: LibraryLayout = LibraryLayout.LIST,
    val artistLayout: LibraryLayout = LibraryLayout.LIST,
    val artworkSize: ArtworkSize = ArtworkSize.SMALL,
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val genres: List<GenreSummary> = emptyList(),
    val folders: List<FolderNode> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favoriteSongs: List<Song> = emptyList(),
    val recentlyAddedSongs: List<Song> = emptyList(),
    val mostPlayedSongs: List<Song> = emptyList(),
    val recentlyPlayedSongs: List<Song> = emptyList(),
    val totalSongCount: Int = 0,
    val isScanning: Boolean = false,
    val failure: LibraryFailure? = null,
)
