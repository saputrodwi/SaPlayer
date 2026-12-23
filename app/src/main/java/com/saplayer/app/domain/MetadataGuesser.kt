package com.saplayer.app.domain

data class GuessedMetadata(
    val title: String,
    val artist: String?,
)

/**
 * Reconstructs usable title/artist metadata for converted files whose tags are empty or
 * carry YouTube channel artifacts (for example "Artist - Title" filenames and " - Topic").
 */
object MetadataGuesser {

    private const val UNKNOWN_TAG = "<unknown>"
    private const val SEPARATOR = " - "
    private val TOPIC_SUFFIX = Regex("""(?i)\s*-\s*topic\s*$""")

    fun guess(rawTitle: String?, rawArtist: String?, displayName: String): GuessedMetadata {
        val cleanTitle = cleanTag(rawTitle)
        val cleanArtist = cleanTag(rawArtist)
        val trimmedName = displayName.trim()
        val fileStem = trimmedName.substringBeforeLast('.').trim().ifEmpty { trimmedName }
        val baseTitle = cleanTitle ?: fileStem
        val artistUnclear = cleanArtist == null || TOPIC_SUFFIX.containsMatchIn(cleanArtist)
        val split = if (artistUnclear) splitArtistTitle(baseTitle) else null
        return if (split != null) {
            GuessedMetadata(
                title = split.second,
                artist = normalizeArtistOrNull(split.first),
            )
        } else {
            GuessedMetadata(
                title = baseTitle,
                artist = normalizeArtistOrNull(cleanArtist),
            )
        }
    }

    private fun cleanTag(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals(UNKNOWN_TAG, ignoreCase = true)) return null
        return trimmed
    }

    private fun splitArtistTitle(title: String): Pair<String, String>? {
        val index = title.indexOf(SEPARATOR)
        if (index <= 0) return null
        val left = title.substring(0, index).trim()
        val right = title.substring(index + SEPARATOR.length).trim()
        if (left.isEmpty() || right.isEmpty()) return null
        if (left.equals(UNKNOWN_TAG, ignoreCase = true)) return null
        return left to right
    }

    private fun normalizeArtistOrNull(raw: String?): String? {
        if (raw == null) return null
        val normalized = LrclibProtocol.normalizeArtist(raw)
        return normalized.takeIf {
            it.isNotEmpty() && !it.equals(UNKNOWN_TAG, ignoreCase = true)
        }
    }
}
