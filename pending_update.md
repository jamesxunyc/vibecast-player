# Pending Updates

- **Current Released Version:** `1.1` (`versionCode = 2`)
- **Version Bump Criteria:** Increment `versionName` (e.g., `1.1` → `1.2`) and `versionCode` in `app/build.gradle.kts`, update `README.md`, and archive/clear items below once a major feature or **3+ meaningful updates/fixes** accumulate (or whenever requested).

## Pending Changes

- Fixed **Now Playing** layout (`NowPlayingScreen.kt`): removed double status-bar/navigation-bar insets from nested `Scaffold` + `TopAppBar`, dynamically sized album art / Disco preview with `BoxWithConstraints`, added vertical scrolling fallback for large font/display scales, made **Repeat** status a clickable `AssistChip` with proper touch targets, and added bottom breathing room above the gesture bar.

## Release History

### v1.1 (`versionCode = 2`)
- Persisted last played playlist/folder/queue, active song, and playback position in DataStore (`LastQueueSnapshot`).
- Automatically pre-loaded the last playlist (or All Music on first launch) when Android Auto starts up so the queue is never empty.
- Added single-click playback resumption via `MediaSession.Callback.onPlaybackResumption`, Android Auto's `isRecent` root, a pinned **Resume** item in **Playlists**, and `MediaButtonReceiver`.
- Added Google Assistant voice control (`MEDIA_PLAY_FROM_SEARCH` + `VoiceSearchResolver` for resume, playlists, favorites, folders, artists, albums, and tracks).
