package com.saplayer.app.data.library

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.saplayer.app.domain.model.LibraryScanSkipReason
import com.saplayer.app.domain.model.LibraryScanSummary
import com.saplayer.app.domain.model.LibrarySkippedFile
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Persists the last library scan summary in the shared settings DataStore so the scan
 * diagnostics in Settings survive process death.
 */
@Singleton
class LibraryScanStatusRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val lastSummary: Flow<LibraryScanSummary?> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences -> decodeSummary(preferences) }

    /** True when the previous process left a scan unfinished (killed or cancelled). */
    suspend fun hasInterruptedScan(): Boolean = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .first()[KEY_SCAN_IN_PROGRESS] == true

    suspend fun markScanStarted() {
        dataStore.edit { preferences ->
            preferences[KEY_SCAN_IN_PROGRESS] = true
        }
    }

    suspend fun markScanCompleted(summary: LibraryScanSummary) {
        dataStore.edit { preferences ->
            preferences[KEY_SCAN_IN_PROGRESS] = false
            writeSummary(preferences, summary)
        }
    }

    private fun writeSummary(preferences: MutablePreferences, summary: LibraryScanSummary) {
        preferences[KEY_SUMMARY_PRESENT] = true
        preferences[KEY_MEDIA_READ] = summary.mediaStoreRead
        preferences[KEY_SAVED] = summary.saved
        preferences[KEY_SKIPPED] = summary.skipped
        preferences[KEY_ADDED] = summary.added
        preferences[KEY_UPDATED] = summary.updated
        preferences[KEY_REMOVED] = summary.removed
        preferences[KEY_SKIPPED_BY_REASON] = summary.skippedByReason.entries
            .joinToString(ENTRY_SEPARATOR) { "${it.key.name}=${it.value}" }
        preferences[KEY_SKIPPED_FILES] = summary.skippedFiles
            .take(MAX_PERSISTED_SKIPPED_FILES)
            .joinToString(LINE_SEPARATOR) { file ->
                listOf(
                    encode(file.displayName),
                    file.reason.name,
                    encode(file.detail.orEmpty()),
                ).joinToString(FIELD_SEPARATOR)
            }
    }

    private fun decodeSummary(preferences: Preferences): LibraryScanSummary? {
        if (preferences[KEY_SUMMARY_PRESENT] != true) return null
        val skippedFiles = preferences[KEY_SKIPPED_FILES].orEmpty()
            .split(LINE_SEPARATOR)
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val fields = line.split(FIELD_SEPARATOR)
                if (fields.size < 2) return@mapNotNull null
                val reason = runCatching { LibraryScanSkipReason.valueOf(fields[1]) }
                    .getOrDefault(LibraryScanSkipReason.UNKNOWN)
                LibrarySkippedFile(
                    displayName = decode(fields[0]),
                    reason = reason,
                    detail = fields.getOrNull(2)?.let(::decode)?.takeIf { it.isNotEmpty() },
                )
            }
        val skippedByReason = preferences[KEY_SKIPPED_BY_REASON].orEmpty()
            .split(ENTRY_SEPARATOR)
            .filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val separator = entry.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val reason = runCatching {
                    LibraryScanSkipReason.valueOf(entry.substring(0, separator))
                }.getOrNull() ?: return@mapNotNull null
                val count = entry.substring(separator + 1).toIntOrNull()
                    ?: return@mapNotNull null
                reason to count
            }
            .toMap()
        return LibraryScanSummary(
            mediaStoreRead = preferences[KEY_MEDIA_READ] ?: 0,
            saved = preferences[KEY_SAVED] ?: 0,
            skipped = preferences[KEY_SKIPPED] ?: 0,
            added = preferences[KEY_ADDED] ?: 0,
            updated = preferences[KEY_UPDATED] ?: 0,
            removed = preferences[KEY_REMOVED] ?: 0,
            skippedFiles = skippedFiles,
            skippedByReason = skippedByReason,
        )
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault("")

    private companion object {
        const val ENTRY_SEPARATOR = "|"
        const val LINE_SEPARATOR = "\n"
        const val FIELD_SEPARATOR = "\t"
        const val MAX_PERSISTED_SKIPPED_FILES = 100

        val KEY_SCAN_IN_PROGRESS = booleanPreferencesKey("library_scan_in_progress")
        val KEY_SUMMARY_PRESENT = booleanPreferencesKey("library_scan_summary_present")
        val KEY_MEDIA_READ = intPreferencesKey("library_scan_media_read")
        val KEY_SAVED = intPreferencesKey("library_scan_saved")
        val KEY_SKIPPED = intPreferencesKey("library_scan_skipped")
        val KEY_ADDED = intPreferencesKey("library_scan_added")
        val KEY_UPDATED = intPreferencesKey("library_scan_updated")
        val KEY_REMOVED = intPreferencesKey("library_scan_removed")
        val KEY_SKIPPED_BY_REASON = stringPreferencesKey("library_scan_skipped_reasons")
        val KEY_SKIPPED_FILES = stringPreferencesKey("library_scan_skipped_files")
    }
}
