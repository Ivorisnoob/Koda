---
paths:
  - "app/src/main/java/com/ivor/ivormusic/ui/settings/**"
  - "app/src/main/java/com/ivor/ivormusic/data/ThemePreferences.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/ReleaseHighlights.kt"
  - "app/src/main/assets/release-notes/**"
  - "app/src/main/res/values/strings.xml"
---

# Settings

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/settings.md`: read it before
changing code here.

- A new setting threads through five files (`ThemePreferences`, `ThemeViewModel`, `MainActivity`, `SettingsScreen`, `SettingsPages`) **plus `buildSettingsSearchIndex`**. Backups need nothing.
- Videos are off by default and nothing mentions them until they are on. A new video setting hides through `LocalVideosOn` and needs a search id starting with `video_` or a place in `ABOUT_VIDEOS`.
- No text or status may nudge anyone to sign in to Google, "Not signed in" included; show the profile's name (`Profile.shownName()`).
- New strings go only in `values/strings.xml` (locales are partial by design).
- Settings opens on **Basics** (about a dozen controls changed in place, kept short); everything is behind the eight groups of `SettingsGroup` (`SettingsHome.kt`). A new page needs a section of its group and a branch in `SettingsPageRow`. There is no Advanced or Content page to put leftovers in. The newer pages (mini player, video player, video shaders, Home opening and bar, Cache) read and write their own `ThemePreferences` snapshot (`MiniPlayerCustomization`, `HomeNavigationCustomization`, `VideoGestureCustomization`, `VideoFeedCustomization`, `VideoShaderCustomization`, `CacheChoices`) instead of threading through `SettingsScreen`. Back follows `trail`, where the page was opened from.
- A feature still being tried goes on the Beta features page (`BetaFeaturesSettings.kt`), off by default, not among the finished settings. The page is hidden from the settings home while it holds nothing.
- Pages are the `SettingsPage` enum, not routes (Backup included; it locks the rest while it works). Rows show the live value; dialogs live in `SettingsScreen`.
- The updater hands off to the browser and never installs. Defaults: player style `EDITORIAL`, device library off.
- The Account page (`AccountSettings.kt`) follows the profile roster rather than a signed-in flag, counts only what is already on the device, and can switch, add and reconnect profiles; `SettingsScreen` follows `activeProfileId` because of it.
- Release highlights have one source per release, `assets/release-notes/<versionName>.md`, mirrored under `## Highlights` in the GitHub release (`ReleaseHighlights`, procedure in section 6). The update dialog opens once per release and again two days after Later (`UpdatePromptStore`, deliberately not in the backup).

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| A setting missing from `buildSettingsSearchIndex` | Unfindable by search, no compile error |
| A video setting left out of `LocalVideosOn` or `ABOUT_VIDEOS` | Still shown or found by search with videos off |
| An `<activity-alias>` addressed with `context.packageName` as its class package | Apply is a no-op on any build with an `applicationIdSuffix`, works on release |
