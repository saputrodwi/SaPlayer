package com.saplayer.app.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import androidx.media3.common.MediaMetadata
import com.saplayer.app.domain.NotificationThemeRules
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * Loads real cover art for the rich notification and home-screen widgets (M6).
 *
 * Sources are tried in order: [MediaMetadata.artworkUri], [MediaMetadata.artworkData], then the
 * embedded picture of the local media item. Extraction, scaling (max 256 px), disk caching under
 * `cacheDir/notification_artwork`, dominant-color sampling, and negative caching all run on the IO
 * dispatcher; callbacks are always delivered on the main thread. Concurrent callers for the same
 * artwork key share one in-flight load.
 */
@Singleton
class NotificationArtworkLoader @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {

    data class Artwork(
        val bitmap: Bitmap,
        val accentColor: Long?,
        val cachePath: String,
    )

    sealed interface Lookup {
        data class Ready(val artwork: Artwork) : Lookup
        data object Missing : Lookup
        data object NotLoaded : Lookup
    }

    private sealed interface CacheValue
    private data class CachedArtwork(val artwork: Artwork) : CacheValue
    private data object MissingArtwork : CacheValue

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artworkDir = File(appContext.cacheDir, CACHE_DIR_NAME)
    private val inFlight = ConcurrentHashMap<String, MutableList<(Artwork?) -> Unit>>()
    private val memoryCache = object : LruCache<String, CacheValue>(MEMORY_CACHE_KB) {
        override fun sizeOf(key: String, value: CacheValue): Int = when (value) {
            is CachedArtwork -> (value.artwork.bitmap.byteCount / 1024).coerceAtLeast(1)
            MissingArtwork -> 1
        }
    }

