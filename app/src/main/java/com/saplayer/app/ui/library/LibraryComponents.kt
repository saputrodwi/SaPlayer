package com.saplayer.app.ui.library

import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.domain.model.AlbumSummary
import com.saplayer.app.domain.model.ArtistSummary
import com.saplayer.app.domain.model.FolderNode
import com.saplayer.app.domain.model.GenreSummary
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSortField
import com.saplayer.app.domain.model.toArtworkRef
import com.saplayer.app.player.formatDuration
import com.saplayer.app.ui.artwork.AlbumArtwork
import com.saplayer.app.ui.artwork.AlbumPlaceholder
import com.saplayer.app.ui.artwork.MusicNotePlaceholder
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

@Composable
fun LibraryHeader(
    totalSongCount: Int,
    isScanning: Boolean,
    onScanClick: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scanningLabel = stringResource(R.string.library_scanning)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Spacing.lg,
                end = Spacing.xs,
                top = Spacing.lg,
                bottom = Spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = if (isScanning) {
                    scanningLabel
                } else {
                    pluralStringResource(
                        R.plurals.song_count,
                        totalSongCount,
                        totalSongCount,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onScanClick,
            enabled = !isScanning,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            if (isScanning) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(Sizes.iconMedium)
                        .semantics { contentDescription = scanningLabel },
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = Sizes.progressStroke,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_sa_refresh),
                    contentDescription = stringResource(R.string.action_scan_library),
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sa_settings),
                contentDescription = stringResource(R.string.action_open_settings),
                modifier = Modifier.size(Sizes.iconMedium),
            )
        }
    }
}

@Composable
fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clearLabel = stringResource(R.string.action_clear_search)
    val trailing: (@Composable () -> Unit)? = if (query.isNotEmpty()) {
        {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(
                    painter = painterResource(R.drawable.ic_sa_close),
                    contentDescription = clearLabel,
                    modifier = Modifier.size(Sizes.iconMedium),
                )
            }
        }
    } else {
        null
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = {
            Text(text = stringResource(R.string.search_placeholder))
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_sa_search),
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconMedium),
            )
        },
        trailingIcon = trailing,
        shape = MaterialTheme.shapes.extraLarge,
    )
}

@Composable
fun PermissionBanner(
    onAllowAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(
                start = Spacing.lg,
                end = Spacing.xs,
                top = Spacing.xs,
                bottom = Spacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.library_permission_body),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAllowAccess) {
                Text(text = stringResource(R.string.permission_grant))
            }
        }
    }
}

@Composable
fun LibraryEmptyState(
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    onRequestPermission: () -> Unit,
    onScan: () -> Unit,
    onAddFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scanningLabel = stringResource(R.string.library_scanning)
    val primaryLabel = if (hasAudioPermission) {
        stringResource(R.string.action_scan_library)
    } else {
        stringResource(R.string.permission_grant)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_brand_logo),
            contentDescription = null,
            modifier = Modifier.size(Sizes.brandMarkSmall),
        )
        Spacer(modifier = Modifier.height(Spacing.lg))
        if (isScanning) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(Sizes.iconMedium)
                    .semantics { contentDescription = scanningLabel },
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = Sizes.progressStroke,
            )
            Spacer(modifier = Modifier.height(Spacing.md))
        }
        Text(
            text = if (isScanning) scanningLabel else stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (!isScanning) {
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.library_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.lg))
        Button(
            onClick = if (hasAudioPermission) onScan else onRequestPermission,
            enabled = !isScanning,
        ) {
            Text(
                text = primaryLabel,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Spacer(modifier = Modifier.height(Spacing.xs))
        AddFolderButton(onClick = onAddFolder)
    }
}

@Composable
fun EmptyLibraryMessage(modifier: Modifier = Modifier) {
    LibraryMessage(
        title = stringResource(R.string.library_empty_title),
        body = stringResource(R.string.library_empty_body),
        modifier = modifier,
    )
}

@Composable
fun SearchEmptyMessage(
    query: String,
    modifier: Modifier = Modifier,
) {
    LibraryMessage(
        title = stringResource(R.string.library_no_results, query),
        body = null,
        modifier = modifier,
    )
}

@Composable
fun NoFavoritesMessage(modifier: Modifier = Modifier) {
    LibraryMessage(
        title = stringResource(R.string.library_no_favorites),
        body = null,
        modifier = modifier,
    )
}

@Composable
fun SongSortBar(
    sort: SongSortField,
    descending: Boolean,
    filter: LibraryFilter,
    onSortChange: (SongSortField) -> Unit,
    onDirectionChange: (Boolean) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val sortLabel = stringResource(sort.shortLabelRes())
    val directionLabel = stringResource(
        if (descending) R.string.sort_descending else R.string.sort_ascending,
    )
    val sortDescription = stringResource(R.string.sort_by_state, sortLabel, directionLabel)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryFilter.entries.forEach { option ->
            FilterChip(
                selected = filter == option,
                onClick = { onFilterChange(option) },
                label = {
                    Text(
                        text = stringResource(option.labelRes()),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }
        Box {
            AssistChip(
                onClick = { sortMenuExpanded = true },
                label = {
                    Text(
                        text = sortLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_sa_sort),
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                },
                trailingIcon = {
                    Icon(
                        painter = painterResource(
                            if (descending) {
                                R.drawable.ic_sa_arrow_down
                            } else {
                                R.drawable.ic_sa_arrow_up
                            },
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                },
                modifier = Modifier.semantics { contentDescription = sortDescription },
            )
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
            ) {
                SongSortField.entries.forEach { field ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(field.labelRes()),
                                color = if (field == sort) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        },
                        leadingIcon = if (field == sort) {
                            {
                                Icon(
                                    painter = painterResource(R.drawable.ic_sa_check),
                                    contentDescription = null,
                                    modifier = Modifier.size(Sizes.iconMedium),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSortChange(field)
                        },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.sort_ascending),
                            color = if (!descending) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_sa_arrow_up),
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.iconMedium),
                            tint = if (!descending) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    onClick = {
                        sortMenuExpanded = false
                        onDirectionChange(false)
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.sort_descending),
                            color = if (descending) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_sa_arrow_down),
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.iconMedium),
                            tint = if (descending) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    onClick = {
                        sortMenuExpanded = false
                        onDirectionChange(true)
                    },
                )
            }
        }
    }
}

