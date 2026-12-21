package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSkipRulesTest {

    @Test
    fun skipsToNextPlayableItem() {
        val ids = listOf("a", "b", "c")
        assertEquals(1, PlaybackSkipRules.nextPlayableIndex(ids, 0, setOf("a"), false))
        assertEquals(2, PlaybackSkipRules.nextPlayableIndex(ids, 0, setOf("a", "b"), false))
    }

    @Test
    fun stopsAtEndWhenRepeatDisabled() {
        val ids = listOf("a", "b")
        assertEquals(
            PlaybackSkipRules.NO_INDEX,
            PlaybackSkipRules.nextPlayableIndex(ids, 1, setOf("b"), false),
        )
    }

    @Test
    fun wrapsToStartOnlyWhenRepeatEnabled() {
        val ids = listOf("a", "b", "c")
        assertEquals(0, PlaybackSkipRules.nextPlayableIndex(ids, 2, setOf("c"), true))
        assertEquals(
            PlaybackSkipRules.NO_INDEX,
            PlaybackSkipRules.nextPlayableIndex(ids, 0, setOf("a", "b", "c"), true),
        )
    }

    @Test
    fun returnsNoIndexForSingleItemOrInvalidIndex() {
        assertEquals(
            PlaybackSkipRules.NO_INDEX,
            PlaybackSkipRules.nextPlayableIndex(listOf("a"), 0, setOf("a"), true),
        )
        assertEquals(
            PlaybackSkipRules.NO_INDEX,
            PlaybackSkipRules.nextPlayableIndex(listOf("a", "b"), -1, emptySet(), true),
        )
        assertEquals(
            PlaybackSkipRules.NO_INDEX,
            PlaybackSkipRules.nextPlayableIndex(listOf("a", "b"), 2, emptySet(), true),
        )
    }
}