    /** Stable cache key for the artwork source attached to [metadata] and [localUri]. */
    fun sourceKey(metadata: MediaMetadata, localUri: Uri?): String? {
        metadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }?.let { return "uri:$it" }
        metadata.artworkData?.takeIf { it.isNotEmpty() }?.let { data ->
            return "data:${data.size}:${data.contentHashCode()}"
        }
        val local = localUri?.toString()?.takeIf { it.isNotBlank() } ?: return null
        return "local:$local"
    }

    /** Memory-only lookup; never performs IO and is safe to call from the main thread. */
    fun lookup(metadata: MediaMetadata, localUri: Uri?): Lookup {
        val key = sourceKey(metadata, localUri) ?: return Lookup.Missing
        return when (val value = memoryCache.get(key)) {
            is CachedArtwork -> Lookup.Ready(value.artwork)
            MissingArtwork -> Lookup.Missing
            null -> Lookup.NotLoaded
        }
    }

    /**
     * Loads artwork for [metadata]/[localUri] or joins the in-flight request for the same source.
     * [onLoaded] receives `null` when no artwork exists, and is always invoked on the main thread.
     */
    fun load(
        metadata: MediaMetadata,
        localUri: Uri?,
        onLoaded: (Artwork?) -> Unit,
    ) {
        val key = sourceKey(metadata, localUri)
        if (key == null) {
            mainHandler.post { onLoaded(null) }
            return
        }
        when (val cached = memoryCache.get(key)) {
            is CachedArtwork -> {
                mainHandler.post { onLoaded(cached.artwork) }
                return
            }
            MissingArtwork -> {
                mainHandler.post { onLoaded(null) }
                return
            }
            null -> Unit
        }
        val started = synchronized(inFlight) {
            val existing = inFlight[key]
            if (existing != null) {
                existing.add(onLoaded)
                false
            } else {
                inFlight[key] = mutableListOf(onLoaded)
                true
            }
        }
        if (!started) return
        val artworkUri = metadata.artworkUri
        val artworkData = metadata.artworkData?.copyOf()
        scope.launch {
            val artwork = try {
                loadArtwork(key, artworkUri, artworkData, localUri)
            } catch (e: Exception) {
                Log.w(TAG, "Could not load notification artwork", e)
                null
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "Out of memory loading notification artwork", e)
                null
            }
            if (artwork != null) {
                memoryCache.put(key, CachedArtwork(artwork))
            } else {
                memoryCache.put(key, MissingArtwork)
            }
            val callbacks = synchronized(inFlight) { inFlight.remove(key) }.orEmpty()
            mainHandler.post {
                callbacks.forEach { callback ->
                    try {
                        callback(artwork)
                    } catch (e: Exception) {
                        Log.w(TAG, "Artwork callback failed", e)
                    }
                }
            }
        }
    }

    private fun loadArtwork(
        key: String,
        artworkUri: Uri?,
        artworkData: ByteArray?,
        localUri: Uri?,
    ): Artwork? {
        val file = cacheFile(key)
        var bitmap: Bitmap? = null
        var accent: Long? = null
        if (file.isFile && file.length() > 0L) {
            bitmap = decodeScaledFile(file)
            if (bitmap != null) {
                accent = dominantAccent(bitmap)
            } else {
                file.delete()
            }
        }
        if (bitmap == null) {
            val decoded = decodeFromSources(artworkUri, artworkData, localUri) ?: return null
            val scaled = scaleToMax(decoded, MAX_ARTWORK_PX)
            bitmap = scaled
            accent = dominantAccent(scaled)
            writeCacheFile(file, scaled)
        }
        val finalBitmap = bitmap ?: return null
        return Artwork(
            bitmap = finalBitmap,
            accentColor = accent,
            cachePath = if (file.isFile && file.length() > 0L) file.absolutePath else "",
        )
    }

    private fun decodeFromSources(
        artworkUri: Uri?,
        artworkData: ByteArray?,
        localUri: Uri?,
    ): Bitmap? {
        if (artworkUri != null && isLocalUri(artworkUri)) {
            decodeLocalUri(artworkUri)?.let { return it }
        }
        if (artworkData != null && artworkData.isNotEmpty()) {
            decodeScaledBytes(artworkData)?.let { return it }
        }
        return decodeEmbeddedPicture(localUri)
    }

    private fun isLocalUri(uri: Uri): Boolean = when (uri.scheme?.lowercase()) {
        "content", "file", "android.resource" -> true
        else -> false
    }

    private fun decodeLocalUri(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_PX)
            }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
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

    private fun decodeEmbeddedPicture(localUri: Uri?): Bitmap? {
        if (localUri == null) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, localUri)
            val bytes = retriever.embeddedPicture ?: return null
            decodeScaledBytes(bytes)
        } catch (e: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // Ignore release failures.
            }
        }
    }

    private fun decodeScaledFile(file: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_PX)
            }
            BitmapFactory.decodeFile(file.absolutePath, options)?.let {
                scaleToMax(it, MAX_ARTWORK_PX)
            }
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

    private fun dominantAccent(bitmap: Bitmap): Long? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val columns = min(16, width)
        val rows = min(16, height)
        val pixels = IntArray(columns * rows)
        var index = 0
        for (row in 0 until rows) {
            val y = (row * (height - 1) / max(1, rows - 1)).coerceIn(0, height - 1)
            for (column in 0 until columns) {
                val x = (column * (width - 1) / max(1, columns - 1)).coerceIn(0, width - 1)
                pixels[index++] = bitmap.getPixel(x, y)
            }
        }
        val accent = NotificationThemeRules.dominantAccent(pixels, NO_ACCENT)
        return accent.takeIf { it != NO_ACCENT }
    }

    private fun cacheFile(key: String): File = File(artworkDir, "${sha256(key)}.png")

    private fun writeCacheFile(file: File, bitmap: Bitmap) {
        try {
            if (!artworkDir.isDirectory && !artworkDir.mkdirs()) return
            val temp = File(artworkDir, "${file.name}.tmp")
            val written = FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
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
            Log.w(TAG, "Could not cache notification artwork", e)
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
        private const val TAG = "NotificationArtwork"
        private const val CACHE_DIR_NAME = "notification_artwork"
        private const val MEMORY_CACHE_KB = 16 * 1024
        private const val MAX_ARTWORK_PX = 256
        private const val MAX_CACHE_FILES = 120
        private const val NO_ACCENT = -1L
        private const val HEX = "0123456789abcdef"

        /**
         * Decodes a cached artwork file for widget rendering. Call off the main thread; the file is
         * already scaled to at most 256 px by the loader.
         */
        fun decodeCachedArtwork(path: String?): Bitmap? {
            if (path.isNullOrBlank()) return null
            val file = File(path)
            if (!file.isFile || file.length() <= 0L) return null
            return try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= MAX_ARTWORK_PX ||
                    bounds.outHeight / (sample * 2) >= MAX_ARTWORK_PX
                ) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, options)
            } catch (e: Exception) {
                null
            }
        }
    }
}
