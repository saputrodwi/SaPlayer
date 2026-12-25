package com.saplayer.app.domain

import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.domain.model.SavedPlaybackItem
import com.saplayer.app.domain.model.SavedPlaybackSession
import com.saplayer.app.domain.model.SongSource
import java.util.Base64

/**
 * Encodes the last playback session into one versioned string for DataStore. Fields are
 * URL-safe Base64 tokens separated by `|` so titles containing newlines, pipes, or unicode remain
 * safe to store and parse. Missing or corrupt payloads decode to `null`.
 */
object PlaybackSessionCodec {

    private const val VERSION = "v1"
    private const val HEADER_FIELD_COUNT = 3
    private const val ITEM_FIELD_COUNT = 10
    private const val FIELD_DELIMITER = '|'
    private const val LINE_DELIMITER = '\n'
    private const val EMPTY_FIELD = "~"

    fun encode(session: SavedPlaybackSession): String {
        val header = listOf(
            VERSION,
            session.currentIndex.coerceAtLeast(0).toString(),
            session.positionMs.coerceAtLeast(0L).toString(),
        ).joinToString(FIELD_DELIMITER.toString())
        val items = session.items.joinToString(LINE_DELIMITER.toString()) { item ->
            val artwork = item.artworkRef
            listOf(
                item.mediaId,
                item.uri,
                item.title,
                item.artist.orEmpty(),
                item.albumTitle.orEmpty(),
                artwork?.uri.orEmpty(),
                artwork?.source?.name.orEmpty(),
                artwork?.folderKey.orEmpty(),
                artwork?.lastModifiedMs?.toString().orEmpty(),
                artwork?.sizeBytes?.toString().orEmpty(),
            ).joinToString(FIELD_DELIMITER.toString()) { value -> encodeField(value) }
        }
        return "$header$LINE_DELIMITER$items"
    }

    fun decode(encoded: String?): SavedPlaybackSession? {
        if (encoded.isNullOrEmpty()) return null
        val lineBreak = encoded.indexOf(LINE_DELIMITER)
        if (lineBreak <= 0) return null
        val headerFields = encoded.substring(0, lineBreak).split(FIELD_DELIMITER)
        if (headerFields.size != HEADER_FIELD_COUNT || headerFields[0] != VERSION) return null
        val storedIndex = headerFields[1].toIntOrNull() ?: return null
        val storedPositionMs = headerFields[2].toLongOrNull() ?: return null
        val itemsPart = encoded.substring(lineBreak + 1)
        if (itemsPart.isEmpty()) return null

        val itemLines = itemsPart.split(LINE_DELIMITER)
        val items = ArrayList<SavedPlaybackItem>(itemLines.size)
        for (line in itemLines) {
            if (line.isEmpty()) return null
            val fields = line.split(FIELD_DELIMITER)
            if (fields.size != ITEM_FIELD_COUNT) return null
            val values = ArrayList<String>(ITEM_FIELD_COUNT)
            for (field in fields) {
                values.add(decodeField(field) ?: return null)
            }
            val mediaId = values[0].ifBlank { values[1] }
            val uri = values[1].ifBlank { values[0] }
            if (mediaId.isBlank() || uri.isBlank()) return null
            val artworkUri = values[5]
            val artwork = if (artworkUri.isNotBlank()) {
                ArtworkRef(
                    uri = artworkUri,
                    source = SongSource.entries.firstOrNull { it.name == values[6] }
                        ?: SongSource.MEDIASTORE,
                    folderKey = values[7],
                    lastModifiedMs = values[8].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                    sizeBytes = values[9].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                )
            } else {
                null
            }
            items.add(
                SavedPlaybackItem(
                    mediaId = mediaId,
                    uri = uri,
                    title = values[2],
                    artist = values[3].takeIf { it.isNotEmpty() },
                    albumTitle = values[4].takeIf { it.isNotEmpty() },
                    artworkRef = artwork,
                ),
            )
        }
        if (items.isEmpty()) return null
        return SavedPlaybackSession(
            items = items,
            currentIndex = storedIndex.coerceIn(0, items.lastIndex),
            positionMs = storedPositionMs.coerceAtLeast(0L),
        )
    }

    private fun encodeField(value: String): String =
        if (value.isEmpty()) {
            EMPTY_FIELD
        } else {
            Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.toByteArray(Charsets.UTF_8))
        }

    private fun decodeField(field: String): String? {
        if (field.isEmpty() || field == EMPTY_FIELD) return ""
        return try {
            String(Base64.getUrlDecoder().decode(field), Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
