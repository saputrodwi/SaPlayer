package com.saplayer.app.data.lyrics

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * Cached LRCLIB result for a song. Negative results are stored with [found] false
 * so automatic search does not hit the network again until the tags change.
 */
@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val songUri: String,
    val queryKey: String,
    val found: Boolean,
    val content: String?,
    val fetchedAtMs: Long,
)

@Dao
interface LyricsCacheDao {

    @Query("SELECT * FROM lyrics_cache WHERE songUri = :songUri LIMIT 1")
    suspend fun get(songUri: String): LyricsCacheEntity?

    @Upsert
    suspend fun upsert(entry: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE songUri = :songUri")
    suspend fun delete(songUri: String)
}
