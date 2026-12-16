package com.saplayer.app.player

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {

    @Test
    fun formatsZeroAndSubMinuteDurations() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:05", formatDuration(5_000L))
        assertEquals("0:59", formatDuration(59_999L))
    }

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("1:00", formatDuration(60_000L))
        assertEquals("3:13", formatDuration(193_000L))
        assertEquals("59:59", formatDuration(3_599_000L))
    }

    @Test
    fun formatsHoursPastOneHour() {
        assertEquals("1:00:00", formatDuration(3_600_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun clampsNegativeDurations() {
        assertEquals("0:00", formatDuration(-5_000L))
    }
}
