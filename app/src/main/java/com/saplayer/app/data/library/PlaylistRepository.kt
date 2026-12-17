package com.saplayer.app.data.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.saplayer.app.domain.M3uCodec
import com.saplayer.app.domain.model.Playlist
import com.saplayer.app.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

@Singleton
class PlaylistRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistDao: PlaylistDao,
    private val songDao: SongDao,
) {

    val playlists: Flow<List<Playlist>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeEntries(),
        songDao.observeAvailableSongs(),
    ) { playlists, entries, songs ->
        val songsByUri = songs.associateBy { it.uri }
        val entriesByPlaylist = entries.groupBy { it.playlistId }
        playlists.map { entity ->
            val orderedSongs = entriesByPlaylist[entity.id]
                .orEmpty()
                .sortedBy { it.position }
                .mapNotNull { entry -> songsByUri[entry.songUri]?.toDomain() }
            Playlist(
                id = entity.id,
                name = entity.name,
                songs = orderedSongs,
                createdAtMs = entity.createdAtMs,
                updatedAtMs = entity.updatedAtMs,
            )
        }
    }

    suspend fun createPlaylist(name: String, addSongUri: String? = null): Long {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return -1L
        return playlistDao.createWithSongs(
            name = cleanName,
            songUris = listOfNotNull(addSongUri),
            now = System.currentTimeMillis(),
        )
    }

    suspend fun createPlaylistWithSongs(name: String, songs: List<Song>): Long {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return -1L
        return playlistDao.createWithSongs(
            name = cleanName,
            songUris = songs.map { it.uri },
            now = System.currentTimeMillis(),
        )
    }

    suspend fun renamePlaylist(id: Long, name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        playlistDao.rename(id, cleanName, System.currentTimeMillis())
    }

    suspend fun deletePlaylist(id: Long) {
        playlistDao.deleteWithEntries(id)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songUri: String): Boolean =
        playlistDao.addAtEnd(playlistId, songUri, System.currentTimeMillis())

    suspend fun addSongsToPlaylist(playlistId: Long, songUris: List<String>) {
        val now = System.currentTimeMillis()
        songUris.forEach { uri ->
            playlistDao.addAtEnd(playlistId, uri, now)
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songUri: String) {
        playlistDao.removeSong(playlistId, songUri, System.currentTimeMillis())
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedUris: List<String>) {
        playlistDao.reorder(playlistId, orderedUris, System.currentTimeMillis())
    }

    suspend fun getPlaylist(id: Long): Playlist? {
        val entity = playlistDao.getPlaylist(id) ?: return null
        val songsByUri = songDao.getAvailableSongs().associateBy { it.uri }
        val songs = playlistDao.getEntries(id)
            .sortedBy { it.position }
            .mapNotNull { entry -> songsByUri[entry.songUri]?.toDomain() }
        return Playlist(
            id = entity.id,
            name = entity.name,
            songs = songs,
            createdAtMs = entity.createdAtMs,
            updatedAtMs = entity.updatedAtMs,
        )
    }

    suspend fun exportToUri(uri: Uri, songs: List<Song>): Boolean = withContext(Dispatchers.IO) {
        try {
            val output = context.contentResolver.openOutputStream(uri) ?: return@withContext false
            output.use { stream ->
                stream.write(M3uCodec.encode(songs).toByteArray(Charsets.UTF_8))
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun importFromUri(uri: Uri, fallbackName: String): Long =
        withContext(Dispatchers.IO) {
            val text = try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext -1L
                input.use { stream -> readText(stream) }
            } catch (e: Exception) {
                return@withContext -1L
            }
            if (text.isBlank()) return@withContext -1L
            val entries = M3uCodec.parse(text)
            val songs = songDao.getAvailableSongs().map { it.toDomain() }
            val matched = M3uCodec.matchSongs(entries, songs)
            if (matched.isEmpty()) return@withContext -1L
            val fileName = queryDisplayName(uri)
                ?.substringBeforeLast('.')
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            createPlaylistWithSongs(fileName ?: fallbackName, matched)
        }

    private fun readText(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (total < MAX_IMPORT_BYTES) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return output.toString(Charsets.UTF_8.name()).removePrefix("\uFEFF")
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
        const val MAX_IMPORT_BYTES = 1024 * 1024
    }
}
