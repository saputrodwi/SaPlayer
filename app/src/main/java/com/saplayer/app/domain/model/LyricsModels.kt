package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable
import java.util.Locale

enum class LyricsKind {
    SYNCED,
    PLAIN,
}

@Immutable
data class LyricsLine(
    val timeMs: Long?,
    val text: String,
)

@Immutable
data class ParsedLyrics(
    val kind: LyricsKind,
    val lines: List<LyricsLine>,
) {
    val isEmpty: Boolean get() = lines.isEmpty()
}

enum class LyricsSource {
    EMBEDDED,
    SIDECAR,
    MANUAL,
    ONLINE,
}

@Immutable
data class LyricsContent(
    val raw: String,
    val source: LyricsSource,
    val parsed: ParsedLyrics,
    val fileName: String? = null,
)

/** Metadata sent to LRCLIB when online lyrics are enabled. */
@Immutable
data class LyricsQuery(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSeconds: Long,
) {
    /** Stable cache key so changed tags trigger a fresh lookup. */
    val cacheKey: String
        get() = buildString {
            append(CACHE_VERSION)
            append(CACHE_SEPARATOR)
            append(normalize(title))
            append(CACHE_SEPARATOR)
            append(normalize(artist))
            append(CACHE_SEPARATOR)
            append(normalize(album))
            append(CACHE_SEPARATOR)
            append(durationSeconds)
        }

    private fun normalize(value: String): String =
        value.trim().lowercase(Locale.ROOT)

    private companion object {
        const val CACHE_VERSION = "v2"
        const val CACHE_SEPARATOR = "\u0001"
    }
}

@Immutable
data class OnlineLyricsCandidate(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Long,
    val lyrics: String,
    val synced: Boolean,
)

enum class OnlineLyricsOutcome {
    FOUND,
    NEEDS_CONFIRMATION,
    NOT_FOUND,
    NO_NETWORK,
    ERROR,
    MISSING_METADATA,
    DISABLED,
}

/** Debug-only lookup diagnostics shown on debug builds of the Lyrics screen. */
@Immutable
data class LyricsDebugInfo(
    val query: String,
    val httpCode: Int?,
    val resultCount: Int,
)

@Immutable
data class LyricsSearchResult(
    val candidates: List<OnlineLyricsCandidate>,
    val online: OnlineLyricsOutcome,
    val debug: LyricsDebugInfo? = null,
)

@Immutable
data class LyricsLoadResult(
    val content: LyricsContent?,
    val online: OnlineLyricsOutcome? = null,
    val candidates: List<OnlineLyricsCandidate> = emptyList(),
    val debug: LyricsDebugInfo? = null,
)
