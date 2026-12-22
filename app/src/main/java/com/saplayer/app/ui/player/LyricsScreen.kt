package com.saplayer.app.ui.player

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saplayer.app.R
import com.saplayer.app.domain.LrcParser
import com.saplayer.app.domain.LyricsRules
import com.saplayer.app.domain.model.LyricsContent
import com.saplayer.app.domain.model.LyricsKind
import com.saplayer.app.domain.model.LyricsLine
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.LyricsSource
import com.saplayer.app.domain.model.OnlineLyricsOutcome
import com.saplayer.app.player.LyricsUiState
import com.saplayer.app.player.PlayerUiState
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.player.QueueItem
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

@Composable
fun LyricsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = viewModel(),
) {
    BackHandler(onBack = onBack)
    val playerState by viewModel.uiState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val importFailedText = stringResource(R.string.lyrics_import_failed)
    val lyricsPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importLyrics(uri)
    }
    LaunchedEffect(lyricsState.importFailed) {
        if (lyricsState.importFailed) {
            snackbarHostState.showSnackbar(importFailedText)
            viewModel.clearLyricsImportFailure()
        }
    }
    LyricsScreen(
        playerState = playerState,
        lyricsState = lyricsState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onSeek = viewModel::seekToPosition,
        onPickLyricsFile = { lyricsPicker.launch(arrayOf("*/*")) },
        onRemoveManualLyrics = viewModel::removeManualLyrics,
        onSetFontPercent = viewModel::setLyricsFontPercent,
        onSetOffsetMs = viewModel::setLyricsOffsetMs,
        onSearchOnline = viewModel::searchOnlineLyrics,
        modifier = modifier,
    )
}

@Composable
fun LyricsScreen(
    playerState: PlayerUiState,
    lyricsState: LyricsUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSeek: (Long) -> Unit,
    onPickLyricsFile: () -> Unit,
    onRemoveManualLyrics: () -> Unit,
    onSetFontPercent: (Int) -> Unit,
    onSetOffsetMs: (Int) -> Unit,
    onSearchOnline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = lyricsState.content
    val currentItem = playerState.currentItem
    val unknownTitle = stringResource(R.string.unknown_title)
    val songTitle = currentItem?.title?.takeIf { it.isNotBlank() } ?: unknownTitle
    val sourceLabel = if (content != null) lyricsSourceLabel(content.source) else null
    val subtitle = listOfNotNull(songTitle, sourceLabel).joinToString(" · ")
    val settings = lyricsState.settings

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Spacing.xs,
                        end = Spacing.xs,
                        top = Spacing.sm,
                        bottom = Spacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(Spacing.touchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        modifier = Modifier.size(Sizes.iconMedium),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lyrics_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onPickLyricsFile,
                    modifier = Modifier.size(Spacing.touchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_import),
                        contentDescription = stringResource(R.string.lyrics_import),
                        modifier = Modifier.size(Sizes.iconMedium),
                    )
                }
                if (content?.source == LyricsSource.MANUAL) {
                    IconButton(
                        onClick = onRemoveManualLyrics,
                        modifier = Modifier.size(Spacing.touchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.lyrics_remove_manual),
                            modifier = Modifier.size(Sizes.iconMedium),
                        )
                    }
                }
            }
            if (content != null && !content.parsed.isEmpty) {
                LyricsControls(
                    settings = settings,
                    onSetFontPercent = onSetFontPercent,
                    onSetOffsetMs = onSetOffsetMs,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when {
                    lyricsState.isLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(Spacing.sm))
                            Text(
                                text = stringResource(R.string.lyrics_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    content == null || content.parsed.isEmpty -> {
                        LyricsEmptyState(
                            onlineEnabled = lyricsState.settings.onlineEnabled,
                            isSearchingOnline = lyricsState.isSearchingOnline,
                            onlineOutcome = lyricsState.onlineOutcome,
                            onPickLyricsFile = onPickLyricsFile,
                            onSearchOnline = onSearchOnline,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    content.parsed.kind == LyricsKind.SYNCED -> {
                        SyncedLyricsList(
                            lines = content.parsed.lines,
                            positionMs = playerState.positionMs,
                            offsetMs = settings.offsetMs,
                            fontPercent = settings.fontPercent,
                            onSeek = onSeek,
                        )
                    }

                    else -> {
                        PlainLyricsList(
                            lines = content.parsed.lines,
                            fontPercent = settings.fontPercent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsControls(
    settings: LyricsSettings,
    onSetFontPercent: (Int) -> Unit,
    onSetOffsetMs: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.lyrics_font_size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        IconButton(
            onClick = {
                onSetFontPercent(
                    LyricsRules.stepFontPercent(settings.fontPercent, -1),
                )
            },
            enabled = settings.fontPercent > LyricsRules.MIN_FONT_PERCENT,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_minus),
                contentDescription = stringResource(R.string.lyrics_font_decrease),
                modifier = Modifier.size(Sizes.iconSmall),
            )
        }
        Text(
            text = stringResource(R.string.audio_percent, settings.fontPercent),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.defaultMinSize(minWidth = Spacing.huge),
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = {
                onSetFontPercent(
                    LyricsRules.stepFontPercent(settings.fontPercent, 1),
                )
            },
            enabled = settings.fontPercent < LyricsRules.MAX_FONT_PERCENT,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.lyrics_font_increase),
                modifier = Modifier.size(Sizes.iconSmall),
            )
        }
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = stringResource(R.string.lyrics_offset),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        IconButton(
            onClick = {
                onSetOffsetMs(LyricsRules.stepOffsetMs(settings.offsetMs, -1))
            },
            enabled = settings.offsetMs > LyricsRules.MIN_OFFSET_MS,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_minus),
                contentDescription = stringResource(R.string.lyrics_offset_decrease),
                modifier = Modifier.size(Sizes.iconSmall),
            )
        }
        Text(
            text = LyricsRules.formatOffsetSeconds(settings.offsetMs),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.defaultMinSize(minWidth = Spacing.huge),
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = {
                onSetOffsetMs(LyricsRules.stepOffsetMs(settings.offsetMs, 1))
            },
            enabled = settings.offsetMs < LyricsRules.MAX_OFFSET_MS,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.lyrics_offset_increase),
                modifier = Modifier.size(Sizes.iconSmall),
            )
        }
    }
}