@StringRes
private fun SongSortField.shortLabelRes(): Int = when (this) {
    SongSortField.TITLE -> R.string.sort_title
    SongSortField.ARTIST -> R.string.sort_artist
    SongSortField.ALBUM -> R.string.sort_album
    SongSortField.DATE_ADDED -> R.string.sort_date_short
    SongSortField.DURATION -> R.string.sort_duration
    SongSortField.PLAY_COUNT -> R.string.sort_play_count_short
}

@StringRes
private fun SongSortField.labelRes(): Int = when (this) {
    SongSortField.TITLE -> R.string.sort_title
    SongSortField.ARTIST -> R.string.sort_artist
    SongSortField.ALBUM -> R.string.sort_album
    SongSortField.DATE_ADDED -> R.string.sort_date_added
    SongSortField.DURATION -> R.string.sort_duration
    SongSortField.PLAY_COUNT -> R.string.sort_play_count
}

@StringRes
private fun LibraryFilter.labelRes(): Int = when (this) {
    LibraryFilter.ALL -> R.string.filter_all
    LibraryFilter.FAVORITES -> R.string.filter_favorites
}

@Composable
private fun LibraryMessage(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun AddFolderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_sa_add),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
        )
        Spacer(modifier = Modifier.width(Spacing.xs))
        Text(
            text = stringResource(R.string.add_folder),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleFavorite: (() -> Unit)? = null,
    showDuration: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val unknownArtist = stringResource(R.string.unknown_artist)
    val secondary = song.artist?.takeIf { it.isNotBlank() }
        ?: song.album?.takeIf { it.isNotBlank() }
        ?: unknownArtist
    val subtitle = if (showDuration) {
        stringResource(
            R.string.song_subtitle_with_duration,
            secondary,
            formatDuration(song.durationMs),
        )
    } else {
        secondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtwork(
            ref = song.toArtworkRef(),
            modifier = Modifier.size(Sizes.artworkList),
            placeholder = { MusicNotePlaceholder(glyphSize = Sizes.iconSmall) },
            shape = MaterialTheme.shapes.small,
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggleFavorite != null) {
            IconToggleButton(
                checked = song.isFavorite,
                onCheckedChange = { onToggleFavorite() },
                modifier = Modifier.size(Spacing.touchTarget),
            ) {
                Icon(
                    painter = painterResource(
                        if (song.isFavorite) {
                            R.drawable.ic_sa_favorite_filled
                        } else {
                            R.drawable.ic_sa_favorite
                        },
                    ),
                    contentDescription = stringResource(
                        if (song.isFavorite) {
                            R.string.action_unfavorite
                        } else {
                            R.string.action_favorite
                        },
                    ),
                    modifier = Modifier.size(Sizes.iconMedium),
                    tint = if (song.isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        trailing?.invoke()
    }
}

data class SongAction(
    val label: String,
    @DrawableRes val iconRes: Int? = null,
    val onClick: () -> Unit,
)

@Composable
fun SongOverflowMenu(
    actions: List<SongAction>,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(Spacing.touchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sa_more_vert),
                contentDescription = stringResource(R.string.action_more_options),
                modifier = Modifier.size(Sizes.iconMedium),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            actions.forEach { action ->
                val iconRes = action.iconRes
                DropdownMenuItem(
                    text = { Text(text = action.label) },
                    leadingIcon = if (iconRes != null) {
                        {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(Sizes.iconMedium),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        action.onClick()
                    },
                )
            }
        }
    }
}

@Composable
fun AlbumRow(
    album: AlbumSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artworkSize: Dp = Sizes.artworkList,
) {
    val title = album.title.ifBlank { stringResource(R.string.unknown_album) }
    val artist = album.artist?.takeIf { it.isNotBlank() }
    val countText = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtwork(
            ref = album.artworkRef,
            modifier = Modifier.size(artworkSize),
            placeholder = { AlbumPlaceholder(glyphSize = Sizes.iconSmall) },
            shape = MaterialTheme.shapes.small,
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist != null) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(
            text = countText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ArtistRow(
    artist: ArtistSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = artist.name.ifBlank { stringResource(R.string.unknown_artist) }
    val countText = pluralStringResource(R.plurals.song_count, artist.songCount, artist.songCount)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(
            text = countText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun GenreRow(
    genre: GenreSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = genre.name.ifBlank { stringResource(R.string.unknown_genre) }
    val countText = pluralStringResource(R.plurals.song_count, genre.songCount, genre.songCount)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(
            text = countText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FolderRow(
    folder: FolderNode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = folder.name.ifBlank { stringResource(R.string.root_folder) }
    val countText = pluralStringResource(
        R.plurals.song_count,
        folder.totalSongCount,
        folder.totalSongCount,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(folder.depth.coerceAtMost(MAX_FOLDER_DEPTH)) {
            Spacer(modifier = Modifier.width(Spacing.lg))
        }
        Icon(
            painter = painterResource(R.drawable.ic_sa_folder),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(
            text = countText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun DetailHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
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
            )
        }
        trailing?.invoke()
    }
}

private const val MAX_FOLDER_DEPTH = 6
