# CLAUDE.md

Guidance for Claude Code in this repository. **This file is the source of truth**; `Agents.md` points here. It is deliberately short: it holds the rules, the invariants, the silent-failure index and a summary of every area. **The full reasoning, measurements and scars live in `docs/`, one file per area - read the relevant file before changing code in that area.** They are not imported, so nothing there costs context until you open it.

Markers: **[verified <month year>]** probed live, trust until YouTube changes; **[judgement]** a design call, argue with the reason; **[scar]** broke in production once, do not undo without understanding it; **[drifts]** counts and line numbers, re-derive before quoting. Full legend: `docs/workflow.md`.

| Doc | Read before touching |
|---|---|
| `docs/workflow.md` | Full operating rules, build/test detail, how docs and issues are tracked |
| `docs/rules.md` | The reasoning behind every invariant and settled decision below |
| `docs/youtube-data.md` | `data/youtube/` behind `YouTubeRepository`, InnerTube parsers, clients, visitorData, rate limiting |
| `docs/playback-music.md` | `MusicService`, queue occurrences, crossfade/AutoMix, speed, visualizer, lyrics |
| `docs/playback-streams.md` | Stream resolution, NewPipe budgets, ranged requests, caches, quality/HDR, seeking |
| `docs/playback-video.md` | `VideoPlayerViewModel`, minimize transition, video queue/resume, captions, SponsorBlock, live, Shorts |
| `docs/screens.md` | Navigation, Home tabs, overlays, device videos, the three playlist kinds, video options sheet |
| `docs/subscriptions.md` | Subscriptions (account + local), RSS feed, import/export, "Don't recommend" |
| `docs/channels.md` | Channel pages, tabs, grids, artist cross-links |
| `docs/settings.md` | Adding a setting, settings pages, app icon, updater, theming |
| `docs/announcements.md` | `announcements.md` on `main`: the owner's notes to users, their format, types and rules |
| `docs/lastfm.md` | Last.fm credentials, browser authorization, scrobbling, privacy and sync |
| `docs/identity.md` | Auth, profiles/switching, incognito, backup and restore |
| `docs/player-ui.md` | Player styles, scrubber, waveform, motion artwork, queues, option sheets |
| `docs/widgets.md` | Glance widgets |
| `docs/recap.md` | The listening history store and its recorder, the Recap engine, story, cards and share images |
| `docs/ui-conventions.md` | Images, thumbnails, snackbars, motion, interface scale |
| `docs/ci.md` | GitHub workflows, APK size, Telegram beta/release posts |

`DESIGN.md` is the public design-system doc; `ROADMAP.md` holds only what is next: open bugs, **Known defects** (check there before re-diagnosing a bug) and planned work, with no shipped history.

---

## 1. Operating rules

Shipped consumer app with real users. The bar is "would someone using this daily on their phone be happy", not "it compiles". Full version with the reasoning: `docs/workflow.md`.

**How to work**
- **Check whether the thing already exists before building it.** "Add X" is often "X is broken or unreachable". Trace draw site -> parameter -> call site -> host and report what you found.
- **Probe rather than reason, on the artifact actually running.** InnerTube: the probe recipe in `docs/youtube-data.md`. Libraries: `javap -c -p` on the AAR under `~/.gradle/caches/modules-2/files-2.1/<group>/<artifact>/<version>/`.
- **Bug reports: read history before theorising.** `git log -S"<symbol>" -- <file>`. Recent commits, including your own, are the leading suspects.
- **Refuse to invent an InnerTube shape.** If an endpoint cannot be probed, say "blocked, here is what I need" rather than writing a parser from recall.
- **Think the feature through first:** the real use case, every state (loading, empty, error, offline, signed out, one item, hundreds, long titles, missing art), what it does to mini-player / video overlay / PiP / nav bar / sheets / landscape / back, and feel (springs, M3 Expressive, hit targets, haptics).
- **Ask once, up front, batched, with 2-3 concrete options** - only where the answer changes the size of the work or leaves a real design decision open. Never ask what the code or convention settles.
- **Do not do the minimum.** If the real problem is a layer below the symptom, fix it there and say why.
- **Mechanical multi-file edits go through a Python script** that asserts each anchor matches exactly once and asserts post-conditions. **Read the result before compiling** - it compiling proves nothing. [scar]
- **For look-and-feel work, run the short loop: build it, put it on the device, let the user judge it on the screen.** [judgement October 2026] A one-line request, a small change, `installDebug` when asked, a one-word verdict, the next change. It is what made the mini player, the page colours and the profiles go well:
  - **Pick, then be corrected.** When the user says "whichever you think", choose and build rather than asking; a wrong pick seen on a screen is fixed in one pass, and a question costs a round.
  - **Small steps, each one installed.** A design reached in eight small rounds was never far enough off to go badly wrong.
  - **Offer alternatives as things to try, not to read.** Build option 1, wait for the verdict, build option 2. Sketch in ASCII first only when the options differ in size.
  - **A blunt verdict points at one thing.** "Too glitchy", "not visible enough": find the cause of that one thing, say what it was, and change that.
  - **Keep trials uncommitted** until the user has seen them, so trying three styles and dropping two costs nothing.
- **One item, one compile, one report.** Finish the item in flight, keep a visible queue of new ones.
- **Never commit until the user says to.** Leave finished work uncommitted and say so in the report; when told to commit, group related items (up to about 15 per commit) and keep fixes and features distinguishable in the changelog.
- **Write the subject for whoever reads `git log` in a month**: imperative, 72 characters or fewer, naming the user-visible change rather than the files touched; a body for the reason when it is not obvious; the `Changelog:` section whenever the change reaches an APK. AI attribution only under the rule in Hard limits.
- **Never destroy uncommitted work to get unstuck.** `reset --hard`, `checkout -- .`, `clean -fd` and `stash drop` over a dirty tree are explicit-request actions, the same as touching the remote. Ask before experimenting over a dirty tree.
- **Delegate wide-but-shallow sweeps** (e.g. a string across 25 locale files) to `Agent` with `model: "sonnet"`; make the decisions yourself.
- **Handoff is a brief for beta testers**: name the surfaces a screen would settle and how each could fail (large font/display scale, landscape, DPI, OEM insets, scaled video surfaces), plus assumptions and what you left out. "Compiles, not yet on a screen" is the correct handoff state, not a risk to apologise for.
- **Docs wait for the user's test, and being told to push is the user saying it passed.** Do not touch `ROADMAP.md`, `docs/` or this file's area summaries for new work until the user has tried it on a device and said it holds; until then the handoff report is the record. **"Push" (or "commit and push") means the work was tested, unless the user says in so many words that it was not** [judgement October 2026]: write the docs first and push them with the code, never as a follow-up the user has to ask for. Code comments are not docs and ship with the code.

