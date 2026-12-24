package com.saplayer.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.player.SleepTimerRules
import com.saplayer.app.player.SleepTimerState
import com.saplayer.app.player.SleepTimerType
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

private enum class SleepTimerDraftMode {
    DURATION,
    AFTER_CURRENT,
    AFTER_SONGS,
}

/** Remaining time / active mode text shared by the Now Playing chip and the sheet header. */
@Composable
fun sleepTimerStatusText(state: SleepTimerState): String = when (state.type) {
    SleepTimerType.OFF -> ""
    SleepTimerType.COUNTDOWN -> stringResource(
        R.string.sleep_timer_status_countdown,
        SleepTimerRules.formatCountdown(state.remainingMs),
    )
    SleepTimerType.AFTER_CURRENT_TRACK -> stringResource(R.string.sleep_timer_status_after_song)
    SleepTimerType.AFTER_SONGS -> {
        val count = state.remainingSongs.coerceAtLeast(0)
        stringResource(
            R.string.sleep_timer_status_songs,
            pluralStringResource(R.plurals.sleep_tracks_left, count, count),
        )
    }
}

@Composable
fun SleepTimerStatusChip(
    state: SleepTimerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.isActive) return
    AssistChip(
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = sleepTimerStatusText(state),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_sa_sleep_timer),
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconSmall),
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    onDismiss: () -> Unit,
    onStartCountdown: (Int, Boolean) -> Unit,
    onStopAfterCurrentTrack: (Boolean) -> Unit,
    onStopAfterSongs: (Int, Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMinutes by remember { mutableIntStateOf(SleepTimerRules.DEFAULT_SLIDER_MINUTES) }
    var draftMode by remember { mutableStateOf(SleepTimerDraftMode.DURATION) }
    var songCount by remember { mutableIntStateOf(1) }
    var fadeOutEnabled by remember { mutableStateOf(true) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(Spacing.touchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sa_close),
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(Sizes.iconMedium),
                    )
                }
            }
            if (state.isActive) {
                SleepTimerActiveContent(
                    state = state,
                    onAddFiveMinutes = {
                        val newMinutes = if (state.type == SleepTimerType.COUNTDOWN) {
                            SleepTimerRules.addMinutesToRemaining(
                                remainingMs = state.remainingMs,
                                extraMinutes = SleepTimerRules.EXTEND_STEP_MINUTES,
                            )
                        } else {
                            SleepTimerRules.EXTEND_STEP_MINUTES
                        }
                        onStartCountdown(newMinutes, state.fadeOutEnabled)
                    },
                    onCancel = {
                        onCancel()
                        onDismiss()
                    },
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    SectionLabel(text = stringResource(R.string.sleep_timer_section_countdown))
                    Text(
                        text = stringResource(
                            R.string.sleep_timer_preset_minutes,
                            selectedMinutes,
                        ),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Slider(
                        value = selectedMinutes.toFloat(),
                        onValueChange = { value ->
                            selectedMinutes = SleepTimerRules.snapSliderMinutes(value)
                            draftMode = SleepTimerDraftMode.DURATION
                        },
                        valueRange = SleepTimerRules.SLIDER_MIN_MINUTES.toFloat()..
                            SleepTimerRules.SLIDER_MAX_MINUTES.toFloat(),
                        steps = SLEEP_TIMER_SLIDER_STEPS,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SleepTimerPresetRow(
                        selectedMinutes = selectedMinutes.takeIf {
                            draftMode == SleepTimerDraftMode.DURATION
                        },
                        onSelect = { minutes ->
                            selectedMinutes = minutes
                            draftMode = SleepTimerDraftMode.DURATION
                        },
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    SectionLabel(text = stringResource(R.string.sleep_timer_section_after))
                    SleepTimerChoiceRow(
                        selected = draftMode == SleepTimerDraftMode.AFTER_CURRENT,
                        onClick = { draftMode = SleepTimerDraftMode.AFTER_CURRENT },
                        label = stringResource(R.string.sleep_timer_after_current),
                    )
                    SleepTimerChoiceRow(
                        selected = draftMode == SleepTimerDraftMode.AFTER_SONGS,
                        onClick = { draftMode = SleepTimerDraftMode.AFTER_SONGS },
                        label = pluralStringResource(
                            R.plurals.sleep_timer_after_songs_count,
                            songCount,
                            songCount,
                        ),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        songCount = SleepTimerRules.clampSongCount(songCount - 1)
                                        draftMode = SleepTimerDraftMode.AFTER_SONGS
                                    },
                                    enabled = songCount > SleepTimerRules.MIN_SONG_COUNT,
                                    modifier = Modifier.size(Spacing.touchTarget),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sa_minus),
                                        contentDescription = stringResource(
                                            R.string.sleep_timer_decrease_songs,
                                        ),
                                        modifier = Modifier.size(Sizes.iconMedium),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        songCount = SleepTimerRules.clampSongCount(songCount + 1)
                                        draftMode = SleepTimerDraftMode.AFTER_SONGS
                                    },
                                    enabled = songCount < SleepTimerRules.MAX_SONG_COUNT,
                                    modifier = Modifier.size(Spacing.touchTarget),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sa_add),
                                        contentDescription = stringResource(
                                            R.string.sleep_timer_increase_songs,
                                        ),
                                        modifier = Modifier.size(Sizes.iconMedium),
                                    )
                                }
                            }
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .toggleable(
                            value = fadeOutEnabled,
                            onValueChange = { fadeOutEnabled = it },
                            role = Role.Switch,
                        )
                        .defaultMinSize(minHeight = Spacing.touchTarget)
                        .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.sleep_timer_fade_label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(Spacing.md))
                    Switch(
                        checked = fadeOutEnabled,
                        onCheckedChange = null,
                    )
                }
                Button(
                    onClick = {
                        when (draftMode) {
                            SleepTimerDraftMode.DURATION -> {
                                onStartCountdown(selectedMinutes, fadeOutEnabled)
                            }
                            SleepTimerDraftMode.AFTER_CURRENT -> {
                                onStopAfterCurrentTrack(fadeOutEnabled)
                            }
                            SleepTimerDraftMode.AFTER_SONGS -> {
                                onStopAfterSongs(songCount, fadeOutEnabled)
                            }
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = Spacing.touchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.sleep_timer_start),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

private val SLEEP_TIMER_SLIDER_STEPS: Int =
    (SleepTimerRules.SLIDER_MAX_MINUTES - SleepTimerRules.SLIDER_MIN_MINUTES) /
        SleepTimerRules.SLIDER_STEP_MINUTES - 1

@Composable
private fun SleepTimerActiveContent(
    state: SleepTimerState,
    onAddFiveMinutes: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCountdown = state.type == SleepTimerType.COUNTDOWN
    val progress = if (isCountdown) {
        SleepTimerRules.countdownProgress(state.remainingMs, state.totalMs)
            .takeIf { state.totalMs > 0L }
            ?: 1f
    } else {
        1f
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressColor = MaterialTheme.colorScheme.primary
    val ringStroke = Sizes.sleepTimerRingStroke
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        Box(
            modifier = Modifier.size(Sizes.sleepTimerRing),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = Stroke(width = ringStroke.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                if (progress > 0f) {
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = stroke,
                    )
                }
            }
            if (isCountdown) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    Text(
                        text = SleepTimerRules.formatCountdown(state.remainingMs),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.sleep_timer_remaining),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = sleepTimerStatusText(state),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = Spacing.xl),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FilledTonalButton(
                onClick = onAddFiveMinutes,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = Spacing.touchTarget),
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_add_five),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = Spacing.touchTarget),
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SleepTimerPresetRow(
    selectedMinutes: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(Spacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        SleepTimerRules.PRESET_MINUTES.forEach { minutes ->
            val selected = minutes == selectedMinutes
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    )
                    .selectable(
                        selected = selected,
                        onClick = { onSelect(minutes) },
                        role = Role.RadioButton,
                    )
                    .defaultMinSize(minHeight = Spacing.touchTarget)
                    .padding(horizontal = Spacing.xxs, vertical = Spacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_preset_minutes, minutes),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SleepTimerChoiceRow(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            )
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.xs),
        )
        trailing?.invoke()
    }
}

@Composable
private fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(horizontal = Spacing.xs)
            .semantics { heading() },
    )
}
