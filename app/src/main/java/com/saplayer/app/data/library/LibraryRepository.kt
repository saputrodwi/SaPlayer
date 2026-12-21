package com.saplayer.app.data.library

import android.net.Uri
import com.saplayer.app.data.scanner.MediaStoreScanner
import com.saplayer.app.data.scanner.SafScanner
import com.saplayer.app.data.scanner.ScanRules
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LibraryScanSummary(
    val added: Int,
    val updated: Int,
    val removed: Int,
)

@Singleton
class LibraryRepository @Inject constructor(
    private val dao: SongDao,
    private val mediaStoreScanner: MediaStoreScanner,
    private val safScanner: SafScanner,
) {

    val songs: Flow<List<Song>> = dao.observeAvailableSongs().map { entities ->
        entities.map { it.toDomain() }
    }

    private val scanMutex = Mutex()

    suspend fun getSong(uri: String): Song? = dao.getByUri(uri)?.toDomain()

    suspend fun getAvailableSongs(): List<Song> = dao.getAvailableSongs().map { it.toDomain() }

    suspend fun setFavorite(uri: String, isFavorite: Boolean) {
        dao.setFavorite(uri, isFavorite)
    }

    suspend fun recordPlayed(uri: String, playedAtMs: Long = System.currentTimeMillis()) {
        dao.recordPlayed(uri, playedAtMs)
    }

    suspend fun markUnplayable(uri: String) {
        dao.markUnplayable(uri)
    }

    suspend fun persistTreeUri(treeUri: Uri): Boolean = safScanner.persistTreePermission(treeUri)

    suspend fun scanAll(): LibraryScanSummary = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            var added = 0
            var updated = 0
            var removed = 0

            val existingMedia = dao.getBySource(SongSource.MEDIASTORE.name)
            val mediaSongs = mediaStoreScanner.scan()
            if (mediaSongs != null) {
                val scannedMedia = mediaSongs.map {
                    it.toEntity(isAvailable = true, scannedAtMs = now)
                }
                val diff = applyDiff(existingMedia, scannedMedia)
                added += diff.addedCount
                updated += diff.updatedCount
                removed += diff.removedCount
            }

            val mediaKeys = HashSet<String>()
            existingMedia.forEach { mediaKeys.add(dedupeKey(it.folderKey, it.displayName)) }
            mediaSongs?.forEach { mediaKeys.add(dedupeKey(it.folderKey, it.displayName)) }

            val existingSaf = dao.getBySource(SongSource.SAF.name)
            val scannedSaf = buildSafScanned(existingSaf, mediaKeys, now)
            val safDiff = applyDiff(existingSaf, scannedSaf)
            added += safDiff.addedCount
            updated += safDiff.updatedCount
            removed += safDiff.removedCount

            LibraryScanSummary(added = added, updated = updated, removed = removed)
        }
    }

    private suspend fun applyDiff(
        existing: List<SongEntity>,
        scanned: List<SongEntity>,
    ): LibraryDiffResult {
        val diff = LibraryDiff.compute(existing, scanned)
        if (diff.toUpsert.isNotEmpty()) {
            diff.toUpsert.chunked(UPSERT_CHUNK).forEach { chunk -> dao.upsertAll(chunk) }
        }
        if (diff.missingUris.isNotEmpty()) {
            diff.missingUris.chunked(UPDATE_CHUNK).forEach { chunk -> dao.markUnavailable(chunk) }
        }
        return diff
    }

    private fun buildSafScanned(
        existing: List<SongEntity>,
        mediaKeys: Set<String>,
        now: Long,
    ): List<SongEntity> {
        val existingByUri = existing.associateBy { it.uri }
        val docs = safScanner.enumeratePersistedTrees()
        val scanned = ArrayList<SongEntity>(docs.size)
        val seen = HashSet<String>()

        for (doc in docs) {
            val uriString = doc.documentUri.toString()
            if (!seen.add(uriString)) continue
            if (dedupeKey(doc.folderKey, doc.displayName) in mediaKeys) continue
            val old = existingByUri[uriString]
            if (old != null &&
                old.isAvailable &&
                old.sizeBytes == doc.sizeBytes &&
                old.lastModifiedMs == doc.lastModifiedMs
            ) {
                val stillAllowed = ScanRules.shouldInclude(
                    old.folderKey,
                    old.displayName,
                    doc.mimeType,
                    old.durationMs.takeIf { it > 0L },
                )
                if (stillAllowed) scanned.add(old)
                continue
            }
            if (!ScanRules.shouldInclude(doc.folderKey, doc.displayName, doc.mimeType, null)) {
                continue
            }
            val metadata = safScanner.readMetadata(doc.documentUri)
            val durationMs = metadata?.durationMs ?: 0L
            if (!ScanRules.shouldInclude(
                    doc.folderKey,
                    doc.displayName,
                    doc.mimeType,
                    durationMs.takeIf { it > 0L },
                )
            ) {
                continue
            }
            val title = metadata?.title?.trim()?.takeIf { it.isNotEmpty() }
                ?: doc.displayName.substringBeforeLast('.').ifBlank { doc.displayName }
            scanned.add(
                SongEntity(
                    uri = uriString,
                    source = SongSource.SAF.name,
                    title = title,
                    artist = metadata?.artist?.trim()?.takeIf { it.isNotEmpty() },
                    album = metadata?.album?.trim()?.takeIf { it.isNotEmpty() },
                    folderKey = doc.folderKey,
                    displayName = doc.displayName,
                    durationMs = durationMs,
                    trackNumber = null,
                    year = null,
                    dateAddedMs = doc.lastModifiedMs,
                    sizeBytes = doc.sizeBytes,
                    lastModifiedMs = doc.lastModifiedMs,
                    playCount = old?.playCount ?: 0,
                    lastPlayedAtMs = old?.lastPlayedAtMs,
                    isAvailable = true,
                    scannedAtMs = now,
                    isFavorite = old?.isFavorite ?: false,
                ),
            )
        }
        return scanned
    }

    private fun dedupeKey(folderKey: String, displayName: String): String {
        val folder = folderKey.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
        val file = displayName.trim().lowercase(Locale.ROOT)
        return if (folder.isEmpty()) file else "$folder/$file"
    }

    private companion object {
        const val UPSERT_CHUNK = 400
        const val UPDATE_CHUNK = 400
    }
}
