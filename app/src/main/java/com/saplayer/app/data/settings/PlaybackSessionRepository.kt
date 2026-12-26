package com.saplayer.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.saplayer.app.domain.PlaybackSessionCodec
import com.saplayer.app.domain.model.SavedPlaybackSession
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Persists the last queue, current item and position for restoring playback (FR-4.5). */
@Singleton
class PlaybackSessionRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun load(): SavedPlaybackSession? {
        val encoded = try {
            dataStore.data.first()[KEY_LAST_SESSION]
        } catch (e: IOException) {
            return null
        }
        return PlaybackSessionCodec.decode(encoded)
    }

    suspend fun save(session: SavedPlaybackSession?) {
        dataStore.edit { preferences ->
            if (session == null || session.items.isEmpty()) {
                preferences.remove(KEY_LAST_SESSION)
            } else {
                preferences[KEY_LAST_SESSION] = PlaybackSessionCodec.encode(session)
            }
        }
    }

    /**
     * Writes [session] synchronously so it completes before the service or task teardown
     * continues. Used by recent-apps stop handling and Activity/Service destruction fallbacks.
     */
    fun saveBlocking(session: SavedPlaybackSession?): Boolean =
        try {
            runBlocking { save(session) }
            true
        } catch (e: Exception) {
            false
        }

    /**
     * Writes [session] on an application-lifetime scope so a save started from
     * `onTaskRemoved` survives the service teardown that follows `pauseAllPlayersAndStopSelf()`.
     */
    fun saveAsync(session: SavedPlaybackSession?, onComplete: (() -> Unit)? = null) {
        scope.launch {
            try {
                save(session)
            } catch (e: Exception) {
                // Best-effort: an unwritable snapshot must not block stopping the service.
            } finally {
                val callback = onComplete
                if (callback != null) {
                    withContext(Dispatchers.Main.immediate) {
                        callback()
                    }
                }
            }
        }
    }

    private companion object {
        val KEY_LAST_SESSION = stringPreferencesKey("playback_last_session")
    }
}
