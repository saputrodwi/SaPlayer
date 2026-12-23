package com.saplayer.app.ui.artwork

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.saplayer.app.R
import com.saplayer.app.data.artwork.AlbumArtworkLoader
import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.ui.theme.LocalGradientColors
import com.saplayer.app.ui.theme.Sizes
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AlbumArtworkEntryPoint {
    fun albumArtworkLoader(): AlbumArtworkLoader
}

/** Resolved visual state for a square cover tile. */
sealed interface AlbumArtworkState {
    data object Loading : AlbumArtworkState
    data object Missing : AlbumArtworkState
    data class Ready(val bitmap: ImageBitmap) : AlbumArtworkState
}

@Composable
fun rememberAlbumArtworkState(ref: ArtworkRef?): AlbumArtworkState {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    val loader = remember(context, inspection) {
        if (inspection) {
            null
        } else {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                AlbumArtworkEntryPoint::class.java,
            ).albumArtworkLoader()
        }
    }
    var state by remember(ref, loader) {
        mutableStateOf<AlbumArtworkState>(
            if (ref == null || loader == null) {
                AlbumArtworkState.Missing
            } else {
                AlbumArtworkState.Loading
            },
        )
    }
    LaunchedEffect(ref, loader) {
        if (ref == null || loader == null) {
            state = AlbumArtworkState.Missing
            return@LaunchedEffect
        }
        state = AlbumArtworkState.Loading
        val bitmap = loader.load(ref)
        state = if (bitmap != null) {
            AlbumArtworkState.Ready(bitmap.asImageBitmap())
        } else {
            AlbumArtworkState.Missing
        }
    }
    return state
}

@Composable
fun rememberAlbumArtwork(ref: ArtworkRef?): ImageBitmap? =
    (rememberAlbumArtworkState(ref) as? AlbumArtworkState.Ready)?.bitmap

/**
 * Square album cover tile clipped to [shape]. Covers are center-cropped edge-to-edge so no
 * background shows around the artwork. While a cover is loading the tile holds a neutral
 * background and crossfades to the bitmap; the theme-gradient [placeholder] is shown only
 * when the track truly has no artwork (or in previews).
 */
@Composable
fun AlbumArtwork(
    ref: ArtworkRef?,
    modifier: Modifier = Modifier,
    placeholder: @Composable () -> Unit,
    shape: Shape = MaterialTheme.shapes.small,
    contentDescription: String? = null,
) {
    val state = rememberAlbumArtworkState(ref)
    val gradient = LocalGradientColors.current
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = state,
            animationSpec = tween(durationMillis = ARTWORK_CROSSFADE_MS),
            label = "albumArtwork",
            modifier = Modifier.fillMaxSize(),
        ) { current ->
            when (current) {
                AlbumArtworkState.Loading -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                AlbumArtworkState.Missing -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(gradient.brandStart, gradient.brandEnd),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    placeholder()
                }
                is AlbumArtworkState.Ready -> Image(
                    bitmap = current.bitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private const val ARTWORK_CROSSFADE_MS = 180

@Composable
fun MusicNotePlaceholder(glyphSize: Dp = Sizes.iconMedium) {
    ArtworkPlaceholder(painterRes = R.drawable.ic_music_note, glyphSize = glyphSize)
}

@Composable
fun AlbumPlaceholder(glyphSize: Dp = Sizes.iconMedium) {
    ArtworkPlaceholder(painterRes = R.drawable.ic_album, glyphSize = glyphSize)
}

@Composable
fun ArtistPlaceholder(glyphSize: Dp = Sizes.iconMedium) {
    Icon(
        imageVector = Icons.Filled.Person,
        contentDescription = null,
        modifier = Modifier.size(glyphSize),
        tint = LocalGradientColors.current.onHero,
    )
}

@Composable
private fun ArtworkPlaceholder(painterRes: Int, glyphSize: Dp) {
    Icon(
        painter = painterResource(painterRes),
        contentDescription = null,
        modifier = Modifier.size(glyphSize),
        tint = LocalGradientColors.current.onHero,
    )
}
