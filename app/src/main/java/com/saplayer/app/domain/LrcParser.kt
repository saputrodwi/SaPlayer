package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsKind
import com.saplayer.app.domain.model.LyricsLine
import com.saplayer.app.domain.model.ParsedLyrics

/**
 * Parses LRC and plain text lyrics. Supports multiple timestamps per line,
 * [mm:ss.xx]/[mm:ss.xxx] fractions, and the standard [offset:ms] tag.
 */
object LrcParser {

    private val OFFSET_TAG = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val METADATA_TAG = Regex("""^\[[a-zA-Z]+:.*]$""")
    private val TIMESTAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String): ParsedLyrics {
        val lines = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
        var offsetMs = 0L
        val timed = mutableListOf<LyricsLine>()
        val plain = mutableListOf<LyricsLine>()

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val offsetMatch = OFFSET_TAG.matchEntire(line)
            if (offsetMatch != null) {
                offsetMatch.groupValues[1].toLongOrNull()?.let { offsetMs = it }
                continue
            }

            var remaining = line
            val timestamps = mutableListOf<Long>()
            while (true) {
                val match = TIMESTAMP.find(remaining) ?: break
                if (match.range.first != 0) break
                timestamps.add(parseTimestampMs(match))
                remaining = remaining.substring(match.range.last + 1)
            }

            if (timestamps.isNotEmpty()) {
                val text = remaining.trim()
                for (timestamp in timestamps) {
                    timed.add(
                        LyricsLine(
                            timeMs = (timestamp + offsetMs).coerceAtLeast(0L),
                            text = text,
                        ),
                    )
                }
                continue
            }

            if (METADATA_TAG.matches(line)) continue
            plain.add(LyricsLine(timeMs = null, text = line))
        }

        return if (timed.isNotEmpty()) {
            ParsedLyrics(
                kind = LyricsKind.SYNCED,
                lines = timed.sortedBy { it.timeMs ?: 0L },
            )
        } else {
            ParsedLyrics(kind = LyricsKind.PLAIN, lines = plain)
        }
    }

    private fun parseTimestampMs(match: MatchResult): Long {
        val minutes = match.groupValues[1].toLongOrNull() ?: 0L
        val seconds = match.groupValues[2].toLongOrNull() ?: 0L
        val fraction = match.groupValues[3]
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> fraction.padEnd(3, '0').toLongOrNull() ?: 0L
            2 -> fraction.padEnd(3, '0').toLongOrNull() ?: 0L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return minutes * 60_000L + seconds * 1_000L + millis
    }
}
