package com.saplayer.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDiffTest {

    private fun entity(
        uri: String = "content://song/1",
        title: String = "Song",
        lastModifiedMs: Long = 100L,
        isAvailable: Boolean = true,
        isPlayable: Boolean = true,
        scannedAtMs: Long = 1_000L,
        genre: String? = null,
    ) = SongEntity(
        uri = uri,
        source = "MEDIASTORE",
        title = title,
        artist = "Artist",
        album = "Album",
        folderKey = "Music",
        displayName = "$title.mp3",
        durationMs = 180_000L,
        trackNumber = 1,
        year = 2026,
        dateAddedMs = 100L,
        sizeBytes = 1_000L,
        lastModifiedMs = lastModifiedMs,
        playCount = 0,
        lastPlayedAtMs = null,
        isAvailable = isAvailable,
        scannedAtMs = scannedAtMs,
        isPlayable = isPlayable,
        genre = genre,
    )

    @Test
    fun compute_addsNewSongsAndUpdatesMissing() {
        val existing = listOf(
            entity(uri = "content://song/1", isAvailable = true),
            entity(uri = "content://song/2", isAvailable = true),
        )
        val scanned = listOf(
            entity(uri = "content://song/1", scannedAtMs = 2_000L),
            entity(uri = "content://song/3", title = "New", scannedAtMs = 2_000L),
        )

        val diff = LibraryDiff.compute(existing, scanned)
        assertEquals(1, diff.addedCount)
        assertEquals(0, diff.updatedCount)
        assertEquals(1, diff.removedCount)
        assertEquals(listOf("content://song/2"), diff.missingUris)
        assertEquals(listOf("content://song/3"), diff.toUpsert.map { it.uri })
    }

    @Test
    fun compute_skipsUnchangedSongsEvenWhenScannedAtDiffers() {
        val old = entity(scannedAtMs = 1_000L)
        val fresh = entity(scannedAtMs = 5_000L)

        val diff = LibraryDiff.compute(listOf(old), listOf(fresh))
        assertTrue(diff.toUpsert.isEmpty())
        assertEquals(0, diff.addedCount)
        assertEquals(0, diff.updatedCount)
        assertEquals(0, diff.removedCount)
    }

    @Test
    fun compute_upsertsChangedMetadata() {
        val old = entity(title = "Old title", scannedAtMs = 1_000L)
        val fresh = entity(title = "New title", scannedAtMs = 2_000L)

        val diff = LibraryDiff.compute(listOf(old), listOf(fresh))
        assertEquals(1, diff.updatedCount)
        assertEquals(1, diff.toUpsert.size)
        assertEquals("New title", diff.toUpsert.single().title)
    }

    @Test
    fun compute_reactivatesPreviouslyUnavailableSongs() {
        val old = entity(isAvailable = false, scannedAtMs = 1_000L)
        val fresh = entity(isAvailable = true, scannedAtMs = 2_000L)

        val diff = LibraryDiff.compute(listOf(old), listOf(fresh))
        assertEquals(1, diff.updatedCount)
        assertTrue(diff.toUpsert.single().isAvailable)
        assertTrue(diff.missingUris.isEmpty())
    }

    @Test
    fun compute_ignoresDuplicatesAndAlreadyUnavailableRows() {
        val existing = listOf(entity(uri = "content://song/1", isAvailable = false))
        val scanned = listOf(
            entity(uri = "content://song/2", title = "A"),
            entity(uri = "content://song/2", title = "A"),
        )

        val diff = LibraryDiff.compute(existing, scanned)
        assertEquals(1, diff.addedCount)
        assertEquals(1, diff.toUpsert.size)
        assertFalse(diff.missingUris.contains("content://song/1"))
    }

    @Test
    fun compute_preservesUnplayableFlagForUnchangedContent() {
        val old = entity(isPlayable = false, scannedAtMs = 1_000L)
        val fresh = entity(isPlayable = true, scannedAtMs = 2_000L)

        val diff = LibraryDiff.compute(listOf(old), listOf(fresh))
        assertTrue(diff.toUpsert.isEmpty())
        assertEquals(0, diff.updatedCount)
    }

    @Test
    fun compute_upsertsChangedGenreAndKeepsPlayableReset() {
        val old = entity(genre = "Rock", isPlayable = false, scannedAtMs = 1_000L)
        val fresh = entity(genre = "Jazz", isPlayable = true, scannedAtMs = 2_000L)

        val diff = LibraryDiff.compute(listOf(old), listOf(fresh))
        assertEquals(1, diff.updatedCount)
        assertEquals("Jazz", diff.toUpsert.single().genre)
        assertTrue(diff.toUpsert.single().isPlayable)
    }

    @Test
    fun compute_retriesUnplayableSongWhenFileChanges() {
        val old = entity(isPlayable = false, lastModifiedMs = 100L, scannedAtMs = 1_000L)
        val fresh = entity(isPlayable = true, lastModifiedMs = 200L, scannedAtMs = 2_000L)

        val diff = LibraryDiff.compute(listOf(old), listOf(fresh))
        assertEquals(1, diff.updatedCount)
        assertTrue(diff.toUpsert.single().isPlayable)
    }
}
