package com.saplayer.app.ui.audio

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saplayer.app.R
import com.saplayer.app.domain.CrossfadeRules
import com.saplayer.app.domain.EqualizerCurves
import com.saplayer.app.domain.PlaybackSpeedRules
import com.saplayer.app.domain.model.AudioSettings
import com.saplayer.app.domain.model.EFFECT_STRENGTH_MAX
import com.saplayer.app.domain.model.EqualizerPreset
import com.saplayer.app.player.AudioEffectCapabilities
import com.saplayer.app.player.AudioEffectsState
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing
import kotlin.math.roundToInt

@Composable
fun AudioEffectsRoute(
    modifier: Modifier = Modifier,
    viewModel: AudioEffectsViewModel = viewModel(),
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    AudioEffectsScreen(
        state = state,
        onBack = onBack,
        onEffectsEnabledChange = viewModel::setEffectsEnabled,
        onPresetSelected = viewModel::selectPreset,
        onCustomLevelsSaved = viewModel::saveCustomPreset,
        onBassBoostChange = viewModel::setBassBoost,
        onVirtualizerChange = viewModel::setVirtualizer,
        onGaplessChange = viewModel::setGaplessEnabled,
        onCrossfadeChange = viewModel::setCrossfadeSeconds,
        onPlaybackSpeedChange = viewModel::setPlaybackSpeedPercent,
        onPlaybackPitchChange = viewModel::setPlaybackPitchPercent,
        onResumeOnHeadsetReconnectChange = viewModel::setResumeOnHeadsetReconnect,
        onOpenSystemPanel = { viewModel.openSystemPanel(context) },
        onPreviewCustomLevels = viewModel::previewCustomLevels,
        onPreviewBassBoost = viewModel::previewBassBoost,
        onPreviewVirtualizer = viewModel::previewVirtualizer,
        modifier = modifier,
    )
}

