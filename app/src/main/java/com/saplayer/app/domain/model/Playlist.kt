package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class Playlist(
    val id: Long,
    val name: String,
    val songs: List<Song>,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    val songCount: Int get() = songs.size
}

enum class AutoPlaylist {
    FAVORITES,
    RECENTLY_ADDED,
    MOST_PLAYED,
    RECENTLY_PLAYED,
}
