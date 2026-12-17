# DESIGN.md

Project design record. Read before any UI work, update after design decisions. Keep it short.

## Brief

- App and audience: SaPlayer, an offline music player for Android users who keep local music on internal storage and SD cards. One-hand use, often commuting or at night.
- Mood (3 words): fresh, bright, effortless
- Visual direction: minimalist first — calm hierarchy, generous whitespace, few accent surfaces, no decorative clutter that does not help playback or navigation
- Modes: light / dark / AMOLED black, plus follow system
- Dynamic color: Material You on Android 12+ (M3); Dynamic Cover deferred until real album art exists
- Must keep: logo mark from `branding/saplayer-logo.svg` (blue-to-teal sound wave on a `#F7F5FF` tile) and its gradient colors

## Color

- Harmony: analogous (blue to teal), taken directly from the logo gradient; a small violet accent comes from the lavender logo tile
- Default "Brand Wave": vivid gradient start `#0D63FF` to `#00C9A7`; primary blue family, teal secondary, violet tertiary, cool-tinted neutrals; semantic success/warning added on top of Material 3 error roles
- Gradients: `brandStart` → `brandEnd` is decorative only (logo, progress bar, artwork tile, mini player swatch) and must not carry normal-size text. Text-bearing surfaces use `heroStart` → `heroEnd` with `onHero`; `ThemePalettes` darkens each theme's hero endpoints until `onHero` reaches WCAG AA (≥ 4.5:1) in both intensities.
- Themes (10 options): Brand Wave + the 8 PRD gradient themes (Sunrise Peach, Ocean Breeze, Mint Fresh, Lavender Dream, Sunset Glow, Berry Pop, Sky Candy, Aurora Night) + Material You (Android 12+, hidden below API 31). Each static theme generates its own light, dark, and AMOLED scheme in pure Kotlin (`ThemePalettes.kt`).
- Modes: Follow system, Light, Dark, AMOLED black. AMOLED uses pure `#000000` background/surface/lowest container for static themes; Material You in AMOLED mode uses the dynamic dark scheme (not pure black).
- Gradient intensity: Subtle (default; brand end lerped 55%, hero end 60% toward start) or Full (raw seed colors).
- Contrast verified with scripts/contrast.py and JVM `ThemeContrastTest`: yes (16 Dec 2026, 9 static themes × 3 modes text/accent/outline/container pairs, hero gradient AA for both intensities, AMOLED pure black, Material You fallback)

## Typography

- Heading: Plus Jakarta Sans (SIL OFL 1.1), weights: SemiBold 600, Bold 700
- Body: Plus Jakarta Sans, weights: Regular 400, Medium 500
- Source: bundled static TTF files in `app/src/main/res/font/`; license in `licenses/PlusJakartaSans-OFL.txt`

## Shape and spacing

- Radius scale: 4 / 8 / 12 / 16 / 24 dp (`Shape.kt`)
- Spacing grid: 4 / 8 dp tokens (`Spacing.kt`)
- Component sizes (`Dimens.kt` = `Sizes`): icon small 18 dp, icon medium 24 dp, icon large 48 dp, brand mark small 40 dp, brand mark 96 dp, play icon 32 dp, play button 64 dp, progress stroke 2 dp, swatch/artwork-sliver 40 dp, artwork max 320 dp, artwork glyph 72 dp, mini player progress line 2 dp
- Screen padding: 16 to 24 dp; touch target: 48 dp (`Spacing.touchTarget`)

## Icons

