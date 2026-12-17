package com.saplayer.app.data.lyrics

import com.saplayer.app.domain.LrclibProtocol
import com.saplayer.app.domain.model.LyricsQuery
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface LrclibResult {
    data class Found(val raw: String) : LrclibResult
    data object NotFound : LrclibResult
    data object NoNetwork : LrclibResult
    data object Error : LrclibResult
}

/** Minimal LRCLIB client built on HttpURLConnection so no new dependency is needed. */
@Singleton
class LrclibClient @Inject constructor(
    private val networkStatus: NetworkStatus,
) {

    suspend fun fetch(query: LyricsQuery, wifiOnly: Boolean): LrclibResult =
        withContext(Dispatchers.IO) {
            if (!networkStatus.isConnected(wifiOnly)) return@withContext LrclibResult.NoNetwork
            val connection = try {
                URL(LrclibProtocol.buildGetUrl(query)).openConnection() as HttpURLConnection
            } catch (e: Exception) {
                return@withContext LrclibResult.Error
            }
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", USER_AGENT)
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> parse(connection.inputStream)
                    HttpURLConnection.HTTP_NOT_FOUND -> LrclibResult.NotFound
                    else -> LrclibResult.Error
                }
            } catch (e: Exception) {
                LrclibResult.Error
            } finally {
                connection.disconnect()
            }
        }

    private fun parse(input: InputStream): LrclibResult = try {
        val body = input.use { readLimited(it, MAX_RESPONSE_BYTES) }
        if (body == null) {
            LrclibResult.Error
        } else {
            val json = JSONObject(body)
            val picked = LrclibProtocol.pickLyrics(
                synced = json.optStringOrNull(KEY_SYNCED_LYRICS),
                plain = json.optStringOrNull(KEY_PLAIN_LYRICS),
                instrumental = json.optBoolean(KEY_INSTRUMENTAL, false),
            )
            if (picked == null) LrclibResult.NotFound else LrclibResult.Found(picked)
        }
    } catch (e: Exception) {
        LrclibResult.Error
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun readLimited(input: InputStream, limit: Int): String? {
        val buffer = ByteArray(READ_BUFFER_BYTES)
        val output = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_RESPONSE_BYTES = 512 * 1024
        const val READ_BUFFER_BYTES = 8 * 1024
        const val USER_AGENT = "SaPlayer/1.0 (https://github.com/saputrodwi/SaPlayer)"
        const val KEY_INSTRUMENTAL = "instrumental"
        const val KEY_SYNCED_LYRICS = "syncedLyrics"
        const val KEY_PLAIN_LYRICS = "plainLyrics"
    }
}
