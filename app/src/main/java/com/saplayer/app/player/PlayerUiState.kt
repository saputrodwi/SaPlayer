package com.saplayer.app.player

import androidx.compose.runtime.Immutable
import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.domain.model.LyricsContent
import com.saplayer.app.domain.model.LyricsDebugInfo
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import com.saplayer.app.domain.model.OnlineLyricsOutcome

@Immutable
data class QueueItem(
    val mediaId: String,
    val title: String,
    val artist: String?,
)

enum class RepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

enum class PlayerFailure {
    CONNECTION,
    FILE_NOT_FOUND,
    NO_PERMISSION,
    UNSUPPORTED_FORMAT,
    UNKNOWN,
}

@Immutable
data class LyricsUiState(
    val songUri: String? = null,
    val content: LyricsContent? = null,
    val settings: LyricsSettings = LyricsSettings(),
    val isLoading: Boolean = false,
    val importFailed: Boolean = false,
    val isSearchingOnline: Boolean = false,
    val onlineOutcome: OnlineLyricsOutcome? = null,
    val candidates: List<OnlineLyricsCandidate> = emptyList(),
    val debugInfo: LyricsDebugInfo? = null,
    val manualSearchOpen: Boolean = false,
    val manualSearchQuery: String = "",
    val isSearchingManual: Boolean = false,
    val manualSearchResults: List<OnlineLyricsCandidate> = emptyList(),
    val manualSearchOutcome: OnlineLyricsOutcome? = null,
)

@Immutable
data class PlayerUiState(
    val isConnected: Boolean = false,
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isCurrentFavorite: Boolean = false,
    val artworkRef: ArtworkRef? = null,
    val failure: PlayerFailure? = null,
) {
    val currentItem: QueueItem? get() = queue.getOrNull(currentIndex)

    val progress: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
