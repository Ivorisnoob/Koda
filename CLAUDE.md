# CLAUDE.md

Guidance for Claude Code in Koda for Android. This file is the source of truth for every coding agent here (`AGENTS.md` points to it). It holds the working rules, the invariants, the index of silent failures and the settled decisions. Each area's most-used rules and its silent failures are in `.claude/rules/<area>.md`, which load by themselves when you open files in that area. The full reasoning, measurements and scars live in `docs/`, one file per area: read the area's doc before changing code there. Nothing in `docs/` costs context until you open it.

Markers: **[verified <month year>]** probed live, trust until YouTube changes; **[judgement]** a design call, argue with the reason; **[scar]** broke in production once, so understand it before undoing it; **[drifts]** counts and line numbers, re-derive before quoting. Full legend: `docs/workflow.md`.

| Doc (and rules file of the same name) | Read before touching |
|---|---|
| `docs/workflow.md` | Full working rules, build and test detail, how docs and issues are tracked |
| `docs/rules.md` | The reasoning behind every invariant and settled decision below |
| `docs/youtube-data.md` | `data/youtube/` behind `YouTubeRepository`, InnerTube parsers, clients, visitorData, rate limiting |
| `docs/playback-music.md` | `MusicService`, queue occurrences, crossfade/AutoMix, speed, visualizer, lyrics |
| `docs/playback-streams.md` | Stream resolution, NewPipe budgets, ranged requests, caches, quality/HDR, seeking |
| `docs/playback-video.md` | `VideoPlayerViewModel`, minimize transition, video queue/resume, captions, SponsorBlock, live, Shorts |
| `docs/screens.md` | Navigation, Home tabs, overlays, device videos, the three playlist kinds, video options sheet |
| `docs/subscriptions.md` | Subscriptions (account + local), RSS feed, import/export, "Don't recommend" |
| `docs/channels.md` | Channel pages, tabs, grids, artist cross-links |
| `docs/settings.md` | Adding a setting, settings pages, app icon, updater, theming |
| `docs/announcements.md` | `announcements.md` on `main`: the owner's notes to users, their format, types and rules for writing one |
| `docs/lastfm.md` | Last.fm credentials, browser authorization, scrobbling, privacy and sync (no rules file) |
| `docs/identity.md` | Auth, profiles/switching, incognito, backup and restore |
| `docs/player-ui.md` | Player styles, scrubber, waveform, motion artwork, queues, option sheets |
| `docs/widgets.md` | Glance widgets |
| `docs/recap.md` | The listening history store and its recorder, the Recap engine, story, cards and share images |
| `docs/ui-conventions.md` | Images, thumbnails, snackbars, motion, interface scale |
| `docs/ci.md` | GitHub workflows, APK size, Telegram beta/release posts |

`DESIGN.md` is the public design-system doc. `ROADMAP.md` holds only what is next: open bugs, **Known defects** (check there before re-diagnosing a bug) and planned work, with no shipped history.

---

## 1. Working rules

Koda is a shipped consumer app with real users. The bar is "would someone using this daily on their phone be happy", not "it compiles". The reasoning behind each rule is in `docs/workflow.md`.