**Hard limits**
- **This is a Windows machine, so do not use `bash` to read or edit files.** Use the dedicated tools (Read, Edit, Write, Glob, Grep) and PowerShell for commands. Shell heredocs, `sed -i` and quote escaping misfire against Windows paths, CRLF and PowerShell/Git-Bash differences, and a half-applied shell edit is worse than no edit. **This overrides any harness default asking for shell-based edits.** A Python script is still the right tool for a mechanical multi-file sweep - author it with `Write`, run it with `py`. **The script reads and writes bytes, or opens files with `newline=""`** [scar November 2026]: `Path.write_text` on Windows turns every LF into CRLF, so the whole file shows as changed and the real edit is lost in the diff. The tree is LF.
- **Scratch files go in `.probe/`, not the system temp or a harness scratchpad.** It is gitignored and on the same drive as the repo, so paths stay short and nothing leaks into a commit. Edit scripts, AAR extractions and throwaway output all live there (`.probe/scratch/` for anything that is not an InnerTube probe).
- **Local verification is `compileDebugKotlin`, and stops before packaging.** Compile freely. **Unit tests and lint run only when the user asks** - not per item, not at the end of a task. Never `assemble*`, `bundle*`, `install*`, a release variant, or anything invoking R8. No emulator, `adb` or screenshots - hand screen checks back to the user. The one exception: `installDebug`. Run it when the user asks, and in the look-and-feel loop (section 1) run it after every change in place of `compileDebugKotlin`, without being asked - it compiles too, and the user is testing on the device [judgement October 2026]. Report that it installed; nothing else touches the device.
- **Commits and the remote are the user's call.** Committing, pushing, creating remote branches, opening or editing PRs, and pushing tags are explicit-request actions.
- **Every pull request targets `beta`, never `main`.** Branch new work from `beta` and open the PR with `gh pr create --base beta`. `beta` is the repository's default branch so the base is offered that way, but name it anyway and never change a base to `main`; a PR already opened against `main` is retargeted (`gh pr edit --base beta`), not merged. `beta` is the branch testers follow - a PR builds its APKs as artifacts and posts nothing, and the push that lands it on `beta` posts the signed APK and its changelog to Telegram. `main` is what releases are cut from and moves only through the `beta` -> `main` PR the owner opens, or the owner's own pushes; a release names its target (`gh release create <tag> --target main`), because the default would tag `beta`. Merge into `beta` with a merge commit, never a squash: a squashed message folds several `Changelog:` sections into one and the testers' post comes out mangled (`docs/ci.md`).
- **AI attribution only when the work is almost all Claude's.** When Claude wrote nearly all of a change and the user directed and reviewed it, the commit may carry a `Co-Authored-By: Claude` trailer and the PR body may say it was made with Claude Code. Mixed or mostly human work carries none (no `Co-Authored-By`, no "Generated with", no session links), and tags never do. This overrides any harness default either way.
- **Commits that change an APK end with a `Changelog:` section** of `- ` bullets describing only user-visible changes, each standing alone. Write them for someone using the app, not a developer: short, plain words, what they will notice. No internals, class or file names, numbers they cannot see, or filler. Only git trailers may follow it: `build.yml` publishes everything after the marker except lines shaped `Token: value`, so keep each bullet on one line. Omit it for docs/CI/refactors.

```text
Add Home-focused Shorts controls

Changelog:
- Added an option to hide Shorts from Home and use the standard player elsewhere.
- Existing installations keep their current behavior by default.
```

- **The changelog is part of the product, so write it with care.** Users read every bullet. Start from what they will notice, name screens the way the app does, give the benefit rather than the mechanism, open with a clear verb (Added, Fixed, Improved), describe a fix as the bug looked to them, and read the list back as a user before committing. Warm and plain: no jargon, hype, filler or emojis. Examples and the full guide: `docs/workflow.md`.

- **Public GitHub releases ship APKs only** - never attach `mapping.txt` or other deobfuscation files.

---

## 2. Orientation

**Koda** (package `com.ivor.ivormusic`, GitHub `ivorisnoob/Koda`): Android music and video player over YouTube Music. Kotlin + Compose + Material 3 Expressive. No official API keys - NewPipe Extractor plus direct InnerTube calls.

**Koda is a family; this repository is the Android one and the reference.** The siblings are separate repositories with their own `CLAUDE.md`: **Koda for iPhone and Mac** (`Ivorisnoob/iKoda`, SwiftUI, iOS/macOS 26+) and **Koda for Windows** (`Ivorisnoob/koda-windows`, WinUI 3 on .NET). They are native rewrites, not ports: nothing here is shared code, so a change here never needs a matching edit there, but they import Android's backup file, so **the backup format is a cross-platform contract** - read `docs/identity.md` before changing a store's name or shape. A Linux app exists but is not announced yet; leave it out of public docs until the owner says so. The README's "Koda on other devices" table is where the family is listed.

MVVM with StateFlow and **no DI framework**: ViewModels build repositories directly, so several `YouTubeRepository` instances coexist and cross-instance freshness is a real concern. Repositories persist through SharedPreferences.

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
6. **Process-wide repository state is a closed list of eighteen**: `LocalSubscriptionsRepository`, `NotInterestedRepository`, `SavedPlaylistsRepository`, `PlaylistRepository`, `LocalVideoPlaylistsRepository`, `VideoHistoryRepository`, `HiddenPlaylistsRepository`, `LikedSongsRepository`, `UploadCheckRepository`, `TasteProfileStore`, `KodaProfileStore`, `IncognitoMode`, the `visitorData` cache, `YouTubeRateLimit`, the video stream-resolution cache, `LastFmRepository` (settings/service cancellation and queue coordination), `KodaCloud` (one account per process, or two copies write the same ops) and `OfflineKeeper` (Keep offline: two copies would queue and delete the same songs). A nineteenth needs the same justification (a write on one surface must be visible on another holding its own instance), not convenience. Shared OkHttp transport, transient buses (`VisualizerBus`, `WaveformStore`) and `StatsRepository`'s parse cache (keyed by the history file's size and time, so it cannot go stale) are not repository state.
7. **A ViewModel needing a setting at decision time does a fresh pref read.** `ThemePreferences` flows do not cross instances.
8. **`SettingsScreen`'s signature is the contract with `MainActivity`.** Add parameters; never reorder or restructure.
9. **Persisted enum constants and stored ids are frozen** (`PlayerStyle`, `SponsorCategory.apiName`, `MotionArtworkQuality`, `IconShape` ids...). Renaming resets every user's choice.
10. **No emojis in code comments or docs.**
11. **A `catch (Exception)` may not swallow a `CancellationException`.** Where the `try` body can suspend, or wraps a `Future`, the rethrow goes ahead of it: `catch (e: kotlinx.coroutines.CancellationException) { throw e }`, fully qualified so no import moves. Without it a cancelled coroutine reads as a logged failure and its caller goes on waiting for work that will never arrive; 171 blocks were in that position and now rethrow [drifts], 228 in all. Non-suspending blocks are left alone on purpose, and **a `future.get()` outside a coroutine keeps its catch-all**: a `ListenableFuture` listener runs on the main executor as a plain `Runnable`, where a rethrow takes the process down, and a property getter reading a released future must answer null. `PlaybackTileService.connect()` and `PlayerViewModel`'s controller connection are both that shape.

