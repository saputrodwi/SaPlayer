package com.saplayer.app.data.library

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val uri: String,
    val source: String,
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
    val playCount: Int,
    val lastPlayedAtMs: Long?,
    val isAvailable: Boolean,
    val scannedAtMs: Long,
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "1") val isPlayable: Boolean = true,
    val genre: String? = null,
)
