package com.saplayer.app.domain

import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.domain.model.SavedPlaybackItem
import com.saplayer.app.domain.model.SavedPlaybackSession
import com.saplayer.app.domain.model.SongSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackSessionCodecTest {

    @Test
    fun roundTripsQueueMetadataPositionAndArtwork() {
        val session = SavedPlaybackSession(
            items = listOf(
                SavedPlaybackItem(
                    mediaId = "content://media/1",
                    uri = "content://media/1",
                    title = "Line 1\nLine 2 | with pipe & unicode ✓",
                    artist = "Artist",
                    albumTitle = "Album",
                    artworkRef = ArtworkRef(
                        uri = "content://media/1",
                        source = SongSource.SAF,
                        folderKey = "tree/primary/Music|folder",
                        lastModifiedMs = 123456789L,
                        sizeBytes = 4096L,
                    ),
                ),
                SavedPlaybackItem(
                    mediaId = "content://media/2",
                    uri = "content://media/2",
                    title = "No artwork",
                ),
            ),
            currentIndex = 1,
            positionMs = 42_500L,
        )

        val encoded = PlaybackSessionCodec.encode(session)

        assertEquals(session, PlaybackSessionCodec.decode(encoded))
    }

    @Test
    fun clampsStoredIndexAndPositionOnDecode() {
        val session = SavedPlaybackSession(
            items = listOf(
                SavedPlaybackItem(
                    mediaId = "content://media/1",
                    uri = "content://media/1",
                    title = "Only track",
                ),
            ),
            currentIndex = 99,
            positionMs = -5_000L,
        )

        val decoded = PlaybackSessionCodec.decode(PlaybackSessionCodec.encode(session))

        assertEquals(0, decoded?.currentIndex ?: -1)
        assertEquals(0L, decoded?.positionMs ?: -1L)
    }

    @Test
    fun rejectsMissingOrCorruptPayloads() {
        assertNull(PlaybackSessionCodec.decode(null))
        assertNull(PlaybackSessionCodec.decode(""))
        assertNull(PlaybackSessionCodec.decode("v1|0|0"))
        assertNull(PlaybackSessionCodec.decode("v2|0|0\n~|~|~"))
        assertNull(PlaybackSessionCodec.decode("v1|0|0\nnot-a-valid-item"))
        assertNull(PlaybackSessionCodec.decode("v1|0|0\n@@@@|~|~|~|~|~|~|~|~|~"))
    }

    @Test
    fun decodesEmptyQueueToNull() {
        val empty = SavedPlaybackSession(items = emptyList(), currentIndex = 0, positionMs = 0L)

        assertNull(PlaybackSessionCodec.decode(PlaybackSessionCodec.encode(empty)))
    }
}
