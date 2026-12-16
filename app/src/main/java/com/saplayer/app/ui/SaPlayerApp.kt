package com.saplayer.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.saplayer.app.ui.player.PlayerRoute
import com.saplayer.app.ui.theme.SaPlayerTheme

/**
 * Root of the SaPlayer UI. M1 hosts the core player screen only;
 * library, navigation, and the full Now Playing screen arrive in later milestones.
 */
@Composable
fun SaPlayerApp() {
    SaPlayerTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            PlayerRoute()
        }
    }
}
