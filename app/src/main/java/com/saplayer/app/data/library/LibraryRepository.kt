package com.saplayer.app.data.library

import android.net.Uri
import com.saplayer.app.data.scanner.MediaStoreScanner
import com.saplayer.app.data.scanner.SafScanner
import com.saplayer.app.data.scanner.ScanRules
import com.saplayer.app.domain.MetadataDefaults
import com.saplayer.app.domain.MetadataGuesser
import com.saplayer.app.domain.model.LibraryScanSkipReason
import com.saplayer.app.domain.model.LibraryScanSummary
import com.saplayer.app.domain.model.LibrarySkippedFile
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

@Singleton
class LibraryRepository @Inject constructor(
    private val dao: SongDao,
    private val mediaStoreScanner: MediaStoreScanner,
    private val safScanner: SafScanner,
    private val scanStatusRepository: LibraryScanStatusRepository,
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

    suspend fun hasInterruptedScan(): Boolean = scanStatusRepository.hasInterruptedScan()

    suspend fun scanAll(forceFullRescan: Boolean = false): LibraryScanSummary =
        scanMutex.withLock {
            scanStatusRepository.markScanStarted()
            val summary = withContext(Dispatchers.IO) {
                performScan(forceFullRescan)
            }
            scanStatusRepository.markScanCompleted(summary)
            summary
        }

    private suspend fun performScan(forceFullRescan: Boolean): LibraryScanSummary =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            var added = 0
            var updated = 0
            var removed = 0
            var mediaStoreRead = 0
            var saved = 0
            var skipped = 0
            val skippedFiles = ArrayList<LibrarySkippedFile>()
            val skippedByReason = HashMap<LibraryScanSkipReason, Int>()

            fun recordSkip(file: LibrarySkippedFile) {
                skipped += 1
                skippedByReason[file.reason] = (skippedByReason[file.reason] ?: 0) + 1
                if (skippedFiles.size < MAX_SKIPPED_SAMPLES) {
                    skippedFiles.add(file)
                }
            }

            val existingMedia = dao.getBySource(SongSource.MEDIASTORE.name)
            val existingMediaByUri = existingMedia.associateBy { it.uri }
            val existingMediaKeys = HashSet<String>()
            existingMedia.forEach { media ->
                existingMediaKeys.add(dedupeKey(media.folderKey, media.displayName))
            }
            val freshMediaKeys = HashSet<String>()
            val seenMediaUris = HashSet<String>()
            val mediaResult = mediaStoreScanner.scan { batch ->
                val scannedMedia = ArrayList<SongEntity>(batch.size)
                for (song in batch) {
                    if (!seenMediaUris.add(song.uri)) {
                        recordSkip(
                            LibrarySkippedFile(
                                displayName = song.displayName,
                                reason = LibraryScanSkipReason.DUPLICATE,
                                detail = "duplicate MediaStore URI",
                            ),
                        )
                        continue
                    }
                    freshMediaKeys.add(dedupeKey(song.folderKey, song.displayName))
                    scannedMedia.add(song.toEntity(isAvailable = true, scannedAtMs = now))
                }
                if (scannedMedia.isNotEmpty()) {
                    val diff = applyBatch(existingMediaByUri, scannedMedia)
                    added += diff.addedCount
                    updated += diff.updatedCount
                    saved += scannedMedia.size
                }
            }
            mediaStoreRead += mediaResult.rowsRead
            mediaResult.skippedFiles.forEach(::recordSkip)
            val mediaKeys = HashSet<String>()
            if (mediaResult.completed) {
                // Only files returned by the fresh scan can hide an overlapping SAF document.
                mediaKeys.addAll(freshMediaKeys)
                val missingMedia = existingMedia
                    .filter { it.isAvailable && it.uri !in seenMediaUris }
                    .map { it.uri }
                markUnavailable(missingMedia)
                removed += missingMedia.size
            } else {
                // Incomplete scan (no permission): keep stored rows and avoid SAF duplicates.
                mediaKeys.addAll(existingMediaKeys)
                mediaKeys.addAll(freshMediaKeys)
            }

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

            val safEnumeration = safScanner.enumeratePersistedTrees()
            safEnumeration.skippedFiles.forEach(::recordSkip)
            for (doc in safEnumeration.documents) {
                val uriString = doc.documentUri.toString()
                if (!seenSafUris.add(uriString)) {
                    recordSkip(
                        LibrarySkippedFile(
                            displayName = doc.displayName,
                            reason = LibraryScanSkipReason.DUPLICATE,
                            detail = "duplicate SAF URI",
                        ),
                    )
                    continue
                }
                if (dedupeKey(doc.folderKey, doc.displayName) in mediaKeys) {
                    recordSkip(
                        LibrarySkippedFile(
                            displayName = doc.displayName,
                            reason = LibraryScanSkipReason.DUPLICATE,
                            detail = "already in MediaStore",
                        ),
                    )
                    continue
                }
                val old = existingSafByUri[uriString]
                if (!forceFullRescan &&
                    old != null &&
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
                        saved += 1
                        if (safBatch.size >= SCAN_BATCH_SIZE) flushSafBatch()
                    } else {
                        val reason = ScanRules.exclusionReason(
                            old.folderKey,
                            old.displayName,
                            doc.mimeType,
                            old.durationMs.takeIf { it > 0L },
                        ) ?: LibraryScanSkipReason.UNKNOWN
                        recordSkip(LibrarySkippedFile(doc.displayName, reason))
                    }
                    continue
                }
                val metadata = safScanner.readMetadata(doc.documentUri)
                val durationMs = metadata?.durationMs ?: 0L
                val exclusion = ScanRules.exclusionReason(
                    doc.folderKey,
                    doc.displayName,
                    doc.mimeType,
                    durationMs.takeIf { it > 0L },
                )
                if (exclusion != null) {
                    recordSkip(LibrarySkippedFile(doc.displayName, exclusion))
                    continue
                }
                val guessed = MetadataGuesser.guess(
                    rawTitle = metadata?.title,
                    rawArtist = metadata?.artist,
                    displayName = doc.displayName,
                )
                val title = guessed.title.trim().ifBlank {
                    MetadataDefaults.titleFromFileName(doc.displayName).ifBlank {
                        doc.displayName
                    }
                }
                scannedSafUris.add(uriString)
                safBatch.add(
                    SongEntity(
                        uri = uriString,
                        source = SongSource.SAF.name,
                        title = title,
                        artist = MetadataDefaults.artist(guessed.artist),
                        album = MetadataDefaults.cleanTag(metadata?.album),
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
                        genre = MetadataDefaults.genre(metadata?.genre),
                    ),
                )
                saved += 1
                if (safBatch.size >= SCAN_BATCH_SIZE) flushSafBatch()
            }
            flushSafBatch()

            val missingSaf = existingSaf
                .filter { it.isAvailable && it.uri !in scannedSafUris }
                .map { it.uri }
            markUnavailable(missingSaf)
            removed += missingSaf.size

            val summary = LibraryScanSummary(
                mediaStoreRead = mediaStoreRead,
                saved = saved,
                skipped = skipped,
                added = added,
                updated = updated,
                removed = removed,
                skippedFiles = skippedFiles.toList(),
                skippedByReason = skippedByReason.toMap(),
            )
            summary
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
        const val MAX_SKIPPED_SAMPLES = 200
    }
}