@Composable
private fun LyricsEmptyState(
    onlineEnabled: Boolean,
    isSearchingOnline: Boolean,
    onlineOutcome: OnlineLyricsOutcome?,
    onPickLyricsFile: () -> Unit,
    onSearchOnline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onlineMessage = lyricsOnlineMessage(onlineOutcome)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.lyrics_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.lyrics_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(Spacing.lg))
        Button(
            onClick = onPickLyricsFile,
            modifier = Modifier.defaultMinSize(minHeight = Spacing.touchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_import),
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconSmall),
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = stringResource(R.string.lyrics_import),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (onlineEnabled) {
            Spacer(modifier = Modifier.height(Spacing.sm))
            OutlinedButton(
                onClick = onSearchOnline,
                enabled = !isSearchingOnline,
                modifier = Modifier.defaultMinSize(minHeight = Spacing.touchTarget),
            ) {
                if (isSearchingOnline) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Sizes.iconSmall),
                        strokeWidth = Sizes.progressStroke,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                }
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(
                        if (isSearchingOnline) {
                            R.string.lyrics_online_searching
                        } else {
                            R.string.lyrics_search_online
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (onlineMessage != null) {
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = onlineMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun lyricsOnlineMessage(outcome: OnlineLyricsOutcome?): String? = when (outcome) {
    OnlineLyricsOutcome.NOT_FOUND -> stringResource(R.string.lyrics_online_not_found)
    OnlineLyricsOutcome.NO_NETWORK -> stringResource(R.string.lyrics_online_no_network)
    OnlineLyricsOutcome.ERROR -> stringResource(R.string.lyrics_online_error)
    OnlineLyricsOutcome.MISSING_METADATA -> stringResource(R.string.lyrics_online_missing_metadata)
    else -> null
}

@Composable
private fun SyncedLyricsList(
    lines: List<LyricsLine>,
    positionMs: Long,
    offsetMs: Int,
    fontPercent: Int,
    onSeek: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val activeIndex = LyricsRules.activeLineIndex(lines, positionMs, offsetMs)
    LaunchedEffect(lines) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Spacing.xl,
            vertical = Spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        itemsIndexed(
            items = lines,
            key = { index, _ -> index },
        ) { index, line ->
            val isActive = index == activeIndex
            val fontScale = fontPercent / 100f
            Text(
                text = line.text.ifBlank { "…" },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = (20f * fontScale).sp,
                    lineHeight = (28f * fontScale).sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                ),
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val timeMs = line.timeMs
                        if (timeMs != null) {
                            onSeek(LyricsRules.seekTimeMs(line, offsetMs))
                        }
                    }
                    .defaultMinSize(minHeight = Spacing.touchTarget)
                    .padding(vertical = Spacing.xs),
            )
        }
    }
}

@Composable
private fun PlainLyricsList(
    lines: List<LyricsLine>,
    fontPercent: Int,
) {
    val fontScale = fontPercent / 100f
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        lines.forEach { line ->
            Text(
                text = line.text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = (18f * fontScale).sp,
                    lineHeight = (26f * fontScale).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xxs),
            )
        }
    }
}

@Composable
private fun lyricsSourceLabel(source: LyricsSource): String = when (source) {
    LyricsSource.EMBEDDED -> stringResource(R.string.lyrics_source_embedded)
    LyricsSource.SIDECAR -> stringResource(R.string.lyrics_source_sidecar)
    LyricsSource.MANUAL -> stringResource(R.string.lyrics_source_manual)
    LyricsSource.ONLINE -> stringResource(R.string.lyrics_source_online)
}

@Preview(name = "Lyrics Light", showBackground = true)
@Preview(name = "Lyrics Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LyricsScreenPreview() {
    val content = LyricsContent(
        raw = "",
        source = LyricsSource.SIDECAR,
        parsed = LrcParser.parse(
            "[00:01.00]First line\n[00:05.00]Second line\n[00:09.00]Third line",
        ),
    )
    SaPlayerTheme {
        LyricsScreen(
            playerState = PlayerUiState(
                isConnected = true,
                queue = listOf(QueueItem("preview", "Morning Wave", "SaPlayer Studio")),
                currentIndex = 0,
                isPlaying = true,
                positionMs = 6_000L,
                durationMs = 193_000L,
            ),
            lyricsState = LyricsUiState(
                songUri = "preview",
                content = content,
                settings = LyricsSettings(fontPercent = 110, offsetMs = 0),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onSeek = {},
            onPickLyricsFile = {},
            onRemoveManualLyrics = {},
            onSetFontPercent = {},
            onSetOffsetMs = {},
            onSearchOnline = {},
        )
    }
}
