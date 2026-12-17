package com.saplayer.app.data.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    abstract fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_songs ORDER BY playlistId ASC, position ASC")
    abstract fun observeEntries(): Flow<List<PlaylistSongEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    abstract suspend fun getPlaylist(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    abstract suspend fun getEntries(playlistId: Long): List<PlaylistSongEntity>

    @Insert
    abstract suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertEntries(entries: List<PlaylistSongEntity>)

    @Query("UPDATE playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String, updatedAtMs: Long)

    @Query("UPDATE playlists SET updatedAtMs = :updatedAtMs WHERE id = :id")
    abstract suspend fun touch(id: Long, updatedAtMs: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    abstract suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    abstract suspend fun deleteEntries(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    abstract suspend fun maxPosition(playlistId: Long): Int

    @Query(
        "DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songUri = :songUri",
    )
    abstract suspend fun deleteEntry(playlistId: Long, songUri: String)

    @Query(
        "UPDATE playlist_songs SET position = :position " +
            "WHERE playlistId = :playlistId AND songUri = :songUri",
    )
    abstract suspend fun updatePosition(playlistId: Long, songUri: String, position: Int)

    @Transaction
    open suspend fun createWithSongs(name: String, songUris: List<String>, now: Long): Long {
        val id = insertPlaylist(
            PlaylistEntity(
                name = name,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        if (songUris.isNotEmpty()) {
            insertEntries(
                songUris.mapIndexed { index, uri ->
                    PlaylistSongEntity(
                        playlistId = id,
                        songUri = uri,
                        position = index,
                        addedAtMs = now,
                    )
                },
            )
        }
        return id
    }

    @Transaction
    open suspend fun addAtEnd(playlistId: Long, songUri: String, now: Long): Boolean {
        val existing = getEntries(playlistId).any { it.songUri == songUri }
        if (existing) return false
        val position = maxPosition(playlistId) + 1
        insertEntries(
            listOf(
                PlaylistSongEntity(
                    playlistId = playlistId,
                    songUri = songUri,
                    position = position,
                    addedAtMs = now,
                ),
            ),
        )
        touch(playlistId, now)
        return true
    }

    @Transaction
    open suspend fun removeSong(playlistId: Long, songUri: String, now: Long) {
        deleteEntry(playlistId, songUri)
        touch(playlistId, now)
    }

    @Transaction
    open suspend fun reorder(playlistId: Long, orderedUris: List<String>, now: Long) {
        orderedUris.forEachIndexed { index, uri ->
            updatePosition(playlistId, uri, index)
        }
        touch(playlistId, now)
    }

    @Transaction
    open suspend fun deleteWithEntries(playlistId: Long) {
        deleteEntries(playlistId)
        deletePlaylist(playlistId)
    }
}
