package com.saplayer.app.domain.model

/** Notification presentation style (FR-N2). */
enum class NotificationStyle(val storageKey: String) {
    /** System MediaStyle notification with the core playback actions and no custom animation. */
    STANDARD("standard"),

    /** Expanded custom layout with cover, progress, optional extra actions, and equalizer. */
    RICH("rich");

    companion object {
        fun fromKey(key: String?): NotificationStyle =
            entries.firstOrNull { it.storageKey == key } ?: STANDARD
    }
}

data class NotificationSettings(
    val style: NotificationStyle = NotificationStyle.STANDARD,
    val dynamicColor: Boolean = true,
    val showOnLockScreen: Boolean = true,
    val showShuffleButton: Boolean = true,
    val showRepeatButton: Boolean = true,
)
