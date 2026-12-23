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

@Immutable
data class LibraryViewPreferences(
    val songSort: SongSortField = SongSortField.TITLE,
    val songSortDescending: Boolean = false,
    val songFilter: LibraryFilter = LibraryFilter.ALL,
) {
    companion object {
        fun songSortFromStorage(value: String?): SongSortField =
            SongSortField.entries.firstOrNull { it.name == value } ?: SongSortField.TITLE

        fun songFilterFromStorage(value: String?): LibraryFilter =
            LibraryFilter.entries.firstOrNull { it.name == value } ?: LibraryFilter.ALL
    }
}
