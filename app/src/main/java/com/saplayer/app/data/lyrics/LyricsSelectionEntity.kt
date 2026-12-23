package com.saplayer.app.data.lyrics

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Lyrics result the user explicitly confirmed for a song; checked before network lookups. */
@Entity(tableName = "lyrics_selections")
data class LyricsSelectionEntity(
    @PrimaryKey val songUri: String,
    val lrclibId: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Long,
    val content: String,
    val synced: Boolean,
    val selectedAtMs: Long,
)

@Dao
interface LyricsSelectionDao {

    @Query("SELECT * FROM lyrics_selections WHERE songUri = :songUri LIMIT 1")
    suspend fun get(songUri: String): LyricsSelectionEntity?

    @Upsert
    suspend fun upsert(selection: LyricsSelectionEntity)

    @Query("DELETE FROM lyrics_selections WHERE songUri = :songUri")
    suspend fun delete(songUri: String)
}
