package com.saplayer.app.data.lyrics

import com.saplayer.app.domain.LrclibProtocol
import com.saplayer.app.domain.LrclibRequestKind
import com.saplayer.app.domain.model.LyricsDebugInfo
import com.saplayer.app.domain.model.LyricsQuery
import com.saplayer.app.domain.model.OnlineLyricsCandidate
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface LrclibResult {
    val debug: LyricsDebugInfo?

    data class Found(
        val raw: String,
        val synced: Boolean,
        override val debug: LyricsDebugInfo,
    ) : LrclibResult

    data class NeedsConfirmation(
        val candidates: List<OnlineLyricsCandidate>,
        override val debug: LyricsDebugInfo,
    ) : LrclibResult

    data class NotFound(override val debug: LyricsDebugInfo?) : LrclibResult

    data class NoNetwork(override val debug: LyricsDebugInfo?) : LrclibResult

    data class Error(override val debug: LyricsDebugInfo?) : LrclibResult
}

sealed interface LrclibSearchResult {
    val debug: LyricsDebugInfo?

    data class Results(
        val candidates: List<OnlineLyricsCandidate>,
        override val debug: LyricsDebugInfo,
    ) : LrclibSearchResult

    data class NoNetwork(override val debug: LyricsDebugInfo?) : LrclibSearchResult

    data class Error(override val debug: LyricsDebugInfo?) : LrclibSearchResult
}

