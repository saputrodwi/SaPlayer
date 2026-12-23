package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetadataDefaultsTest {

    @Test
    fun missingOrPlaceholderTagsUseDefaults() {
        assertEquals("Artis tidak dikenal", MetadataDefaults.artist(null))
        assertEquals("Artis tidak dikenal", MetadataDefaults.artist("  "))
        assertEquals("Artis tidak dikenal", MetadataDefaults.artist("<unknown>"))
        assertEquals("Artis tidak dikenal", MetadataDefaults.artist("Artis tidak dikenal"))
        assertEquals("Genre tidak dikenal", MetadataDefaults.genre(null))
        assertEquals("Genre tidak dikenal", MetadataDefaults.genre("Genre tidak dikenal"))
        assertEquals("Rock", MetadataDefaults.genre(" Rock "))
        assertNull(MetadataDefaults.cleanTag("<unknown>"))
    }

    @Test
    fun fileNameFallbackStripsExtensionOnly() {
        assertEquals(
            "Tosca_E_lucevan_le_stelle_Caruso",
            MetadataDefaults.titleFromFileName("Tosca_E_lucevan_le_stelle_Caruso.flac"),
        )
        assertEquals("Song", MetadataDefaults.titleFromFileName("Song"))
    }

    @Test
    fun metadataGuesserTreatsStoredDefaultArtistAsMissing() {
        val guessed = MetadataGuesser.guess(
            rawTitle = "Tekomlaku - Raiso Ngapusi 2",
            rawArtist = MetadataDefaults.UNKNOWN_ARTIST,
            displayName = "track.mp3",
        )
        assertEquals("Raiso Ngapusi 2", guessed.title)
        assertEquals("Tekomlaku", guessed.artist)
    }
}
