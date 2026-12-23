package com.saplayer.app.domain

import com.saplayer.app.domain.model.AlbumSummary
import com.saplayer.app.domain.model.ArtistSummary
import com.saplayer.app.domain.model.toArtworkRef
import com.saplayer.app.domain.model.FolderNode
import com.saplayer.app.domain.model.GenreSummary
import com.saplayer.app.domain.model.LibraryFilter
import com.saplayer.app.domain.model.Song
import com.saplayer.app.domain.model.SongSortField
import java.util.Locale

object LibraryOrganizer {

    fun filterSongs(songs: List<Song>, query: String): List<Song> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return songs
        return songs.filter { song ->
            song.title.lowercase(Locale.ROOT).contains(needle) ||
                song.artist?.lowercase(Locale.ROOT)?.contains(needle) == true ||
                song.album?.lowercase(Locale.ROOT)?.contains(needle) == true ||
                song.genre?.lowercase(Locale.ROOT)?.contains(needle) == true ||
                song.folderKey.lowercase(Locale.ROOT).contains(needle) ||
                song.displayName.lowercase(Locale.ROOT).contains(needle)
        }
    }

    fun applyFilter(songs: List<Song>, filter: LibraryFilter): List<Song> = when (filter) {
        LibraryFilter.ALL -> songs
        LibraryFilter.FAVORITES -> songs.filter { it.isFavorite }
    }

    /**
     * Sorts songs for the Songs tab (FR-3.3) with deterministic title/URI tie-breakers.
     * Blank/null text values always sort after named values in either direction.
     */
    fun sortSongs(
        songs: List<Song>,
        sort: SongSortField,
        descending: Boolean = sort.defaultDescending,
    ): List<Song> {
        val comparator = Comparator<Song> { first, second ->
            val primary = when (sort) {
                SongSortField.TITLE -> compareText(first.title, second.title, descending)
                SongSortField.ARTIST -> compareText(first.artist, second.artist, descending)
                SongSortField.ALBUM -> compareText(first.album, second.album, descending)
                SongSortField.DATE_ADDED -> compareLong(
                    first.dateAddedMs,
                    second.dateAddedMs,
                    descending,
                )
                SongSortField.DURATION -> compareLong(
                    first.durationMs,
                    second.durationMs,
                    descending,
                )
                SongSortField.PLAY_COUNT -> compareLong(
                    first.playCount.toLong(),
                    second.playCount.toLong(),
                    descending,
                )
            }
            if (primary != 0) {
                primary
            } else {
                val byTitle = compareText(first.title, second.title, descending = false)
                if (byTitle != 0) byTitle else first.uri.compareTo(second.uri)
            }
        }
        return songs.sortedWith(comparator)
    }

    private fun compareLong(first: Long, second: Long, descending: Boolean): Int {
        val ascending = first.compareTo(second)
        return if (descending) -ascending else ascending
    }

    private fun compareText(first: String?, second: String?, descending: Boolean): Int {
        val left = first?.trim().orEmpty()
        val right = second?.trim().orEmpty()
        val leftBlank = left.isEmpty()
        val rightBlank = right.isEmpty()
        if (leftBlank || rightBlank) {
            return when {
                leftBlank && rightBlank -> 0
                leftBlank -> 1
                else -> -1
            }
        }
        val ascending = left.lowercase(Locale.ROOT).compareTo(right.lowercase(Locale.ROOT))
        return if (descending) -ascending else ascending
    }

    fun albumKey(song: Song): String = song.album?.trim().orEmpty().lowercase(Locale.ROOT)

    fun artistKey(song: Song): String = song.artist?.trim().orEmpty().lowercase(Locale.ROOT)

    fun genreKey(song: Song): String = song.genre?.trim().orEmpty().lowercase(Locale.ROOT)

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

    fun groupGenres(songs: List<Song>): List<GenreSummary> {
        return songs.groupBy(::genreKey).map { (key, group) ->
            GenreSummary(
                key = key,
                name = group.first().genre?.trim().orEmpty(),
                songCount = group.size,
            )
        }.sortedWith(
            compareBy<GenreSummary> { it.name.isBlank() }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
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

    fun songsInGenre(songs: List<Song>, key: String): List<Song> =
        songs.filter { genreKey(it) == key }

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
