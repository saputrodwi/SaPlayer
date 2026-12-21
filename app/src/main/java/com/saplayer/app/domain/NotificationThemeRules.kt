package com.saplayer.app.domain

import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.ThemeMode
import com.saplayer.app.ui.theme.PaletteMode
import com.saplayer.app.ui.theme.ThemePalettes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure color rules for the media notification and widgets (M6). Kept free of Android types so the
 * accent, dominant cover color, cover gradient, and rich background can be contrast-tested on JVM.
 */
object NotificationThemeRules {

    /** Base tone for the rich notification background; tinted with the active accent. */
    const val RICH_BACKGROUND_BASE: Long = 0xFF121418L

    /** Neutral rich background when dynamic color is disabled. */
    const val RICH_BACKGROUND_NEUTRAL: Long = 0xFF1F2125L

    /** How much of the accent is blended into the rich notification background. */
    const val RICH_BACKGROUND_ACCENT_WEIGHT: Double = 0.38

    /** White text/icon color used on the rich notification background. */
    const val RICH_ON_BACKGROUND: Long = 0xFFFFFFFFL

    fun paletteMode(mode: ThemeMode, isNight: Boolean): PaletteMode = when (mode) {
        ThemeMode.LIGHT -> PaletteMode.LIGHT
        ThemeMode.DARK -> PaletteMode.DARK
        ThemeMode.AMOLED -> PaletteMode.AMOLED
        ThemeMode.SYSTEM -> if (isNight) PaletteMode.DARK else PaletteMode.LIGHT
    }

    /** Resolves the active theme to one that has a palette (Material You falls back to Brand Wave). */
    fun resolvableTheme(theme: AppTheme): AppTheme =
        if (ThemePalettes.hasPalette(theme)) theme else AppTheme.BRAND_WAVE

    /** Primary accent (ARGB) for notification colorization, progress tint, and widget highlights. */
    fun accentColor(theme: AppTheme, mode: ThemeMode, isNight: Boolean): Long =
        ThemePalettes.scheme(resolvableTheme(theme), paletteMode(mode, isNight)).primary

    /** Gradient endpoints for the generated cover tile when a track has no embedded artwork. */
    fun coverGradient(theme: AppTheme): Pair<Long, Long> {
        val gradient = ThemePalettes.gradient(resolvableTheme(theme), GradientIntensity.FULL)
        return gradient.brandStart to gradient.brandEnd
    }

    /**
     * Dark background tinted with the active accent (or neutral when dynamic color is off);
     * white content stays at WCAG AA contrast for any accent.
     */
    fun richBackground(accentColor: Long, dynamicColor: Boolean = true): Long =
        if (dynamicColor) {
            blend(RICH_BACKGROUND_BASE, accentColor, RICH_BACKGROUND_ACCENT_WEIGHT)
        } else {
            RICH_BACKGROUND_NEUTRAL
        }

