package com.saplayer.app.ui.player

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saplayer.app.R
import com.saplayer.app.player.PlayerFailure
import com.saplayer.app.player.PlayerUiState
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.player.QueueItem
import com.saplayer.app.player.RepeatMode
import com.saplayer.app.player.SleepTimerState
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

private const val AUDIO_MIME_TYPE = "audio/*"

@Composable
fun PlayerRoute(
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = viewModel(),
    onBack: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sleepTimerState by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showLyrics by rememberSaveable { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.addAudio(uri)
        }
    }
    val notificationPermissionRequester = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        audioPicker.launch(arrayOf(AUDIO_MIME_TYPE))
    }
    val onPickAudio = {
        val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPermission) {
            notificationPermissionRequester.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            audioPicker.launch(arrayOf(AUDIO_MIME_TYPE))
        }
    }

    val failure = state.failure
    LaunchedEffect(failure) {
        if (failure != null) {
            snackbarHostState.showSnackbar(context.getString(failure.messageRes()))
            viewModel.clearFailure()
        }
    }

    if (showLyrics) {
        LyricsRoute(
            playerState = state,
            lyricsState = lyricsState,
            onBack = { showLyrics = false },
            onSeek = viewModel::seekToPosition,
            onImportLyrics = viewModel::importLyrics,
            onRemoveManualLyrics = viewModel::removeManualLyrics,
            onSetFontPercent = viewModel::setLyricsFontPercent,
            onSetOffsetMs = viewModel::setLyricsOffsetMs,
            onClearImportFailure = viewModel::clearLyricsImportFailure,
            onSearchOnline = viewModel::searchOnlineLyrics,
            modifier = modifier,
        )
        return
    }
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    PlayerScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onPickAudio = onPickAudio,
        onTogglePlay = viewModel::togglePlayPause,
        onSkipPrevious = viewModel::skipPrevious,
        onSkipNext = viewModel::skipNext,
        onSeek = viewModel::seekToFraction,
        onQueueItemClick = viewModel::playAt,
        onRemoveItem = viewModel::removeAt,
        onBack = onBack,
        onToggleShuffle = viewModel::toggleShuffle,
        onCycleRepeat = viewModel::cycleRepeatMode,
        onOpenSettings = onOpenSettings,
        onOpenAudioEffects = onOpenAudioEffects,
        onToggleFavorite = viewModel::toggleFavorite,
        onOpenLyrics = { showLyrics = true },
        sleepTimerState = sleepTimerState,
        onStartSleepTimer = viewModel::startSleepTimer,
        onStopAfterCurrentTrack = viewModel::stopAfterCurrentTrack,
        onStopAfterSongs = viewModel::stopAfterSongs,
        onCancelSleepTimer = viewModel::cancelSleepTimer,
        modifier = modifier,
    )
}

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    snackbarHostState: SnackbarHostState,
    onPickAudio: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onBack: (() -> Unit)? = null,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onOpenSettings: (() -> Unit)? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenLyrics: (() -> Unit)? = null,
    sleepTimerState: SleepTimerState = SleepTimerState(),
    onStartSleepTimer: (Int) -> Unit = {},
    onStopAfterCurrentTrack: () -> Unit = {},
    onStopAfterSongs: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        if (state.queue.isEmpty()) {
            EmptyPlayerState(
                canAddAudio = state.isConnected,
                onPickAudio = onPickAudio,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            PlayerContent(
                state = state,
                onPickAudio = onPickAudio,
                onTogglePlay = onTogglePlay,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onSeek = onSeek,
                onQueueItemClick = onQueueItemClick,
                onRemoveItem = onRemoveItem,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onOpenAudioEffects = onOpenAudioEffects,
                onToggleFavorite = onToggleFavorite,
                onOpenLyrics = onOpenLyrics,
                sleepTimerState = sleepTimerState,
                onStartSleepTimer = onStartSleepTimer,
                onStopAfterCurrentTrack = onStopAfterCurrentTrack,
                onStopAfterSongs = onStopAfterSongs,
                onCancelSleepTimer = onCancelSleepTimer,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
private fun EmptyPlayerState(
    canAddAudio: Boolean,
    onPickAudio: () -> Unit,
    onBack: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_brand_logo),
                contentDescription = null,
                modifier = Modifier.size(Sizes.brandMark),
            )
            Spacer(modifier = Modifier.height(Spacing.xl))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.welcome_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.empty_player_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(Spacing.xl))
            Button(
                onClick = onPickAudio,
                enabled = canAddAudio,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.iconMedium),
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.add_audio),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(Spacing.sm)
                    .size(Spacing.touchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
        }
        if (onOpenSettings != null) {
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.sm)
                    .size(Spacing.touchTarget),
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.action_open_settings),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
        }
    }
}

