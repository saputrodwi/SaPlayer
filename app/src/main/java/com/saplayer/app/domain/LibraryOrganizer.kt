package com.saplayer.app.domain

import com.saplayer.app.domain.model.AlbumSummary
import com.saplayer.app.domain.model.ArtistSummary
import com.saplayer.app.domain.model.toArtworkRef
import com.saplayer.app.domain.model.FolderNode
import com.saplayer.app.domain.model.Song
import java.util.Locale

object LibraryOrganizer {

    fun filterSongs(songs: List<Song>, query: String): List<Song> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return songs
        return songs.filter { song ->
            song.title.lowercase(Locale.ROOT).contains(needle) ||
                song.artist?.lowercase(Locale.ROOT)?.contains(needle) == true ||
                song.album?.lowercase(Locale.ROOT)?.contains(needle) == true ||
                song.folderKey.lowercase(Locale.ROOT).contains(needle) ||
                song.displayName.lowercase(Locale.ROOT).contains(needle)
        }
    }

    fun albumKey(song: Song): String = song.album?.trim().orEmpty().lowercase(Locale.ROOT)

    fun artistKey(song: Song): String = song.artist?.trim().orEmpty().lowercase(Locale.ROOT)

    fun groupAlbums(songs: List<Song>): List<AlbumSummary> {
        return songs.groupBy(::albumKey).map { (key, group) ->
            val distinctArtists = group
                .mapNotNull { it.artist?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()
            AlbumSummary(
                key = key,
                title = group.first().album?.trim().orEmpty(),
                artist = distinctArtists.singleOrNull(),
                songCount = group.size,
                durationMs = group.sumOf { it.durationMs },
                artworkRef = group.firstOrNull { song ->
                    song.album?.isNotBlank() == true
                }?.toArtworkRef() ?: group.firstOrNull()?.toArtworkRef(),
            )
        }.sortedWith(
            compareBy<AlbumSummary> { it.title.lowercase(Locale.ROOT) }
                .thenBy { it.artist?.lowercase(Locale.ROOT).orEmpty() },
        )
    }

    fun groupArtists(songs: List<Song>): List<ArtistSummary> {
        return songs.groupBy(::artistKey).map { (key, group) ->
            val albumKeys = group.map(::albumKey).filter { it.isNotEmpty() }.toSet()
            ArtistSummary(
                key = key,
                name = group.first().artist?.trim().orEmpty(),
                songCount = group.size,
                albumCount = albumKeys.size,
            )
        }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    fun buildFolderTree(songs: List<Song>): List<FolderNode> {
        val roots = linkedMapOf<String, MutableFolder>()
        for (song in songs) {
            val segments = song.folderKey.split('/').filter { it.isNotEmpty() }
            if (segments.isEmpty()) {
                val root = roots.getOrPut(ROOT_KEY) {
                    MutableFolder(name = "", path = "", depth = 0)
                }
                root.directCount += 1
                continue
            }
            var currentChildren: MutableMap<String, MutableFolder> = roots
            var parentPath = ""
            var node: MutableFolder? = null
            for ((index, segment) in segments.withIndex()) {
                val path = if (parentPath.isEmpty()) segment else "$parentPath/$segment"
                val folder = currentChildren[path] ?: MutableFolder(
                    name = segment,
                    path = path,
                    depth = index,
                ).also { currentChildren[path] = it }
                node = folder
                currentChildren = folder.children
                parentPath = path
            }
            node?.let { it.directCount += 1 }
        }

        val totals = HashMap<String, Int>()
        fun computeTotal(folder: MutableFolder): Int {
            var total = folder.directCount
            for (child in folder.children.values) {
                total += computeTotal(child)
            }
            totals[folder.path] = total
            return total
        }

        val result = mutableListOf<FolderNode>()
        fun emit(folder: MutableFolder) {
            result.add(
                FolderNode(
                    name = folder.name,
                    path = folder.path,
                    depth = folder.depth,
                    directSongCount = folder.directCount,
                    totalSongCount = totals[folder.path] ?: folder.directCount,
                ),
            )
            folder.children.values
                .sortedBy { it.name.lowercase(Locale.ROOT) }
                .forEach(::emit)
        }

        roots.values
            .sortedWith(
                compareBy<MutableFolder> { if (it.path.isEmpty()) 0 else 1 }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            .forEach { root ->
                computeTotal(root)
                emit(root)
            }
        return result
    }

    fun songsInAlbum(songs: List<Song>, key: String): List<Song> =
        songs.filter { albumKey(it) == key }

    fun songsInArtist(songs: List<Song>, key: String): List<Song> =
        songs.filter { artistKey(it) == key }

    fun songsInFolder(songs: List<Song>, path: String): List<Song> =
        if (path.isEmpty()) {
            songs.filter { it.folderKey.isEmpty() }
        } else {
            songs.filter { it.folderKey == path || it.folderKey.startsWith("$path/") }
        }

    private const val ROOT_KEY = ""
}

private class MutableFolder(
    val name: String,
    val path: String,
    val depth: Int,
    val children: MutableMap<String, MutableFolder> = linkedMapOf(),
    var directCount: Int = 0,
)