---

## 4. Silent failures

Compile-clean, fail-at-runtime traps. Each is a scar; the doc has the story.

| Trap | Symptom | Doc |
|---|---|---|
| Bottom sheet content that does not scroll | Rows clipped away, nothing logged, identical at 0 and 300 items | `screens.md`, `player-ui.md` |
| Segmented rows as separate items of a list with its own `spacedBy` | The group falls apart into loose cards; nothing logged | `ui-conventions.md` |
| A connected `ToggleButton` group on a card left on default colours | Unselected buttons blend into the card and only the chosen one reads as a button. Pass `settingsChoiceButtonColors()` (unselected is 10% of the accent), or use `SettingsChoiceRow` | `ui-conventions.md` |
| Widget content overrunning its size bucket | Silent clipping; `LocalSize.current` reports the bucket, not the cell | `widgets.md` |
| `LazyGridScope.items` member shadows the list extension | Fails on argument names rather than falling through | `channels.md` |
| A setting missing from `buildSettingsSearchIndex` | Unfindable by search, no compile error | `settings.md` |
| A release-notes file whose name is not exactly `versionName` | "What's new" never appears for that release, nothing logged | section 6 below |
| An announcement written in `announcements.md` on `beta` | No phone ever sees it: the app reads `main` only, and the release merge can overwrite `main`'s copy | `announcements.md` |
| A `HomeViewModel` property declared below the init collector that touches it | Unset, or reset by its own initialiser afterwards; compiles | `subscriptions.md` |
| A store renamed but not renamed in `BackupRepository` | Silently drops out of every backup taken afterwards | `identity.md` |
| NewPipe's playlist extractor signed out | Returns zero items and throws nothing | `youtube-data.md` |
| `subscription/subscribe` and `youtubei/v1/feedback` signed out | Answer HTTP 200 having done nothing | `youtube-data.md`, `subscriptions.md` |
| Timedtext `&fmt=` appended rather than replaced | Returns srv3 XML under a `text/vtt` MIME type | `youtube-data.md` |
| A per-call-site wiring parameter defaulting to null | Feature ships half-wired, nothing compile-fails | `screens.md`, `player-ui.md` |
| A tab-index hand-off assigned across the video toggle | Tab 2 is two different screens, and `selectedTab`'s `videoMode` key discards the write; use `goToTab` | `screens.md` |
| Queue row keys qualified by index | `animateItem` has nothing to animate | `player-ui.md` |
| A ViewModel (or anything else) setting a restored or rearranged queue with `setMediaItems` while shuffle is on | The service sees a new queue and shuffles it again; restore through `CMD_RESTORE_PLAYBACK`, rearrange in the service | `playback-music.md` |
| A queue reorder done as one `moveMediaItem` per row | A timeline per row to every controller: a 5,000-song shuffle floods the notification, Auto and the app. Use `Player.arrangeAs` | `playback-music.md` |
| Media3's notification rebuilds left ungated | Every queue edit re-posts the cover, and notification-reading apps report new artwork every few seconds; `MediaNotificationGate` | `playback-music.md` |
| A new history/search/stats write not gated on `IncognitoMode` | Records silently while the switch says it is paused | `identity.md` |
| A profile-scoped store left in `BackupRepository`'s raw preference copy | Restores onto whichever profile is that device's legacy one | `identity.md` |
| Cookies captured from the page URL rather than the `music.youtube.com` jar | "Logged in but anonymous" | `identity.md` |
| A login identified by its cookie string | Google rotates cookies hourly, so the first rotation reads as a different account and the write stops | `identity.md` |
| A response applied to the active profile rather than the session it was sent for | A switch mid-flight files one account's cookies, expiry verdict or name onto another | `identity.md` |
| An active-profile change without `AccountSwitcher.prepareForActiveProfile` as `setActive`'s `beforePublish` | Process-wide stores keep the last profile's likes and subscriptions, and their next write files them under the new one | `identity.md` |
| An adaptive manifest or playlist served from the playback cache | Live stalls at the live edge; seeking behind it still works | `playback-streams.md` |
| Behind-live measured from the window end rather than the target live offset | A live stream reads a permanent -0:15 and never says LIVE | `playback-video.md` |
| A zooming `PlayerView` without `keepKnownAspectRatio` | With Smooth motion's graph the player reports no video size, so zoom-to-fill changes nothing | `playback-video.md` |
| An effect-graph rule keyed on Smooth motion alone rather than `playerHasEffectGraph()` | A player carrying only the shader stage misses it: paused, it went fullscreen as a small rectangle in one corner | `playback-video.md` |
| A GLSL name that is a reserved word (`flat`, `packed`) | Compiles as Kotlin; on the phone that one shader fails to build and its frames are copied instead. Run `.probe/scratch/video-shaders/validate.py` | `playback-video.md` |
| A lossless row (`LosslessStreamUri` fragment) written through the music cache, or a new cache writer that does not skip it | FLAC bytes under the song id are later served as the YouTube stream | `playback-streams.md` |
| `MediaExtractor` asked for the track of the lossless server's FLAC-in-MP4 | Throws `IllegalArgumentException` from `getTrackFormatNative`; a complete download is retried and leaked. Read it with `Mp4FlacDemuxer` | `playback-streams.md` |
| jaudiotagger's `Artwork` overloads on a FLAC (`FlacTag.setField(Artwork)`) | `javax.imageio` is missing on Android: the whole tag write fails and the file ships untagged. Use `FlacTag.createArtworkField` | `playback-streams.md` |
| Removing core library desugaring | Every search throws `NoSuchMethodError` on API 30-32, compiles fine | section 6 below |
| Removing core library desugaring | Every search throws `NoSuchMethodError` on API 26-32, compiles fine | section 6 below |
| Reading `play_history*.json` as one JSON array | Since November 2026 it holds one play per line; an array parser reads nothing. Read through `StatsRepository.readHistory`; a backup takes `exportForBackup` | `recap.md` |
| A play recorded from a screen or ViewModel | Lost whenever the app's screen is gone (swiped away, headset, Auto) and doubled beside the service's; only `ListeningRecorder` writes the history | `recap.md` |
| A Recap window slot whose cover changes in place | `onGloballyPositioned` does not fire for a new callback alone, so the window keeps the old cover; report through `RecapStoryScope.slot`, which re-reports on change | `recap.md` |
| A swipe-to-dismiss row in a lazy list brought back under the same key | Its saved swipe state comes back with it: the row returns still swiped away, as an empty strip. Snap it to settled when composed | `screens.md` |
| A queue index held across a suspension point | The queue is replaced under it; playback lands on the wrong track | `playback-music.md` |
| A start song absent from the list it is played from | Clamped to index 0, so a tap on one song plays another | `playback-music.md` |
| Catching `Exception` around a suspend body | Swallows `CancellationException`, breaks cooperative cancellation | `playback-streams.md` |
| A coroutine timeout around a blocking `fetchPage()` | Never fires early; the caller waits for the work it is abandoning | `playback-streams.md` |
| `VideoStreamResolutionCache.clear()` called from inside a resolution | Cancels every resolution in flight, the calling one included; use `dropResolved()` | `playback-streams.md` |
| A playback 403 refreshing visitorData without the failing URL | A late refusal from an old queue or ladder throws away the good token that replaced it; pass `failedUrl` | `youtube-data.md` |
| A lyrics cascade hold-back set after the list jumps | One frame draws every line already moved: the whole lyrics flash on each line change | `playback-music.md` |
| Media library session grants only session commands, or search omits its completion notification | Auto cannot browse, or search stays loading | `playback-music.md` |
| The plain `ANDROID` client used as a resolver | `OK` with a full `adaptiveFormats` and no `url` on any entry | `youtube-data.md` |
| An `<activity-alias>` addressed with `context.packageName` as its class package | Apply is a no-op on any build with an `applicationIdSuffix`, works on release | `settings.md` |
| A preview drawable using a platform-styled widget | Draws in the device's accent, differs on every phone | `widgets.md` |
| `LocalWindowInfo.containerDpSize` or `Configuration.screenWidthDp` used as a layout size | Right at 100%, wrong at any other in-app Display size: the player drew as a box short of the screen (#291). Use `windowDpSize()` | `ui-conventions.md` |
| A parser writing "Unknown ..." where a response named nothing | Screens test `isNotBlank()`, so the made-up text is drawn as a real channel and can be blocked or searched on. Leave it blank (`isMissingChannelName`); songs use `UNKNOWN_ARTIST` / `UNKNOWN_TITLE` | `youtube-data.md` |
| `findObjectsByKey(root, ...)` then the first hit, for something with one home | Returns another object once the key appears twice (a featured channel's Subscribe state comes before the header's); nothing logged. Use `firstObjectByKey(container, root, key)`, and `entityKeyNames` for entities | `youtube-data.md` |
| `coerceIn(low, high)` where `low` can pass `high` | Throws an empty-range `IllegalArgumentException` on a degenerate input | general |

---

## 5. Settled - do not re-litigate

One line each; the reasoning is in `docs/rules.md`.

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
./gradlew testDebugUnitTest      # only when the user asks
```

- Compiling needs no permission; compile **per item**, not once at the end. Tests and lint are the user's call (section 1); writing a test alongside new logic is fine, running it is not. No APKs or R8 locally - a PR into `beta` gets signed APKs built by `build.yml` as artifacts, and testers get one on Telegram when the work lands on `beta` (`docs/ci.md`).
- Tests are a small JVM suite under `app/src/test/` for pure logic. `isReturnDefaultValues = true` is needed for `KLog`, and it stubs `org.json` to parse everything to nothing - `testImplementation(libs.json.unit.test)` supplies a real one, and every parser test depends on it. [scar]
- **minSdk 26 and desugaring is load-bearing** [scar]: keep `isCoreLibraryDesugaringEnabled` with the `_nio` flavour (`desugar.jdk.libs.nio`), or NewPipe's search throws `NoSuchMethodError` on API 26-32. Anything above API 26 needs a `SDK_INT` guard and fallback; lint's API check is the net (it found 27 when the floor came down from 30, `c620dad`). Android 8 and 9 have no MediaStore Downloads or `RELATIVE_PATH`, so downloads and saved images go to Koda's own folders there.
- Versions: `versionCode`/`versionName` in `app/build.gradle.kts`; dependencies only in `gradle/libs.versions.toml`.
- **Every release ships its highlights, and they are written before the version is tagged.** They are what the app shows people: the "What's new" sheet on the first launch after updating, and the update dialog on every older install. The steps, in order:
  1. Bump `versionName` and `versionCode`.
  2. Write `app/src/main/assets/release-notes/<versionName>.md`: three to six `- ` bullets, one line each, nothing else in the file (no heading; a seventh bullet is dropped). The file name must equal `versionName` exactly, or the sheet silently shows nothing.
  3. Write them the way the changelog is written (section 1), but pick: only what someone would update for. New things first, at most one bullet of fixes, no internals. Each bullet stands alone and is read on a phone in a glance.
  4. Commit the file with the version bump, so the APK built for the release contains it.
  5. When publishing the GitHub release, put the same bullets at the top of the notes under a `## Highlights` heading, then the full changelog under its own heading. Older installs read that section out of the release body; a release without it shows a generic line in place of the reasons to update.
  6. Check both before publishing: on a debug build, Settings -> Software Update has "What's new in this version" and "Preview update dialog". Old files stay in the folder; they are a few hundred bytes each.
  7. Read `announcements.md` on `main`: every entry in it reaches every user of the new version. Remove test entries (`docs/announcements.md`).
- Emulator/`adb` are the user's to run (debug package `com.ivor.ivormusic.debug`); details in `docs/workflow.md`.

---

## 7. Area summaries

The rules most often needed in each area. Each is a summary; open the doc before editing.

### YouTube data layer -> `docs/youtube-data.md`
- **`YouTubeRepository` is a front that only delegates.** The code is in `data/youtube/` (transport, one class per area, parsers as top-level functions) and `data/stream/`; a new call goes in its area's piece plus a one-line function on the front. Parsers are pinned by `ParserFixturesTest` against reduced live responses (`.probe/parser_fixtures.py`).
- **Every search asks InnerTube first**; `searchFallbackAllowed` keeps NewPipe out of a real "no results", a 429 hold and a bot-check verdict.
- Two mechanisms: **NewPipe** (stream and search fallbacks) and **raw InnerTube JSON over OkHttp** parsed by hand with `org.json` (`findObjectsByKey`, `findContinuationTokens`, `getRunText()`), no kotlinx-serialization.
- **Probe first, never parse from memory**: `py .probe/probe.py <endpoint> '<json>' [--music]` (never commit `.probe/`). Signed-in probes sign SAPISIDHASH **per origin**; confirm a session by `logged_in: 1`, never HTTP 200. Note "verified <month year>" in the parser's KDoc.
- Clients: WEB for browse/next/engagement, WEB_REMIX for music.youtube.com, **one direct visionOS `/player` under Koda's own visitorData for music, video and Shorts** (NewPipe's Android-reel/visionOS chain only as the fallback - each extraction mints three fresh visitor ids), ANDROID_VR -> IOS only as last-resort fallback and caption source. `YouTubeRequestLedger` logs per-open request counts under `YTRequests`. **Plain `ANDROID` is SABR-only - no URLs.** Pinned client versions need periodic bumps (HTTP 400 on browse = too old).
- **`visitorData` rides on every InnerTube call**; a missing one now gets `LOGIN_REQUIRED`, and a googlevideo 403 means remint (`refreshVisitorDataAfterPlaybackFailure(failedUrl)`), not a UA problem. A refusal is traced to the token that signed it through the URL's `ei`, so a stale URL replaces nothing; a new token is vetted by its last byte before music or video plays on it (`PlayerSession.visionOsVetted`).
- Music metadata comes from **links and page types** (`MUSIC_PAGE_TYPE_ARTIST/ALBUM`), never subtitle positions; release type/year are data (`Song.albumId`, `releaseType`, `releaseYear`).
- Signed out: public browse ids work anonymously, **account browse ids return a valid empty shell** (gate on `isLoggedIn()`), playlists come back as `lockupViewModel`s. Continuations answer under `appendContinuationItemsAction` (`continuationItemsOrNull`), and token scoping matters.
- **Missing text is blank, never invented**, and a value with one home is read from its container (`firstObjectByKey`), an entity by its key (`entityKeyNames`); `findObjectsByKey` is for collecting a list.
- **Only HTTP 429 arms `YouTubeRateLimit`**, which gates discretionary fan-out and Shorts prefetch only. Work nobody asked for runs under `RequestPriority.Automatic`, so a hold keeps it on the device; what a person asked for always goes out. One `/next` feeds many features - be frugal per user action.

