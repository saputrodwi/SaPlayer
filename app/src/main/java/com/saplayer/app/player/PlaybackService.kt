package com.saplayer.app.player

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.saplayer.app.MainActivity
import com.saplayer.app.R
import com.saplayer.app.data.library.LibraryRepository
import com.saplayer.app.data.settings.AudioSettingsRepository
import com.saplayer.app.data.settings.NotificationSettingsRepository
import com.saplayer.app.data.settings.PlaybackSessionRepository
import com.saplayer.app.data.settings.SettingsRepository
import com.saplayer.app.domain.CrossfadeRules
import com.saplayer.app.domain.HeadsetReconnectRules
import com.saplayer.app.domain.NotificationPolicy
import com.saplayer.app.domain.NotificationThemeRules
import com.saplayer.app.domain.PlaybackSkipRules
import com.saplayer.app.domain.PlaybackSpeedRules
import com.saplayer.app.domain.model.AppSettings
import com.saplayer.app.domain.model.AudioSettings
import com.saplayer.app.domain.model.NotificationSettings
import com.saplayer.app.domain.model.NotificationStyle
import com.saplayer.app.domain.model.RecentAppsAction
import com.saplayer.app.domain.model.SavedPlaybackSession
import com.saplayer.app.widget.WidgetSnapshot
import com.saplayer.app.widget.updateSaPlayerWidgets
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

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var notificationSettingsRepository: NotificationSettingsRepository

    @Inject
    lateinit var playbackSessionRepository: PlaybackSessionRepository

    @Inject
    lateinit var artworkLoader: NotificationArtworkLoader

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var currentSettings = AudioSettings()
    private var appSettings = AppSettings()
    private var notificationSettings = NotificationSettings()
    private var lastWidgetSnapshot: WidgetSnapshot? = null
    private var widgetArtworkKey: String? = null
    private var animationTickerJob: Job? = null
    private var animationIntervalMs = 0L
    private var widgetTickerJob: Job? = null
    private var powerReceiverRegistered = false
    private var stopping = false
    private var restoringSession = false
    private var keepPausedNotificationForeground = false
    private var suppressNotificationUpdates = false
    private var playbackResourcesReleased = false
    private var notificationProvider: SaPlayerNotificationProvider? = null
    private var sleepTimerJob: Job? = null
    private var gapJob: Job? = null
    private var volumeTickerJob: Job? = null
    private var fadeInPending = false
    private var lastNotifiedSecond = -1L
    private var countdownRemainingMs = 0L
    private var pausedAtEndOfMediaItem = false
    private var countedCurrentItem = false
    private var pausedByAudioBecomingNoisy = false
    private var audioDeviceCallbackRegistered = false
    private val sessionUnplayableMediaIds = HashSet<String>()

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            audioEffectsController.attachSession(audioSessionId)
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (suppressNotificationUpdates) return
            syncVolumeTicker()
            updateOutputVolume()
            syncAnimationTicker()
            if (player.playbackState == Player.STATE_IDLE &&
                player.mediaItemCount > 0 &&
                !restoringSession
            ) {
                handlePlayerIdle()
                return
            }
            stopping = false
            syncWidgetProgressTicker()
            if (events.containsAny(Player.EVENT_POSITION_DISCONTINUITY)) {
                refreshNotification()
            }
            pushWidgetSnapshot()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                pausedAtEndOfMediaItem = true
                handlePauseAtEndOfItem()
            } else if (playWhenReady) {
                pausedAtEndOfMediaItem = false
                keepPausedNotificationForeground = false
                gapJob?.cancel()
                gapJob = null
            } else {
                gapJob?.cancel()
                gapJob = null
            }
            if (!playWhenReady &&
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
            ) {
                pausedByAudioBecomingNoisy = true
            } else if (playWhenReady) {
                pausedByAudioBecomingNoisy = false
            }
            syncVolumeTicker()
            updateOutputVolume()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                recordCurrentPlayIfNeeded()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            handlePlaybackModeChanged()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            handlePlaybackModeChanged()
        }

        override fun onPlayerError(error: PlaybackException) {
            val player = exoPlayer ?: return
            val failedId = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
            if (failedId != null) {
                sessionUnplayableMediaIds.add(failedId)
                serviceScope.launch {
                    libraryRepository.markUnplayable(failedId)
                }
            }
            val mediaIds = (0 until player.mediaItemCount).map { index ->
                player.getMediaItemAt(index).mediaId
            }
            val nextIndex = PlaybackSkipRules.nextPlayableIndex(
                mediaIds = mediaIds,
                currentIndex = player.currentMediaItemIndex,
                unplayableIds = sessionUnplayableMediaIds,
                allowWrap = player.repeatMode != Player.REPEAT_MODE_OFF,
            )
            if (nextIndex == PlaybackSkipRules.NO_INDEX) {
                player.stop()
                return
            }
            val shouldResume = player.playWhenReady
            player.seekTo(nextIndex, 0L)
            player.prepare()
            if (shouldResume) {
                player.play()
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
        val provider = SaPlayerNotificationProvider(
            context = this,
            channelId = PLAYBACK_CHANNEL_ID,
            channelNameRes = R.string.playback_channel_name,
            artworkLoader = artworkLoader,
            statusProvider = ::notificationStatus,
        )
        notificationProvider = provider
        setMediaNotificationProvider(provider)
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
            Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(sessionCallback)
            .build()
        mediaSession = session
        addSession(session)
        serviceScope.launch {
            audioSettingsRepository.audioSettings.collect { settings ->
                onAudioSettingsChanged(settings)
            }
        }
        serviceScope.launch {
            settingsRepository.settings.collect { settings ->
                val previous = appSettings
                appSettings = settings
                if (previous.theme != settings.theme || previous.mode != settings.mode) {
                    refreshNotification()
                    pushWidgetSnapshot(force = true)
                }
            }
        }
        serviceScope.launch {
            notificationSettingsRepository.settings.collect { settings ->
                val previous = notificationSettings
                notificationSettings = settings
                if (previous != settings) {
                    applyMediaButtonPreferences()
                    syncAnimationTicker()
                    refreshNotification()
                }
            }
        }
        serviceScope.launch {
            restoreSavedSession(playbackSessionRepository.load())
        }
        ContextCompat.registerReceiver(
            this,
            powerSaveReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        powerReceiverRegistered = true
        val audioManager = getSystemService(AudioManager::class.java)
        if (audioManager != null) {
            audioManager.registerAudioDeviceCallback(
                audioDeviceCallback,
                Handler(Looper.getMainLooper()),
            )
            audioDeviceCallbackRegistered = true
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SaPlayerNotificationProvider.TOGGLE_SHUFFLE_COMMAND)
                .add(SaPlayerNotificationProvider.TOGGLE_REPEAT_COMMAND)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setMediaButtonPreferences(mediaButtonPreferencesFor(this@PlaybackService))
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val player = session.player
            return when (customCommand.customAction) {
                SaPlayerNotificationProvider.ACTION_TOGGLE_SHUFFLE -> {
                    player.shuffleModeEnabled = !player.shuffleModeEnabled
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                SaPlayerNotificationProvider.ACTION_TOGGLE_REPEAT -> {
                    player.repeatMode = player.repeatMode
                        .toRepeatMode()
                        .next()
                        .toPlayerRepeatMode()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                else -> Futures.immediateFuture(
                    SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED),
                )
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            Log.d(
                "PlaybackService",
                "onPlaybackResumption rejected controller=${controller.packageName}",
            )
            return Futures.immediateFailedFuture<MediaSession.MediaItemsWithStartPosition>(
                UnsupportedOperationException(),
            )
        }
    }

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) return
            syncAnimationTicker()
            syncWidgetProgressTicker()
            refreshNotification()
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (addedDevices.isNullOrEmpty()) return
            if (addedDevices.none { isHeadsetOutput(it) }) return
            if (pausedByAudioBecomingNoisy && !currentSettings.resumeOnHeadsetReconnect) {
                pausedByAudioBecomingNoisy = false
                return
            }
            val player = exoPlayer ?: return
            val shouldResume = HeadsetReconnectRules.shouldResume(
                enabled = currentSettings.resumeOnHeadsetReconnect,
                pausedByDisconnect = pausedByAudioBecomingNoisy,
                hasPlayableQueue = player.mediaItemCount > 0 &&
                    player.playbackState != Player.STATE_IDLE &&
                    player.playbackState != Player.STATE_ENDED,
                alreadyPlaying = player.playWhenReady,
            )
            if (!shouldResume) return
            pausedByAudioBecomingNoisy = false
            player.play()
        }
    }

    @SuppressLint("InlinedApi")
    private fun isHeadsetOutput(device: AudioDeviceInfo): Boolean {
        if (!device.isSink) return false
        return when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            -> true

            AudioDeviceInfo.TYPE_HEARING_AID ->
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

            AudioDeviceInfo.TYPE_BLE_HEADSET ->
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

            else -> false
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (suppressNotificationUpdates) {
            Log.d("PlaybackService", "onUpdateNotification suppressed while stopping")
            return
        }
        val player = session.player
        val keepPausedForeground = keepPausedNotificationForeground &&
            !player.playWhenReady &&
            player.mediaItemCount > 0 &&
            (player.playbackState == Player.STATE_READY ||
                player.playbackState == Player.STATE_BUFFERING)
        super.onUpdateNotification(session, startInForegroundRequired || keepPausedForeground)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val action = currentSettings.recentAppsAction
        val player = exoPlayer
        val snapshot = player?.let(PlaybackSessionMapper::snapshot)
        Log.d(
            "PlaybackService",
            "onTaskRemoved action=$action hasPlayer=${player != null} " +
                "queue=${snapshot?.items?.size ?: 0} index=${snapshot?.currentIndex ?: -1} " +
                "positionMs=${snapshot?.positionMs ?: 0L} playWhenReady=${player?.playWhenReady}",
        )
        when (action) {
            RecentAppsAction.PAUSE -> {
                keepPausedNotificationForeground = true
                player?.pause()
                playbackSessionRepository.saveAsync(snapshot)
                refreshNotification()
                Log.d("PlaybackService", "onTaskRemoved PAUSE notification kept")
            }

            RecentAppsAction.STOP -> {
                val saved = playbackSessionRepository.saveBlocking(snapshot)
                Log.d(
                    "PlaybackService",
                    "onTaskRemoved session saved before stop success=$saved",
                )
                suppressNotificationUpdates = true
                notificationProvider?.stopNotificationUpdates()
                keepPausedNotificationForeground = false
                Log.d(
                    "PlaybackService",
                    "onTaskRemoved STOP pausing, stopping, and clearing player",
                )
                player?.pause()
                player?.stop()
                player?.clearMediaItems()
                removePlaybackNotification("task_removed_stop")
                releasePlaybackResources("task_removed_stop")
                stopSelf()
                Log.d("PlaybackService", "onTaskRemoved STOP stopSelf requested")
            }

            RecentAppsAction.CONTINUE -> {
                keepPausedNotificationForeground = false
                playbackSessionRepository.saveAsync(snapshot)
                Log.d("PlaybackService", "onTaskRemoved CONTINUE delegating to super")
                super.onTaskRemoved(rootIntent)
            }
        }
    }

    override fun onDestroy() {
        Log.d(
            "PlaybackService",
            "onDestroy hasSession=${mediaSession != null} hasPlayer=${exoPlayer != null} " +
                "suppressNotificationUpdates=$suppressNotificationUpdates " +
                "resourcesReleased=$playbackResourcesReleased",
        )
        suppressNotificationUpdates = true
        notificationProvider?.stopNotificationUpdates()
        keepPausedNotificationForeground = false
        val fallbackSnapshot = exoPlayer?.let(PlaybackSessionMapper::snapshot)
        if (fallbackSnapshot != null) {
            val saved = playbackSessionRepository.saveBlocking(fallbackSnapshot)
            Log.d(
                "PlaybackService",
                "onDestroy saved playback session items=${fallbackSnapshot.items.size} " +
                    "index=${fallbackSnapshot.currentIndex} " +
                    "positionMs=${fallbackSnapshot.positionMs} success=$saved",
            )
        } else {
            Log.d("PlaybackService", "onDestroy no playback session snapshot")
        }
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        gapJob?.cancel()
        gapJob = null
        volumeTickerJob?.cancel()
        volumeTickerJob = null
        animationTickerJob?.cancel()
        animationTickerJob = null
        animationIntervalMs = 0L
        widgetTickerJob?.cancel()
        widgetTickerJob = null
        if (powerReceiverRegistered) {
            powerReceiverRegistered = false
            try {
                unregisterReceiver(powerSaveReceiver)
            } catch (e: IllegalArgumentException) {
                // Already unregistered.
            }
        }
        if (audioDeviceCallbackRegistered) {
            audioDeviceCallbackRegistered = false
            getSystemService(AudioManager::class.java)
                ?.unregisterAudioDeviceCallback(audioDeviceCallback)
        }
        serviceScope.cancel()
        sleepTimerController.reset()
        releasePlaybackResources("service_destroy")
        notificationProvider = null
        removePlaybackNotification("service_destroy")
        Log.d("PlaybackService", "onDestroy finished")
        super.onDestroy()
    }

    private fun releasePlaybackResources(reason: String) {
        if (playbackResourcesReleased) {
            Log.d(
                "PlaybackService",
                "releasePlaybackResources skipped reason=$reason alreadyReleased=true",
            )
            return
        }
        playbackResourcesReleased = true
        val session = mediaSession
        mediaSession = null
        val player = exoPlayer
        exoPlayer = null
        if (player != null) {
            player.removeListener(playerListener)
            try {
                audioEffectsController.detachSession(player.audioSessionId)
            } catch (e: Exception) {
                Log.w("PlaybackService", "detachSession failed reason=$reason", e)
            }
        }
        if (session != null) {
            Log.d("PlaybackService", "Releasing MediaSession reason=$reason")
            try {
                session.release()
                Log.d("PlaybackService", "MediaSession released reason=$reason")
            } catch (e: Exception) {
                Log.w("PlaybackService", "MediaSession release failed reason=$reason", e)
            }
        } else {
            Log.d("PlaybackService", "MediaSession release skipped reason=$reason null=true")
        }
        if (player != null) {
            try {
                player.release()
                Log.d("PlaybackService", "Player released reason=$reason")
            } catch (e: Exception) {
                Log.w("PlaybackService", "Player release failed reason=$reason", e)
            }
        } else {
            Log.d("PlaybackService", "Player release skipped reason=$reason null=true")
        }
        Log.d(
            "PlaybackService",
            "Playback resources released reason=$reason session=${session != null} " +
                "player=${player != null}",
        )
    }

    private fun restoreSavedSession(session: SavedPlaybackSession?) {
        val player = exoPlayer ?: return
        if (session == null || session.items.isEmpty()) return
        if (player.mediaItemCount > 0) return
        val items = session.items.map(PlaybackSessionMapper::toMediaItem)
        if (items.isEmpty()) return
        val index = session.currentIndex.coerceIn(0, items.lastIndex)
        val positionMs = session.positionMs.coerceAtLeast(0L)
        restoringSession = true
        try {
            player.setMediaItems(items, index, positionMs)
            player.prepare()
        } finally {
            restoringSession = false
        }
        refreshNotification()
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
        if (previous.playbackSpeedPercent != settings.playbackSpeedPercent ||
            previous.playbackPitchPercent != settings.playbackPitchPercent
        ) {
            val rate = PlaybackSpeedRules.rate(
                speedPercent = settings.playbackSpeedPercent,
                pitchPercent = settings.playbackPitchPercent,
            )
            exoPlayer?.setPlaybackParameters(
                PlaybackParameters(rate.speedFactor, rate.pitchFactor),
            )
        }
        updateOutputVolume()
    }

    private fun handleSleepTimerCommand(command: SleepTimerCommand) {
        when (command) {
            is SleepTimerCommand.StartCountdown -> {
                startSleepCountdown(command.minutes, command.fadeOutEnabled)
            }
            is SleepTimerCommand.StopAfterCurrentTrack -> {
                cancelCountdown()
                sleepTimerController.updateState(
                    SleepTimerState(
                        type = SleepTimerType.AFTER_CURRENT_TRACK,
                        fadeOutEnabled = command.fadeOutEnabled,
                    ),
                )
                syncPauseAtEnd()
                syncVolumeTicker()
                updateOutputVolume()
                refreshNotification()
            }
            is SleepTimerCommand.StopAfterSongs -> {
                cancelCountdown()
                sleepTimerController.updateState(
                    SleepTimerState(
                        type = SleepTimerType.AFTER_SONGS,
                        remainingSongs = SleepTimerRules.clampSongCount(command.count),
                        fadeOutEnabled = command.fadeOutEnabled,
                    ),
                )
                syncPauseAtEnd()
                syncVolumeTicker()
                updateOutputVolume()
                refreshNotification()
            }
            SleepTimerCommand.Cancel -> completeSleepTimer(advanceAtEnd = false)
        }
    }

    private fun startSleepCountdown(minutes: Int, fadeOutEnabled: Boolean) {
        cancelCountdown()
        val totalMs = SleepTimerRules.clampMinutes(minutes) * 60_000L
        countdownRemainingMs = totalMs
        lastNotifiedSecond = SleepTimerRules.displaySeconds(totalMs)
        sleepTimerController.updateState(
            SleepTimerState(
                type = SleepTimerType.COUNTDOWN,
                remainingMs = totalMs,
                totalMs = totalMs,
                fadeOutEnabled = fadeOutEnabled,
            ),
        )
        syncPauseAtEnd()
        syncVolumeTicker()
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
                        SleepTimerState(
                            type = SleepTimerType.COUNTDOWN,
                            remainingMs = remaining,
                            totalMs = totalMs,
                            fadeOutEnabled = fadeOutEnabled,
                        ),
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
        syncVolumeTicker()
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
        syncVolumeTicker()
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
                        fadeOutEnabled = state.fadeOutEnabled,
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
                syncVolumeTicker()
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
        val sleepState = sleepTimerController.state.value
        val sleepFadeActive = sleepState.fadeOutEnabled && (
            sleepState.type == SleepTimerType.AFTER_CURRENT_TRACK ||
                (sleepState.type == SleepTimerType.AFTER_SONGS && sleepState.remainingSongs <= 1)
            )
        val shouldRun = (currentSettings.crossfadeSeconds > 0 || sleepFadeActive) &&
            exoPlayer?.isPlaying == true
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
        val sleepGain = sleepTimerGain(player, sleepState)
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

    private fun sleepTimerGain(player: Player, state: SleepTimerState): Float {
        if (!state.fadeOutEnabled) return 1f
        return when (state.type) {
            SleepTimerType.COUNTDOWN -> SleepTimerRules.countdownGain(
                countdownRemainingMs.takeIf { it > 0L } ?: state.remainingMs,
            )
            SleepTimerType.AFTER_CURRENT_TRACK -> trackEndFadeGain(player)
            SleepTimerType.AFTER_SONGS -> if (state.remainingSongs <= 1) {
                trackEndFadeGain(player)
            } else {
                1f
            }
            SleepTimerType.OFF -> 1f
        }
    }

    private fun trackEndFadeGain(player: Player): Float {
        val duration = player.duration
        if (duration <= 0L) return 1f
        val remainingMs = (duration - player.currentPosition.coerceAtLeast(0L))
            .coerceAtLeast(0L)
        return SleepTimerRules.countdownGain(remainingMs)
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

    private fun handlePlaybackModeChanged() {
        applyMediaButtonPreferences()
        refreshNotification()
    }

    private fun applyMediaButtonPreferences() {
        val session = mediaSession ?: return
        try {
            session.setMediaButtonPreferences(mediaButtonPreferencesFor(this))
        } catch (e: Exception) {
            // Best-effort; onConnect still publishes the current preferences.
        }
    }

    private fun mediaButtonPreferencesFor(context: Context): List<CommandButton> {
        val player = exoPlayer
        return SaPlayerNotificationProvider.mediaButtonPreferences(
            context = context,
            style = notificationSettings.style,
            showShuffle = notificationSettings.showShuffleButton,
            showRepeat = notificationSettings.showRepeatButton,
            shuffleEnabled = player?.shuffleModeEnabled == true,
            repeatMode = playerRepeatMode(player),
        )
    }

    private fun playerRepeatMode(player: Player?): RepeatMode =
        player?.repeatMode?.toRepeatMode() ?: RepeatMode.OFF

    private fun notificationStatus(): SaPlayerNotificationProvider.NotificationStatus {
        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val accent = NotificationThemeRules.accentColor(appSettings.theme, appSettings.mode, isNight)
        val gradient = NotificationThemeRules.coverGradient(appSettings.theme)
        val player = exoPlayer
        val isPlaying = player?.isPlaying == true
        return SaPlayerNotificationProvider.NotificationStatus(
            style = notificationSettings.style,
            dynamicColor = notificationSettings.dynamicColor,
            showOnLockScreen = notificationSettings.showOnLockScreen,
            showShuffleButton = notificationSettings.showShuffleButton,
            showRepeatButton = notificationSettings.showRepeatButton,
            accentColor = accent,
            gradientStart = gradient.first,
            gradientEnd = gradient.second,
            sleepTimerText = sleepTimerNotificationText(sleepTimerController.state.value),
            isPlaying = isPlaying,
            animateEqualizer = NotificationPolicy.shouldAnimateEqualizer(
                notificationSettings.style,
                isPlaying,
                isPowerSaveMode(),
            ),
            shuffleEnabled = player?.shuffleModeEnabled == true,
            repeatMode = playerRepeatMode(player),
        )
    }

    private fun isPowerSaveMode(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

    /**
     * Advances the rich notification equalizer every 500 ms while playing (FR-N4). In battery
     * saver the animation stops and only a slow 5 s progress refresh remains; the standard style
     * has no ticker at all.
     */
    private fun syncAnimationTicker() {
        val style = notificationSettings.style
        val isPlaying = exoPlayer?.isPlaying == true
        val shouldRun = style == NotificationStyle.RICH && isPlaying
        val animate = NotificationPolicy.shouldAnimateEqualizer(
            style = style,
            isPlaying = isPlaying,
            powerSaveMode = isPowerSaveMode(),
        )
        val interval = if (animate) ANIMATION_TICK_MS else PROGRESS_TICK_MS
        if (!shouldRun) {
            animationTickerJob?.cancel()
            animationTickerJob = null
            animationIntervalMs = 0L
            return
        }
        if (animationTickerJob?.isActive == true && animationIntervalMs == interval) return
        animationTickerJob?.cancel()
        animationIntervalMs = interval
        animationTickerJob = serviceScope.launch {
            while (isActive) {
                delay(interval)
                refreshNotification()
            }
        }
    }

    /** Refreshes home-screen widget progress every 5 s while playing, outside battery saver. */
    private fun syncWidgetProgressTicker() {
        val shouldRun = exoPlayer?.isPlaying == true && !isPowerSaveMode()
        if (shouldRun) {
            if (widgetTickerJob?.isActive != true) {
                widgetTickerJob = serviceScope.launch {
                    while (isActive) {
                        delay(WIDGET_PROGRESS_TICK_MS)
                        pushWidgetSnapshot()
                    }
                }
            }
        } else {
            widgetTickerJob?.cancel()
            widgetTickerJob = null
        }
    }

    /**
     * Stops the service cleanly after playback ends or the notification is dismissed (FR-N3),
     * flushing an empty widget snapshot first so widget controls do not point at a dead session.
     */
    private fun handlePlayerIdle() {
        if (stopping) return
        stopping = true
        cancelCountdown()
        sleepTimerController.updateState(SleepTimerState())
        syncPauseAtEnd()
        syncAnimationTicker()
        syncWidgetProgressTicker()
        val player = exoPlayer
        val snapshot = if (player != null) {
            buildWidgetSnapshot(player)
        } else {
            WidgetSnapshot(
                themeKey = appSettings.theme.storageKey,
                modeName = appSettings.mode.name,
            )
        }
        lastWidgetSnapshot = snapshot
        val appContext = applicationContext
        serviceScope.launch {
            try {
                updateSaPlayerWidgets(appContext, snapshot)
            } catch (e: Exception) {
                // Best-effort: stopping the service is more important than a widget refresh.
            }
            stopSelf()
        }
    }

    private fun buildWidgetSnapshot(player: Player): WidgetSnapshot {
        val active = player.playbackState != Player.STATE_IDLE && player.currentMediaItem != null
        val metadata = player.mediaMetadata
        val localUri = player.currentMediaItem?.localConfiguration?.uri
        var artworkPath = ""
        var artworkLoading = false
        if (active) {
            when (val lookup = artworkLoader.lookup(metadata, localUri)) {
                is NotificationArtworkLoader.Lookup.Ready ->
                    artworkPath = lookup.artwork.cachePath
                NotificationArtworkLoader.Lookup.NotLoaded -> {
                    artworkLoading = true
                    requestWidgetArtwork(metadata, localUri)
                }
                NotificationArtworkLoader.Lookup.Missing -> Unit
            }
        }
        return WidgetSnapshot(
            hasTrack = active,
            title = if (active) metadata.title?.toString().orEmpty() else "",
            artist = if (active) metadata.artist?.toString().orEmpty() else "",
            album = if (active) metadata.albumTitle?.toString().orEmpty() else "",
            isPlaying = active && player.isPlaying,
            positionMs = if (active) player.currentPosition.coerceAtLeast(0L) else 0L,
            durationMs = if (active) player.duration.coerceAtLeast(0L) else 0L,
            shuffleEnabled = if (active) player.shuffleModeEnabled else false,
            repeatOrdinal = if (active) {
                when (player.repeatMode) {
                    Player.REPEAT_MODE_ALL -> 1
                    Player.REPEAT_MODE_ONE -> 2
                    else -> 0
                }
            } else {
                0
            },
            themeKey = appSettings.theme.storageKey,
            modeName = appSettings.mode.name,
            artworkPath = artworkPath,
            artworkLoading = artworkLoading,
        )
    }

    /** Pushes the current track/theme snapshot to every placed home-screen widget (FR-10.3). */
    private fun pushWidgetSnapshot(force: Boolean = false) {
        val player = exoPlayer ?: return
        val snapshot = buildWidgetSnapshot(player)
        if (!force && snapshot == lastWidgetSnapshot) return
        lastWidgetSnapshot = snapshot
        val appContext = applicationContext
        serviceScope.launch {
            try {
                updateSaPlayerWidgets(appContext, snapshot)
            } catch (e: Exception) {
                // Best-effort: the next player/settings event pushes the snapshot again.
            }
        }
    }

    private fun requestWidgetArtwork(metadata: MediaMetadata, localUri: Uri?) {
        val key = artworkLoader.sourceKey(metadata, localUri) ?: return
        if (widgetArtworkKey == key) return
        widgetArtworkKey = key
        artworkLoader.load(metadata, localUri) { _ ->
            if (widgetArtworkKey == key) widgetArtworkKey = null
            pushWidgetSnapshot(force = true)
        }
    }

    private fun removePlaybackNotification(reason: String) {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            Log.w("PlaybackService", "stopForeground failed reason=$reason", e)
        }
        val compat = NotificationManagerCompat.from(this)
        val mediaNotificationId = SaPlayerNotificationProvider.DEFAULT_NOTIFICATION_ID
        compat.cancel(mediaNotificationId)
        val activePlaybackIds = try {
            getSystemService(NotificationManager::class.java)
                ?.activeNotifications
                ?.filter { it.notification.channelId == PLAYBACK_CHANNEL_ID }
                ?.map { it.id }
                .orEmpty()
        } catch (e: Exception) {
            Log.w("PlaybackService", "Could not inspect active notifications reason=$reason", e)
            emptyList()
        }
        activePlaybackIds.forEach { id -> compat.cancel(id) }
        compat.cancelAll()
        Log.d(
            "PlaybackService",
            "Notification removed reason=$reason id=$mediaNotificationId " +
                "channel=$PLAYBACK_CHANNEL_ID activeOnChannel=${activePlaybackIds.size}",
        )
    }

    private fun refreshNotification() {
        if (suppressNotificationUpdates) return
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
        private const val ANIMATION_TICK_MS = 500L
        private const val PROGRESS_TICK_MS = 5_000L
        private const val WIDGET_PROGRESS_TICK_MS = 5_000L

        private val AUDIO_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    }
}
