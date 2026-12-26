package com.saplayer.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.ui.SaPlayerApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var openPlayerRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && consumeOpenPlayerIntent(intent)) {
            openPlayerRequest += 1
        }
        enableEdgeToEdge()
        setContent {
            SaPlayerApp(openPlayerRequest = openPlayerRequest)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (consumeOpenPlayerIntent(intent)) {
            openPlayerRequest += 1
        }
    }

    override fun onDestroy() {
        // Persist on real finish (e.g. recents); rotation must keep the service untouched.
        if (isFinishing && !isChangingConfigurations) {
            try {
                ViewModelProvider(this).get(PlayerViewModel::class.java).saveSessionBlocking()
            } catch (e: Exception) {
                Log.w("PlaybackService", "MainActivity finishing session save failed", e)
            }
        }
        super.onDestroy()
    }

    private fun consumeOpenPlayerIntent(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) != true) return false
        intent.removeExtra(EXTRA_OPEN_PLAYER)
        return true
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.saplayer.app.extra.OPEN_PLAYER"
    }
}
