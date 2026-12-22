package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSpeedRulesTest {

    @Test
    fun clampsPercentToHalfToDoubleSpeed() {
        assertEquals(50, PlaybackSpeedRules.clampPercent(-10))
        assertEquals(50, PlaybackSpeedRules.clampPercent(50))
        assertEquals(125, PlaybackSpeedRules.clampPercent(125))
        assertEquals(200, PlaybackSpeedRules.clampPercent(200))
        assertEquals(200, PlaybackSpeedRules.clampPercent(999))
    }

    @Test
    fun convertsPercentToFactor() {
        assertEquals(0.5f, PlaybackSpeedRules.factor(50), 0.0001f)
        assertEquals(1f, PlaybackSpeedRules.factor(100), 0.0001f)
        assertEquals(1.75f, PlaybackSpeedRules.factor(175), 0.0001f)
        assertEquals(2f, PlaybackSpeedRules.factor(250), 0.0001f)
    }

    @Test
    fun snapsToFivePercentStepsWithinRange() {
        assertEquals(50, PlaybackSpeedRules.snapPercent(48))
        assertEquals(100, PlaybackSpeedRules.snapPercent(102))
        assertEquals(105, PlaybackSpeedRules.snapPercent(103))
        assertEquals(200, PlaybackSpeedRules.snapPercent(198))
    }

    @Test
    fun clampsPitchToThreeQuartersToOneAndQuarter() {
        assertEquals(75, PlaybackSpeedRules.clampPitchPercent(-10))
        assertEquals(75, PlaybackSpeedRules.clampPitchPercent(75))
        assertEquals(100, PlaybackSpeedRules.clampPitchPercent(100))
        assertEquals(125, PlaybackSpeedRules.clampPitchPercent(125))
        assertEquals(125, PlaybackSpeedRules.clampPitchPercent(999))
    }

    @Test
    fun convertsPitchPercentToPitchFactor() {
        assertEquals(0.75f, PlaybackSpeedRules.pitchFactor(75), 0.0001f)
        assertEquals(1f, PlaybackSpeedRules.pitchFactor(100), 0.0001f)
        assertEquals(1.25f, PlaybackSpeedRules.pitchFactor(125), 0.0001f)
        assertEquals(1.25f, PlaybackSpeedRules.pitchFactor(250), 0.0001f)
    }

    @Test
    fun snapsPitchToFivePercentStepsWithinRange() {
        assertEquals(75, PlaybackSpeedRules.snapPitchPercent(73))
        assertEquals(80, PlaybackSpeedRules.snapPitchPercent(78))
        assertEquals(100, PlaybackSpeedRules.snapPitchPercent(102))
        assertEquals(120, PlaybackSpeedRules.snapPitchPercent(122))
        assertEquals(125, PlaybackSpeedRules.snapPitchPercent(123))
    }

    @Test
    fun changingSpeedOnlyDoesNotChangePitch() {
        val original = PlaybackSpeedRules.rate(speedPercent = 100, pitchPercent = 90)
        val faster = PlaybackSpeedRules.rate(speedPercent = 160, pitchPercent = 90)
        assertEquals(1.6f, faster.speedFactor, 0.0001f)
        assertEquals(0.9f, faster.pitchFactor, 0.0001f)
        assertEquals(original.pitchFactor, faster.pitchFactor, 0.0001f)

        val slower = PlaybackSpeedRules.rate(speedPercent = 50, pitchPercent = 90)
        assertEquals(0.5f, slower.speedFactor, 0.0001f)
        assertEquals(original.pitchFactor, slower.pitchFactor, 0.0001f)
    }

    @Test
    fun clampsSpeedAndPitchFactorsIndependently() {
        val high = PlaybackSpeedRules.rate(speedPercent = 999, pitchPercent = 999)
        assertEquals(2f, high.speedFactor, 0.0001f)
        assertEquals(1.25f, high.pitchFactor, 0.0001f)

        val low = PlaybackSpeedRules.rate(speedPercent = -5, pitchPercent = -5)
        assertEquals(0.5f, low.speedFactor, 0.0001f)
        assertEquals(0.75f, low.pitchFactor, 0.0001f)
    }

    @Test
    fun detectsExtremeSpeedAndPitchValues() {
        assertTrue(PlaybackSpeedRules.isExtremeSpeed(50))
        assertTrue(PlaybackSpeedRules.isExtremeSpeed(200))
        assertFalse(PlaybackSpeedRules.isExtremeSpeed(75))
        assertFalse(PlaybackSpeedRules.isExtremeSpeed(150))

        assertTrue(PlaybackSpeedRules.isExtremePitch(75))
        assertTrue(PlaybackSpeedRules.isExtremePitch(125))
        assertFalse(PlaybackSpeedRules.isExtremePitch(80))
        assertFalse(PlaybackSpeedRules.isExtremePitch(120))
    }
}
