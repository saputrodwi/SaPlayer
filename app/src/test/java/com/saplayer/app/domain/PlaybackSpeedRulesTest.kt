package com.saplayer.app.domain

import org.junit.Assert.assertEquals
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
}
