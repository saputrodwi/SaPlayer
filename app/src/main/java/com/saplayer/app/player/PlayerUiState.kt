package com.saplayer.app.player

import androidx.compose.runtime.Immutable

@Immutable
data class QueueItem(
    val mediaId: String,
    val title: String,
    val artist: String?,
)

enum class PlayerFailure {
    CONNECTION,
    FILE_NOT_FOUND,
    NO_PERMISSION,
    UNSUPPORTED_FORMAT,
    UNKNOWN,
}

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
    val failure: PlayerFailure? = null,
) {
    val currentItem: QueueItem? get() = queue.getOrNull(currentIndex)
}
