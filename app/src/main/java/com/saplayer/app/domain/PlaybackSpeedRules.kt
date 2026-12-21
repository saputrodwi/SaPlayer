package com.saplayer.app.domain

/** Pure playback rate rules for speed and pitch (0.5x–2.0x, stored as integer percent). */
object PlaybackSpeedRules {

    const val MIN_PERCENT: Int = 50
    const val MAX_PERCENT: Int = 200
    const val DEFAULT_PERCENT: Int = 100
    const val STEP_PERCENT: Int = 5

    fun clampPercent(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun factor(percent: Int): Float = clampPercent(percent) / 100f

    fun snapPercent(percent: Int): Int {
        val clamped = clampPercent(percent)
        val snapped = ((clamped + STEP_PERCENT / 2) / STEP_PERCENT) * STEP_PERCENT
        return clampPercent(snapped)
    }
}
