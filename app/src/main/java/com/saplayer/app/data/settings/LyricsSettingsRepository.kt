package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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

/** Persists lyric display and online lookup preferences in the shared settings DataStore. */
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
                onlineEnabled = preferences[KEY_ONLINE_ENABLED] ?: false,
                wifiOnly = preferences[KEY_WIFI_ONLY] ?: false,
                autoSearch = preferences[KEY_AUTO_SEARCH] ?: false,
                privacyAcknowledged = preferences[KEY_PRIVACY_ACKNOWLEDGED] ?: false,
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

    suspend fun setOnlineEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_ONLINE_ENABLED] = enabled
        }
    }

    suspend fun setWifiOnly(wifiOnly: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_WIFI_ONLY] = wifiOnly
        }
    }

    suspend fun setAutoSearch(autoSearch: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_AUTO_SEARCH] = autoSearch
        }
    }

    suspend fun acknowledgeOnlinePrivacy() {
        dataStore.edit { preferences ->
            preferences[KEY_PRIVACY_ACKNOWLEDGED] = true
        }
    }

    private companion object {
        val KEY_FONT_PERCENT = intPreferencesKey("lyrics_font_percent")
        val KEY_OFFSET_MS = intPreferencesKey("lyrics_offset_ms")
        val KEY_ONLINE_ENABLED = booleanPreferencesKey("lyrics_online_enabled")
        val KEY_WIFI_ONLY = booleanPreferencesKey("lyrics_online_wifi_only")
        val KEY_AUTO_SEARCH = booleanPreferencesKey("lyrics_online_auto_search")
        val KEY_PRIVACY_ACKNOWLEDGED = booleanPreferencesKey("lyrics_online_privacy_ack")
    }
}
