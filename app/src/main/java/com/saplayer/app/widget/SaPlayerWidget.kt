package com.saplayer.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.saplayer.app.MainActivity
import com.saplayer.app.R
import com.saplayer.app.domain.NotificationThemeRules
import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.ThemeMode
import com.saplayer.app.data.artwork.AlbumArtworkLoader
import com.saplayer.app.ui.theme.SchemeArgb
import com.saplayer.app.ui.theme.Spacing
import com.saplayer.app.ui.theme.ThemePalettes
import com.saplayer.app.ui.theme.WidgetSizes
import com.saplayer.app.ui.theme.WidgetTextSizes
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * SaPlayer home-screen widget (M6, FR-10.1–FR-10.4). A single responsive [GlanceAppWidget]
 * renders the compact (4x1), medium (4x2), and large (4x4) layouts from the same state; the
 * three receivers below only differ in their provider info (size and label).
 */
class SaPlayerWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, MEDIUM_SIZE, LARGE_SIZE),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = getAppWidgetState<Preferences>(
            context,
            PreferencesGlanceStateDefinition,
            id,
        )
        val artworkPath = state[WidgetStateKeys.ARTWORK_PATH]
        if (!artworkPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                WidgetArtworkCache.getOrDecode(artworkPath)
            }
        }
        provideContent {
            val preferences = currentState<Preferences>()
            SaPlayerWidgetContent(preferences)
        }
    }

    companion object {
        val COMPACT_SIZE = DpSize(WidgetSizes.minWidth, WidgetSizes.compactHeight)
        val MEDIUM_SIZE = DpSize(WidgetSizes.minWidth, WidgetSizes.mediumHeight)
        val LARGE_SIZE = DpSize(WidgetSizes.minWidth, WidgetSizes.largeHeight)
    }
}

class SaPlayerWidgetSmallReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SaPlayerWidget()
}

class SaPlayerWidgetMediumReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SaPlayerWidget()
}

class SaPlayerWidgetLargeReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SaPlayerWidget()
}

private enum class WidgetLayout { COMPACT, MEDIUM, LARGE }

private class WidgetColors(scheme: SchemeArgb) {
    val background = ColorProvider(Color(scheme.background))
    val onBackground = ColorProvider(Color(scheme.onBackground))
    val onSurfaceVariant = ColorProvider(Color(scheme.onSurfaceVariant))
    val primary = ColorProvider(Color(scheme.primary))
    val surfaceVariant = ColorProvider(Color(scheme.surfaceVariant))
}

private data class WidgetTheme(
    val colors: WidgetColors,
    val gradientStart: Long,
    val gradientEnd: Long,
    val neutralColor: Long,
)

private fun layoutFor(size: DpSize): WidgetLayout = when {
    size.height <= WidgetSizes.compactMaxHeight -> WidgetLayout.COMPACT
    size.height <= WidgetSizes.mediumMaxHeight -> WidgetLayout.MEDIUM
    else -> WidgetLayout.LARGE
}

private fun resolveWidgetTheme(context: Context, snapshot: WidgetSnapshot): WidgetTheme {
    val theme = NotificationThemeRules.resolvableTheme(AppTheme.fromKey(snapshot.themeKey))
    val mode = ThemeMode.entries.firstOrNull { it.name == snapshot.modeName } ?: ThemeMode.SYSTEM
    val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val paletteMode = NotificationThemeRules.paletteMode(mode, isNight)
    val scheme = ThemePalettes.scheme(theme, paletteMode)
    val gradient = NotificationThemeRules.coverGradient(theme)
    return WidgetTheme(
        colors = WidgetColors(scheme),
        gradientStart = gradient.first,
        gradientEnd = gradient.second,
        neutralColor = scheme.surfaceVariant,
    )
}

@Composable
private fun SaPlayerWidgetContent(preferences: Preferences) {
    val context = LocalContext.current
    val snapshot = preferences.toWidgetSnapshot()
    val theme = resolveWidgetTheme(context, snapshot)
    when (layoutFor(LocalSize.current)) {
        WidgetLayout.COMPACT -> CompactWidget(snapshot, theme)
        WidgetLayout.MEDIUM -> MediumWidget(snapshot, theme)
        WidgetLayout.LARGE -> LargeWidget(snapshot, theme)
    }
}

