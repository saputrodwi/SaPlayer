package com.saplayer.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saplayer.app.data.settings.LyricsSettingsRepository
import com.saplayer.app.data.settings.SettingsRepository
import com.saplayer.app.domain.model.AppSettings
import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val lyricsSettingsRepository: LyricsSettingsRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = AppSettings(),
    )

    val lyricsSettings: StateFlow<LyricsSettings> = lyricsSettingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = LyricsSettings(),
    )

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { repository.setTheme(theme) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setGradientIntensity(intensity: GradientIntensity) {
        viewModelScope.launch { repository.setGradientIntensity(intensity) }
    }

    fun setOnlineLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { lyricsSettingsRepository.setOnlineEnabled(enabled) }
    }

    fun setLyricsWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch { lyricsSettingsRepository.setWifiOnly(wifiOnly) }
    }

    fun setLyricsAutoSearch(autoSearch: Boolean) {
        viewModelScope.launch { lyricsSettingsRepository.setAutoSearch(autoSearch) }
    }

    fun acknowledgeOnlineLyricsPrivacy() {
        viewModelScope.launch { lyricsSettingsRepository.acknowledgeOnlinePrivacy() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
