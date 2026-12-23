package com.saplayer.app.ui.artwork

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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

@Composable
fun rememberAlbumArtwork(ref: ArtworkRef?): ImageBitmap? {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    val loader = androidx.compose.runtime.remember(context, inspection) {
        if (inspection) {
            null
        } else {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                AlbumArtworkEntryPoint::class.java,
            ).albumArtworkLoader()
        }
    }
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = ref,
        key2 = loader,
    ) {
        value = null
        if (ref != null && loader != null) {
            value = loader.load(ref)?.asImageBitmap()
        }
    }
    return bitmap
}

/**
 * Square album cover tile clipped to [shape]. Covers are center-cropped edge-to-edge so no
 * background shows around the artwork; the theme-gradient [placeholder] is only drawn when
 * there is no bitmap (including previews).
 */
@Composable
fun AlbumArtwork(
    ref: ArtworkRef?,
    modifier: Modifier = Modifier,
    placeholder: @Composable () -> Unit,
    shape: Shape = MaterialTheme.shapes.small,
    contentDescription: String? = null,
) {
    val bitmap = rememberAlbumArtwork(ref)
    val gradient = LocalGradientColors.current
    val backgroundModifier = if (bitmap != null) {
        Modifier
    } else {
        Modifier.background(
            brush = Brush.linearGradient(
                colors = listOf(gradient.brandStart, gradient.brandEnd),
            ),
        )
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .then(backgroundModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            placeholder()
        }
    }
}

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
