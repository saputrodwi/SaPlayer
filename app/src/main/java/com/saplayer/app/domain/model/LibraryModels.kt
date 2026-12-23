package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class AlbumSummary(
    val key: String,
    val title: String,
    val artist: String?,
    val songCount: Int,
    val durationMs: Long,
    val artworkRef: ArtworkRef? = null,
)

@Immutable
data class ArtistSummary(
    val key: String,
    val name: String,
    val songCount: Int,
    val albumCount: Int,
)

@Immutable
data class GenreSummary(
    val key: String,
    val name: String,
    val songCount: Int,
)

@Immutable
data class FolderNode(
    val name: String,
    val path: String,
    val depth: Int,
    val directSongCount: Int,
    val totalSongCount: Int,
)
