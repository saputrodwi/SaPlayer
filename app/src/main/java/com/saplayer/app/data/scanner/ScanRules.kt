package com.saplayer.app.data.scanner

import com.saplayer.app.domain.model.LibraryScanSkipReason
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
    ): Boolean = exclusionReason(folderKey, fileName, mimeType, durationMs) == null

    /** Returns why [shouldInclude] would reject a file, for scan diagnostics. */
    fun exclusionReason(
        folderKey: String,
        fileName: String,
        mimeType: String?,
        durationMs: Long?,
    ): LibraryScanSkipReason? {
        if (fileName.isBlank()) return LibraryScanSkipReason.EMPTY_NAME
        if (fileName.startsWith(".")) return LibraryScanSkipReason.HIDDEN_FILE
        if (shouldIgnoreFolder(folderKey)) return LibraryScanSkipReason.IGNORED_FOLDER
        if (!AudioFormats.isSupportedAudio(fileName, mimeType)) {
            return LibraryScanSkipReason.UNSUPPORTED_FORMAT
        }
        if (durationMs != null && durationMs > 0L && durationMs < DEFAULT_MIN_DURATION_MS) {
            return LibraryScanSkipReason.TOO_SHORT
        }
        return null
    }
}
