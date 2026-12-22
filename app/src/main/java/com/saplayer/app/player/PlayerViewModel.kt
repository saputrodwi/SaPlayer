package com.saplayer.app.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
import com.saplayer.app.data.library.LibraryRepository
import com.saplayer.app.data.lyrics.LyricsRepository
import com.saplayer.app.data.settings.LyricsSettingsRepository
import com.saplayer.app.domain.LyricsRules
import com.saplayer.app.domain.QueueRules
import com.saplayer.app.domain.model.LyricsLoadResult
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.OnlineLyricsOutcome
import com.saplayer.app.domain.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerController.state

    private var controller: MediaController? = null
    private val controllerFuture: ListenableFuture<MediaController>
    private val positionTicker: Job
    private var favoriteUris: Set<String> = emptySet()
    private var libraryUris: Set<String> = emptySet()
    private var lyricsLoadJob: Job? = null
    private var lyricsSearchJob: Job? = null
    private var loadedLyricsUri: String? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncState(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update { it.copy(failure = error.toFailure()) }
        }
    }

    init {
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java),
        )
        controllerFuture = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture.addListener(
            {
                try {
                    val connectedController = controllerFuture.get()
                    controller = connectedController
                    connectedController.addListener(playerListener)
                    syncState(connectedController)
                } catch (e: Exception) {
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
        viewModelScope.launch {
            libraryRepository.songs.collect { songs ->
                libraryUris = songs.map { it.uri }.toSet()
                favoriteUris = songs.filter { it.isFavorite }.map { it.uri }.toSet()
                _uiState.update { state ->
                    val currentUri = state.currentItem?.mediaId
                    state.copy(
                        isCurrentFavorite = currentUri != null && currentUri in favoriteUris,
                    )
                }
            }
        }
        viewModelScope.launch {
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

    fun addAudio(uri: Uri) {
        viewModelScope.launch {
            val item = withContext(Dispatchers.IO) { createMediaItem(uri) }
            val activeController = controller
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
        val activeController = controller
        if (activeController == null) {
            _uiState.update { it.copy(failure = PlayerFailure.CONNECTION) }
            return
        }
        viewModelScope.launch {
            val item = withContext(Dispatchers.Default) { song.toQueueMediaItem() }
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
        viewModelScope.launch {
            val items = withContext(Dispatchers.Default) {
                songs.map { it.toQueueMediaItem() }
            }
            val activeController = controller
            if (activeController == null) {
                _uiState.update { it.copy(failure = PlayerFailure.CONNECTION) }
                return@launch
            }
            if (enableShuffle != null) {
                activeController.shuffleModeEnabled = enableShuffle
            }
            activeController.setMediaItems(items, startIndex, 0L)
            activeController.prepare()
            activeController.play()
        }
    }

    fun togglePlayPause() {
        val activeController = controller ?: return
        val state = activeController.playbackState
        if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
            activeController.seekTo(0L)
            activeController.prepare()
            activeController.play()
            return
        }
        if (activeController.playWhenReady) {
            activeController.pause()
        } else {
            activeController.play()
        }
    }

    fun skipPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun playAt(index: Int) {
        val activeController = controller ?: return
        if (index !in 0 until activeController.mediaItemCount) return
        activeController.seekTo(index, 0L)
        activeController.prepare()
        activeController.play()
    }

    fun removeAt(index: Int) {
        val activeController = controller ?: return
        if (index !in 0 until activeController.mediaItemCount) return
        activeController.removeMediaItem(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val activeController = controller ?: return
        val count = activeController.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) {
            return
        }
        activeController.moveMediaItem(fromIndex, toIndex)
    }

    fun seekToFraction(fraction: Float) {
        val activeController = controller ?: return
        val duration = activeController.duration
        if (duration > 0L) {
            val target = (duration.toFloat() * fraction.coerceIn(0f, 1f)).toLong()
            activeController.seekTo(target.coerceIn(0L, duration))
            syncPosition(activeController)
        }
    }

    fun seekToPosition(positionMs: Long) {
        val activeController = controller ?: return
        val duration = activeController.duration
        val target = if (duration > 0L) {
            positionMs.coerceIn(0L, duration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        activeController.seekTo(target)
        syncPosition(activeController)
    }

    fun toggleFavorite() {
        val activeController = controller ?: return
        val uri = activeController.currentMediaItem?.mediaId ?: return
        if (uri !in libraryUris) return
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

    /** Manual "Search lyrics" action; ignores cached negative results and asks LRCLIB again. */
    fun searchOnlineLyrics() {
        val songUri = _lyricsState.value.songUri ?: return
        if (_lyricsState.value.isSearchingOnline) return
        lyricsSearchJob?.cancel()
        lyricsSearchJob = viewModelScope.launch {
            val song = libraryRepository.getSong(songUri) ?: return@launch
            _lyricsState.update { state ->
                if (state.songUri == songUri) {
                    state.copy(isSearchingOnline = true, onlineOutcome = null)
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
                    )
                } else {
                    state
                }
            }
        }
    }

    fun toggleShuffle() {
        val activeController = controller ?: return
        activeController.setShuffleModeEnabled(!activeController.shuffleModeEnabled)
        syncState(activeController)
    }

    fun cycleRepeatMode() {
        val activeController = controller ?: return
        val nextMode = activeController.repeatMode.toRepeatMode().next()
        activeController.setRepeatMode(nextMode.toPlayerRepeatMode())
        syncState(activeController)
    }

    fun clearFailure() {
        _uiState.update { it.copy(failure = null) }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerController.startCountdown(minutes)
    }

    fun stopAfterCurrentTrack() {
        sleepTimerController.stopAfterCurrentTrack()
    }

    fun stopAfterSongs(count: Int) {
        sleepTimerController.stopAfterSongs(count)
    }

    fun cancelSleepTimer() {
        sleepTimerController.cancel()
    }

    override fun onCleared() {
        positionTicker.cancel()
        controller?.removeListener(playerListener)
        controller = null
        MediaController.releaseFuture(controllerFuture)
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
            )
        }
    }

    private fun Int.toRepeatMode(): RepeatMode = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }

    private fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun loadLyrics(uri: String?, force: Boolean = false) {
        if (!force && uri == loadedLyricsUri) return
        loadedLyricsUri = uri
        lyricsLoadJob?.cancel()
        lyricsSearchJob?.cancel()
        if (uri == null) {
            _lyricsState.update {
                it.copy(
                    songUri = null,
                    content = null,
                    isLoading = false,
                    importFailed = false,
                    isSearchingOnline = false,
                    onlineOutcome = null,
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
                )
            }
            val song = libraryRepository.getSong(uri)
            val result = song?.let { lyricsRepository.loadForSong(it) }
            _lyricsState.update { state ->
                if (state.songUri == uri) {
                    state.copy(
                        content = result?.content,
                        isLoading = false,
                        onlineOutcome = result?.online,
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

    private fun Song.toQueueMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(uri)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .build(),
        )
        .build()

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
