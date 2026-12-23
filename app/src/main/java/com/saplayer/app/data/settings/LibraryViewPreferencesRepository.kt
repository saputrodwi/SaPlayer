package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.saplayer.app.domain.model.ArtworkSize
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.LibraryLayout
import com.saplayer.app.domain.model.LibraryViewPreferences
import com.saplayer.app.domain.model.SongSortField
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Persists library filter, sort, and layout preferences in the shared settings DataStore (FR-3.3–3.4). */
@Singleton
class LibraryViewPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val preferences: Flow<LibraryViewPreferences> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val sort = LibraryViewPreferences.songSortFromStorage(prefs[KEY_SONG_SORT])
            LibraryViewPreferences(
                songSort = sort,
                songSortDescending = prefs[KEY_SONG_SORT_DESCENDING] ?: sort.defaultDescending,
                songFilter = LibraryViewPreferences.songFilterFromStorage(prefs[KEY_FILTER]),
                albumLayout = LibraryViewPreferences.layoutFromStorage(prefs[KEY_ALBUM_LAYOUT]),
                artistLayout = LibraryViewPreferences.layoutFromStorage(prefs[KEY_ARTIST_LAYOUT]),
                artworkSize = LibraryViewPreferences.artworkSizeFromStorage(prefs[KEY_ARTWORK_SIZE]),
            )
        }

    suspend fun setSongSort(sort: SongSortField) {
        dataStore.edit { prefs ->
            prefs[KEY_SONG_SORT] = sort.name
            prefs[KEY_SONG_SORT_DESCENDING] = sort.defaultDescending
        }
    }

    suspend fun setSongSortDescending(descending: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SONG_SORT_DESCENDING] = descending
        }
    }

    suspend fun setSongFilter(filter: LibraryFilter) {
        dataStore.edit { prefs ->
            prefs[KEY_FILTER] = filter.name
        }
    }

    suspend fun setAlbumLayout(layout: LibraryLayout) {
        dataStore.edit { prefs ->
            prefs[KEY_ALBUM_LAYOUT] = layout.name
        }
    }

    suspend fun setArtistLayout(layout: LibraryLayout) {
        dataStore.edit { prefs ->
            prefs[KEY_ARTIST_LAYOUT] = layout.name
        }
    }

    suspend fun setArtworkSize(size: ArtworkSize) {
        dataStore.edit { prefs ->
            prefs[KEY_ARTWORK_SIZE] = size.name
        }
    }

    private companion object {
        val KEY_SONG_SORT = stringPreferencesKey("library_song_sort")
        val KEY_SONG_SORT_DESCENDING = booleanPreferencesKey("library_song_sort_descending")
        val KEY_FILTER = stringPreferencesKey("library_filter")
        val KEY_ALBUM_LAYOUT = stringPreferencesKey("library_album_layout")
        val KEY_ARTIST_LAYOUT = stringPreferencesKey("library_artist_layout")
        val KEY_ARTWORK_SIZE = stringPreferencesKey("library_artwork_size")
    }
}
