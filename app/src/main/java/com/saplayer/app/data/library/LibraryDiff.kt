package com.saplayer.app.data.library

data class LibraryDiffResult(
    val toUpsert: List<SongEntity>,
    val missingUris: List<String>,
    val addedCount: Int,
    val updatedCount: Int,
    val removedCount: Int,
)

/**
 * Compares a fresh scan against the stored rows for one source so unchanged tracks are not
 * rewritten and tracks that disappeared are only flagged unavailable.
 */
object LibraryDiff {

    fun compute(existing: List<SongEntity>, scanned: List<SongEntity>): LibraryDiffResult {
        val existingByUri = existing.associateBy { it.uri }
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

        val missing = existing
            .filter { it.isAvailable && it.uri !in seenUris }
            .map { it.uri }

        return LibraryDiffResult(
            toUpsert = toUpsert,
            missingUris = missing,
            addedCount = added,
            updatedCount = updated,
            removedCount = missing.size,
        )
    }

    private fun sameContent(old: SongEntity, normalized: SongEntity): Boolean =
        old.copy(scannedAtMs = normalized.scannedAtMs, isAvailable = true) == normalized
}
