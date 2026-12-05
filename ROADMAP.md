# Koda Roadmap

What comes next, and nothing else. What shipped is in the git log and the release notes; why the code is the way it is lives in [`docs/`](docs/). [GitHub issues](https://github.com/Ivorisnoob/Koda/issues) are the task list, and this file is the short version of it.

When something here ships, delete its line. Don't move it to a history section; there isn't one.

## Next up

Open bugs, in the order they should be fixed.

- **No confirmation before deleting a download** ([#399](https://github.com/Ivorisnoob/Koda/issues/399)). `PlayerViewModel.toggleDownload` deletes the moment a downloaded song's button is pressed, from seven places (four player styles, both option sheets, Classic's panel). Ask once, in that function, so every caller gets it.
- **The update pill shows on every page** ([#384](https://github.com/Ivorisnoob/Koda/issues/384)). It is drawn over everything in `HomeScreen` whenever an update exists. Show it on Home only, or move it into the top bar.
- **Downloaded M4A files carry no tags** ([#386](https://github.com/Ivorisnoob/Koda/issues/386)). Tags are written by `DownloadedAudioMetadata`, but when jaudiotagger fails the untouched file is published with no tags at all. Probably every YouTube M4A fails (a layout jaudiotagger cannot rewrite), not yet proven: download one song on a debug build and look for "Portable metadata unavailable". Other players also lose the embedded lyrics this way.
- **"Player" album colours look the same as "Whole app"** ([#392](https://github.com/Ivorisnoob/Koda/issues/392)). The setting, the stored keys and the root theme read correctly, and the mini player is meant to keep album colours in Player mode, which may be all the reporter saw. Needs a look on a phone before any code.
- **YouTube Premium-only songs skip** ([#398](https://github.com/Ivorisnoob/Koda/issues/398)). Likely the stream request goes out without the user's sign-in and the song is refused. Needs a probe with a Premium account first.

## Known defects

Traced but not fixed.

- **`MusicServiceBrowserTest` "root fits car tabs" was removed until fixed.** `AutoArtwork.uriFor` chains `Uri.Builder`, which `isReturnDefaultValues` stubs to null. Restore it with the Uri chain mocked, or the artwork URI built behind a seam.
- **A comment notification does nothing when tapped.** A reply to or like on the user's own comment carries a `navigationEndpoint` Koda does not read, and its shape is unprobed: no probe account has had one. It should open the video with its comments.
- **Smooth motion loses its cadence after a burst of dropped frames.** From a Mali-G615 report: after a gap over 60 ms, `OutputClock` restarts with a step taken from an average that has just absorbed the gap, and nothing re-snaps once it recovers. Keep gaps out of the average, re-snap once the rate is steady, and never snap above the target. Not yet reproduced.

## Planned

### Interface

- **Customization, the rest.** Song list tap and swipe actions, Library layout, and the full player's action row (it touches every style). Music tab reordering waits on the Library hand-offs no longer assuming a fixed tab number.
- **Standby, the rest.** Choosing which widgets a stack holds, brightness and volume swipes, the visualizer, night mode, the screensaver (`DreamService`), and the cover flying out of each player style.
- **Word-by-word lyrics** ([#369](https://github.com/Ivorisnoob/Koda/issues/369)): background vocals and syllable timing.
- **Animated covers from local files** ([#385](https://github.com/Ivorisnoob/Koda/issues/385)): an animated `cover.webp` beside the song, for people in Local Only mode.
- **Spotlight leftovers.** Sort and filter the shelves, long-press actions on shortcut tiles and shelf cards. Spotlight arranges `HomeViewModel` flows and never owns data Classic Home lacks.
- **Predictive back on the panels.** The video player's comments and live chat, its fullscreen quality sheet, and the player style wheel. Everything else is done.
- **Tablets, the polish.** The video mini bar beside the rail, and the styles that still draw their own lyrics and queue buttons beside the companion panel.
- **Comment interaction notifications.** Replies, likes and hearts on the user's comments, in the sheet and as phone notifications. Blocked on a probe: needs an account with replies on its comments.
- **Community post links.** `youtube.com/post/<id>` still leaves the app; opening one needs a post screen that resolves from the id alone.

### Playback

- **Equalizer** ([#397](https://github.com/Ivorisnoob/Koda/issues/397), [#375](https://github.com/Ivorisnoob/Koda/issues/375)), and the other ideas from FOSS players in #375: stream details, queue tools.
- **Listen as music without the gap.** It pauses first today. Have `MusicService` buffer the same id at the current position and swap only when it is ready, tearing down one media session as the other comes up.

### Foundations

- **The dropped dependency update.** `d07e017` (Gradle, AGP, Compose 1.13) never reached `beta`. Decide whether to reapply it.
- **Surviving process death, one layer deeper.** `PlaylistDetailScreen`, `ArtistScreen`, `ChannelScreen`'s grid, queue sheets, and open sheets and dialogs. Resizing on tablets makes recreation routine.
- **Image crossfade audit.** Crossfade is set per call site and inconsistently; audit before any global default, with a shared placeholder and error treatment.
- **Dependency size.** `material-icons-extended` is one of the largest artifacts; pulling out the icons in use may be a size win. `docs/workflow.md` lists the dependencies that look unused and are not.
- **NewPipe-format playlist export**, and checking the NewPipe playlist reader against a real export.

### Reach

- **Android Auto on a real head unit.** The code side is done; it needs a car or the desktop head unit.
- **Smooth motion as a standalone library.** A copy of the engine any Media3 app can import, with the traps shipped as helpers. Wait for the cadence fix and more device reports first.

## Not planned

Decided against; each issue's closing comment has the reason. Reopen one only when that reason has changed.

- Android TV ([#131](https://github.com/Ivorisnoob/Koda/issues/131)), Wear OS ([#130](https://github.com/Ivorisnoob/Koda/issues/130)) and the `:core` module split ([#133](https://github.com/Ivorisnoob/Koda/issues/133)).
- Cast ([#132](https://github.com/Ivorisnoob/Koda/issues/132)), SABR playback ([#259](https://github.com/Ivorisnoob/Koda/issues/259)) and music-video loops behind Canvas ([#246](https://github.com/Ivorisnoob/Koda/issues/246)).
- Spotify Canvas ([#348](https://github.com/Ivorisnoob/Koda/issues/348)) and Spotify or CSV playlist import ([#188](https://github.com/Ivorisnoob/Koda/issues/188)).
- A YouTube Music-first catalogue ([#182](https://github.com/Ivorisnoob/Koda/issues/182)), one heading system ([#118](https://github.com/Ivorisnoob/Koda/issues/118)), the car app quality audit ([#172](https://github.com/Ivorisnoob/Koda/issues/172)), an ID3 tag editor ([#238](https://github.com/Ivorisnoob/Koda/issues/238)), and reduced motion everywhere ([#112](https://github.com/Ivorisnoob/Koda/issues/112)).