- Family and style: brand mark from the logo (gradient wave, multi-color, never tinted); UI icons from `material-icons-core` (filled: PlayArrow, Add, Delete, Refresh, Search, Close, Person, Settings, Favorite, FavoriteBorder; auto-mirrored ArrowBack, List), no extended icon pack
- Custom transport/queue/library/audio/lyrics/playlist glyphs as 24 dp vector drawables (not available in core): `ic_pause`, `ic_skip_next`, `ic_skip_previous`, `ic_shuffle`, `ic_repeat`, `ic_repeat_one`, `ic_music_note`, `ic_album`, `ic_folder`, `ic_equalizer`, `ic_sleep_timer`, `ic_lyrics`, `ic_playlist`, `ic_playlist_add`, `ic_history`, `ic_most_played`, `ic_import`, `ic_more_vert`, `ic_minus`
- Notification status icon: `ic_stat_saplayer` (white monochrome music note silhouette on transparent background)
- Custom assets live in: `branding/saplayer-logo.svg` (source), `app/src/main/res/drawable/ic_brand_logo.xml` (in-app tile), adaptive launcher icons in `res/drawable/ic_launcher_*` and `res/mipmap-anydpi-v26/`

## Components

- Shared: `SaPlayerTheme(themeMode, theme, gradientIntensity)` applies the persisted palette live (no restart), exposes `LocalGradientColors` and `LocalExtraColors`.
- Root: `SaPlayerApp` collects `SettingsViewModel` at the root, wraps the app in `SaPlayerTheme`, and switches overlays in order Audio effects → Settings → Player → Library. Settings opens from the Library header or the Player top bar (≤ 2 taps from either screen); Audio effects opens from the Now Playing top bar.
- Now Playing (M3–M5): full-screen calm layout with `PlayerTopBar` (back, audio effects, sleep timer, queue toggle, settings), large rounded square artwork tile (theme gradient placeholder + note glyph, max 320 dp) until real album art lands, centered title/artist, favorite heart toggle and tonal Lyrics shortcut below the track text, active sleep timer status chip (`AssistChip` in secondaryContainer, opens the timer sheet), seek Slider with elapsed/total times, and a five-button transport row: shuffle toggle, previous, 64 dp gradient play/pause circle (hero gradient + `onHero` icon/spinner), next, and repeat cycling off → all → one. Queue opens in-screen from the top bar (Back closes it first) with the existing `QueueHeader`/`QueueItemRow`.
- Lyrics (M5): full-screen `LyricsRoute` overlay from Now Playing with back, import `.lrc`/`.txt` (SAF), and remove imported lyrics. Source label shows Embedded / `.lrc` file / Imported. Font size steps 80–200% and sync offset ±10 s in 0.5 s steps (both persisted). Synced lyrics highlight the active line, auto-scroll it near the top, and seek the player when a line is tapped; plain lyrics in a normal vertical scroll. Source order: manual override → embedded ID3v2 USLT/SYLT → sidecar `.lrc` next to the audio file.
- Audio effects (M4): full-screen overlay (`AudioEffectsScreen`) with header, master switch, horizontal preset chips (Normal, Pop, Rock, Jazz, Classical, Bass Booster, Vocal, Custom), one Slider per device EQ band, Bass boost and Virtualizer strength Sliders (0–100%), an External equalizer section with a system-panel button only when resolvable plus a clipping hint, and a Playback section with gapless switch and crossfade Slider 0–12 s. Unsupported controls are replaced by an explanatory note; all sliders commit on drag end and persist immediately.
- Sleep timer (M4): `ModalBottomSheet` from the Now Playing top bar or status chip with preset chips 5/10/15/30/45/60 min, custom minutes (1–720), stop after this song, stop after N songs (1–99), live active status, and turn-off action. All inputs use numeric keyboards and 48 dp touch targets.
- Mini player: thin 2 dp top progress line (brand gradient on `surfaceVariant` track), 40 dp gradient note swatch, title/artist, play/pause; tap opens Now Playing. Sits above the library bottom bar when the queue is not empty.
- Settings (M3): fixed header ("Appearance") + scrollable sections: live preview hero card (hero gradient, preview track text, small progress bar), Theme radio list with gradient swatches (Material You uses primary → tertiary), Appearance mode radio list with descriptions, Gradient intensity radio list with descriptions. Rows use `selectable(Role.RadioButton)` with 48 dp minimum height.
- Library (M2–M5): quiet header (title, song count/scanning, scan button, settings button), pill search field, five bottom tabs (Songs, Albums, Artists, Playlists, Folders), list rows with title + secondary line + duration + favorite heart + overflow menu (Add to playlist), indented folder tree, album/artist/folder detail lists, and detail play-all/shuffle actions. Tapping a song replaces the playback queue at that index.
- Playlists & favorites (M5): Playlists tab has New playlist / Import M3U actions, four auto playlists with live song counts (Favorites, Recently added, Most played, Recently played), and manual playlists. Manual details support rename, delete with confirmation, export M3U8, play all/shuffle, add songs (multi-select), remove, and move up/down. Automatic lists are computed from song metadata/favorites and are read-only; favorite hearts appear in every song row and in Now Playing. Import/export uses SAF document pickers; M3U encoding/matching is pure Kotlin.
- Library states: first-run empty state with allow-access and add-folder actions, permission banner when SAF songs exist without MediaStore permission, no-results message for a search, snackbars for scan/folder/playlist import-export failures and add-to-playlist confirmation.
- Navigation: five bottom tabs — Songs, Albums, Artists, Playlists, Folders (max 5); Genre remains deferred.
- Notification: `SaPlayerNotificationProvider` (subclass of Media3 `DefaultMediaNotificationProvider`) through `PlaybackService`, channel id `playback`, notification actions in English and Indonesian. Sleep timer status/remaining time is appended to the content text and refreshed via `onUpdateNotification(session, false)` whenever the displayed second changes.

