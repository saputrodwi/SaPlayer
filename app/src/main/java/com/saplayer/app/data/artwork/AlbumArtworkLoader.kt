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
import kotlin.math.min

/**
 * Single loader/cache for every album cover surface (library, mini player, Now Playing, rich
 * notification, and home-screen widgets). Sources are tried in order: an embedded audio tag,
 * then a sidecar `cover.jpg`/`folder.jpg` in the same folder (SAF tree or MediaStore). Cached
 * thumbnails preserve the source aspect ratio, scaled so the longest edge is at most 512 px,
 * and are written under `cacheDir/album_artwork`; display surfaces center-crop to square at
 * draw time so 16:9 or portrait covers never show letterbox bars. Missing covers are negatively
 * cached in memory so repeated rows do not keep probing. All IO runs on [Dispatchers.IO].
 */
@Singleton
class AlbumArtworkLoader @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** A ready-to-render square cover and its disk cache path (empty when caching failed). */
    data class Artwork(
        val bitmap: Bitmap,
        val cachePath: String,
    )

    sealed interface Lookup {
        data class Ready(val artwork: Artwork) : Lookup
        data object Missing : Lookup
        data object NotLoaded : Lookup
    }

    private sealed interface CacheEntry {
        data class Ready(val artwork: Artwork) : CacheEntry
        data object Missing : CacheEntry
    }

    private val artworkDir = File(context.cacheDir, CACHE_DIR_NAME)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Artwork?>>()
    private val memoryCache = object : LruCache<String, CacheEntry>(MEMORY_CACHE_KB) {
        override fun sizeOf(key: String, value: CacheEntry): Int = when (value) {
            is CacheEntry.Ready -> (value.artwork.bitmap.byteCount / 1024).coerceAtLeast(1)
            CacheEntry.Missing -> 1
        }
    }

    /** Memory-only lookup; never performs IO and is safe to call from the main thread. */
    fun lookup(ref: ArtworkRef): Lookup {
        if (ref.uri.isBlank()) return Lookup.Missing
        return when (val cached = memoryCache.get(ref.cacheKey)) {
            is CacheEntry.Ready -> Lookup.Ready(cached.artwork)
            CacheEntry.Missing -> Lookup.Missing
            null -> Lookup.NotLoaded
        }
    }

    suspend fun load(ref: ArtworkRef): Bitmap? = loadArtwork(ref)?.bitmap

    suspend fun loadArtwork(ref: ArtworkRef): Artwork? = withContext(Dispatchers.IO) {
        if (ref.uri.isBlank()) return@withContext null
        val key = ref.cacheKey
        when (val cached = memoryCache.get(key)) {
            is CacheEntry.Ready -> return@withContext cached.artwork
            CacheEntry.Missing -> return@withContext null
            null -> Unit
        }
        val task = CompletableDeferred<Artwork?>()
        val existing = inFlight.putIfAbsent(key, task)
        if (existing != null) {
            return@withContext try {
                existing.await()
            } catch (e: CancellationException) {
                null
            }
        }
        try {
            val artwork = loadUncached(ref, key)
            if (artwork != null) {
                memoryCache.put(key, CacheEntry.Ready(artwork))
            } else {
                memoryCache.put(key, CacheEntry.Missing)
            }
            inFlight.remove(key, task)
            task.complete(artwork)
            artwork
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

    private fun loadUncached(ref: ArtworkRef, key: String): Artwork? {
        val file = cacheFile(key)
        if (file.isFile && file.length() > 0L) {
            val cached = decodeFileScaled(file)?.let { scaledCover(it, MAX_ARTWORK_PX) }
            if (cached != null) return Artwork(cached, file.absolutePath)
            file.delete()
        }
        val uri = Uri.parse(ref.uri)
        val decoded = decodeEmbeddedPicture(uri) ?: decodeSidecar(ref, uri) ?: return null
        val thumbnail = scaledCover(decoded, MAX_ARTWORK_PX)
        val cached = writeCacheFile(file, thumbnail)
        return Artwork(thumbnail, if (cached) file.absolutePath else "")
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
            }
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

    private fun scaledCover(bitmap: Bitmap, maxPx: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = maxOf(width, height)
        if (longest <= 0 || longest <= maxPx) return bitmap
        val scale = maxPx.toFloat() / longest
        val scaledWidth = (width * scale + 0.5f).toInt().coerceAtLeast(1)
        val scaledHeight = (height * scale + 0.5f).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
    }

    private fun cacheFile(key: String): File = File(artworkDir, "${sha256(key)}.jpg")

    private fun writeCacheFile(file: File, bitmap: Bitmap): Boolean {
        try {
            if (!artworkDir.isDirectory && !artworkDir.mkdirs()) return false
            val temp = File(artworkDir, "${file.name}.tmp")
            val written = FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, CACHE_QUALITY, output)
            }
            if (!written) {
                temp.delete()
                return false
            }
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                temp.delete()
                return false
            }
            pruneOldFiles(keep = file)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "Could not cache album artwork", e)
            return false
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
        /**
         * Decodes the shared square cache file for widget rendering, center-cropping defensively
         * in case an older non-square cache entry is still on disk. Call off the main thread.
         */
        fun decodeCachedArtwork(path: String?): Bitmap? {
            if (path.isNullOrBlank()) return null
            val file = File(path)
            if (!file.isFile || file.length() <= 0L) return null
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                val options = BitmapFactory.Options().apply {
                    inSampleSize = widgetSampleSize(bounds.outWidth, bounds.outHeight, WIDGET_ARTWORK_PX)
                }
                BitmapFactory.decodeFile(file.absolutePath, options)
                    ?.let { widgetSquare(it, WIDGET_ARTWORK_PX) }
            } catch (e: Exception) {
                null
            }
        }

        private fun widgetSampleSize(width: Int, height: Int, maxPx: Int): Int {
            var sample = 1
            while (width / (sample * 2) >= maxPx || height / (sample * 2) >= maxPx) {
                sample *= 2
            }
            return sample
        }

        private fun widgetSquare(bitmap: Bitmap, maxPx: Int): Bitmap {
            val side = min(bitmap.width, bitmap.height)
            if (side <= 0) return bitmap
            val cropped = if (bitmap.width == side && bitmap.height == side) {
                bitmap
            } else {
                Bitmap.createBitmap(
                    bitmap,
                    (bitmap.width - side) / 2,
                    (bitmap.height - side) / 2,
                    side,
                    side,
                )
            }
            if (side <= maxPx) return cropped
            return Bitmap.createScaledBitmap(cropped, maxPx, maxPx, true)
        }

        private const val TAG = "AlbumArtwork"
        private const val CACHE_DIR_NAME = "album_artwork"
        private const val MEMORY_CACHE_KB = 24 * 1024
        private const val MAX_ARTWORK_PX = 512
        private const val MAX_CACHE_FILES = 240
        private const val CACHE_QUALITY = 88
        private const val HEX = "0123456789abcdef"
        private const val WIDGET_ARTWORK_PX = 256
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
