package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueRulesTest {

    @Test
    fun playNextInsertsAfterCurrentOrAppends() {
        assertEquals(3, QueueRules.playNextIndex(itemCount = 3, currentIndex = 2))
        assertEquals(2, QueueRules.playNextIndex(itemCount = 3, currentIndex = 1))
        assertEquals(3, QueueRules.playNextIndex(itemCount = 3, currentIndex = -1))
        assertEquals(0, QueueRules.playNextIndex(itemCount = 0, currentIndex = -1))
    }

    @Test
    fun dragTargetCrossesHalfRowThresholds() {
        val heights = listOf(60, 60, 60)
        val slotHeight: (Int) -> Int = { heights[it] }
        assertEquals(0, QueueRules.dragTargetIndex(0, 3, 29f, slotHeight))
        assertEquals(1, QueueRules.dragTargetIndex(0, 3, 31f, slotHeight))
        assertEquals(2, QueueRules.dragTargetIndex(0, 3, 91f, slotHeight))
        assertEquals(2, QueueRules.dragTargetIndex(0, 3, 500f, slotHeight))
        assertEquals(1, QueueRules.dragTargetIndex(2, 3, -31f, slotHeight))
        assertEquals(0, QueueRules.dragTargetIndex(2, 3, -500f, slotHeight))
    }

    @Test
    fun dragTargetHandlesInvalidIndexAndZeroOffset() {
        assertEquals(-1, QueueRules.dragTargetIndex(-1, 3, 20f) { 60 })
        assertEquals(3, QueueRules.dragTargetIndex(3, 3, -20f) { 60 })
        assertEquals(1, QueueRules.dragTargetIndex(1, 3, 0f) { 60 })
    }

    @Test
    fun dragTargetUsesVariableRowHeights() {
        val heights = listOf(100, 40, 80)
        assertEquals(1, QueueRules.dragTargetIndex(0, 3, 21f) { heights[it] })
        assertEquals(2, QueueRules.dragTargetIndex(0, 3, 101f) { heights[it] })
        assertEquals(0, QueueRules.dragTargetIndex(2, 3, -101f) { heights[it] })
    }
}
