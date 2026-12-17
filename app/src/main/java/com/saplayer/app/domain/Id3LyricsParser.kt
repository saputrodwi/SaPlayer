package com.saplayer.app.domain

import com.saplayer.app.domain.model.LyricsKind
import com.saplayer.app.domain.model.LyricsLine
import com.saplayer.app.domain.model.ParsedLyrics

/**
 * Minimal pure-Kotlin ID3v2 parser for embedded lyrics frames.
 * Reads USLT (unsynchronized lyrics text) and SYLT (synchronized lyrics).
 */
object Id3LyricsParser {

    private const val HEADER_SIZE = 10
    private const val FRAME_HEADER_SIZE = 10

    fun parseId3v2(tag: ByteArray): ParsedLyrics? {
        if (tag.size < HEADER_SIZE) return null
        if (tag[0].toInt() != 'I'.code || tag[1].toInt() != 'D'.code || tag[2].toInt() != '3'.code) {
            return null
        }
        val major = tag[3].toInt() and 0xFF
        if (major != 3 && major != 4) return null
        val flags = tag[5].toInt() and 0xFF
        val bodySize = readSynchsafe(tag, 6, 4)
        if (bodySize <= 0) return null
        val end = minOf(tag.size, HEADER_SIZE + bodySize)
        var offset = HEADER_SIZE

        if (flags and 0x40 != 0) {
            if (offset + 4 > end) return null
            if (major == 4) {
                val extSize = readSynchsafe(tag, offset, 4)
                offset += extSize.coerceAtLeast(4)
            } else {
                val extSize = readBigEndianInt(tag, offset)
                offset += 4 + extSize.coerceAtLeast(0)
            }
            if (offset >= end) return null
        }

        var synced: ParsedLyrics? = null
        var plain: ParsedLyrics? = null
        while (offset + FRAME_HEADER_SIZE <= end) {
            if ((tag[offset].toInt() and 0xFF) == 0) break
            val frameId = String(tag, offset, 4, Charsets.ISO_8859_1)
            val bigEndianSize = readBigEndianInt(tag, offset + 4)
            val synchsafeSize = if (major == 4) readSynchsafe(tag, offset + 4, 4) else -1
            val frameSize = if (major == 4 &&
                synchsafeSize > 0 &&
                offset + FRAME_HEADER_SIZE + synchsafeSize <= end
            ) {
                synchsafeSize
            } else {
                bigEndianSize
            }
            if (frameSize <= 0 || offset + FRAME_HEADER_SIZE + frameSize > end) break
            val payloadStart = offset + FRAME_HEADER_SIZE
            when (frameId) {
                "SYLT" -> if (synced == null) {
                    synced = parseSylt(tag, payloadStart, frameSize)
                }

                "USLT" -> if (plain == null) {
                    plain = parseUslt(tag, payloadStart, frameSize)
                }
            }
            offset += FRAME_HEADER_SIZE + frameSize
        }
        return synced ?: plain
    }

    private fun parseUslt(bytes: ByteArray, start: Int, size: Int): ParsedLyrics? {
        val end = start + size
        if (start + 4 > end) return null
        val encoding = bytes[start].toInt() and 0xFF
        val terminatorLen = terminatorLength(encoding)
        val descriptorStart = start + 4
        val descriptorEnd = findTerminator(bytes, descriptorStart, end, encoding)
        if (descriptorEnd < 0) return null
        val textStart = descriptorEnd + terminatorLen
        if (textStart >= end) return null
        val text = decodeText(bytes, textStart, end - textStart, encoding)
            .trimEnd('\u0000')
            .trim()
        if (text.isEmpty()) return null
        return LrcParser.parse(text).takeUnless { it.isEmpty }
    }

    private fun parseSylt(bytes: ByteArray, start: Int, size: Int): ParsedLyrics? {
        val end = start + size
        if (start + 6 > end) return null
        val encoding = bytes[start].toInt() and 0xFF
        val timestampFormat = bytes[start + 4].toInt() and 0xFF
        if (timestampFormat != 1 && timestampFormat != 2) return null
        val terminatorLen = terminatorLength(encoding)
        val descriptorStart = start + 6
        val descriptorEnd = findTerminator(bytes, descriptorStart, end, encoding)
        if (descriptorEnd < 0) return null
        var pos = descriptorEnd + terminatorLen
        val lines = mutableListOf<LyricsLine>()
        while (pos < end) {
            val textEnd = findTerminator(bytes, pos, end, encoding)
            if (textEnd < 0) break
            val timestampStart = textEnd + terminatorLen
            if (timestampStart + 4 > end) break
            val text = decodeText(bytes, pos, textEnd - pos, encoding).trim()
            val rawTimestamp = readBigEndianInt(bytes, timestampStart)
            pos = timestampStart + 4
            if (text.isEmpty() || rawTimestamp < 0) continue
            val timeMs = if (timestampFormat == 2) {
                rawTimestamp.toLong()
            } else {
                rawTimestamp.toLong() * MPEG_FRAME_MS
            }
            lines.add(LyricsLine(timeMs = timeMs, text = text))
        }
        if (lines.isEmpty()) return null
        return ParsedLyrics(
            kind = LyricsKind.SYNCED,
            lines = lines.sortedBy { it.timeMs ?: 0L },
        )
    }

    private fun terminatorLength(encoding: Int): Int =
        if (encoding == 1 || encoding == 2) 2 else 1

    private fun findTerminator(bytes: ByteArray, start: Int, end: Int, encoding: Int): Int {
        if (encoding == 1 || encoding == 2) {
            var i = start
            while (i + 1 < end) {
                if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0) return i
                i += 2
            }
        } else {
            for (i in start until end) {
                if (bytes[i].toInt() == 0) return i
            }
        }
        return -1
    }

    private fun decodeText(bytes: ByteArray, start: Int, length: Int, encoding: Int): String {
        if (length <= 0) return ""
        val charset = when (encoding) {
            0 -> Charsets.ISO_8859_1
            1 -> {
                val hasLeBom = length >= 2 &&
                    (bytes[start].toInt() and 0xFF) == 0xFF &&
                    (bytes[start + 1].toInt() and 0xFF) == 0xFE
                val hasBeBom = length >= 2 &&
                    (bytes[start].toInt() and 0xFF) == 0xFE &&
                    (bytes[start + 1].toInt() and 0xFF) == 0xFF
                when {
                    hasLeBom -> Charsets.UTF_16LE
                    hasBeBom -> Charsets.UTF_16BE
                    else -> Charsets.UTF_16BE
                }
            }

            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.UTF_8
        }
        var text = String(bytes, start, length, charset)
        if (encoding == 1 && (text.startsWith("\uFEFF") || text.startsWith("\uFFFE"))) {
            text = text.substring(1)
        }
        return text.trimEnd('\u0000')
    }

    private fun readSynchsafe(bytes: ByteArray, offset: Int, length: Int): Int {
        if (offset < 0 || offset + length > bytes.size) return -1
        var value = 0
        for (i in 0 until length) {
            value = (value shl 7) or (bytes[offset + i].toInt() and 0x7F)
        }
        return value
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 4 > bytes.size) return -1
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private const val MPEG_FRAME_MS = 26L
}
