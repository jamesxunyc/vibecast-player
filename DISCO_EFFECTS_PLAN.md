# Android Auto Disco Effects Screen — Feasibility Research & Implementation Plan

## 1. Feasibility Summary

### What Android Auto Allows vs. Restricts
- **Standard Media Apps (`MediaLibraryService` / `MediaPlaybackTemplate`):**
  Android Auto strictly controls the Now Playing UI layout to minimize driver distraction. Third-party media apps **cannot** inflate arbitrary custom Views, Jetpack Compose screens, particle shaders, or OpenGL canvases inside the standard media playback screen. Even Android Auto's Car App Library `MediaPlaybackTemplate` only renders system-controlled metadata, blurred artwork backdrops, and transport controls.
- **`SurfaceCallback` Custom Drawing Restriction:**
  Direct pixel/canvas drawing onto the car head unit via `androidx.car.app.SurfaceCallback` (`androidx.car.app.ACCESS_SURFACE`) is officially restricted to **Navigation, Point of Interest (POI), and Weather** apps using `NavigationTemplate` or `MapWithContentTemplate`. A media app using `ACCESS_SURFACE` **works when sideloaded** in Android Auto Developer Mode ("Unknown Sources"), but **will be rejected by Google Play Store review** if submitted publicly.
- **VibeCast Player's Built-In Advantage (Zero-Permission Audio Reactivity):**
  `EqualizerAudioProcessor` (`app/src/main/java/com/cartune/player/audio/EqualizerAudioProcessor.kt`) already receives every raw PCM audio buffer (`ENCODING_PCM_16BIT` / `ENCODING_PCM_FLOAT`) inside ExoPlayer. Tapping those buffers read-only lets us compute real-time **bass / mid / treble energy and beat impulses** with **no `RECORD_AUDIO` permission** and no Android `Visualizer` API quirks. When casting to Chromecast (where audio bypasses local ExoPlayer PCM), a smooth tempo/timer fallback keeps visuals alive.

### Approach Comparison

| Option | How It Works | Frame Rate & Look | Play Store Eligible? | Maps Coexistence (Coolwalk) | Button Impact |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **A. Pure Media UI (Dynamic Disco Artwork & Ambient Backdrop)** | Generates beat-reactive disco bitmaps (`256×256`–`384×384`) and pushes them through `EqMetadataPlayer` (`MediaMetadata.artworkData`). Android Auto animates the cover art and shifts the full-screen blurred ambient background colors. | ~1–1.5 FPS smooth crossfading disco glow/balls (throttled to avoid IPC churn or harsh flicker). | **Yes** (100% compliant media app) | **Yes** — works in both full-screen Media and the right-side Coolwalk split card alongside Google Maps. | Preserves exact `[Repeat, EQ, Like, Shuffle]` order; toggle sits in AA browse tab & Phone UI. |
| **B. Full-Screen 30–60 FPS Disco Screen (`CarAppService` + `SurfaceCallback`)** | Adds a `CarAppService` alongside `PlaybackService`. Draws rotating disco lights, mirrored disco ball, sparkles, and beat-reactive rings directly onto the car display `Surface` via hardware-accelerated `Canvas`. | **30–60 FPS** true full-screen light show with live `ActionStrip` toggle. | **No** (personal/sideloaded use only; uses `ACCESS_SURFACE`) | Full-bleed `NavigationTemplate` would take over navigation slot; `category.POI` + `MapWithContentTemplate` avoids kicking Google Maps out of Navigation. | Appears as a second AA launcher tile (e.g., *VibeCast Disco*); keeps media controls intact. |
| **C. Phased Hybrid (Recommended)** | Builds shared `AudioBeatAnalyzer`, DataStore persistence, Phone UI toggle/visualizer, and **Option A** first; then optionally adds **Option B** (`DiscoCarAppService`) sharing the same audio analyzer and toggle state. | 1–1.5 FPS in Media card + 30–60 FPS when opening the dedicated Disco screen. | Phase 1–2: **Yes**; Phase 3: **Sideload only** | Best of both worlds. | Compact 3-button card stays `[Repeat, EQ, Like]`. |

