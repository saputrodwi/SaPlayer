package com.saplayer.app.data.scanner

import java.util.Locale

object ScanRules {

    const val DEFAULT_MIN_DURATION_MS = 30_000L

    private val ignoredFolderNames = setOf(
        "ringtones",
        "notifications",
        "alarms",
        "recordings",
        "voice recorder",
        "call recordings",
    )

    fun shouldIgnoreFolder(folderKey: String): Boolean {
        if (folderKey.isBlank()) return false
        return folderKey.split('/').any { segment ->
            segment.trim().lowercase(Locale.ROOT) in ignoredFolderNames
        }
    }

    fun shouldInclude(
        folderKey: String,
        fileName: String,
        mimeType: String?,
        durationMs: Long?,
    ): Boolean {
        if (fileName.startsWith(".")) return false
        if (shouldIgnoreFolder(folderKey)) return false
        if (!AudioFormats.isSupportedAudio(fileName, mimeType)) return false
        if (durationMs != null && durationMs > 0L && durationMs < DEFAULT_MIN_DURATION_MS) {
            return false
        }
        return true
    }
}
