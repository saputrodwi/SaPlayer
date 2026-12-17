package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

/** Persisted lyric display preferences (M5). */
@Immutable
data class LyricsSettings(
    val fontPercent: Int = 100,
    val offsetMs: Int = 0,
)
