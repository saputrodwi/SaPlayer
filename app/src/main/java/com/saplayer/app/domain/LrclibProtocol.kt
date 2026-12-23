package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsQuery
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure LRCLIB request and response rules. Networking stays in the data layer so
 * URL building, duration rounding, and lyric selection can be tested on the JVM.
 */
object LrclibProtocol {

    const val BASE_URL = "https://lrclib.net/api/get"
    const val SEARCH_URL = "https://lrclib.net/api/search"
    const val STRICT_DURATION_TOLERANCE_SECONDS = 2L
    const val LOOSE_DURATION_TOLERANCE_SECONDS = 10L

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

    fun buildGetUrl(query: LyricsQuery, includeAlbum: Boolean = true): String = buildString {
        append(BASE_URL)
        append("?track_name=").append(encode(query.title))
        append("&artist_name=").append(encode(query.artist))
        if (includeAlbum && query.album.isNotBlank()) {
            append("&album_name=").append(encode(query.album))
        }
        append("&duration=").append(query.durationSeconds)
    }

    fun buildSearchTrackUrl(query: LyricsQuery): String = buildString {
        append(SEARCH_URL)
        append("?track_name=").append(encode(query.title))
        append("&artist_name=").append(encode(query.artist))
    }

    fun buildSearchQueryUrl(query: LyricsQuery): String = buildString {
        append(SEARCH_URL)
        append("?q=").append(encode("${query.title} ${query.artist}"))
    }

    fun buildSearchTitleUrl(query: LyricsQuery): String = buildString {
        append(SEARCH_URL)
        append("?q=").append(encode(query.title))
    }

    fun buildSearchTextUrl(text: String): String = buildString {
        append(SEARCH_URL)
        append("?q=").append(encode(text.trim()))
    }

    fun manualSearchQuery(title: String, artist: String): String =
        listOf(title.trim(), artist.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /**
     * Ordered LRCLIB fallback chain: exact get with album, get without album, then three
     * progressively looser search queries. The first tier returning a strict match stops the chain.
     * Tiers that need an artist are skipped when the artist is unknown.
     */
    fun buildPlan(query: LyricsQuery): List<LrclibRequest> = buildList {
        if (query.artist.isNotBlank()) {
            add(LrclibRequest(LrclibRequestKind.GET_WITH_ALBUM, buildGetUrl(query, includeAlbum = true)))
            if (query.album.isNotBlank()) {
                add(
                    LrclibRequest(
                        LrclibRequestKind.GET_WITHOUT_ALBUM,
                        buildGetUrl(query, includeAlbum = false),
                    ),
                )
            }
            add(LrclibRequest(LrclibRequestKind.SEARCH_TRACK, buildSearchTrackUrl(query)))
            add(LrclibRequest(LrclibRequestKind.SEARCH_QUERY, buildSearchQueryUrl(query)))
        }
        add(LrclibRequest(LrclibRequestKind.SEARCH_TITLE, buildSearchTitleUrl(query)))
    }

    /** Search results within [toleranceSeconds] sorted by duration delta then title similarity. */
    fun searchCandidatesWithin(
        query: LyricsQuery,
        candidates: List<OnlineLyricsCandidate>,
        toleranceSeconds: Long,
    ): List<OnlineLyricsCandidate> =
        candidates
            .filter { candidate ->
                candidate.durationSeconds > 0L &&
                    candidate.lyrics.isNotBlank() &&
                    abs(candidate.durationSeconds - query.durationSeconds) <= toleranceSeconds
            }
            .sortedWith(
                compareBy<OnlineLyricsCandidate> {
                    abs(it.durationSeconds - query.durationSeconds)
                }
                    .thenByDescending { titleSimilarity(it.title, query.title) }
                    .thenByDescending { it.synced }
                    .thenBy { it.id },
            )

    fun pickSearchCandidate(
        query: LyricsQuery,
        candidates: List<OnlineLyricsCandidate>,
    ): OnlineLyricsCandidate? =
        searchCandidatesWithin(query, candidates, STRICT_DURATION_TOLERANCE_SECONDS).firstOrNull()

    fun titleSimilarity(candidateTitle: String, queryTitle: String): Double {
        val left = normalizeTitle(candidateTitle).lowercase(Locale.ROOT)
        val right = normalizeTitle(queryTitle).lowercase(Locale.ROOT)
        if (left.isEmpty() || right.isEmpty()) return 0.0
        if (left == right) return 1.0
        val maxLength = max(left.length, right.length)
        val distance = levenshteinDistance(left, right)
        return 1.0 - distance.toDouble() / maxLength.toDouble()
    }

    private fun levenshteinDistance(first: String, second: String): Int {
        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (i in 1..first.length) {
            current[0] = i
            for (j in 1..second.length) {
                val substitution = previous[j - 1] + if (first[i - 1] == second[j - 1]) 0 else 1
                val deletion = previous[j] + 1
                val insertion = current[j - 1] + 1
                current[j] = minOf(substitution, deletion, insertion)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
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

enum class LrclibRequestKind {
    GET_WITH_ALBUM,
    GET_WITHOUT_ALBUM,
    SEARCH_TRACK,
    SEARCH_QUERY,
    SEARCH_TITLE,
}

data class LrclibRequest(
    val kind: LrclibRequestKind,
    val url: String,
)
