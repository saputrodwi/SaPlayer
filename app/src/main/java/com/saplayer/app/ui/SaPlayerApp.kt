package com.saplayer.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saplayer.app.library.LibraryViewModel
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.ui.library.LibraryRoute
import com.saplayer.app.ui.player.PlayerRoute
import com.saplayer.app.ui.settings.SettingsRoute
import com.saplayer.app.ui.settings.SettingsViewModel
import com.saplayer.app.ui.theme.SaPlayerTheme

/**
 * Root of the SaPlayer UI. Applies the persisted theme live and switches between the
 * library, the full Now Playing screen, and the appearance settings overlay.
 */
@Composable
fun SaPlayerApp(settingsViewModel: SettingsViewModel = viewModel()) {
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    SaPlayerTheme(
        themeMode = settings.mode,
        theme = settings.theme,
        gradientIntensity = settings.gradientIntensity,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            SaPlayerRoot(settingsViewModel = settingsViewModel)
        }
    }
}

@Composable
private fun SaPlayerRoot(
    settingsViewModel: SettingsViewModel,
    playerViewModel: PlayerViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
) {
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    when {
        showSettings -> SettingsRoute(
            viewModel = settingsViewModel,
            onBack = { showSettings = false },
        )

        showPlayer -> PlayerRoute(
            viewModel = playerViewModel,
            onBack = { showPlayer = false },
            onOpenSettings = { showSettings = true },
        )

        else -> LibraryRoute(
            viewModel = libraryViewModel,
            playerViewModel = playerViewModel,
            onOpenPlayer = { showPlayer = true },
            onOpenSettings = { showSettings = true },
        )
    }
}
