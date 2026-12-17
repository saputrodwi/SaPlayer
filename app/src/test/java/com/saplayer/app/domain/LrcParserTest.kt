package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesSyncedLinesAndMultipleTimestamps() {
        val raw = """
            [ti:Demo]
            [ar:Artist]
            [offset:+250]
            [00:01.50]First line
            [00:05.00][00:10.25]Chorus
            [01:02.005]Later
        """.trimIndent()

        val parsed = LrcParser.parse(raw)
        assertEquals(LyricsKind.SYNCED, parsed.kind)
        assertEquals(4, parsed.lines.size)
        assertEquals(1_750L, parsed.lines[0].timeMs)
        assertEquals("First line", parsed.lines[0].text)
        assertEquals(5_250L, parsed.lines[1].timeMs)
        assertEquals("Chorus", parsed.lines[1].text)
        assertEquals(10_500L, parsed.lines[2].timeMs)
        assertEquals("Chorus", parsed.lines[2].text)
        assertEquals(62_255L, parsed.lines[3].timeMs)
        assertEquals("Later", parsed.lines[3].text)
    }

    @Test
    fun parsesPlainLyricsWhenNoTimestamps() {
        val raw = "First line\n\n[ar:Someone]\nSecond line"
        val parsed = LrcParser.parse(raw)
        assertEquals(LyricsKind.PLAIN, parsed.kind)
        assertEquals(listOf("First line", "Second line"), parsed.lines.map { it.text })
        assertTrue(parsed.lines.all { it.timeMs == null })
    }

    @Test
    fun emptyTextProducesEmptyDocument() {
        val parsed = LrcParser.parse("   \n[ti:Only metadata]")
        assertTrue(parsed.isEmpty)
        assertFalse(parsed.kind == LyricsKind.SYNCED)
    }
}
