package com.saplayer.app.domain

import com.saplayer.app.domain.model.Song
import java.util.Locale

data class M3uEntry(
    val location: String,
    val durationMs: Long = 0L,
    val title: String? = null,
)

/** Pure M3U/M3U8 encoder, parser, and library matcher. */
object M3uCodec {

    fun encode(songs: List<Song>): String {
        val builder = StringBuilder("#EXTM3U\n")
        for (song in songs) {
            val durationSec = if (song.durationMs > 0L) song.durationMs / 1000L else -1L
            val display = buildString {
                song.artist?.trim()?.takeIf { it.isNotEmpty() }?.let { artist ->
                    append(artist)
                    append(" - ")
                }
                append(song.title)
            }.replace('\n', ' ')
            builder.append("#EXTINF:")
                .append(durationSec)
                .append(',')
                .append(display)
                .append('\n')
            builder.append(song.uri).append('\n')
        }
        return builder.toString()
    }

    fun parse(text: String): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        var pendingDurationMs = 0L
        var pendingTitle: String? = null
        val lines = text
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.equals("#EXTM3U", ignoreCase = true)) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val payload = line.substringAfter(':').trim()
                val commaIndex = payload.indexOf(',')
                val secondsText = if (commaIndex >= 0) {
                    payload.substring(0, commaIndex)
                } else {
                    payload
                }.trim()
                val seconds = secondsText.toLongOrNull() ?: -1L
                pendingDurationMs = if (seconds > 0L) seconds * 1000L else 0L
                pendingTitle = if (commaIndex >= 0) {
                    payload.substring(commaIndex + 1).trim().takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                continue
            }
            if (line.startsWith("#")) continue
            entries.add(
                M3uEntry(
                    location = line,
                    durationMs = pendingDurationMs,
                    title = pendingTitle,
                ),
            )
            pendingDurationMs = 0L
            pendingTitle = null
        }
        return entries
    }

    fun matchSongs(entries: List<M3uEntry>, songs: List<Song>): List<Song> {
        val byUri = songs.associateBy { it.uri }
        val byDisplayName = songs.groupBy { it.displayName.lowercase(Locale.ROOT) }
        val byRelative = songs.groupBy { relativeKey(it.folderKey, it.displayName) }
        val matched = mutableListOf<Song>()
        val usedUris = HashSet<String>()
        for (entry in entries) {
            val location = entry.location.trim()
            if (location.isEmpty()) continue
            val song = byUri[location] ?: matchByLocation(location, byRelative, byDisplayName)
            if (song != null && usedUris.add(song.uri)) {
                matched.add(song)
            }
        }
        return matched
    }

    private fun matchByLocation(
        location: String,
        byRelative: Map<String, List<Song>>,
        byDisplayName: Map<String, List<Song>>,
    ): Song? {
        val path = location
            .substringBefore('?')
            .substringBefore('#')
            .replace('\\', '/')
            .lowercase(Locale.ROOT)
        val trimmed = path.trimStart('/')
        byRelative[trimmed]?.firstOrNull()?.let { return it }
        byRelative[path]?.firstOrNull()?.let { return it }
        for ((key, candidates) in byRelative) {
            if (trimmed == key || trimmed.endsWith("/$key")) {
                return candidates.firstOrNull()
            }
        }
        val baseName = path.substringAfterLast('/').trim()
        if (baseName.isNotEmpty()) {
            return byDisplayName[baseName]?.firstOrNull()
        }
        return null
    }

    private fun relativeKey(folderKey: String, displayName: String): String {
        val folder = folderKey.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
        val file = displayName.trim().lowercase(Locale.ROOT)
        return if (folder.isEmpty()) file else "$folder/$file"
    }
}
