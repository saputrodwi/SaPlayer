package com.saplayer.app.data.scanner

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import com.saplayer.app.domain.model.LibraryScanSkipReason
import com.saplayer.app.domain.model.LibrarySkippedFile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class SafDocument(
    val documentUri: Uri,
    val folderKey: String,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

data class SafMetadata(
    val title: String?,
    val artist: String?,
    val album: String?,
    val genre: String?,
    val durationMs: Long,
)

data class SafEnumeration(
    val documents: List<SafDocument>,
    val skippedFiles: List<LibrarySkippedFile>,
)

@Singleton
class SafScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun persistTreePermission(treeUri: Uri): Boolean =
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            true
        } catch (e: Exception) {
            false
        }

    fun persistedTreeUris(): List<Uri> =
        context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
            .map { it.uri }

    fun enumeratePersistedTrees(): SafEnumeration {
        val documents = mutableListOf<SafDocument>()
        val skippedFiles = mutableListOf<LibrarySkippedFile>()
        for (treeUri in persistedTreeUris()) {
            try {
                enumerateTree(treeUri, documents, skippedFiles)
            } catch (e: Exception) {
                // Skip a revoked or unreadable tree and keep the other folders.
                skippedFiles.add(
                    LibrarySkippedFile(
                        displayName = treeUri.lastPathSegment ?: treeUri.toString(),
                        reason = LibraryScanSkipReason.READ_ERROR,
                        detail = e.message ?: e.javaClass.simpleName,
                    ),
                )
            }
        }
        return SafEnumeration(documents = documents, skippedFiles = skippedFiles)
    }

    private fun enumerateTree(
        treeUri: Uri,
        out: MutableList<SafDocument>,
        skippedFiles: MutableList<LibrarySkippedFile>,
    ) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val pending = ArrayDeque<String>()
        pending.add(rootDocId)
        val visited = HashSet<String>()

        while (pending.isNotEmpty()) {
            val parentDocId = pending.removeFirst()
            if (!visited.add(parentDocId)) continue
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
                ?: continue
            cursor.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modifiedIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) {
                    skippedFiles.add(
                        LibrarySkippedFile(
                            displayName = parentDocId,
                            reason = LibraryScanSkipReason.READ_ERROR,
                            detail = "missing document columns",
                        ),
                    )
                    return
                }

                while (c.moveToNext()) {
                    try {
                        val docId = c.getString(idIdx) ?: continue
                        val displayName = c.getString(nameIdx)?.trim().orEmpty()
                        if (displayName.isEmpty()) {
                            skippedFiles.add(
                                LibrarySkippedFile(docId, LibraryScanSkipReason.EMPTY_NAME),
                            )
                            continue
                        }
                        val mime = if (c.isNull(mimeIdx)) null else c.getString(mimeIdx)
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            pending.add(docId)
                            continue
                        }
                        val relativePath = SafPaths.relativePath(docId, displayName)
                        val folderKey = SafPaths.folderKey(relativePath)
                        val exclusion = ScanRules.exclusionReason(
                            folderKey = folderKey,
                            fileName = displayName,
                            mimeType = mime,
                            durationMs = null,
                        )
                        if (exclusion != null) {
                            skippedFiles.add(LibrarySkippedFile(displayName, exclusion))
                            continue
                        }
                        val size = if (sizeIdx < 0 || c.isNull(sizeIdx)) {
                            0L
                        } else {
                            c.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                        val modified = if (modifiedIdx < 0 || c.isNull(modifiedIdx)) {
                            0L
                        } else {
                            c.getLong(modifiedIdx).coerceAtLeast(0L)
                        }
                        out.add(
                            SafDocument(
                                documentUri = DocumentsContract.buildDocumentUriUsingTree(
                                    treeUri,
                                    docId,
                                ),
                                folderKey = folderKey,
                                displayName = displayName,
                                mimeType = mime,
                                sizeBytes = size,
                                lastModifiedMs = modified,
                            ),
                        )
                    } catch (e: Exception) {
                        skippedFiles.add(
                            LibrarySkippedFile(
                                displayName = "document ${c.position + 1}",
                                reason = LibraryScanSkipReason.READ_ERROR,
                                detail = e.message ?: e.javaClass.simpleName,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * Reads tags one by one so a single unreadable tag does not hide the others. A failure to
     * open the file returns null; callers still keep the file with filename/default metadata.
     */
    fun readMetadata(uri: Uri): SafMetadata? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = readTag(retriever, MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            SafMetadata(
                title = readTag(retriever, MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = readTag(retriever, MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = readTag(retriever, MediaMetadataRetriever.METADATA_KEY_ALBUM),
                genre = readTag(retriever, MediaMetadataRetriever.METADATA_KEY_GENRE),
                durationMs = duration,
            )
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readTag(retriever: MediaMetadataRetriever, key: Int): String? = try {
        retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }
}
