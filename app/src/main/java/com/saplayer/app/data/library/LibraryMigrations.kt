package com.saplayer.app.data.library

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE songs ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS playlists (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "createdAtMs INTEGER NOT NULL, " +
                "updatedAtMs INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS playlist_songs (" +
                "playlistId INTEGER NOT NULL, " +
                "songUri TEXT NOT NULL, " +
                "position INTEGER NOT NULL, " +
                "addedAtMs INTEGER NOT NULL, " +
                "PRIMARY KEY(playlistId, songUri))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lyrics_overrides (" +
                "songUri TEXT NOT NULL, " +
                "content TEXT NOT NULL, " +
                "fileName TEXT, " +
                "importedAtMs INTEGER NOT NULL, " +
                "PRIMARY KEY(songUri))",
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lyrics_cache (" +
                "songUri TEXT NOT NULL, " +
                "queryKey TEXT NOT NULL, " +
                "found INTEGER NOT NULL, " +
                "content TEXT, " +
                "fetchedAtMs INTEGER NOT NULL, " +
                "PRIMARY KEY(songUri))",
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE songs ADD COLUMN isPlayable INTEGER NOT NULL DEFAULT 1")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE songs ADD COLUMN genre TEXT")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS lyrics_selections (" +
                "songUri TEXT NOT NULL, " +
                "lrclibId INTEGER NOT NULL, " +
                "trackName TEXT NOT NULL, " +
                "artistName TEXT NOT NULL, " +
                "albumName TEXT NOT NULL, " +
                "durationSeconds INTEGER NOT NULL, " +
                "content TEXT NOT NULL, " +
                "synced INTEGER NOT NULL, " +
                "selectedAtMs INTEGER NOT NULL, " +
                "PRIMARY KEY(songUri))",
        )
    }
}