@Composable
private fun CompactWidget(snapshot: WidgetSnapshot, theme: WidgetTheme) {
    val context = LocalContext.current
    val colors = theme.colors
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = Spacing.xs)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetCover(size = WidgetSizes.coverCompact, snapshot = snapshot, theme = theme)
        Spacer(modifier = GlanceModifier.width(Spacing.xs))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = if (snapshot.hasTrack) {
                    snapshot.title.ifBlank { context.getString(R.string.widget_empty_title) }
                } else {
                    context.getString(R.string.widget_empty_title)
                },
                maxLines = 1,
                style = TextStyle(
                    color = colors.onBackground,
                    fontSize = WidgetTextSizes.compactTitle,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Text(
                text = if (snapshot.hasTrack) {
                    snapshot.artist.ifBlank { context.getString(R.string.widget_unknown_artist) }
                } else {
                    context.getString(R.string.widget_open_app)
                },
                maxLines = 1,
                style = TextStyle(
                    color = colors.onSurfaceVariant,
                    fontSize = WidgetTextSizes.compactSubtitle,
                ),
            )
        }
        if (snapshot.hasTrack) {
            WidgetIcon(
                iconRes = R.drawable.ic_sa_skip_previous,
                action = actionRunCallback<WidgetPreviousAction>(),
                contentDescription = context.getString(R.string.action_previous),
                tint = colors.onBackground,
                size = Spacing.touchTarget,
                iconPadding = Spacing.md,
            )
            WidgetIcon(
                iconRes = if (snapshot.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                action = actionRunCallback<WidgetPlayPauseAction>(),
                contentDescription = context.getString(
                    if (snapshot.isPlaying) R.string.action_pause else R.string.action_play,
                ),
                tint = colors.primary,
                size = Spacing.touchTarget,
                iconPadding = Spacing.md,
            )
            WidgetIcon(
                iconRes = R.drawable.ic_sa_skip_next,
                action = actionRunCallback<WidgetNextAction>(),
                contentDescription = context.getString(R.string.action_next),
                tint = colors.onBackground,
                size = Spacing.touchTarget,
                iconPadding = Spacing.md,
            )
        }
    }
}

