package com.saplayer.app.domain

import com.saplayer.app.domain.model.ArtworkSize
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.LibraryLayout
import com.saplayer.app.domain.model.LibraryViewPreferences
import com.saplayer.app.domain.model.SongSortField
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryViewPreferencesTest {

    @Test
    fun defaults_useListLayoutAndSmallArtwork() {
        val preferences = LibraryViewPreferences()

        assertEquals(SongSortField.TITLE, preferences.songSort)
        assertEquals(false, preferences.songSortDescending)
        assertEquals(LibraryFilter.ALL, preferences.songFilter)
        assertEquals(LibraryLayout.LIST, preferences.albumLayout)
        assertEquals(LibraryLayout.LIST, preferences.artistLayout)
        assertEquals(ArtworkSize.SMALL, preferences.artworkSize)
    }

    @Test
    fun storageParsing_readsKnownValues() {
        assertEquals(SongSortField.PLAY_COUNT, LibraryViewPreferences.songSortFromStorage("PLAY_COUNT"))
        assertEquals(LibraryFilter.FAVORITES, LibraryViewPreferences.songFilterFromStorage("FAVORITES"))
        assertEquals(LibraryLayout.GRID, LibraryViewPreferences.layoutFromStorage("GRID"))
        assertEquals(ArtworkSize.LARGE, LibraryViewPreferences.artworkSizeFromStorage("LARGE"))
    }

    @Test
    fun storageParsing_fallsBackWhenMissingOrUnknown() {
        assertEquals(SongSortField.TITLE, LibraryViewPreferences.songSortFromStorage(null))
        assertEquals(SongSortField.TITLE, LibraryViewPreferences.songSortFromStorage("BOGUS"))
        assertEquals(LibraryFilter.ALL, LibraryViewPreferences.songFilterFromStorage(null))
        assertEquals(LibraryFilter.ALL, LibraryViewPreferences.songFilterFromStorage("BOGUS"))
        assertEquals(LibraryLayout.LIST, LibraryViewPreferences.layoutFromStorage(null))
        assertEquals(LibraryLayout.LIST, LibraryViewPreferences.layoutFromStorage("BOGUS"))
        assertEquals(ArtworkSize.SMALL, LibraryViewPreferences.artworkSizeFromStorage(null))
        assertEquals(ArtworkSize.SMALL, LibraryViewPreferences.artworkSizeFromStorage("BOGUS"))
    }
}
