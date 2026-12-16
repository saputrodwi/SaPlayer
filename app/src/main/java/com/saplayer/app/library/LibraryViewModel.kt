package com.saplayer.app.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saplayer.app.data.library.LibraryRepository
import com.saplayer.app.data.work.LibraryScanScheduler
import com.saplayer.app.domain.LibraryOrganizer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val scheduler: LibraryScanScheduler,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val scanning = MutableStateFlow(false)
    private val failure = MutableStateFlow<LibraryFailure?>(null)
    private var scanJob: Job? = null
    private var pendingRescan = false
    private var lastPermissionGranted: Boolean? = null
    private var hasScannedOnOpen = false

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.songs,
        query,
        scanning,
        failure,
    ) { songs, currentQuery, isScanning, currentFailure ->
        val filtered = LibraryOrganizer.filterSongs(songs, currentQuery)
        LibraryUiState(
            query = currentQuery,
            songs = filtered,
            albums = LibraryOrganizer.groupAlbums(filtered),
            artists = LibraryOrganizer.groupArtists(filtered),
            folders = LibraryOrganizer.buildFolderTree(filtered),
            totalSongCount = songs.size,
            isScanning = isScanning,
            failure = currentFailure,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STATE_TTL_MS),
        initialValue = LibraryUiState(),
    )

    init {
        scheduler.schedulePeriodic()
    }

    fun setQuery(value: String) {
        query.value = value
    }

    /**
     * Called when the library screen starts or the audio permission state changes.
     * Scans once on open (SAF folders work without the audio permission) and again
     * when permission is granted so MediaStore tracks show up immediately.
     */
    fun onLibraryStarted(hasAudioPermission: Boolean) {
        val permissionChanged = lastPermissionGranted != hasAudioPermission
        lastPermissionGranted = hasAudioPermission
        if (permissionChanged || !hasScannedOnOpen) {
            val shouldScan = hasAudioPermission || !hasScannedOnOpen
            hasScannedOnOpen = true
            if (shouldScan) scanNow()
        }
    }

    fun scanNow() {
        if (scanJob?.isActive == true) {
            pendingRescan = true
            return
        }
        scanJob = viewModelScope.launch {
            scanning.value = true
            try {
                do {
                    pendingRescan = false
                    repository.scanAll()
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

    fun clearFailure() {
        failure.value = null
    }

    private companion object {
        const val STATE_TTL_MS = 5_000L
    }
}
