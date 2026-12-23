package com.saplayer.app.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saplayer.app.R
import com.saplayer.app.data.library.LibraryRepository
import com.saplayer.app.data.library.PlaylistRepository
import com.saplayer.app.data.settings.LibraryViewPreferencesRepository
import com.saplayer.app.data.work.LibraryScanScheduler
import com.saplayer.app.domain.LibraryOrganizer
import com.saplayer.app.domain.PlaylistOrganizer
import com.saplayer.app.domain.model.ArtworkSize
import com.saplayer.app.domain.model.AutoPlaylist
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.LibraryLayout
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSortField
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: LibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val scheduler: LibraryScanScheduler,
    private val viewPreferencesRepository: LibraryViewPreferencesRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val scanning = MutableStateFlow(false)
    private val failure = MutableStateFlow<LibraryFailure?>(null)
    private var scanJob: Job? = null
    private var pendingRescan = false
    private var pendingFullRescan = false
    private var lastPermissionGranted: Boolean? = null
    private var hasScannedOnOpen = false
    private var periodicScanScheduled = false

    private val failureAndPreferences = combine(
        failure,
        viewPreferencesRepository.preferences,
    ) { currentFailure, preferences -> currentFailure to preferences }

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.songs,
        playlistRepository.playlists,
        query,
        scanning,
        failureAndPreferences,
    ) { songs, playlists, currentQuery, isScanning, controls ->
        val currentFailure = controls.first
        val preferences = controls.second
        val querySongs = LibraryOrganizer.sortSongs(
            songs = LibraryOrganizer.filterSongs(songs, currentQuery),
            sort = preferences.songSort,
            descending = preferences.songSortDescending,
        )
        LibraryUiState(
            query = currentQuery,
            songs = LibraryOrganizer.applyFilter(querySongs, preferences.songFilter),
            querySongs = querySongs,
            allSongs = songs,
            songSort = preferences.songSort,
            songSortDescending = preferences.songSortDescending,
            songFilter = preferences.songFilter,
            albumLayout = preferences.albumLayout,
            artistLayout = preferences.artistLayout,
            artworkSize = preferences.artworkSize,
            albums = LibraryOrganizer.groupAlbums(querySongs),
            artists = LibraryOrganizer.groupArtists(querySongs),
            genres = LibraryOrganizer.groupGenres(querySongs),
            folders = LibraryOrganizer.buildFolderTree(querySongs),
            playlists = playlists,
            favoriteSongs = PlaylistOrganizer.songsFor(AutoPlaylist.FAVORITES, songs),
            recentlyAddedSongs = PlaylistOrganizer.songsFor(AutoPlaylist.RECENTLY_ADDED, songs),
            mostPlayedSongs = PlaylistOrganizer.songsFor(AutoPlaylist.MOST_PLAYED, songs),
            recentlyPlayedSongs = PlaylistOrganizer.songsFor(AutoPlaylist.RECENTLY_PLAYED, songs),
            totalSongCount = songs.size,
            isScanning = isScanning,
            failure = currentFailure,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STATE_TTL_MS),
        initialValue = LibraryUiState(),
    )

    fun setQuery(value: String) {
        query.value = value
    }

    fun setSongSort(sort: SongSortField) {
        viewModelScope.launch {
            viewPreferencesRepository.setSongSort(sort)
        }
    }

    fun setSongSortDescending(descending: Boolean) {
        viewModelScope.launch {
            viewPreferencesRepository.setSongSortDescending(descending)
        }
    }

    fun setSongFilter(filter: LibraryFilter) {
        viewModelScope.launch {
            viewPreferencesRepository.setSongFilter(filter)
        }
    }

    fun setAlbumLayout(layout: LibraryLayout) {
        viewModelScope.launch {
            viewPreferencesRepository.setAlbumLayout(layout)
        }
    }

    fun setArtistLayout(layout: LibraryLayout) {
        viewModelScope.launch {
            viewPreferencesRepository.setArtistLayout(layout)
        }
    }

    fun setArtworkSize(size: ArtworkSize) {
        viewModelScope.launch {
            viewPreferencesRepository.setArtworkSize(size)
        }
    }

    /**
     * Called when the library screen starts or the audio permission state changes.
     * Scans once on open (SAF folders work without the audio permission) and again
     * when permission is granted so MediaStore tracks show up immediately.
     */
    fun onLibraryStarted(hasAudioPermission: Boolean) {
        if (!periodicScanScheduled) {
            periodicScanScheduled = true
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    scheduler.schedulePeriodic()
                } catch (e: Exception) {
                    // Periodic background scans are optional; the manual scan still works.
                }
            }
        }
        val permissionChanged = lastPermissionGranted != hasAudioPermission
        lastPermissionGranted = hasAudioPermission
        if (permissionChanged || !hasScannedOnOpen) {
            val shouldScan = hasAudioPermission || !hasScannedOnOpen
            hasScannedOnOpen = true
            if (shouldScan) {
                scanNow()
                return
            }
        }
        // A previous process may have been killed mid-scan; finish it on this open.
        viewModelScope.launch {
            if (scanJob?.isActive == true) return@launch
            val interrupted = try {
                repository.hasInterruptedScan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (interrupted) scanNow()
        }
    }

    /**
     * Manual refresh and startup scans always re-read every file and metadata tag, not just
     * new or changed files.
     */
    fun scanNow() {
        requestScan(forceFullRescan = true)
    }

    private fun requestScan(forceFullRescan: Boolean) {
        if (scanJob?.isActive == true) {
            pendingRescan = true
            pendingFullRescan = pendingFullRescan || forceFullRescan
            return
        }
        pendingRescan = false
        pendingFullRescan = false
        scanJob = viewModelScope.launch {
            scanning.value = true
            try {
                var fullRescan = forceFullRescan
                do {
                    pendingRescan = false
                    pendingFullRescan = false
                    repository.scanAll(forceFullRescan = fullRescan)
                    fullRescan = pendingFullRescan
                } while (pendingRescan)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure.value = LibraryFailure.SCAN_FAILED
            } finally {
                scanning.value = false
            }
        }
    }

    fun addFolder(treeUri: Uri) {
        viewModelScope.launch {
            if (repository.persistTreeUri(treeUri)) {
                scanNow()
            } else {
                failure.value = LibraryFailure.FOLDER_ACCESS
            }
        }
    }

    fun setFavorite(song: Song, favorite: Boolean) {
        viewModelScope.launch {
            repository.setFavorite(song.uri, favorite)
        }
    }

    fun createPlaylist(name: String, addSongUri: String? = null) {
        viewModelScope.launch {
            playlistRepository.createPlaylist(name, addSongUri)
        }
    }

    fun renamePlaylist(id: Long, name: String) {
        viewModelScope.launch {
            playlistRepository.renamePlaylist(id, name)
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(id)
        }
    }

    fun addSongToPlaylist(playlistId: Long, songUri: String) {
        viewModelScope.launch {
            playlistRepository.addSongToPlaylist(playlistId, songUri)
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songs: List<Song>) {
        viewModelScope.launch {
            playlistRepository.addSongsToPlaylist(playlistId, songs.map { it.uri })
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songUri: String) {
        viewModelScope.launch {
            playlistRepository.removeSongFromPlaylist(playlistId, songUri)
        }
    }

    fun reorderPlaylist(playlistId: Long, orderedUris: List<String>) {
        viewModelScope.launch {
            playlistRepository.reorderPlaylist(playlistId, orderedUris)
        }
    }

    fun importPlaylist(uri: Uri) {
        viewModelScope.launch {
            val fallbackName = appContext.getString(R.string.playlist_import_default_name)
            val id = playlistRepository.importFromUri(uri, fallbackName)
            if (id <= 0L) {
                failure.value = LibraryFailure.PLAYLIST_IMPORT_FAILED
            }
        }
    }

    fun exportPlaylist(uri: Uri, songs: List<Song>) {
        viewModelScope.launch {
            if (!playlistRepository.exportToUri(uri, songs)) {
                failure.value = LibraryFailure.PLAYLIST_EXPORT_FAILED
            }
        }
    }

    fun clearFailure() {
        failure.value = null
    }

    private companion object {
        const val STATE_TTL_MS = 5_000L
    }
}
