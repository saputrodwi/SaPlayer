package com.saplayer.app.data.scanner

import com.saplayer.app.domain.model.LibraryScanSkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanRulesTest {

    @Test
    fun audioFormats_supportsCommonExtensionsAndAudioMimeTypes() {
        listOf(
            "song.mp3",
            "song.FLAC",
            "song.m4a",
            "song.aac",
            "song.ogg",
            "song.opus",
            "song.wav",
            "song.aiff",
            "song.wma",
            "song.amr",
            "song.mid",
            "song.3gp",
            "song.mka",
            "song.webm",
        ).forEach { name ->
            assertTrue(name, AudioFormats.isSupportedAudio(name, null))
        }
        assertTrue(AudioFormats.isSupportedAudio("track.bin", "audio/mpeg"))
        assertTrue(AudioFormats.isSupportedAudio("track.ogg", "application/ogg"))
        assertFalse(AudioFormats.isSupportedAudio("notes.txt", "text/plain"))
        assertFalse(AudioFormats.isSupportedAudio("cover.jpg", "image/jpeg"))
        assertFalse(AudioFormats.isSupportedAudio("noextension", null))
    }

    @Test
    fun scanRules_ignoresShortFilesHiddenFilesAndSystemAudioFolders() {
        assertTrue(ScanRules.shouldInclude("Music/Rock", "song.mp3", "audio/mpeg", 30_000L))
        assertTrue(ScanRules.shouldInclude("Music/Rock", "song.mp3", "audio/mpeg", 0L))
        assertTrue(ScanRules.shouldInclude("Music/Rock", "song.mp3", "audio/mpeg", null))
        assertFalse(ScanRules.shouldInclude("Music/Rock", "song.mp3", "audio/mpeg", 29_999L))
        assertFalse(ScanRules.shouldInclude("Music/Rock", ".song.mp3", "audio/mpeg", 180_000L))
        assertFalse(ScanRules.shouldInclude("Music/Ringtones", "ring.mp3", "audio/mpeg", 180_000L))
        assertFalse(
            ScanRules.shouldInclude(
                "Recordings/Voice Recorder",
                "note.m4a",
                "audio/mp4",
                180_000L,
            ),
        )
        assertFalse(ScanRules.shouldInclude("Music/Rock", "cover.jpg", "image/jpeg", null))

        assertTrue(ScanRules.shouldIgnoreFolder("Music/Alarms"))
        assertTrue(ScanRules.shouldIgnoreFolder("Music/Notifications"))
        assertFalse(ScanRules.shouldIgnoreFolder("Music/Rock"))
        assertFalse(ScanRules.shouldIgnoreFolder(""))
    }

    @Test
    fun exclusionReasonExplainsSkippedFiles() {
        assertNull(ScanRules.exclusionReason("Download", "song.flac", "audio/flac", 144_000L))
        assertEquals(
            LibraryScanSkipReason.EMPTY_NAME,
            ScanRules.exclusionReason("Download", " ", "audio/mpeg", 144_000L),
        )
        assertEquals(
            LibraryScanSkipReason.HIDDEN_FILE,
            ScanRules.exclusionReason("Download", ".song.mp3", "audio/mpeg", 144_000L),
        )
        assertEquals(
            LibraryScanSkipReason.IGNORED_FOLDER,
            ScanRules.exclusionReason("Ringtones", "song.mp3", "audio/mpeg", 144_000L),
        )
        assertEquals(
            LibraryScanSkipReason.UNSUPPORTED_FORMAT,
            ScanRules.exclusionReason("Download", "cover.jpg", "image/jpeg", 144_000L),
        )
        assertEquals(
            LibraryScanSkipReason.TOO_SHORT,
            ScanRules.exclusionReason("Download", "clip.mp3", "audio/mpeg", 5_000L),
        )
    }

    @Test
    fun safPaths_deriveFolderKeyFromDocumentId() {
        val nested = SafPaths.relativePath("primary:Music/Rock/song.mp3", "song.mp3")
        assertEquals("Music/Rock/song.mp3", nested)
        assertEquals("Music/Rock", SafPaths.folderKey(nested))

        val root = SafPaths.relativePath("primary:song.mp3", "song.mp3")
        assertEquals("song.mp3", root)
        assertEquals("", SafPaths.folderKey(root))

        val opaque = SafPaths.relativePath("opaque-doc-id", "song.mp3")
        assertEquals("song.mp3", opaque)
        assertEquals("", SafPaths.folderKey(opaque))

        assertEquals("", SafPaths.folderKey("song.mp3"))
    }
}
