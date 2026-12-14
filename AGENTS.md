---
description: Track code/feature changes in pending_update.md and bump version + README.md when enough changes accumulate.
---

# VibeCast Player — Change & Release Tracking Rules

- **Track every change automatically:** Whenever you implement or modify a feature, UI behavior, configuration, or bugfix in this workspace, automatically record a concise bullet summarizing what changed in `pending_update.md` under `## Pending Changes`.
- **Automatic version bump & README update:** When `pending_update.md` accumulates enough changes (at least 1 major feature or 3+ meaningful updates/fixes, or when the user asks):
  1. Increment `versionName` (e.g., `1.0` -> `1.1`) and `versionCode` (+1) in `app/build.gradle.kts`.
  2. Update `README.md` with the new version number and any newly added or updated features.
  3. Update `Current Released Version` in `pending_update.md` and clear `## Pending Changes`.
