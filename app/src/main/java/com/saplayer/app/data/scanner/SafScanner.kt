package com.saplayer.app.data.scanner

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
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

    fun enumeratePersistedTrees(): List<SafDocument> {
        val result = mutableListOf<SafDocument>()
        for (treeUri in persistedTreeUris()) {
            try {
                enumerateTree(treeUri, result)
            } catch (e: Exception) {
                // Skip a revoked or unreadable tree and keep the other folders.
            }
        }
        return result
    }

    private fun enumerateTree(treeUri: Uri, out: MutableList<SafDocument>) {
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
                val idIdx = c.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                )
                val nameIdx = c.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                )
                val mimeIdx = c.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                )
                val sizeIdx = c.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_SIZE,
                )
                val modifiedIdx = c.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                )

                while (c.moveToNext()) {
                    val docId = c.getString(idIdx) ?: continue
                    val displayName = c.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: continue
                    val mime = c.getString(mimeIdx)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pending.add(docId)
                        continue
                    }
                    val relativePath = SafPaths.relativePath(docId, displayName)
                    val folderKey = SafPaths.folderKey(relativePath)
                    if (!ScanRules.shouldInclude(folderKey, displayName, mime, null)) continue
                    val size = if (c.isNull(sizeIdx)) 0L else c.getLong(sizeIdx).coerceAtLeast(0L)
                    val modified = if (c.isNull(modifiedIdx)) {
                        0L
                    } else {
                        c.getLong(modifiedIdx).coerceAtLeast(0L)
                    }
                    out.add(
                        SafDocument(
                            documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                            folderKey = folderKey,
                            displayName = displayName,
                            mimeType = mime,
                            sizeBytes = size,
                            lastModifiedMs = modified,
                        ),
                    )
                }
            }
        }
    }

    fun readMetadata(uri: Uri): SafMetadata? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
            SafMetadata(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE),
                durationMs = duration,
            )
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
