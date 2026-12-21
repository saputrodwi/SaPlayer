package com.saplayer.app.domain

/**
 * Pure queue skipping rules for files that failed to play (FR-1.2). Only tracks ahead of the
 * failed item are considered; wrapping to the start happens solely when repeat is enabled.
 */
object PlaybackSkipRules {

    const val NO_INDEX: Int = -1

    fun nextPlayableIndex(
        mediaIds: List<String?>,
        currentIndex: Int,
        unplayableIds: Set<String>,
        allowWrap: Boolean,
    ): Int {
        if (currentIndex !in mediaIds.indices) return NO_INDEX
        for (offset in 1 until mediaIds.size) {
            val candidate = currentIndex + offset
            if (candidate >= mediaIds.size) {
                if (!allowWrap) break
                val wrapped = candidate % mediaIds.size
                val id = mediaIds[wrapped]
                if (id.isNullOrBlank() || id !in unplayableIds) return wrapped
            } else {
                val id = mediaIds[candidate]
                if (id.isNullOrBlank() || id !in unplayableIds) return candidate
            }
        }
        return NO_INDEX
    }
}
