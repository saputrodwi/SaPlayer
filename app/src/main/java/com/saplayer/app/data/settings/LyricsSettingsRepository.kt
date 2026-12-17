package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import com.saplayer.app.domain.LyricsRules
import com.saplayer.app.domain.model.LyricsSettings
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Persists lyric font size and timing offset in the shared settings DataStore. */
@Singleton
class LyricsSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<LyricsSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            LyricsSettings(
                fontPercent = LyricsRules.clampFontPercent(
                    preferences[KEY_FONT_PERCENT] ?: 100,
                ),
                offsetMs = LyricsRules.clampOffsetMs(preferences[KEY_OFFSET_MS] ?: 0),
            )
        }

    suspend fun setFontPercent(percent: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_FONT_PERCENT] = LyricsRules.clampFontPercent(percent)
        }
    }

    suspend fun setOffsetMs(offsetMs: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_OFFSET_MS] = LyricsRules.clampOffsetMs(offsetMs)
        }
    }

    private companion object {
        val KEY_FONT_PERCENT = intPreferencesKey("lyrics_font_percent")
        val KEY_OFFSET_MS = intPreferencesKey("lyrics_offset_ms")
    }
}
