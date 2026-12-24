package com.saplayer.app.ui.library

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.saplayer.app.R
import com.saplayer.app.domain.model.AlbumSummary
import com.saplayer.app.domain.model.ArtworkSize
import com.saplayer.app.domain.model.ArtistSummary
import com.saplayer.app.domain.model.LibraryLayout
import com.saplayer.app.ui.artwork.AlbumArtwork
import com.saplayer.app.ui.artwork.AlbumPlaceholder
import com.saplayer.app.ui.artwork.ArtistPlaceholder
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

internal fun ArtworkSize.listArtworkSize(): Dp = when (this) {
    ArtworkSize.SMALL -> Sizes.artworkList
    ArtworkSize.MEDIUM -> Sizes.artworkListMedium
    ArtworkSize.LARGE -> Sizes.artworkListLarge
}

internal fun ArtworkSize.gridMinSize(): Dp = when (this) {
    ArtworkSize.SMALL -> Sizes.artworkGridSmall
    ArtworkSize.MEDIUM -> Sizes.artworkGridMedium
    ArtworkSize.LARGE -> Sizes.artworkGridLarge
}

@Composable
fun LibraryLayoutBar(
    layout: LibraryLayout,
    artworkSize: ArtworkSize,
    onLayoutChange: (LibraryLayout) -> Unit,
    onArtworkSizeChange: (ArtworkSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sizeMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryLayout.entries.forEach { option ->
            FilterChip(
                selected = layout == option,
                onClick = { onLayoutChange(option) },
                label = {
                    Text(
                        text = stringResource(option.labelRes()),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(
                            if (option == LibraryLayout.LIST) {
                                R.drawable.ic_sa_list
                            } else {
                                R.drawable.ic_sa_grid
                            },
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(Sizes.iconSmall),
                    )
                },
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { sizeMenuExpanded = true }) {
                Text(
                    text = stringResource(
                        R.string.library_cover_size_value,
                        stringResource(artworkSize.labelRes()),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DropdownMenu(
                expanded = sizeMenuExpanded,
                onDismissRequest = { sizeMenuExpanded = false },
            ) {
                ArtworkSize.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(option.labelRes()),
                                color = if (option == artworkSize) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        },
                        leadingIcon = if (option == artworkSize) {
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
                            sizeMenuExpanded = false
                            onArtworkSizeChange(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumGridCard(
    album: AlbumSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = album.title.ifBlank { stringResource(R.string.unknown_album) }
    val artist = album.artist?.takeIf { it.isNotBlank() }
    val countText = pluralStringResource(R.plurals.song_count, album.songCount, album.songCount)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(Spacing.xs),
    ) {
        AlbumArtwork(
            ref = album.artworkRef,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            placeholder = { AlbumPlaceholder(glyphSize = Sizes.iconLarge) },
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = artist ?: countText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ArtistGridCard(
    artist: ArtistSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = artist.name.ifBlank { stringResource(R.string.unknown_artist) }
    val countText = pluralStringResource(R.plurals.song_count, artist.songCount, artist.songCount)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AlbumArtwork(
            ref = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            placeholder = { ArtistPlaceholder(glyphSize = Sizes.iconLarge) },
            shape = CircleShape,
        )
        Spacer(modifier = Modifier.height(Spacing.sm))
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = countText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@StringRes
private fun LibraryLayout.labelRes(): Int = when (this) {
    LibraryLayout.LIST -> R.string.library_layout_list
    LibraryLayout.GRID -> R.string.library_layout_grid
}

@StringRes
private fun ArtworkSize.labelRes(): Int = when (this) {
    ArtworkSize.SMALL -> R.string.artwork_size_small
    ArtworkSize.MEDIUM -> R.string.artwork_size_medium
    ArtworkSize.LARGE -> R.string.artwork_size_large
}
