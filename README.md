# VibeCast Player

**Version:** `1.2`

**VibeCast Player** is an Android local music player built with Kotlin, Jetpack Compose, and AndroidX Media3/ExoPlayer. It combines rich local file management on phone with a custom 10-band DSP equalizer, full Android Auto browsing and playback controls, Chromecast streaming, and beat-reactive Disco Effects.

## Features

- **Local Music Library & File Management**
  - Browse by **Folders**, **Songs**, **Albums**, **Artists**, and **Playlists** (with a pinned **Favor list**).
  - Instant search across titles, artists, albums, folders, and filenames.
  - Hide/restore folders from the library, **Skip Short Audio** (`0–300s` configurable duration filter via `⋮ → Skip Short Audio` with `Off / 10s / 15s / 30s / 60s` presets, exact-second input, slider, and live hidden-track count across both Phone & Android Auto), Scoped Storage rename/delete with system consent flows, multi-select batch actions (play, queue, add to playlist, delete), and **Up Next** queue reordering/editing.
  - Persistent favorites and custom user playlists backed by Room (`CarTuneDatabase`).

- **Custom 10-Band DSP Equalizer**
  - Built-in ExoPlayer `AudioProcessor` (`EqualizerAudioProcessor`) using cascading biquad filters across 10 bands (`31 Hz` – `16 kHz`) with preamp gain (`±12 dB`).
  - Includes built-in presets (**Flat**, **Bass Boost**, **Rock**, **Pop**, **Jazz**, **Classical**, **Vocal**) and custom user presets saved in Room & DataStore.
  - Works seamlessly across both Phone playback and Android Auto.

- **Android Auto Support**
  - `MediaLibraryService` (`PlaybackService`) exposing 4 root tabs (**Library**, **Folders**, **Playlists**, **EQ & Disco**) plus voice/text search.
  - **Last Playlist Memory & One-Click / Voice Resumption:** Automatically persists your last active playlist/folder/queue, track, and position in DataStore (`LastQueueSnapshot`) and pre-loads it on Android Auto startup (falling back to **All Music** on first launch). Supports `onPlaybackResumption`, Android Auto's `isRecent` root (`Resume: <Playlist>`), a pinned **Resume** item at the top of **Playlists**, hardware `MEDIA_BUTTON` waking (`MediaButtonReceiver`), and Google Assistant voice commands (`MEDIA_PLAY_FROM_SEARCH` / `VoiceSearchResolver` — e.g., *"play music"*, *"play my Workout playlist"*, *"play favorites"*, *"play [artist/album/song]"*).
  - **Library** tab mirrors phone groupings (**Folders**, **Albums**, **Artists**, **Playlists**, **All**); **Playlists** exposes **Resume**, **Favor list**, custom playlists, **Recently Added**, and **All Music**.
  - Deterministic playback controls ordered **`Repeat mode → EQ Selector → Like → Shuffle`**, ensuring the compact 3-button right-side dashboard card always displays **Repeat mode**, **EQ Selector**, and **Like** without shifting.
  - Distinct icons for Repeat Off/All/One, labeled EQ preset icons plus live artist/subtitle EQ status (`EqMetadataPlayer`), Like state, and Shuffle On/Off.
  - **Android Auto Volume Scaling (`Auto Volume`):** Scales only VibeCast's ExoPlayer music volume (`10%–100%`, default `100%`) **only while connected to Android Auto** so navigation prompts stay louder relative to music, automatically restoring `100%` on phone/headphones. Configurable via Phone `⋮ → Auto Volume` (slider + `100% / 85% / 70% / 50% / 30%` presets) and Android Auto **EQ & Disco** tab (tap to cycle), localized in all 7 languages.

- **Disco Effects (Phone + Android Auto)**
  - Zero-permission real-time beat & frequency-band detection (`AudioBeatAnalyzer`) tapped read-only from ExoPlayer PCM audio buffers (active even when EQ is off), with smooth synthetic tempo fallback when casting.
  - Three visual styles (**Disco Ball**, **Ambient Glow**, **Neon Rings**) and two intensity modes (**Ambient** non-strobing default and **Party**), persisted via DataStore.
  - **Phone UI:** Live 30 FPS visualizer preview on the **Now Playing** screen with **Disco: On/Off**, style, and intensity controls.
  - **Android Auto Media UI:** Dynamic beat-reactive cover artwork frames & shifting blurred ambient backdrop (`DiscoArtworkRenderer`) + **EQ & Disco** browse tab toggles that preserve the active playback queue and restore original album art when paused or disabled.
  - **Dedicated Android Auto Light Show (`VibeCast Disco`):** 30 FPS `CarAppService` (`DiscoCarAppService`) running under `androidx.car.app.category.POI` (`MapWithContentTemplate` with `MapTemplate` fallback) so it never disrupts Google Maps navigation while driving, complete with on-screen **Disco: On/Off**, **Play/Pause**, **Style**, and **Ambient / Party** controls.

- **Chromecast / Google Cast**
  - Local HTTP byte-range server (`LocalCastHttpServer`) streaming local audio tracks to Chromecast devices via Media3 `CastPlayer` and `RemoteCastPlayer`.
  - Toolbar Cast route button (`CastRouteButton`) and live casting status banner (`CastingStatusBanner`).

- **Multi-Language Support (7 Languages)**
  - Localized across **both Phone UI and Android Auto** (`MediaBrowseTree`, playback action buttons, EQ/Disco labels, and **VibeCast Disco**): **English**, **Simplified Chinese (`简体中文`)**, **Traditional Chinese (`繁體中文`)**, **Japanese (`日本語`)**, **Korean (`한국어`)**, **French (`Français`)**, and **Spanish (`Español`)**.
  - Follows the system language by default and includes an in-app **Language** picker (under the Phone overflow menu `⋮`) using AppCompat per-app locales (`locales_config.xml` + `AppLocalesMetadataHolderService`), with Android 13+ system Settings → App Languages support.

- **App Branding & Icon**
  - Version display (`v1.2`) in the app header (`BuildConfig.VERSION_NAME`), responsive edge-to-edge layouts across Library, Now Playing, and Equalizer, compact `⋮` header overflow menu (showing active settings inline with accent-tinted icons instead of a red badge), gradient **VibeCast Player** adaptive launcher icon, and themed monochrome icon.

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose (Material 3)
- **Media & Cast:** AndroidX Media3 `1.9.0` (`ExoPlayer`, `MediaLibraryService`, `CastPlayer`), Google Cast Framework
- **Android Auto Templates:** Android for Cars App Library `1.7.0` (`androidx.car.app:app`, `app-projected`)
- **Persistence:** Room (`2.8.5`), DataStore Preferences
- **SDK Targets:** `minSdk 26` / `compileSdk 35` / `targetSdk 35`

## Building, Testing & Sideloading

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

### Signed Release Builds

Create a gitignored `keystore.properties` in the project root pointing to your release keystore (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), then build the signed release APK:

```powershell
.\gradlew.bat assembleRelease
```

`app/build.gradle.kts` loads `keystore.properties` automatically when present (`keystore.properties`, `*.jks`, and `*.keystore` are gitignored).

> **Android Auto Note:** Because the dedicated 30 FPS **VibeCast Disco** screen (`DiscoCarAppService`) uses `ACCESS_SURFACE` under `category.POI` for sideloaded in-car use, enable **Unknown sources** in Android Auto **Developer settings** on your phone to test both the sideloaded Media app and **VibeCast Disco** on your head unit or Desktop Head Unit (`desktop-head-unit.exe`).