### Music playback -> `docs/playback-music.md`
- `MusicService` (Media3 `MediaLibraryService`) + `PlayerViewModel` over a `MediaController`. Video is a separate pipeline: the ViewModel owns the player and `VideoPlaybackService` only wraps it in a media session.
- **`MusicService` is a shell over collaborators** in `service/` (browse tree, requested items, stream resolver, warmer, AutoMix profiling, waveform, recovery, automatic crossfades, progress ticker, checkpoints, sleep timer, headset buttons), listed in its Collaborators section; pure decisions go in `service/core/` with no Android imports. A new responsibility gets a collaborator, not more service. Ones that launch work are `by lazy`, built from the service's scopes.
- **The timeline is the play order.** Both engines use `UnshuffledShuffleOrder`, so with the shuffle flag on the player still walks the timeline in order, and shuffling rearranges the timeline itself (`QueueShuffle`, laid out by `Player.arrangeAs` in four calls). Queue screens draw `currentQueue`; a drag is one `moveMediaItem`. Off restores the order shuffling replaced. A Shuffle button sets the mode (`playQueueShuffled`), it does not play a shuffled copy.
- **Adding while shuffled**: Add to queue goes after the current song and the rows the listener queued earlier (`userQueuedIds`), Play next after the current song, recommendations at the end. `QueueShuffle.follow` keeps the remembered order in step, so they stay sensible when shuffle goes off.
- **The media notification is gated** (`MediaNotificationGate` in `onUpdateNotification`): Media3 re-posts it, cover and all, on every timeline change without comparing.
- **Anchor on the queue occurrence (`MusicQueueItem.id`), never an index or media id**, for anything planned across a suspension: crossfades, pending skips, prefetch, validation, error retries. Read `MusicServiceOccurrenceTest` and `CrossfadeEngineTest` before touching this.
- `replaceMusicSource` keeps index, position and play intent - replacing a stream is not a restart. Queue replacement is one atomic `setMediaItems`.
- Crossfades cancel on seeks and mode changes; clock checks use a net-displacement budget (1100ms), not a tight absolute cap - two earlier caps abandoned every fade. [scar]
- **AutoMix is a port of iOS's** (`service/automix/`: whole-song analysis stored per song, iOS's planner, gain and filter curves per song's own time); a mix loads 8 s ahead, logs every abandon, and the cover dissolves without animating the song change twice (`arrivedByAutoMix`).
- The user's speed is the engine's baseline (`setBaseSpeed`, floor 0.1x from Media3), and so is pitch (`setBasePitch`, behind the off-by-default Pitch control; off means the recorded key at once); session extras are replaced, not merged - publish via `publishSessionState`.
- **The listening history is written by the service**: `ListeningRecorder`, over the pure `ListeningLedger`, sampled every 250 ms from the audible player beside the Last.fm tracker. A play is recorded once heard for 15 s and its measured time (`listenedMs`) amended as it goes; repeat-one is a new play each time round. `PlayerViewModel` only reports the account-side play.
- Visualizer reads Koda's own PCM (`VisualizerAudioProcessor`), so no RECORD_AUDIO. Lyrics layout belongs to `SyncedLyricsView`, which reads the alignment setting itself (left by default), rests the sung line a third of the way down, cascades line changes, and draws a duet as a conversation from the provider's per-line singer (`LrcLine.voice`). `notify()` catches `SecurityException`.

