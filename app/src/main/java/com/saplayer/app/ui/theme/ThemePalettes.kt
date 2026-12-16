package com.saplayer.app.ui.theme

import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class PaletteMode {
    LIGHT,
    DARK,
    AMOLED,
}

data class PaletteSeed(
    val gradientStart: Long,
    val gradientEnd: Long,
    val primaryHue: Double,
    val primarySat: Double,
    val secondaryHue: Double,
    val secondarySat: Double,
    val tertiaryHue: Double,
    val tertiarySat: Double,
    val neutralHue: Double,
)

/** ARGB color roles for one generated Material 3 scheme. */
data class SchemeArgb(
    val primary: Long,
    val onPrimary: Long,
    val primaryContainer: Long,
    val onPrimaryContainer: Long,
    val inversePrimary: Long,
    val secondary: Long,
    val onSecondary: Long,
    val secondaryContainer: Long,
    val onSecondaryContainer: Long,
    val tertiary: Long,
    val onTertiary: Long,
    val tertiaryContainer: Long,
    val onTertiaryContainer: Long,
    val background: Long,
    val onBackground: Long,
    val surface: Long,
    val onSurface: Long,
    val surfaceVariant: Long,
    val onSurfaceVariant: Long,
    val inverseSurface: Long,
    val inverseOnSurface: Long,
    val error: Long,
    val onError: Long,
    val errorContainer: Long,
    val onErrorContainer: Long,
    val outline: Long,
    val outlineVariant: Long,
    val scrim: Long,
    val surfaceBright: Long,
    val surfaceDim: Long,
    val surfaceContainerLowest: Long,
    val surfaceContainerLow: Long,
    val surfaceContainer: Long,
    val surfaceContainerHigh: Long,
    val surfaceContainerHighest: Long,
)

data class GradientArgb(
    val brandStart: Long,
    val brandEnd: Long,
    val heroStart: Long,
    val heroEnd: Long,
    val onHero: Long,
)

/**
 * Pure-Kotlin palette generator so theme contrast can be unit tested on the JVM.
 * Each seed derives light, dark, and AMOLED schemes from its gradient hues; hero gradient
 * endpoints are darkened until white text reaches WCAG AA.
 */
object ThemePalettes {

    private const val WHITE = 0xFFFFFFFFL
    private const val BLACK = 0xFF000000L

    private const val LIGHT_ERROR = 0xFFBA1A1AL
    private const val LIGHT_ON_ERROR = 0xFFFFFFFFL
    private const val LIGHT_ERROR_CONTAINER = 0xFFFFDAD6L
    private const val LIGHT_ON_ERROR_CONTAINER = 0xFF410002L
    private const val DARK_ERROR = 0xFFFFB4ABL
    private const val DARK_ON_ERROR = 0xFF690005L
    private const val DARK_ERROR_CONTAINER = 0xFF93000AL
    private const val DARK_ON_ERROR_CONTAINER = 0xFFFFDAD6L

