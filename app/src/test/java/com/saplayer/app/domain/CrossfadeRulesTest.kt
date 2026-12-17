package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CrossfadeRulesTest {

    @Test
    fun clampsSecondsToZeroTwelve() {
        assertEquals(0, CrossfadeRules.clampSeconds(-4))
        assertEquals(0, CrossfadeRules.clampSeconds(0))
        assertEquals(7, CrossfadeRules.clampSeconds(7))
        assertEquals(12, CrossfadeRules.clampSeconds(12))
        assertEquals(12, CrossfadeRules.clampSeconds(99))
    }

    @Test
    fun fadeDurationIsHalfPerSideAndZeroWhenOff() {
        assertEquals(0L, CrossfadeRules.fadeDurationMs(0))
        assertEquals(500L, CrossfadeRules.fadeDurationMs(1))
        assertEquals(6_000L, CrossfadeRules.fadeDurationMs(12))
        assertEquals(6_000L, CrossfadeRules.fadeDurationMs(50))
    }

    @Test
    fun crossfadeOffAlwaysReturnsUnityGain() {
        assertEquals(1f, CrossfadeRules.trackGain(0, 200_000, 0, fadeInEnabled = true), 0.0001f)
        assertEquals(1f, CrossfadeRules.trackGain(199_000, 200_000, 0, fadeInEnabled = false), 0.0001f)
    }

    @Test
    fun midTrackStaysAtUnityGain() {
        val gain = CrossfadeRules.trackGain(
            positionMs = 100_000,
            durationMs = 200_000,
            crossfadeSeconds = 12,
            fadeInEnabled = true,
        )
        assertEquals(1f, gain, 0.0001f)
    }

    @Test
    fun fadesOutOverLastHalfLength() {
        val fade = CrossfadeRules.fadeDurationMs(12)
        val beforeFade = CrossfadeRules.trackGain(
            positionMs = 200_000 - fade - 100,
            durationMs = 200_000,
            crossfadeSeconds = 12,
            fadeInEnabled = false,
        )
        val atHalf = CrossfadeRules.trackGain(
            positionMs = 200_000 - fade / 2,
            durationMs = 200_000,
            crossfadeSeconds = 12,
            fadeInEnabled = false,
        )
        val atEnd = CrossfadeRules.trackGain(
            positionMs = 200_000,
            durationMs = 200_000,
            crossfadeSeconds = 12,
            fadeInEnabled = false,
        )
        assertEquals(1f, beforeFade, 0.0001f)
        assertEquals(0.5f, atHalf, 0.0001f)
        assertEquals(0f, atEnd, 0.0001f)
    }

    @Test
    fun fadesInOnlyWhenEnabledAtStart() {
        val fade = CrossfadeRules.fadeDurationMs(4)
        val enabled = CrossfadeRules.trackGain(
            positionMs = fade / 2,
            durationMs = 200_000,
            crossfadeSeconds = 4,
            fadeInEnabled = true,
        )
        val disabled = CrossfadeRules.trackGain(
            positionMs = fade / 2,
            durationMs = 200_000,
            crossfadeSeconds = 4,
            fadeInEnabled = false,
        )
        assertEquals(0.5f, enabled, 0.0001f)
        assertEquals(1f, disabled, 0.0001f)
    }

    @Test
    fun shortTracksAreNotAttenuatedAcrossEntireDuration() {
        val gain = CrossfadeRules.trackGain(
            positionMs = 0,
            durationMs = 5_000,
            crossfadeSeconds = 12,
            fadeInEnabled = true,
        )
        assertEquals(1f, gain, 0.0001f)
    }

    @Test
    fun unknownDurationReturnsUnityGain() {
        assertEquals(
            1f,
            CrossfadeRules.trackGain(0, -1, 6, fadeInEnabled = true),
            0.0001f,
        )
    }
}
