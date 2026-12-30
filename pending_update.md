# Pending Updates

- **Current Released Version:** `1.2` (`versionCode = 3`)
- **Version Bump Criteria:** Increment `versionName` (e.g., `1.2` → `1.3`) and `versionCode` in `app/build.gradle.kts`, update `README.md`, and archive/clear items below once a major feature or **3+ meaningful updates/fixes** accumulate (or whenever requested).

## Pending Changes

_None — all changes included in `v1.2`._

## Release History

### v1.2 (`versionCode = 3`)
- Added **Android Auto Volume Scaling (`Auto Volume`)**: scales only VibeCast's ExoPlayer music volume to `Y%` (`10%–100%`, default `100%`) **only while connected to Android Auto** (detected via `CarConnection`, `UiModeManager`, and `connectedControllers`) so navigation prompts remain louder relative to music, automatically restoring `100%` on phone/headphones. Configurable via Phone `⋮ → Auto Volume` (linear slider + `100% / 85% / 70% / 50% / 30%` presets) and Android Auto **EQ & Disco** tab (`100% / 85% / 70% / 50% / 30%` cycle), localized in all 7 languages.
- Added configurable **Skip Short Audio** duration filter (`minDurationSec`, `0–300s`, persisted in DataStore) to automatically hide sound effects/short clips shorter than `X` seconds across both Phone library/folders and Android Auto, accessible via `⋮ → Skip Short Audio` with quick presets (`Off`, `10s`, `15s`, `30s`, `60s`), exact-second input, slider, live hidden-track count, and translations in all 7 languages.
- Removed the red numbered badge from the `⋮` overflow icon in `LibraryScreen` (which looked like an unread notification when **Auto Volume**, **Skip Short Audio**, or hidden folders were active); active settings now remain clearly indicated inline inside the menu with accent-tinted icons and their current values.
- Added optional `keystore.properties`-based release signing configuration in `app/build.gradle.kts` (with `keystore.properties` gitignored alongside `*.jks`/`*.keystore`) to build signed release APKs.
- Added **7-language support** (English, Simplified Chinese, Traditional Chinese, Japanese, Korean, French, Spanish) across both **Phone UI** and **Android Auto** (`MediaBrowseTree`, playback command buttons, EQ/Disco labels, and **VibeCast Disco** `CarAppService`).
- Added in-app **Language** picker (under Phone `⋮` overflow menu) powered by AppCompat per-app locales (`locales_config.xml` + `AppLocalesMetadataHolderService`) and `localizedContext()` for background/car surfaces.
- Fixed **Now Playing** layout (`NowPlayingScreen.kt`): removed double status-bar/navigation-bar insets from nested `Scaffold` + `TopAppBar`, dynamically sized album art / Disco preview with `BoxWithConstraints`, added vertical scrolling fallback, made **Repeat** status a clickable `AssistChip`, and added bottom breathing room above the gesture bar.
- Fixed main **Library** screen & **Equalizer** double top-inset spacing (`LibraryScreen.kt`, `EqualizerScreen.kt`, `CommonComponents.kt`), moved folder/rescan/language actions into a compact `⋮` overflow menu so the full **VibeCast Player** title fits cleanly, and added `navigationBarsPadding()` inside `MiniPlayerBar`.

### v1.1 (`versionCode = 2`)
- Persisted last played playlist/folder/queue, active song, and playback position in DataStore (`LastQueueSnapshot`).
- Automatically pre-loaded the last playlist (or All Music on first launch) when Android Auto starts up so the queue is never empty.
- Added single-click playback resumption via `MediaSession.Callback.onPlaybackResumption`, Android Auto's `isRecent` root, a pinned **Resume** item in **Playlists**, and `MediaButtonReceiver`.
- Added Google Assistant voice control (`MEDIA_PLAY_FROM_SEARCH` + `VoiceSearchResolver` for resume, playlists, favorites, folders, artists, albums, and tracks).
