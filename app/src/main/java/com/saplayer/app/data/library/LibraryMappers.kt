package com.saplayer.app.data.library

import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource

fun SongEntity.toDomain(): Song = Song(
    uri = uri,
    source = if (source == SongSource.SAF.name) SongSource.SAF else SongSource.MEDIASTORE,
    title = title,
    artist = artist,
    album = album,
    folderKey = folderKey,
    displayName = displayName,
    durationMs = durationMs,
    trackNumber = trackNumber,
    year = year,
    dateAddedMs = dateAddedMs,
    sizeBytes = sizeBytes,
    lastModifiedMs = lastModifiedMs,
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs,
    isFavorite = isFavorite,
    genre = genre,
)

fun Song.toEntity(
    isAvailable: Boolean,
    scannedAtMs: Long,
    isPlayable: Boolean = true,
): SongEntity = SongEntity(
    uri = uri,
    source = source.name,
    title = title,
    artist = artist,
    album = album,
    folderKey = folderKey,
    displayName = displayName,
    durationMs = durationMs,
    trackNumber = trackNumber,
    year = year,
    dateAddedMs = dateAddedMs,
    sizeBytes = sizeBytes,
    lastModifiedMs = lastModifiedMs,
    playCount = playCount,
    lastPlayedAtMs = lastPlayedAtMs,
    isAvailable = isAvailable,
    scannedAtMs = scannedAtMs,
    isFavorite = isFavorite,
    isPlayable = isPlayable,
    genre = genre,
)
