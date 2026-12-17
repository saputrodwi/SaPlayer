package com.saplayer.app.domain

/**
 * Pure crossfade gain rules. ExoPlayer has no native crossfade; SaPlayer approximates it by
 * fading the outgoing track out over the last half of the configured duration and fading the
 * incoming track in over the first half, centered on the track boundary.
 */
object CrossfadeRules {

    const val MAX_SECONDS: Int = 12

    fun clampSeconds(seconds: Int): Int = seconds.coerceIn(0, MAX_SECONDS)

    /** Fade length on each side of the track boundary in milliseconds. */
    fun fadeDurationMs(crossfadeSeconds: Int): Long {
        val seconds = clampSeconds(crossfadeSeconds)
        if (seconds == 0) return 0L
        return seconds * 1_000L / 2L
    }

    /**
     * Output gain for a track at [positionMs]. Tracks shorter than twice the fade length are left
     * at unity so a short song is never attenuated across its whole duration. [fadeInEnabled] is
     * only true right after an automatic track transition, not when the user starts or seeks.
     */
    fun trackGain(
        positionMs: Long,
        durationMs: Long,
        crossfadeSeconds: Int,
        fadeInEnabled: Boolean = false,
    ): Float {
        val fade = fadeDurationMs(crossfadeSeconds)
        if (fade <= 0L || durationMs <= 0L) return 1f
        if (durationMs <= fade * 2L) return 1f
        val position = positionMs.coerceAtLeast(0L)
        var gain = 1f
        if (fadeInEnabled && position < fade) {
            gain *= (position.toFloat() / fade.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = durationMs - position
        if (remaining < fade) {
            gain *= (remaining.coerceAtLeast(0L).toFloat() / fade.toFloat()).coerceIn(0f, 1f)
        }
        return gain.coerceIn(0f, 1f)
    }
}
