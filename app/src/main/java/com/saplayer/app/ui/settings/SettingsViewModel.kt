package com.saplayer.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saplayer.app.data.library.LibraryScanStatusRepository
import com.saplayer.app.data.settings.AudioSettingsRepository
import com.saplayer.app.data.settings.LyricsSettingsRepository
import com.saplayer.app.data.settings.NotificationSettingsRepository
import com.saplayer.app.data.settings.SettingsRepository
import com.saplayer.app.domain.model.AppSettings
import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.AudioSettings
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.LibraryScanSummary
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.NotificationSettings
import com.saplayer.app.domain.model.NotificationStyle
import com.saplayer.app.domain.model.RecentAppsAction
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
    private val notificationSettingsRepository: NotificationSettingsRepository,
    private val scanStatusRepository: LibraryScanStatusRepository,
    private val audioSettingsRepository: AudioSettingsRepository,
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

    val notificationSettings: StateFlow<NotificationSettings> =
        notificationSettingsRepository.settings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = NotificationSettings(),
        )

    val scanSummary: StateFlow<LibraryScanSummary?> = scanStatusRepository.lastSummary.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = null,
    )

    val audioSettings: StateFlow<AudioSettings> = audioSettingsRepository.audioSettings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = AudioSettings(),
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

    fun setNotificationStyle(style: NotificationStyle) {
        viewModelScope.launch { notificationSettingsRepository.setStyle(style) }
    }

    fun setNotificationDynamicColor(enabled: Boolean) {
        viewModelScope.launch { notificationSettingsRepository.setDynamicColor(enabled) }
    }

    fun setNotificationLockScreen(enabled: Boolean) {
        viewModelScope.launch { notificationSettingsRepository.setShowOnLockScreen(enabled) }
    }

    fun setNotificationShuffleButton(enabled: Boolean) {
        viewModelScope.launch { notificationSettingsRepository.setShuffleButton(enabled) }
    }

    fun setNotificationRepeatButton(enabled: Boolean) {
        viewModelScope.launch { notificationSettingsRepository.setRepeatButton(enabled) }
    }

    fun setRecentAppsAction(action: RecentAppsAction) {
        viewModelScope.launch { audioSettingsRepository.setRecentAppsAction(action) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
