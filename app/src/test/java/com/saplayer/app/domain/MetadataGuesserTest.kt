package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetadataGuesserTest {

    @Test
    fun splitsArtistAndTitleWhenArtistIsMissing() {
        val guessed = MetadataGuesser.guess(
            rawTitle = "Tekomlaku - Raiso Ngapusi 2",
            rawArtist = null,
            displayName = "Tekomlaku - Raiso Ngapusi 2.mp3",
        )
        assertEquals("Raiso Ngapusi 2", guessed.title)
        assertEquals("Tekomlaku", guessed.artist)
    }

    @Test
    fun splitsTitleWhenArtistIsTopicChannel() {
        val guessed = MetadataGuesser.guess(
            rawTitle = "Tekomlaku - Raiso Ngapusi 2",
            rawArtist = "Tekomlaku - Topic",
            displayName = "youtube-converted.m4a",
        )
        assertEquals("Raiso Ngapusi 2", guessed.title)
        assertEquals("Tekomlaku", guessed.artist)
    }

    @Test
    fun stripsTopicSuffixWhenTitleHasNoSeparator() {
        val guessed = MetadataGuesser.guess(
            rawTitle = "Raiso Ngapusi 2",
            rawArtist = "Tekomlaku - Topic",
            displayName = "Raiso Ngapusi 2.mp3",
        )
        assertEquals("Raiso Ngapusi 2", guessed.title)
        assertEquals("Tekomlaku", guessed.artist)
    }

    @Test
    fun fallsBackToFileNameWithoutExtensionWhenTagsAreEmpty() {
        val guessed = MetadataGuesser.guess(
            rawTitle = null,
            rawArtist = "<unknown>",
            displayName = "Artist Name - Song Title.opus",
        )
        assertEquals("Song Title", guessed.title)
        assertEquals("Artist Name", guessed.artist)

        val plain = MetadataGuesser.guess(
            rawTitle = "",
            rawArtist = "",
            displayName = "Single File.m4a",
        )
        assertEquals("Single File", plain.title)
        assertNull(plain.artist)
    }

    @Test
    fun keepsTitleSeparatorWhenArtistIsClear() {
        val guessed = MetadataGuesser.guess(
            rawTitle = "Part I - Part II",
            rawArtist = "Composer",
            displayName = "track.mp3",
        )
        assertEquals("Part I - Part II", guessed.title)
        assertEquals("Composer", guessed.artist)
    }
}
