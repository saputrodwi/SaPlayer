package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

enum class SongSource {
    MEDIASTORE,
    SAF,
}

@Immutable
data class Song(
    val uri: String,
    val source: SongSource,
    val title: String,
    val artist: String?,
    val album: String?,
    val folderKey: String,
    val displayName: String,
    val durationMs: Long,
    val trackNumber: Int?,
    val year: Int?,
    val dateAddedMs: Long,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long? = null,
    val isFavorite: Boolean = false,
    val genre: String? = null,
) {
    val folderName: String
        get() = folderKey.substringAfterLast('/').ifBlank { folderKey }
}
