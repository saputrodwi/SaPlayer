package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.saplayer.app.domain.model.AppSettings
import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.ThemeMode
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            val mode = when (preferences[KEY_MODE]) {
                ThemeMode.LIGHT.name -> ThemeMode.LIGHT
                ThemeMode.DARK.name -> ThemeMode.DARK
                ThemeMode.AMOLED.name -> ThemeMode.AMOLED
                else -> ThemeMode.SYSTEM
            }
            val intensity = when (preferences[KEY_INTENSITY]) {
                GradientIntensity.FULL.name -> GradientIntensity.FULL
                else -> GradientIntensity.SUBTLE
            }
            AppSettings(
                theme = AppTheme.fromKey(preferences[KEY_THEME]),
                mode = mode,
                gradientIntensity = intensity,
            )
        }

    suspend fun setTheme(theme: AppTheme) {
        dataStore.edit { preferences ->
            preferences[KEY_THEME] = theme.storageKey
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[KEY_MODE] = mode.name
        }
    }

    suspend fun setGradientIntensity(intensity: GradientIntensity) {
        dataStore.edit { preferences ->
            preferences[KEY_INTENSITY] = intensity.name
        }
    }

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme")
        val KEY_MODE = stringPreferencesKey("theme_mode")
        val KEY_INTENSITY = stringPreferencesKey("gradient_intensity")
    }
}
