package com.saplayer.app.domain

/**
 * Placeholder values persisted when a file has missing or unreadable metadata tags.
 * Tags that already contain one of these placeholders are treated as missing when guessing.
 */
object MetadataDefaults {
    const val UNKNOWN_ARTIST = "Artis tidak dikenal"
    const val UNKNOWN_GENRE = "Genre tidak dikenal"

    private const val UNKNOWN_TAG = "<unknown>"

    fun cleanTag(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals(UNKNOWN_TAG, ignoreCase = true)) return null
        if (trimmed.equals(UNKNOWN_ARTIST, ignoreCase = true) ||
            trimmed.equals(UNKNOWN_GENRE, ignoreCase = true)
        ) {
            return null
        }
        return trimmed
    }

    fun artist(value: String?): String = cleanTag(value) ?: UNKNOWN_ARTIST

    fun genre(value: String?): String = cleanTag(value) ?: UNKNOWN_GENRE

    fun titleFromFileName(displayName: String): String {
        val trimmed = displayName.trim()
        if (trimmed.isEmpty()) return trimmed
        return trimmed.substringBeforeLast('.').trim().ifEmpty { trimmed }
    }
}
