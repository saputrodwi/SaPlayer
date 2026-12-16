# DESIGN.md

Project design record. Read before any UI work, update after design decisions. Keep it short.

## Brief

- App and audience: SaPlayer, an offline music player for Android users who keep local music on internal storage and SD cards. One-hand use, often commuting or at night.
- Mood (3 words): fresh, bright, effortless
- Visual direction: minimalist first — calm hierarchy, generous whitespace, few accent surfaces, no decorative clutter that does not help playback or navigation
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
- Component sizes (`Dimens.kt`): icon medium 24 dp, icon large 48 dp, brand mark small 40 dp, brand mark 96 dp, play icon 32 dp, play button 64 dp, progress stroke 2 dp
- Screen padding: 16 to 24 dp; touch target: 48 dp (`Spacing.touchTarget`)

## Icons

- Family and style: brand mark from the logo (gradient wave, multi-color, never tinted); UI icons from `material-icons-core` (filled: PlayArrow, Add, Delete, Refresh, Search, Close, Person; auto-mirrored ArrowBack), no extended icon pack
- Custom transport/queue/library glyphs as 24 dp vector drawables (not available in core): `ic_pause`, `ic_skip_next`, `ic_skip_previous`, `ic_music_note`, `ic_album`, `ic_folder`
- Notification status icon: `ic_stat_saplayer` (white monochrome music note silhouette on transparent background)
- Custom assets live in: `branding/saplayer-logo.svg` (source), `app/src/main/res/drawable/ic_brand_logo.xml` (in-app tile), adaptive launcher icons in `res/drawable/ic_launcher_*` and `res/mipmap-anydpi-v26/`

## Components

- Shared: `SaPlayerTheme` (light/dark/AMOLED, `ExtraColors`, `GradientColors`)
- Root: `SaPlayerApp` shows the library as the home screen; tapping the mini player or a queue surface opens the full `PlayerRoute` as an overlay with back navigation (the working player screen stays until the M3 visual overhaul)
- Library (M2): `LibraryScreen` / `LibraryRoute` with a quiet header (title, song count or scanning state, scan button), pill search field (title, artist, album, folder, file name), four bottom tabs (Songs, Albums, Artists, Folders), list rows with title + secondary line + count/duration, indented folder tree, and album/artist/folder detail lists with a back header. Tapping a song replaces the playback queue at that index. Mini player bar (`MiniPlayerBar`) sits above the bottom bar when the queue is not empty.
- Library states: first-run empty state with allow-access and add-folder actions, permission banner when SAF songs exist without MediaStore permission, no-results message for a search, and snackbars for scan/folder failures. No album art or decorative surfaces yet.
- Navigation: M2 has four bottom tabs — Lagu, Album, Artis, Folder (max 5); Genre and Playlist tabs are deferred to M5, and the M3 Now Playing redesign replaces the current player layout
- Notification: Media3 `DefaultMediaNotificationProvider` through `PlaybackService`, channel id `playback`, notification actions in English and Indonesian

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

## Known gaps

- Runtime visuals, font rendering, theme switching, SAF tree access, MediaStore scanning on real SD cards, and background playback/notification behavior are not verified locally (no local build; CI and device testing only).
- App icon path rendering, custom vector glyphs, and adaptive icon masking not yet checked on a device.
- The 8 selectable gradient themes, dynamic cover, and Material You are not implemented yet.
- M2 library does not yet have a settings screen for include/exclude folders, minimum duration or format toggles; those rules are fixed in code for now. SD card mount/unmount broadcasts, A–Z fast scroll, sort/filter persistence, grid layouts, album art (Coil), Paging, Genre and Playlist tabs arrive in later milestones.
- Player still lacks queue reordering, repeat/shuffle, gapless, crossfade, and persisted last session (FR-4.5); those arrive in later milestones.
- Remaining a11y polish (focus order, TV/tablet layouts) and M3 refinements are pending; M1/M2 keep 48 dp touch targets and icon content descriptions.
