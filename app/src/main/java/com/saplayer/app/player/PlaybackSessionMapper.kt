package com.saplayer.app.player

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.saplayer.app.data.artwork.ArtworkMetadata
import com.saplayer.app.domain.model.SavedPlaybackItem
import com.saplayer.app.domain.model.SavedPlaybackSession

/** Converts between the live player queue and the persisted last playback session (FR-4.5). */
internal object PlaybackSessionMapper {

    fun snapshot(player: Player): SavedPlaybackSession? {
        val count = player.mediaItemCount
        if (count <= 0) return null
        val currentPlayerIndex = player.currentMediaItemIndex
        val items = ArrayList<SavedPlaybackItem>(count)
        var mappedCurrentIndex = 0
        var currentItemMapped = false
        for (index in 0 until count) {
            val mediaItem = player.getMediaItemAt(index)
            val metadata = mediaItem.mediaMetadata
            val localUri = mediaItem.localConfiguration?.uri
            val uri = localUri?.toString()?.takeIf { it.isNotBlank() }
                ?: mediaItem.mediaId.takeIf { it.isNotBlank() }
                ?: continue
            val mediaId = mediaItem.mediaId.takeIf { it.isNotBlank() } ?: uri
            if (index == currentPlayerIndex) {
                mappedCurrentIndex = items.size
                currentItemMapped = true
            }
            items.add(
                SavedPlaybackItem(
                    mediaId = mediaId,
                    uri = uri,
                    title = metadata.title?.toString().orEmpty(),
                    artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() },
                    albumTitle = metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                    artworkRef = ArtworkMetadata.refFrom(metadata, localUri),
                ),
            )
        }
        if (items.isEmpty()) return null
        return SavedPlaybackSession(
            items = items,
            currentIndex = mappedCurrentIndex.coerceIn(0, items.lastIndex),
            positionMs = if (currentItemMapped) {
                player.currentPosition.coerceAtLeast(0L)
            } else {
                0L
            },
        )
    }

    fun toMediaItem(item: SavedPlaybackItem): MediaItem {
        val itemUri = item.uri.takeIf { it.isNotBlank() } ?: item.mediaId
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
        if (item.artist != null) {
            metadata.setArtist(item.artist)
        }
        if (item.albumTitle != null) {
            metadata.setAlbumTitle(item.albumTitle)
        }
        item.artworkRef?.let { ref ->
            metadata.setExtras(ArtworkMetadata.toExtras(ref))
        }
        return MediaItem.Builder()
            .setMediaId(item.mediaId.takeIf { it.isNotBlank() } ?: itemUri)
            .setUri(itemUri)
            .setMediaMetadata(metadata.build())
            .build()
    }
}
