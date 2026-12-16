package com.saplayer.app.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerUiStateTest {

    @Test
    fun repeatModeCyclesOffAllOne() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
    }

    @Test
    fun progressIsZeroWhenDurationIsUnknown() {
        assertEquals(0.0, PlayerUiState(positionMs = 5_000L, durationMs = 0L).progress.toDouble(), 0.0)
        assertEquals(0.0, PlayerUiState(positionMs = 5_000L, durationMs = -1L).progress.toDouble(), 0.0)
    }

    @Test
    fun progressIsClampedBetweenZeroAndOne() {
        val midpoint = PlayerUiState(positionMs = 50_000L, durationMs = 100_000L).progress
        assertEquals(0.5, midpoint.toDouble(), 0.0001)
        val pastEnd = PlayerUiState(positionMs = 120_000L, durationMs = 100_000L).progress
        assertEquals(1.0, pastEnd.toDouble(), 0.0)
        val negative = PlayerUiState(positionMs = -5_000L, durationMs = 100_000L).progress
        assertEquals(0.0, negative.toDouble(), 0.0)
    }
}
