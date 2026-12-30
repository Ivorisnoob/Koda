---
paths:
  - "app/src/main/java/com/ivor/ivormusic/ui/player/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/playerlayout/**"
  - "app/src/main/java/com/ivor/ivormusic/data/playerlayout/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/standby/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/lyricsshare/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/components/QueueReorder.kt"
---

# Player UI

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/player-ui.md`: read it before
changing code here.

- Ten styles; adding one touches the `PlayerStyle` constant, a `<Name>PlayerContent.kt`, `ExpandablePlayer`'s `when`, and `playerStyleCatalog`, plus an overflow button opening `NowPlayingOptionsSheet`. **`POSTER` is the Canvas player - do not rename.**
- **Custom** (`data/playerlayout/`, `ui/playerlayout/`) draws a user-built `PlayerLayout`: blocks placed as fractions of the safe area, stored device-wide in `PlayerLayoutStore` (in the backup), enum ids frozen. A block in a player's skin is drawn by that player's own `<Name>SkinBlock`, and start-from captures the real player through `captureAs` tags, so a new piece in a built-in player needs a tag and a `SkinBlock` case. Block settings follow `SkinCapabilities`; tilt, effects and movement (`BlockEffects`) apply to every block from outside it (`BlockEffectsBox`). A picked color (`ownColor`) re-themes the block, and gradient and photo settings are `BackgroundPaint`; ask for ink by `LayoutGround`. The user's own pieces (`isOwn`: text, photo, shape, sticker, SVG) have no player's look, belong to no part and are buttons only once given a job; a block that stores a picture must be counted in `LayoutPhotos.usedBy`, or the picture is deleted. Never give AndroidSVG an external file resolver. Editing opens the simple editor (`SimpleLayoutEditor`), which only swaps whole parts between players (`LayoutParts.withPartFrom`) so nothing can end up out of reach; free placement is Advanced mode (`PlayerLayoutEditor`), one button away. Both are hosted once in `MainActivity` and opened through `PlayerLayoutEditorBus`. Pieces drawn as a miniature read `LocalPlayerMiniature` and drop their shadows. Never put real player pieces in a `FlowRow`.
- Shared contracts: `SwipeToSkip`, `ExpressiveScrubber` (visual only; haptics through `KodaHaptics`), the waveform (decoded through the cache-backed source, frozen once drawn; measured ahead for downloads, and a pass nobody is waiting for must rest and give way to playback), `rememberSmoothProgress` (the position is extrapolated from the 1Hz sample at `LocalPlaybackSpeed`; **read it only inside a deferred lambda**).
- `NowPlayingOptionsSheet` is a control panel - buttons, then a list, then the slider deck - arranged by the listener: a new entry is a `PlayerMenuItem` (id frozen) with its icon and label in `PlayerMenuEditor.kt` and a branch in the sheet. Meanwhile `SongOptionsSheet` stays a list. Volume is the device's `STREAM_MUSIC` level (`util/MediaVolume.kt`), never an app-level gain on `player.volume`. It wears the scheme of the player behind it, album colours included: a surface takes the app scheme **or** the artwork scheme whole, never roles from both.
- Three queue views share `QueueReorder`/`QueueRowContainer`: drag handle first, swaps per frame, occurrence-qualified keys, guarded auto-scroll. Every style's queue flag is `rememberPlayerQueueOpen()`, so back closes the queue before it collapses the player. Classic's queue is the Up next tab of a panel that also holds Lyrics and Related (the song's radio; YouTube's own Related page is unprobed).
- A double tap on the cover seeks ten seconds in every style but Sticker (`CoverSeek` through `LocalCoverSeek`, off under Gestures). A collaboration's artists ride on `Song.artistCredits` and a tap on the joined name asks which (`resolveArtistTap`).
- Option sheets share `PlayerOptionRows`, must scroll, and open through `AdaptiveModalSheet` (a bottom sheet on a phone, a floating side panel at 600dp and up). `SongOptionsSheet` is hosted once in `HomeScreen`.
- Motion artwork is an opt-in hero layer with frozen quality tiers and a fallback chain. The listener's own animated `cover.webp` (`LocalMotionCover`) wins over Apple's.
- Album colours are Off / Player / Whole app (default). Whole app builds the root scheme from the playing cover in music mode (`IvorMusicTheme(artworkSeed)`), fading on song change only; a page or the player builds its own complete scheme from its own cover (`LocalAlbumTheming`).
- The music pill is `primaryContainer`, 68dp (the bubble's size), and its played part is a wave-edged fill carried between samples by `rememberSmoothProgress`; it latches into a bubble after 56dp down and reopens after 200dp up or on returning to where the scroll began.
- The mini player draws from `MiniPlayerCustomization` (buttons, cover tap and motion, second line, touch and hold, swipes, colour, bubble); its content colour follows its container, and Home reads only `shrink`.
- The liquid navigation bar (`HomeDock`, on by default) joins the pill and the floating bar. Everything that moves with it reads `HomeDockState`, in layout or draw only; never give one part a scroll rule of its own.
- The mini player's cover spins and morphs in the draw phase, fitted to a circle so no shape leaves its slot, each shape passing through a circle to the next (`MiniCoverShapes`), never a direct `Morph`; progress is the shape's outline revealed by a fixed wedge from the top, never a trimmed path.
- **Standby** (`ui/standby/`) is opened from `NowPlayingOptionsSheet` through `PlayerViewModel.openStandby()`, hosted above everything in `MainActivity`, always dark, and owns the window while open (bars, keep-on, rotation, all handed back). Its motion is Apple's two-parameter spring (`appleSpring`), one `Animatable` for rise, swipe, fling and exit; `StandbyStack` grows the paused clock into the room the other rows leave. The offer appears when the phone is turned on its side, charging or not. It is eight faces in a pager (`StandbyFace`), with smart-stack widgets, a long-press picker, look choices (`StandbyLook`) and a presets gallery (`StandbyPresets.kt`); the painted faces draw only with `StandbyPaint`, built from palette seeds. A vertical swipe changes the song, except from the top edge, where it closes Standby; its lyrics are display-only (`interactive = false`).
- Holding the artwork opens `PlayerStyleWheel` (a card of miniatures) at the finger; the tile under the finger is picked, in window coordinates, never the drag's direction.
- Holding the title opens `SongOptionsSheet`: every style's title carries `Modifier.songTitleHold()` (`LocalSongTitleHold`, provided by `ExpandablePlayer`), which claims the finger from the style wheel.
- On a tablet the style's ground runs under the panel (`PlayerStage.kt`: `stageGround`, `stageBleed`, `stageClipSides`). The player column's width is the owner's accessibility decision: don't widen it.
- **Lyrics share** (`ui/lyricsshare/`) opens from the player's menu or a long press on a lyric line (`LocalLyricLongPress`, provided by `ExpandablePlayer`), through `PlayerViewModel.openLyricsShare`, which snapshots the song and lines; it is hosted above everything in `MainActivity`. The card is laid out at export size (1080 wide, `CardUnits`) and only the preview is scaled, so Share and Save capture its `GraphicsLayer` at full resolution; images leave through the `FileProvider` on `cache/shared`.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| Bottom sheet content that does not scroll | Rows clipped away, nothing logged, identical at 0 and 300 items |
| A per-call-site wiring parameter defaulting to null | Feature ships half-wired, nothing compile-fails |
| `toPx()` inside `GraphicsLayer.record { }` in a draw modifier | StackOverflowError the first time it draws; work sizes out before recording |
| Queue row keys qualified by index | `animateItem` has nothing to animate |
