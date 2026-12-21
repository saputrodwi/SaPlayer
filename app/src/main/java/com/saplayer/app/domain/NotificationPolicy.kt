package com.saplayer.app.domain

import com.saplayer.app.domain.model.NotificationStyle

/** Expanded notification action buttons in visual order (PRD 4.2). */
enum class NotificationButton {
    SHUFFLE,
    PREVIOUS,
    PLAY_PAUSE,
    NEXT,
    REPEAT,
}

/**
 * Pure notification/button/animation rules (FR-N1–FR-N4). Kept free of Android types so the
 * button limits and battery-saving animation gate can be unit tested on the JVM.
 */
object NotificationPolicy {

    /** Equalizer frame interval while rich notifications are playing (FR-N4). */
    const val EQUALIZER_FRAME_MS = 500L

    /** Up to five expanded actions; extra shuffle/repeat buttons follow user settings. */
    fun expandedButtons(
        style: NotificationStyle,
        showShuffle: Boolean,
        showRepeat: Boolean,
    ): List<NotificationButton> {
        val buttons = ArrayList<NotificationButton>(5)
        if (style == NotificationStyle.RICH && showShuffle) buttons.add(NotificationButton.SHUFFLE)
        buttons.add(NotificationButton.PREVIOUS)
        buttons.add(NotificationButton.PLAY_PAUSE)
        buttons.add(NotificationButton.NEXT)
        if (style == NotificationStyle.RICH && showRepeat) buttons.add(NotificationButton.REPEAT)
        return buttons
    }

    /** Compact/collapsed actions are always at most previous, play/pause, next. */
    fun compactButtons(buttons: List<NotificationButton>): List<NotificationButton> =
        buttons.filter {
            it == NotificationButton.PREVIOUS ||
                it == NotificationButton.PLAY_PAUSE ||
                it == NotificationButton.NEXT
        }

    /** Frame-based animations only run in rich style, while playing, and outside battery saver. */
    fun shouldAnimateEqualizer(
        style: NotificationStyle,
        isPlaying: Boolean,
        powerSaveMode: Boolean,
    ): Boolean = style == NotificationStyle.RICH && isPlaying && !powerSaveMode
}
