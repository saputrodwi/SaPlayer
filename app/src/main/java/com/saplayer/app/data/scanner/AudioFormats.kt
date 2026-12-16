package com.saplayer.app.data.scanner

import java.util.Locale

object AudioFormats {

    private val supportedExtensions = setOf(
        "mp3",
        "aac",
        "m4a",
        "ogg",
        "oga",
        "opus",
        "wav",
        "flac",
        "alac",
        "aiff",
        "aif",
        "wma",
        "amr",
        "mid",
        "midi",
        "3gp",
        "mka",
        "webm",
        "ape",
        "wv",
    )

    private val supportedMimeTypes = setOf(
        "application/ogg",
        "audio/midi",
        "audio/x-midi",
        "audio/amr",
        "audio/3gpp",
    )

    fun isSupportedAudio(fileName: String, mimeType: String?): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension.isNotEmpty() && extension in supportedExtensions) return true
        val normalizedMime = mimeType?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalizedMime.startsWith("audio/") || normalizedMime in supportedMimeTypes
    }
}
