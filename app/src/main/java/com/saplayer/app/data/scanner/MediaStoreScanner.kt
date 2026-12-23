package com.saplayer.app.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.saplayer.app.domain.MetadataGuesser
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

    /**
     * Returns null when audio permission is missing so stored rows are not marked missing.
     * [onBatch] receives chunks while the cursor is still scanning so the library can fill
     * progressively instead of waiting for every volume to finish.
     */
    suspend fun scan(onBatch: suspend (List<Song>) -> Unit = {}): List<Song>? {
        if (!AudioPermissions.hasAudioPermission(context)) return null
        val songs = mutableListOf<Song>()
        for (collection in collections()) {
            try {
                queryCollection(collection, songs, onBatch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                return null
            } catch (e: Exception) {
                // Skip a volume that cannot be queried and keep scanning the others.
            }
        }
        return songs
    }

    private data class AudioCollection(
        val uri: Uri,
        val volume: String?,
    )

    private fun collections(): List<AudioCollection> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.getExternalVolumeNames(context).map { volume ->
                AudioCollection(
                    uri = MediaStore.Audio.Media.getContentUri(volume),
                    volume = volume,
                )
            }
        } else {
            listOf(AudioCollection(uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, volume = null))
        }

    private suspend fun queryCollection(
        collection: AudioCollection,
        out: MutableList<Song>,
        onBatch: suspend (List<Song>) -> Unit,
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
        context.contentResolver.query(collectionUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val trackIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val yearIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val addedIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val modifiedIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val pathIdx = cursor.getColumnIndexOrThrow(pathColumn)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val displayName = cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val mimeType = cleanMime(cursor.getString(mimeIdx))
                val durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L)
                val rawPath = cursor.getString(pathIdx)
                val folderKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    normalizeFolderKey(rawPath.orEmpty())
                } else {
                    legacyFolderKey(rawPath)
                }
                if (!ScanRules.shouldInclude(folderKey, displayName, mimeType, durationMs.takeIf { it > 0L })) {
                    continue
                }
                val guessed = MetadataGuesser.guess(
                    rawTitle = cursor.getString(titleIdx),
                    rawArtist = cursor.getString(artistIdx),
                    displayName = displayName,
                )
                val uri = ContentUris.withAppendedId(collectionUri, id).toString()
                val song = Song(
                    uri = uri,
                    source = SongSource.MEDIASTORE,
                    title = guessed.title,
                    artist = guessed.artist,
                    album = cleanTag(cursor.getString(albumIdx)),
                    folderKey = folderKey,
                    displayName = displayName,
                    durationMs = durationMs,
                    trackNumber = if (cursor.isNull(trackIdx)) null else cursor.getInt(trackIdx).takeIf { it > 0 },
                    year = if (cursor.isNull(yearIdx)) null else cursor.getInt(yearIdx).takeIf { it > 0 },
                    dateAddedMs = cursor.getLong(addedIdx).coerceAtLeast(0L) * 1000L,
                    sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L),
                    lastModifiedMs = cursor.getLong(modifiedIdx).coerceAtLeast(0L) * 1000L,
                    genre = genreByAudioId[id],
                )
                out.add(song)
                batch.add(song)
                if (batch.size >= SCAN_BATCH_SIZE) {
                    onBatch(batch.toList())
                    batch.clear()
                }
            }
        }
        if (batch.isNotEmpty()) {
            onBatch(batch.toList())
            batch.clear()
        }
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
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val name = cleanTag(cursor.getString(nameIdx)) ?: continue
                    genres.add(id to name)
                }
            }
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
                    val audioIdIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    while (cursor.moveToNext()) {
                        val audioId = cursor.getLong(audioIdIdx)
                        if (!result.containsKey(audioId)) result[audioId] = name
                    }
                }
            } catch (e: Exception) {
                // Skip an unreadable genre membership table and keep other genres.
            }
        }
        return result
    }

    private fun cleanTag(value: String?): String? {
        val trimmed = value?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.equals(UNKNOWN_TAG, ignoreCase = true)) return null
        return trimmed
    }

    private fun cleanMime(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }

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
        const val UNKNOWN_TAG = "<unknown>"
        const val SCAN_BATCH_SIZE = 50
    }
}