@Composable
fun AudioEffectsScreen(
    state: AudioEffectsState,
    onBack: () -> Unit,
    onEffectsEnabledChange: (Boolean) -> Unit,
    onPresetSelected: (EqualizerPreset) -> Unit,
    onCustomLevelsSaved: (List<Int>) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onOpenSystemPanel: () -> Unit,
    modifier: Modifier = Modifier,
    onPlaybackSpeedChange: (Int) -> Unit = {},
    onPlaybackPitchChange: (Int) -> Unit = {},
    onResumeOnHeadsetReconnectChange: (Boolean) -> Unit = {},
    onPreviewCustomLevels: (List<Int>) -> Unit = {},
    onPreviewBassBoost: (Int) -> Unit = {},
    onPreviewVirtualizer: (Int) -> Unit = {},
) {
    val settings = state.settings
    val capabilities = state.capabilities
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AudioEffectsHeader(onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwitchRow(
                        title = stringResource(R.string.audio_effects_title),
                        description = stringResource(R.string.audio_effects_desc),
                        checked = settings.effectsEnabled,
                        enabled = capabilities.anySupported,
                        onCheckedChange = onEffectsEnabledChange,
                    )
                    if (!capabilities.anySupported) {
                        UnsupportedNote(stringResource(R.string.audio_effects_unsupported))
                    }
                }
                AudioSection(title = stringResource(R.string.audio_section_equalizer)) {
                    if (!capabilities.equalizerReady) {
                        UnsupportedNote(stringResource(R.string.audio_equalizer_unsupported))
                    } else {
                        PresetChips(
                            selectedPreset = settings.preset,
                            onPresetSelected = onPresetSelected,
                        )
                        Spacer(modifier = Modifier.height(Spacing.sm))
                        EqualizerBands(
                            settings = settings,
                            capabilities = capabilities,
                            onPreviewLevels = onPreviewCustomLevels,
                            onCustomLevelsSaved = onCustomLevelsSaved,
                        )
                    }
                }
                AudioSection(title = stringResource(R.string.audio_section_bass_boost)) {
                    if (!capabilities.bassBoostSupported) {
                        UnsupportedNote(stringResource(R.string.audio_bass_boost_unsupported))
                    } else {
                        StrengthSlider(
                            label = stringResource(R.string.audio_section_bass_boost),
                            strength = settings.bassBoost,
                            onPreview = onPreviewBassBoost,
                            onCommit = onBassBoostChange,
                        )
                    }
                }
                AudioSection(title = stringResource(R.string.audio_section_virtualizer)) {
                    if (!capabilities.virtualizerSupported) {
                        UnsupportedNote(stringResource(R.string.audio_virtualizer_unsupported))
                    } else {
                        StrengthSlider(
                            label = stringResource(R.string.audio_section_virtualizer),
                            strength = settings.virtualizer,
                            onPreview = onPreviewVirtualizer,
                            onCommit = onVirtualizerChange,
                        )
                    }
                }
                AudioSection(title = stringResource(R.string.audio_section_external)) {
                    if (state.systemPanelAvailable) {
                        OutlinedButton(
                            onClick = onOpenSystemPanel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = Spacing.touchTarget),
                        ) {
                            Text(
                                text = stringResource(R.string.audio_open_system_eq),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Spacer(modifier = Modifier.height(Spacing.xs))
                    }
                    Text(
                        text = stringResource(R.string.audio_external_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.xs),
                    )
                }
                AudioSection(title = stringResource(R.string.audio_section_playback)) {
                    SwitchRow(
                        title = stringResource(R.string.audio_gapless_title),
                        description = stringResource(R.string.audio_gapless_desc),
                        checked = settings.gaplessEnabled,
                        onCheckedChange = onGaplessChange,
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    CrossfadeControl(
                        seconds = settings.crossfadeSeconds,
                        onCommit = onCrossfadeChange,
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    PlaybackRateSlider(
                        title = stringResource(R.string.audio_speed_title),
                        description = stringResource(R.string.audio_speed_desc),
                        percent = settings.playbackSpeedPercent,
                        minPercent = PlaybackSpeedRules.MIN_PERCENT,
                        maxPercent = PlaybackSpeedRules.MAX_PERCENT,
                        factor = { PlaybackSpeedRules.factor(it) },
                        snapPercent = { PlaybackSpeedRules.snapPercent(it) },
                        onCommit = onPlaybackSpeedChange,
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    PlaybackRateSlider(
                        title = stringResource(R.string.audio_pitch_title),
                        description = stringResource(R.string.audio_pitch_desc),
                        percent = settings.playbackPitchPercent,
                        minPercent = PlaybackSpeedRules.PITCH_MIN_PERCENT,
                        maxPercent = PlaybackSpeedRules.PITCH_MAX_PERCENT,
                        factor = { PlaybackSpeedRules.pitchFactor(it) },
                        snapPercent = { PlaybackSpeedRules.snapPitchPercent(it) },
                        onCommit = onPlaybackPitchChange,
                    )
                    if (PlaybackSpeedRules.isExtremeSpeed(settings.playbackSpeedPercent) ||
                        PlaybackSpeedRules.isExtremePitch(settings.playbackPitchPercent)
                    ) {
                        Spacer(modifier = Modifier.height(Spacing.xs))
                        Text(
                            text = stringResource(R.string.audio_quality_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Spacing.xs),
                        )
                    }
                    Spacer(modifier = Modifier.height(Spacing.md))
                    SwitchRow(
                        title = stringResource(R.string.audio_resume_reconnect_title),
                        description = stringResource(R.string.audio_resume_reconnect_desc),
                        checked = settings.resumeOnHeadsetReconnect,
                        onCheckedChange = onResumeOnHeadsetReconnectChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioEffectsHeader(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Spacing.xs,
                end = Spacing.lg,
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
        Spacer(modifier = Modifier.width(Spacing.xs))
        Text(
            text = stringResource(R.string.audio_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun AudioSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = Spacing.xs)
                .semantics { heading() },
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        content()
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
private fun UnsupportedNote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Spacing.xs),
    )
}

@Composable
private fun PresetChips(
    selectedPreset: EqualizerPreset,
    onPresetSelected: (EqualizerPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        EqualizerPreset.entries.forEach { preset ->
            FilterChip(
                selected = preset == selectedPreset,
                onClick = { onPresetSelected(preset) },
                label = {
                    Text(
                        text = stringResource(preset.labelRes()),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@Composable
private fun EqualizerBands(
    settings: AudioSettings,
    capabilities: AudioEffectCapabilities,
    onPreviewLevels: (List<Int>) -> Unit,
    onCustomLevelsSaved: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val frequencies = capabilities.bandFrequenciesHz
    val minMb = capabilities.bandLevelMinMb
    val maxMb = capabilities.bandLevelMaxMb
    if (frequencies.isEmpty() || minMb >= maxMb) {
        UnsupportedNote(stringResource(R.string.audio_equalizer_unsupported), modifier)
        return
    }
    val effectiveLevels = EqualizerCurves.levelsFor(
        preset = settings.preset,
        bandFrequenciesHz = frequencies,
        minMb = minMb,
        maxMb = maxMb,
        customLevelsMb = settings.customBandLevelsMb,
    )
    if (effectiveLevels.isEmpty()) {
        UnsupportedNote(stringResource(R.string.audio_equalizer_unsupported), modifier)
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        frequencies.forEachIndexed { index, frequencyHz ->
            val levelsWith = { newLevelMb: Int ->
                effectiveLevels.toMutableList().also { updated ->
                    if (index in updated.indices) {
                        updated[index] = newLevelMb
                    }
                }
            }
            BandSliderRow(
                frequencyHz = frequencyHz,
                levelMb = effectiveLevels.getOrElse(index) { 0 },
                minMb = minMb,
                maxMb = maxMb,
                onPreview = { newLevelMb -> onPreviewLevels(levelsWith(newLevelMb)) },
                onCommit = { newLevelMb -> onCustomLevelsSaved(levelsWith(newLevelMb)) },
            )
        }
    }
}

@Composable
private fun BandSliderRow(
    frequencyHz: Int,
    levelMb: Int,
    minMb: Int,
    maxMb: Int,
    onPreview: (Int) -> Unit,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val minLevel = minOf(minMb, maxMb)
    val maxLevel = maxOf(minMb, maxMb)
    val low = minLevel.toFloat()
    val high = maxLevel.toFloat()
    val hasRange = low < high
    var dragValue by remember(frequencyHz) { mutableStateOf<Float?>(null) }
    var pendingCommit by remember(frequencyHz) { mutableStateOf<Int?>(null) }
    LaunchedEffect(levelMb) { pendingCommit = null }
    val baseLevelMb = (pendingCommit ?: levelMb).coerceIn(minLevel, maxLevel)
    val currentValue = if (hasRange) {
        (dragValue ?: baseLevelMb.toFloat()).coerceIn(low, high)
    } else {
        low
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = EqualizerCurves.formatBandFrequency(frequencyHz),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = EqualizerCurves.formatGainDb(currentValue.roundToInt()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (hasRange) {
            val label = EqualizerCurves.formatBandFrequency(frequencyHz)
            Slider(
                value = currentValue,
                onValueChange = { raw ->
                    dragValue = raw
                    onPreview(raw.roundToInt().coerceIn(minLevel, maxLevel))
                },
                onValueChangeFinished = {
                    val committed = (dragValue ?: levelMb.toFloat())
                        .roundToInt()
                        .coerceIn(minLevel, maxLevel)
                    dragValue = null
                    pendingCommit = committed
                    onPreview(committed)
                    onCommit(committed)
                },
                valueRange = low..high,
                colors = sliderColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Spacing.touchTarget)
                    .semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun StrengthSlider(
    label: String,
    strength: Int,
    onPreview: (Int) -> Unit,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var pendingCommit by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(strength) { pendingCommit = null }
    val maxStrength = EFFECT_STRENGTH_MAX.toFloat()
    val baseStrength = pendingCommit ?: strength
    val currentValue = (dragValue ?: baseStrength.toFloat()).coerceIn(0f, maxStrength)
    val percent = (currentValue / maxStrength * 100f).roundToInt().coerceIn(0, 100)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.audio_percent, percent),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.End),
        )
        Slider(
            value = currentValue,
            onValueChange = { raw ->
                dragValue = raw
                onPreview(raw.roundToInt().coerceIn(0, EFFECT_STRENGTH_MAX))
            },
            onValueChangeFinished = {
                val committed = (dragValue ?: strength.toFloat())
                    .roundToInt()
                    .coerceIn(0, EFFECT_STRENGTH_MAX)
                dragValue = null
                pendingCommit = committed
                onPreview(committed)
                onCommit(committed)
            },
            valueRange = 0f..maxStrength,
            colors = sliderColors(),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Spacing.touchTarget)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
private fun CrossfadeControl(
    seconds: Int,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var pendingCommit by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(seconds) { pendingCommit = null }
    val maxSeconds = CrossfadeRules.MAX_SECONDS.toFloat()
    val baseSeconds = pendingCommit ?: seconds
    val currentValue = (dragValue ?: baseSeconds.toFloat()).coerceIn(0f, maxSeconds)
    val rounded = currentValue.roundToInt().coerceIn(0, CrossfadeRules.MAX_SECONDS)
    val label = stringResource(R.string.audio_crossfade_title)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (rounded == 0) {
                    stringResource(R.string.audio_crossfade_off)
                } else {
                    stringResource(R.string.audio_crossfade_seconds, rounded)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = stringResource(R.string.audio_crossfade_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = currentValue,
            onValueChange = { dragValue = it },
            onValueChangeFinished = {
                val committed = (dragValue ?: seconds.toFloat())
                    .roundToInt()
                    .coerceIn(0, CrossfadeRules.MAX_SECONDS)
                dragValue = null
                pendingCommit = committed
                onCommit(committed)
            },
            valueRange = 0f..maxSeconds,
            colors = sliderColors(),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Spacing.touchTarget)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
private fun PlaybackRateSlider(
    title: String,
    description: String,
    percent: Int,
    minPercent: Int,
    maxPercent: Int,
    factor: (Int) -> Float,
    snapPercent: (Int) -> Int,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragPercent by remember { mutableStateOf<Float?>(null) }
    var pendingCommit by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(percent) { pendingCommit = null }
    val minValue = minPercent.toFloat()
    val maxValue = maxPercent.toFloat()
    val basePercent = pendingCommit ?: percent
    val currentValue = (dragPercent ?: basePercent.toFloat()).coerceIn(minValue, maxValue)
    val shownPercent = snapPercent(currentValue.roundToInt())
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.audio_rate_value,
                    factor(shownPercent),
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = currentValue,
            onValueChange = { dragPercent = it },
            onValueChangeFinished = {
                val committed = snapPercent(
                    (dragPercent ?: percent.toFloat()).roundToInt(),
                )
                dragPercent = null
                pendingCommit = committed
                onCommit(committed)
            },
            valueRange = minValue..maxValue,
            colors = sliderColors(),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Spacing.touchTarget)
                .semantics { contentDescription = title },
        )
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primary,
    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
)

@StringRes
private fun EqualizerPreset.labelRes(): Int = when (this) {
    EqualizerPreset.NORMAL -> R.string.preset_normal
    EqualizerPreset.POP -> R.string.preset_pop
    EqualizerPreset.ROCK -> R.string.preset_rock
    EqualizerPreset.JAZZ -> R.string.preset_jazz
    EqualizerPreset.CLASSICAL -> R.string.preset_classical
    EqualizerPreset.BASS_BOOSTER -> R.string.preset_bass_booster
    EqualizerPreset.VOCAL -> R.string.preset_vocal
    EqualizerPreset.CUSTOM -> R.string.preset_custom
}

private val previewCapabilities = AudioEffectCapabilities(
    equalizerSupported = true,
    bassBoostSupported = true,
    virtualizerSupported = true,
    bandFrequenciesHz = listOf(60, 230, 910, 3600, 14000),
    bandLevelMinMb = -1500,
    bandLevelMaxMb = 1500,
)

@Preview(name = "Audio Effects Light", showBackground = true)
@Preview(name = "Audio Effects Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Audio Effects Font 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun AudioEffectsScreenPreview() {
    SaPlayerTheme {
        AudioEffectsScreen(
            state = AudioEffectsState(
                settings = AudioSettings(
                    effectsEnabled = true,
                    preset = EqualizerPreset.ROCK,
                    bassBoost = 400,
                    virtualizer = 250,
                    gaplessEnabled = true,
                    crossfadeSeconds = 4,
                ),
                capabilities = previewCapabilities,
                audioSessionId = 1,
                systemPanelAvailable = true,
            ),
            onBack = {},
            onEffectsEnabledChange = {},
            onPresetSelected = {},
            onCustomLevelsSaved = {},
            onBassBoostChange = {},
            onVirtualizerChange = {},
            onGaplessChange = {},
            onCrossfadeChange = {},
            onOpenSystemPanel = {},
        )
    }
}

@Preview(name = "Audio Effects Unsupported", showBackground = true)
@Composable
private fun AudioEffectsUnsupportedPreview() {
    SaPlayerTheme {
        AudioEffectsScreen(
            state = AudioEffectsState(
                settings = AudioSettings(),
                capabilities = AudioEffectCapabilities(),
            ),
            onBack = {},
            onEffectsEnabledChange = {},
            onPresetSelected = {},
            onCustomLevelsSaved = {},
            onBassBoostChange = {},
            onVirtualizerChange = {},
            onGaplessChange = {},
            onCrossfadeChange = {},
            onOpenSystemPanel = {},
        )
    }
}
