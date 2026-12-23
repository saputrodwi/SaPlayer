package com.saplayer.app.data.scanner

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.saplayer.app.domain.MetadataDefaults
import com.saplayer.app.domain.MetadataGuesser
import com.saplayer.app.domain.model.LibraryScanSkipReason
import com.saplayer.app.domain.model.LibrarySkippedFile
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

@Singleton
@Suppress("DEPRECATION")
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    data class ScanResult(
        val completed: Boolean,
        val rowsRead: Int,
        val skippedFiles: List<LibrarySkippedFile>,
    )

    /**
     * Returns completed = false when audio permission is missing or revoked so stored rows are
     * not marked missing. [onBatch] receives chunks while the cursor is still scanning so the
     * library can fill progressively instead of waiting for every volume to finish.
     */
    suspend fun scan(onBatch: suspend (List<Song>) -> Unit = {}): ScanResult {
        if (!AudioPermissions.hasAudioPermission(context)) {
            return ScanResult(completed = false, rowsRead = 0, skippedFiles = emptyList())
        }
        val stats = ScanStats()
        for (collection in collections()) {
            try {
                queryCollection(collection, onBatch, stats)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                return ScanResult(
                    completed = false,
                    rowsRead = stats.rowsRead,
                    skippedFiles = stats.skippedFiles.toList(),
                )
            } catch (e: Exception) {
                // Skip a volume that cannot be queried and keep scanning the others, but
                // leave the scan incomplete so stored rows from this volume stay available.
                stats.failed = true
                stats.skip(
                    displayName = collection.label,
                    reason = LibraryScanSkipReason.READ_ERROR,
                    detail = e.message ?: e.javaClass.simpleName,
                )
            }
        }
        return ScanResult(
            completed = !stats.failed,
            rowsRead = stats.rowsRead,
            skippedFiles = stats.skippedFiles.toList(),
        )
    }

    private data class AudioCollection(
        val uri: Uri,
        val volume: String?,
        val label: String,
    )

    private fun collections(): List<AudioCollection> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.getExternalVolumeNames(context).map { volume ->
                AudioCollection(
                    uri = MediaStore.Audio.Media.getContentUri(volume),
                    volume = volume,
                    label = volume,
                )
            }
        } else {
            listOf(
                AudioCollection(
                    uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    volume = null,
                    label = "MediaStore",
                ),
            )
        }

    private suspend fun queryCollection(
        collection: AudioCollection,
        onBatch: suspend (List<Song>) -> Unit,
        stats: ScanStats,
    ) {
        val collectionUri = collection.uri
        val genreByAudioId = loadGenresByAudioId(collection)
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.RELATIVE_PATH
        } else {
            MediaStore.Audio.Media.DATA
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            pathColumn,
        )

        val batch = ArrayList<Song>(SCAN_BATCH_SIZE)
        val cursor = try {
            context.contentResolver.query(collectionUri, projection, null, null, null)
        } catch (e: Exception) {
            stats.failed = true
            stats.skip(
                displayName = collection.label,
                reason = LibraryScanSkipReason.READ_ERROR,
                detail = e.message ?: e.javaClass.simpleName,
            )
            return
        }
        if (cursor == null) {
            stats.failed = true
            stats.skip(
                displayName = collection.label,
                reason = LibraryScanSkipReason.READ_ERROR,
                detail = "query returned null",
            )
            return
        }
        cursor.use { cursor ->
            val reader = AudioRowReader(cursor)
            while (cursor.moveToNext()) {
                stats.rowsRead += 1
                val id = reader.longOrNull(MediaStore.Audio.Media._ID)
                val displayName = reader.string(MediaStore.Audio.Media.DISPLAY_NAME)
                    ?.trim()
                    .orEmpty()
                if (id == null) {
                    stats.skip(
                        displayName = displayName.ifEmpty { "audio row ${stats.rowsRead}" },
                        reason = LibraryScanSkipReason.READ_ERROR,
                        detail = "missing audio id",
                    )
                    continue
                }
                if (displayName.isEmpty()) {
                    stats.skip(
                        displayName = "audio #$id",
                        reason = LibraryScanSkipReason.EMPTY_NAME,
                    )
                    continue
                }
                val song = try {
                    buildSong(
                        collectionUri = collectionUri,
                        id = id,
                        displayName = displayName,
                        pathColumn = pathColumn,
                        genreByAudioId = genreByAudioId,
                        reader = reader,
                        stats = stats,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One broken row or tag must not discard the rest of the volume.
                    stats.skip(
                        displayName = displayName,
                        reason = LibraryScanSkipReason.READ_ERROR,
                        detail = e.message ?: e.javaClass.simpleName,
                    )
                    null
                } ?: continue
                batch.add(song)
                if (batch.size >= SCAN_BATCH_SIZE) {
                    val chunk = batch.toList()
                    batch.clear()
                    onBatch(chunk)
                }
            }
        }
        if (batch.isNotEmpty()) {
            val chunk = batch.toList()
            batch.clear()
            onBatch(chunk)
        }
    }

    private fun buildSong(
        collectionUri: Uri,
        id: Long,
        displayName: String,
        pathColumn: String,
        genreByAudioId: Map<Long, String>,
        reader: AudioRowReader,
        stats: ScanStats,
    ): Song? {
        val mimeType = reader.string(MediaStore.Audio.Media.MIME_TYPE)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val durationMs = (reader.longOrNull(MediaStore.Audio.Media.DURATION) ?: 0L)
            .coerceAtLeast(0L)
        val rawPath = reader.string(pathColumn)
        val folderKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            normalizeFolderKey(rawPath.orEmpty())
        } else {
            legacyFolderKey(rawPath)
        }
        val exclusion = ScanRules.exclusionReason(
            folderKey = folderKey,
            fileName = displayName,
            mimeType = mimeType,
            durationMs = durationMs.takeIf { it > 0L },
        )
        if (exclusion != null) {
            stats.skip(displayName, exclusion)
            return null
        }
        val guessed = MetadataGuesser.guess(
            rawTitle = reader.string(MediaStore.Audio.Media.TITLE),
            rawArtist = reader.string(MediaStore.Audio.Media.ARTIST),
            displayName = displayName,
        )
        val title = guessed.title.trim().ifBlank {
            MetadataDefaults.titleFromFileName(displayName).ifBlank { displayName }
        }
        val artist = guessed.artist?.takeIf { it.isNotBlank() }
            ?: MetadataDefaults.UNKNOWN_ARTIST
        val album = MetadataDefaults.cleanTag(reader.string(MediaStore.Audio.Media.ALBUM))
        val genre = MetadataDefaults.genre(genreByAudioId[id])
        return Song(
            uri = ContentUris.withAppendedId(collectionUri, id).toString(),
            source = SongSource.MEDIASTORE,
            title = title,
            artist = artist,
            album = album,
            folderKey = folderKey,
            displayName = displayName,
            durationMs = durationMs,
            trackNumber = reader.intOrNull(MediaStore.Audio.Media.TRACK)?.takeIf { it > 0 },
            year = reader.intOrNull(MediaStore.Audio.Media.YEAR)?.takeIf { it > 0 },
            dateAddedMs = (reader.longOrNull(MediaStore.Audio.Media.DATE_ADDED) ?: 0L)
                .coerceAtLeast(0L) * 1000L,
            sizeBytes = (reader.longOrNull(MediaStore.Audio.Media.SIZE) ?: 0L)
                .coerceAtLeast(0L),
            lastModifiedMs = (reader.longOrNull(MediaStore.Audio.Media.DATE_MODIFIED) ?: 0L)
                .coerceAtLeast(0L) * 1000L,
            genre = genre,
        )
    }

    /**
     * MediaStore exposes genres through the genres/members tables rather than an audio column.
     * Returns audio id -> first non-empty genre name; failures simply leave genres unknown.
     */
    private fun loadGenresByAudioId(collection: AudioCollection): Map<Long, String> {
        val volume = collection.volume
        val genresUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && volume != null) {
            MediaStore.Audio.Genres.getContentUri(volume)
        } else {
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
        }
        val genres = ArrayList<Pair<Long, String>>()
        try {
            val projection = arrayOf(
                MediaStore.Audio.Genres._ID,
                MediaStore.Audio.Genres.NAME,
            )
            context.contentResolver.query(genresUri, projection, null, null, null)?.use { cursor ->
                val reader = AudioRowReader(cursor)
                while (cursor.moveToNext()) {
                    val id = reader.longOrNull(MediaStore.Audio.Genres._ID) ?: continue
                    val name = MetadataDefaults.cleanTag(
                        reader.string(MediaStore.Audio.Genres.NAME),
                    ) ?: continue
                    genres.add(id to name)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return emptyMap()
        }
        if (genres.isEmpty()) return emptyMap()
        val result = HashMap<Long, String>()
        for ((genreId, name) in genres) {
            val membersUri = genresUri.buildUpon()
                .appendPath(genreId.toString())
                .appendPath("members")
                .build()
            try {
                context.contentResolver.query(
                    membersUri,
                    arrayOf(MediaStore.Audio.Media._ID),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    val reader = AudioRowReader(cursor)
                    while (cursor.moveToNext()) {
                        val audioId = reader.longOrNull(MediaStore.Audio.Media._ID) ?: continue
                        if (!result.containsKey(audioId)) result[audioId] = name
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Skip an unreadable genre membership table and keep other genres.
            }
        }
        return result
    }

    private class AudioRowReader(private val cursor: Cursor) {

        fun string(column: String): String? = try {
            val index = cursor.getColumnIndex(column)
            if (index < 0 || cursor.isNull(index)) null else cursor.getString(index)
        } catch (e: Exception) {
            null
        }

        fun longOrNull(column: String): Long? = try {
            val index = cursor.getColumnIndex(column)
            if (index < 0 || cursor.isNull(index)) null else cursor.getLong(index)
        } catch (e: Exception) {
            null
        }

        fun intOrNull(column: String): Int? = try {
            val index = cursor.getColumnIndex(column)
            if (index < 0 || cursor.isNull(index)) null else cursor.getInt(index)
        } catch (e: Exception) {
            null
        }
    }

    private class ScanStats {
        var rowsRead = 0
        var failed = false
        val skippedFiles = ArrayList<LibrarySkippedFile>()

        fun skip(displayName: String, reason: LibraryScanSkipReason, detail: String? = null) {
            skippedFiles.add(LibrarySkippedFile(displayName, reason, detail))
        }
    }

    private fun normalizeFolderKey(raw: String): String =
        raw.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() }
            .joinToString("/")

    private fun legacyFolderKey(dataPath: String?): String {
        val parent = dataPath?.substringBeforeLast('/', "") ?: return ""
        val root = Environment.getExternalStorageDirectory()?.absolutePath?.trimEnd('/').orEmpty()
        val relative = if (root.isNotEmpty() && parent.startsWith(root)) {
            parent.removePrefix(root)
        } else {
            parent
        }
        return normalizeFolderKey(relative)
    }

    private companion object {
        const val SCAN_BATCH_SIZE = 50
    }
}