@Composable
private fun MediumWidget(snapshot: WidgetSnapshot, theme: WidgetTheme) {
    val context = LocalContext.current
    val colors = theme.colors
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetCover(size = WidgetSizes.coverMedium, snapshot = snapshot, theme = theme)
            Spacer(modifier = GlanceModifier.width(Spacing.sm))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = if (snapshot.hasTrack) {
                        snapshot.title.ifBlank { context.getString(R.string.widget_empty_title) }
                    } else {
                        context.getString(R.string.widget_empty_title)
                    },
                    maxLines = 1,
                    style = TextStyle(
                        color = colors.onBackground,
                        fontSize = WidgetTextSizes.mediumTitle,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Text(
                    text = if (snapshot.hasTrack) {
                        snapshot.artist.ifBlank { context.getString(R.string.widget_unknown_artist) }
                    } else {
                        context.getString(R.string.widget_empty_body)
                    },
                    maxLines = 1,
                    style = TextStyle(
                        color = colors.onSurfaceVariant,
                        fontSize = WidgetTextSizes.mediumSubtitle,
                    ),
                )
            }
        }
        if (snapshot.hasTrack) {
            Spacer(modifier = GlanceModifier.height(Spacing.xs))
            WidgetProgress(
                snapshot = snapshot,
                colors = colors,
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = Spacing.xs),
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            WidgetControls(
                snapshot = snapshot,
                colors = colors,
                iconSize = Spacing.touchTarget,
            )
        } else {
            Spacer(modifier = GlanceModifier.height(Spacing.sm))
            Text(
                text = context.getString(R.string.widget_open_app),
                modifier = GlanceModifier.padding(horizontal = Spacing.xs),
                maxLines = 1,
                style = TextStyle(
                    color = colors.primary,
                    fontSize = WidgetTextSizes.mediumAction,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
private fun LargeWidget(snapshot: WidgetSnapshot, theme: WidgetTheme) {
    val context = LocalContext.current
    val colors = theme.colors
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WidgetCover(size = WidgetSizes.coverLarge, snapshot = snapshot, theme = theme)
            Spacer(modifier = GlanceModifier.width(Spacing.md))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = if (snapshot.hasTrack) {
                        snapshot.title.ifBlank { context.getString(R.string.widget_empty_title) }
                    } else {
                        context.getString(R.string.widget_empty_title)
                    },
                    maxLines = 2,
                    style = TextStyle(
                        color = colors.onBackground,
                        fontSize = WidgetTextSizes.largeTitle,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Spacer(modifier = GlanceModifier.height(Spacing.xxs))
                Text(
                    text = if (snapshot.hasTrack) {
                        snapshot.artist.ifBlank { context.getString(R.string.widget_unknown_artist) }
                    } else {
                        context.getString(R.string.widget_empty_body)
                    },
                    maxLines = 1,
                    style = TextStyle(
                        color = colors.onSurfaceVariant,
                        fontSize = WidgetTextSizes.largeSubtitle,
                    ),
                )
                if (snapshot.hasTrack && snapshot.album.isNotBlank()) {
                    Spacer(modifier = GlanceModifier.height(Spacing.xxs))
                    Text(
                        text = snapshot.album,
                        maxLines = 1,
                        style = TextStyle(
                            color = colors.onSurfaceVariant,
                            fontSize = WidgetTextSizes.largeAlbum,
                        ),
                    )
                }
            }
        }
        if (snapshot.hasTrack) {
            Spacer(modifier = GlanceModifier.defaultWeight())
            WidgetProgress(
                snapshot = snapshot,
                colors = colors,
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = Spacing.sm),
            )
            Spacer(modifier = GlanceModifier.height(Spacing.sm))
            WidgetControls(
                snapshot = snapshot,
                colors = colors,
                iconSize = Spacing.touchTarget,
            )
        } else {
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = context.getString(R.string.widget_open_app),
                modifier = GlanceModifier.padding(horizontal = Spacing.sm),
                maxLines = 1,
                style = TextStyle(
                    color = colors.primary,
                    fontSize = WidgetTextSizes.largeAction,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
private fun WidgetControls(snapshot: WidgetSnapshot, colors: WidgetColors, iconSize: Dp) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetIcon(
            iconRes = R.drawable.ic_sa_shuffle,
            action = actionRunCallback<WidgetShuffleAction>(),
            contentDescription = context.getString(R.string.action_shuffle),
            tint = if (snapshot.shuffleEnabled) colors.primary else colors.onSurfaceVariant,
            size = iconSize,
            iconPadding = iconSize * 0.25f,
        )
        WidgetIcon(
            iconRes = R.drawable.ic_sa_skip_previous,
            action = actionRunCallback<WidgetPreviousAction>(),
            contentDescription = context.getString(R.string.action_previous),
            tint = colors.onBackground,
            size = iconSize,
            iconPadding = iconSize * 0.25f,
        )
        WidgetIcon(
            iconRes = if (snapshot.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            action = actionRunCallback<WidgetPlayPauseAction>(),
            contentDescription = context.getString(
                if (snapshot.isPlaying) R.string.action_pause else R.string.action_play,
            ),
            tint = colors.primary,
            size = iconSize,
            iconPadding = iconSize * 0.25f,
        )
        WidgetIcon(
            iconRes = R.drawable.ic_sa_skip_next,
            action = actionRunCallback<WidgetNextAction>(),
            contentDescription = context.getString(R.string.action_next),
            tint = colors.onBackground,
            size = iconSize,
            iconPadding = iconSize * 0.25f,
        )
        WidgetIcon(
            iconRes = if (snapshot.repeatOrdinal == 2) {
                R.drawable.ic_sa_repeat_one
            } else {
                R.drawable.ic_sa_repeat
            },
            action = actionRunCallback<WidgetRepeatAction>(),
            contentDescription = context.getString(R.string.action_repeat),
            tint = if (snapshot.repeatOrdinal == 0) colors.onSurfaceVariant else colors.primary,
            size = iconSize,
            iconPadding = iconSize * 0.25f,
        )
    }
}

@Composable
private fun WidgetProgress(
    snapshot: WidgetSnapshot,
    colors: WidgetColors,
    modifier: GlanceModifier,
) {
    val progress = if (snapshot.durationMs > 0L) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    LinearProgressIndicator(
        progress = progress,
        modifier = modifier.height(WidgetSizes.progressHeight),
        color = colors.primary,
        backgroundColor = colors.surfaceVariant,
    )
}

@Composable
private fun WidgetCover(size: Dp, snapshot: WidgetSnapshot, theme: WidgetTheme) {
    val context = LocalContext.current
    val path = snapshot.artworkPath
    val artwork = if (path.isNotBlank()) {
        WidgetArtworkCache.getOrDecode(path)
    } else {
        null
    }
    val cover = artwork ?: if (snapshot.artworkLoading) {
        WidgetTileCache.neutralTile(theme.neutralColor)
    } else {
        WidgetTileCache.gradientTile(
            context = context.applicationContext,
            startColor = theme.gradientStart,
            endColor = theme.gradientEnd,
        )
    }
    Image(
        provider = ImageProvider(cover),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun WidgetIcon(
    @DrawableRes iconRes: Int,
    action: Action,
    contentDescription: String,
    tint: ColorProvider,
    size: Dp,
    iconPadding: Dp,
) {
    Image(
        provider = ImageProvider(iconRes),
        contentDescription = contentDescription,
        modifier = GlanceModifier
            .size(size)
            .padding(iconPadding)
            .clickable(action),
        colorFilter = ColorFilter.tint(tint),
    )
}

/**
 * One-entry cache of the rounded cover bitmap. Composition runs on Glance's background worker
 * thread, and [provideGlance] pre-warms the cache off the main thread at session start.
 */
internal object WidgetArtworkCache {
    private var cachedPath: String? = null
    private var cachedBitmap: Bitmap? = null

    @Synchronized
    fun getOrDecode(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        if (path == cachedPath) return cachedBitmap
        val decoded = AlbumArtworkLoader.decodeCachedArtwork(path)
        val rounded = decoded?.let { roundedCover(it) }
        cachedPath = path
        cachedBitmap = rounded
        return rounded
    }

    private fun roundedCover(source: Bitmap): Bitmap {
        val side = min(source.width, source.height)
        if (side <= 0) return source
        val square = if (source.width == side && source.height == side) {
            source
        } else {
            Bitmap.createBitmap(
                source,
                (source.width - side) / 2,
                (source.height - side) / 2,
                side,
                side,
            )
        }
        val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val radius = side * 0.16f
        canvas.drawRoundRect(
            RectF(0f, 0f, side.toFloat(), side.toFloat()),
            radius,
            radius,
            paint,
        )
        return output
    }
}

/** Cached rounded neutral/gradient cover tiles used while loading or when a track has no artwork. */
private object WidgetTileCache {
    private val tiles = LruCache<String, Bitmap>(8)

    @Synchronized
    fun neutralTile(color: Long): Bitmap {
        val key = "neutral:$color"
        tiles.get(key)?.let { return it }
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = color.toInt()
        val radius = size * 0.16f
        canvas.drawRoundRect(
            RectF(0f, 0f, size.toFloat(), size.toFloat()),
            radius,
            radius,
            paint,
        )
        tiles.put(key, bitmap)
        return bitmap
    }

    @Synchronized
    fun gradientTile(context: Context, startColor: Long, endColor: Long): Bitmap {
        val key = "$startColor:$endColor"
        tiles.get(key)?.let { return it }
        val appContext = context.applicationContext
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f,
            0f,
            size.toFloat(),
            size.toFloat(),
            startColor.toInt(),
            endColor.toInt(),
            Shader.TileMode.CLAMP,
        )
        val radius = size * 0.16f
        canvas.drawRoundRect(
            RectF(0f, 0f, size.toFloat(), size.toFloat()),
            radius,
            radius,
            paint,
        )
        val glyph = ContextCompat.getDrawable(appContext, R.drawable.ic_sa_song)
        if (glyph != null) {
            val glyphSize = (size * 0.4f).toInt()
            val left = (size - glyphSize) / 2
            glyph.setBounds(left, left, left + glyphSize, left + glyphSize)
            glyph.setTint(0xFFFFFFFF.toInt())
            glyph.draw(canvas)
        }
        tiles.put(key, bitmap)
        return bitmap
    }
}
