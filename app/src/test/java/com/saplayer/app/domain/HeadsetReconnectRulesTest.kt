package com.saplayer.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadsetReconnectRulesTest {

    @Test
    fun resumesOnlyWhenEnabledAndPausedByDisconnect() {
        assertTrue(
            HeadsetReconnectRules.shouldResume(
                enabled = true,
                pausedByDisconnect = true,
                hasPlayableQueue = true,
                alreadyPlaying = false,
            ),
        )
        assertFalse(
            HeadsetReconnectRules.shouldResume(
                enabled = false,
                pausedByDisconnect = true,
                hasPlayableQueue = true,
                alreadyPlaying = false,
            ),
        )
        assertFalse(
            HeadsetReconnectRules.shouldResume(
                enabled = true,
                pausedByDisconnect = false,
                hasPlayableQueue = true,
                alreadyPlaying = false,
            ),
        )
        assertFalse(
            HeadsetReconnectRules.shouldResume(
                enabled = true,
                pausedByDisconnect = true,
                hasPlayableQueue = false,
                alreadyPlaying = false,
            ),
        )
        assertFalse(
            HeadsetReconnectRules.shouldResume(
                enabled = true,
                pausedByDisconnect = true,
                hasPlayableQueue = true,
                alreadyPlaying = true,
            ),
        )
    }
}
