package com.saplayer.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.player.SleepTimerRules
import com.saplayer.app.player.SleepTimerState
import com.saplayer.app.player.SleepTimerType
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

private val SLEEP_TIMER_PRESET_MINUTES = listOf(5, 10, 15, 30, 45, 60)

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
                painter = painterResource(R.drawable.ic_sleep_timer),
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    onDismiss: () -> Unit,
    onStartCountdown: (Int) -> Unit,
    onStopAfterCurrentTrack: () -> Unit,
    onStopAfterSongs: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customMinutes by rememberSaveable { mutableStateOf("") }
    var songCount by rememberSaveable { mutableStateOf("1") }
    val parsedCustomMinutes = SleepTimerRules.parseMinutesInput(customMinutes)
    val parsedSongCount = SleepTimerRules.parseSongCountInput(songCount)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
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
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(Sizes.iconMedium),
                    )
                }
            }
            if (state.isActive) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = Spacing.lg,
                            end = Spacing.sm,
                            top = Spacing.sm,
                            bottom = Spacing.sm,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sleep_timer),
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.iconSmall),
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Text(
                            text = sleepTimerStatusText(state),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                onCancel()
                                onDismiss()
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.sleep_timer_cancel),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
            SectionLabel(text = stringResource(R.string.sleep_timer_section_countdown))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                SLEEP_TIMER_PRESET_MINUTES.forEach { minutes ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onStartCountdown(minutes)
                            onDismiss()
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.sleep_timer_preset_minutes, minutes),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customMinutes,
                    onValueChange = { input ->
                        if (input.length <= 4 && input.all { it.isDigit() }) {
                            customMinutes = input
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.sleep_timer_custom_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                )
                Button(
                    onClick = {
                        parsedCustomMinutes?.let { minutes ->
                            onStartCountdown(minutes)
                            onDismiss()
                        }
                    },
                    enabled = parsedCustomMinutes != null,
                    modifier = Modifier.defaultMinSize(minHeight = Spacing.touchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.sleep_timer_start),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            SectionLabel(text = stringResource(R.string.sleep_timer_section_after))
            OutlinedButton(
                onClick = {
                    onStopAfterCurrentTrack()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Spacing.touchTarget),
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_after_current),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = songCount,
                    onValueChange = { input ->
                        if (input.length <= 2 && input.all { it.isDigit() }) {
                            songCount = input
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.sleep_timer_songs_field_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                )
                Button(
                    onClick = {
                        parsedSongCount?.let { count ->
                            onStopAfterSongs(count)
                            onDismiss()
                        }
                    },
                    enabled = parsedSongCount != null,
                    modifier = Modifier.defaultMinSize(minHeight = Spacing.touchTarget),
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