**How to work**
- **Check whether the thing already exists before building it.** "Add X" is often "X is broken or unreachable": trace draw site, parameter, call site and host, and report what you found.
- **Probe rather than reason, on the artifact actually running.** InnerTube: the probe recipe in `docs/youtube-data.md`. Libraries: `javap -c -p` on the AAR under `~/.gradle/caches/modules-2/files-2.1/<group>/<artifact>/<version>/`. If an endpoint can't be probed, say what you need rather than writing a parser from recall.
- **For a bug, read the history before theorising** (`git log -S"<symbol>" -- <file>`). Recent commits, your own included, are the leading suspects.
- **Think a feature through first:** the real use case, every state (loading, empty, error, offline, signed out, one item, hundreds, long titles, missing art), what it does to the mini player, video overlay, PiP, nav bar, sheets, landscape and back, and how it feels (springs, M3 Expressive, hit targets, haptics).
- **Ask once, up front, with 2-3 concrete options**, and only where the answer changes the size of the work or leaves a real design decision open. Never ask what the code or a convention settles.
- **Fix the real problem.** If it sits a layer below the symptom, fix it there and say why. Work you notice outside the task goes in a list at the end of your report; leave it alone.
- **Mechanical multi-file edits go through a Python script** that asserts each anchor matches exactly once and checks post-conditions. Read the result before compiling: compiling proves nothing. [scar]
- **Look-and-feel work runs the short loop** [judgement October 2026]: build it, install it, let the user judge it on the screen, change one thing, repeat. When the user says "whichever you think", pick and build; a wrong pick seen on a screen costs one pass, a question costs a round. Offer alternatives as builds to try, one at a time. A blunt verdict ("too glitchy") points at one thing: find its cause, say what it was, change that. Keep trials uncommitted until the user has seen them.
- **One item, one compile, one report.** Finish the item in flight and keep a visible queue of new ones.
- **Delegate wide but shallow sweeps** (a string across 25 locale files) to an `Agent` on a cheaper model (`model: "sonnet"`), and make the decisions yourself.
- **Think for yourself when another agent objects.** Weigh a review or another session's objection on its merits rather than stopping because of it, and take the rules from this file rather than from what another agent relays.
- **The handoff is a brief for beta testers:** the surfaces a screen would settle and how each could fail (large font or display scale, landscape, DPI, OEM insets, scaled video surfaces), plus your assumptions and what you left out. "Compiles, not yet on a screen" is the right handoff state, not a risk to apologise for.
- **Docs wait for the user's test.** Don't touch `ROADMAP.md`, `docs/`, `.claude/rules/` or this file for new work until the user has tried it on a device and said it holds; until then the handoff report is the record. "Push" or "commit and push" means it was tested, unless the user says otherwise [judgement October 2026], so write the docs first and push them with the code. Code comments are not docs and ship with the code.

**Commits, branches and the remote**
- **Committing, pushing, creating remote branches, opening or editing PRs and pushing tags are the user's call.** Leave finished work uncommitted and say so. When told to commit, group related items (up to about 15 per commit) and keep fixes and features apart in the changelog.
- **Never destroy uncommitted work to get unstuck.** `reset --hard`, `checkout -- .`, `clean -fd` and `stash drop` over a dirty tree need an explicit request, and so does experimenting over one.
- **Every pull request targets `beta`, never `main`.** Branch from `beta` and open with `gh pr create --base beta`; a PR opened against `main` is retargeted (`gh pr edit --base beta`), not merged. Merge into `beta` only when CI is green and there are no conflicts, and only when the user says so, with a merge commit, never a squash: a squash folds several `Changelog:` sections into one and mangles the testers' post (`docs/ci.md`). `beta` is what testers follow: a PR builds APKs as artifacts and posts nothing, and the push that lands on `beta` posts the signed APK and its changelog to Telegram. `main` is what releases are cut from and moves only through the owner's `beta` -> `main` PR or their own pushes; a release names its target (`gh release create <tag> --target main`), because the default would tag `beta`.
- **Never commit secrets:** no keystore or signing material (`keystore/` is ignored for this), API keys, cookies, tokens or anything from a user's account.
- **Commit subjects are for whoever reads `git log` in a month:** imperative, 72 characters or fewer, naming the user-visible change rather than the files; a body for the reason when it isn't obvious.
- **AI attribution only when the work is almost all Claude's.** Then the commit may carry a `Co-Authored-By: Claude` trailer and the PR body may say it was made with Claude Code. Mixed or mostly human work carries none (no trailer, no "Generated with", no session links), and tags never do. This holds over any harness default either way.
- **Commits that change an APK end with a `Changelog:` section** of `- ` bullets describing only user-visible changes, each standing alone on one line. Only git trailers may follow it: `build.yml` publishes everything after the marker except lines shaped `Token: value`. Omit it for docs, CI and refactors.

```text
Add Home-focused Shorts controls

Changelog:
- Added an option to hide Shorts from Home and use the standard player elsewhere.
- Existing installations keep their current behavior by default.
```

- **The changelog is part of the product.** Users read every bullet. Start from what they will notice, name screens the way the app does, give the benefit rather than the mechanism, open with a clear verb (Added, Fixed, Improved), describe a fix as the bug looked to them, and read the list back as a user. Warm and plain: no jargon, hype, filler, emojis, internals, class or file names. Examples and the full guide: `docs/workflow.md`.
- **Public GitHub releases ship APKs only**; never attach `mapping.txt` or other deobfuscation files.

