package com.saplayer.app.data.library

data class LibraryDiffResult(
    val toUpsert: List<SongEntity>,
    val missingUris: List<String>,
    val addedCount: Int,
    val updatedCount: Int,
    val removedCount: Int,
)

data class LibraryBatchDiff(
    val toUpsert: List<SongEntity>,
    val addedCount: Int,
    val updatedCount: Int,
)

/**
 * Compares a fresh scan against the stored rows for one source so unchanged tracks are not
 * rewritten and tracks that disappeared are only flagged unavailable.
 */
object LibraryDiff {

    fun compute(existing: List<SongEntity>, scanned: List<SongEntity>): LibraryDiffResult {
        val existingByUri = existing.associateBy { it.uri }
        val batch = computeBatch(existingByUri, scanned)
        val seenUris = HashSet<String>(scanned.size)
        for (song in scanned) {
            seenUris.add(song.uri)
        }

        val missing = existing
            .filter { it.isAvailable && it.uri !in seenUris }
            .map { it.uri }

        return LibraryDiffResult(
            toUpsert = batch.toUpsert,
            missingUris = missing,
            addedCount = batch.addedCount,
            updatedCount = batch.updatedCount,
            removedCount = missing.size,
        )
    }

    /**
     * Compares one scanned batch against stored rows keyed by URI so a long scan can stream rows
     * into Room without waiting for every source and every metadata read to finish.
     */
    fun computeBatch(
        existingByUri: Map<String, SongEntity>,
        scanned: List<SongEntity>,
    ): LibraryBatchDiff {
        val seenUris = HashSet<String>(scanned.size)
        val toUpsert = ArrayList<SongEntity>()
        var added = 0
        var updated = 0

        for (song in scanned) {
            if (!seenUris.add(song.uri)) continue
            val old = existingByUri[song.uri]
            val normalized = song.copy(
                isAvailable = true,
                playCount = old?.playCount ?: song.playCount,
                lastPlayedAtMs = old?.lastPlayedAtMs ?: song.lastPlayedAtMs,
                isFavorite = old?.isFavorite ?: song.isFavorite,
                isPlayable = old?.isPlayable ?: song.isPlayable,
            )
            val contentChanged = old != null && !sameContent(old, normalized)
            val candidate = if (contentChanged) normalized.copy(isPlayable = true) else normalized
            when {
                old == null -> {
                    toUpsert.add(candidate)
                    added += 1
                }

                !old.isAvailable || !sameContent(old, candidate) -> {
                    toUpsert.add(candidate)
                    updated += 1
                }
            }
        }

        return LibraryBatchDiff(
            toUpsert = toUpsert,
            addedCount = added,
            updatedCount = updated,
        )
    }

    private fun sameContent(old: SongEntity, normalized: SongEntity): Boolean =
        old.copy(scannedAtMs = normalized.scannedAtMs, isAvailable = true) == normalized
}