---

## 2. Toggle & Button Layout Strategy

Because the compact right-side Coolwalk media card only displays 3 custom buttons and must strictly stay **`Repeat mode → EQ Selector → Like`** (never `Shuffle` or an extra button pushing `Like` into overflow), **do not insert a Disco button into the top 3 `PlaybackService` command buttons**:

1. **Android Auto Media Browse Tab (`Equalizer` tab):**
   Add **`Disco Effects: On / Off`** (and optional preset style entries) at the top of `TAB_EQUALIZER` in `MediaBrowseTree.kt`. Tapping it toggles `discoEnabled` without clearing or restarting the playback queue (using the exact `preserveCurrentQueue()` pattern already used by `PREFIX_EQ`).
2. **Phone UI Toggle:**
   Add a **Disco Effects** toggle (plus style selector & phone-screen live preview) on `NowPlayingScreen.kt` (and quick indicator in `MainViewModel.kt`).
3. **Full-Screen Car Screen `ActionStrip` (if Option B / Phase 3 is enabled):**
   Show a dedicated **Disco: On / Off** button and **Style** button directly on the `DiscoCarScreen` `ActionStrip` alongside Play/Pause.

---

## 3. Safety & Distraction Mitigation

- **Non-Strobing Default:** Default motion style to **`Ambient Glow`** (smooth color shifts, gentle rotating beams, and soft beat bloom) rather than rapid strobe flashing, so it remains visually cool without distracting the driver.
- **Play-State Gated:** Automatically pause/freeze visual frame updates when playback pauses (`!isPlaying`), and immediately restore the track's real embedded/local album art when Disco Mode is turned off.
- **Thermal / Battery Guard:** Throttle Option A artwork updates to `>= 750 ms` between frames (~1.3 FPS max) and cap Option B rendering at 30 FPS (configurable) using pre-allocated `Paint`/`Shader` objects with zero per-frame audio-thread allocations.

---

## 4. Phased Implementation Checklist

### Phase 0: Scope & Design Sign-Off
- [x] Confirm target architecture (**Option C**: Phased Hybrid — Media UI dynamic disco backdrop + Maps-safe `CarAppService` light show).
- [x] Confirm Option B template mode (**`category.POI` + `MapWithContentTemplate`** with `MapTemplate` fallback so Google Maps navigation is never disrupted while driving).
- [x] Confirm toggle placement (`EQ & Disco` browse tab + Phone `NowPlayingScreen` + `DiscoCarScreen` `ActionStrip`) and default intensity (**Ambient** smooth non-strobing default + optional **Party** mode).

### Phase 1: Core Audio Reactivity, State Persistence & Phone UI Toggle
- [x] Create `AudioEnergySnapshot` and lock-free `AudioBeatAnalyzer` (bass/mid/treble energy + smoothed beat impulse) in `app/src/main/java/com/cartune/player/audio/AudioBeatAnalyzer.kt`.
- [x] Tap PCM16 / PCM-Float samples read-only in `EqualizerAudioProcessor.queueInput(...)` (`EqualizerAudioProcessor.kt`) so beat analysis works whether EQ is enabled or bypassed, with zero heap allocations on the audio thread.
- [x] Add `discoEnabled` (`Boolean`, default `false`) and `discoStyle` / `discoIntensity` persistence (`DiscoState.kt`, `PreferencesManager.kt`, `DiscoRepository.kt`).
- [x] Expose Disco toggle & style/intensity controls and live 30 FPS visualizer preview in `MainViewModel.kt`, `MainActivity.kt`, and `NowPlayingScreen.kt` (backed by shared `DiscoCanvasDrawer.kt`).

