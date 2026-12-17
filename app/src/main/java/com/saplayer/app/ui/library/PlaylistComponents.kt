package com.saplayer.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.domain.model.AutoPlaylist
import com.saplayer.app.domain.model.Playlist
import com.saplayer.app.domain.model.Song
import com.saplayer.app.library.LibraryUiState
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

@Composable
fun PlaylistsTab(
    state: LibraryUiState,
    onOpenDetail: (LibraryDetail) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportM3u: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        item(key = "actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                FilledTonalButton(
                    onClick = onNewPlaylist,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.touchTarget),
                    contentPadding = PaddingValues(horizontal = Spacing.sm),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(
                        text = stringResource(R.string.playlist_new),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onImportM3u,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Spacing.touchTarget),
                    contentPadding = PaddingValues(horizontal = Spacing.sm),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_import),
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(
                        text = stringResource(R.string.playlist_import),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        item(key = "auto_header") {
            PlaylistSectionHeader(text = stringResource(R.string.playlists_auto_section))
        }
        items(
            items = AutoPlaylist.entries,
            key = { "auto_${it.name}" },
        ) { type ->
            AutoPlaylistRow(
                type = type,
                count = state.countFor(type),
                onClick = { onOpenDetail(LibraryDetail.Auto(type)) },
            )
        }
        item(key = "mine_header") {
            PlaylistSectionHeader(text = stringResource(R.string.playlists_mine_section))
        }
        if (state.playlists.isEmpty()) {
            item(key = "empty") {
                PlaylistsEmptyMessage()
            }
        } else {
            items(
                items = state.playlists,
                key = { "playlist_${it.id}" },
            ) { playlist ->
                PlaylistRow(
                    playlist = playlist,
                    onClick = { onOpenDetail(LibraryDetail.Playlist(playlist.id)) },
                )
            }
        }
    }
}

private fun LibraryUiState.countFor(type: AutoPlaylist): Int = when (type) {
    AutoPlaylist.FAVORITES -> favoriteSongs.size
    AutoPlaylist.RECENTLY_ADDED -> recentlyAddedSongs.size
    AutoPlaylist.MOST_PLAYED -> mostPlayedSongs.size
    AutoPlaylist.RECENTLY_PLAYED -> recentlyPlayedSongs.size
}

@Composable
private fun PlaylistSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = Spacing.lg, bottom = Spacing.xs),
    )
}

@Composable
private fun PlaylistsEmptyMessage(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.playlist_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.playlist_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AutoPlaylistRow(
    type: AutoPlaylist,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(type.titleRes())
    val countText = pluralStringResource(R.plurals.song_count, count, count)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AutoPlaylistIcon(type = type)
        Spacer(modifier = Modifier.width(Spacing.md))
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
private fun AutoPlaylistIcon(type: AutoPlaylist) {
    when (type) {
        AutoPlaylist.FAVORITES -> Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.primary,
        )

        AutoPlaylist.RECENTLY_ADDED -> Icon(
            painter = painterResource(R.drawable.ic_playlist_add),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AutoPlaylist.MOST_PLAYED -> Icon(
            painter = painterResource(R.drawable.ic_most_played),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AutoPlaylist.RECENTLY_PLAYED -> Icon(
            painter = painterResource(R.drawable.ic_history),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val countText = pluralStringResource(
        R.plurals.song_count,
        playlist.songCount,
        playlist.songCount,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = Spacing.touchTarget)
            .padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_playlist),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconMedium),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Text(
            text = playlist.name,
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
fun PlaylistDetailActions(
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        FilledTonalButton(
            onClick = onPlayAll,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Spacing.touchTarget),
            contentPadding = PaddingValues(horizontal = Spacing.sm),
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconSmall),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(
                text = stringResource(R.string.playlist_play_all),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(
            onClick = onShuffle,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Spacing.touchTarget),
            contentPadding = PaddingValues(horizontal = Spacing.sm),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shuffle),
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconSmall),
            )
            Spacer(modifier = Modifier.width(Spacing.xs))
            Text(
                text = stringResource(R.string.action_shuffle),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PlaylistDetailEmptyState(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(Spacing.lg))
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = Spacing.touchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_playlist_add),
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.iconSmall),
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
fun AddSongsToPlaylistDialog(
    songs: List<Song>,
    onAdd: (List<Song>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val unknownArtist = stringResource(R.string.unknown_artist)
    val toggle: (String) -> Unit = { uri ->
        selected = if (uri in selected) selected - uri else selected + uri
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.playlist_add_songs_title)) },
        text = {
            if (songs.isEmpty()) {
                Text(text = stringResource(R.string.library_empty_title))
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = Sizes.dialogListMaxHeight),
                ) {
                    items(
                        items = songs,
                        key = { it.uri },
                    ) { song ->
                        val checked = song.uri in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { toggle(song.uri) }
                                .defaultMinSize(minHeight = Spacing.touchTarget),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { toggle(song.uri) },
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song.artist?.takeIf { it.isNotBlank() }
                                        ?: unknownArtist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(songs.filter { it.uri in selected })
                },
                enabled = selected.isNotEmpty(),
            ) {
                Text(text = stringResource(R.string.playlist_add_selected, selected.size))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onSelect: (Playlist) -> Unit,
    onNewPlaylist: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.playlist_add_to_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = Sizes.dialogListMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (playlists.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_no_playlists_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                }
                playlists.forEach { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(playlist) }
                            .defaultMinSize(minHeight = Spacing.touchTarget)
                            .padding(vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_playlist),
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.iconMedium),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(Spacing.md))
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                TextButton(
                    onClick = onNewPlaylist,
                    modifier = Modifier.heightIn(min = Spacing.touchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(text = stringResource(R.string.playlist_new))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val cleanName = name.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(text = stringResource(R.string.playlist_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(cleanName) },
                enabled = cleanName.isNotEmpty(),
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DeletePlaylistDialog(
    playlist: Playlist,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.playlist_delete_confirm_title)) },
        text = {
            Text(text = stringResource(R.string.playlist_delete_confirm_body, playlist.name))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.playlist_delete_confirm_action),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

private fun AutoPlaylist.titleRes(): Int = when (this) {
    AutoPlaylist.FAVORITES -> R.string.auto_favorites
    AutoPlaylist.RECENTLY_ADDED -> R.string.auto_recently_added
    AutoPlaylist.MOST_PLAYED -> R.string.auto_most_played
    AutoPlaylist.RECENTLY_PLAYED -> R.string.auto_recently_played
}
