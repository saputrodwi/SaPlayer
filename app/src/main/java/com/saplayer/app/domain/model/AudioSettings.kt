package com.saplayer.app.domain.model

/** Built-in equalizer presets plus the user's saved custom curve. */
enum class EqualizerPreset(val storageKey: String) {
    NORMAL("normal"),
    POP("pop"),
    ROCK("rock"),
    JAZZ("jazz"),
    CLASSICAL("classical"),
    BASS_BOOSTER("bass_booster"),
    VOCAL("vocal"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): EqualizerPreset =
            entries.firstOrNull { it.storageKey == key } ?: NORMAL
    }
}

/** Persisted audio preferences (M4). All effects are off by default. */
data class AudioSettings(
    val effectsEnabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.NORMAL,
    val customBandLevelsMb: List<Int> = emptyList(),
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val gaplessEnabled: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val playbackSpeedPercent: Int = 100,
    val playbackPitchPercent: Int = 100,
    val resumeOnHeadsetReconnect: Boolean = false,
    val recentAppsAction: RecentAppsAction = RecentAppsAction.PAUSE,
)

/** Bass boost and virtualizer strength range used by Android's AudioEffect strength scale. */
const val EFFECT_STRENGTH_MAX: Int = 1000
