package com.saplayer.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.saplayer.app.data.library.LibraryDatabase
import com.saplayer.app.data.library.MIGRATION_1_2
import com.saplayer.app.data.library.MIGRATION_2_3
import com.saplayer.app.data.library.MIGRATION_3_4
import com.saplayer.app.data.library.MIGRATION_4_5
import com.saplayer.app.data.library.MIGRATION_5_6
import com.saplayer.app.data.library.PlaylistDao
import com.saplayer.app.data.library.SongDao
import com.saplayer.app.data.lyrics.LyricsCacheDao
import com.saplayer.app.data.lyrics.LyricsOverrideDao
import com.saplayer.app.data.lyrics.LyricsSelectionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "saplayer_settings",
)

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideLibraryDatabase(@ApplicationContext context: Context): LibraryDatabase =
        Room.databaseBuilder(context, LibraryDatabase::class.java, DATABASE_NAME)
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
            )
            .build()

    @Provides
    fun provideSongDao(database: LibraryDatabase): SongDao = database.songDao()

    @Provides
    fun providePlaylistDao(database: LibraryDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun provideLyricsOverrideDao(database: LibraryDatabase): LyricsOverrideDao =
        database.lyricsOverrideDao()

    @Provides
    fun provideLyricsCacheDao(database: LibraryDatabase): LyricsCacheDao =
        database.lyricsCacheDao()

    @Provides
    fun provideLyricsSelectionDao(database: LibraryDatabase): LyricsSelectionDao =
        database.lyricsSelectionDao()

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.settingsDataStore

    private const val DATABASE_NAME = "saplayer-library.db"
}
