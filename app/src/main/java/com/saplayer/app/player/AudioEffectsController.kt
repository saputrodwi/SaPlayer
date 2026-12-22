package com.saplayer.app.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import androidx.compose.runtime.Immutable
import com.saplayer.app.data.settings.AudioSettingsRepository
import com.saplayer.app.domain.EqualizerCurves
import com.saplayer.app.domain.model.AudioSettings
import com.saplayer.app.domain.model.EFFECT_STRENGTH_MAX
import com.saplayer.app.domain.model.EqualizerPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class AudioEffectCapabilities(
    val equalizerSupported: Boolean = false,
    val bassBoostSupported: Boolean = false,
    val virtualizerSupported: Boolean = false,
    val bandFrequenciesHz: List<Int> = emptyList(),
    val bandLevelMinMb: Int = EqualizerCurves.DEFAULT_MIN_MB,
    val bandLevelMaxMb: Int = EqualizerCurves.DEFAULT_MAX_MB,
) {
    val anySupported: Boolean
        get() = equalizerSupported || bassBoostSupported || virtualizerSupported
}

@Immutable
data class AudioEffectsState(
    val settings: AudioSettings = AudioSettings(),
    val capabilities: AudioEffectCapabilities = AudioEffectCapabilities(),
    val audioSessionId: Int = 0,
    val systemPanelAvailable: Boolean = false,
)

/**
 * Owns the Android AudioEffect instances attached to the playback service's audio session.
 * Effects are only instantiated while the global effects switch is on, so external equalizer apps
 * can take control of the same session without fighting a disabled built-in effect chain.
 */
