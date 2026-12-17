package com.saplayer.app.data.library

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songUri"],
)
data class PlaylistSongEntity(
    val playlistId: Long,
    val songUri: String,
    val position: Int,
    val addedAtMs: Long,
)
