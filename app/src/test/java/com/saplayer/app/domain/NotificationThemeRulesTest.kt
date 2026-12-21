package com.saplayer.app.domain

import com.saplayer.app.domain.model.AppTheme
import com.saplayer.app.domain.model.GradientIntensity
import com.saplayer.app.domain.model.NotificationStyle
import com.saplayer.app.domain.model.ThemeMode
import com.saplayer.app.ui.theme.PaletteMode
import com.saplayer.app.ui.theme.ThemePalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationThemeRulesTest {

    @Test
    fun accentColorFollowsActiveThemeAndPalette() {
        val expected = ThemePalettes.scheme(AppTheme.OCEAN_BREEZE, PaletteMode.LIGHT).primary
        assertEquals(
            expected,
            NotificationThemeRules.accentColor(AppTheme.OCEAN_BREEZE, ThemeMode.LIGHT, isNight = true),
        )
        val darkExpected = ThemePalettes.scheme(AppTheme.OCEAN_BREEZE, PaletteMode.DARK).primary
        assertEquals(
            darkExpected,
            NotificationThemeRules.accentColor(AppTheme.OCEAN_BREEZE, ThemeMode.SYSTEM, isNight = true),
        )
    }

    @Test
    fun materialYouFallsBackToBrandWave() {
        assertEquals(
            ThemePalettes.scheme(AppTheme.BRAND_WAVE, PaletteMode.LIGHT).primary,
            NotificationThemeRules.accentColor(AppTheme.MATERIAL_YOU, ThemeMode.LIGHT, isNight = false),
        )
    }

    @Test
    fun richBackgroundKeepsWhiteTextAtWcagAaForEveryThemeAndAccent() {
        for (theme in AppTheme.entries) {
            for (isNight in listOf(false, true)) {
                val accent = NotificationThemeRules.accentColor(theme, ThemeMode.SYSTEM, isNight)
                val background = NotificationThemeRules.richBackground(accent)
                assertTrue(
                    "contrast too low for $theme (night=$isNight)",
                    ThemePalettes.contrastRatio(
                        NotificationThemeRules.RICH_ON_BACKGROUND,
                        background,
                    ) >= 4.5,
                )
            }
        }
        for (accent in listOf(0xFFFFFFFFL, 0xFF000000L, 0xFFFF0000L, 0xFF00FF00L, 0xFF0000FFL)) {
            val background = NotificationThemeRules.richBackground(accent)
            assertTrue(
                "contrast too low for accent $accent",
                ThemePalettes.contrastRatio(
                    NotificationThemeRules.RICH_ON_BACKGROUND,
                    background,
                ) >= 4.5,
            )
        }
        val neutral = NotificationThemeRules.richBackground(0xFFFF0000L, dynamicColor = false)
        assertEquals(NotificationThemeRules.RICH_BACKGROUND_NEUTRAL, neutral)
        assertTrue(
            ThemePalettes.contrastRatio(
                NotificationThemeRules.RICH_ON_BACKGROUND,
                neutral,
            ) >= 4.5,
        )
    }

    @Test
    fun coverGradientMatchesFullBrandGradient() {
        val gradient = ThemePalettes.gradient(AppTheme.BERRY_POP, GradientIntensity.FULL)
        assertEquals(
            gradient.brandStart to gradient.brandEnd,
            NotificationThemeRules.coverGradient(AppTheme.BERRY_POP),
        )
    }

    @Test
    fun dominantAccentPicksVividCoverColorAndFallsBackSafely() {
        val redPixels = IntArray(64) { 0xFFD32F2FL.toInt() }
        val red = NotificationThemeRules.dominantAccent(redPixels, 0xFF0D63FFL)
        val redChannel = (red ushr 16) and 0xFF
        val greenChannel = (red ushr 8) and 0xFF
        val blueChannel = red and 0xFF
        assertTrue("expected red-dominant accent", redChannel > greenChannel && redChannel > blueChannel)
        assertTrue(
            ThemePalettes.contrastRatio(
                NotificationThemeRules.RICH_ON_BACKGROUND,
                NotificationThemeRules.richBackground(red),
            ) >= 4.5,
        )

        val grayPixels = IntArray(64) { 0xFF808080.toInt() }
        assertEquals(
            0xFF0D63FFL,
            NotificationThemeRules.dominantAccent(grayPixels, 0xFF0D63FFL),
        )
        assertEquals(
            0xFF0D63FFL,
            NotificationThemeRules.dominantAccent(IntArray(0), 0xFF0D63FFL),
        )
    }

    @Test
    fun notificationStyleRoundTripsThroughStorageKey() {
        for (style in NotificationStyle.entries) {
            assertEquals(style, NotificationStyle.fromKey(style.storageKey))
        }
        assertEquals(NotificationStyle.STANDARD, NotificationStyle.fromKey("unknown"))
        assertEquals(NotificationStyle.STANDARD, NotificationStyle.fromKey(null))
    }

    @Test
    fun expandedButtonsRespectStyleAndUserChoices() {
        assertEquals(
            listOf(
                NotificationButton.PREVIOUS,
                NotificationButton.PLAY_PAUSE,
                NotificationButton.NEXT,
            ),
            NotificationPolicy.expandedButtons(
                NotificationStyle.STANDARD,
                showShuffle = true,
                showRepeat = true,
            ),
        )
        assertEquals(
            listOf(
                NotificationButton.SHUFFLE,
                NotificationButton.PREVIOUS,
                NotificationButton.PLAY_PAUSE,
                NotificationButton.NEXT,
                NotificationButton.REPEAT,
            ),
            NotificationPolicy.expandedButtons(
                NotificationStyle.RICH,
                showShuffle = true,
                showRepeat = true,
            ),
        )
        assertEquals(
            listOf(
                NotificationButton.PREVIOUS,
                NotificationButton.PLAY_PAUSE,
                NotificationButton.NEXT,
                NotificationButton.REPEAT,
            ),
            NotificationPolicy.expandedButtons(
                NotificationStyle.RICH,
                showShuffle = false,
                showRepeat = true,
            ),
        )
        val compact = NotificationPolicy.compactButtons(
            NotificationPolicy.expandedButtons(
                NotificationStyle.RICH,
                showShuffle = true,
                showRepeat = true,
            ),
        )
        assertEquals(
            listOf(
                NotificationButton.PREVIOUS,
                NotificationButton.PLAY_PAUSE,
                NotificationButton.NEXT,
            ),
            compact,
        )
        assertTrue(
            NotificationPolicy.expandedButtons(NotificationStyle.RICH, true, true).size <= 5,
        )
    }

    @Test
    fun equalizerAnimationPausesOutsideRichPlayingOrInBatterySaver() {
        assertTrue(
            NotificationPolicy.shouldAnimateEqualizer(
                NotificationStyle.RICH,
                isPlaying = true,
                powerSaveMode = false,
            ),
        )
        assertFalse(
            NotificationPolicy.shouldAnimateEqualizer(
                NotificationStyle.RICH,
                isPlaying = false,
                powerSaveMode = false,
            ),
        )
        assertFalse(
            NotificationPolicy.shouldAnimateEqualizer(
                NotificationStyle.RICH,
                isPlaying = true,
                powerSaveMode = true,
            ),
        )
        assertFalse(
            NotificationPolicy.shouldAnimateEqualizer(
                NotificationStyle.STANDARD,
                isPlaying = true,
                powerSaveMode = false,
            ),
        )
    }
}
