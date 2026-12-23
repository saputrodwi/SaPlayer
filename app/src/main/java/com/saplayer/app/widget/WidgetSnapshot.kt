package com.saplayer.app.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState

/** Player/theme snapshot rendered by the home-screen widgets (FR-10.3). */
data class WidgetSnapshot(
    val hasTrack: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatOrdinal: Int = 0,
    val themeKey: String = "",
    val modeName: String = "",
    val artworkPath: String = "",
    val artworkLoading: Boolean = false,
)

/** Glance state keys shared between the service (writer) and the widget (reader). */
object WidgetStateKeys {
    val HAS_TRACK = booleanPreferencesKey("widget_has_track")
    val TITLE = stringPreferencesKey("widget_title")
    val ARTIST = stringPreferencesKey("widget_artist")
    val ALBUM = stringPreferencesKey("widget_album")
    val IS_PLAYING = booleanPreferencesKey("widget_is_playing")
    val POSITION_MS = longPreferencesKey("widget_position_ms")
    val DURATION_MS = longPreferencesKey("widget_duration_ms")
    val SHUFFLE = booleanPreferencesKey("widget_shuffle")
    val REPEAT_ORDINAL = intPreferencesKey("widget_repeat_ordinal")
    val THEME_KEY = stringPreferencesKey("widget_theme_key")
    val MODE_NAME = stringPreferencesKey("widget_mode_name")
    val ARTWORK_PATH = stringPreferencesKey("widget_artwork_path")
    val ARTWORK_LOADING = booleanPreferencesKey("widget_artwork_loading")
}

/** Writes a snapshot to every placed SaPlayer widget and asks Glance to re-render it. */
suspend fun updateSaPlayerWidgets(context: Context, snapshot: WidgetSnapshot) {
    val appContext = context.applicationContext
    val manager = GlanceAppWidgetManager(appContext)
    val ids = manager.getGlanceIds(SaPlayerWidget::class.java)
    if (ids.isEmpty()) return
    val widget = SaPlayerWidget()
    for (glanceId in ids) {
        updateAppWidgetState(appContext, glanceId) { preferences ->
            preferences[WidgetStateKeys.HAS_TRACK] = snapshot.hasTrack
            preferences[WidgetStateKeys.TITLE] = snapshot.title
            preferences[WidgetStateKeys.ARTIST] = snapshot.artist
            preferences[WidgetStateKeys.ALBUM] = snapshot.album
            preferences[WidgetStateKeys.IS_PLAYING] = snapshot.isPlaying
            preferences[WidgetStateKeys.POSITION_MS] = snapshot.positionMs
            preferences[WidgetStateKeys.DURATION_MS] = snapshot.durationMs
            preferences[WidgetStateKeys.SHUFFLE] = snapshot.shuffleEnabled
            preferences[WidgetStateKeys.REPEAT_ORDINAL] = snapshot.repeatOrdinal
            preferences[WidgetStateKeys.THEME_KEY] = snapshot.themeKey
            preferences[WidgetStateKeys.MODE_NAME] = snapshot.modeName
            preferences[WidgetStateKeys.ARTWORK_PATH] = snapshot.artworkPath
            preferences[WidgetStateKeys.ARTWORK_LOADING] = snapshot.artworkLoading
        }
        widget.update(appContext, glanceId)
    }
}

/** Reads the current snapshot keys from the widget's DataStore preferences. */
internal fun Preferences.toWidgetSnapshot(): WidgetSnapshot = WidgetSnapshot(
    hasTrack = this[WidgetStateKeys.HAS_TRACK] ?: false,
    title = this[WidgetStateKeys.TITLE].orEmpty(),
    artist = this[WidgetStateKeys.ARTIST].orEmpty(),
    album = this[WidgetStateKeys.ALBUM].orEmpty(),
    isPlaying = this[WidgetStateKeys.IS_PLAYING] ?: false,
    positionMs = this[WidgetStateKeys.POSITION_MS] ?: 0L,
    durationMs = this[WidgetStateKeys.DURATION_MS] ?: 0L,
    shuffleEnabled = this[WidgetStateKeys.SHUFFLE] ?: false,
    repeatOrdinal = this[WidgetStateKeys.REPEAT_ORDINAL] ?: 0,
    themeKey = this[WidgetStateKeys.THEME_KEY].orEmpty(),
    modeName = this[WidgetStateKeys.MODE_NAME].orEmpty(),
    artworkPath = this[WidgetStateKeys.ARTWORK_PATH].orEmpty(),
    artworkLoading = this[WidgetStateKeys.ARTWORK_LOADING] ?: false,
)
