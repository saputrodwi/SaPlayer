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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saplayer.app.library.LibraryViewModel
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.ui.library.LibraryRoute
import com.saplayer.app.ui.player.PlayerRoute
import com.saplayer.app.ui.theme.SaPlayerTheme

/**
 * Root of the SaPlayer UI. M2 hosts the library with a mini player that opens
 * the working player screen; the full Now Playing screen and themes arrive in M3.
 */
@Composable
fun SaPlayerApp() {
    SaPlayerTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            SaPlayerRoot()
        }
    }
}

@Composable
private fun SaPlayerRoot(
    playerViewModel: PlayerViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
) {
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    if (showPlayer) {
        PlayerRoute(
            viewModel = playerViewModel,
            onBack = { showPlayer = false },
        )
    } else {
        LibraryRoute(
            viewModel = libraryViewModel,
            playerViewModel = playerViewModel,
            onOpenPlayer = { showPlayer = true },
        )
    }
}
