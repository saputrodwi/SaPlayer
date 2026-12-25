package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.saplayer.app.domain.CrossfadeRules
import com.saplayer.app.domain.EqualizerCurves
import com.saplayer.app.domain.PlaybackSpeedRules
import com.saplayer.app.domain.model.AudioSettings
import com.saplayer.app.domain.model.EFFECT_STRENGTH_MAX
import com.saplayer.app.domain.model.EqualizerPreset
import com.saplayer.app.domain.model.RecentAppsAction
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Persists M4 audio preferences in the shared `saplayer_settings` DataStore. */
@Singleton
class AudioSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val audioSettings: Flow<AudioSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            AudioSettings(
                effectsEnabled = preferences[KEY_EFFECTS_ENABLED] ?: false,
                preset = EqualizerPreset.fromKey(preferences[KEY_PRESET]),
                customBandLevelsMb = EqualizerCurves.decodeLevels(preferences[KEY_CUSTOM_LEVELS]),
                bassBoost = (preferences[KEY_BASS_BOOST] ?: 0).coerceIn(0, EFFECT_STRENGTH_MAX),
                virtualizer = (preferences[KEY_VIRTUALIZER] ?: 0).coerceIn(0, EFFECT_STRENGTH_MAX),
                gaplessEnabled = preferences[KEY_GAPLESS_ENABLED] ?: true,
                crossfadeSeconds = CrossfadeRules.clampSeconds(preferences[KEY_CROSSFADE_SECONDS] ?: 0),
                playbackSpeedPercent = PlaybackSpeedRules.clampPercent(
                    preferences[KEY_PLAYBACK_SPEED_PERCENT] ?: PlaybackSpeedRules.DEFAULT_PERCENT,
                ),
                playbackPitchPercent = PlaybackSpeedRules.clampPitchPercent(
                    preferences[KEY_PLAYBACK_PITCH_PERCENT] ?: PlaybackSpeedRules.DEFAULT_PERCENT,
                ),
                resumeOnHeadsetReconnect = preferences[KEY_RESUME_ON_RECONNECT] ?: false,
                recentAppsAction = RecentAppsAction.fromKey(preferences[KEY_RECENT_APPS_ACTION]),
            )
        }

    suspend fun setEffectsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_EFFECTS_ENABLED] = enabled
        }
    }

    suspend fun setPreset(preset: EqualizerPreset) {
        dataStore.edit { preferences ->
            preferences[KEY_PRESET] = preset.storageKey
        }
    }

    /** Saves custom band levels and selects the custom preset in one atomic edit. */
    suspend fun setCustomPreset(levelsMb: List<Int>) {
        dataStore.edit { preferences ->
            preferences[KEY_CUSTOM_LEVELS] = EqualizerCurves.encodeLevels(levelsMb)
            preferences[KEY_PRESET] = EqualizerPreset.CUSTOM.storageKey
        }
    }

    suspend fun setBassBoost(strength: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_BASS_BOOST] = strength.coerceIn(0, EFFECT_STRENGTH_MAX)
        }
    }

    suspend fun setVirtualizer(strength: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_VIRTUALIZER] = strength.coerceIn(0, EFFECT_STRENGTH_MAX)
        }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_GAPLESS_ENABLED] = enabled
        }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_CROSSFADE_SECONDS] = CrossfadeRules.clampSeconds(seconds)
        }
    }

    suspend fun setPlaybackSpeedPercent(percent: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_PLAYBACK_SPEED_PERCENT] = PlaybackSpeedRules.clampPercent(percent)
        }
    }

    suspend fun setPlaybackPitchPercent(percent: Int) {
        dataStore.edit { preferences ->
            preferences[KEY_PLAYBACK_PITCH_PERCENT] = PlaybackSpeedRules.clampPitchPercent(percent)
        }
    }

    suspend fun setResumeOnHeadsetReconnect(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KEY_RESUME_ON_RECONNECT] = enabled
        }
    }

    suspend fun setRecentAppsAction(action: RecentAppsAction) {
        dataStore.edit { preferences ->
            preferences[KEY_RECENT_APPS_ACTION] = action.storageKey
        }
    }

    private companion object {
        val KEY_EFFECTS_ENABLED = booleanPreferencesKey("audio_effects_enabled")
        val KEY_PRESET = stringPreferencesKey("audio_eq_preset")
        val KEY_CUSTOM_LEVELS = stringPreferencesKey("audio_eq_custom_levels")
        val KEY_BASS_BOOST = intPreferencesKey("audio_bass_boost")
        val KEY_VIRTUALIZER = intPreferencesKey("audio_virtualizer")
        val KEY_GAPLESS_ENABLED = booleanPreferencesKey("audio_gapless_enabled")
        val KEY_CROSSFADE_SECONDS = intPreferencesKey("audio_crossfade_seconds")
        val KEY_PLAYBACK_SPEED_PERCENT = intPreferencesKey("audio_playback_speed_percent")
        val KEY_PLAYBACK_PITCH_PERCENT = intPreferencesKey("audio_playback_pitch_percent")
        val KEY_RESUME_ON_RECONNECT = booleanPreferencesKey("audio_resume_on_headset_reconnect")
        val KEY_RECENT_APPS_ACTION = stringPreferencesKey("playback_recent_apps_action")
    }
}