### Streams, caching, quality -> `docs/playback-streams.md`
- NewPipe `fetchPage()` blocks; **bound the wait, not the work** (`NewPipeAudioSource.withinBudget` detaches on `newPipeScope`). Rethrow `CancellationException` ahead of a general catch wherever the `try` body can suspend.
- `DeferredSingleFlight`: no resolution work inside `ConcurrentHashMap.compute*`.
- All googlevideo bytes go through bounded ranged requests (10 MB chunks); downloads use their own ranged loop with resumable checkpoints.
- **Music and video have separate caches.** Music is the user-sized LRU; video/Shorts is an uncapped transient cache. Turning a cache switch off makes it read-only, not bypassed; the preload switch gates work.
- **Adaptive manifests, playlists and live segments never touch a playback cache** (`isUncacheablePlaybackUrl`). [scar]
- Music downloads have their own quality (`currentDownloadMusicQuality`: `high` itag 140, `saver` itag 139, AAC/M4A only), carried on the request; until one is stored it follows the old streaming-quality rule.
- Scrubs seek `CLOSEST_SYNC`, precise jumps `EXACT`. Quality ladders are highest-first; HDR is opt-in, merged from a raw visionOS `/player`, and `dynamicRange` is part of a quality's identity. `VideoStreamResolutionCache` shares ladders across surfaces.

