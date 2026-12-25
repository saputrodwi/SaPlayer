package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsRulesTest {

    @Test
    fun clampsAndStepsFontAndOffset() {
        assertEquals(80, LyricsRules.clampFontPercent(10))
        assertEquals(200, LyricsRules.clampFontPercent(999))
        assertEquals(110, LyricsRules.stepFontPercent(100, 1))
        assertEquals(200, LyricsRules.stepFontPercent(200, 1))
        assertEquals(-10_000, LyricsRules.clampOffsetMs(-50_000))
        assertEquals(500, LyricsRules.stepOffsetMs(0, 1))
        assertEquals(-500, LyricsRules.stepOffsetMs(0, -1))
        assertEquals("+0.5", LyricsRules.formatOffsetSeconds(500))
        assertEquals("-1.0", LyricsRules.formatOffsetSeconds(-1000))
        assertEquals("0.0", LyricsRules.formatOffsetSeconds(0))
    }

    @Test
    fun findsActiveLineAndAppliesOffset() {
        val lines = listOf(
            LyricsLine(1_000L, "one"),
            LyricsLine(3_000L, "two"),
            LyricsLine(6_000L, "three"),
        )
        assertEquals(-1, LyricsRules.activeLineIndex(lines, 500L, 0))
        assertEquals(0, LyricsRules.activeLineIndex(lines, 1_000L, 0))
        assertEquals(1, LyricsRules.activeLineIndex(lines, 4_000L, 0))
        assertEquals(0, LyricsRules.activeLineIndex(lines, 4_000L, 2_000))
        assertEquals(2, LyricsRules.activeLineIndex(lines, 4_000L, -2_000))
        assertEquals(3_500L, LyricsRules.seekTimeMs(lines[1], 500))
        assertEquals(0L, LyricsRules.seekTimeMs(lines[0], -5_000))
    }

    @Test
    fun filtersCreditAndDomainLinesButKeepsRealLyrics() {
        val lines = listOf(
            LyricsLine(1_000L, "BYE:LRClib (lrclib.net)"),
            LyricsLine(2_000L, "lrclib.net"),
            LyricsLine(3_000L, "www.example.com"),
            LyricsLine(4_000L, "By: Someone"),
            LyricsLine(5_000L, "Lyrics by Someone"),
            LyricsLine(6_000L, "Sync by: Someone"),
            LyricsLine(7_000L, "Source: LRCLIB"),
            LyricsLine(8_000L, "Stand by me"),
            LyricsLine(9_000L, "I'll be home by midnight"),
            LyricsLine(10_000L, "By the way, I love you"),
            LyricsLine(11_000L, "Written by the moonlight"),
        )

        assertTrue(LyricsRules.isCreditLine("BYE:LRClib (lrclib.net)"))
        assertTrue(LyricsRules.isCreditLine("example.com"))
        assertTrue(LyricsRules.isCreditLine("by: Someone"))
        assertTrue(LyricsRules.isCreditLine("LYRICS BY someone"))
        assertTrue(LyricsRules.isCreditLine("sync by someone"))
        assertTrue(LyricsRules.isCreditLine("source: somewhere"))
        assertFalse(LyricsRules.isCreditLine("Stand by me"))
        assertFalse(LyricsRules.isCreditLine("By the way, I love you"))

        val filtered = LyricsRules.filterCreditLines(lines)
        assertEquals(
            listOf(
                "Stand by me",
                "I'll be home by midnight",
                "By the way, I love you",
                "Written by the moonlight",
            ),
            filtered.map { it.text },
        )
    }
}
