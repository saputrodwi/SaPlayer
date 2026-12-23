package com.saplayer.app.data.lyrics

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.saplayer.app.data.settings.LyricsSettingsRepository
import com.saplayer.app.domain.Id3LyricsParser
import com.saplayer.app.domain.LrcParser
import com.saplayer.app.domain.LrclibProtocol
import com.saplayer.app.domain.MetadataGuesser
import com.saplayer.app.domain.model.LyricsContent
import com.saplayer.app.domain.model.LyricsLoadResult
import com.saplayer.app.domain.model.LyricsQuery
import com.saplayer.app.domain.model.LyricsSearchResult
import com.saplayer.app.domain.model.LyricsSource
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import com.saplayer.app.domain.model.OnlineLyricsOutcome
import com.saplayer.app.domain.model.ParsedLyrics
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val overrideDao: LyricsOverrideDao,
    private val cacheDao: LyricsCacheDao,
    private val selectionDao: LyricsSelectionDao,
    private val settingsRepository: LyricsSettingsRepository,
    private val lrclibClient: LrclibClient,
) {

    /**
     * Resolves lyrics in priority order: manual override, saved online selection, embedded tag,
     * sidecar `.lrc`, cached online result, then an automatic LRCLIB lookup when enabled.
     */
    suspend fun loadForSong(song: Song): LyricsLoadResult = withContext(Dispatchers.IO) {
        loadLocal(song)?.let { return@withContext LyricsLoadResult(content = it) }
        val settings = settingsRepository.settings.first()
        if (!settings.onlineEnabled) return@withContext LyricsLoadResult(content = null)

        val query = song.toLyricsQuery()
            ?: return@withContext LyricsLoadResult(
                content = null,
                online = OnlineLyricsOutcome.MISSING_METADATA,
            )
        val cached = cacheDao.get(song.uri)
        if (cached != null && cached.queryKey == query.cacheKey) {
            return@withContext cached.toLoadResult()
        }
        if (!settings.autoSearch) return@withContext LyricsLoadResult(content = null)
        fetchOnline(song, query, settings.wifiOnly)
    }

    /** Explicit "Search lyrics" action: ignores the cache and queries LRCLIB again. */
    suspend fun searchOnline(song: Song): LyricsLoadResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settings.first()
        if (!settings.onlineEnabled) {
            return@withContext LyricsLoadResult(
                content = null,
                online = OnlineLyricsOutcome.DISABLED,
            )
        }
        val query = song.toLyricsQuery()
            ?: return@withContext LyricsLoadResult(
                content = null,
                online = OnlineLyricsOutcome.MISSING_METADATA,
            )
        fetchOnline(song, query, settings.wifiOnly)
    }

    /** Manual "Cari lirik manual" query: returns every usable LRCLIB search result. */
    suspend fun searchManual(queryText: String): LyricsSearchResult = withContext(Dispatchers.IO) {
        val trimmed = queryText.trim()
        val settings = settingsRepository.settings.first()
        if (!settings.onlineEnabled) {
            return@withContext LyricsSearchResult(
                candidates = emptyList(),
                online = OnlineLyricsOutcome.DISABLED,
            )
        }
        if (trimmed.isEmpty()) {
            return@withContext LyricsSearchResult(
                candidates = emptyList(),
                online = OnlineLyricsOutcome.NOT_FOUND,
            )
        }
        when (val result = lrclibClient.search(trimmed, settings.wifiOnly)) {
            is LrclibSearchResult.Results -> LyricsSearchResult(
                candidates = result.candidates,
                online = if (result.candidates.isEmpty()) {
                    OnlineLyricsOutcome.NOT_FOUND
                } else {
                    OnlineLyricsOutcome.FOUND
                },
                debug = result.debug,
            )

            is LrclibSearchResult.NoNetwork -> LyricsSearchResult(
                candidates = emptyList(),
                online = OnlineLyricsOutcome.NO_NETWORK,
                debug = result.debug,
            )

            is LrclibSearchResult.Error -> LyricsSearchResult(
                candidates = emptyList(),
                online = OnlineLyricsOutcome.ERROR,
                debug = result.debug,
            )
        }
    }

    /** Saves the candidate the user tapped so future loads show it without searching again. */
    suspend fun selectCandidate(
        songUri: String,
        candidate: OnlineLyricsCandidate,
    ): LyricsContent? = withContext(Dispatchers.IO) {
        val parsed = LrcParser.parse(candidate.lyrics)
        if (parsed.isEmpty) return@withContext null
        overrideDao.delete(songUri)
        selectionDao.upsert(
            LyricsSelectionEntity(
                songUri = songUri,
                lrclibId = candidate.id,
                trackName = candidate.title,
                artistName = candidate.artist,
                albumName = candidate.album,
                durationSeconds = candidate.durationSeconds,
                content = candidate.lyrics,
                synced = candidate.synced,
                selectedAtMs = System.currentTimeMillis(),
            ),
        )
        LyricsContent(
            raw = candidate.lyrics,
            source = LyricsSource.ONLINE,
            parsed = parsed,
        )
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

    private suspend fun fetchOnline(
        song: Song,
        query: LyricsQuery,
        wifiOnly: Boolean,
    ): LyricsLoadResult {
        val fetchedAtMs = System.currentTimeMillis()
        return when (val result = lrclibClient.fetch(query, wifiOnly)) {
            is LrclibResult.Found -> {
                val parsed = LrcParser.parse(result.raw)
                if (parsed.isEmpty) {
                    cacheDao.upsert(
                        negativeCacheEntry(song.uri, query.cacheKey, fetchedAtMs),
                    )
                    LyricsLoadResult(
                        content = null,
                        online = OnlineLyricsOutcome.NOT_FOUND,
                        debug = result.debug,
                    )
                } else {
                    cacheDao.upsert(
                        LyricsCacheEntity(
                            songUri = song.uri,
                            queryKey = query.cacheKey,
                            found = true,
                            content = result.raw,
                            fetchedAtMs = fetchedAtMs,
                        ),
                    )
                    LyricsLoadResult(
                        content = LyricsContent(
                            raw = result.raw,
                            source = LyricsSource.ONLINE,
                            parsed = parsed,
                        ),
                        online = OnlineLyricsOutcome.FOUND,
                        debug = result.debug,
                    )
                }
            }

            is LrclibResult.NeedsConfirmation -> LyricsLoadResult(
                content = null,
                online = OnlineLyricsOutcome.NEEDS_CONFIRMATION,
                candidates = result.candidates,
                debug = result.debug,
            )

            is LrclibResult.NotFound -> {
                cacheDao.upsert(
                    negativeCacheEntry(song.uri, query.cacheKey, fetchedAtMs),
                )
                LyricsLoadResult(
                    content = null,
                    online = OnlineLyricsOutcome.NOT_FOUND,
                    debug = result.debug,
                )
            }

            is LrclibResult.NoNetwork -> LyricsLoadResult(
                content = null,
                online = OnlineLyricsOutcome.NO_NETWORK,
                debug = result.debug,
            )

            is LrclibResult.Error -> LyricsLoadResult(
                content = null,
                online = OnlineLyricsOutcome.ERROR,
                debug = result.debug,
            )
        }
    }

    private fun negativeCacheEntry(
        songUri: String,
        queryKey: String,
        fetchedAtMs: Long,
    ) = LyricsCacheEntity(
        songUri = songUri,
        queryKey = queryKey,
        found = false,
        content = null,
        fetchedAtMs = fetchedAtMs,
    )

    private fun LyricsCacheEntity.toLoadResult(): LyricsLoadResult {
        if (!found || content.isNullOrBlank()) {
            return LyricsLoadResult(content = null, online = OnlineLyricsOutcome.NOT_FOUND)
        }
        val parsed = LrcParser.parse(content)
        return if (parsed.isEmpty) {
            LyricsLoadResult(content = null, online = OnlineLyricsOutcome.NOT_FOUND)
        } else {
            LyricsLoadResult(
                content = LyricsContent(
                    raw = content,
                    source = LyricsSource.ONLINE,
                    parsed = parsed,
                ),
                online = OnlineLyricsOutcome.FOUND,
            )
        }
    }

    /** Prefills the manual search box with the guessed "title artist" text. */
    fun suggestedSearchQuery(song: Song): String {
        val guessed = MetadataGuesser.guess(song.title, song.artist, song.displayName)
        val title = LrclibProtocol.normalizeTitle(guessed.title)
        val artist = guessed.artist
            ?.let(LrclibProtocol::normalizeArtist)
            ?.takeIf { it.isNotEmpty() }
            .orEmpty()
        return LrclibProtocol.manualSearchQuery(title, artist)
    }

    private fun Song.toLyricsQuery(): LyricsQuery? {
        val guessed = MetadataGuesser.guess(title, artist, displayName)
        val cleanTitle = LrclibProtocol.normalizeTitle(guessed.title)
        if (cleanTitle.isEmpty()) return null
        val cleanArtist = guessed.artist
            ?.let(LrclibProtocol::normalizeArtist)
            .orEmpty()
        val cleanAlbum = album?.let(LrclibProtocol::normalizeAlbum).orEmpty()
        if (durationMs <= 0L) return null
        return LyricsQuery(
            title = cleanTitle,
            artist = cleanArtist,
            album = cleanAlbum,
            durationSeconds = LrclibProtocol.durationSeconds(durationMs),
        )
    }

    private suspend fun loadLocal(song: Song): LyricsContent? {
        val override = overrideDao.get(song.uri)
        if (override != null) {
            val parsed = LrcParser.parse(override.content)
            if (!parsed.isEmpty) {
                return LyricsContent(
                    raw = override.content,
                    source = LyricsSource.MANUAL,
                    parsed = parsed,
                    fileName = override.fileName,
                )
            }
        }

        val selection = selectionDao.get(song.uri)
        if (selection != null) {
            val parsed = LrcParser.parse(selection.content)
            if (!parsed.isEmpty) {
                return LyricsContent(
                    raw = selection.content,
                    source = LyricsSource.ONLINE,
                    parsed = parsed,
                )
            }
        }

        val embedded = readEmbeddedLyrics(song.uri)
        if (embedded != null) {
            return LyricsContent(
                raw = "",
                source = LyricsSource.EMBEDDED,
                parsed = embedded,
            )
        }

        val sidecar = readSidecarLyrics(song)
        if (!sidecar.isNullOrBlank()) {
            val parsed = LrcParser.parse(sidecar)
            if (!parsed.isEmpty) {
                return LyricsContent(
                    raw = sidecar,
                    source = LyricsSource.SIDECAR,
                    parsed = parsed,
                    fileName = "${song.displayName.substringBeforeLast('.')}.lrc",
                )
            }
        }
        return null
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