## Persistence

- Theme selection, appearance mode, and gradient intensity are stored with DataStore Preferences (`saplayer_settings` datastore, keys `theme`, `theme_mode`, `gradient_intensity`). `SettingsRepository` maps keys with safe fallbacks (`BRAND_WAVE`, `SYSTEM`, `SUBTLE`); IO errors fall back to empty preferences.
- M4 audio settings share the same `saplayer_settings` datastore via `AudioSettingsRepository` with keys `audio_effects_enabled` (default off), `audio_eq_preset` (`normal`), `audio_eq_custom_levels` (CSV of band gains in mB), `audio_bass_boost` and `audio_virtualizer` (0–1000), `audio_gapless_enabled` (default on), and `audio_crossfade_seconds` (0–12, default 0). Unknown or corrupted values clamp/fall back safely.
- M5 lyrics preferences use `LyricsSettingsRepository` in the same DataStore with keys `lyrics_font_percent` (80–200, default 100) and `lyrics_offset_ms` (−10000–10000, default 0).
- M5 library storage stays in Room `saplayer-library.db`, bumped to schema v2 with `MIGRATION_1_2`: adds `songs.isFavorite` (`DEFAULT 0`), `playlists`, `playlist_songs` (ordered by `position`, composite PK playlist + song URI), and `lyrics_overrides` (manual imported lyrics per song URI). Scans preserve favorite, play count, and last played values. `PlaybackService` increments `playCount` and sets `lastPlayedAtMs` once per track play.

## Decisions log

