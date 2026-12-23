package com.saplayer.app.player

import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import androidx.media3.common.MediaMetadata
import com.saplayer.app.data.artwork.AlbumArtworkLoader
import com.saplayer.app.data.artwork.ArtworkMetadata
import com.saplayer.app.domain.NotificationThemeRules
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
 * Metadata-facing adapter for the rich notification and home-screen widgets (M6). All cover
 * decoding, square center-cropping, disk caching, and memory caching go through the shared
 * [AlbumArtworkLoader], using the same [com.saplayer.app.domain.model.ArtworkRef.cacheKey] as
 * the library and Now Playing UI. This class only resolves the metadata's artwork reference,
 * computes the dominant accent color, and delivers callbacks on the main thread.
 */
@Singleton
class NotificationArtworkLoader @Inject constructor(
    private val albumArtworkLoader: AlbumArtworkLoader,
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val inFlight = ConcurrentHashMap<String, MutableList<(Artwork?) -> Unit>>()
    private val accentCache = LruCache<String, Long>(ACCENT_CACHE_ENTRIES)

    /** Stable cache key for the artwork source attached to [metadata] and [localUri]. */
    fun sourceKey(metadata: MediaMetadata, localUri: Uri?): String? =
        ArtworkMetadata.refFrom(metadata, localUri)?.cacheKey

    /** Memory-only lookup; never performs IO and is safe to call from the main thread. */
    fun lookup(metadata: MediaMetadata, localUri: Uri?): Lookup {
        val ref = ArtworkMetadata.refFrom(metadata, localUri) ?: return Lookup.Missing
        return when (val cached = albumArtworkLoader.lookup(ref)) {
            is AlbumArtworkLoader.Lookup.Ready ->
                Lookup.Ready(toArtwork(ref.cacheKey, cached.artwork))
            AlbumArtworkLoader.Lookup.Missing -> Lookup.Missing
            AlbumArtworkLoader.Lookup.NotLoaded -> Lookup.NotLoaded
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
        val ref = ArtworkMetadata.refFrom(metadata, localUri)
        if (ref == null) {
            mainHandler.post { onLoaded(null) }
            return
        }
        val key = ref.cacheKey
        when (val cached = albumArtworkLoader.lookup(ref)) {
            is AlbumArtworkLoader.Lookup.Ready -> {
                mainHandler.post { onLoaded(toArtwork(key, cached.artwork)) }
                return
            }
            AlbumArtworkLoader.Lookup.Missing -> {
                mainHandler.post { onLoaded(null) }
                return
            }
            AlbumArtworkLoader.Lookup.NotLoaded -> Unit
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
        scope.launch {
            val artwork = try {
                albumArtworkLoader.loadArtwork(ref)?.let { toArtwork(key, it) }
            } catch (e: Exception) {
                Log.w(TAG, "Could not load notification artwork", e)
                null
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "Out of memory loading notification artwork", e)
                null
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

    private fun toArtwork(key: String, loaded: AlbumArtworkLoader.Artwork): Artwork = Artwork(
        bitmap = loaded.bitmap,
        accentColor = accentFor(key, loaded.bitmap),
        cachePath = loaded.cachePath,
    )

    private fun accentFor(key: String, bitmap: Bitmap): Long? {
        accentCache.get(key)?.let { cached ->
            return cached.takeIf { it != NO_ACCENT }
        }
        val accent = dominantAccent(bitmap)
        accentCache.put(key, accent ?: NO_ACCENT)
        return accent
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

    companion object {
        private const val TAG = "NotificationArtwork"
        private const val ACCENT_CACHE_ENTRIES = 256
        private const val NO_ACCENT = -1L
    }
}
