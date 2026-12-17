package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsQuery
import java.net.URLEncoder

/**
 * Pure LRCLIB request and response rules. Networking stays in the data layer so
 * URL building, duration rounding, and lyric selection can be tested on the JVM.
 */
object LrclibProtocol {

    const val BASE_URL = "https://lrclib.net/api/get"

    /** LRCLIB matches whole seconds; round to the nearest one. */
    fun durationSeconds(durationMs: Long): Long =
        (durationMs.coerceAtLeast(0L) + 500L) / 1_000L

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