### Video playback -> `docs/playback-video.md`
- `VideoPlayerViewModel` owns its `ExoPlayer` (built lazily); `VideoPlaybackService` borrows it for the media session and never releases it. Load is two phases: stream qualities, then one `/next` for everything else - add no extractions.
- `VideoPlayerViewModel` is split into `video/` (`CommentThreadController`, `LiveSession`, `VideoRecovery`, `VideoLoader`), with pure logic in `video/core/` (`VideoRecoveryPolicy`, `LiveChatBuffer`, `pickStartingVideoQuality`). It keeps the `ExoPlayer` and the media source; a new responsibility gets a part, not more ViewModel.
- `VideoWatchTracker` owns history qualification, local progress and authenticated watch-time reports, rechecking history-off/incognito/profile before remote writes. The local history keeps 1,000 watches in one preference string, rewritten per watch; more than that wants a file store like the music history's.
- Mini-to-expanded is the music player's container transform (`PlayerContainerTransform.kt`, shared with `ExpandablePlayer`); portrait uses a TextureView except HDR and vertical live, which keep the curtain (`supportsAnimatedMinimize`). Never read transition progress in composition; only one view holds the surface.
- `VideoQueue` is index-addressed; `playQueue` establishes it and `playVideo` clears it. Resume has two stores (active session vs per-video history). Chromecast is gone; do not reintroduce a `Player` indirection.
- Every `PlayerView` Koda draws captions over calls `disableBuiltInSubtitles()`. A video download keeps the caption tracks picked in the download sheet (`DownloadedCaptionStore`), read when it is played from disk.
- SponsorBlock: opt-in, sends only a hash prefix, per-category skip/manual/ignore, read-only, not on live.
- Playback settings are a control panel (`PlayerSettingsSections`): value tabs over one deck, switches as tiles, shortcuts beneath, on four shared columns; the fullscreen panel does not dim the video. Captions are one of its tabs, and the CC button opens the panel on it (`openPlaybackSettings`); there is no captions sheet.
- Video shaders (`VideoShaderEffect`, opt-in) are a second stage in Smooth motion's effect graph, installed when the player is built and read per frame from one snapshot (`VideoShaderControl`); the switch waits for the next player and HDR is withheld while it is on. Every built-in look is a shared header, its own `look()` and a shared tail, so Sharpen and the picture sliders tune all of them. Looks stack up to three as ping-pong passes (`ShaderLayer`), each with a strength; the looks that move the picture own their strength (`LOOK_OWNS_STRENGTH`), since a fade would show two pictures. Validate and render a shader offline before it ships.
- Live: detected by formats, not by `hlsManifestUrl`; behind-live measured from `liveTargetOffsetMs`; quality is a track cap; comments hidden on live; a live item in Shorts is handed off (emit before `close()`).

### Navigation and screens -> `docs/screens.md`
- `NavHost` in `MainActivity`; the `home` route has its own tab system (`AnimatedContent` keyed on `HomeTabKey(tab, videoMode)`) and a floating toolbar using M3's scroll behaviour. Read `hiddenFraction()` only in deferred lambdas.
- Both players are **overlays above the NavHost**. Something that owns the whole window must hide the other layer's mini bar (`miniBarHidden` via `isPlayerExpanded`). A mode switch pauses the other player, it does not dismantle it.
- The Home top bars float over their lists (`FloatingTopBarHost`: hidden after a real scroll down, back on any scroll up, a spacer item where the bar was) and are a `Box`: profile picture, `HomeGreeting`, then `ModeMorphButton` and the buttons, with downloads shown only while downloading unless Customization keeps it there (`TopBarDownloadsButton`, which carries its own gap). The start screen (`getStartHomeTab`) and start mode (`applyStartMode`, fresh launcher launch only) are settings.
- Library sub-screens are opened by hand-off (`initialArtist`/`initialPlaylist` + consumed callbacks). A YouTube album in the Albums tab opens its release page (`openAlbum`), not the songs the Library holds of it. A playlist's track sort is a per-playlist view (`PlaylistTrackSort`), never a rewrite.
- Device videos use `device:` ids through the local-playback path; `singleTask` exists because of PiP; quality/HDR come from the decoder.
- **Three playlist kinds**: local, the account's own, saved (references). A `PL` prefix does not mean yours - use `savedPlaylistIds`. Local video playlists use the `localvp_` prefix; routing lives in `addVideoToPlaylist`. Hidden playlists are a filter over the merged list; a playlist kept to one mode (`PlaylistModeStore`) is filtered only from the lists drawn (`musicModePlaylists`, `videoModePlaylists`), never from `userPlaylists`/`videoPlaylists`, which also answer ownership.
- Video Home's Explore row (`ExploreTopic`: the Hype leaderboard and YouTube's topic channels; Trending is gone) fetches a topic only on a tap and swaps it in for the feed; `VideoFeedCustomization.showExplore` hides it.
- Members-only and paid videos carry `VideoItem.access`, badged by `VideoThumbnailBadge` and hidden where lists are drawn when `hideRestricted` is on. Music Home sections and Library tabs can be switched off (`HomeNavigationCustomization`); Classic's speed dial is ranked from local history (`speedDialFrom`).
- `VideoOptionsSheet` is two panes; every surface uses `VideoOptionsSheetHost`.
- The notification inbox is the website's `FEnotifications_inbox` (the old `get_notification_menu` is frozen), read a page at a time as the sheet scrolls, with what `NotificationHistoryStore` remembers under it once the last page is in; a hide is local. The video feeds are filtered where they are drawn (`VideoFeedFilter`), never in the fetch.
- Taste setup is one route (`taste`), opened from the `home` route once per install (new users arrive there from onboarding) and from Settings; it marks itself seen on every way out.

### Subscriptions and blocklist -> `docs/subscriptions.md`
- Account and device subscription stores; `SubscriptionActions` alone decides what a tap means. Unsubscribe clears both; the button binds to `isSubscribedToChannel`.
- The account bell (`ChannelBellActions`) shows only for account subscriptions, writes YouTube's served params back, and drives `UploadCheckWorker` for channels on All.
- The local feed is per-channel Atom RSS with a browse fallback (never on 429), 6 at a time, namespace-unaware parser.
- Only the account feed pages (`loadMoreSubscriptionFeed`); its first page is taken whole. Community posts in Home and Subscriptions are fetched from followed channels' Posts tabs as the feed scrolls (`ensureFeedPosts`, `ui/video/FeedPosts.kt`) - the feeds themselves carry none. In Subscriptions they are a Posts view of their own, newest first. Likes and poll votes go through `PostInteractions`, on tokens only a signed-in fetch carries.
- Imports are sniffed by content (NewPipe JSON, PipePipe/NewPipe zip, Takeout CSV, OPML); handles resolve to UC ids.
- `NotInterestedRepository` is the engine, applied as a **derived filter, never a write into the fetch** (Shorts filter on ingestion). Signed-in dismissals also go to YouTube, fire-and-forget. Music shares the store; the device library is never filtered.

### Channels -> `docs/channels.md`
- **Tabs come from the response**, classified by `params` prefix, never title; no hardcoded tab list.
- One `LazyVerticalGrid` on a six-column base; use `spanItems` to avoid the `items` member-shadowing trap.
- Playlists open in-screen; another channel is a real navigation through `openChannel`. `accountSubscribed == null` means unknown.

