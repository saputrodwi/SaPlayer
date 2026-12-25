package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

/** One queued media item captured for the persisted last playback session (FR-4.5). */
@Immutable
data class SavedPlaybackItem(
    val mediaId: String,
    val uri: String,
    val title: String,
    val artist: String? = null,
    val albumTitle: String? = null,
    val artworkRef: ArtworkRef? = null,
)

/** Last known queue, current item and playback position restored after the app is closed. */
@Immutable
data class SavedPlaybackSession(
    val items: List<SavedPlaybackItem>,
    val currentIndex: Int,
    val positionMs: Long,
)
