package com.saplayer.app.ui.settings

import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saplayer.app.BuildConfig
import com.saplayer.app.R
import com.saplayer.app.domain.model.AppSettings
import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.LibraryScanSkipReason
import com.saplayer.app.domain.model.LibraryScanSummary
import com.saplayer.app.domain.model.LyricsSettings
import com.saplayer.app.domain.model.NotificationSettings
import com.saplayer.app.domain.model.NotificationStyle
import com.saplayer.app.domain.model.ThemeMode
import com.saplayer.app.ui.theme.LocalGradientColors
import com.saplayer.app.ui.theme.SaPlayerTheme
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing
import com.saplayer.app.ui.theme.ThemePalettes

private const val THEME_GRID_COLUMNS = 2

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onOpenAudioEffects: (() -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lyricsSettings by viewModel.lyricsSettings.collectAsStateWithLifecycle()
    val notificationSettings by viewModel.notificationSettings.collectAsStateWithLifecycle()
    val scanSummary by viewModel.scanSummary.collectAsStateWithLifecycle()
    SettingsScreen(
        settings = settings,
        lyricsSettings = lyricsSettings,
        notificationSettings = notificationSettings,
        scanSummary = scanSummary,
        onThemeSelected = viewModel::setTheme,
        onModeSelected = viewModel::setThemeMode,
        onIntensitySelected = viewModel::setGradientIntensity,
        onSetOnlineEnabled = viewModel::setOnlineLyricsEnabled,
        onSetWifiOnly = viewModel::setLyricsWifiOnly,
        onSetAutoSearch = viewModel::setLyricsAutoSearch,
        onAcknowledgeOnlinePrivacy = viewModel::acknowledgeOnlineLyricsPrivacy,
        onNotificationStyleSelected = viewModel::setNotificationStyle,
        onSetNotificationDynamicColor = viewModel::setNotificationDynamicColor,
        onSetNotificationLockScreen = viewModel::setNotificationLockScreen,
        onSetNotificationShuffleButton = viewModel::setNotificationShuffleButton,
        onSetNotificationRepeatButton = viewModel::setNotificationRepeatButton,
        onBack = onBack,
        onOpenAudioEffects = onOpenAudioEffects,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    lyricsSettings: LyricsSettings,
    notificationSettings: NotificationSettings,
    onThemeSelected: (AppTheme) -> Unit,
    onModeSelected: (ThemeMode) -> Unit,
    onIntensitySelected: (GradientIntensity) -> Unit,
    onSetOnlineEnabled: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetAutoSearch: (Boolean) -> Unit,
    onAcknowledgeOnlinePrivacy: () -> Unit,
    onNotificationStyleSelected: (NotificationStyle) -> Unit,
    onSetNotificationDynamicColor: (Boolean) -> Unit,
    onSetNotificationLockScreen: (Boolean) -> Unit,
    onSetNotificationShuffleButton: (Boolean) -> Unit,
    onSetNotificationRepeatButton: (Boolean) -> Unit,
    onBack: () -> Unit,
    scanSummary: LibraryScanSummary? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var showOnlinePrivacyDialog by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SettingsHeader(onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.xxl),
            ) {
                SettingsGroup(
                    title = stringResource(R.string.settings_section_appearance),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    SettingsField(
                        label = stringResource(R.string.settings_section_preview),
                    ) {
                        PreviewCard()
                    }
                    SettingsField(
                        label = stringResource(R.string.settings_section_mode),
                    ) {
                        SettingsSegmentedControl(
                            options = ThemeMode.entries.map { mode ->
                                mode to stringResource(mode.labelRes())
                            },
                            selected = settings.mode,
                            onSelect = onModeSelected,
                        )
                        Text(
                            text = stringResource(settings.mode.descriptionRes()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SettingsField(
                        label = stringResource(R.string.settings_section_gradient),
                    ) {
                        SettingsSegmentedControl(
                            options = GradientIntensity.entries.map { intensity ->
                                intensity to stringResource(intensity.labelRes())
                            },
                            selected = settings.gradientIntensity,
                            onSelect = onIntensitySelected,
                        )
                        Text(
                            text = stringResource(
                                settings.gradientIntensity.descriptionRes(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                SettingsGroup(
                    title = stringResource(R.string.settings_section_theme),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    val themeOptions = AppTheme.entries.filter { theme ->
                        theme != AppTheme.MATERIAL_YOU ||
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        themeOptions.chunked(THEME_GRID_COLUMNS).forEach { rowThemes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                rowThemes.forEach { theme ->
                                    ThemeSwatchBox(
                                        label = stringResource(theme.labelRes()),
                                        swatchBrush = themeSwatchBrush(
                                            theme = theme,
                                            intensity = settings.gradientIntensity,
                                        ),
                                        selected = settings.theme == theme,
                                        onClick = { onThemeSelected(theme) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(THEME_GRID_COLUMNS - rowThemes.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                SettingsGroup(
                    title = stringResource(R.string.settings_section_playback),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    SettingsNavRow(
                        iconRes = R.drawable.ic_sa_equalizer,
                        title = stringResource(R.string.audio_effects_title),
                        description = stringResource(R.string.audio_effects_desc),
                        onClick = onOpenAudioEffects,
                    )
                }
                SettingsGroup(
                    title = stringResource(R.string.settings_section_notification),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    SettingsField(
                        label = stringResource(R.string.notification_style_label),
                    ) {
                        SettingsSegmentedControl(
                            options = NotificationStyle.entries.map { style ->
                                style to stringResource(style.labelRes())
                            },
                            selected = notificationSettings.style,
                            onSelect = onNotificationStyleSelected,
                        )
                        Text(
                            text = stringResource(
                                notificationSettings.style.descriptionRes(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    ) {
                        SwitchOptionRow(
                            label = stringResource(R.string.notification_dynamic_color),
                            description = stringResource(R.string.notification_dynamic_color_desc),
                            checked = notificationSettings.dynamicColor,
                            onCheckedChange = onSetNotificationDynamicColor,
                        )
                        SwitchOptionRow(
                            label = stringResource(R.string.notification_lock_screen),
                            description = stringResource(R.string.notification_lock_screen_desc),
                            checked = notificationSettings.showOnLockScreen,
                            onCheckedChange = onSetNotificationLockScreen,
                        )
                    }
                    SettingsField(
                        label = stringResource(R.string.notification_buttons_label),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                        ) {
                            SwitchOptionRow(
                                label = stringResource(R.string.notification_button_shuffle),
                                description = stringResource(
                                    R.string.notification_button_shuffle_desc,
                                ),
                                checked = notificationSettings.showShuffleButton,
                                onCheckedChange = onSetNotificationShuffleButton,
                            )
                            SwitchOptionRow(
                                label = stringResource(R.string.notification_button_repeat),
                                description = stringResource(
                                    R.string.notification_button_repeat_desc,
                                ),
                                checked = notificationSettings.showRepeatButton,
                                onCheckedChange = onSetNotificationRepeatButton,
                            )
                        }
                    }
                }
                SettingsGroup(
                    title = stringResource(R.string.settings_section_lyrics),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    SwitchOptionRow(
                        label = stringResource(R.string.lyrics_online_title),
                        description = stringResource(R.string.lyrics_online_desc),
                        checked = lyricsSettings.onlineEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !lyricsSettings.privacyAcknowledged) {
                                showOnlinePrivacyDialog = true
                            } else {
                                onSetOnlineEnabled(enabled)
                            }
                        },
                    )
                    if (lyricsSettings.onlineEnabled) {
                        SwitchOptionRow(
                            label = stringResource(R.string.lyrics_online_wifi_only),
                            description = stringResource(R.string.lyrics_online_wifi_only_desc),
                            checked = lyricsSettings.wifiOnly,
                            onCheckedChange = onSetWifiOnly,
                        )
                        SettingsField(
                            label = stringResource(R.string.lyrics_online_mode_label),
                        ) {
                            SettingsSegmentedControl(
                                options = listOf(
                                    false to stringResource(R.string.lyrics_online_mode_manual),
                                    true to stringResource(R.string.lyrics_online_mode_auto),
                                ),
                                selected = lyricsSettings.autoSearch,
                                onSelect = onSetAutoSearch,
                            )
                            Text(
                                text = stringResource(
                                    if (lyricsSettings.autoSearch) {
                                        R.string.lyrics_online_mode_auto_desc
                                    } else {
                                        R.string.lyrics_online_mode_manual_desc
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                SettingsGroup(
                    title = stringResource(R.string.settings_section_library_scan),
                    modifier = Modifier.padding(top = Spacing.xl),
                ) {
                    LibraryScanSummaryContent(scanSummary = scanSummary)
                }
            }
        }
    }
    if (showOnlinePrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showOnlinePrivacyDialog = false },
            title = { Text(stringResource(R.string.lyrics_online_privacy_title)) },
            text = { Text(stringResource(R.string.lyrics_online_privacy_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOnlinePrivacyDialog = false
                        onAcknowledgeOnlinePrivacy()
                        onSetOnlineEnabled(true)
                    },
                ) {
                    Text(stringResource(R.string.lyrics_online_privacy_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOnlinePrivacyDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun LibraryScanSummaryContent(
    scanSummary: LibraryScanSummary?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (scanSummary == null) {
            Text(
                text = stringResource(R.string.library_scan_summary_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Text(
            text = stringResource(
                R.string.library_scan_summary_counts,
                scanSummary.mediaStoreRead,
                scanSummary.saved,
                scanSummary.skipped,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(
                R.string.library_scan_summary_changes,
                scanSummary.added,
                scanSummary.updated,
                scanSummary.removed,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (BuildConfig.DEBUG && scanSummary.skippedFiles.isNotEmpty()) {
            Text(
                text = stringResource(R.string.library_scan_summary_skipped_debug),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            scanSummary.skippedFiles.take(DEBUG_SKIPPED_LIMIT).forEach { skipped ->
                val reasonLabel = stringResource(skipped.reason.labelRes())
                val detail = skipped.detail
                    ?.takeIf { it.isNotBlank() }
                    ?.let { " ($it)" }
                    .orEmpty()
                Text(
                    text = "$reasonLabel — ${skipped.displayName}$detail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@StringRes
private fun LibraryScanSkipReason.labelRes(): Int = when (this) {
    LibraryScanSkipReason.EMPTY_NAME -> R.string.scan_skip_reason_empty_name
    LibraryScanSkipReason.HIDDEN_FILE -> R.string.scan_skip_reason_hidden_file
    LibraryScanSkipReason.IGNORED_FOLDER -> R.string.scan_skip_reason_ignored_folder
    LibraryScanSkipReason.UNSUPPORTED_FORMAT -> R.string.scan_skip_reason_unsupported_format
    LibraryScanSkipReason.TOO_SHORT -> R.string.scan_skip_reason_too_short
    LibraryScanSkipReason.DUPLICATE -> R.string.scan_skip_reason_duplicate
    LibraryScanSkipReason.READ_ERROR -> R.string.scan_skip_reason_read_error
    LibraryScanSkipReason.UNKNOWN -> R.string.scan_skip_reason_unknown
}

private const val DEBUG_SKIPPED_LIMIT = 20

@Composable
private fun SettingsHeader(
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
                painter = painterResource(R.drawable.ic_sa_back),
                contentDescription = stringResource(R.string.action_back),
                modifier = Modifier.size(Sizes.iconMedium),
            )
        }
        Spacer(modifier = Modifier.width(Spacing.xs))
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(horizontal = Spacing.xs)
                .semantics { heading() },
        )
        Spacer(modifier = Modifier.height(Spacing.md))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = Sizes.cardBorderWidth,
                color = MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                content = content,
            )
        }
    }
}

@Composable
private fun SettingsField(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@Composable
private fun PreviewCard(modifier: Modifier = Modifier) {
    val gradient = LocalGradientColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(gradient.heroStart, gradient.heroEnd),
                ),
            )
            .padding(Spacing.lg),
    ) {
        Text(
            text = stringResource(R.string.now_playing),
            style = MaterialTheme.typography.labelMedium,
            color = gradient.onHero,
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.settings_preview_track),
            style = MaterialTheme.typography.titleMedium,
            color = gradient.onHero,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(Spacing.xxs))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.bodySmall,
            color = gradient.onHero,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(Spacing.md))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Sizes.miniProgressHeight)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(gradient.onHero),
        )
    }
}

@Composable
private fun <T> SettingsSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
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
        options.forEach { (option, label) ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    )
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelect(option) },
                        role = Role.RadioButton,
                    )
                    .defaultMinSize(minHeight = Spacing.touchTarget)
                    .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ThemeSwatchBox(
    label: String,
    swatchBrush: Brush,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Sizes.themeSwatch)
                .clip(MaterialTheme.shapes.medium)
                .background(swatchBrush)
                .border(
                    width = if (selected) {
                        Sizes.selectedBorderWidth
                    } else {
                        Sizes.cardBorderWidth
                    },
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = MaterialTheme.shapes.medium,
                ),
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsNavRow(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val enabled = onClick != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = { onClick?.invoke() },
            )
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(modifier = Modifier.width(Spacing.md))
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
        Spacer(modifier = Modifier.width(Spacing.sm))
        Icon(
            painter = painterResource(R.drawable.ic_sa_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SwitchOptionRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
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
        )
    }
}

@Composable
private fun themeSwatchBrush(theme: AppTheme, intensity: GradientIntensity): Brush {
    if (theme == AppTheme.MATERIAL_YOU) {
        return Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.tertiary,
            ),
        )
    }
    val colors = ThemePalettes.gradient(theme, intensity)
    return Brush.linearGradient(
        colors = listOf(Color(colors.brandStart), Color(colors.brandEnd)),
    )
}

@StringRes
private fun AppTheme.labelRes(): Int = when (this) {
    AppTheme.BRAND_WAVE -> R.string.theme_brand_wave
    AppTheme.SUNRISE_PEACH -> R.string.theme_sunrise_peach
    AppTheme.OCEAN_BREEZE -> R.string.theme_ocean_breeze
    AppTheme.MINT_FRESH -> R.string.theme_mint_fresh
    AppTheme.LAVENDER_DREAM -> R.string.theme_lavender_dream
    AppTheme.SUNSET_GLOW -> R.string.theme_sunset_glow
    AppTheme.BERRY_POP -> R.string.theme_berry_pop
    AppTheme.SKY_CANDY -> R.string.theme_sky_candy
    AppTheme.AURORA_NIGHT -> R.string.theme_aurora_night
    AppTheme.MATERIAL_YOU -> R.string.theme_material_you
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.mode_system
    ThemeMode.LIGHT -> R.string.mode_light
    ThemeMode.DARK -> R.string.mode_dark
    ThemeMode.AMOLED -> R.string.mode_amoled
}

@StringRes
private fun ThemeMode.descriptionRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.mode_system_desc
    ThemeMode.LIGHT -> R.string.mode_light_desc
    ThemeMode.DARK -> R.string.mode_dark_desc
    ThemeMode.AMOLED -> R.string.mode_amoled_desc
}

@StringRes
private fun GradientIntensity.labelRes(): Int = when (this) {
    GradientIntensity.SUBTLE -> R.string.gradient_subtle
    GradientIntensity.FULL -> R.string.gradient_full
}

@StringRes
private fun GradientIntensity.descriptionRes(): Int = when (this) {
    GradientIntensity.SUBTLE -> R.string.gradient_subtle_desc
    GradientIntensity.FULL -> R.string.gradient_full_desc
}

@StringRes
private fun NotificationStyle.labelRes(): Int = when (this) {
    NotificationStyle.STANDARD -> R.string.notification_style_standard
    NotificationStyle.RICH -> R.string.notification_style_rich
}

@StringRes
private fun NotificationStyle.descriptionRes(): Int = when (this) {
    NotificationStyle.STANDARD -> R.string.notification_style_standard_desc
    NotificationStyle.RICH -> R.string.notification_style_rich_desc
}

@Preview(name = "Settings Light", showBackground = true)
@Preview(name = "Settings Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Settings Font 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun SettingsScreenPreview() {
    SaPlayerTheme {
        SettingsScreen(
            settings = AppSettings(
                theme = AppTheme.BRAND_WAVE,
                mode = ThemeMode.SYSTEM,
                gradientIntensity = GradientIntensity.SUBTLE,
            ),
            lyricsSettings = LyricsSettings(),
            onThemeSelected = {},
            onModeSelected = {},
            onIntensitySelected = {},
            onSetOnlineEnabled = {},
            onSetWifiOnly = {},
            onSetAutoSearch = {},
            onAcknowledgeOnlinePrivacy = {},
            notificationSettings = NotificationSettings(),
            onNotificationStyleSelected = {},
            onSetNotificationDynamicColor = {},
            onSetNotificationLockScreen = {},
            onSetNotificationShuffleButton = {},
            onSetNotificationRepeatButton = {},
            onBack = {},
            onOpenAudioEffects = {},
        )
    }
}
