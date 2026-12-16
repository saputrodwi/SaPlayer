package com.saplayer.app.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.player.formatDuration
import com.saplayer.app.ui.theme.LocalGradientColors
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

private const val InactiveTrackAlpha = 0.32f
private const val DisabledTrackAlpha = 0.38f

@Composable
fun NowPlayingCard(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradient = LocalGradientColors.current
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val durationKnown = durationMs > 0L
    val progress = if (durationKnown) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownFraction = dragFraction ?: progress
    val transportButtonColors = IconButtonDefaults.iconButtonColors(
        contentColor = gradient.onHero,
    )
    val pauseLabel = stringResource(R.string.action_pause)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(gradient.heroStart, gradient.heroEnd),
                ),
            )
            .padding(Spacing.xl),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_brand_logo),
                contentDescription = null,
                modifier = Modifier.size(Sizes.brandMarkSmall),
            )
            Spacer(modifier = Modifier.width(Spacing.md))
            Text(
                text = stringResource(R.string.now_playing),
                style = MaterialTheme.typography.labelLarge,
                color = gradient.onHero,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = gradient.onHero,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = gradient.onHero,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(Spacing.md))
        Slider(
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
            enabled = durationKnown,
            colors = SliderDefaults.colors(
                thumbColor = gradient.onHero,
                activeTrackColor = gradient.onHero,
                inactiveTrackColor = gradient.onHero.copy(alpha = InactiveTrackAlpha),
                disabledThumbColor = gradient.onHero.copy(alpha = DisabledTrackAlpha),
                disabledActiveTrackColor = gradient.onHero.copy(alpha = DisabledTrackAlpha),
                disabledInactiveTrackColor = gradient.onHero.copy(alpha = DisabledTrackAlpha),
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration((shownFraction * durationMs).toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = gradient.onHero,
            )
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = gradient.onHero,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSkipPrevious,
                enabled = hasPrevious,
                modifier = Modifier.size(Spacing.touchTarget),
                colors = transportButtonColors,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_skip_previous),
                    contentDescription = stringResource(R.string.action_previous),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
            Spacer(modifier = Modifier.width(Spacing.lg))
            FilledIconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(Sizes.playButton),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = gradient.onHero,
                    contentColor = gradient.heroStart,
                ),
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(Sizes.iconMedium)
                            .semantics { contentDescription = pauseLabel },
                        color = gradient.heroStart,
                        strokeWidth = Sizes.progressStroke,
                    )
                } else if (isPlaying) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pause),
                        contentDescription = pauseLabel,
                        modifier = Modifier.size(Sizes.playIcon),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        modifier = Modifier.size(Sizes.playIcon),
                    )
                }
            }
            Spacer(modifier = Modifier.width(Spacing.lg))
            IconButton(
                onClick = onSkipNext,
                enabled = hasNext,
                modifier = Modifier.size(Spacing.touchTarget),
                colors = transportButtonColors,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_skip_next),
                    contentDescription = stringResource(R.string.action_next),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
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
                imageVector = Icons.Filled.Add,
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
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                start = Spacing.lg,
                top = Spacing.xs,
                bottom = Spacing.xs,
                end = Spacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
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
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_remove_from_queue),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
        }
    }
}
