package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

/**
 * Identifies the local source for cover artwork. The cache key changes when the file changes so
 * stale cached covers are not reused after an edit or replacement.
 */
@Immutable
data class ArtworkRef(
    val uri: String,
    val source: SongSource = SongSource.MEDIASTORE,
    val folderKey: String = "",
    val lastModifiedMs: Long = 0L,
    val sizeBytes: Long = 0L,
) {
    val cacheKey: String
        get() = "$CACHE_VERSION|$uri|${source.name}|$lastModifiedMs|$sizeBytes"

    companion object {
        /** Bump whenever cached thumbnails change format or cropping behavior. */
        const val CACHE_VERSION = 2
    }
}

fun Song.toArtworkRef(): ArtworkRef = ArtworkRef(
    uri = uri,
    source = source,
    folderKey = folderKey,
    lastModifiedMs = lastModifiedMs,
    sizeBytes = sizeBytes,
)
