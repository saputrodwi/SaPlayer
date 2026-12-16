package com.saplayer.app.data.scanner

object SafPaths {

    /** Derives a slash-separated path from a SAF document id such as "primary:Music/song.mp3". */
    fun relativePath(documentId: String, displayName: String): String {
        val afterColon = documentId.substringAfter(':', missingDelimiterValue = "")
        val raw = afterColon.ifBlank { displayName }
        return raw.replace('\\', '/').trim('/')
    }

    fun folderKey(relativePath: String): String {
        val normalized = relativePath.replace('\\', '/').trim('/')
        val slash = normalized.lastIndexOf('/')
        return if (slash <= 0) "" else normalized.substring(0, slash)
    }
}
