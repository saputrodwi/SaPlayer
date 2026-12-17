package com.saplayer.app.player

/** Pure sleep timer math and input parsing, kept free of Android APIs for JVM tests. */
object SleepTimerRules {

    const val MIN_CUSTOM_MINUTES: Int = 1
    const val MAX_CUSTOM_MINUTES: Int = 720
    const val MIN_SONG_COUNT: Int = 1
    const val MAX_SONG_COUNT: Int = 99
    const val FADE_OUT_DURATION_MS: Long = 10_000L
    const val TICK_INTERVAL_MS: Long = 250L

    fun clampMinutes(minutes: Int): Int = minutes.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)

    fun clampSongCount(count: Int): Int = count.coerceIn(MIN_SONG_COUNT, MAX_SONG_COUNT)

    fun parseMinutesInput(text: String): Int? =
        text.trim().toIntOrNull()?.takeIf { it > 0 }?.let(::clampMinutes)

    fun parseSongCountInput(text: String): Int? =
        text.trim().toIntOrNull()?.takeIf { it > 0 }?.let(::clampSongCount)

    fun remainingMs(totalMs: Long, elapsedMs: Long): Long =
        (totalMs - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)

    /** Linear fade-out gain during the final [fadeDurationMs] of a countdown. */
    fun countdownGain(
        remainingMs: Long,
        fadeDurationMs: Long = FADE_OUT_DURATION_MS,
    ): Float = when {
        remainingMs <= 0L -> 0f
        fadeDurationMs <= 0L -> 1f
        else -> (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
    }

    /** Whole seconds shown in UI/notification; rounds up so a fresh 5 min timer shows 5:00. */
    fun displaySeconds(remainingMs: Long): Long =
        if (remainingMs <= 0L) 0L else (remainingMs + 999L) / 1_000L

    fun formatCountdown(remainingMs: Long): String =
        formatDuration(displaySeconds(remainingMs) * 1_000L)
}