/** Minimal LRCLIB client built on HttpURLConnection so no new dependency is needed. */
@Singleton
class LrclibClient @Inject constructor(
    private val networkStatus: NetworkStatus,
) {

    suspend fun fetch(query: LyricsQuery, wifiOnly: Boolean): LrclibResult =
        withContext(Dispatchers.IO) {
            val plan = LrclibProtocol.buildPlan(query)
            val fallbackQuery = plan.firstOrNull()?.let { describeQuery(it.url) }
                ?: LrclibProtocol.manualSearchQuery(query.title, query.artist)
            if (!networkStatus.isConnected(wifiOnly)) {
                return@withContext LrclibResult.NoNetwork(
                    LyricsDebugInfo(query = fallbackQuery, httpCode = null, resultCount = 0),
                )
            }

            var lastDebug: LyricsDebugInfo? = null
            val looseById = LinkedHashMap<String, OnlineLyricsCandidate>()
            for (request in plan) {
                val queryText = describeQuery(request.url)
                when (val attempt = execute(request.url)) {
                    is RequestOutcome.Failed -> return@withContext LrclibResult.Error(
                        LyricsDebugInfo(query = queryText, httpCode = null, resultCount = 0),
                    )

                    is RequestOutcome.Response -> {
                        when {
                            attempt.code == HttpURLConnection.HTTP_NOT_FOUND -> {
                                lastDebug = LyricsDebugInfo(queryText, attempt.code, 0)
                            }

                            attempt.code != HttpURLConnection.HTTP_OK -> return@withContext LrclibResult.Error(
                                LyricsDebugInfo(queryText, attempt.code, 0),
                            )

                            request.kind.isGet() -> {
                                val entry = parseGetEntry(attempt.body)
                                val debug = LyricsDebugInfo(
                                    query = queryText,
                                    httpCode = attempt.code,
                                    resultCount = if (entry != null) 1 else 0,
                                )
                                lastDebug = debug
                                if (entry != null) {
                                    return@withContext LrclibResult.Found(
                                        raw = entry.lyrics,
                                        synced = entry.synced,
                                        debug = debug,
                                    )
                                }
                            }

                            else -> {
                                val payload = parseSearchPayload(attempt.body)
                                val debug = LyricsDebugInfo(
                                    query = queryText,
                                    httpCode = attempt.code,
                                    resultCount = payload.totalCount,
                                )
                                lastDebug = debug
                                val strict = LrclibProtocol.pickSearchCandidate(
                                    query,
                                    payload.candidates,
                                )
                                if (strict != null) {
                                    return@withContext LrclibResult.Found(
                                        raw = strict.lyrics,
                                        synced = strict.synced,
                                        debug = debug,
                                    )
                                }
                                LrclibProtocol.searchCandidatesWithin(
                                    query,
                                    payload.candidates,
                                    LrclibProtocol.LOOSE_DURATION_TOLERANCE_SECONDS,
                                ).forEach { candidate ->
                                    val key = candidateKey(candidate)
                                    if (!looseById.containsKey(key)) looseById[key] = candidate
                                }
                            }
                        }
                    }
                }
            }

            if (looseById.isNotEmpty()) {
                val combined = LrclibProtocol.searchCandidatesWithin(
                    query,
                    looseById.values.toList(),
                    LrclibProtocol.LOOSE_DURATION_TOLERANCE_SECONDS,
                )
                if (combined.isNotEmpty()) {
                    return@withContext LrclibResult.NeedsConfirmation(
                        candidates = combined,
                        debug = lastDebug ?: LyricsDebugInfo(fallbackQuery, null, 0),
                    )
                }
            }
            LrclibResult.NotFound(lastDebug)
        }

    suspend fun search(queryText: String, wifiOnly: Boolean): LrclibSearchResult =
        withContext(Dispatchers.IO) {
            val url = LrclibProtocol.buildSearchTextUrl(queryText)
            val queryTextDebug = describeQuery(url)
            if (!networkStatus.isConnected(wifiOnly)) {
                return@withContext LrclibSearchResult.NoNetwork(
                    LyricsDebugInfo(query = queryTextDebug, httpCode = null, resultCount = 0),
                )
            }
            when (val attempt = execute(url)) {
                is RequestOutcome.Failed -> LrclibSearchResult.Error(
                    LyricsDebugInfo(query = queryTextDebug, httpCode = null, resultCount = 0),
                )

                is RequestOutcome.Response -> when (attempt.code) {
                    HttpURLConnection.HTTP_NOT_FOUND -> LrclibSearchResult.Results(
                        candidates = emptyList(),
                        debug = LyricsDebugInfo(queryTextDebug, attempt.code, 0),
                    )

                    HttpURLConnection.HTTP_OK -> {
                        val payload = parseSearchPayload(attempt.body)
                        LrclibSearchResult.Results(
                            candidates = payload.candidates,
                            debug = LyricsDebugInfo(
                                query = queryTextDebug,
                                httpCode = attempt.code,
                                resultCount = payload.totalCount,
                            ),
                        )
                    }

                    else -> LrclibSearchResult.Error(
                        LyricsDebugInfo(queryTextDebug, attempt.code, 0),
                    )
                }
            }
        }

    private fun LrclibRequestKind.isGet(): Boolean =
        this == LrclibRequestKind.GET_WITH_ALBUM || this == LrclibRequestKind.GET_WITHOUT_ALBUM

    private fun candidateKey(candidate: OnlineLyricsCandidate): String =
        if (candidate.id != 0L) {
            "id:${candidate.id}"
        } else {
            "${candidate.title}|${candidate.artist}|${candidate.durationSeconds}"
        }

    private fun describeQuery(url: String): String =
        url.substringAfter("lrclib.net/api/", url)

    private sealed interface RequestOutcome {
        data class Response(val code: Int, val body: String) : RequestOutcome
        data object Failed : RequestOutcome
    }

    private fun execute(url: String): RequestOutcome {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            return RequestOutcome.Failed
        }
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val body = connection.inputStream.use { readLimited(it, MAX_RESPONSE_BYTES) }
                if (body == null) RequestOutcome.Failed else RequestOutcome.Response(code, body)
            } else {
                runCatching { connection.errorStream?.close() }
                RequestOutcome.Response(code, "")
            }
        } catch (e: Exception) {
            RequestOutcome.Failed
        } finally {
            connection.disconnect()
        }
    }

    private data class GetEntry(
        val lyrics: String,
        val synced: Boolean,
    )

    private fun parseGetEntry(body: String): GetEntry? = try {
        val json = JSONObject(body)
        val syncedRaw = json.optStringOrNull(KEY_SYNCED_LYRICS)
        val plainRaw = json.optStringOrNull(KEY_PLAIN_LYRICS)
        val instrumental = json.optBoolean(KEY_INSTRUMENTAL, false)
        val lyrics = LrclibProtocol.pickLyrics(syncedRaw, plainRaw, instrumental)
        if (lyrics == null) {
            null
        } else {
            GetEntry(
                lyrics = lyrics,
                synced = !instrumental && syncedRaw?.trim()?.isNotEmpty() == true,
            )
        }
    } catch (e: Exception) {
        null
    }

    private data class SearchPayload(
        val totalCount: Int,
        val candidates: List<OnlineLyricsCandidate>,
    )

    private fun parseSearchPayload(body: String): SearchPayload = try {
        val array = JSONArray(body)
        val candidates = ArrayList<OnlineLyricsCandidate>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val instrumental = item.optBoolean(KEY_INSTRUMENTAL, false)
            val syncedRaw = item.optStringOrNull(KEY_SYNCED_LYRICS)
            val plainRaw = item.optStringOrNull(KEY_PLAIN_LYRICS)
            val lyrics = LrclibProtocol.pickLyrics(syncedRaw, plainRaw, instrumental) ?: continue
            val hasSynced = !instrumental && syncedRaw?.trim()?.isNotEmpty() == true
            val duration = item.optDouble(KEY_DURATION, 0.0)
                .takeUnless { it.isNaN() || it.isInfinite() }
                ?.roundToLong()
                ?: 0L
            candidates.add(
                OnlineLyricsCandidate(
                    id = item.optLong(KEY_ID, 0L),
                    title = item.optString(KEY_TRACK_NAME).trim(),
                    artist = item.optString(KEY_ARTIST_NAME).trim(),
                    album = item.optStringOrNull(KEY_ALBUM_NAME).orEmpty(),
                    durationSeconds = duration,
                    lyrics = lyrics,
                    synced = hasSynced,
                ),
            )
        }
        SearchPayload(totalCount = array.length(), candidates = candidates)
    } catch (e: Exception) {
        SearchPayload(totalCount = 0, candidates = emptyList())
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
        const val USER_AGENT = "SaPlayer/1.0 (com.saplayer.app)"
        const val KEY_ID = "id"
        const val KEY_TRACK_NAME = "trackName"
        const val KEY_ARTIST_NAME = "artistName"
        const val KEY_ALBUM_NAME = "albumName"
        const val KEY_DURATION = "duration"
        const val KEY_INSTRUMENTAL = "instrumental"
        const val KEY_SYNCED_LYRICS = "syncedLyrics"
        const val KEY_PLAIN_LYRICS = "plainLyrics"
    }
}
