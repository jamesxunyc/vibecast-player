# VibeCast Player

**VibeCast Player** is an Android local music player built with Kotlin, Jetpack Compose, and Media3/ExoPlayer, featuring a custom 10-band DSP equalizer, full Android Auto browsing and playback controls, and Chromecast streaming.

## Features

- **Local Music Library & File Management**
  - Browse by **Folders**, **Songs**, **Albums**, **Artists**, and **Playlists** (including a pinned **Favor list**).
  - Folder include/exclude filtering, Scoped Storage rename/delete operations, search, and queue management.
- **Custom 10-Band DSP Equalizer**
  - Built-in ExoPlayer `AudioProcessor` using biquad filters across 10 bands (`31 Hz` – `16 kHz`) with preamp gain, built-in presets, and saved custom presets.
- **Android Auto Support**
  - `MediaLibraryService` browse tree (`Library`, `Folders`, `Playlists`, `Equalizer`), custom Shuffle (leftmost when Repeat All is active), Repeat Off/All/One, Like button, and labeled EQ preset icons/metadata.
- **Chromecast / Google Cast**
  - Local HTTP range server (`LocalCastHttpServer`) streaming local audio tracks via Media3 Cast (`CastPlayer`).

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose (Material 3)
- **Media & Cast:** AndroidX Media3 (`ExoPlayer`, `MediaLibraryService`, `CastPlayer`), Google Cast SDK
- **Persistence:** Room (`CarTuneDatabase`), SharedPreferences / DataStore preferences
- **Target SDK:** `minSdk 26` / `compileSdk 35` / `targetSdk 35`

## Building & Testing

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
