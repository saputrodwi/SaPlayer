package com.saplayer.app.data.artwork

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaMetadata
import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.domain.model.SongSource

/**
 * Carries the library [ArtworkRef] through a [MediaMetadata] so the playback service resolves the
 * exact same artwork cache key as the library, mini player, and Now Playing UI.
 */
object ArtworkMetadata {
    private const val KEY_URI = "com.saplayer.app.artwork.uri"
    private const val KEY_SOURCE = "com.saplayer.app.artwork.source"
    private const val KEY_FOLDER = "com.saplayer.app.artwork.folder"
    private const val KEY_LAST_MODIFIED = "com.saplayer.app.artwork.last_modified"
    private const val KEY_SIZE = "com.saplayer.app.artwork.size"

    fun toExtras(ref: ArtworkRef): Bundle = Bundle().apply {
        putString(KEY_URI, ref.uri)
        putString(KEY_SOURCE, ref.source.name)
        putString(KEY_FOLDER, ref.folderKey)
        putLong(KEY_LAST_MODIFIED, ref.lastModifiedMs)
        putLong(KEY_SIZE, ref.sizeBytes)
    }

    fun refFrom(metadata: MediaMetadata, localUri: Uri?): ArtworkRef? {
        val extras = metadata.extras
        val uri = extras?.getString(KEY_URI)?.takeIf { it.isNotBlank() }
            ?: localUri?.toString()?.takeIf { it.isNotBlank() }
            ?: return null
        val source = extras?.getString(KEY_SOURCE)
            ?.let { name -> SongSource.entries.firstOrNull { it.name == name } }
            ?: SongSource.MEDIASTORE
        return ArtworkRef(
            uri = uri,
            source = source,
            folderKey = extras?.getString(KEY_FOLDER).orEmpty(),
            lastModifiedMs = extras?.getLong(KEY_LAST_MODIFIED, 0L) ?: 0L,
            sizeBytes = extras?.getLong(KEY_SIZE, 0L) ?: 0L,
        )
    }
}
