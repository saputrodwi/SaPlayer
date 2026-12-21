package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.saplayer.app.domain.model.NotificationSettings
import com.saplayer.app.domain.model.NotificationStyle
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Persists notification style and button preferences (M6, FR-N2) in the shared DataStore. */
@Singleton
class NotificationSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<NotificationSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            NotificationSettings(
                style = NotificationStyle.fromKey(preferences[KEY_STYLE]),
                dynamicColor = preferences[KEY_DYNAMIC_COLOR] ?: true,
                showOnLockScreen = preferences[KEY_LOCK_SCREEN] ?: true,
                showShuffleButton = preferences[KEY_BUTTON_SHUFFLE] ?: true,
                showRepeatButton = preferences[KEY_BUTTON_REPEAT] ?: true,
            )
        }

    suspend fun setStyle(style: NotificationStyle) {
        dataStore.edit { preferences ->
            preferences[KEY_STYLE] = style.storageKey
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setShowOnLockScreen(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_LOCK_SCREEN] = enabled
        }
    }

    suspend fun setShuffleButton(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_BUTTON_SHUFFLE] = enabled
        }
    }

    suspend fun setRepeatButton(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_BUTTON_REPEAT] = enabled
        }
    }

    private companion object {
        val KEY_STYLE = stringPreferencesKey("notification_style")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("notification_dynamic_color")
        val KEY_LOCK_SCREEN = booleanPreferencesKey("notification_lock_screen")
        val KEY_BUTTON_SHUFFLE = booleanPreferencesKey("notification_button_shuffle")
        val KEY_BUTTON_REPEAT = booleanPreferencesKey("notification_button_repeat")
    }
}
