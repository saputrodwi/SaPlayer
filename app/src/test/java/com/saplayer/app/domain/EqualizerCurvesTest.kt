package com.saplayer.app.domain

import com.saplayer.app.domain.model.EqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerCurvesTest {

    private val fiveBands = listOf(60, 230, 910, 3600, 14000)

    @Test
    fun everyBuiltInPresetHasFiveAnchorsWithinRange() {
        EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.forEach { preset ->
            val anchors = EqualizerCurves.anchorLevelsMb(preset)
            assertTrue("Missing anchors for $preset", anchors != null)
            val presentAnchors = requireNotNull(anchors)
            assertEquals(5, presentAnchors.size)
            presentAnchors.forEach { level ->
                assertTrue(level in EqualizerCurves.DEFAULT_MIN_MB..EqualizerCurves.DEFAULT_MAX_MB)
            }
        }
        assertEquals(null, EqualizerCurves.anchorLevelsMb(EqualizerPreset.CUSTOM))
    }

    @Test
    fun normalPresetIsFlatOnFiveBands() {
        val levels = EqualizerCurves.levelsFor(EqualizerPreset.NORMAL, fiveBands)
        assertEquals(listOf(0, 0, 0, 0, 0), levels)
    }

    @Test
    fun presetsInterpolateOntoDifferentBandLayouts() {
        val threeBands = listOf(100, 1000, 10000)
        val bass = EqualizerCurves.levelsFor(EqualizerPreset.BASS_BOOSTER, threeBands)
        assertEquals(3, bass.size)
        assertTrue(bass[0] > bass[2])
        val vocal = EqualizerCurves.levelsFor(EqualizerPreset.VOCAL, threeBands)
        assertEquals(3, vocal.size)
        assertTrue(vocal[1] > vocal[0])
    }

    @Test
    fun interpolationIsClampedToAnchorsOutsideRange() {
        val anchors = listOf(100, 1000)
        val levels = listOf(300, -300)
        assertEquals(300f, EqualizerCurves.interpolateGainMb(20, anchors, levels), 0.001f)
        assertEquals(-300f, EqualizerCurves.interpolateGainMb(20000, anchors, levels), 0.001f)
        assertEquals(0f, EqualizerCurves.interpolateGainMb(316, anchors, levels), 1f)
    }

    @Test
    fun levelsAreClampedToDeviceBandRange() {
        val levels = EqualizerCurves.levelsFor(
            EqualizerPreset.BASS_BOOSTER,
            fiveBands,
            minMb = -300,
            maxMb = 200,
        )
        assertTrue(levels.all { it in -300..200 })
        assertEquals(200, levels.first())
    }

    @Test
    fun customLevelsPadAndClampInBandOrder() {
        val levels = EqualizerCurves.levelsFor(
            preset = EqualizerPreset.CUSTOM,
            bandFrequenciesHz = fiveBands,
            minMb = -500,
            maxMb = 500,
            customLevelsMb = listOf(600, -700, 100),
        )
        assertEquals(listOf(500, -500, 100, 0, 0), levels)
    }

    @Test
    fun encodeDecodeRoundTripsAndRejectsGarbageSafely() {
        val levels = listOf(0, 250, -1500, 1500)
        val encoded = EqualizerCurves.encodeLevels(levels)
        assertEquals(levels, EqualizerCurves.decodeLevels(encoded))
        assertEquals(emptyList<Int>(), EqualizerCurves.decodeLevels(null))
        assertEquals(emptyList<Int>(), EqualizerCurves.decodeLevels("  "))
        assertEquals(listOf(0, 100, 0), EqualizerCurves.decodeLevels("oops,100,abc"))
        assertEquals(listOf(1500, -1500), EqualizerCurves.decodeLevels("9999,-9999"))
        assertTrue(EqualizerCurves.decodeLevels((1..100).joinToString(",")).size <= EqualizerCurves.MAX_SAVED_LEVELS)
    }

    @Test
    fun presetFromKeyFallsBackToNormal() {
        assertEquals(EqualizerPreset.ROCK, EqualizerPreset.fromKey("rock"))
        assertEquals(EqualizerPreset.CUSTOM, EqualizerPreset.fromKey("custom"))
        assertEquals(EqualizerPreset.NORMAL, EqualizerPreset.fromKey("unknown"))
        assertEquals(EqualizerPreset.NORMAL, EqualizerPreset.fromKey(null))
    }

    @Test
    fun formatsFrequencyAndDecibelLabels() {
        assertEquals("60Hz", EqualizerCurves.formatBandFrequency(60))
        assertEquals("3.6k", EqualizerCurves.formatBandFrequency(3600))
        assertEquals("14k", EqualizerCurves.formatBandFrequency(14000))
        assertEquals("1k", EqualizerCurves.formatBandFrequency(1000))
        assertEquals("+3.0 dB", EqualizerCurves.formatGainDb(300))
        assertEquals("0.0 dB", EqualizerCurves.formatGainDb(0))
        assertEquals("-1.5 dB", EqualizerCurves.formatGainDb(-150))
    }
}
