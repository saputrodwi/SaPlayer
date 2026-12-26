package com.saplayer.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.saplayer.app.data.artwork.ArtworkMetadata
import com.saplayer.app.data.library.LibraryRepository
import com.saplayer.app.data.lyrics.LyricsRepository
import com.saplayer.app.data.settings.LyricsSettingsRepository
import com.saplayer.app.data.settings.PlaybackSessionRepository
import com.saplayer.app.domain.LyricsRules
import com.saplayer.app.domain.QueueRules
import com.saplayer.app.domain.model.LyricsLoadResult
import com.saplayer.app.domain.model.LyricsSearchResult
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import com.saplayer.app.domain.model.OnlineLyricsOutcome
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.toArtworkRef
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val sleepTimerController: SleepTimerController,
    private val libraryRepository: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val lyricsSettingsRepository: LyricsSettingsRepository,
    private val playbackSessionRepository: PlaybackSessionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerController.state

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controllerReady = CompletableDeferred<MediaController?>()
    private var positionTicker: Job? = null
    private var libraryCollector: Job? = null
    private var lyricsSettingsCollector: Job? = null
    private var connectStarted = false
    private var favoriteUris: Set<String> = emptySet()
    private var librarySongsByUri: Map<String, Song> = emptyMap()
    private var lyricsLoadJob: Job? = null
    private var lyricsSearchJob: Job? = null
    private var lyricsManualSearchJob: Job? = null
    private var loadedLyricsUri: String? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncState(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update { it.copy(failure = error.toFailure()) }
        }
    }

    /**
     * Connects to [PlaybackService] on demand. The root UI calls this after its first frame so
     * binding the media session and creating ExoPlayer never delays the library screen.
     */
    fun connect() {
        if (connectStarted) return
        connectStarted = true
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (controllerFuture !== future) return@addListener
                try {
                    val connectedController = future.get()
                    controller = connectedController
                    connectedController.addListener(playerListener)
                    syncState(connectedController)
                    controllerReady.complete(connectedController)
                } catch (e: Exception) {
                    controllerReady.complete(null)
                    _uiState.update { it.copy(failure = PlayerFailure.CONNECTION) }
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
        positionTicker = viewModelScope.launch {
            while (isActive) {
                val activeController = controller
                if (activeController != null && activeController.isPlaying) {
                    syncPosition(activeController)
                }
                delay(POSITION_TICK_MS)
            }
        }
        libraryCollector = viewModelScope.launch {
            libraryRepository.songs
                .map { songs ->
                    val songsByUri = HashMap<String, Song>(songs.size)
                    val favorites = HashSet<String>()
                    for (song in songs) {
                        songsByUri[song.uri] = song
                        if (song.isFavorite) favorites.add(song.uri)
                    }
                    songsByUri to favorites
                }
                .flowOn(Dispatchers.Default)
                .collect { (songsByUri, favorites) ->
                    librarySongsByUri = songsByUri
                    favoriteUris = favorites
                    _uiState.update { state ->
                        val currentUri = state.currentItem?.mediaId
                        state.copy(
                            isCurrentFavorite = currentUri != null && currentUri in favorites,
                            artworkRef = currentUri?.let {
                                songsByUri[it]?.toArtworkRef()
                            },
                        )
                    }
                }
        }
        lyricsSettingsCollector = viewModelScope.launch {
            var previousSettings: LyricsSettings? = null
            lyricsSettingsRepository.settings.collect { settings ->
                val previous = previousSettings
                previousSettings = settings
                _lyricsState.update { it.copy(settings = settings) }
                val onlinePrefsChanged = previous != null && (
                    previous.onlineEnabled != settings.onlineEnabled ||
                        previous.autoSearch != settings.autoSearch ||
                        previous.wifiOnly != settings.wifiOnly
                    )
                if (onlinePrefsChanged) {
                    val currentUri = _lyricsState.value.songUri
                    if (currentUri != null) loadLyrics(currentUri, force = true)
                }
            }
        }
    }

    private suspend fun awaitController(): MediaController? {
        connect()
        return controllerReady.await()
    }

    /**
     * Runs [action] on the controller once available so taps made during the brief deferred
     * connection still play instead of being dropped.
     */
    private fun withController(action: (MediaController) -> Unit) {
        val activeController = controller
        if (activeController != null) {
            action(activeController)
            return
        }
        connect()
        viewModelScope.launch {
            val connected = controllerReady.await() ?: return@launch
            action(connected)
        }
    }

    fun addAudio(uri: Uri) {
        connect()
        viewModelScope.launch {
            val item = withContext(Dispatchers.IO) { createMediaItem(uri) }
            val activeController = awaitController()
            if (activeController == null) {
                _uiState.update { it.copy(failure = PlayerFailure.CONNECTION) }
                return@launch
            }
            val newIndex = activeController.mediaItemCount
            activeController.addMediaItem(item)
            activeController.seekTo(newIndex, 0L)
            activeController.prepare()
            activeController.play()
        }
    }

    fun playNext(song: Song) {
        enqueueSong(song, playNext = true)
    }

    fun addToQueue(song: Song) {
        enqueueSong(song, playNext = false)
    }

    private fun enqueueSong(song: Song, playNext: Boolean) {
        connect()
        viewModelScope.launch {
            val item = withContext(Dispatchers.Default) { song.toQueueMediaItem() }
            val activeController = awaitController() ?: return@launch
            val index = if (playNext) {
                QueueRules.playNextIndex(
                    itemCount = activeController.mediaItemCount,
                    currentIndex = activeController.currentMediaItemIndex,
                )
            } else {
                activeController.mediaItemCount
            }
            activeController.addMediaItem(index, item)
        }
    }

    fun playSongs(songs: List<Song>, startIndex: Int) {
        playQueue(songs, startIndex, enableShuffle = null)
    }

    fun playSongsShuffled(songs: List<Song>) {
        if (songs.isEmpty()) return
        playQueue(songs, 0, enableShuffle = true)
    }

    private fun playQueue(songs: List<Song>, startIndex: Int, enableShuffle: Boolean?) {
        if (startIndex !in songs.indices) return
        connect()
        viewModelScope.launch {
            val items = withContext(Dispatchers.Default) {
                songs.map { it.toQueueMediaItem() }
            }
            val activeController = awaitController() ?: return@launch
            if (enableShuffle != null) {
                activeController.shuffleModeEnabled = enableShuffle
            }
            activeController.setMediaItems(items, startIndex, 0L)
            activeController.prepare()
            activeController.play()
        }
    }

    fun togglePlayPause() = withController { activeController ->
        val state = activeController.playbackState
        if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
            activeController.seekTo(0L)
            activeController.prepare()
            activeController.play()
            return@withController
        }
        if (activeController.playWhenReady) {
            activeController.pause()
        } else {
            activeController.play()
        }
    }

    fun skipPrevious() = withController { it.seekToPreviousMediaItem() }

    fun skipNext() = withController { it.seekToNextMediaItem() }

    fun playAt(index: Int) = withController { activeController ->
        if (index !in 0 until activeController.mediaItemCount) return@withController
        activeController.seekTo(index, 0L)
        activeController.prepare()
        activeController.play()
    }

    fun removeAt(index: Int) = withController { activeController ->
        if (index !in 0 until activeController.mediaItemCount) return@withController
        activeController.removeMediaItem(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) = withController { activeController ->
        val count = activeController.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) {
            return@withController
        }
        activeController.moveMediaItem(fromIndex, toIndex)
    }

    fun seekToFraction(fraction: Float) = withController { activeController ->
        val duration = activeController.duration
        if (duration > 0L) {
            val target = (duration.toFloat() * fraction.coerceIn(0f, 1f)).toLong()
            activeController.seekTo(target.coerceIn(0L, duration))
            syncPosition(activeController)
        }
    }

    fun seekToPosition(positionMs: Long) = withController { activeController ->
        val duration = activeController.duration
        val target = if (duration > 0L) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        activeController.seekTo(target)
        syncPosition(activeController)
    }

    fun toggleFavorite() = withController { activeController ->
        val uri = activeController.currentMediaItem?.mediaId ?: return@withController
        if (uri !in librarySongsByUri) return@withController
        val target = !_uiState.value.isCurrentFavorite
        _uiState.update { it.copy(isCurrentFavorite = target) }
        viewModelScope.launch {
            libraryRepository.setFavorite(uri, target)
        }
    }

    fun setLyricsFontPercent(percent: Int) {
        val clamped = LyricsRules.clampFontPercent(percent)
        _lyricsState.update { it.copy(settings = it.settings.copy(fontPercent = clamped)) }
        viewModelScope.launch {
            lyricsSettingsRepository.setFontPercent(clamped)
        }
    }

    fun setLyricsOffsetMs(offsetMs: Int) {
        val clamped = LyricsRules.clampOffsetMs(offsetMs)
        _lyricsState.update { it.copy(settings = it.settings.copy(offsetMs = clamped)) }
        viewModelScope.launch {
            lyricsSettingsRepository.setOffsetMs(clamped)
        }
    }

    fun importLyrics(uri: Uri) {
        val songUri = _lyricsState.value.songUri ?: return
        viewModelScope.launch {
            val imported = lyricsRepository.importLyrics(songUri, uri)
            if (imported != null) {
                _lyricsState.update { state ->
                    if (state.songUri == songUri) {
                        state.copy(content = imported, importFailed = false)
                    } else {
                        state
                    }
                }
            } else {
                _lyricsState.update { state ->
                    if (state.songUri == songUri) {
                        state.copy(importFailed = true)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun removeManualLyrics() {
        val songUri = _lyricsState.value.songUri ?: return
        viewModelScope.launch {
            lyricsRepository.clearManualLyrics(songUri)
            if (_lyricsState.value.songUri == songUri) {
                loadLyrics(songUri, force = true)
            }
        }
    }

    fun clearLyricsImportFailure() {
        _lyricsState.update { it.copy(importFailed = false) }
    }

    /** "Search lyrics" / "Search again" action; ignores cached results and asks LRCLIB again. */
    fun searchOnlineLyrics() {
        val songUri = _lyricsState.value.songUri ?: return
        if (_lyricsState.value.isSearchingOnline) return
        lyricsSearchJob?.cancel()
        lyricsSearchJob = viewModelScope.launch {
            val song = libraryRepository.getSong(songUri) ?: return@launch
            _lyricsState.update { state ->
                if (state.songUri == songUri) {
                    state.copy(
                        isSearchingOnline = true,
                        onlineOutcome = null,
                        candidates = emptyList(),
                        debugInfo = null,
                    )
                } else {
                    state
                }
            }
            val result = try {
                lyricsRepository.searchOnline(song)
            } catch (e: Exception) {
                LyricsLoadResult(content = null, online = OnlineLyricsOutcome.ERROR)
            }
            _lyricsState.update { state ->
                if (state.songUri == songUri) {
                    state.copy(
                        content = result.content ?: state.content,
                        isSearchingOnline = false,
                        onlineOutcome = result.online,
                        candidates = result.candidates,
                        debugInfo = result.debug,
                    )
                } else {
                    state
                }
            }
        }
    }

    fun openManualSearch() {
        _lyricsState.update {
            it.copy(
                manualSearchOpen = true,
                manualSearchOutcome = null,
                manualSearchResults = emptyList(),
            )
        }
    }

    fun closeManualSearch() {
        lyricsManualSearchJob?.cancel()
        lyricsManualSearchJob = null
        _lyricsState.update {
            it.copy(
                manualSearchOpen = false,
                isSearchingManual = false,
            )
        }
    }

    fun setManualSearchQuery(query: String) {
        _lyricsState.update {
            it.copy(
                manualSearchQuery = query,
                manualSearchOutcome = null,
                manualSearchResults = emptyList(),
            )
        }
    }

    fun searchManualLyrics() {
        val state = _lyricsState.value
        val songUri = state.songUri ?: return
        val query = state.manualSearchQuery.trim()
        if (query.isEmpty() || state.isSearchingManual) return
        lyricsManualSearchJob?.cancel()
        lyricsManualSearchJob = viewModelScope.launch {
            _lyricsState.update { current ->
                if (current.songUri == songUri) {
                    current.copy(
                        isSearchingManual = true,
                        manualSearchOutcome = null,
                        manualSearchResults = emptyList(),
                    )
                } else {
                    current
                }
            }
            val result = try {
                lyricsRepository.searchManual(query)
            } catch (e: Exception) {
                LyricsSearchResult(
                    candidates = emptyList(),
                    online = OnlineLyricsOutcome.ERROR,
                )
            }
            _lyricsState.update { current ->
                if (current.songUri == songUri) {
                    current.copy(
                        isSearchingManual = false,
                        manualSearchResults = result.candidates,
                        manualSearchOutcome = result.online,
                        debugInfo = result.debug,
                    )
                } else {
                    current
                }
            }
        }
    }

    fun selectLyricsCandidate(candidate: OnlineLyricsCandidate) {
        val songUri = _lyricsState.value.songUri ?: return
        viewModelScope.launch {
            val content = lyricsRepository.selectCandidate(songUri, candidate) ?: return@launch
            _lyricsState.update { state ->
                if (state.songUri == songUri) {
                    state.copy(
                        content = content,
                        onlineOutcome = OnlineLyricsOutcome.FOUND,
                        candidates = emptyList(),
                        manualSearchOpen = false,
                        manualSearchResults = emptyList(),
                        manualSearchOutcome = null,
                        isSearchingManual = false,
                    )
                } else {
                    state
                }
            }
        }
    }

    fun toggleShuffle() = withController { activeController ->
        activeController.setShuffleModeEnabled(!activeController.shuffleModeEnabled)
        syncState(activeController)
    }

    fun cycleRepeatMode() = withController { activeController ->
        val nextMode = activeController.repeatMode.toRepeatMode().next()
        activeController.setRepeatMode(nextMode.toPlayerRepeatMode())
        syncState(activeController)
    }

    fun clearFailure() {
        _uiState.update { it.copy(failure = null) }
    }

    /** Saves the current queue/position synchronously when the Activity finishes (B7b). */
    fun saveSessionBlocking() {
        val activeController = controller
        val snapshot = activeController?.let(PlaybackSessionMapper::snapshot)
        if (snapshot == null) {
            Log.d(
                "PlaybackService",
                "MainActivity finishing no playback session snapshot connected=${activeController != null}",
            )
            return
        }
        val saved = playbackSessionRepository.saveBlocking(snapshot)
        Log.d(
            "PlaybackService",
            "MainActivity finishing saved playback session items=${snapshot.items.size} " +
                "index=${snapshot.currentIndex} positionMs=${snapshot.positionMs} success=$saved",
        )
    }

    fun startSleepTimer(minutes: Int, fadeOutEnabled: Boolean = true) {
        sleepTimerController.startCountdown(minutes, fadeOutEnabled)
    }

    fun stopAfterCurrentTrack(fadeOutEnabled: Boolean = true) {
        sleepTimerController.stopAfterCurrentTrack(fadeOutEnabled)
    }

    fun stopAfterSongs(count: Int, fadeOutEnabled: Boolean = true) {
        sleepTimerController.stopAfterSongs(count, fadeOutEnabled)
    }

    fun cancelSleepTimer() {
        sleepTimerController.cancel()
    }

    override fun onCleared() {
        positionTicker?.cancel()
        positionTicker = null
        libraryCollector?.cancel()
        libraryCollector = null
        lyricsSettingsCollector?.cancel()
        lyricsSettingsCollector = null
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controllerReady.complete(null)
        super.onCleared()
    }

    private fun syncState(player: Player) {
        val count = player.mediaItemCount
        val queue = ArrayList<QueueItem>(count)
        for (index in 0 until count) {
            val item = player.getMediaItemAt(index)
            queue.add(
                QueueItem(
                    mediaId = item.mediaId,
                    title = item.mediaMetadata.title?.toString().orEmpty(),
                    artist = item.mediaMetadata.artist?.toString(),
                ),
            )
        }
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0L).let { current ->
            if (duration > 0L) current.coerceAtMost(duration) else current
        }
        val playState = player.playbackState
        val currentUri = player.currentMediaItem?.mediaId
        val artworkRef = currentUri?.let { librarySongsByUri[it]?.toArtworkRef() }
        loadLyrics(currentUri)
        _uiState.update { state ->
            state.copy(
                isConnected = true,
                queue = queue,
                currentIndex = player.currentMediaItemIndex,
                isPlaying = player.playWhenReady &&
                    (playState == Player.STATE_READY || playState == Player.STATE_BUFFERING),
                isBuffering = playState == Player.STATE_BUFFERING && player.playWhenReady,
                positionMs = position,
                durationMs = duration,
                hasPrevious = player.hasPreviousMediaItem(),
                hasNext = player.hasNextMediaItem(),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toRepeatMode(),
                isCurrentFavorite = currentUri != null && currentUri in favoriteUris,
                artworkRef = artworkRef,
            )
        }
    }

    private fun loadLyrics(uri: String?, force: Boolean = false) {
        if (!force && uri == loadedLyricsUri) return
        loadedLyricsUri = uri
        lyricsLoadJob?.cancel()
        lyricsSearchJob?.cancel()
        lyricsManualSearchJob?.cancel()
        lyricsManualSearchJob = null
        if (uri == null) {
            _lyricsState.update {
                it.copy(
                    songUri = null,
                    content = null,
                    isLoading = false,
                    importFailed = false,
                    isSearchingOnline = false,
                    onlineOutcome = null,
                    candidates = emptyList(),
                    debugInfo = null,
                    manualSearchOpen = false,
                    manualSearchQuery = "",
                    isSearchingManual = false,
                    manualSearchResults = emptyList(),
                    manualSearchOutcome = null,
                )
            }
            return
        }
        lyricsLoadJob = viewModelScope.launch {
            _lyricsState.update {
                it.copy(
                    songUri = uri,
                    content = null,
                    isLoading = true,
                    importFailed = false,
                    isSearchingOnline = false,
                    onlineOutcome = null,
                    candidates = emptyList(),
                    debugInfo = null,
                    manualSearchOpen = false,
                    manualSearchQuery = "",
                    isSearchingManual = false,
                    manualSearchResults = emptyList(),
                    manualSearchOutcome = null,
                )
            }
            val song = libraryRepository.getSong(uri)
            if (song != null) {
                val suggestedQuery = lyricsRepository.suggestedSearchQuery(song)
                _lyricsState.update { state ->
                    if (state.songUri == uri) {
                        state.copy(manualSearchQuery = suggestedQuery)
                    } else {
                        state
                    }
                }
            }
            val result = song?.let { lyricsRepository.loadForSong(it) }
            _lyricsState.update { state ->
                if (state.songUri == uri) {
                    state.copy(
                        content = result?.content,
                        isLoading = false,
                        onlineOutcome = result?.online,
                        candidates = result?.candidates.orEmpty(),
                        debugInfo = result?.debug,
                    )
                } else {
                    state
                }
            }
        }
    }

    private fun syncPosition(player: Player) {
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0L).let { current ->
            if (duration > 0L) current.coerceAtMost(duration) else current
        }
        _uiState.update { it.copy(positionMs = position, durationMs = duration) }
    }

    private fun Song.toQueueMediaItem(): MediaItem {
        val artworkRef = toArtworkRef()
        return MediaItem.Builder()
            .setMediaId(uri)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setExtras(ArtworkMetadata.toExtras(artworkRef))
                    .build(),
            )
            .build()
    }

    private fun createMediaItem(uri: Uri): MediaItem {
        try {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            // Some providers do not offer persistable grants; playback still works for this session.
        }
        val displayName = queryDisplayName(uri)
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: uri.toString()
        val title = displayName.substringBeforeLast('.').ifBlank { displayName }
        return MediaItem.Builder()
            .setMediaId(uri.toString())
            .setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .build()
    }

    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        return appContext.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (columnIndex >= 0) cursor.getString(columnIndex) else null
        }
    }

    private fun PlaybackException.toFailure(): PlayerFailure = when (errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlayerFailure.FILE_NOT_FOUND
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> PlayerFailure.NO_PERMISSION
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
        -> PlayerFailure.UNSUPPORTED_FORMAT
        else -> PlayerFailure.UNKNOWN
    }

    private companion object {
        const val POSITION_TICK_MS = 500L
    }
}