**Machine and tools**
- **On Windows, read and edit files with the file tools (Read, Edit, Write, Glob, Grep) and run commands in PowerShell, not `bash`.** Heredocs, `sed -i` and quote escaping misfire against Windows paths, CRLF and PowerShell/Git Bash differences, and a half-applied shell edit is worse than none. A Python script is still right for a mechanical sweep: write it with Write and run it with `py`. Scripts read and write bytes, or open files with `newline=""` [scar November 2026]: `Path.write_text` on Windows turns every LF into CRLF, so the whole file shows as changed and the real edit is lost in the diff. The tree is LF.
- **Scratch files go in `.probe/`** (gitignored, on the repo's drive), never the system temp or a harness scratchpad: edit scripts, AAR extractions and throwaway output, with `.probe/scratch/` for anything that isn't an InnerTube probe.
- **In a cloud session** (Linux, no Android SDK or device), Gradle may not run at all: CI on the PR is then the build, and the report says so.

---

## 2. Orientation

**Koda** (package `com.ivor.ivormusic`, GitHub `ivorisnoob/Koda`): an Android music and video player over YouTube Music. Kotlin, Compose, Material 3 Expressive. No official API keys: NewPipe Extractor plus direct InnerTube calls. `compileSdk` 37.1, `targetSdk = 36`, `minSdk = 26`.

**Koda is a family, and this repository is the Android one and the reference.** The siblings are separate repositories with their own instructions: **Koda for iPhone and Mac** (`Ivorisnoob/iKoda`, SwiftUI, iOS/macOS 26+), **Koda for Windows** (`Ivorisnoob/koda-windows`, WinUI 3 on .NET) and the **Koda Cloud** sync service (`Ivorisnoob/koda-cloud`, whose Rust client the `cloud/` folder builds in). They are native rewrites, not ports: no code is shared, so a change here never needs a matching edit there. But they import Android's backup file, so **the backup format is a cross-platform contract**: read `docs/identity.md` before changing a store's name or shape. A Linux app exists but is not announced; leave it out of public docs until the owner says so. The README's "Koda on other devices" table is where the family is listed.

MVVM with StateFlow and **no DI framework**: ViewModels build repositories directly, so several `YouTubeRepository` instances coexist and freshness across instances is a real concern. Repositories persist through SharedPreferences.

| Question | Code | Doc |
|---|---|---|
| Stream resolution, feeds, parsers | `data/youtube/`, `data/stream/`, behind the `data/YouTubeRepository.kt` front | `youtube-data.md`, `playback-streams.md` |
| Music playback, queue, notification, crossfade | `service/MusicService.kt`, `CrossfadeEngine` | `playback-music.md` |
| Video playback, PiP, captions, chapters | `ui/video/VideoPlayerViewModel.kt`, `video/` | `playback-video.md` |
| Screens, tabs, overlays | `MainActivity.kt`, `ui/home/HomeScreen.kt` | `screens.md` |
| Adding a setting | `data/ThemePreferences.kt` + 4 files + search index | `settings.md` |
| Sign-in, accounts, incognito, backup | `SessionManager`, `ProfileManager`, `AccountSwitcher`, `IncognitoMode`, `BackupRepository` | `identity.md` |
| Device video files | `data/LocalVideoRepository.kt`, `ui/video/DeviceVideosPage.kt` | `screens.md` |
| Subscriptions, blocklist | `SubscriptionActions`, `NotInterestedRepository` | `subscriptions.md` |
| Channels | `ui/channel/` | `channels.md` |
| Player look-and-feel, queue rows | `ui/player/`, `ui/components/QueueReorder.kt` | `player-ui.md` |
| Widgets | `widget/` | `widgets.md` |
| Listening history, Recap | `data/StatsRepository.kt`, `service/ListeningRecorder.kt`, `data/recap/`, `ui/recap/` | `recap.md` |
| Colors, shapes, motion | `ui/theme/` | `ui-conventions.md`, `DESIGN.md` |

---

## 3. Invariants

Breaking one is a bug even when it compiles. Reasons: `docs/rules.md`.

1. **Never hardcode a color.** Everything routes through `ColorScheme`. Only four exceptions, where the color is the data: YouTube Super Chat colors, `SponsorCategory.color` swatches, the Koda avatar colourways (`KodaAvatarColors`), and the cover colours a Recap draws (`RecapCoverColours`: the pressing's arcs, the calendar, the ridgeline, the room's tint).
2. **Never fetch a stream with the WEB client**, and never send a playback request whose User-Agent does not match the URL's `?c=` client (`uaForPlaybackUri()`), or googlevideo answers 403.
3. **Every googlevideo media fetch is a bounded ranged request** (`ChunkedStreamDataSource`). Never a plain `DefaultHttpDataSource` or unbounded GET.
4. **Never route a live stream through the progressive path.** The HLS manifest is the only usable source.
5. **A `MediaController` is touched only on its application thread.** From Glance, go through `withController`.
6. **Process-wide repository state is a closed list of twenty-one**: `LocalSubscriptionsRepository`, `NotInterestedRepository`, `SavedPlaylistsRepository`, `PlaylistRepository`, `LocalVideoPlaylistsRepository`, `VideoHistoryRepository`, `HiddenPlaylistsRepository`, `PlaylistModeStore`, `LikedSongsRepository`, `UploadCheckRepository`, `TasteProfileStore`, `KodaProfileStore`, `IncognitoMode`, the `visitorData` cache, `YouTubeRateLimit`, the video stream-resolution cache, `LastFmRepository` (settings/service cancellation and queue coordination), `KodaCloud` (one account per process, or two copies write the same ops) and `OfflineKeeper` (Keep offline: two copies would queue and delete the same songs), `ModeAccounts` and `ProfileSettings` (the profile per mode and whether settings are per profile, set in Settings and read by the switch, the service and the stores). Another needs the same justification (a write on one surface must be visible on another holding its own instance), not convenience. Shared OkHttp transport, transient buses (`VisualizerBus`, `WaveformStore`) and `StatsRepository`'s parse cache (keyed by the history file's size and time, so it cannot go stale) are not repository state.
7. **A ViewModel needing a setting at decision time does a fresh pref read.** `ThemePreferences` flows do not cross instances.
8. **`SettingsScreen`'s signature is the contract with `MainActivity`.** Add parameters; never reorder or restructure.
9. **Persisted enum constants and stored ids are frozen** (`PlayerStyle`, `SponsorCategory.apiName`, `MotionArtworkQuality`, `IconShape` ids...). Renaming resets every user's choice.
10. **No emojis in code comments or docs.**
11. **A `catch (Exception)` may not swallow a `CancellationException`.** Where the `try` body can suspend, or wraps a `Future`, the rethrow goes ahead of it: `catch (e: kotlinx.coroutines.CancellationException) { throw e }`, fully qualified so no import moves. Without it a cancelled coroutine reads as a logged failure and its caller goes on waiting for work that will never arrive; 171 blocks were in that position and now rethrow [drifts], 228 in all. Non-suspending blocks are left alone on purpose, and **a `future.get()` outside a coroutine keeps its catch-all**: a `ListenableFuture` listener runs on the main executor as a plain `Runnable`, where a rethrow takes the process down, and a property getter reading a released future must answer null. `PlaybackTileService.connect()` and `PlayerViewModel`'s controller connection are both that shape.

