---
paths:
  - "app/src/main/java/com/ivor/ivormusic/ui/video/**"
  - "app/src/main/java/com/ivor/ivormusic/video/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/shorts/**"
---

# Video playback

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/playback-video.md`: read it before
changing code here.

- `VideoPlayerViewModel` owns its `ExoPlayer` (built lazily); `VideoPlaybackService` borrows it for the media session and never releases it. Load is two phases: stream qualities, then one `/next` for everything else - add no extractions.
- `VideoPlayerViewModel` is split into `video/` (`CommentThreadController`, `LiveSession`, `VideoRecovery`, `VideoLoader`), with pure logic in `video/core/` (`VideoRecoveryPolicy`, `LiveChatBuffer`, `pickStartingVideoQuality`). It keeps the `ExoPlayer` and the media source; a new responsibility gets a part, not more ViewModel.
- `VideoWatchTracker` owns history qualification, local progress and authenticated watch-time reports, rechecking history-off/incognito/profile before remote writes. The local history keeps 1,000 watches in one preference string, rewritten per watch; more than that wants a file store like the music history's.
- Mini-to-expanded is the music player's container transform (`PlayerContainerTransform.kt`, shared with `ExpandablePlayer`); portrait uses a TextureView except HDR and vertical live, which keep the curtain (`supportsAnimatedMinimize`). Never read transition progress in composition; only one view holds the surface.
- Watch page: title, channel and description are one card (`VideoTitleCard` with a `footer`), closed by `VideoActionBar`: five equal named buttons, the rest in `VideoMoreSheet`. A new action goes in More. Deleting a download asks first. The comment count comes from the existing `/next` (`parseCommentCount`); never fetch comments to fill `CommentsDoor`.
- The collapsed video is a floating card on every window; `miniVideoCardSize()` is its one size, read by the overlay and by Home's `bottomOverlayInset`. It is dragged anywhere, rests against a side or tucks behind it as a tab (`MiniCardSeat`, held in the ViewModel as snapshot state), and only its title row skips sideways.
- `VideoQueue` is index-addressed; `playQueue` establishes it and `playVideo` clears it. Resume has two stores (active session vs per-video history). Chromecast is gone; do not reintroduce a `Player` indirection.
- Every `PlayerView` Koda draws captions over calls `disableBuiltInSubtitles()`. A video download keeps the caption tracks picked in the download sheet (`DownloadedCaptionStore`), read when it is played from disk.
- Skip silence is Koda's own processor (`SilenceShortener`, `VideoAudioProcessorChain`), not Media3's: time saved is part of `getMediaDuration` and the sink's skipped-frame count stays zero, or the picture runs ahead of the sound. Never on live.
- SponsorBlock: opt-in, sends only a hash prefix, per-category skip/manual/ignore, read-only, not on live.
- Playback settings are a board of tiles (`PlayerSettingsSections`), each value opening its own page (`SettingsPicker`); the fullscreen panel (`PlayerSidePanel`, shared with chapters) does not dim the video. Captions and the sleep timer are pages of it, not sheets. The captions page lists only the likely languages so its style controls stay on screen; the full lists are searchable pages.
- Player controls come from `PlayerControls.kt` and `PlayerTimelineBand`, stock Material 3 only; a control drawn under 48dp turns off `LocalMinimumInteractiveComponentSize`, or joined buttons drift apart.
- The next video waits behind a countdown only where someone can see and stop it (`VideoEnding.waitsForCountdown`), and any pause cancels it.
- Video shaders (`VideoShaderEffect`, opt-in) are a second stage in Smooth motion's effect graph, installed when the player is built and read per frame from one snapshot (`VideoShaderControl`); the switch waits for the next player and HDR is withheld while it is on. Every built-in look is a shared header, its own `look()` and a shared tail, so Sharpen and the picture sliders tune all of them. Looks stack up to three as ping-pong passes (`ShaderLayer`), each with a strength; the looks that move the picture own their strength (`LOOK_OWNS_STRENGTH`), since a fade would show two pictures. Custom shaders (`CustomVideoShader`) are a named list: the player gets `source`, the last text that compiled, and unbuilt text stays in `draft`; never edit `DEFAULT_CUSTOM_SHADER`, which the migration compares against. Validate and render a shader offline before it ships.
- Auto on a VOD is an in-memory DASH source over the ladder's own URLs (`autoVideoQualities`, `adaptiveVideoSource`), picture only; its entries stay in `VideoStreamResult.autoQualities`, never in `qualities`.
- Live: detected by formats, not by `hlsManifestUrl`; behind-live measured from `liveTargetOffsetMs`; quality is a track cap; comments hidden on live; a live item in Shorts is handed off (emit before `close()`).

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| Behind-live measured from the window end rather than the target live offset | A live stream reads a permanent -0:15 and never says LIVE |
| A zooming `PlayerView` without `keepKnownAspectRatio` | With Smooth motion's graph the player reports no video size, so zoom-to-fill changes nothing |
| An effect-graph rule keyed on Smooth motion alone rather than `playerHasEffectGraph()` | A player carrying only the shader stage misses it: paused, it went fullscreen as a small rectangle in one corner |
| A GLSL name that is a reserved word (`flat`, `packed`) | Compiles as Kotlin; on the phone that one shader fails to build and its frames are copied instead. Run `.probe/scratch/video-shaders/validate.py` |
