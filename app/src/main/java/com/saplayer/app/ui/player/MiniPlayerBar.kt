package com.saplayer.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.saplayer.app.R
import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.ui.artwork.AlbumArtwork
import com.saplayer.app.ui.artwork.MusicNotePlaceholder
import com.saplayer.app.ui.theme.LocalGradientColors
import com.saplayer.app.ui.theme.Sizes
import com.saplayer.app.ui.theme.Spacing

@Composable
fun MiniPlayerBar(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onOpen: () -> Unit,
    progress: Float = 0f,
    artworkRef: ArtworkRef? = null,
    modifier: Modifier = Modifier,
) {
    val gradient = LocalGradientColors.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Sizes.miniProgressHeight)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (clampedProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(clampedProgress)
                            .fillMaxHeight()
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(gradient.brandStart, gradient.brandEnd),
                                ),
                            ),
                    )
                }
            }
            Row(
                modifier = Modifier.padding(
                    start = Spacing.md,
                    end = Spacing.xs,
                    top = Spacing.xs,
                    bottom = Spacing.xs,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArtwork(
                    ref = artworkRef,
                    modifier = Modifier.size(Sizes.swatch),
                    placeholder = { MusicNotePlaceholder(glyphSize = Sizes.iconMedium) },
                    shape = MaterialTheme.shapes.small,
                )
                Spacer(modifier = Modifier.width(Spacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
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
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(Spacing.touchTarget),
                ) {
                    if (isPlaying) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pause),
                            contentDescription = stringResource(R.string.action_pause),
                            modifier = Modifier.size(Sizes.iconMedium),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.action_play),
                            modifier = Modifier.size(Sizes.iconMedium),
                        )
                    }
                }
            }
        }
    }
}
