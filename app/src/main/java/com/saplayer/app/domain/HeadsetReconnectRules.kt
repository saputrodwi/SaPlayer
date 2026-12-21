package com.saplayer.app.domain

/** Pure rules for optional auto-resume after a headset/Bluetooth disconnect (FR-4.10). */
object HeadsetReconnectRules {

    fun shouldResume(
        enabled: Boolean,
        pausedByDisconnect: Boolean,
        hasPlayableQueue: Boolean,
        alreadyPlaying: Boolean,
    ): Boolean = enabled && pausedByDisconnect && hasPlayableQueue && !alreadyPlaying
}
