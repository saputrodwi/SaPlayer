package com.saplayer.app.domain.model

enum class AppTheme(val storageKey: String) {
    BRAND_WAVE("brand_wave"),
    SUNRISE_PEACH("sunrise_peach"),
    OCEAN_BREEZE("ocean_breeze"),
    MINT_FRESH("mint_fresh"),
    LAVENDER_DREAM("lavender_dream"),
    SUNSET_GLOW("sunset_glow"),
    BERRY_POP("berry_pop"),
    SKY_CANDY("sky_candy"),
    AURORA_NIGHT("aurora_night"),
    MATERIAL_YOU("material_you");

    companion object {
        fun fromKey(key: String?): AppTheme =
            AppTheme.entries.firstOrNull { it.storageKey == key } ?: BRAND_WAVE
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

enum class GradientIntensity {
    SUBTLE,
    FULL,
}

data class AppSettings(
    val theme: AppTheme = AppTheme.BRAND_WAVE,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val gradientIntensity: GradientIntensity = GradientIntensity.SUBTLE,
)
