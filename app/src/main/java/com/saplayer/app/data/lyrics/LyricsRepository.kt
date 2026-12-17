package com.saplayer.app.data.lyrics

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.saplayer.app.domain.Id3LyricsParser
import com.saplayer.app.domain.LrcParser
import com.saplayer.app.domain.model.LyricsContent
import com.saplayer.app.domain.model.LyricsSource
import com.saplayer.app.domain.model.ParsedLyrics
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val overrideDao: LyricsOverrideDao,
) {

    suspend fun loadForSong(song: Song): LyricsContent? = withContext(Dispatchers.IO) {
        val override = overrideDao.get(song.uri)
        if (override != null) {
            val parsed = LrcParser.parse(override.content)
            if (!parsed.isEmpty) {
                return@withContext LyricsContent(
                    raw = override.content,
                    source = LyricsSource.MANUAL,
                    parsed = parsed,
                    fileName = override.fileName,
                )
            }
        }

        val embedded = readEmbeddedLyrics(song.uri)
        if (embedded != null) {
            return@withContext LyricsContent(
                raw = "",
                source = LyricsSource.EMBEDDED,
                parsed = embedded,
            )
        }

        val sidecar = readSidecarLyrics(song)
        if (!sidecar.isNullOrBlank()) {
            val parsed = LrcParser.parse(sidecar)
            if (!parsed.isEmpty) {
                return@withContext LyricsContent(
                    raw = sidecar,
                    source = LyricsSource.SIDECAR,
                    parsed = parsed,
                    fileName = "${song.displayName.substringBeforeLast('.')}.lrc",
                )
            }
        }
        null
    }

    suspend fun importLyrics(songUri: String, sourceUri: Uri): LyricsContent? =
        withContext(Dispatchers.IO) {
            val raw = readText(sourceUri) ?: return@withContext null
            val parsed = LrcParser.parse(raw)
            if (parsed.isEmpty) return@withContext null
            val fileName = queryDisplayName(sourceUri)
            overrideDao.upsert(
                LyricsOverrideEntity(
                    songUri = songUri,
                    content = raw,
                    fileName = fileName,
                    importedAtMs = System.currentTimeMillis(),
                ),
            )
            LyricsContent(
                raw = raw,
                source = LyricsSource.MANUAL,
                parsed = parsed,
                fileName = fileName,
            )
        }

    suspend fun clearManualLyrics(songUri: String) {
        overrideDao.delete(songUri)
    }

    private fun readEmbeddedLyrics(uriString: String): ParsedLyrics? {
        val uri = Uri.parse(uriString)
        val input = try {
            context.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            null
        } ?: return null
        return try {
            input.use { stream ->
                val header = ByteArray(10)
                if (!readFully(stream, header, 0, header.size)) return@use null
                if (header[0].toInt() != 'I'.code ||
                    header[1].toInt() != 'D'.code ||
                    header[2].toInt() != '3'.code
                ) {
                    return@use null
                }
                val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                    ((header[7].toInt() and 0x7F) shl 14) or
                    ((header[8].toInt() and 0x7F) shl 7) or
                    (header[9].toInt() and 0x7F)
                if (tagSize <= 0 || tagSize > MAX_ID3_TAG_BYTES) return@use null
                val tag = ByteArray(10 + tagSize)
                System.arraycopy(header, 0, tag, 0, 10)
                if (!readFully(stream, tag, 10, tagSize)) return@use null
                Id3LyricsParser.parseId3v2(tag)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray, offset: Int, length: Int): Boolean {
        var total = 0
        while (total < length) {
            val read = input.read(buffer, offset + total, length - total)
            if (read <= 0) return false
            total += read
        }
        return true
    }

    private fun readSidecarLyrics(song: Song): String? {
        val base = song.displayName.substringBeforeLast('.', "")
        if (base.isBlank()) return null
        val candidates = listOf("$base.lrc", "$base.LRC")
        if (song.source == SongSource.SAF) {
            val songUri = Uri.parse(song.uri)
            val documentId = try {
                DocumentsContract.getDocumentId(songUri)
            } catch (e: Exception) {
                null
            } ?: return null
            val parentId = documentId.substringBeforeLast('/', missingDelimiterValue = "")
            for (candidate in candidates) {
                val siblingId = if (parentId.isEmpty()) candidate else "$parentId/$candidate"
                val siblingUri = try {
                    DocumentsContract.buildDocumentUriUsingTree(songUri, siblingId)
                } catch (e: Exception) {
                    null
                } ?: continue
                val text = readText(siblingUri)
                if (!text.isNullOrBlank()) return text
            }
            return null
        }
        return readMediaStoreSidecar(song, candidates)
    }

    private fun readMediaStoreSidecar(song: Song, candidates: List<String>): String? {
        val resolver = context.contentResolver
        val songUri = Uri.parse(song.uri)
        val volume = songUri.pathSegments.firstOrNull() ?: "external"
        val filesUri = MediaStore.Files.getContentUri(volume)
        val folder = song.folderKey.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
        val selection = "LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) = ?"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val projection = arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.RELATIVE_PATH,
                )
                for (candidate in candidates) {
                    val cursor = resolver.query(
                        filesUri,
                        projection,
                        selection,
                        arrayOf(candidate.lowercase(Locale.ROOT)),
                        null,
                    ) ?: continue
                    cursor.use { c ->
                        val idIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        val relIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                        var fallbackId = -1L
                        while (c.moveToNext()) {
                            val id = c.getLong(idIdx)
                            if (fallbackId < 0L) fallbackId = id
                            val relative = c.getString(relIdx)
                                .orEmpty()
                                .replace('\\', '/')
                                .trim('/')
                                .lowercase(Locale.ROOT)
                            if (relative == folder) {
                                val text = readText(ContentUris.withAppendedId(filesUri, id))
                                if (!text.isNullOrBlank()) return text
                            }
                        }
                        if (fallbackId >= 0L) {
                            val text = readText(ContentUris.withAppendedId(filesUri, fallbackId))
                            if (!text.isNullOrBlank()) return text
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                for (candidate in candidates) {
                    val cursor = resolver.query(
                        filesUri,
                        projection,
                        selection,
                        arrayOf(candidate.lowercase(Locale.ROOT)),
                        null,
                    ) ?: continue
                    cursor.use { c ->
                        val idIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        if (c.moveToFirst()) {
                            val id = c.getLong(idIdx)
                            val text = readText(ContentUris.withAppendedId(filesUri, id))
                            if (!text.isNullOrBlank()) return text
                        }
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun readText(uri: Uri): String? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(MAX_LYRICS_BYTES)
            var total = 0
            while (total < buffer.size) {
                val read = input.read(buffer, total, buffer.size - total)
                if (read <= 0) break
                total += read
            }
            String(buffer, 0, total, Charsets.UTF_8).removePrefix("\uFEFF")
        }
    } catch (e: Exception) {
        null
    }

    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } ?: uri.lastPathSegment
        } catch (e: Exception) {
            uri.lastPathSegment
        }
    }

    private companion object {
        const val MAX_ID3_TAG_BYTES = 8 * 1024 * 1024
        const val MAX_LYRICS_BYTES = 256 * 1024
    }
}
