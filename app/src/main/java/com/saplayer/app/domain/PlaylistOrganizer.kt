package com.saplayer.app.domain

import com.saplayer.app.domain.model.AutoPlaylist
import com.saplayer.app.domain.model.Song
import java.util.Locale

/** Pure playlist ordering helpers shared by the library UI and JVM tests. */
object PlaylistOrganizer {

    fun songsFor(type: AutoPlaylist, songs: List<Song>): List<Song> = when (type) {
        AutoPlaylist.FAVORITES -> songs
            .filter { it.isFavorite }
            .sortedWith(
                compareBy<Song> { it.title.lowercase(Locale.ROOT) }
                    .thenBy { it.artist?.lowercase(Locale.ROOT).orEmpty() },
            )

        AutoPlaylist.RECENTLY_ADDED -> songs.sortedWith(
            compareByDescending<Song> { it.dateAddedMs }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )

        AutoPlaylist.MOST_PLAYED -> songs
            .filter { it.playCount > 0 }
            .sortedWith(
                compareByDescending<Song> { it.playCount }
                    .thenByDescending { it.lastPlayedAtMs ?: 0L }
                    .thenBy { it.title.lowercase(Locale.ROOT) },
            )

        AutoPlaylist.RECENTLY_PLAYED -> songs
            .filter { it.lastPlayedAtMs != null }
            .sortedWith(
                compareByDescending<Song> { it.lastPlayedAtMs ?: 0L }
                    .thenBy { it.title.lowercase(Locale.ROOT) },
            )
    }

    fun moveItem(uris: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (fromIndex !in uris.indices || toIndex !in uris.indices || fromIndex == toIndex) {
            return uris
        }
        val mutable = uris.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }
}