- 16 Dec 2026: Adopted the provided SaPlayer logo as the brand mark and launcher icon; rebuilt the seed palette from its blue-to-teal gradient and lavender tile instead of the PRD's Sunrise Peach starter.
- 16 Dec 2026: Bundled Plus Jakarta Sans static weights (Regular, Medium, SemiBold, Bold) so typography is deterministic and offline.
- 16 Dec 2026: Split gradients into decorative `brand*` and text-safe `hero*` tokens after contrast checks failed on the vivid teal end.
- 16 Dec 2026: M1 now-playing card and play button use the text-safe hero gradient with white text and white controls; queue rows use `surfaceContainerLow` or `primaryContainer` for the current track.
- 16 Dec 2026: Added 24 dp custom vector glyphs for pause, previous, next, and queue note instead of adding `material-icons-extended`; the notification uses a white monochrome status icon.
- 16 Dec 2026: M1 player UI is a deliberately simple working screen (single scrollable column with the now-playing card and queue) so playback can be tested before the M3 visual overhaul.
- 16 Dec 2026: Playback runs in a Hilt `MediaSessionService` with ExoPlayer (audio focus, becoming noisy, local wake mode), foreground service type `mediaPlayback`, and only foreground playback, wake lock, and notification permissions; `INTERNET` is still not added.
- 16 Dec 2026: Post-M1 user feedback: keep the UI minimalist, and `INTERNET` permission is acceptable later when an online feature is actually added, but not before.
- 16 Dec 2026: M2 library uses Room (`saplayer-library.db`, single `songs` table with `isAvailable`) for all songs and WorkManager (`saplayer_library_scan`, 6 h periodic, `KEEP`) for background scans. `LibraryRepository` serializes scans with a `Mutex`, skips unchanged rows via `LibraryDiff`, marks missing rows unavailable instead of deleting, and dedupes SAF folders against MediaStore by folder + file name.
- 16 Dec 2026: M2 scanner rules are a pure `domain/LibraryOrganizer` plus `data/scanner/ScanRules` and `AudioFormats`: minimum duration 30 s, skip dotfiles and folders named Ringtones, Notifications, Alarms, Recordings, Voice Recorder, Call Recordings; formats MP3, AAC/M4A, OGG, OPUS, WAV, FLAC, ALAC, AIFF, WMA, AMR, MIDI, 3GP, MKA, WEBM, APE, WV. SAF files read tags only when new or changed; MediaStore queries every external volume.
- 16 Dec 2026: M2 adds `READ_MEDIA_AUDIO` (Android 13+) and `READ_EXTERNAL_STORAGE` (`maxSdkVersion=32`), no `MANAGE_EXTERNAL_STORAGE`, no `INTERNET`. WorkManager uses a Hilt `@EntryPoint` in a plain `CoroutineWorker` instead of adding `hilt-work`.
- 16 Dec 2026: M2 keeps the player UI minimal: search is a single pill field, lists have no cards or album art, and the only accent surface besides the player hero is the permission banner (`secondaryContainer`).
- 16 Dec 2026: M3 adds DataStore Preferences for persisted theme settings (first new library since M0; no network). Palette generation lives in pure Kotlin (`ThemePalettes.kt`) so all 9 static themes × light/dark/AMOLED are contrast-tested on the JVM; Material You falls back to Brand Wave tokens below API 31.
- 16 Dec 2026: M3 Now Playing is redesigned around one artwork tile, centered track text, one slider, and one transport row; the queue moves into an in-screen toggle, and repeat/shuffle are wired to Media3. Text sits on `background` or `surfaceContainer` player gradient (checked ≥ 4.5:1); hero gradient is reserved for the play button and small preview card.
- 16 Dec 2026: M3 mini player gains a 2 dp progress line and gradient note swatch without growing taller; Settings collects settings at the root so theme changes apply instantly across all screens.
- 16 Dec 2026: M3 defers Dynamic Cover, album art, lyrics/favorite/sleep timer/EQ shortcuts, and queue drag-reorder to keep the Now Playing screen calm and within M3 scope.
- 17 Dec 2026: M4 puts audio effects in a process singleton `AudioEffectsController`. It probes Equalizer/BassBoost/Virtualizer when the player's stable audio session attaches (`ExoPlayer.getAudioSessionId()` + `onAudioSessionIdChanged`), announces the session with `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` / `ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION`, and resolves `ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` via manifest `<queries>`. When the master switch is off, SaPlayer releases its AudioEffect instances so the device or a third-party equalizer app can control the session without clipping.
- 17 Dec 2026: M4 equalizer curves are pure Kotlin (`EqualizerCurves`) interpolated in log-frequency space from five anchors (60/230/910/3600/14000 Hz), clamped to the device's band range; custom levels are stored as clamped mB values and padded/truncated per band. Seven built-in presets cover Normal, Pop, Rock, Jazz, Classical, Bass Booster, and Vocal.
- 17 Dec 2026: M4 crossfade is a fade-out over the last half and fade-in over the first half of the configured duration centered on the track boundary, because ExoPlayer has no native overlapping crossfade; tracks no longer than twice the fade are left at unity gain. With crossfade at 0 and gapless off, ExoPlayer pauses at each item end and resumes after a ~250 ms gap via `setPauseAtEndOfMediaItems(true)`; crossfade takes precedence when greater than 0.
- 17 Dec 2026: M4 sleep timer lives in `PlaybackService` with a wall-clock countdown ticker (250 ms), a 10 s linear fade-out multiplied with crossfade gain, and auto-pause at zero; stop-after-current/after-N use `setPauseAtEndOfMediaItems(true)` and count end-of-item events. `SleepTimerController` shares state/commands in-process; UI state updates at 1 Hz while audio fade stays smooth. Remaining time appears in the Now Playing chip and notification.
- 17 Dec 2026: M5 stores favorites and play stats in the existing Room `songs` table, adds normalized `playlists`/`playlist_songs` tables and a `lyrics_overrides` table via a hand-written `MIGRATION_1_2`; no destructive fallback. Automatic playlists are derived in pure `PlaylistOrganizer` from `isFavorite`, `dateAddedMs`, `playCount`, and `lastPlayedAtMs` instead of stored rows.
- 17 Dec 2026: M5 lyrics are parsed by pure Kotlin `LrcParser` and `Id3LyricsParser` (ID3v2.3/2.4 USLT and SYLT); source priority is manual override → embedded tag → sidecar `.lrc` (SAF sibling via `DocumentsContract`, MediaStore files query by display name/folder). Display math lives in `LyricsRules`. M5 adds no new dependencies and no network permissions; optional online lyrics (LRCLIB, Room cache, Wi-Fi-only) remain documented for M5b only.
- 17 Dec 2026: M5 M3U/M3U8 export writes `#EXTM3U`/`#EXTINF` with content URIs; import matches exact URIs first, then relative folder/filename paths, then basename, and creates a new playlist from matched library songs. Smart playlists (FR-9.5, P2) are not included in M5.