### Settings -> `docs/settings.md`
- A new setting threads through five files (`ThemePreferences`, `ThemeViewModel`, `MainActivity`, `SettingsScreen`, `SettingsPages`) **plus `buildSettingsSearchIndex`**. Backups need nothing.
- New strings go only in `values/strings.xml` (locales are partial by design).
- Look and behaviour sit behind one hub row, **Customization**, sorted by surface; a new surface gets a row there, not on the hub. Its newer pages (mini player, video player, video shaders, Home opening and bar) read and write their own `ThemePreferences` snapshot (`MiniPlayerCustomization`, `HomeNavigationCustomization`, `VideoGestureCustomization`, `VideoFeedCustomization`, `VideoShaderCustomization`) instead of threading through `SettingsScreen`. `SettingsPage.parent` is where back goes.
- Settings is a hub plus `SettingsPage` enum pages, not routes (Backup included; it locks the hub while it works). Hub rows show the live value; dialogs live in `SettingsScreen`.
- The updater hands off to the browser and never installs. Defaults: player style `EDITORIAL`, device library off.
- The Account page (`AccountSettings.kt`) follows the profile roster rather than a signed-in flag, counts only what is already on the device, and can switch, add and reconnect profiles; `SettingsScreen` follows `activeProfileId` because of it.
- **Announcements** are the owner's notes in `announcements.md` on **`main`** (never `beta`; `AnnouncementLinks.BRANCH`), fetched at most every 3 hours, decided from the saved copy against the phone's clock, one opening by itself per 30 minutes after the Recap splash, What's new and the update prompt, all listed in Software Update. Format and rules for writing one: `docs/announcements.md`. Not in the backup, like `UpdatePromptStore`.
- Release highlights have one source per release, `assets/release-notes/<versionName>.md`, mirrored under `## Highlights` in the GitHub release (`ReleaseHighlights`, procedure in section 6). The update dialog opens once per release and again two days after Later (`UpdatePromptStore`, deliberately not in the backup).

### Identity -> `docs/identity.md`
- Cookies are captured from the **`music.youtube.com` jar**; writes guard on `isLoggedIn()`.
- **A session is a login, not a cookie string** (`YouTubeSession`): Google rotates cookies mid-session, so identity is profile + generation. Authenticated requests go out through `authenticate()`, tagged with their session; anything applied on the way back (cookie refresh, `logged_in` verdict, account identity) goes through that tag, never the active profile. Re-read cookies via `currentSession` rather than replaying a held copy.
- Switching a profile is one preference write; `SessionManager`'s API stays as it is. `AccountSwitcher` does invalidation (drops `visitorData`); consumers observe `activeProfileId` with `drop(1)`.
- History and taste are profile-scoped (local subscriptions, blocklist, watch history, upload mutes, listening history, liked songs, search history); playlists, downloads and settings are device-wide. Listening history, likes and searches key on `historyOwnerProfileId`, not the legacy profile. Signing in from a local profile copies it into the new account profile. A new per-profile store goes in `prepareForActiveProfile`, `copyProfileScopedData` and the backup.
- Stated taste (`TasteProfileStore`: picked and followed artists, genres, deck songs) is profile-scoped beside the history it supplements, and `RecommendationEngine` alternates it with the played artists. The taste deck previews through its own player (`TastePreviewPlayer`), never `MusicService`, so a sample is not a play.
- Koda profiles: a device-only profile has a name and a picture of its own, a drawn `KodaAvatar` (stored as indices, appended to and never reordered) or a photo copied into app storage (`KodaProfileStore`, device-wide, not yet in the backup). Draw any profile's picture with `ProfileAvatar`. In music mode a tap on the profile picture opens `KodaProfileScreen` and a long press the account switcher.
- Incognito is enforced inside each write store, suppresses recording only, and is persisted before the flag flips.
- Backups copy allowlisted stores (renames silently drop out), carry profile-scoped stores structurally, restore with `commit()` and restart the process.

