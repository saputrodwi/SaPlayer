package com.saplayer.app.ui.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saplayer.app.R
import com.saplayer.app.domain.LyricsRules
import com.saplayer.app.domain.NotificationThemeRules
import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.domain.model.LyricsContent
import com.saplayer.app.domain.model.LyricsKind
import com.saplayer.app.domain.model.LyricsLine
import com.saplayer.app.player.RepeatMode
import com.saplayer.app.player.SleepTimerState
import com.saplayer.app.player.formatDuration
import com.saplayer.app.ui.artwork.AlbumArtwork
import com.saplayer.app.ui.artwork.MusicNotePlaceholder
import com.saplayer.app.ui.artwork.rememberAlbumArtwork
import com.saplayer.app.ui.components.SaSlider
import com.saplayer.app.ui.theme.LocalGradientColors
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

@Composable
fun PlayerTopBar(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.touchTarget)
            .padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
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
        }
        Text(
            text = stringResource(R.string.now_playing),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = if (onBack != null) Spacing.xs else Spacing.lg)
                .semantics { heading() },
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
fun NowPlayingBody(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    sleepTimerState: SleepTimerState = SleepTimerState(),
    onOpenSleepTimer: (() -> Unit)? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
    onOpenQueue: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenLyrics: (() -> Unit)? = null,
    artworkRef: ArtworkRef? = null,
    lyricsContent: LyricsContent? = null,
    lyricsOffsetMs: Int = 0,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val durationKnown = durationMs > 0L
    val progress = if (durationKnown) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownFraction = dragFraction ?: progress
    val shownPositionMs = (shownFraction * durationMs).toLong()
    val progressDescription = stringResource(
        R.string.player_progress_description,
        formatDuration(shownPositionMs),
        formatDuration(durationMs),
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            val coverInset = Spacing.xxl
            val maxCoverWidth = (maxWidth - coverInset - coverInset).coerceAtLeast(0.dp)
            val coverSide = minOf(maxCoverWidth, maxHeight, Sizes.artworkMax)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = coverInset),
                contentAlignment = Alignment.Center,
            ) {
                ArtworkTile(
                    artworkRef = artworkRef,
                    modifier = Modifier
                        .widthIn(max = coverSide)
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(Spacing.xl))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() },
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            val hasLyrics = lyricsContent?.let { !it.parsed.isEmpty } == true
            if (onToggleFavorite != null || onOpenLyrics != null) {
                Spacer(modifier = Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(
                        Spacing.md,
                        Alignment.CenterHorizontally,
                    ),
                ) {
                    if (onToggleFavorite != null) {
                        val heartShape = MaterialTheme.shapes.medium
                        Box(
                            modifier = Modifier
                                .size(Sizes.favoriteButtonSize)
                                .clip(heartShape)
                                .border(
                                    width = Sizes.cardBorderWidth,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = heartShape,
                                )
                                .toggleable(
                                    value = isFavorite,
                                    role = Role.Checkbox,
                                    onValueChange = { onToggleFavorite() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isFavorite) {
                                        R.drawable.ic_sa_favorite_filled
                                    } else {
                                        R.drawable.ic_sa_favorite
                                    },
                                ),
                                contentDescription = stringResource(
                                    if (isFavorite) {
                                        R.string.action_unfavorite
                                    } else {
                                        R.string.action_favorite
                                    },
                                ),
                                modifier = Modifier.size(Sizes.favoriteIcon),
                                tint = if (isFavorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                    if (onOpenLyrics != null) {
                        val lyricsShape = MaterialTheme.shapes.medium
                        Box(
                            modifier = Modifier
                                .height(Sizes.lyricButtonHeight)
                                .clip(lyricsShape)
                                .border(
                                    width = Sizes.cardBorderWidth,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = lyricsShape,
                                )
                                .clickable(role = Role.Button, onClick = onOpenLyrics)
                                .padding(horizontal = Sizes.lyricButtonHorizontalPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sa_lyrics),
                                        contentDescription = null,
                                        modifier = Modifier.size(Sizes.iconSmall),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (hasLyrics) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(Sizes.statusDot)
                                                .background(
                                                    MaterialTheme.colorScheme.primary,
                                                    CircleShape,
                                                ),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.action_open_lyrics),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            val syncedLyrics = lyricsContent
                ?.takeIf { it.parsed.kind == LyricsKind.SYNCED }
                ?.parsed
                ?.lines
                .orEmpty()
            val displayLyrics = remember(syncedLyrics) {
                LyricsRules.filterCreditLines(syncedLyrics)
            }
            if (displayLyrics.isNotEmpty()) {
                Spacer(modifier = Modifier.height(Spacing.sm))
                SyncedLyricsPreview(
                    lines = displayLyrics,
                    positionMs = positionMs,
                    offsetMs = lyricsOffsetMs,
                    onOpenLyrics = onOpenLyrics,
                )
            }
            if (sleepTimerState.isActive) {
                Spacer(modifier = Modifier.height(Spacing.sm))
                SleepTimerStatusChip(
                    state = sleepTimerState,
                    onClick = onOpenSleepTimer ?: {},
                )
            }
            Spacer(modifier = Modifier.height(Spacing.xs))
            Box(modifier = Modifier.fillMaxWidth()) {
                SaSlider(
                    value = shownFraction,
                    onValueChange = { dragFraction = it },
                    onValueChangeFinished = {
                        val target = dragFraction
                        if (target != null) {
                            onSeek(target)
                        }
                        dragFraction = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    valueRange = 0f..1f,
                    enabled = durationKnown,
                    animateChanges = durationKnown && dragFraction == null && isPlaying,
                    contentDescription = progressDescription,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(shownPositionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (durationKnown) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = formatDuration(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            TransportControls(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                onTogglePlay = onTogglePlay,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
            )
            if (onOpenAudioEffects != null || onOpenSleepTimer != null || onOpenQueue != null) {
                Spacer(modifier = Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenAudioEffects != null) {
                        PlayerActionButton(
                            iconRes = R.drawable.ic_sa_equalizer,
                            label = stringResource(R.string.action_open_audio_effects),
                            onClick = onOpenAudioEffects,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (onOpenSleepTimer != null) {
                        PlayerActionButton(
                            iconRes = R.drawable.ic_sa_sleep_timer,
                            label = stringResource(R.string.action_sleep_timer),
                            onClick = onOpenSleepTimer,
                            active = sleepTimerState.isActive,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (onOpenQueue != null) {
                        PlayerActionButton(
                            iconRes = R.drawable.ic_sa_queue,
                            label = stringResource(R.string.player_action_queue),
                            onClick = onOpenQueue,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerActionButton(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    val contentColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = contentColor,
        )
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SyncedLyricsPreview(
    lines: List<LyricsLine>,
    positionMs: Long,
    offsetMs: Int,
    onOpenLyrics: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) return
    val activeIndex = remember(lines, positionMs, offsetMs) {
        LyricsRules.activeLineIndex(lines, positionMs, offsetMs).coerceAtLeast(0)
    }
    val currentLine = lines.getOrNull(activeIndex) ?: lines.first()
    val nextLine = lines.getOrNull(activeIndex + 1)
    val openLyricsLabel = stringResource(R.string.action_open_lyrics)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.lyricPreviewMinHeight)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = onOpenLyrics != null,
                onClickLabel = openLyricsLabel,
                role = Role.Button,
                onClick = { onOpenLyrics?.invoke() },
            )
            .padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = currentLine.text to nextLine?.text.orEmpty(),
            transitionSpec = {
                fadeIn(animationSpec = tween(durationMillis = LYRIC_PREVIEW_FADE_MS)) togetherWith
                    fadeOut(animationSpec = tween(durationMillis = LYRIC_PREVIEW_FADE_MS))
            },
            label = "lyricsPreview",
            modifier = Modifier.fillMaxWidth(),
        ) { (activeText, nextText) ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.lyricPreviewActiveMinHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    val useSmallFont = activeText.length > LYRIC_PREVIEW_TWO_LINE_CHARS
                    Text(
                        text = activeText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (useSmallFont) 15.sp else 17.sp,
                            lineHeight = if (useSmallFont) 21.sp else 24.sp,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    text = nextText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ArtworkTile(
    artworkRef: ArtworkRef?,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.extraLarge
    AlbumArtwork(
        ref = artworkRef,
        modifier = modifier,
        placeholder = { MusicNotePlaceholder(glyphSize = Sizes.artworkGlyph) },
        shape = shape,
        contentDescription = stringResource(R.string.album_artwork),
    )
}

/**
 * Subtle vertical gradient tinted by the dominant cover color, falling back to the theme
 * primary when a track has no usable artwork. Blended into the theme background so text
 * contrast from the Material color scheme stays intact.
 */
@Composable
fun rememberPlayerBackgroundColors(artworkRef: ArtworkRef?): List<Color> {
    val background = MaterialTheme.colorScheme.background
    val fallbackAccent = MaterialTheme.colorScheme.primary
    val artwork = rememberAlbumArtwork(artworkRef)
    val fallbackArgb = fallbackAccent.toArgb().toLong() and 0xFFFFFFFFL
    val accent = remember(artwork, fallbackAccent) {
        artwork?.let { bitmap ->
            Color(dominantArtworkAccent(bitmap, fallbackArgb))
        } ?: fallbackAccent
    }
    return remember(background, accent) {
        listOf(
            lerp(background, accent, PLAYER_BACKGROUND_TOP_TINT),
            lerp(background, accent, PLAYER_BACKGROUND_MIDDLE_TINT),
            background,
        )
    }
}

private fun dominantArtworkAccent(bitmap: ImageBitmap, fallback: Long): Long {
    val androidBitmap = bitmap.asAndroidBitmap()
    val width = androidBitmap.width
    val height = androidBitmap.height
    if (width <= 0 || height <= 0) return fallback
    val samples = IntArray(ARTWORK_SAMPLE_EDGE * ARTWORK_SAMPLE_EDGE)
    var index = 0
    for (row in 0 until ARTWORK_SAMPLE_EDGE) {
        val y = ((row * 2 + 1) * height / (ARTWORK_SAMPLE_EDGE * 2))
            .coerceIn(0, height - 1)
        for (column in 0 until ARTWORK_SAMPLE_EDGE) {
            val x = ((column * 2 + 1) * width / (ARTWORK_SAMPLE_EDGE * 2))
                .coerceIn(0, width - 1)
            samples[index++] = androidBitmap.getPixel(x, y)
        }
    }
    return NotificationThemeRules.dominantAccent(samples, fallback)
}

@Composable
private fun TransportControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradient = LocalGradientColors.current
    val pauseLabel = stringResource(R.string.action_pause)
    val activeTint = MaterialTheme.colorScheme.primary
    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = TRANSPORT_INACTIVE_ALPHA,
    )
    val repeatDescription = when (repeatMode) {
        RepeatMode.OFF -> stringResource(R.string.action_repeat_off)
        RepeatMode.ALL -> stringResource(R.string.action_repeat_all)
        RepeatMode.ONE -> stringResource(R.string.action_repeat_one)
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconToggleButton(
            checked = shuffleEnabled,
            onCheckedChange = { onToggleShuffle() },
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            TransportIcon(
                iconRes = R.drawable.ic_sa_shuffle,
                contentDescription = stringResource(
                    if (shuffleEnabled) {
                        R.string.action_shuffle_on
                    } else {
                        R.string.action_shuffle_off
                    },
                ),
                tint = if (shuffleEnabled) activeTint else inactiveTint,
                showActiveDot = shuffleEnabled,
            )
        }
        IconButton(
            onClick = onSkipPrevious,
            enabled = hasPrevious,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            TransportIcon(
                iconRes = R.drawable.ic_sa_skip_previous,
                contentDescription = stringResource(R.string.action_previous),
                tint = LocalContentColor.current,
            )
        }
        Box(
            modifier = Modifier
                .size(Sizes.playButton)
                .clip(CircleShape)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(gradient.heroStart, gradient.heroEnd),
                    ),
                )
                .clickable(role = Role.Button, onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(Sizes.iconMedium)
                        .semantics { contentDescription = pauseLabel },
                    color = gradient.onHero,
                    strokeWidth = Sizes.progressStroke,
                )
            } else if (isPlaying) {
                Icon(
                    painter = painterResource(R.drawable.ic_pause),
                    contentDescription = pauseLabel,
                    modifier = Modifier.size(Sizes.playIcon),
                    tint = gradient.onHero,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = stringResource(R.string.action_play),
                    modifier = Modifier.size(Sizes.playIcon),
                    tint = gradient.onHero,
                )
            }
        }
        IconButton(
            onClick = onSkipNext,
            enabled = hasNext,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            TransportIcon(
                iconRes = R.drawable.ic_sa_skip_next,
                contentDescription = stringResource(R.string.action_next),
                tint = LocalContentColor.current,
            )
        }
        IconButton(
            onClick = onCycleRepeat,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            TransportIcon(
                iconRes = if (repeatMode == RepeatMode.ONE) {
                    R.drawable.ic_sa_repeat_one
                } else {
                    R.drawable.ic_sa_repeat
                },
                contentDescription = repeatDescription,
                tint = if (repeatMode == RepeatMode.OFF) inactiveTint else activeTint,
                showActiveDot = repeatMode != RepeatMode.OFF,
            )
        }
    }
}

@Composable
fun QueueHeader(
    count: Int,
    canAddAudio: Boolean,
    onAddAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.queue_header, count),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        TextButton(onClick = onAddAudio, enabled = canAddAudio) {
            Icon(
                painter = painterResource(R.drawable.ic_sa_add),
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconMedium),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(
                text = stringResource(R.string.add_audio),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun QueueItemRow(
    title: String,
    artist: String?,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    dragging: Boolean = false,
    reorderEnabled: Boolean = false,
    onDragStart: () -> Unit = {},
    onDrag: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val containerColor = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isCurrent) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (isCurrent) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val reorderLabel = stringResource(R.string.queue_reorder_handle, title)
    val moveUpLabel = stringResource(R.string.playlist_move_up)
    val moveDownLabel = stringResource(R.string.playlist_move_down)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (dragging) Spacing.xs else 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = Spacing.touchTarget)
                    .clickable(onClick = onClick)
                    .padding(
                        start = Spacing.lg,
                        top = Spacing.xs,
                        bottom = Spacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sa_song),
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.iconMedium),
                )
                Spacer(modifier = Modifier.width(Spacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!artist.isNullOrBlank()) {
                        Text(
                            text = artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(R.drawable.ic_sa_delete),
                    contentDescription = stringResource(R.string.action_remove_from_queue),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
            if (reorderEnabled) {
                Box(
                    modifier = Modifier
                        .size(Spacing.touchTarget)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { currentOnDragStart() },
                                onDragEnd = { currentOnDragEnd() },
                                onDragCancel = { currentOnDragCancel() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    currentOnDrag(dragAmount.y)
                                },
                            )
                        }
                        .semantics {
                            contentDescription = reorderLabel
                            customActions = buildList {
                                onMoveUp?.let { action ->
                                    add(
                                        CustomAccessibilityAction(moveUpLabel) {
                                            action()
                                            true
                                        },
                                    )
                                }
                                onMoveDown?.let { action ->
                                    add(
                                        CustomAccessibilityAction(moveDownLabel) {
                                            action()
                                            true
                                        },
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sa_drag_handle),
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconMedium),
                        tint = if (dragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportIcon(
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    tint: Color,
    showActiveDot: Boolean = false,
) {
    Box(
        modifier = Modifier.size(Spacing.touchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = tint,
        )
        if (showActiveDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Spacing.xs)
                    .size(Sizes.statusDot)
                    .clip(CircleShape)
                    .background(tint),
            )
        }
    }
}

private const val LYRIC_PREVIEW_TWO_LINE_CHARS = 38
private const val LYRIC_PREVIEW_FADE_MS = 180
private const val TRANSPORT_INACTIVE_ALPHA = 0.55f
private const val ARTWORK_SAMPLE_EDGE = 16
private const val PLAYER_BACKGROUND_TOP_TINT = 0.16f
private const val PLAYER_BACKGROUND_MIDDLE_TINT = 0.05f
