package com.saplayer.app.data.library

import android.net.Uri
import com.saplayer.app.data.scanner.MediaStoreScanner
import com.saplayer.app.data.scanner.SafScanner
import com.saplayer.app.data.scanner.ScanRules
import com.saplayer.app.domain.MetadataGuesser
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

    suspend fun persistTreeUri(treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        safScanner.persistTreePermission(treeUri)
    }

    suspend fun scanAll(): LibraryScanSummary = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            var added = 0
            var updated = 0
            var removed = 0

            val existingMedia = dao.getBySource(SongSource.MEDIASTORE.name)
            val existingMediaByUri = existingMedia.associateBy { it.uri }
            val mediaKeys = HashSet<String>()
            existingMedia.forEach { mediaKeys.add(dedupeKey(it.folderKey, it.displayName)) }
            val seenMediaUris = HashSet<String>()
            val mediaSongs = mediaStoreScanner.scan { batch ->
                val scannedMedia = ArrayList<SongEntity>(batch.size)
                for (song in batch) {
                    if (!seenMediaUris.add(song.uri)) continue
                    mediaKeys.add(dedupeKey(song.folderKey, song.displayName))
                    scannedMedia.add(song.toEntity(isAvailable = true, scannedAtMs = now))
                }
                if (scannedMedia.isNotEmpty()) {
                    val diff = applyBatch(existingMediaByUri, scannedMedia)
                    added += diff.addedCount
                    updated += diff.updatedCount
                }
            }
            if (mediaSongs != null) {
                val missingMedia = existingMedia
                    .filter { it.isAvailable && it.uri !in seenMediaUris }
                    .map { it.uri }
                markUnavailable(missingMedia)
                removed += missingMedia.size
            }
            mediaSongs?.forEach { mediaKeys.add(dedupeKey(it.folderKey, it.displayName)) }

            val existingSaf = dao.getBySource(SongSource.SAF.name)
            val existingSafByUri = existingSaf.associateBy { it.uri }
            val seenSafUris = HashSet<String>()
            val scannedSafUris = HashSet<String>()
            val safBatch = ArrayList<SongEntity>(SCAN_BATCH_SIZE)

            suspend fun flushSafBatch() {
                if (safBatch.isEmpty()) return
                val diff = applyBatch(existingSafByUri, safBatch.toList())
                added += diff.addedCount
                updated += diff.updatedCount
                safBatch.clear()
            }

            for (doc in safScanner.enumeratePersistedTrees()) {
                val uriString = doc.documentUri.toString()
                if (!seenSafUris.add(uriString)) continue
                if (dedupeKey(doc.folderKey, doc.displayName) in mediaKeys) continue
                val old = existingSafByUri[uriString]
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
                    if (stillAllowed) {
                        scannedSafUris.add(uriString)
                        safBatch.add(old)
                        if (safBatch.size >= SCAN_BATCH_SIZE) flushSafBatch()
                    }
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
                val guessed = MetadataGuesser.guess(
                    rawTitle = metadata?.title,
                    rawArtist = metadata?.artist,
                    displayName = doc.displayName,
                )
                scannedSafUris.add(uriString)
                safBatch.add(
                    SongEntity(
                        uri = uriString,
                        source = SongSource.SAF.name,
                        title = guessed.title,
                        artist = guessed.artist,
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
                        genre = metadata?.genre?.trim()?.takeIf { it.isNotEmpty() },
                    ),
                )
                if (safBatch.size >= SCAN_BATCH_SIZE) flushSafBatch()
            }
            flushSafBatch()

            val missingSaf = existingSaf
                .filter { it.isAvailable && it.uri !in scannedSafUris }
                .map { it.uri }
            markUnavailable(missingSaf)
            removed += missingSaf.size

            LibraryScanSummary(added = added, updated = updated, removed = removed)
        }
    }

    private suspend fun applyBatch(
        existingByUri: Map<String, SongEntity>,
        scanned: List<SongEntity>,
    ): LibraryBatchDiff {
        val diff = LibraryDiff.computeBatch(existingByUri, scanned)
        if (diff.toUpsert.isNotEmpty()) {
            diff.toUpsert.chunked(UPSERT_CHUNK).forEach { chunk -> dao.upsertAll(chunk) }
        }
        return diff
    }

    private suspend fun markUnavailable(uris: List<String>) {
        if (uris.isEmpty()) return
        uris.chunked(UPDATE_CHUNK).forEach { chunk -> dao.markUnavailable(chunk) }
    }

    private fun dedupeKey(folderKey: String, displayName: String): String {
        val folder = folderKey.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
        val file = displayName.trim().lowercase(Locale.ROOT)
        return if (folder.isEmpty()) file else "$folder/$file"
    }

    private companion object {
        const val UPSERT_CHUNK = 400
        const val UPDATE_CHUNK = 400
        const val SCAN_BATCH_SIZE = 50
    }
}
