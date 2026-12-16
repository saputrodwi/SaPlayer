package com.saplayer.app.ui.theme

import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    private val staticThemes = AppTheme.entries.filter { it != AppTheme.MATERIAL_YOU }

    @Test
    fun everyStaticThemeHasPaletteSeed() {
        assertEquals(9, staticThemes.size)
        staticThemes.forEach { theme ->
            assertTrue("Missing seed for $theme", ThemePalettes.hasPalette(theme))
        }
    }

    @Test
    fun textPairsReachWcagAaInAllModes() {
        staticThemes.forEach { theme ->
            PaletteMode.entries.forEach { mode ->
                val scheme = ThemePalettes.scheme(theme, mode)
                scheme.textPairs().forEach { (foreground, background, label) ->
                    assertContrast(theme, mode, label, foreground, background, MIN_TEXT_CONTRAST)
                }
            }
        }
    }

    @Test
    fun accentsAndOutlineRemainVisibleInAllModes() {
        staticThemes.forEach { theme ->
            PaletteMode.entries.forEach { mode ->
                val scheme = ThemePalettes.scheme(theme, mode)
                listOf(
                    "primary" to scheme.primary,
                    "secondary" to scheme.secondary,
                    "tertiary" to scheme.tertiary,
                ).forEach { (name, color) ->
                    assertContrast(theme, mode, "$name on background", color, scheme.background, MIN_TEXT_CONTRAST)
                    assertContrast(theme, mode, "$name on surface", color, scheme.surface, MIN_TEXT_CONTRAST)
                    assertContrast(
                        theme,
                        mode,
                        "$name on surfaceContainer (player gradient top)",
                        color,
                        scheme.surfaceContainer,
                        MIN_TEXT_CONTRAST,
                    )
                }
                assertContrast(theme, mode, "outline on background", scheme.outline, scheme.background, MIN_GRAPHIC_CONTRAST)
                assertContrast(theme, mode, "outline on surface", scheme.outline, scheme.surface, MIN_GRAPHIC_CONTRAST)
            }
        }
    }

    @Test
    fun heroGradientCarriesWhiteTextForEveryIntensity() {
        staticThemes.forEach { theme ->
            GradientIntensity.entries.forEach { intensity ->
                val gradient = ThemePalettes.gradient(theme, intensity)
                assertContrast(
                    theme,
                    null,
                    "onHero on heroStart ($intensity)",
                    gradient.onHero,
                    gradient.heroStart,
                    MIN_TEXT_CONTRAST,
                )
                assertContrast(
                    theme,
                    null,
                    "onHero on heroEnd ($intensity)",
                    gradient.onHero,
                    gradient.heroEnd,
                    MIN_TEXT_CONTRAST,
                )
            }
        }
    }

    @Test
    fun amoledModeUsesPureBlackSurfaces() {
        staticThemes.forEach { theme ->
            val scheme = ThemePalettes.scheme(theme, PaletteMode.AMOLED)
            assertEquals("$theme background", 0xFF000000L, scheme.background)
            assertEquals("$theme surface", 0xFF000000L, scheme.surface)
            assertEquals("$theme surfaceContainerLowest", 0xFF000000L, scheme.surfaceContainerLowest)
        }
    }

    @Test
    fun materialYouFallsBackToBrandWavePalette() {
        PaletteMode.entries.forEach { mode ->
            assertEquals(
                ThemePalettes.scheme(AppTheme.BRAND_WAVE, mode),
                ThemePalettes.scheme(AppTheme.MATERIAL_YOU, mode),
            )
        }
        assertEquals(
            ThemePalettes.gradient(AppTheme.BRAND_WAVE, GradientIntensity.FULL),
            ThemePalettes.gradient(AppTheme.MATERIAL_YOU, GradientIntensity.FULL),
        )
    }

    private fun SchemeArgb.textPairs(): List<Triple<Long, Long, String>> {
        val pairs = mutableListOf<Triple<Long, Long, String>>()
        fun add(label: String, foreground: Long, background: Long) {
            pairs.add(Triple(foreground, background, label))
        }
        add("onPrimary on primary", onPrimary, primary)
        add("onPrimaryContainer on primaryContainer", onPrimaryContainer, primaryContainer)
        add("onSecondary on secondary", onSecondary, secondary)
        add("onSecondaryContainer on secondaryContainer", onSecondaryContainer, secondaryContainer)
        add("onTertiary on tertiary", onTertiary, tertiary)
        add("onTertiaryContainer on tertiaryContainer", onTertiaryContainer, tertiaryContainer)
        add("onBackground on background", onBackground, background)
        add("onSurface on surface", onSurface, surface)
        add("onSurfaceVariant on surfaceVariant", onSurfaceVariant, surfaceVariant)
        add("onSurfaceVariant on background", onSurfaceVariant, background)
        add("onSurfaceVariant on surface", onSurfaceVariant, surface)
        add("onError on error", onError, error)
        add("onErrorContainer on errorContainer", onErrorContainer, errorContainer)
        add("inverseOnSurface on inverseSurface", inverseOnSurface, inverseSurface)
        listOf(
            "surfaceContainerLowest" to surfaceContainerLowest,
            "surfaceContainerLow" to surfaceContainerLow,
            "surfaceContainer" to surfaceContainer,
            "surfaceContainerHigh" to surfaceContainerHigh,
            "surfaceContainerHighest" to surfaceContainerHighest,
        ).forEach { (surfaceName, surfaceColor) ->
            add("onSurface on $surfaceName", onSurface, surfaceColor)
            add("onSurfaceVariant on $surfaceName", onSurfaceVariant, surfaceColor)
        }
        return pairs
    }

    private fun assertContrast(
        theme: AppTheme,
        mode: PaletteMode?,
        label: String,
        foreground: Long,
        background: Long,
        minimum: Double,
    ) {
        val ratio = ThemePalettes.contrastRatio(foreground, background)
        val modeLabel = mode?.name ?: "GRADIENT"
        val formatted = "%.2f".format(ratio)
        assertTrue(
            "$theme/$modeLabel $label contrast $formatted < $minimum",
            ratio >= minimum,
        )
    }

    private companion object {
        const val MIN_TEXT_CONTRAST = 4.5
        const val MIN_GRAPHIC_CONTRAST = 3.0
    }
}
