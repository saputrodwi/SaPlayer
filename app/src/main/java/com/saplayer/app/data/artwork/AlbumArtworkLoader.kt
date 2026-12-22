package com.saplayer.app.data.artwork

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import com.saplayer.app.domain.model.ArtworkRef
import com.saplayer.app.domain.model.SongSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Loads album covers for the library and Now Playing from, in order: an embedded audio tag,
 * a sidecar `cover.jpg`/`folder.jpg` in the same folder (SAF tree or MediaStore), with a memory
 * and disk cache under `cacheDir/album_artwork`. Missing covers are negatively cached in memory
 * so repeated rows do not keep probing the file. All IO runs on [Dispatchers.IO].
 */
@Singleton
class AlbumArtworkLoader @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private sealed interface CacheEntry {
        data class Ready(val bitmap: Bitmap) : CacheEntry
        data object Missing : CacheEntry
    }

    private val artworkDir = File(context.cacheDir, CACHE_DIR_NAME)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val memoryCache = object : LruCache<String, CacheEntry>(MEMORY_CACHE_KB) {
        override fun sizeOf(key: String, value: CacheEntry): Int = when (value) {
            is CacheEntry.Ready -> (value.bitmap.byteCount / 1024).coerceAtLeast(1)
            CacheEntry.Missing -> 1
        }
    }

    suspend fun load(ref: ArtworkRef): Bitmap? = withContext(Dispatchers.IO) {
        if (ref.uri.isBlank()) return@withContext null
        val key = ref.cacheKey
        when (val cached = memoryCache.get(key)) {
            is CacheEntry.Ready -> return@withContext cached.bitmap
            CacheEntry.Missing -> return@withContext null
            null -> Unit
        }
        val task = CompletableDeferred<Bitmap?>()
        val existing = inFlight.putIfAbsent(key, task)
        if (existing != null) {
            return@withContext try {
                existing.await()
            } catch (e: CancellationException) {
                null
            }
        }
        try {
            val bitmap = loadUncached(ref, key)
            if (bitmap != null) {
                memoryCache.put(key, CacheEntry.Ready(bitmap))
            } else {
                memoryCache.put(key, CacheEntry.Missing)
            }
            inFlight.remove(key, task)
            task.complete(bitmap)
            bitmap
        } catch (e: Throwable) {
            inFlight.remove(key, task)
            if (e is CancellationException) {
                task.cancel(e)
                throw e
            }
            Log.w(TAG, "Could not load album artwork", e)
            memoryCache.put(key, CacheEntry.Missing)
            task.complete(null)
            null
        }
    }

    private fun loadUncached(ref: ArtworkRef, key: String): Bitmap? {
        val file = cacheFile(key)
        if (file.isFile && file.length() > 0L) {
            val cached = decodeFileScaled(file)
            if (cached != null) return cached
            file.delete()
        }
        val uri = Uri.parse(ref.uri)
        val decoded = decodeEmbeddedPicture(uri) ?: decodeSidecar(ref, uri) ?: return null
        val scaled = scaleToMax(decoded, MAX_ARTWORK_PX)
        writeCacheFile(file, scaled)
        return scaled
    }

    private fun decodeEmbeddedPicture(uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            decodeScaledBytes(bytes)
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSidecar(ref: ArtworkRef, uri: Uri): Bitmap? {
        if (isDocumentUri(uri)) {
            decodeSafSidecar(uri)?.let { return it }
        }
        if (ref.source == SongSource.SAF) return null
        return decodeMediaStoreSidecar(ref)
    }

    private fun isDocumentUri(uri: Uri): Boolean =
        try {
            DocumentsContract.isDocumentUri(context, uri)
        } catch (e: Exception) {
            false
        }

    private fun decodeSafSidecar(uri: Uri): Bitmap? {
        return try {
            val authority = uri.authority ?: return null
            val treeDocId = DocumentsContract.getTreeDocumentId(uri)
            val docId = DocumentsContract.getDocumentId(uri) ?: return null
            val slash = docId.lastIndexOf('/')
            val parentDocId = if (slash > 0) docId.substring(0, slash) else treeDocId
            val treeUri = DocumentsContract.buildTreeDocumentUri(authority, treeDocId)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            )
            val siblings = HashMap<String, String>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                )
                val nameIdx = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                )
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)
                        ?.trim()
                        ?.lowercase(Locale.ROOT)
                        ?: continue
                    if (name in COVER_NAMES && name !in siblings) {
                        val siblingId = cursor.getString(idIdx) ?: continue
                        siblings[name] = siblingId
                    }
                }
            }
            for (name in COVER_NAMES) {
                val siblingId = siblings[name] ?: continue
                val coverUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, siblingId)
                decodeLocalUri(coverUri)?.let { return it }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeMediaStoreSidecar(ref: ArtworkRef): Bitmap? {
        val folder = ref.folderKey.replace('\\', '/').trim().trim('/')
        if (folder.isEmpty()) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                decodeMediaStoreSidecarQ(folder)
            } else {
                decodeMediaStoreSidecarLegacy(folder)
            }
        } catch (e: SecurityException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeMediaStoreSidecarQ(folder: String): Bitmap? {
        val relativePath = "$folder/"
        val placeholders = COVER_NAMES.joinToString(",") { "?" }
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
            "LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) IN ($placeholders)"
        val args = arrayOf(relativePath, *COVER_NAMES.toTypedArray())
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
        )
        val sortOrder = "CASE LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) " +
            "WHEN 'cover.jpg' THEN 0 WHEN 'folder.jpg' THEN 1 " +
            "WHEN 'cover.jpeg' THEN 2 WHEN 'folder.jpeg' THEN 3 " +
            "WHEN 'cover.png' THEN 4 ELSE 5 END"
        for (volume in MediaStore.getExternalVolumeNames(context)) {
            val collection = MediaStore.Images.Media.getContentUri(volume)
            val coverUri = firstMatchingImageUri(
                collection = collection,
                projection = projection,
                selection = selection,
                args = args,
                sortOrder = sortOrder,
            ) ?: continue
            decodeLocalUri(coverUri)?.let { return it }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun decodeMediaStoreSidecarLegacy(folder: String): Bitmap? {
        val placeholders = COVER_NAMES.joinToString(",") { "?" }
        val selection = "LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) IN ($placeholders)"
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
        )
        val sortOrder = "CASE LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) " +
            "WHEN 'cover.jpg' THEN 0 WHEN 'folder.jpg' THEN 1 " +
            "WHEN 'cover.jpeg' THEN 2 WHEN 'folder.jpeg' THEN 3 " +
            "WHEN 'cover.png' THEN 4 ELSE 5 END"
        val normalizedFolder = folder.lowercase(Locale.ROOT)
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        context.contentResolver.query(
            collection,
            projection,
            selection,
            COVER_NAMES.toTypedArray(),
            sortOrder,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val dataIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
            while (cursor.moveToNext()) {
                val data = cursor.getString(dataIdx) ?: continue
                val parent = data.replace('\\', '/').substringBeforeLast('/', "")
                    .lowercase(Locale.ROOT)
                if (parent != normalizedFolder && !parent.endsWith("/$normalizedFolder")) continue
                val coverUri = ContentUris.withAppendedId(collection, cursor.getLong(idIdx))
                decodeLocalUri(coverUri)?.let { return it }
            }
        }
        return null
    }

    private fun firstMatchingImageUri(
        collection: Uri,
        projection: Array<String>,
        selection: String,
        args: Array<String>,
        sortOrder: String,
    ): Uri? {
        context.contentResolver.query(
            collection,
            projection,
            selection,
            args,
            sortOrder,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                if (idIdx >= 0) {
                    return ContentUris.withAppendedId(collection, cursor.getLong(idIdx))
                }
            }
        }
        return null
    }

    private fun decodeLocalUri(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_PX)
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }?.let { scaleToMax(it, MAX_ARTWORK_PX) }
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeScaledBytes(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_PX)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?.let { scaleToMax(it, MAX_ARTWORK_PX) }
    }

    private fun decodeFileScaled(file: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_PX)
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
                ?.let { scaleToMax(it, MAX_ARTWORK_PX) }
        } catch (e: Exception) {
            null
        }
    }

    private fun sampleSize(width: Int, height: Int, maxPx: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= maxPx || height / (sample * 2) >= maxPx) {
            sample *= 2
        }
        return sample
    }

    private fun scaleToMax(bitmap: Bitmap, maxPx: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxPx) return bitmap
        val scale = maxPx.toFloat() / longest.toFloat()
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private fun cacheFile(key: String): File = File(artworkDir, "${sha256(key)}.jpg")

    private fun writeCacheFile(file: File, bitmap: Bitmap) {
        try {
            if (!artworkDir.isDirectory && !artworkDir.mkdirs()) return
            val temp = File(artworkDir, "${file.name}.tmp")
            val written = FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, CACHE_QUALITY, output)
            }
            if (!written) {
                temp.delete()
                return
            }
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                temp.delete()
                return
            }
            pruneOldFiles(keep = file)
        } catch (e: Exception) {
            Log.w(TAG, "Could not cache album artwork", e)
        }
    }

    private fun pruneOldFiles(keep: File) {
        try {
            val files = artworkDir.listFiles { file -> file.isFile && file != keep } ?: return
            if (files.size <= MAX_CACHE_FILES - 1) return
            files.sortedBy { it.lastModified() }
                .take(files.size - (MAX_CACHE_FILES - 1))
                .forEach { it.delete() }
        } catch (e: Exception) {
            // Best-effort cache pruning.
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        val builder = StringBuilder(digest.size * 2)
        for (byte in digest) {
            builder.append(HEX[(byte.toInt() ushr 4) and 0x0F])
            builder.append(HEX[byte.toInt() and 0x0F])
        }
        return builder.toString()
    }

    companion object {
        private const val TAG = "AlbumArtwork"
        private const val CACHE_DIR_NAME = "album_artwork"
        private const val MEMORY_CACHE_KB = 24 * 1024
        private const val MAX_ARTWORK_PX = 512
        private const val MAX_CACHE_FILES = 240
        private const val CACHE_QUALITY = 88
        private const val HEX = "0123456789abcdef"
        private val COVER_NAMES = listOf(
            "cover.jpg",
            "folder.jpg",
            "cover.jpeg",
            "folder.jpeg",
            "cover.png",
            "folder.png",
        )
    }
}
