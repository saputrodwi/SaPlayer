package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsKind
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class Id3LyricsParserTest {

    @Test
    fun parsesUsltFrameAsPlainLyrics() {
        val payload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(Charsets.ISO_8859_1))
            write(0) // empty descriptor terminator
            write("Hello\nWorld".toByteArray(Charsets.UTF_8))
        }.toByteArray()
        val tag = buildTag("USLT", payload)
        val parsed = Id3LyricsParser.parseId3v2(tag)
        assertNotNull(parsed)
        assertEquals(LyricsKind.PLAIN, parsed!!.kind)
        assertEquals(listOf("Hello", "World"), parsed.lines.map { it.text })
    }

    @Test
    fun parsesSyltFrameAsSyncedLyrics() {
        val payload = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(Charsets.ISO_8859_1))
            write(2) // milliseconds
            write(1) // content type: lyrics
            write(0) // empty descriptor terminator
            write("Line one".toByteArray(Charsets.UTF_8))
            write(0)
            writeInt(1_000)
            write("Line two".toByteArray(Charsets.UTF_8))
            write(0)
            writeInt(2_500)
        }.toByteArray()
        val tag = buildTag("SYLT", payload)
        val parsed = Id3LyricsParser.parseId3v2(tag)
        assertNotNull(parsed)
        assertEquals(LyricsKind.SYNCED, parsed!!.kind)
        assertEquals(2, parsed.lines.size)
        assertEquals(1_000L, parsed.lines[0].timeMs)
        assertEquals("Line one", parsed.lines[0].text)
        assertEquals(2_500L, parsed.lines[1].timeMs)
        assertEquals("Line two", parsed.lines[1].text)
    }

    @Test
    fun returnsNullForNonId3Data() {
        assertEquals(null, Id3LyricsParser.parseId3v2(byteArrayOf(1, 2, 3, 4)))
    }

    private fun buildTag(frameId: String, payload: ByteArray): ByteArray {
        val frame = ByteArrayOutputStream().apply {
            write(frameId.toByteArray(Charsets.ISO_8859_1))
            writeInt(payload.size)
            write(0)
            write(0)
            write(payload)
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.ISO_8859_1))
            write(3) // v2.3
            write(0)
            write(0) // flags
            writeSynchsafe(frame.size)
            write(frame)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeInt(value: Int) {
        write((value shr 24) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArrayOutputStream.writeSynchsafe(value: Int) {
        write((value shr 21) and 0x7F)
        write((value shr 14) and 0x7F)
        write((value shr 7) and 0x7F)
        write(value and 0x7F)
    }
}
