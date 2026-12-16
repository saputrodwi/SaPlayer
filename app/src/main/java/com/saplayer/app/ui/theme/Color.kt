package com.saplayer.app.ui.theme

import androidx.compose.ui.graphics.Color

// Raw hand-tuned colors live ONLY in this file. Per-theme schemes (light, dark, AMOLED)
// are generated from the theme seeds in ThemePalettes.kt and verified by ThemeContrastTest.

// Brand gradient (decorative surfaces only: logo, artwork tile, progress line, swatch)
val BrandBlue = Color(0xFF0D63FF)
val BrandTeal = Color(0xFF00C9A7)

// Fallback text-safe gradient when a preview is rendered outside SaPlayerTheme.
val HeroGradientStart = Color(0xFF0048CC)
val HeroGradientEnd = Color(0xFF007A66)
val HeroOnGradient = Color(0xFFFFFFFF)

// Semantic colors that Material 3 does not provide.
val LightSuccess = Color(0xFF256D27)
val LightOnSuccess = Color(0xFFFFFFFF)
val LightWarning = Color(0xFF8A5A00)
val LightOnWarning = Color(0xFFFFFFFF)
val DarkSuccess = Color(0xFF8FD6A0)
val DarkOnSuccess = Color(0xFF003918)
val DarkWarning = Color(0xFFFFBA4A)
val DarkOnWarning = Color(0xFF462B00)
