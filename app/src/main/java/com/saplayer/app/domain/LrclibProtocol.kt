package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsQuery
import java.net.URLEncoder

/**
 * Pure LRCLIB request and response rules. Networking stays in the data layer so
 * URL building, duration rounding, and lyric selection can be tested on the JVM.
 */
object LrclibProtocol {

    const val BASE_URL = "https://lrclib.net/api/get"

    private val TOPIC_SUFFIX = Regex("""(?i)\s*-\s*topic\s*$""")
    private val FEAT_PAREN = Regex("""(?i)\(\s*(?:feat|ft)\.?\s+[^)]*\)""")
    private val OFFICIAL_PAREN = Regex("""(?i)\(\s*official\b[^)]*\)""")
    private val SQUARE_BRACKETS = Regex("""\[[^\]]*\]""")
    private val WHITESPACE = Regex("""\s+""")

    /** LRCLIB matches whole seconds; round to the nearest one. */
    fun durationSeconds(durationMs: Long): Long =
        (durationMs.coerceAtLeast(0L) + 500L) / 1_000L

    /**
     * Cleans YouTube-style title decorations before sending metadata to LRCLIB:
     * featured-artist clauses, bracketed tags, and "(Official ...)" suffixes.
     */
    fun normalizeTitle(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withoutTags = trimmed
            .replace(FEAT_PAREN, " ")
            .replace(OFFICIAL_PAREN, " ")
            .replace(SQUARE_BRACKETS, " ")
        val cleaned = collapseWhitespace(withoutTags)
        return cleaned.ifEmpty { collapseWhitespace(trimmed) }
    }

    /** Strips the YouTube auto-generated " - Topic" channel suffix from an artist. */
    fun normalizeArtist(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val cleaned = collapseWhitespace(trimmed.replace(TOPIC_SUFFIX, ""))
        if (cleaned.equals("<unknown>", ignoreCase = true)) return ""
        return cleaned
    }

    fun normalizeAlbum(raw: String): String =
        collapseWhitespace(raw.trim())

    private fun collapseWhitespace(value: String): String =
        value.replace(WHITESPACE, " ").trim()

    fun buildGetUrl(query: LyricsQuery): String = buildString {
        append(BASE_URL)
        append("?track_name=").append(encode(query.title))
        append("&artist_name=").append(encode(query.artist))
        append("&album_name=").append(encode(query.album))
        append("&duration=").append(query.durationSeconds)
    }

    /** Prefers timed lyrics, falls back to plain text, and skips instrumentals. */
    fun pickLyrics(synced: String?, plain: String?, instrumental: Boolean): String? {
        if (instrumental) return null
        synced?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return plain?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())
}
