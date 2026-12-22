package com.saplayer.app.ui.audio

import android.content.Context
import androidx.lifecycle.ViewModel
import com.saplayer.app.domain.model.EqualizerPreset
import com.saplayer.app.player.AudioEffectsController
import com.saplayer.app.player.AudioEffectsState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class AudioEffectsViewModel @Inject constructor(
    private val controller: AudioEffectsController,
) : ViewModel() {

    val state: StateFlow<AudioEffectsState> = controller.state

    fun setEffectsEnabled(enabled: Boolean) = controller.setEffectsEnabled(enabled)

    fun selectPreset(preset: EqualizerPreset) = controller.selectPreset(preset)

    fun saveCustomPreset(levelsMb: List<Int>) = controller.saveCustomPreset(levelsMb)

    fun previewCustomLevels(levelsMb: List<Int>) = controller.previewCustomLevels(levelsMb)

    fun previewBassBoost(strength: Int) = controller.previewBassBoost(strength)

    fun previewVirtualizer(strength: Int) = controller.previewVirtualizer(strength)

    fun setBassBoost(strength: Int) = controller.setBassBoost(strength)

    fun setVirtualizer(strength: Int) = controller.setVirtualizer(strength)

    fun setGaplessEnabled(enabled: Boolean) = controller.setGaplessEnabled(enabled)

    fun setCrossfadeSeconds(seconds: Int) = controller.setCrossfadeSeconds(seconds)

    fun setPlaybackSpeedPercent(percent: Int) = controller.setPlaybackSpeedPercent(percent)

    fun setPlaybackPitchPercent(percent: Int) = controller.setPlaybackPitchPercent(percent)

    fun setResumeOnHeadsetReconnect(enabled: Boolean) =
        controller.setResumeOnHeadsetReconnect(enabled)

    fun openSystemPanel(context: Context): Boolean = controller.openSystemPanel(context)
}