### Phase 2: Android Auto Media UI Integration (Option A — Dynamic Disco Artwork & Ambient Backdrop)
- [x] Create `DiscoArtworkRenderer.kt` in `app/src/main/java/com/cartune/player/service/` to render compact (`320×320` JPEG) disco frames driven by `AudioEnergySnapshot` and `DiscoState`.
- [x] Add a throttled artwork-update loop in `PlaybackService.kt` (`650–850 ms` interval, active only when `discoEnabled && isPlaying`, using a smooth time-based beat fallback when casting to Chromecast).
- [x] Extend `EqMetadataPlayer.kt` so `MediaMetadata.artworkData` reflects the active disco frame when enabled+playing and cleanly restores original track artwork when disabled or paused.
- [x] Add `Disco Effects: On / Off`, `Disco Style`, and `Disco Intensity` under `TAB_EQUALIZER` (`EQ & Disco`) in `MediaBrowseTree.kt` and handle taps in `PlaybackService.onSetMediaItems(...)` via `preserveCurrentQueue()` without disturbing `[Repeat, EQ, Like, Shuffle]`.

### Phase 3 (Optional — Sideload Only): Full-Screen 30–60 FPS Disco Screen (Option B — `CarAppService`)
- [x] Add `androidx.car.app:app` (`1.7.0`) and `app-projected` dependencies in `gradle/libs.versions.toml` and `app/build.gradle.kts`.
- [x] Update `app/src/main/res/xml/automotive_app_desc.xml` to include `<uses name="template" />` alongside `<uses name="media" />`.
- [x] Declare `DiscoCarAppService` (`category.POI`, never `NAVIGATION`) and required `androidx.car.app.ACCESS_SURFACE` / `MAP_TEMPLATES` permissions in `app/src/main/AndroidManifest.xml`.
- [x] Implement `DiscoCarAppService`, `DiscoCarSession`, and `DiscoCarScreen` with `SurfaceCallback` rendering a 30 FPS `Canvas` disco light show driven by `AudioBeatAnalyzer` via `MapWithContentTemplate` (`MapTemplate` fallback for Car API 5–6).
- [x] Add `ActionStrip` and `Pane` buttons (`Disco: On/Off`, `Play/Pause`, `Style`, `Ambient/Party`) synchronized with `PlaybackService` and `DiscoRepository`.

### Phase 4: Testing & Verification
- [x] Add unit tests (`DiscoFeatureTest.kt`) for `AudioBeatAnalyzer` (silence, bass sine burst detection, buffer immutability, synthetic Cast fallback), `DiscoStyle`/`DiscoIntensity` cycling, `MediaBrowseTree` disco controls, and compact 3-button Android Auto preservation.
- [x] Run `.\gradlew.bat testDebugUnitTest assembleDebug` (`BUILD SUCCESSFUL` in 1m 23s; all unit tests pass and debug APK built cleanly).
- [ ] Verify in Android Auto Desktop Head Unit (`desktop-head-unit.exe`) and on **Pixel 10** (`58121FDCR002E0`): confirm smooth disco visuals when playing, freeze/restore on pause/disable, zero audio stutter, and unchanged `[Repeat, EQ, Like]` ordering on the compact right-side card.

---

## 5. Open Decisions Before Implementation
1. **Which option do you want to implement?**
   - **Option C (Phased Hybrid)** — Recommended: Play-Store-compliant dynamic disco backdrop in Media UI + optional Phase 3 sideload full-screen light show.
   - **Option A only** — Media UI dynamic disco backdrop/artwork only (1–1.5 FPS, Play Store safe).
   - **Option B only** — Dedicated 30–60 FPS `CarAppService` Disco screen (sideload only).
2. **If building the full-screen `CarAppService` (Option B / Phase 3):** should it use `NavigationTemplate` (cleanest full-screen canvas, takes AA navigation focus) or `category.POI` + `MapWithContentTemplate` (keeps Google Maps active)?
3. **Visual style & intensity:** smooth non-strobing **Ambient Disco** (soft rotating spotlights + disco ball + color waves) by default, or an optional higher-energy **Party Mode** too?
