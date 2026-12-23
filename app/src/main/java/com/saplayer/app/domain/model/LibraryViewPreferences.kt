package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

/** Primary sort order for the Songs tab (FR-3.3). */
enum class SongSortField {
    TITLE,
    ARTIST,
    ALBUM,
    DATE_ADDED,
    DURATION,
    PLAY_COUNT;

    /** Natural direction when this field is first selected. */
    val defaultDescending: Boolean
        get() = when (this) {
            DATE_ADDED, PLAY_COUNT -> true
            TITLE, ARTIST, ALBUM, DURATION -> false
        }
}

/** Library filter persisted alongside the sort order. */
enum class LibraryFilter {
    ALL,
    FAVORITES,
}

/** List or grid presentation for Albums and Artists tabs (FR-3.4). */
enum class LibraryLayout {
    LIST,
    GRID,
}

/** Cover/tile size preset for album and artist views (FR-3.4). */
enum class ArtworkSize {
    SMALL,
    MEDIUM,
    LARGE,
}

@Immutable
data class LibraryViewPreferences(
    val songSort: SongSortField = SongSortField.TITLE,
    val songSortDescending: Boolean = false,
    val songFilter: LibraryFilter = LibraryFilter.ALL,
    val albumLayout: LibraryLayout = LibraryLayout.LIST,
    val artistLayout: LibraryLayout = LibraryLayout.LIST,
    val artworkSize: ArtworkSize = ArtworkSize.SMALL,
) {
    companion object {
        fun songSortFromStorage(value: String?): SongSortField =
            SongSortField.entries.firstOrNull { it.name == value } ?: SongSortField.TITLE

        fun songFilterFromStorage(value: String?): LibraryFilter =
            LibraryFilter.entries.firstOrNull { it.name == value } ?: LibraryFilter.ALL

        fun layoutFromStorage(value: String?): LibraryLayout =
            LibraryLayout.entries.firstOrNull { it.name == value } ?: LibraryLayout.LIST

        fun artworkSizeFromStorage(value: String?): ArtworkSize =
            ArtworkSize.entries.firstOrNull { it.name == value } ?: ArtworkSize.SMALL
    }
}
