package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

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
}

@Immutable
data class LyricsContent(
    val raw: String,
    val source: LyricsSource,
    val parsed: ParsedLyrics,
    val fileName: String? = null,
)
