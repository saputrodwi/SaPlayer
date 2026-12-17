package com.saplayer.app.data.library

import androidx.room.Database
import androidx.room.RoomDatabase
import com.saplayer.app.data.lyrics.LyricsOverrideDao
import com.saplayer.app.data.lyrics.LyricsOverrideEntity

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        LyricsOverrideEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lyricsOverrideDao(): LyricsOverrideDao
}
