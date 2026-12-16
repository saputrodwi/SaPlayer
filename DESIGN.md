# DESIGN.md

Project design record. Read before any UI work, update after design decisions. Keep it short.

## Brief

- App and audience: SaPlayer, an offline music player for Android users who keep local music on internal storage and SD cards. One-hand use, often commuting or at night.
- Mood (3 words): fresh, bright, effortless
- Modes: light / dark / AMOLED black, plus follow system
- Dynamic color: planned (Material You + Dynamic Cover, M3); off in M0
- Must keep: logo mark from `branding/saplayer-logo.svg` (blue-to-teal sound wave on a `#F7F5FF` tile) and its gradient colors

## Color

- Harmony: analogous (blue to teal), taken directly from the logo gradient; a small violet accent comes from the lavender logo tile
- Dominant (about 60%): brand blue family. Vivid gradient start `#0D63FF`, UI primary `#0B5AD9`, neutrals tinted cool (`#FAF8FF` light surface, `#131318` dark surface)
- Supporting (about 30%): teal `#00C9A7` (gradient end), UI secondary `#006B5F`
- Accent (about 10%): violet `#5B4BA8` (tertiary), teal container highlights
- Semantic: success `#256D27`, warning `#8A5A00`, error `#BA1A1A`; dark variants `#8FD6A0`, `#FFBA4A`, `#FFB4AB`
- Gradient accessibility rule: the vivid brand gradient `#0D63FF` to `#00C9A7` is decorative only (logo, progress bar, waveform, small indicators) because white fails AA on the teal end (2.12:1). Text-bearing hero surfaces use `#0B3FA8` to `#00695C` with white text (9.17:1 and 6.61:1).
- Contrast verified with scripts/contrast.py: yes (16 Dec 2026, 64 pairs pass across light, dark, and AMOLED)
- Themes: M0 ships the default "Brand Wave" scheme. The 8 gradient themes from the PRD (Sunrise Peach, Ocean Breeze, Mint Fresh, Lavender Dream, Sunset Glow, Berry Pop, Sky Candy, Aurora Night), Dynamic Cover, and Material You arrive in M3; each needs its own light, dark, and AMOLED scheme verified with contrast.py.

## Typography

- Heading: Plus Jakarta Sans (SIL OFL 1.1), weights: SemiBold 600, Bold 700
- Body: Plus Jakarta Sans, weights: Regular 400, Medium 500
- Source: bundled static TTF files in `app/src/main/res/font/`; license in `licenses/PlusJakartaSans-OFL.txt`

## Shape and spacing

- Radius scale: 4 / 8 / 12 / 16 / 24 dp (`Shape.kt`)
- Spacing grid: 4 / 8 dp tokens (`Spacing.kt`)
- Component sizes: icon large 48 dp, brand mark 96 dp (`Dimens.kt`)
- Screen padding: 16 to 24 dp; touch target: 48 dp

## Icons

- Family and style: brand mark from the logo (gradient wave, multi-color, never tinted); UI icons from Material core icons (outlined/filled), no extended icon pack
- Custom assets live in: `branding/saplayer-logo.svg` (source), `app/src/main/res/drawable/ic_brand_logo.xml` (in-app tile), adaptive launcher icons in `res/drawable/ic_launcher_*` and `res/mipmap-anydpi-v26/`

## Components

- Shared: `SaPlayerTheme` (light/dark/AMOLED, `ExtraColors`, `GradientColors`)
- Screens: `SaPlayerApp` hosts `BrandWelcomeScreen` for M0 only
- Navigation: none yet; bottom tabs Lagu, Album, Artis, Genre, Folder, Playlist need grouping (5 max) in M2/M3

## Decisions log

- 16 Dec 2026: Adopted the provided SaPlayer logo as the brand mark and launcher icon; rebuilt the seed palette from its blue-to-teal gradient and lavender tile instead of the PRD's Sunrise Peach starter.
- 16 Dec 2026: Bundled Plus Jakarta Sans static weights (Regular, Medium, SemiBold, Bold) so typography is deterministic and offline.
- 16 Dec 2026: Split gradients into decorative `brand*` and text-safe `hero*` tokens after contrast checks failed on the vivid teal end.

## Known gaps

- Runtime visuals, font rendering, and theme switching are not verified locally (no local build; CI and device testing only).
- App icon path rendering and adaptive icon masking not yet checked on a device.
- The 8 selectable gradient themes, dynamic cover, and Material You are not implemented yet.
