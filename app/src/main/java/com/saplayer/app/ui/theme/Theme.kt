package com.saplayer.app.ui.theme

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.ThemeMode

/** Semantic colors that Material 3 does not provide. Read via LocalExtraColors.current. */
@Immutable
data class ExtraColors(
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
)

/**
 * Theme gradient tokens. [brandStart] to [brandEnd] is decorative only and must not carry
 * normal-size text. Use [heroStart] to [heroEnd] with [onHero] when text sits on top;
 * those endpoints are contrast-clamped in ThemePalettes for every theme and intensity.
 */
@Immutable
data class GradientColors(
    val brandStart: Color,
    val brandEnd: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
)

private val LightExtra = ExtraColors(LightSuccess, LightOnSuccess, LightWarning, LightOnWarning)
private val DarkExtra = ExtraColors(DarkSuccess, DarkOnSuccess, DarkWarning, DarkOnWarning)

private val BrandGradientColors = GradientColors(
    brandStart = BrandBlue,
    brandEnd = BrandTeal,
    heroStart = HeroGradientStart,
    heroEnd = HeroGradientEnd,
    onHero = HeroOnGradient,
)

val LocalExtraColors = staticCompositionLocalOf { LightExtra }
val LocalGradientColors = staticCompositionLocalOf { BrandGradientColors }

@Composable
fun SaPlayerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    theme: AppTheme = AppTheme.BRAND_WAVE,
    gradientIntensity: GradientIntensity = GradientIntensity.SUBTLE,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val paletteMode = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) PaletteMode.DARK else PaletteMode.LIGHT
        ThemeMode.LIGHT -> PaletteMode.LIGHT
        ThemeMode.DARK -> PaletteMode.DARK
        ThemeMode.AMOLED -> PaletteMode.AMOLED
    }
    val isDark = paletteMode != PaletteMode.LIGHT
    val context = LocalContext.current
    val dynamicColors = if (theme == AppTheme.MATERIAL_YOU) {
        remember(context, isDark) { dynamicSchemeOrNull(context, isDark) }
    } else {
        null
    }
    val colorScheme = if (dynamicColors != null) {
        dynamicColors
    } else {
        remember(theme, paletteMode) {
            val colors = ThemePalettes.scheme(theme, paletteMode)
            if (paletteMode == PaletteMode.LIGHT) {
                colors.toLightScheme()
            } else {
                colors.toDarkScheme()
            }
        }
    }
    val gradientArgb = remember(theme, gradientIntensity) {
        ThemePalettes.gradient(theme, gradientIntensity)
    }
    val gradientColors = remember(gradientArgb) {
        GradientColors(
            brandStart = Color(gradientArgb.brandStart),
            brandEnd = Color(gradientArgb.brandEnd),
            heroStart = Color(gradientArgb.heroStart),
            heroEnd = Color(gradientArgb.heroEnd),
            onHero = Color(gradientArgb.onHero),
        )
    }
    val extraColors = if (isDark) DarkExtra else LightExtra
    CompositionLocalProvider(
        LocalExtraColors provides extraColors,
        LocalGradientColors provides gradientColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

private fun dynamicSchemeOrNull(context: Context, dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return buildDynamicScheme(context, dark)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun buildDynamicScheme(context: Context, dark: Boolean): ColorScheme {
    val base = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    // Keep every theme mono-accent: secondary/tertiary surfaces follow the dynamic primary
    // family instead of introducing an unrelated green/teal container tier.
    return base.copy(
        secondary = base.primary,
        onSecondary = base.onPrimary,
        secondaryContainer = base.primaryContainer,
        onSecondaryContainer = base.onPrimaryContainer,
        tertiary = base.primary,
        onTertiary = base.onPrimary,
        tertiaryContainer = base.primaryContainer,
        onTertiaryContainer = base.onPrimaryContainer,
    )
}

private fun SchemeArgb.toLightScheme(): ColorScheme = lightColorScheme(
    primary = Color(primary),
    onPrimary = Color(onPrimary),
    primaryContainer = Color(primaryContainer),
    onPrimaryContainer = Color(onPrimaryContainer),
    inversePrimary = Color(inversePrimary),
    secondary = Color(secondary),
    onSecondary = Color(onSecondary),
    secondaryContainer = Color(secondaryContainer),
    onSecondaryContainer = Color(onSecondaryContainer),
    tertiary = Color(tertiary),
    onTertiary = Color(onTertiary),
    tertiaryContainer = Color(tertiaryContainer),
    onTertiaryContainer = Color(onTertiaryContainer),
    background = Color(background),
    onBackground = Color(onBackground),
    surface = Color(surface),
    onSurface = Color(onSurface),
    surfaceVariant = Color(surfaceVariant),
    onSurfaceVariant = Color(onSurfaceVariant),
    surfaceTint = Color(primary),
    inverseSurface = Color(inverseSurface),
    inverseOnSurface = Color(inverseOnSurface),
    error = Color(error),
    onError = Color(onError),
    errorContainer = Color(errorContainer),
    onErrorContainer = Color(onErrorContainer),
    outline = Color(outline),
    outlineVariant = Color(outlineVariant),
    scrim = Color(scrim),
    surfaceBright = Color(surfaceBright),
    surfaceDim = Color(surfaceDim),
    surfaceContainerLowest = Color(surfaceContainerLowest),
    surfaceContainerLow = Color(surfaceContainerLow),
    surfaceContainer = Color(surfaceContainer),
    surfaceContainerHigh = Color(surfaceContainerHigh),
    surfaceContainerHighest = Color(surfaceContainerHighest),
)

private fun SchemeArgb.toDarkScheme(): ColorScheme = darkColorScheme(
    primary = Color(primary),
    onPrimary = Color(onPrimary),
    primaryContainer = Color(primaryContainer),
    onPrimaryContainer = Color(onPrimaryContainer),
    inversePrimary = Color(inversePrimary),
    secondary = Color(secondary),
    onSecondary = Color(onSecondary),
    secondaryContainer = Color(secondaryContainer),
    onSecondaryContainer = Color(onSecondaryContainer),
    tertiary = Color(tertiary),
    onTertiary = Color(onTertiary),
    tertiaryContainer = Color(tertiaryContainer),
    onTertiaryContainer = Color(onTertiaryContainer),
    background = Color(background),
    onBackground = Color(onBackground),
    surface = Color(surface),
    onSurface = Color(onSurface),
    surfaceVariant = Color(surfaceVariant),
    onSurfaceVariant = Color(onSurfaceVariant),
    surfaceTint = Color(primary),
    inverseSurface = Color(inverseSurface),
    inverseOnSurface = Color(inverseOnSurface),
    error = Color(error),
    onError = Color(onError),
    errorContainer = Color(errorContainer),
    onErrorContainer = Color(onErrorContainer),
    outline = Color(outline),
    outlineVariant = Color(outlineVariant),
    scrim = Color(scrim),
    surfaceBright = Color(surfaceBright),
    surfaceDim = Color(surfaceDim),
    surfaceContainerLowest = Color(surfaceContainerLowest),
    surfaceContainerLow = Color(surfaceContainerLow),
    surfaceContainer = Color(surfaceContainer),
    surfaceContainerHigh = Color(surfaceContainerHigh),
    surfaceContainerHighest = Color(surfaceContainerHighest),
)