---

## 4. Silent failures

Compile-clean traps that fail at runtime. Each area's traps are listed in its `.claude/rules/` file, which loads when you open that area's code; these are the ones that cross areas.

| Trap | Symptom | Where |
|---|---|---|
| A release-notes file whose name is not exactly `versionName` | "What's new" never appears for that release, nothing logged | section 6 below |
| Removing core library desugaring | Every search throws `NoSuchMethodError` on API 26-32, compiles fine | section 6 below |
| `coerceIn(low, high)` where `low` can pass `high` | Throws an empty-range `IllegalArgumentException` on a degenerate input | general |

---

## 5. Settled decisions

Revisit one only with new evidence. One line each; the reasoning is in `docs/rules.md`.

- **The design language is not replaceable.** M3 Expressive is load-bearing (one `MaterialExpressiveTheme`, dozens of files on Expressive-only APIs). Specific radius/animation complaints are fair game; "a different UI" is a rewrite `DESIGN.md` rules out.
- **A music home is mostly artwork shelves.** [scar] Two shelf-less Spotlights were thrown away.
- **Two Homes share one data source** (`HomeViewModel` flows). Neither Home owns data the other lacks.
- **PO tokens are not the fix for stream extraction.** [verified August 2026] NewPipe's BotGuard provider is dead code on v0.26.5; the Android-reel/visionOS chain works without attestation.
- **Backups copy stores, not serialized models**, so new settings ride along free.
- **The rate-limit hold never gates playback.**
- **Search results are never filtered by the blocklist.**
- **Explicit playlist downloads retain an offline snapshot** (`DownloadedPlaylistStore`) - download intent, separate from Save, not automatic sync.
- **Saved playlists are references, never copies.** "Save as editable copy" is a separate, deliberate action and must not be folded into Save.
- **A custom app icon cannot reach the launcher.** Only the nearest preset `<activity-alias>` applies, and the UI must say so.
- **There is no master issue table.** Labels live on the issues.
- **Recap tells only what the device's own plays show.** No genres, moods, personality types or model-written sentences: the history holds none, and the only genre source is an outside service, declined November 2026.

