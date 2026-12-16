package com.saplayer.app.di

import android.content.Context
import androidx.room.Room
import com.saplayer.app.data.library.LibraryDatabase
import com.saplayer.app.data.library.SongDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideLibraryDatabase(@ApplicationContext context: Context): LibraryDatabase =
        Room.databaseBuilder(context, LibraryDatabase::class.java, DATABASE_NAME).build()

    @Provides
    fun provideSongDao(database: LibraryDatabase): SongDao = database.songDao()

    private const val DATABASE_NAME = "saplayer-library.db"
}
