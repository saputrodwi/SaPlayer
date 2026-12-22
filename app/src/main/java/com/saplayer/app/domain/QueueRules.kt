package com.saplayer.app.domain

/** Pure queue insertion and drag-reorder rules (FR-4.4). */
object QueueRules {

    /**
     * Where "Play next" inserts a new item: right after the current item, or at the end when the
     * queue is empty or has no valid current item.
     */
    fun playNextIndex(itemCount: Int, currentIndex: Int): Int = when {
        itemCount <= 0 -> 0
        currentIndex !in 0 until itemCount -> itemCount
        else -> currentIndex + 1
    }

    /**
     * Maps a vertical drag offset in pixels to the queue index the dragged row should land on.
     * Moving past half of a neighboring slot advances one step, accumulating slot heights.
     */
    fun dragTargetIndex(
        fromIndex: Int,
        itemCount: Int,
        dragOffsetY: Float,
        slotHeightPx: (Int) -> Int,
    ): Int {
        if (fromIndex !in 0 until itemCount || dragOffsetY == 0f) return fromIndex
        var target = fromIndex
        var remaining = dragOffsetY
        if (dragOffsetY > 0f) {
            while (target < itemCount - 1) {
                val step = slotHeightPx(target + 1).coerceAtLeast(1)
                if (remaining > step / 2f) {
                    remaining -= step
                    target++
                } else {
                    break
                }
            }
        } else {
            while (target > 0) {
                val step = slotHeightPx(target - 1).coerceAtLeast(1)
                if (-remaining > step / 2f) {
                    remaining += step
                    target--
                } else {
                    break
                }
            }
        }
        return target
    }
}
