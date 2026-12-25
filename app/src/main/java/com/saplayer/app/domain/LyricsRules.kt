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
    const val MIN_INITIAL_GAP_MS: Long = 5_000L
    const val MIN_LINE_GAP_MS: Long = 8_000L
    const val ASSUMED_LINE_DURATION_MS: Long = 3_000L

    data class Gap(
        val startMs: Long,
        val endMs: Long,
        val lineIndex: Int,
    )

    private val CREDIT_LINE_PREFIX = Regex(
        """^(?:by\s*:|lyrics\s+by\b|sync\s+by\b|source\s*:)""",
        RegexOption.IGNORE_CASE,
    )
    private val DOMAIN_PATTERN = Regex(
        """\b(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,6}\b""",
        RegexOption.IGNORE_CASE,
    )
    private const val MAX_HEADER_LINES = 5
    private val HEADER_KEYS = setOf(
        "ti", "ar", "al", "au", "by", "bye", "titl", "title", "arti", "artist",
        "albi", "album", "auth", "author", "leng", "length", "lyric", "lyrics",
        "comp", "composer", "offset", "ver", "version", "source", "sync",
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

    /**
     * Finds instrumental gaps: an initial silence before the first timed line of at least
     * 5 s, and pauses of at least 8 s between lines (the earlier line is assumed to end
     * 3 s after its timestamp). No trailing gap is produced after the last line.
     */
    fun findGaps(lines: List<LyricsLine>): List<Gap> {
        val gaps = mutableListOf<Gap>()
        val firstTimedIndex = lines.indexOfFirst { it.timeMs != null }
        if (firstTimedIndex < 0) return gaps
        val firstTimeMs = lines[firstTimedIndex].timeMs ?: return gaps
        if (firstTimeMs >= MIN_INITIAL_GAP_MS) {
            gaps.add(Gap(startMs = 0L, endMs = firstTimeMs, lineIndex = firstTimedIndex))
        }
        for (index in 0 until lines.lastIndex) {
            val currentMs = lines[index].timeMs ?: continue
            val nextMs = lines[index + 1].timeMs ?: continue
            if (nextMs - currentMs >= MIN_LINE_GAP_MS) {
                val gapStartMs = currentMs + ASSUMED_LINE_DURATION_MS
                if (gapStartMs < nextMs) {
                    gaps.add(
                        Gap(
                            startMs = gapStartMs,
                            endMs = nextMs,
                            lineIndex = index + 1,
                        ),
                    )
                }
            }
        }
        return gaps
    }

    fun isInGap(gap: Gap, positionMs: Long, offsetMs: Int): Boolean {
        val startMs = gap.startMs + offsetMs
        val endMs = gap.endMs + offsetMs
        return positionMs >= startMs && positionMs < endMs
    }

    fun gapProgress(gap: Gap, positionMs: Long, offsetMs: Int): Float {
        val startMs = gap.startMs + offsetMs
        val endMs = gap.endMs + offsetMs
        if (endMs <= startMs) return 0f
        return ((positionMs - startMs).toFloat() / (endMs - startMs).toFloat())
            .coerceIn(0f, 1f)
    }

    fun activeGap(gaps: List<Gap>, positionMs: Long, offsetMs: Int): Gap? =
        gaps.firstOrNull { isInGap(it, positionMs, offsetMs) }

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

    private fun isMetadataHeader(text: String): Boolean {
        val trimmed = text.trim()
        val colon = trimmed.indexOf(':')
        if (colon <= 0) return false
        val key = trimmed.substring(0, colon)
            .filterNot { it.isWhitespace() }
            .lowercase(Locale.ROOT)
        return key in HEADER_KEYS
    }

    fun filterCreditLines(lines: List<LyricsLine>): List<LyricsLine> {
        val result = mutableListOf<LyricsLine>()
        var timedHeadersChecked = 0
        var headersOpen = true
        for (line in lines) {
            val isTimed = line.timeMs != null
            val isHeader = headersOpen &&
                isTimed &&
                timedHeadersChecked < MAX_HEADER_LINES &&
                isMetadataHeader(line.text)
            if (isTimed && headersOpen) {
                timedHeadersChecked++
                if (!isHeader || timedHeadersChecked >= MAX_HEADER_LINES) {
                    headersOpen = false
                }
            }
            if (!isHeader && !isCreditLine(line.text)) {
                result.add(line)
            }
        }
        return result
    }
}