    /**
     * Picks a vivid, readable accent from sampled ARGB cover pixels, ignoring transparency and
     * near-black/white/grayscale pixels. Returns [fallback] when no usable color is present.
     */
    fun dominantAccent(samplePixels: IntArray, fallback: Long): Long {
        if (samplePixels.isEmpty()) return fallback
        val bucketCount = 4096
        val counts = IntArray(bucketCount)
        val redSums = LongArray(bucketCount)
        val greenSums = LongArray(bucketCount)
        val blueSums = LongArray(bucketCount)
        for (pixel in samplePixels) {
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 128) continue
            val red = (pixel ushr 16) and 0xFF
            val green = (pixel ushr 8) and 0xFF
            val blue = pixel and 0xFF
            val maxChannel = max(red, max(green, blue))
            val minChannel = min(red, min(green, blue))
            if (maxChannel < 40 || minChannel > 235) continue
            val saturation = if (maxChannel == 0) 0.0 else {
                (maxChannel - minChannel).toDouble() / maxChannel
            }
            if (saturation < 0.12) continue
            val bucket = ((red shr 4) shl 8) or ((green shr 4) shl 4) or (blue shr 4)
            counts[bucket]++
            redSums[bucket] += red.toLong()
            greenSums[bucket] += green.toLong()
            blueSums[bucket] += blue.toLong()
        }
        var bestBucket = -1
        var bestScore = 0.0
        for (bucket in 0 until bucketCount) {
            val count = counts[bucket]
            if (count == 0) continue
            val red = (redSums[bucket] / count).toInt()
            val green = (greenSums[bucket] / count).toInt()
            val blue = (blueSums[bucket] / count).toInt()
            val maxChannel = max(red, max(green, blue))
            val minChannel = min(red, min(green, blue))
            val saturation = if (maxChannel == 0) 0.0 else {
                (maxChannel - minChannel).toDouble() / maxChannel
            }
            val score = count * (0.35 + saturation)
            if (score > bestScore) {
                bestScore = score
                bestBucket = bucket
            }
        }
        if (bestBucket < 0) return fallback
        val count = counts[bestBucket]
        val red = (redSums[bestBucket] / count).toInt()
        val green = (greenSums[bestBucket] / count).toInt()
        val blue = (blueSums[bestBucket] / count).toInt()
        return vividAccent(red, green, blue)
    }

    private fun vividAccent(red: Int, green: Int, blue: Int): Long {
        val r = red / 255.0
        val g = green / 255.0
        val b = blue / 255.0
        val maximum = max(r, max(g, b))
        val minimum = min(r, min(g, b))
        val lightness = (maximum + minimum) / 2.0
        val delta = maximum - minimum
        if (delta == 0.0) return 0xFF0D63FFL
        val denominator = 1.0 - abs(2.0 * lightness - 1.0)
        val saturation = if (denominator == 0.0) 0.0 else delta / denominator
        val hue = when (maximum) {
            r -> 60.0 * ((((g - b) / delta) % 6.0 + 6.0) % 6.0)
            g -> 60.0 * (((b - r) / delta) + 2.0)
            else -> 60.0 * (((r - g) / delta) + 4.0)
        }
        val vividSaturation = saturation.coerceIn(0.45, 0.85)
        val vividLightness = lightness.coerceIn(0.42, 0.62)
        return hslToArgb(hue, vividSaturation, vividLightness)
    }

    private fun hslToArgb(hue: Double, saturation: Double, lightness: Double): Long {
        val normalizedHue = ((hue % 360.0) + 360.0) % 360.0
        val safeSaturation = saturation.coerceIn(0.0, 1.0)
        val safeLightness = lightness.coerceIn(0.0, 1.0)
        val chroma = (1.0 - abs(2.0 * safeLightness - 1.0)) * safeSaturation
        val sector = normalizedHue / 60.0
        val second = chroma * (1.0 - abs((sector % 2.0) - 1.0))
        val (red, green, blue) = when {
            sector < 1.0 -> Triple(chroma, second, 0.0)
            sector < 2.0 -> Triple(second, chroma, 0.0)
            sector < 3.0 -> Triple(0.0, chroma, second)
            sector < 4.0 -> Triple(0.0, second, chroma)
            sector < 5.0 -> Triple(second, 0.0, chroma)
            else -> Triple(chroma, 0.0, second)
        }
        val match = safeLightness - chroma / 2.0
        val redChannel = ((red + match) * 255.0 + 0.5).toInt()
        val greenChannel = ((green + match) * 255.0 + 0.5).toInt()
        val blueChannel = ((blue + match) * 255.0 + 0.5).toInt()
        return 0xFF000000L or
            (redChannel.toLong() shl 16) or
            (greenChannel.toLong() shl 8) or
            blueChannel.toLong()
    }

    private fun blend(base: Long, overlay: Long, weight: Double): Long {
        val w = weight.coerceIn(0.0, 1.0)
        val inverse = 1.0 - w
        val alpha = channel(base, 24, inverse, overlay, w)
        val red = channel(base, 16, inverse, overlay, w)
        val green = channel(base, 8, inverse, overlay, w)
        val blue = channel(base, 0, inverse, overlay, w)
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun channel(base: Long, shift: Int, inverse: Double, overlay: Long, weight: Double): Long {
        val baseChannel = ((base ushr shift) and 0xFF).toDouble()
        val overlayChannel = ((overlay ushr shift) and 0xFF).toDouble()
        return (baseChannel * inverse + overlayChannel * weight).toLong().coerceIn(0L, 255L)
    }
}