    private val seeds: Map<AppTheme, PaletteSeed> = mapOf(
        AppTheme.BRAND_WAVE to PaletteSeed(
            gradientStart = 0xFF0D63FFL,
            gradientEnd = 0xFF00C9A7L,
            primaryHue = 217.0,
            primarySat = 0.72,
            secondaryHue = 173.0,
            secondarySat = 0.58,
            tertiaryHue = 258.0,
            tertiarySat = 0.58,
            neutralHue = 240.0,
        ),
        AppTheme.SUNRISE_PEACH to PaletteSeed(
            gradientStart = 0xFFFF9A8BL,
            gradientEnd = 0xFFFFD3A5L,
            primaryHue = 10.0,
            primarySat = 0.76,
            secondaryHue = 28.0,
            secondarySat = 0.62,
            tertiaryHue = 340.0,
            tertiarySat = 0.50,
            neutralHue = 25.0,
        ),
        AppTheme.OCEAN_BREEZE to PaletteSeed(
            gradientStart = 0xFF4FACFEL,
            gradientEnd = 0xFF00F2FEL,
            primaryHue = 208.0,
            primarySat = 0.72,
            secondaryHue = 184.0,
            secondarySat = 0.60,
            tertiaryHue = 235.0,
            tertiarySat = 0.56,
            neutralHue = 215.0,
        ),
        AppTheme.MINT_FRESH to PaletteSeed(
            gradientStart = 0xFF43E97BL,
            gradientEnd = 0xFF38F9D7L,
            primaryHue = 150.0,
            primarySat = 0.68,
            secondaryHue = 171.0,
            secondarySat = 0.58,
            tertiaryHue = 205.0,
            tertiarySat = 0.56,
            neutralHue = 155.0,
        ),
        AppTheme.LAVENDER_DREAM to PaletteSeed(
            gradientStart = 0xFFA18CD1L,
            gradientEnd = 0xFFFBC2EBL,
            primaryHue = 263.0,
            primarySat = 0.56,
            secondaryHue = 315.0,
            secondarySat = 0.50,
            tertiaryHue = 215.0,
            tertiarySat = 0.55,
            neutralHue = 280.0,
        ),
        AppTheme.SUNSET_GLOW to PaletteSeed(
            gradientStart = 0xFFF6D365L,
            gradientEnd = 0xFFFDA085L,
            primaryHue = 22.0,
            primarySat = 0.78,
            secondaryHue = 40.0,
            secondarySat = 0.66,
            tertiaryHue = 340.0,
            tertiarySat = 0.52,
            neutralHue = 32.0,
        ),
        AppTheme.BERRY_POP to PaletteSeed(
            gradientStart = 0xFFF093FBL,
            gradientEnd = 0xFFF5576CL,
            primaryHue = 325.0,
            primarySat = 0.70,
            secondaryHue = 290.0,
            secondarySat = 0.56,
            tertiaryHue = 268.0,
            tertiarySat = 0.52,
            neutralHue = 335.0,
        ),
        AppTheme.SKY_CANDY to PaletteSeed(
            gradientStart = 0xFF84FAB0L,
            gradientEnd = 0xFF8FD3F4L,
            primaryHue = 198.0,
            primarySat = 0.68,
            secondaryHue = 150.0,
            secondarySat = 0.56,
            tertiaryHue = 230.0,
            tertiarySat = 0.54,
            neutralHue = 195.0,
        ),
        AppTheme.AURORA_NIGHT to PaletteSeed(
            gradientStart = 0xFF667EEAL,
            gradientEnd = 0xFF764BA2L,
            primaryHue = 235.0,
            primarySat = 0.66,
            secondaryHue = 272.0,
            secondarySat = 0.50,
            tertiaryHue = 190.0,
            tertiarySat = 0.56,
            neutralHue = 250.0,
        ),
    )

    fun hasPalette(theme: AppTheme): Boolean = seeds.containsKey(theme)

    fun scheme(theme: AppTheme, mode: PaletteMode): SchemeArgb {
        val seed = seeds[theme] ?: seeds.getValue(AppTheme.BRAND_WAVE)
        return when (mode) {
            PaletteMode.LIGHT -> lightScheme(seed)
            PaletteMode.DARK -> darkScheme(seed, amoled = false)
            PaletteMode.AMOLED -> darkScheme(seed, amoled = true)
        }
    }

    fun gradient(theme: AppTheme, intensity: GradientIntensity): GradientArgb {
        val seed = seeds[theme] ?: seeds.getValue(AppTheme.BRAND_WAVE)
        val full = fullGradient(seed)
        if (intensity == GradientIntensity.FULL) return full
        return full.copy(
            brandEnd = lerpArgb(full.brandStart, full.brandEnd, 0.55),
            heroEnd = lerpArgb(full.heroStart, full.heroEnd, 0.60),
        )
    }

