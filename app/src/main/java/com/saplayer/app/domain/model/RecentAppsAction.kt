package com.saplayer.app.domain.model

/** Action taken when SaPlayer is swiped away from the recent apps list. */
enum class RecentAppsAction(val storageKey: String) {
    PAUSE("pause"),
    STOP("stop"),
    CONTINUE("continue");

    companion object {
        fun fromKey(key: String?): RecentAppsAction =
            entries.firstOrNull { it.storageKey == key } ?: PAUSE
    }
}