## Known gaps

- Runtime visuals, font rendering, live theme switching, DataStore persistence, SAF tree access, MediaStore scanning on real SD cards, and background playback/notification behavior are not verified locally (no local build; CI and device testing only).
- App icon path rendering, custom vector glyphs, and adaptive icon masking not yet checked on a device.
- Dynamic Cover and real album art (Coil or similar) are not implemented; the artwork tile is a theme-gradient placeholder. Material You in AMOLED mode uses the dynamic dark scheme rather than pure black.
- M4 device-dependent behavior is not verified locally: equalizer band count/range and effect support, audio effect audibility, external equalizer broadcasts/system panel resolution, notification refresh each second, and sleep timer fade/pause timing need real-device testing.
- Crossfade does not overlap two streams; it only fades the outgoing tail and incoming head around the track boundary. Gapless off inserts a short ~250 ms gap instead of a true padded silence.
- M5 device-dependent behavior is not verified locally: embedded ID3 lyrics on real MP3 files, SAF/MediaStore sidecar `.lrc` discovery (especially scoped-storage MediaStore folders where non-audio `.lrc` rows may not be readable), M3U import/export with third-party document providers, synced auto-scroll feel, and lyrics seeking/offset need real-device testing.
- Online lyrics (LRCLIB, local cache, Wi-Fi-only option) are not implemented yet; that work is M5b and requires adding `INTERNET`/`ACCESS_NETWORK_STATE` permissions. Smart playlists (FR-9.5, P2) are also deferred.
- Settings currently covers appearance only; include/exclude folders, minimum duration or format toggles are not implemented, and scan rules stay fixed in code. SD card mount/unmount broadcasts, A–Z fast scroll, sort/filter persistence, grid layouts, Paging, and Genre tab arrive in later milestones.
- Queue reordering and persisted last session (FR-4.5) remain for later milestones; shuffle and repeat modes are available in the player but not persisted across process death. Sleep timer state is in-process only and resets if the playback service is destroyed.
- Remaining a11y polish (focus order, TV/tablet layouts) is pending; M1–M5 keep 48 dp touch targets and icon content descriptions.
