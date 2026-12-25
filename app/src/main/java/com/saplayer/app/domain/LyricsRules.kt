package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsLine
import java.util.Locale

/** Pure lyric display math: font scale, time offset, active line lookup, and credit filtering. */
object LyricsRules {

    const val MIN_FONT_PERCENT: Int = 80
    const val MAX_FONT_PERCENT: Int = 200
    const val FONT_STEP_PERCENT: Int = 10
    const val MIN_OFFSET_MS: Int = -10_000
    const val MAX_OFFSET_MS: Int = 10_000
    const val OFFSET_STEP_MS: Int = 500

    private val CREDIT_LINE_PREFIX = Regex(
        """^(?:by\s*:|lyrics\s+by\b|sync\s+by\b|source\s*:)""",
        RegexOption.IGNORE_CASE,
    )
    private val DOMAIN_PATTERN = Regex(
        """\b(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,6}\b""",
        RegexOption.IGNORE_CASE,
    )

    fun clampFontPercent(percent: Int): Int =
        percent.coerceIn(MIN_FONT_PERCENT, MAX_FONT_PERCENT)

    fun stepFontPercent(current: Int, direction: Int): Int =
        clampFontPercent(current + direction * FONT_STEP_PERCENT)

    fun clampOffsetMs(offsetMs: Int): Int =
        offsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)

    fun stepOffsetMs(current: Int, steps: Int): Int =
        clampOffsetMs(current + steps * OFFSET_STEP_MS)

    /** Positive offset delays lyrics; returns the last timed line at or before positionMs. */
    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long, offsetMs: Int): Int {
        var active = -1
        for (index in lines.indices) {
            val timeMs = lines[index].timeMs ?: continue
            if (timeMs + offsetMs <= positionMs) {
                active = index
            }
        }
        return active
    }

    fun seekTimeMs(line: LyricsLine, offsetMs: Int): Long =
        ((line.timeMs ?: 0L) + offsetMs).coerceAtLeast(0L)

    fun formatOffsetSeconds(offsetMs: Int): String =
        if (offsetMs == 0) {
            "0.0"
        } else {
            String.format(Locale.ROOT, "%+.1f", offsetMs / 1000f)
        }

    /**
     * True for site/credit lines such as "BYE:LRClib (lrclib.net)", bare domains, or lines
     * starting with By:, Lyrics by, Sync by, or Source:. Ordinary lyric lines that happen to
     * contain "by" mid-sentence are not matched.
     */
    fun isCreditLine(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return CREDIT_LINE_PREFIX.containsMatchIn(trimmed) ||
            DOMAIN_PATTERN.containsMatchIn(trimmed)
    }

    fun filterCreditLines(lines: List<LyricsLine>): List<LyricsLine> =
        lines.filterNot { isCreditLine(it.text) }
}