---

## 6. Build, test, verify

```bash
./gradlew compileDebugKotlin     # .\gradlew on Windows
./gradlew testDebugUnitTest      # or one class: --tests '<FullyQualifiedTestName>'
```

- **Compile per item**, not once at the end, so a mistake stays attached to the change that caused it. No permission is needed.
- **Tests:** write a new test only for logic that matters: tricky, easy to break, or costly if wrong. Skip one-off things and minor changes. Run the tests for what you changed once, and the full suite once at the end; don't re-run passing tests or benchmark unless asked. Run lint when a change touches API levels, resources or the manifest, or when the user asks. For a bug that's hard to reproduce, or a risky change like a migration or a backup-format change, check as much as you need to.
- **Packaging stays in CI.** Never run `assemble*`, `bundle*`, a release variant or anything invoking R8 locally, and no emulator, `adb` or screenshots: hand screen checks back to the user. The one exception is `installDebug`: run it when the user asks, and in the look-and-feel loop run it after every change in place of `compileDebugKotlin` [judgement October 2026], then report that it installed. A PR into `beta` gets signed APKs built by `build.yml` as artifacts (`docs/ci.md`).
- Tests are a small JVM suite under `app/src/test/` for pure logic. `isReturnDefaultValues = true` is needed for `KLog`, and it stubs `org.json` to parse everything to nothing, so `testImplementation(libs.json.unit.test)` supplies a real one that every parser test depends on. [scar]
- **minSdk 26 and desugaring are load-bearing** [scar]: keep `isCoreLibraryDesugaringEnabled` with the `_nio` flavour (`desugar.jdk.libs.nio`), or NewPipe's search throws `NoSuchMethodError` on API 26-32. Anything above API 26 needs a `SDK_INT` guard and a fallback; lint's API check is the net. Android 8 and 9 have no MediaStore Downloads or `RELATIVE_PATH`, so downloads and saved images go to Koda's own folders there.
- Versions: `versionCode`/`versionName` in `app/build.gradle.kts`; dependencies only in `gradle/libs.versions.toml`.
- **Every release ships its highlights, written before the version is tagged.** They are what the app shows: the "What's new" sheet on the first launch after updating, and the update dialog on older installs.
  1. Bump `versionName` and `versionCode`.
  2. Write `app/src/main/assets/release-notes/<versionName>.md`: three to six `- ` bullets, one line each, nothing else (no heading; a seventh bullet is dropped). The file name must equal `versionName` exactly, or the sheet silently shows nothing.
  3. Write them like the changelog (section 1), but pick only what someone would update for: new things first, at most one bullet of fixes, each readable on a phone at a glance.
  4. Commit the file with the version bump, so the release APK contains it.
  5. In the GitHub release, put the same bullets at the top under `## Highlights`, then the full changelog under its own heading. Older installs read that section from the release body; without it they show a generic line.
  6. Check both on a debug build before publishing: Settings -> Software Update has "What's new in this version" and "Preview update dialog".
  7. Read `announcements.md` on `main`: every entry in it reaches every user of the new version, so remove test entries (`docs/announcements.md`).
- The emulator and `adb` are the user's to run (debug package `com.ivor.ivormusic.debug`); details in `docs/workflow.md`.

---

## 7. Keeping this true

- **Once the user has tested work, it updates `ROADMAP.md`** (a shipped item or fixed defect is deleted; the file keeps no history), then fixes any prose in `docs/`, `.claude/rules/` or here that leaned on the old behaviour. Untested work is recorded in the handoff report only, and a request to push counts as tested unless the user says otherwise (section 1).
- **A new fact goes in its area's doc**, marked `[verified]`, `[scar]` or `[judgement]`. If it is one of the rules most often needed in that area, it also gets a line in the area's `.claude/rules/` file. It earns a line in this file only if every session needs it.
- Re-derive `[drifts]` numbers before quoting them; `DESIGN.md` carries its own copies.
- GitHub issues are the task list. Every open issue carries `area:` (interface/playback/foundations/reach), `size:` (XS-XL, effort) and `priority:` (P0-P3, user impact). Details in `docs/workflow.md`.
