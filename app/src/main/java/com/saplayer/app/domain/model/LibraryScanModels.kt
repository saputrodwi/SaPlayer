package com.saplayer.app.domain.model

import androidx.compose.runtime.Immutable

/** Reasons a scanned file was skipped instead of saved to the library. */
enum class LibraryScanSkipReason {
    EMPTY_NAME,
    HIDDEN_FILE,
    IGNORED_FOLDER,
    UNSUPPORTED_FORMAT,
    TOO_SHORT,
    DUPLICATE,
    READ_ERROR,
    UNKNOWN,
}

@Immutable
data class LibrarySkippedFile(
    val displayName: String,
    val reason: LibraryScanSkipReason,
    val detail: String? = null,
)

/** Result snapshot of one library scan, shown in Settings for diagnostics. */
@Immutable
data class LibraryScanSummary(
    val mediaStoreRead: Int = 0,
    val saved: Int = 0,
    val skipped: Int = 0,
    val added: Int = 0,
    val updated: Int = 0,
    val removed: Int = 0,
    val skippedFiles: List<LibrarySkippedFile> = emptyList(),
    val skippedByReason: Map<LibraryScanSkipReason, Int> = emptyMap(),
)