### Player UI -> `docs/player-ui.md`
- Ten styles; adding one touches the `PlayerStyle` constant, a `<Name>PlayerContent.kt`, `ExpandablePlayer`'s `when`, and `playerStyleCatalog`, plus an overflow button opening `NowPlayingOptionsSheet`. **`POSTER` is the Canvas player - do not rename.**
- **Custom** (`data/playerlayout/`, `ui/playerlayout/`) draws a user-built `PlayerLayout`: blocks placed as fractions of the safe area, stored device-wide in `PlayerLayoutStore` (in the backup), enum ids frozen. A block in a player's skin is drawn by that player's own `<Name>SkinBlock`, and start-from captures the real player through `captureAs` tags, so a new piece in a built-in player needs a tag and a `SkinBlock` case. Block settings follow `SkinCapabilities`. Editing opens the simple editor (`SimpleLayoutEditor`), which only swaps whole parts between players (`LayoutParts.withPartFrom`) so nothing can end up out of reach; free placement is Advanced mode (`PlayerLayoutEditor`), one button away. Both are hosted once in `MainActivity` and opened through `PlayerLayoutEditorBus`. Pieces drawn as a miniature read `LocalPlayerMiniature` and drop their shadows. Never put real player pieces in a `FlowRow`.
- Shared contracts: `SwipeToSkip`, `ExpressiveScrubber` (visual only; haptics through `KodaHaptics`), the waveform (decoded through the cache-backed source, frozen once drawn), `rememberSmoothProgress` (the position is extrapolated from the 1Hz sample at `LocalPlaybackSpeed`; **read it only inside a deferred lambda**).
- `NowPlayingOptionsSheet` is a control panel - tiles, then pills, then the speed and volume deck - while `SongOptionsSheet` stays a list. Volume is the device's `STREAM_MUSIC` level (`util/MediaVolume.kt`), never an app-level gain on `player.volume`. It wears the scheme of the player behind it, album colours included: a surface takes the app scheme **or** the artwork scheme whole, never roles from both.
- Three queue views share `QueueReorder`/`QueueRowContainer`: drag handle first, swaps per frame, occurrence-qualified keys, guarded auto-scroll. Every style's queue flag is `rememberPlayerQueueOpen()`, so back closes the queue before it collapses the player. Classic's queue is the Up next tab of a panel that also holds Lyrics and Related (the song's radio; YouTube's own Related page is unprobed).
- A double tap on the cover seeks ten seconds in every style but Sticker (`CoverSeek` through `LocalCoverSeek`, off under Gestures). A collaboration's artists ride on `Song.artistCredits` and a tap on the joined name asks which (`resolveArtistTap`).
- Option sheets share `PlayerOptionRows`, must scroll, and open through `AdaptiveModalSheet` (a bottom sheet on a phone, a floating side panel at 600dp and up). `SongOptionsSheet` is hosted once in `HomeScreen`.
- Motion artwork is an opt-in hero layer with frozen quality tiers and a fallback chain.
- Album colours are Off / Player / Whole app (default). Whole app builds the root scheme from the playing cover in music mode (`IvorMusicTheme(artworkSeed)`), fading on song change only; a page or the player builds its own complete scheme from its own cover (`LocalAlbumTheming`).
- The music pill is `primaryContainer`, 68dp (the bubble's size), and its played part is a wave-edged fill carried between samples by `rememberSmoothProgress`; it latches into a bubble after 56dp down and reopens after 200dp up or on returning to where the scroll began.
- The mini player draws from `MiniPlayerCustomization` (buttons, cover tap and motion, second line, touch and hold, swipes, colour, bubble); its content colour follows its container, and Home reads only `shrink`.
- The mini player's cover spins and morphs in the draw phase, fitted to a circle so no shape leaves its slot; progress is the shape's outline revealed by a fixed wedge from the top, never a trimmed path.
- **Standby** (`ui/standby/`) is opened from `NowPlayingOptionsSheet` through `PlayerViewModel.openStandby()`, hosted above everything in `MainActivity`, always dark, and owns the window while open (bars, keep-on, rotation, all handed back). Its motion is Apple's two-parameter spring (`appleSpring`), one `Animatable` for rise, swipe, fling and exit; `StandbyStack` grows the paused clock into the room the other rows leave. The charging offer keys on the phone being on its side, not the window. It is four faces in a pager (`StandbyFace`), with smart-stack widgets, a long-press picker and look choices (`StandbyLook`); its lyrics are display-only (`interactive = false`).
- **Lyrics share** (`ui/lyricsshare/`) opens from the player's menu or a long press on a lyric line (`LocalLyricLongPress`, provided by `ExpandablePlayer`), through `PlayerViewModel.openLyricsShare`, which snapshots the song and lines; it is hosted above everything in `MainActivity`. The card is laid out at export size (1080 wide, `CardUnits`) and only the preview is scaled, so Share and Save capture its `GraphicsLayer` at full resolution; images leave through the `FileProvider` on `cache/shared`.

### Listening history and Recap -> `docs/recap.md`
- **The history has no cap and is appended, one play per line, oldest first** (`StatsRepository`, file name unchanged so backups and profile copies find it). The old JSON array still reads, and the first write converts it; a play's time is amended by rewriting the last line in place. Backups carry it as the array (`exportForBackup`), so they restore on older builds. Sum time with `heardMs` (measured, else the song's length) and say "about" while unmeasured plays are in a total.
- **`RecapEngine` is pure** (`java.time`, any Week / Month / Year / All time) and computes every story from the plays; a story the plays do not support is null and its card is left out, so a quiet week is a short story, never a padded one.
- The shelf is the `recap` route and the story an overlay above everything in `MainActivity`, like Standby; both share one activity-scoped `RecapViewModel`. Screens open it through `LocalRecapLauncher`, which throws without its provider rather than shipping half-wired.
- **One travelling window** crosses the story: a card marks where it goes with `RecapStoryScope.slot(...)`, the slot lives in its own state (read only by the window and the room) so a moving one does not recompose the story, and `follow` snaps it to a moving target. A card's choreography is a function of its own clock (`springAt`, `rise`), so any frame draws on its own.
- Cover colours are extracted once per song (`RecapCoverColours`, 64 px through Coil, a file cache kept out of backups) and are data (invariant 1); `onRoom()` holds their lightness so a black sleeve still reads on the dark room.
- Share images are three designs by three formats on a 360-unit grid exported at 1080 px, through `LyricsShareExport.shareImage` / `saveImage`; "Show numbers" hides counts.

### Widgets -> `docs/widgets.md`
- Commands go through `withController` (main thread). Rendering reads the `PlayerWidgetStore` snapshot written in `MusicService.onEvents`, never a live session.
- Play/pause masks locally, skips settle first. Measure layouts against the size bucket. Colors from `KodaWidgetTheme`; picker previews are fixed literals without platform-styled widgets.

### UI conventions -> `docs/ui-conventions.md`
- Request Google images at the drawn size (`googleImageAtSize`), layered over the original. Every video frame goes through `VideoThumbnail`, and every duration/LIVE label over one through `ThumbnailBadge` (scrim role, never a theme container - a badge on a photo must not flip with the theme).
- Every snackbar uses `DismissibleSnackbarHost`; `Dismissed` means the action stands.
- M3 Expressive first; springs for touch, `tween` for crossfades/progress. The interface scale is a `LocalDensity` override - never provide another one.
- **The scheme is re-seated at the root** (`withTintedPages`): `background` is the old card tone and `surfaceContainer` is `surfaceBright`, so a screen painting `background` behind `surfaceContainer` cards gets a tinted page with brighter cards. Paint with roles and it follows; AMOLED is exempt and keeps true black.
- **A window's shape is asked of `ui/theme/WindowLayout.kt`, and a modal has one home.** `currentWindowLayout()` classifies the window at Material's breakpoints (600 / 840 wide, 480 tall) through `windowDpSize()`, so the interface scale is respected; it answers with what a layout actually asks (`usesNavigationRail`, `supportsTwoPanes`, `columns(available, minCell)`) rather than a size class, and `AppOrientation` owns the rotate policy. A modal sheet is `ui/components/AdaptiveModalSheet.kt` - sheet below 600dp, a floating side panel above (rounded, clear of the bars and the end edge only, sliding in over a fading scrim) - which is why 21 option sheets and player menus did not each invent one, and a list that gains columns with width says so once (`rememberVideoGridColumns()`, `GridCells.Adaptive`) rather than per screen.

### CI -> `docs/ci.md`
- Three workflows, all behind an `authorize` job; fork PRs from outsiders deliberately build nothing. A red run with no logs means no runner was acquired - re-run.
- **PRs target `beta`, and only a push to `beta` posts to Telegram** (section 1): the signed APK plus the `Changelog:` sections of everything since the last delivered beta. A push with no changelog entry that changed only docs or workflows posts nothing.
- Judge APK size from the minified release. `localeFilters` must match `locales_config.xml`.
- `telegram-notify.yml` never runs on push; test its script with stubs. Free text reaches scripts as env vars, never `${{ }}`.

---

## 8. Keeping this true

- **Once the user has tested it, the work updates `ROADMAP.md`** (a shipped item or fixed defect is deleted; the file keeps no history), then fix any prose here or in `docs/` that leaned on the old behaviour. Not before: untested work is recorded in the handoff report only. A request to push counts as tested unless the user says otherwise, so the docs are written before that push (section 1).
- **A new fact goes in the topic doc for its area**, marked `[verified]`, `[scar]` or `[judgement]`. It only earns a line in this file if every session needs it. Keep this file a summary - do not paste detail back in.
- Re-derive `[drifts]` numbers before quoting them; `DESIGN.md` carries its own copies.
- GitHub issues are the task list. Every open issue carries `area:` (interface/playback/foundations/reach), `size:` (XS-XL, effort) and `priority:` (P0-P3, user impact). Details in `docs/workflow.md`.
