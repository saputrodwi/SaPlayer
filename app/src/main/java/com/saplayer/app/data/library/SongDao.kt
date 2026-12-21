package com.saplayer.app.data.library

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {

    @Query(
        "SELECT * FROM songs WHERE isAvailable = 1 AND isPlayable = 1 " +
            "ORDER BY title COLLATE NOCASE ASC, artist COLLATE NOCASE ASC",
    )
    fun observeAvailableSongs(): Flow<List<SongEntity>>

    @Query(
        "SELECT * FROM songs WHERE isAvailable = 1 AND isPlayable = 1 " +
            "ORDER BY title COLLATE NOCASE ASC, artist COLLATE NOCASE ASC",
    )
    suspend fun getAvailableSongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): SongEntity?

    @Query("SELECT * FROM songs WHERE source = :source")
    suspend fun getBySource(source: String): List<SongEntity>

    @Upsert
    suspend fun upsertAll(songs: List<SongEntity>)

    @Query("UPDATE songs SET isAvailable = 0 WHERE uri IN (:uris)")
    suspend fun markUnavailable(uris: List<String>)

    @Query("UPDATE songs SET isPlayable = 0 WHERE uri = :uri")
    suspend fun markUnplayable(uri: String)

    @Query("UPDATE songs SET isFavorite = :isFavorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, isFavorite: Boolean)

    @Query(
        "UPDATE songs SET playCount = playCount + 1, lastPlayedAtMs = :playedAtMs " +
            "WHERE uri = :uri",
    )
    suspend fun recordPlayed(uri: String, playedAtMs: Long)
}