@Composable
private fun PlayerContent(
    state: PlayerUiState,
    onPickAudio: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onBack: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenLyrics: (() -> Unit)? = null,
    sleepTimerState: SleepTimerState = SleepTimerState(),
    onStartSleepTimer: (Int) -> Unit = {},
    onStopAfterCurrentTrack: () -> Unit = {},
    onStopAfterSongs: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val currentItem = state.currentItem
    val unknownTitle = stringResource(R.string.unknown_title)
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }
    if (showQueue) {
        BackHandler { showQueue = false }
    }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainer,
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            PlayerTopBar(
                showQueue = showQueue,
                onBack = onBack,
                onToggleQueue = { showQueue = !showQueue },
                onOpenSettings = onOpenSettings,
                onOpenAudioEffects = onOpenAudioEffects,
                onOpenSleepTimer = { showSleepTimerSheet = true },
                sleepTimerActive = sleepTimerState.isActive,
            )
            if (showQueue) {
                QueueContent(
                    state = state,
                    onPickAudio = onPickAudio,
                    onQueueItemClick = onQueueItemClick,
                    onRemoveItem = onRemoveItem,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            } else {
                NowPlayingBody(
                    title = currentItem?.title?.takeIf { it.isNotBlank() } ?: unknownTitle,
                    subtitle = currentItem?.artist?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.local_file),
                    isPlaying = state.isPlaying,
                    isBuffering = state.isBuffering,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    hasPrevious = state.hasPrevious,
                    hasNext = state.hasNext,
                    shuffleEnabled = state.shuffleEnabled,
                    repeatMode = state.repeatMode,
                    onTogglePlay = onTogglePlay,
                    onSkipPrevious = onSkipPrevious,
                    onSkipNext = onSkipNext,
                    onSeek = onSeek,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    sleepTimerState = sleepTimerState,
                    onOpenSleepTimer = { showSleepTimerSheet = true },
                    isFavorite = state.isCurrentFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onOpenLyrics = onOpenLyrics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
    if (showSleepTimerSheet) {
        SleepTimerSheet(
            state = sleepTimerState,
            onDismiss = { showSleepTimerSheet = false },
            onStartCountdown = onStartSleepTimer,
            onStopAfterCurrentTrack = onStopAfterCurrentTrack,
            onStopAfterSongs = onStopAfterSongs,
            onCancel = onCancelSleepTimer,
        )
    }
}

@Composable
private fun QueueContent(
    state: PlayerUiState,
    onPickAudio: () -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unknownTitle = stringResource(R.string.unknown_title)
    Column(modifier = modifier) {
        QueueHeader(
            count = state.queue.size,
            canAddAudio = state.isConnected,
            onAddAudio = onPickAudio,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            itemsIndexed(
                items = state.queue,
                key = { index, item -> "${item.mediaId}#$index" },
                contentType = { _, _ -> "queue_item" },
            ) { index, item ->
                QueueItemRow(
                    title = item.title.ifBlank { unknownTitle },
                    artist = item.artist,
                    isCurrent = index == state.currentIndex,
                    onClick = { onQueueItemClick(index) },
                    onRemove = { onRemoveItem(index) },
                )
            }
        }
    }
}

@StringRes
private fun PlayerFailure.messageRes(): Int = when (this) {
    PlayerFailure.CONNECTION -> R.string.playback_error_connection
    PlayerFailure.FILE_NOT_FOUND -> R.string.playback_error_file_not_found
    PlayerFailure.NO_PERMISSION -> R.string.playback_error_no_permission
    PlayerFailure.UNSUPPORTED_FORMAT -> R.string.playback_error_unsupported_format
    PlayerFailure.UNKNOWN -> R.string.playback_error_unknown
}

@Preview(name = "Player Empty Light", showBackground = true)
@Preview(name = "Player Empty Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlayerScreenEmptyPreview() {
    SaPlayerTheme {
        PlayerScreen(
            state = PlayerUiState(isConnected = true),
            snackbarHostState = remember { SnackbarHostState() },
            onPickAudio = {},
            onTogglePlay = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onSeek = {},
            onQueueItemClick = {},
            onRemoveItem = {},
        )
    }
}

@Preview(name = "Player Playing Light", showBackground = true)
@Preview(name = "Player Playing Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Player Playing Font 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun PlayerScreenPlayingPreview() {
    val previewQueue = listOf(
        QueueItem(mediaId = "preview-1", title = "Morning Wave", artist = null),
        QueueItem(mediaId = "preview-2", title = "Night Drive", artist = null),
    )
    SaPlayerTheme {
        PlayerScreen(
            state = PlayerUiState(
                isConnected = true,
                queue = previewQueue,
                currentIndex = 0,
                isPlaying = true,
                positionMs = 42_000L,
                durationMs = 193_000L,
                hasNext = true,
                shuffleEnabled = true,
                repeatMode = RepeatMode.ALL,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onPickAudio = {},
            onTogglePlay = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onSeek = {},
            onQueueItemClick = {},
            onRemoveItem = {},
            onOpenSettings = {},
            onToggleFavorite = {},
            onOpenLyrics = {},
        )
    }
}
