package com.saplayer.app.ui.player

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.saplayer.app.BuildConfig
import com.saplayer.app.R
import com.saplayer.app.domain.LrcParser
import com.saplayer.app.domain.LyricsRules
import com.saplayer.app.domain.model.LyricsContent
import com.saplayer.app.domain.model.LyricsKind
import com.saplayer.app.domain.model.LyricsLine
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.LyricsSource
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import com.saplayer.app.domain.model.OnlineLyricsOutcome
import com.saplayer.app.player.LyricsUiState
import com.saplayer.app.player.PlayerUiState
import com.saplayer.app.player.PlayerViewModel
import com.saplayer.app.player.QueueItem
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing
import kotlinx.coroutines.delay

@Composable
fun LyricsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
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
        onOpenManualSearch = viewModel::openManualSearch,
        onCloseManualSearch = viewModel::closeManualSearch,
        onManualSearchQueryChange = viewModel::setManualSearchQuery,
        onSearchManual = viewModel::searchManualLyrics,
        onSelectCandidate = viewModel::selectLyricsCandidate,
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
    onOpenManualSearch: () -> Unit = {},
    onCloseManualSearch: () -> Unit = {},
    onManualSearchQueryChange: (String) -> Unit = {},
    onSearchManual: () -> Unit = {},
    onSelectCandidate: (OnlineLyricsCandidate) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val content = lyricsState.content
    val parsedLines = content?.parsed?.lines.orEmpty()
    val displayLines = remember(parsedLines) { LyricsRules.filterCreditLines(parsedLines) }
    val currentItem = playerState.currentItem
    val unknownTitle = stringResource(R.string.unknown_title)
    val songTitle = currentItem?.title?.takeIf { it.isNotBlank() } ?: unknownTitle
    val sourceLabel = if (content != null) lyricsSourceLabel(content.source) else null
    val subtitle = listOfNotNull(songTitle, sourceLabel).joinToString(" · ")
    val settings = lyricsState.settings
    var showMoreMenu by remember { mutableStateOf(false) }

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
                        painter = painterResource(R.drawable.ic_sa_back),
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
                if (content?.source == LyricsSource.MANUAL) {
                    IconButton(
                        onClick = onRemoveManualLyrics,
                        modifier = Modifier.size(Spacing.touchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sa_delete),
                            contentDescription = stringResource(R.string.lyrics_remove_manual),
                            modifier = Modifier.size(Sizes.iconMedium),
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.size(Spacing.touchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sa_more_vert),
                            contentDescription = stringResource(R.string.lyrics_more_actions),
                            modifier = Modifier.size(Sizes.iconMedium),
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.lyrics_import),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sa_import),
                                    contentDescription = null,
                                    modifier = Modifier.size(Sizes.iconMedium),
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                onPickLyricsFile()
                            },
                        )
                        if (settings.onlineEnabled) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.lyrics_manual_search_title),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sa_search),
                                        contentDescription = null,
                                        modifier = Modifier.size(Sizes.iconMedium),
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenManualSearch()
                                },
                            )
                        }
                        LyricsMenuStepper(
                            title = stringResource(R.string.lyrics_font_size),
                            value = stringResource(
                                R.string.audio_percent,
                                settings.fontPercent,
                            ),
                            decreaseDescription = stringResource(
                                R.string.lyrics_font_decrease,
                            ),
                            increaseDescription = stringResource(
                                R.string.lyrics_font_increase,
                            ),
                            canDecrease = settings.fontPercent > LyricsRules.MIN_FONT_PERCENT,
                            canIncrease = settings.fontPercent < LyricsRules.MAX_FONT_PERCENT,
                            onDecrease = {
                                onSetFontPercent(
                                    LyricsRules.stepFontPercent(settings.fontPercent, -1),
                                )
                            },
                            onIncrease = {
                                onSetFontPercent(
                                    LyricsRules.stepFontPercent(settings.fontPercent, 1),
                                )
                            },
                        )
                        LyricsMenuStepper(
                            title = stringResource(R.string.lyrics_offset),
                            value = LyricsRules.formatOffsetSeconds(settings.offsetMs),
                            decreaseDescription = stringResource(
                                R.string.lyrics_offset_decrease,
                            ),
                            increaseDescription = stringResource(
                                R.string.lyrics_offset_increase,
                            ),
                            canDecrease = settings.offsetMs > LyricsRules.MIN_OFFSET_MS,
                            canIncrease = settings.offsetMs < LyricsRules.MAX_OFFSET_MS,
                            onDecrease = {
                                onSetOffsetMs(
                                    LyricsRules.stepOffsetMs(settings.offsetMs, -1),
                                )
                            },
                            onIncrease = {
                                onSetOffsetMs(
                                    LyricsRules.stepOffsetMs(settings.offsetMs, 1),
                                )
                            },
                        )
                    }
                }
            }
            if (BuildConfig.DEBUG) {
                val debugInfo = lyricsState.debugInfo
                if (debugInfo != null) {
                    Text(
                        text = stringResource(
                            R.string.lyrics_debug_line,
                            debugInfo.query,
                            debugInfo.httpCode?.toString() ?: "-",
                            debugInfo.resultCount,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.xxs),
                    )
                }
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

                    lyricsState.manualSearchOpen -> {
                        LyricsManualSearchPanel(
                            query = lyricsState.manualSearchQuery,
                            isSearching = lyricsState.isSearchingManual,
                            outcome = lyricsState.manualSearchOutcome,
                            results = lyricsState.manualSearchResults,
                            onQueryChange = onManualSearchQueryChange,
                            onSearch = onSearchManual,
                            onSelectCandidate = onSelectCandidate,
                            onClose = onCloseManualSearch,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    content == null || displayLines.isEmpty() -> {
                        LyricsEmptyState(
                            onlineEnabled = lyricsState.settings.onlineEnabled,
                            isSearchingOnline = lyricsState.isSearchingOnline,
                            onlineOutcome = lyricsState.onlineOutcome,
                            candidates = lyricsState.candidates,
                            onPickLyricsFile = onPickLyricsFile,
                            onSearchOnline = onSearchOnline,
                            onOpenManualSearch = onOpenManualSearch,
                            onSelectCandidate = onSelectCandidate,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    content.parsed.kind == LyricsKind.SYNCED -> {
                        SyncedLyricsList(
                            lines = displayLines,
                            positionMs = playerState.positionMs,
                            offsetMs = settings.offsetMs,
                            fontPercent = settings.fontPercent,
                            onSeek = onSeek,
                        )
                    }

                    else -> {
                        PlainLyricsList(
                            lines = displayLines,
                            fontPercent = settings.fontPercent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsMenuStepper(
    title: String,
    value: String,
    decreaseDescription: String,
    increaseDescription: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            IconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier.size(Spacing.touchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sa_minus),
                    contentDescription = decreaseDescription,
                    modifier = Modifier.size(Sizes.iconSmall),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.defaultMinSize(minWidth = Spacing.huge),
            )
            IconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier.size(Spacing.touchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sa_add),
                    contentDescription = increaseDescription,
                    modifier = Modifier.size(Sizes.iconSmall),
                )
            }
        }
    }
}

@Composable
private fun LyricsEmptyState(
    onlineEnabled: Boolean,
    isSearchingOnline: Boolean,
    onlineOutcome: OnlineLyricsOutcome?,
    candidates: List<OnlineLyricsCandidate>,
    onPickLyricsFile: () -> Unit,
    onSearchOnline: () -> Unit,
    onOpenManualSearch: () -> Unit,
    onSelectCandidate: (OnlineLyricsCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onlineMessage = lyricsOnlineMessage(onlineOutcome)
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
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
                painter = painterResource(R.drawable.ic_sa_import),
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
                        painter = painterResource(R.drawable.ic_sa_search),
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                }
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(
                        when {
                            isSearchingOnline -> R.string.lyrics_online_searching
                            onlineOutcome == OnlineLyricsOutcome.NOT_FOUND ->
                                R.string.lyrics_search_again
                            else -> R.string.lyrics_search_online
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(modifier = Modifier.height(Spacing.xs))
            TextButton(
                onClick = onOpenManualSearch,
                enabled = !isSearchingOnline,
                modifier = Modifier.defaultMinSize(minHeight = Spacing.touchTarget),
            ) {
                Text(
                    text = stringResource(R.string.lyrics_manual_search_title),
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
        if (candidates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.lyrics_manual_results_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            LyricsCandidateList(
                candidates = candidates,
                onSelect = onSelectCandidate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private sealed interface SyncedLyricsRow {
    data class Line(val index: Int, val line: LyricsLine) : SyncedLyricsRow
    data class Gap(val gap: LyricsRules.Gap) : SyncedLyricsRow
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
    val gaps = remember(lines) { LyricsRules.findGaps(lines) }
    val rows = remember(lines, gaps) {
        val gapByLine = gaps.associateBy { it.lineIndex }
        buildList<SyncedLyricsRow> {
            lines.forEachIndexed { index, line ->
                gapByLine[index]?.let { add(SyncedLyricsRow.Gap(it)) }
                add(SyncedLyricsRow.Line(index, line))
            }
        }
    }
    val activeIndex = LyricsRules.activeLineIndex(lines, positionMs, offsetMs)
    val activeGap = LyricsRules.activeGap(gaps, positionMs, offsetMs)
    val focusRowIndex = remember(rows, activeIndex, activeGap) {
        when {
            activeGap != null -> rows.indexOfFirst {
                it is SyncedLyricsRow.Gap && it.gap == activeGap
            }
            activeIndex >= 0 -> rows.indexOfFirst {
                it is SyncedLyricsRow.Line && it.index == activeIndex
            }
            else -> -1
        }
    }
    LaunchedEffect(lines) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(focusRowIndex) {
        if (focusRowIndex >= 0) {
            listState.animateScrollToItem((focusRowIndex - 2).coerceAtLeast(0))
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Spacing.xl,
            vertical = Spacing.xxl,
        ),
    ) {
        itemsIndexed(
            items = rows,
            key = { _, row ->
                when (row) {
                    is SyncedLyricsRow.Gap -> "gap-${row.gap.lineIndex}"
                    is SyncedLyricsRow.Line -> "line-${row.index}"
                }
            },
        ) { _, row ->
            when (row) {
                is SyncedLyricsRow.Gap -> {
                    val gap = row.gap
                    DotsGap(
                        visible = LyricsRules.isInGap(gap, positionMs, offsetMs),
                        progress = LyricsRules.gapProgress(gap, positionMs, offsetMs),
                    )
                }
                is SyncedLyricsRow.Line -> {
                    val index = row.index
                    val line = row.line
                    val isActive = index == activeIndex
                    val fontScale = fontPercent / 100f
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = Spacing.sm),
                    ) {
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
        }
    }
}

@Composable
private fun DotsGap(
    visible: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    var breathingTarget by remember { mutableStateOf(GAP_DOT_MIN_SCALE) }
    LaunchedEffect(visible) {
        if (!visible) {
            breathingTarget = GAP_DOT_MIN_SCALE
            return@LaunchedEffect
        }
        while (true) {
            breathingTarget = GAP_DOT_MAX_SCALE
            delay(GAP_DOT_BREATHE_HALF_MS.toLong())
            breathingTarget = GAP_DOT_MIN_SCALE
            delay(GAP_DOT_BREATHE_HALF_MS.toLong())
        }
    }
    val activeDot = (progress * GAP_DOT_COUNT).toInt().coerceIn(0, GAP_DOT_COUNT - 1)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        if (visible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(
                    Spacing.sm,
                    Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(GAP_DOT_COUNT) { index ->
                    val isLit = index <= activeDot
                    val dotAlpha by animateFloatAsState(
                        targetValue = if (isLit) GAP_DOT_LIT_ALPHA else GAP_DOT_DIM_ALPHA,
                        animationSpec = tween(durationMillis = GAP_DOT_ALPHA_MS),
                        label = "lyricsGapDotAlpha",
                    )
                    val dotScale by animateFloatAsState(
                        targetValue = if (index == activeDot) {
                            breathingTarget
                        } else {
                            GAP_DOT_MIN_SCALE
                        },
                        animationSpec = tween(
                            durationMillis = GAP_DOT_BREATHE_HALF_MS,
                            easing = FastOutSlowInEasing,
                        ),
                        label = "lyricsGapDotScale",
                    )
                    Box(
                        modifier = Modifier
                            .size(Sizes.lyricGapDot)
                            .scale(dotScale)
                            .background(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = dotAlpha),
                                shape = CircleShape,
                            ),
                    )
                }
            }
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

private const val GAP_DOT_COUNT = 3
private const val GAP_DOT_LIT_ALPHA = 1f
private const val GAP_DOT_DIM_ALPHA = 0.3f
private const val GAP_DOT_MIN_SCALE = 1.0f
private const val GAP_DOT_MAX_SCALE = 1.15f
private const val GAP_DOT_ALPHA_MS = 150
private const val GAP_DOT_BREATHE_HALF_MS = 900
