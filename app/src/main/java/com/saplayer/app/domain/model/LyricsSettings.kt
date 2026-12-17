package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

/** Persisted lyric display and online lookup preferences. */
@Immutable
data class LyricsSettings(
    val fontPercent: Int = 100,
    val offsetMs: Int = 0,
    val onlineEnabled: Boolean = false,
    val wifiOnly: Boolean = false,
    val autoSearch: Boolean = false,
    val privacyAcknowledged: Boolean = false,
)
