package com.saplayer.app.domain

/** Pure playback rate rules for speed (0.5x–2.0x) and pitch (0.75x–1.25x), stored as integer percent. */
object PlaybackSpeedRules {

    const val MIN_PERCENT: Int = 50
    const val MAX_PERCENT: Int = 200
    const val PITCH_MIN_PERCENT: Int = 75
    const val PITCH_MAX_PERCENT: Int = 125
    const val DEFAULT_PERCENT: Int = 100
    const val STEP_PERCENT: Int = 5

    fun clampPercent(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun factor(percent: Int): Float = clampPercent(percent) / 100f

    fun snapPercent(percent: Int): Int {
        val clamped = clampPercent(percent)
        val snapped = ((clamped + STEP_PERCENT / 2) / STEP_PERCENT) * STEP_PERCENT
        return clampPercent(snapped)
    }

    fun clampPitchPercent(percent: Int): Int =
        percent.coerceIn(PITCH_MIN_PERCENT, PITCH_MAX_PERCENT)

    fun pitchFactor(percent: Int): Float = clampPitchPercent(percent) / 100f

    fun snapPitchPercent(percent: Int): Int {
        val clamped = clampPitchPercent(percent)
        val snapped = ((clamped + STEP_PERCENT / 2) / STEP_PERCENT) * STEP_PERCENT
        return clampPitchPercent(snapped)
    }

    /** Speed and pitch factors are derived from their own settings and never from each other. */
    fun rate(speedPercent: Int, pitchPercent: Int): PlaybackRate =
        PlaybackRate(
            speedFactor = factor(speedPercent),
            pitchFactor = pitchFactor(pitchPercent),
        )

    fun isExtremeSpeed(percent: Int): Boolean {
        val clamped = clampPercent(percent)
        return clamped == MIN_PERCENT || clamped == MAX_PERCENT
    }

    fun isExtremePitch(percent: Int): Boolean {
        val clamped = clampPitchPercent(percent)
        return clamped == PITCH_MIN_PERCENT || clamped == PITCH_MAX_PERCENT
    }
}

/** Independent ExoPlayer speed and pitch factors. */
data class PlaybackRate(
    val speedFactor: Float,
    val pitchFactor: Float,
)