    fun contrastRatio(foreground: Long, background: Long): Double {
        val first = luminance(foreground)
        val second = luminance(background)
        val lighter = max(first, second)
        val darker = min(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun lightScheme(seed: PaletteSeed): SchemeArgb {
        val neutralHue = seed.neutralHue
        val surfaceContainer = neutral(neutralHue, 0.955)
        val primary = lightAccent(seed.primaryHue, seed.primarySat, surfaceContainer)
        val secondary = lightAccent(seed.secondaryHue, seed.secondarySat, surfaceContainer)
        val tertiary = lightAccent(seed.tertiaryHue, seed.tertiarySat, surfaceContainer)
        return SchemeArgb(
            primary = primary.main,
            onPrimary = primary.onMain,
            primaryContainer = primary.container,
            onPrimaryContainer = primary.onContainer,
            inversePrimary = primary.inverse,
            secondary = secondary.main,
            onSecondary = secondary.onMain,
            secondaryContainer = secondary.container,
            onSecondaryContainer = secondary.onContainer,
            tertiary = tertiary.main,
            onTertiary = tertiary.onMain,
            tertiaryContainer = tertiary.container,
            onTertiaryContainer = tertiary.onContainer,
            background = neutral(neutralHue, 0.985),
            onBackground = neutral(neutralHue, 0.12),
            surface = neutral(neutralHue, 0.985),
            onSurface = neutral(neutralHue, 0.12),
            surfaceVariant = neutral(neutralHue, 0.905),
            onSurfaceVariant = neutral(neutralHue, 0.35),
            inverseSurface = neutral(neutralHue, 0.20),
            inverseOnSurface = neutral(neutralHue, 0.94),
            error = LIGHT_ERROR,
            onError = LIGHT_ON_ERROR,
            errorContainer = LIGHT_ERROR_CONTAINER,
            onErrorContainer = LIGHT_ON_ERROR_CONTAINER,
            outline = neutral(neutralHue, 0.50),
            outlineVariant = neutral(neutralHue, 0.80),
            scrim = BLACK,
            surfaceBright = neutral(neutralHue, 0.995),
            surfaceDim = neutral(neutralHue, 0.87),
            surfaceContainerLowest = WHITE,
            surfaceContainerLow = neutral(neutralHue, 0.975),
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = neutral(neutralHue, 0.935),
            surfaceContainerHighest = neutral(neutralHue, 0.915),
        )
    }

    private fun darkScheme(seed: PaletteSeed, amoled: Boolean): SchemeArgb {
        val neutralHue = seed.neutralHue
        val background: Long
        val surface: Long
        val lowest: Long
        val low: Long
        val container: Long
        val high: Long
        val highest: Long
        val bright: Long
        val dim: Long
        if (amoled) {
            background = BLACK
            surface = BLACK
            lowest = BLACK
            low = neutral(neutralHue, 0.05)
            container = neutral(neutralHue, 0.08)
            high = neutral(neutralHue, 0.11)
            highest = neutral(neutralHue, 0.15)
            bright = neutral(neutralHue, 0.16)
            dim = BLACK
        } else {
            background = neutral(neutralHue, 0.07)
            surface = neutral(neutralHue, 0.07)
            lowest = neutral(neutralHue, 0.045)
            low = neutral(neutralHue, 0.09)
            container = neutral(neutralHue, 0.11)
            high = neutral(neutralHue, 0.14)
            highest = neutral(neutralHue, 0.18)
            bright = neutral(neutralHue, 0.20)
            dim = neutral(neutralHue, 0.07)
        }
        val primary = darkAccent(seed.primaryHue, seed.primarySat, highest)
        val secondary = darkAccent(seed.secondaryHue, seed.secondarySat, highest)
        val tertiary = darkAccent(seed.tertiaryHue, seed.tertiarySat, highest)
        val surfaceVariant = if (amoled) {
            neutral(neutralHue, 0.20)
        } else {
            neutral(neutralHue, 0.26)
        }
        val outlineVariant = if (amoled) {
            neutral(neutralHue, 0.24)
        } else {
            neutral(neutralHue, 0.30)
        }
        return SchemeArgb(
            primary = primary.main,
            onPrimary = primary.onMain,
            primaryContainer = primary.container,
            onPrimaryContainer = primary.onContainer,
            inversePrimary = primary.inverse,
            secondary = secondary.main,
            onSecondary = secondary.onMain,
            secondaryContainer = secondary.container,
            onSecondaryContainer = secondary.onContainer,
            tertiary = tertiary.main,
            onTertiary = tertiary.onMain,
            tertiaryContainer = tertiary.container,
            onTertiaryContainer = tertiary.onContainer,
            background = background,
            onBackground = neutral(neutralHue, 0.90),
            surface = surface,
            onSurface = neutral(neutralHue, 0.90),
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = neutral(neutralHue, 0.78),
            inverseSurface = neutral(neutralHue, 0.90),
            inverseOnSurface = neutral(neutralHue, 0.20),
            error = DARK_ERROR,
            onError = DARK_ON_ERROR,
            errorContainer = DARK_ERROR_CONTAINER,
            onErrorContainer = DARK_ON_ERROR_CONTAINER,
            outline = neutral(neutralHue, 0.60),
            outlineVariant = outlineVariant,
            scrim = BLACK,
            surfaceBright = bright,
            surfaceDim = dim,
            surfaceContainerLowest = lowest,
            surfaceContainerLow = low,
            surfaceContainer = container,
            surfaceContainerHigh = high,
            surfaceContainerHighest = highest,
        )
    }

    private data class AccentColors(
        val main: Long,
        val onMain: Long,
        val container: Long,
        val onContainer: Long,
        val inverse: Long,
    )

    private fun lightAccent(hue: Double, saturation: Double, surfaceCheck: Long): AccentColors {
        val main = ensureContrast(hue, saturation, 0.44, surfaceCheck, 5.0, -0.01)
        val container = hslToArgb(hue, saturation * 0.85, 0.90)
        val onContainer = ensureContrast(hue, saturation * 0.9, 0.16, container, 7.0, -0.01)
        val inverse = hslToArgb(hue, saturation, 0.74)
        return AccentColors(main, WHITE, container, onContainer, inverse)
    }

    private fun darkAccent(hue: Double, saturation: Double, surfaceCheck: Long): AccentColors {
        val main = ensureContrast(hue, min(saturation, 0.75), 0.80, surfaceCheck, 4.8, 0.01)
        val onMain = ensureContrast(hue, saturation * 0.9, 0.18, main, 5.0, -0.01)
        val container = hslToArgb(hue, saturation * 0.75, 0.30)
        val onContainer = ensureContrast(hue, saturation * 0.8, 0.90, container, 7.0, 0.01)
        val inverse = ensureContrast(hue, saturation, 0.44, WHITE, 5.0, -0.01)
        return AccentColors(main, onMain, container, onContainer, inverse)
    }

    private fun fullGradient(seed: PaletteSeed): GradientArgb {
        val start = argbToHsl(seed.gradientStart)
        val end = argbToHsl(seed.gradientEnd)
        val heroStart = ensureContrast(
            hue = start.hue,
            saturation = max(start.saturation, 0.55),
            startLightness = 0.40,
            background = WHITE,
            minRatio = 5.0,
            step = -0.01,
        )
        val heroEnd = ensureContrast(
            hue = end.hue,
            saturation = max(end.saturation, 0.55),
            startLightness = 0.38,
            background = WHITE,
            minRatio = 5.0,
            step = -0.01,
        )
        return GradientArgb(
            brandStart = seed.gradientStart,
            brandEnd = seed.gradientEnd,
            heroStart = heroStart,
            heroEnd = heroEnd,
            onHero = WHITE,
        )
    }

    private fun ensureContrast(
        hue: Double,
        saturation: Double,
        startLightness: Double,
        background: Long,
        minRatio: Double,
        step: Double,
    ): Long {
        var lightness = startLightness
        var argb = hslToArgb(hue, saturation, lightness)
        while (contrastRatio(argb, background) < minRatio && lightness >= 0.02 && lightness <= 0.98) {
            lightness += step
            if (lightness < 0.02 || lightness > 0.98) break
            argb = hslToArgb(hue, saturation, lightness)
        }
        return argb
    }

    private fun neutral(hue: Double, lightness: Double): Long {
        val saturation = when {
            lightness >= 0.95 -> 0.85
            lightness >= 0.86 -> 0.28
            lightness >= 0.70 -> 0.18
            lightness >= 0.22 -> 0.14
            else -> 0.24
        }
        return hslToArgb(hue, saturation, lightness)
    }

    private fun lerpArgb(start: Long, end: Long, fraction: Double): Long {
        val startRed = ((start shr 16) and 0xFF).toDouble()
        val startGreen = ((start shr 8) and 0xFF).toDouble()
        val startBlue = (start and 0xFF).toDouble()
        val endRed = ((end shr 16) and 0xFF).toDouble()
        val endGreen = ((end shr 8) and 0xFF).toDouble()
        val endBlue = (end and 0xFF).toDouble()
        val red = (startRed + (endRed - startRed) * fraction + 0.5).toInt()
        val green = (startGreen + (endGreen - startGreen) * fraction + 0.5).toInt()
        val blue = (startBlue + (endBlue - startBlue) * fraction + 0.5).toInt()
        return 0xFF000000L or (red.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong()
    }

    private data class Hsl(val hue: Double, val saturation: Double, val lightness: Double)

    private fun argbToHsl(argb: Long): Hsl {
        val red = ((argb shr 16) and 0xFF).toDouble() / 255.0
        val green = ((argb shr 8) and 0xFF).toDouble() / 255.0
        val blue = (argb and 0xFF).toDouble() / 255.0
        val maximum = maxOf(red, green, blue)
        val minimum = minOf(red, green, blue)
        val lightness = (maximum + minimum) / 2.0
        val delta = maximum - minimum
        if (delta == 0.0) {
            return Hsl(0.0, 0.0, lightness)
        }
        val denominator = 1.0 - abs(2.0 * lightness - 1.0)
        val saturation = if (denominator != 0.0) delta / denominator else 0.0
        val hue = when (maximum) {
            red -> 60.0 * ((((green - blue) / delta) % 6.0 + 6.0) % 6.0)
            green -> 60.0 * (((blue - red) / delta) + 2.0)
            else -> 60.0 * (((red - green) / delta) + 4.0)
        }
        return Hsl(hue, saturation, lightness)
    }

    private fun hslToArgb(hue: Double, saturation: Double, lightness: Double): Long {
        val normalizedHue = ((hue % 360.0) + 360.0) % 360.0
        val safeSaturation = clamp01(saturation)
        val safeLightness = clamp01(lightness)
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

    private fun luminance(argb: Long): Double {
        val red = channelLuminance((argb shr 16) and 0xFF)
        val green = channelLuminance((argb shr 8) and 0xFF)
        val blue = channelLuminance(argb and 0xFF)
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    private fun channelLuminance(channel: Long): Double {
        val value = channel / 255.0
        return if (value <= 0.04045) {
            value / 12.92
        } else {
            Math.pow((value + 0.055) / 1.055, 2.4)
        }
    }

    private fun clamp01(value: Double): Double = max(0.0, min(1.0, value))
}
