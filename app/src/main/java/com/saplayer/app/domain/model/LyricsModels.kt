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

enum class OnlineLyricsOutcome {
    FOUND,
    NOT_FOUND,
    NO_NETWORK,
    ERROR,
    MISSING_METADATA,
    DISABLED,
}

@Immutable
data class LyricsLoadResult(
    val content: LyricsContent?,
    val online: OnlineLyricsOutcome? = null,
)