@Singleton
class AudioEffectsController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: AudioSettingsRepository,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()
    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    private var currentSettings = AudioSettings()
    private var capabilities = AudioEffectCapabilities()
    private var sessionId = 0
    private var systemPanelAvailable = false
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    init {
        scope.launch {
            repository.audioSettings.collect { settings ->
                synchronized(lock) {
                    currentSettings = settings
                    applySettingsLocked(settings)
                    publishLocked()
                }
            }
        }
    }

    /** Attaches to the player's stable audio session and announces it to external EQ apps. */
    fun attachSession(newSessionId: Int) {
        if (newSessionId <= 0) return
        var previousSession = 0
        synchronized(lock) {
            if (sessionId == newSessionId) return
            previousSession = sessionId
            releaseEffectsLocked()
            sessionId = newSessionId
            capabilities = probeCapabilitiesLocked(newSessionId)
            systemPanelAvailable = hasSystemPanel(newSessionId)
            applySettingsLocked(currentSettings)
            publishLocked()
        }
        if (previousSession > 0) {
            broadcastSessionClosed(previousSession)
        }
        broadcastSessionOpened(newSessionId)
    }

    fun detachSession(removeSessionId: Int) {
        if (removeSessionId <= 0) return
        var detached = false
        synchronized(lock) {
            if (sessionId != removeSessionId) return
            releaseEffectsLocked()
            sessionId = 0
            capabilities = AudioEffectCapabilities()
            systemPanelAvailable = false
            publishLocked()
            detached = true
        }
        if (detached) {
            broadcastSessionClosed(removeSessionId)
        }
    }

    fun setEffectsEnabled(enabled: Boolean) {
        scope.launch { repository.setEffectsEnabled(enabled) }
    }

    fun selectPreset(preset: EqualizerPreset) {
        scope.launch { repository.setPreset(preset) }
    }

    fun saveCustomPreset(levelsMb: List<Int>) {
        scope.launch { repository.setCustomPreset(levelsMb) }
    }

    /**
     * Applies band gains to the live equalizer while a slider is dragged. Nothing is written to
     * DataStore until the drag ends, so rapid pointer events stay smooth and leak-free.
     */
    fun previewCustomLevels(levelsMb: List<Int>) {
        synchronized(lock) {
            if (sessionId <= 0 || !currentSettings.effectsEnabled) return
            val effect = equalizer ?: return
            val bandFrequencies = capabilities.bandFrequenciesHz
            if (bandFrequencies.isEmpty()) return
            val low = capabilities.bandLevelMinMb
            val high = capabilities.bandLevelMaxMb
            try {
                val count = minOf(bandFrequencies.size, levelsMb.size)
                for (index in 0 until count) {
                    val level = levelsMb[index].coerceIn(low, high)
                    effect.setBandLevel(index.toShort(), level.toShort())
                }
                effect.setEnabled(true)
            } catch (e: Exception) {
                releaseEqualizerLocked()
                capabilities = capabilities.copy(
                    equalizerSupported = false,
                    bandFrequenciesHz = emptyList(),
                )
                publishLocked()
            }
        }
    }

    fun previewBassBoost(strength: Int) {
        synchronized(lock) {
            if (sessionId <= 0 || !currentSettings.effectsEnabled) return
            val effect = bassBoost ?: return
            try {
                effect.setStrength(strength.coerceIn(0, EFFECT_STRENGTH_MAX).toShort())
                effect.setEnabled(true)
            } catch (e: Exception) {
                releaseBassBoostLocked()
                capabilities = capabilities.copy(bassBoostSupported = false)
                publishLocked()
            }
        }
    }

    fun previewVirtualizer(strength: Int) {
        synchronized(lock) {
            if (sessionId <= 0 || !currentSettings.effectsEnabled) return
            val effect = virtualizer ?: return
            try {
                effect.setStrength(strength.coerceIn(0, EFFECT_STRENGTH_MAX).toShort())
                effect.setEnabled(true)
            } catch (e: Exception) {
                releaseVirtualizerLocked()
                capabilities = capabilities.copy(virtualizerSupported = false)
                publishLocked()
            }
        }
    }

    fun setBassBoost(strength: Int) {
        scope.launch { repository.setBassBoost(strength) }
    }

    fun setVirtualizer(strength: Int) {
        scope.launch { repository.setVirtualizer(strength) }
    }

    fun setGaplessEnabled(enabled: Boolean) {
        scope.launch { repository.setGaplessEnabled(enabled) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        scope.launch { repository.setCrossfadeSeconds(seconds) }
    }

    fun setPlaybackSpeedPercent(percent: Int) {
        scope.launch { repository.setPlaybackSpeedPercent(percent) }
    }

    fun setPlaybackPitchPercent(percent: Int) {
        scope.launch { repository.setPlaybackPitchPercent(percent) }
    }

    fun setResumeOnHeadsetReconnect(enabled: Boolean) {
        scope.launch { repository.setResumeOnHeadsetReconnect(enabled) }
    }

    /** Opens the device equalizer panel if an activity handles the standard effect panel intent. */
    fun openSystemPanel(context: Context): Boolean {
        val activeSession = synchronized(lock) { sessionId }
        if (activeSession <= 0) return false
        val intent = panelIntent(activeSession)
        val resolved = try {
            intent.resolveActivity(context.packageManager)
        } catch (e: Exception) {
            null
        }
        if (resolved == null) return false
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun applySettingsLocked(settings: AudioSettings) {
        if (sessionId <= 0) return
        if (!settings.effectsEnabled) {
            releaseEffectsLocked()
            return
        }
        ensureEffectsLocked()
        equalizer?.let { effect ->
            try {
                val bandFrequencies = capabilities.bandFrequenciesHz
                if (bandFrequencies.isNotEmpty()) {
                    val levels = EqualizerCurves.levelsFor(
                        preset = settings.preset,
                        bandFrequenciesHz = bandFrequencies,
                        minMb = capabilities.bandLevelMinMb,
                        maxMb = capabilities.bandLevelMaxMb,
                        customLevelsMb = settings.customBandLevelsMb,
                    )
                    for (index in levels.indices) {
                        effect.setBandLevel(index.toShort(), levels[index].toShort())
                    }
                }
                effect.setEnabled(true)
            } catch (e: Exception) {
                releaseEqualizerLocked()
                capabilities = capabilities.copy(
                    equalizerSupported = false,
                    bandFrequenciesHz = emptyList(),
                )
            }
        }
        bassBoost?.let { effect ->
            try {
                effect.setStrength(
                    settings.bassBoost.coerceIn(0, EFFECT_STRENGTH_MAX).toShort(),
                )
                effect.setEnabled(true)
            } catch (e: Exception) {
                releaseBassBoostLocked()
                capabilities = capabilities.copy(bassBoostSupported = false)
            }
        }
        virtualizer?.let { effect ->
            try {
                effect.setStrength(
                    settings.virtualizer.coerceIn(0, EFFECT_STRENGTH_MAX).toShort(),
                )
                effect.setEnabled(true)
            } catch (e: Exception) {
                releaseVirtualizerLocked()
                capabilities = capabilities.copy(virtualizerSupported = false)
            }
        }
    }

    private fun ensureEffectsLocked() {
        if (equalizer == null && capabilities.equalizerSupported) {
            equalizer = try {
                Equalizer(0, sessionId)
            } catch (e: Exception) {
                capabilities = capabilities.copy(
                    equalizerSupported = false,
                    bandFrequenciesHz = emptyList(),
                )
                null
            }
        }
        if (bassBoost == null && capabilities.bassBoostSupported) {
            bassBoost = try {
                BassBoost(0, sessionId)
            } catch (e: Exception) {
                capabilities = capabilities.copy(bassBoostSupported = false)
                null
            }
        }
        if (virtualizer == null && capabilities.virtualizerSupported) {
            virtualizer = try {
                Virtualizer(0, sessionId)
            } catch (e: Exception) {
                capabilities = capabilities.copy(virtualizerSupported = false)
                null
            }
        }
    }

    private fun probeCapabilitiesLocked(id: Int): AudioEffectCapabilities {
        var result = AudioEffectCapabilities()
        val probeEqualizer = try {
            Equalizer(0, id)
        } catch (e: Exception) {
            null
        }
        if (probeEqualizer != null) {
            try {
                val bandCount = probeEqualizer.getNumberOfBands().toInt().coerceIn(0, MAX_BANDS)
                val range = probeEqualizer.getBandLevelRange()
                val rangeMin = if (range != null && range.size >= 2) {
                    range[0].toInt()
                } else {
                    EqualizerCurves.DEFAULT_MIN_MB
                }
                val rangeMax = if (range != null && range.size >= 2) {
                    range[1].toInt()
                } else {
                    EqualizerCurves.DEFAULT_MAX_MB
                }
                val validRange = rangeMin < rangeMax
                val frequencies = (0 until bandCount).map { index ->
                    val centerMilliHz = probeEqualizer.getCenterFreq(index.toShort())
                    if (centerMilliHz > 0) {
                        (centerMilliHz / 1_000).coerceAtLeast(1)
                    } else {
                        EqualizerCurves.anchorFrequenciesHz.getOrElse(index) { 1_000 }
                    }
                }
                result = result.copy(
                    equalizerSupported = bandCount > 0,
                    bandFrequenciesHz = frequencies,
                    bandLevelMinMb = if (validRange) rangeMin else EqualizerCurves.DEFAULT_MIN_MB,
                    bandLevelMaxMb = if (validRange) rangeMax else EqualizerCurves.DEFAULT_MAX_MB,
                )
            } catch (e: Exception) {
                // Treat as unsupported; controls will be disabled with an explanation in UI.
            } finally {
                safeRelease(probeEqualizer)
            }
        }
        result = result.copy(
            bassBoostSupported = probeEffect { BassBoost(0, id) },
            virtualizerSupported = probeEffect { Virtualizer(0, id) },
        )
        return result
    }

    private fun probeEffect(create: () -> AudioEffect): Boolean = try {
        val effect = create()
        safeRelease(effect)
        true
    } catch (e: Exception) {
        false
    }

    private fun releaseEffectsLocked() {
        releaseEqualizerLocked()
        releaseBassBoostLocked()
        releaseVirtualizerLocked()
    }

    private fun releaseEqualizerLocked() {
        safeRelease(equalizer)
        equalizer = null
    }

    private fun releaseBassBoostLocked() {
        safeRelease(bassBoost)
        bassBoost = null
    }

    private fun releaseVirtualizerLocked() {
        safeRelease(virtualizer)
        virtualizer = null
    }

    private fun safeRelease(effect: AudioEffect?) {
        if (effect == null) return
        try {
            effect.release()
        } catch (e: Exception) {
            // Already released or controller lost; nothing else to clean up.
        }
    }

    private fun publishLocked() {
        _state.value = AudioEffectsState(
            settings = currentSettings,
            capabilities = capabilities,
            audioSessionId = sessionId,
            systemPanelAvailable = systemPanelAvailable,
        )
    }

    private fun panelIntent(targetSessionId: Int): Intent =
        Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, targetSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }

    private fun hasSystemPanel(targetSessionId: Int): Boolean = try {
        panelIntent(targetSessionId).resolveActivity(context.packageManager) != null
    } catch (e: Exception) {
        false
    }

    private fun broadcastSessionOpened(targetSessionId: Int) {
        broadcastSession(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, targetSessionId)
    }

    private fun broadcastSessionClosed(targetSessionId: Int) {
        broadcastSession(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION, targetSessionId)
    }

    private fun broadcastSession(action: String, targetSessionId: Int) {
        try {
            val intent = Intent(action).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, targetSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            // External equalizer announcements are best-effort and never block playback.
        }
    }

    private companion object {
        const val MAX_BANDS = 32
    }
}
