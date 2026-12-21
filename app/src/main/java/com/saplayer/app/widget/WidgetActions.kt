package com.saplayer.app.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.saplayer.app.MainActivity
import com.saplayer.app.player.PlaybackService
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Widget action callbacks; each forwards one playback command to the player service. */
class WidgetPlayPauseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackCommands.send(context, WidgetPlaybackCommands.TOGGLE_PLAY_PAUSE)
    }
}

class WidgetPreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackCommands.send(context, WidgetPlaybackCommands.PREVIOUS)
    }
}

class WidgetNextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackCommands.send(context, WidgetPlaybackCommands.NEXT)
    }
}

class WidgetShuffleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackCommands.send(context, WidgetPlaybackCommands.TOGGLE_SHUFFLE)
    }
}

class WidgetRepeatAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackCommands.send(context, WidgetPlaybackCommands.CYCLE_REPEAT)
    }
}

/** Connects a short-lived [MediaController] to [PlaybackService] and runs one player command. */
object WidgetPlaybackCommands {
    const val TOGGLE_PLAY_PAUSE = "toggle_play_pause"
    const val NEXT = "next"
    const val PREVIOUS = "previous"
    const val TOGGLE_SHUFFLE = "toggle_shuffle"
    const val CYCLE_REPEAT = "cycle_repeat"

    suspend fun send(context: Context, command: String) {
        val appContext = context.applicationContext
        // Glance invokes callbacks on a background dispatcher; MediaController requires its
        // application looper (the main thread) for connecting, commands, and release.
        withContext(Dispatchers.Main) {
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, PlaybackService::class.java),
            )
            val future = MediaController.Builder(appContext, sessionToken).buildAsync()
            try {
                val controller = future.awaitController(appContext)
                when (command) {
                    TOGGLE_PLAY_PAUSE -> togglePlayPause(appContext, controller)
                    NEXT -> if (controller.mediaItemCount > 0) controller.seekToNextMediaItem()
                    PREVIOUS -> if (controller.mediaItemCount > 0) {
                        controller.seekToPreviousMediaItem()
                    }
                    TOGGLE_SHUFFLE -> {
                        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
                    }
                    CYCLE_REPEAT -> {
                        controller.repeatMode = when (controller.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The playback service is not reachable; the widget keeps its last snapshot.
            } finally {
                MediaController.releaseFuture(future)
            }
        }
    }

    private fun togglePlayPause(context: Context, controller: MediaController) {
        if (controller.mediaItemCount == 0) {
            // The service was stopped and has no queue; bring the app back to start playback.
            openApp(context)
            return
        }
        val state = controller.playbackState
        if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
            controller.seekTo(0, 0L)
            controller.prepare()
            controller.play()
        } else if (controller.playWhenReady) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    private fun openApp(context: Context) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Ignore: the launcher may block background activity starts.
        }
    }

    private suspend fun ListenableFuture<MediaController>.awaitController(
        context: Context,
    ): MediaController = suspendCancellableCoroutine { continuation ->
        addListener(
            {
                try {
                    val controller = get()
                    if (continuation.isActive) continuation.resume(controller)
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }
}
