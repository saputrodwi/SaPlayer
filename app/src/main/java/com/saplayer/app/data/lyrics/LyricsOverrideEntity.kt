package com.saplayer.app.data.lyrics

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

@Entity(tableName = "lyrics_overrides")
data class LyricsOverrideEntity(
    @PrimaryKey val songUri: String,
    val content: String,
    val fileName: String?,
    val importedAtMs: Long,
)

@Dao
interface LyricsOverrideDao {

    @Query("SELECT * FROM lyrics_overrides WHERE songUri = :songUri LIMIT 1")
    suspend fun get(songUri: String): LyricsOverrideEntity?

    @Upsert
    suspend fun upsert(override: LyricsOverrideEntity)

    @Query("DELETE FROM lyrics_overrides WHERE songUri = :songUri")
    suspend fun delete(songUri: String)
}
