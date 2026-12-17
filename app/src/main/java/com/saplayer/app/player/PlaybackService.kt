package com.saplayer.app.player

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.saplayer.app.MainActivity
import com.saplayer.app.R
import com.saplayer.app.data.library.LibraryRepository
import com.saplayer.app.data.settings.AudioSettingsRepository
import com.saplayer.app.domain.CrossfadeRules
import com.saplayer.app.domain.model.AudioSettings
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@AndroidEntryPoint
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var audioEffectsController: AudioEffectsController

    @Inject
    lateinit var sleepTimerController: SleepTimerController

    @Inject
    lateinit var audioSettingsRepository: AudioSettingsRepository

    @Inject
    lateinit var libraryRepository: LibraryRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var currentSettings = AudioSettings()
    private var sleepTimerJob: Job? = null
    private var gapJob: Job? = null
    private var volumeTickerJob: Job? = null
    private var fadeInPending = false
    private var lastNotifiedSecond = -1L
    private var countdownRemainingMs = 0L
    private var pausedAtEndOfMediaItem = false
    private var countedCurrentItem = false

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            audioEffectsController.attachSession(audioSessionId)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            syncVolumeTicker()
            updateOutputVolume()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                pausedAtEndOfMediaItem = true
                handlePauseAtEndOfItem()
            } else if (playWhenReady) {
                pausedAtEndOfMediaItem = false
                gapJob?.cancel()
                gapJob = null
            } else {
                gapJob?.cancel()
                gapJob = null
            }
            syncVolumeTicker()
            updateOutputVolume()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                recordCurrentPlayIfNeeded()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            pausedAtEndOfMediaItem = false
            countedCurrentItem = false
            gapJob?.cancel()
            gapJob = null
            recordCurrentPlayIfNeeded()
            when (reason) {
                Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
                -> fadeInPending = true
                else -> {
                    fadeInPending = false
                }
            }
            syncVolumeTicker()
            updateOutputVolume()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                fadeInPending = false
                pausedAtEndOfMediaItem = false
                gapJob?.cancel()
                gapJob = null
            }
            updateOutputVolume()
        }
    }

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            SaPlayerNotificationProvider(
                context = this,
                channelId = PLAYBACK_CHANNEL_ID,
                channelNameRes = R.string.playback_channel_name,
                sleepTimerTextProvider = {
                    sleepTimerNotificationText(sleepTimerController.state.value)
                },
            ),
        )
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AUDIO_ATTRIBUTES, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exoPlayer = player
        player.addListener(playerListener)
        val sessionId = player.audioSessionId
        if (sessionId > 0) {
            audioEffectsController.attachSession(sessionId)
        }
        sleepTimerController.setCommandHandler(::handleSleepTimerCommand)
        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .build()
        serviceScope.launch {
            audioSettingsRepository.audioSettings.collect { settings ->
                onAudioSettingsChanged(settings)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        gapJob?.cancel()
        gapJob = null
        volumeTickerJob?.cancel()
        volumeTickerJob = null
        serviceScope.cancel()
        sleepTimerController.reset()
        val player = exoPlayer
        if (player != null) {
            player.removeListener(playerListener)
            audioEffectsController.detachSession(player.audioSessionId)
        }
        mediaSession?.let { session ->
            session.player.release()
            session.release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    private fun onAudioSettingsChanged(settings: AudioSettings) {
        val previous = currentSettings
        currentSettings = settings
        if (previous.gaplessEnabled != settings.gaplessEnabled ||
            previous.crossfadeSeconds != settings.crossfadeSeconds
        ) {
            syncPauseAtEnd()
        }
        if (previous.crossfadeSeconds != settings.crossfadeSeconds) {
            if (settings.crossfadeSeconds == 0) {
                fadeInPending = false
            }
            syncVolumeTicker()
        }
        updateOutputVolume()
    }

    private fun handleSleepTimerCommand(command: SleepTimerCommand) {
        when (command) {
            is SleepTimerCommand.StartCountdown -> startSleepCountdown(command.minutes)
            SleepTimerCommand.StopAfterCurrentTrack -> {
                cancelCountdown()
                sleepTimerController.updateState(
                    SleepTimerState(type = SleepTimerType.AFTER_CURRENT_TRACK),
                )
                syncPauseAtEnd()
                updateOutputVolume()
                refreshNotification()
            }
            is SleepTimerCommand.StopAfterSongs -> {
                cancelCountdown()
                sleepTimerController.updateState(
                    SleepTimerState(
                        type = SleepTimerType.AFTER_SONGS,
                        remainingSongs = SleepTimerRules.clampSongCount(command.count),
                    ),
                )
                syncPauseAtEnd()
                updateOutputVolume()
                refreshNotification()
            }
            SleepTimerCommand.Cancel -> completeSleepTimer(advanceAtEnd = false)
        }
    }

    private fun startSleepCountdown(minutes: Int) {
        cancelCountdown()
        val totalMs = SleepTimerRules.clampMinutes(minutes) * 60_000L
        countdownRemainingMs = totalMs
        lastNotifiedSecond = SleepTimerRules.displaySeconds(totalMs)
        sleepTimerController.updateState(
            SleepTimerState(type = SleepTimerType.COUNTDOWN, remainingMs = totalMs),
        )
        syncPauseAtEnd()
        updateOutputVolume()
        refreshNotification()
        sleepTimerJob = serviceScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            while (isActive) {
                val remaining = SleepTimerRules.remainingMs(
                    totalMs,
                    SystemClock.elapsedRealtime() - startedAt,
                )
                if (remaining <= 0L) {
                    finishCountdown()
                    break
                }
                countdownRemainingMs = remaining
                updateOutputVolume()
                val shownSecond = SleepTimerRules.displaySeconds(remaining)
                if (shownSecond != lastNotifiedSecond) {
                    lastNotifiedSecond = shownSecond
                    sleepTimerController.updateState(
                        SleepTimerState(type = SleepTimerType.COUNTDOWN, remainingMs = remaining),
                    )
                    refreshNotification()
                }
                delay(SleepTimerRules.TICK_INTERVAL_MS)
            }
        }
    }

    private fun cancelCountdown() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        countdownRemainingMs = 0L
    }

    private fun finishCountdown() {
        gapJob?.cancel()
        gapJob = null
        sleepTimerJob = null
        countdownRemainingMs = 0L
        pausedAtEndOfMediaItem = false
        exoPlayer?.pause()
        sleepTimerController.updateState(SleepTimerState())
        syncPauseAtEnd()
        updateOutputVolume()
        refreshNotification()
    }

    private fun completeSleepTimer(advanceAtEnd: Boolean) {
        cancelCountdown()
        sleepTimerController.updateState(SleepTimerState())
        if (advanceAtEnd) {
            val player = exoPlayer
            if (player != null) {
                pausedAtEndOfMediaItem = false
                player.setPauseAtEndOfMediaItems(false)
                if (player.repeatMode != Player.REPEAT_MODE_ONE && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                }
            }
        }
        syncPauseAtEnd()
        updateOutputVolume()
        refreshNotification()
    }

    private fun handlePauseAtEndOfItem() {
        val state = sleepTimerController.state.value
        when (state.type) {
            SleepTimerType.AFTER_CURRENT_TRACK -> completeSleepTimer(advanceAtEnd = true)
            SleepTimerType.AFTER_SONGS -> {
                val remainingAfter = state.remainingSongs - 1
                if (remainingAfter <= 0) {
                    completeSleepTimer(advanceAtEnd = true)
                    return
                }
                sleepTimerController.updateState(
                    SleepTimerState(
                        type = SleepTimerType.AFTER_SONGS,
                        remainingSongs = remainingAfter,
                    ),
                )
                val player = exoPlayer
                if (player == null) {
                    completeSleepTimer(advanceAtEnd = false)
                    return
                }
                if (!player.hasNextMediaItem() &&
                    player.repeatMode != Player.REPEAT_MODE_ONE
                ) {
                    completeSleepTimer(advanceAtEnd = false)
                    return
                }
                player.setPauseAtEndOfMediaItems(false)
                if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                    player.seekTo(0L)
                } else {
                    player.seekToNextMediaItem()
                }
                player.setPauseAtEndOfMediaItems(true)
                player.play()
                updateOutputVolume()
                refreshNotification()
            }
            else -> {
                // Gapless disabled: pause at each item end, then resume after a short gap.
                if (!currentSettings.gaplessEnabled && currentSettings.crossfadeSeconds == 0) {
                    gapJob?.cancel()
                    gapJob = serviceScope.launch {
                        delay(NON_GAPLESS_GAP_MS)
                        val player = exoPlayer ?: return@launch
                        if (!player.playWhenReady &&
                            player.playbackState != Player.STATE_ENDED &&
                            (player.hasNextMediaItem() ||
                                player.repeatMode == Player.REPEAT_MODE_ONE) &&
                            player.currentMediaItem != null
                        ) {
                            player.play()
                        }
                    }
                }
            }
        }
    }

    private fun syncPauseAtEnd() {
        val player = exoPlayer ?: return
        val state = sleepTimerController.state.value
        val sleepStopsAtTrackEnd =
            state.type == SleepTimerType.AFTER_CURRENT_TRACK ||
                state.type == SleepTimerType.AFTER_SONGS
        val nonGaplessGap =
            !currentSettings.gaplessEnabled && currentSettings.crossfadeSeconds == 0
        player.setPauseAtEndOfMediaItems(sleepStopsAtTrackEnd || nonGaplessGap)
    }

    private fun syncVolumeTicker() {
        val shouldRun = currentSettings.crossfadeSeconds > 0 && exoPlayer?.isPlaying == true
        if (shouldRun) {
            if (volumeTickerJob?.isActive != true) {
                volumeTickerJob = serviceScope.launch {
                    while (isActive) {
                        updateOutputVolume()
                        delay(VOLUME_TICK_MS)
                    }
                }
            }
        } else {
            volumeTickerJob?.cancel()
            volumeTickerJob = null
        }
    }

    private fun updateOutputVolume() {
        val player = exoPlayer ?: return
        val sleepState = sleepTimerController.state.value
        val sleepGain = if (sleepState.type == SleepTimerType.COUNTDOWN) {
            SleepTimerRules.countdownGain(
                countdownRemainingMs.takeIf { it > 0L } ?: sleepState.remainingMs,
            )
        } else {
            1f
        }
        val crossfadeSeconds = currentSettings.crossfadeSeconds
        var crossfadeGain = 1f
        if (crossfadeSeconds > 0) {
            val duration = player.duration.takeIf { it > 0L } ?: 0L
            val position = player.currentPosition.coerceAtLeast(0L)
            crossfadeGain = CrossfadeRules.trackGain(
                positionMs = position,
                durationMs = duration,
                crossfadeSeconds = crossfadeSeconds,
                fadeInEnabled = fadeInPending,
            )
            val fadeMs = CrossfadeRules.fadeDurationMs(crossfadeSeconds)
            if (fadeInPending && fadeMs > 0L && position >= fadeMs) {
                fadeInPending = false
            }
        }
        val gain = (sleepGain * crossfadeGain).coerceIn(0f, 1f)
        if (abs(player.volume - gain) > VOLUME_EPSILON) {
            player.volume = gain
        }
    }

    private fun recordCurrentPlayIfNeeded() {
        val player = exoPlayer ?: return
        if (!player.isPlaying || countedCurrentItem) return
        val mediaId = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        countedCurrentItem = true
        serviceScope.launch {
            libraryRepository.recordPlayed(mediaId)
        }
    }

    private fun refreshNotification() {
        val session = mediaSession ?: return
        val player = exoPlayer ?: return
        if (player.currentMediaItem == null || player.playbackState == Player.STATE_IDLE) return
        try {
            onUpdateNotification(session, false)
        } catch (e: Exception) {
            // Best-effort refresh; playback state updates will refresh again.
        }
    }

    private fun sleepTimerNotificationText(state: SleepTimerState): String? = when (state.type) {
        SleepTimerType.OFF -> null
        SleepTimerType.COUNTDOWN -> getString(
            R.string.sleep_timer_notification_countdown,
            SleepTimerRules.formatCountdown(state.remainingMs),
        )
        SleepTimerType.AFTER_CURRENT_TRACK -> getString(
            R.string.sleep_timer_notification_after_song,
        )
        SleepTimerType.AFTER_SONGS -> getString(
            R.string.sleep_timer_notification_songs,
            resources.getQuantityString(
                R.plurals.sleep_tracks_left,
                state.remainingSongs,
                state.remainingSongs,
            ),
        )
    }

    companion object {
        /** Notification channel id required by FR-N1. */
        const val PLAYBACK_CHANNEL_ID = "playback"

        private const val NON_GAPLESS_GAP_MS = 250L
        private const val VOLUME_TICK_MS = 100L
        private const val VOLUME_EPSILON = 0.001f

        private val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    }
}
