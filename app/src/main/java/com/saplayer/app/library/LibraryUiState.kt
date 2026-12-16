package com.saplayer.app.library

import androidx.compose.runtime.Immutable
import com.saplayer.app.domain.model.AlbumSummary
import com.saplayer.app.domain.model.ArtistSummary
import com.saplayer.app.domain.model.FolderNode
import com.saplayer.app.domain.model.Song

enum class LibraryFailure {
    SCAN_FAILED,
    FOLDER_ACCESS,
}

@Immutable
data class LibraryUiState(
    val query: String = "",
    val songs: List<Song> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val folders: List<FolderNode> = emptyList(),
    val totalSongCount: Int = 0,
    val isScanning: Boolean = false,
    val failure: LibraryFailure? = null,
)
