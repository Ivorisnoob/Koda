---
paths:
  - "app/src/main/java/com/ivor/ivormusic/service/**"
  - "app/src/main/java/com/ivor/ivormusic/data/MusicQueueItem.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/Lyrics*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/LrcLine.kt"
  - "app/src/main/java/com/ivor/ivormusic/ui/player/PlayerViewModel.kt"
  - "app/src/test/java/com/ivor/ivormusic/service/**"
---

# Music playback

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/playback-music.md`: read it before
changing code here.

- `MusicService` (Media3 `MediaLibraryService`) + `PlayerViewModel` over a `MediaController`. Video is a separate pipeline: the ViewModel owns the player and `VideoPlaybackService` only wraps it in a media session.
- **`MusicService` is a shell over collaborators** in `service/` (browse tree, requested items, stream resolver, warmer, AutoMix profiling, waveform, recovery, automatic crossfades, progress ticker, checkpoints, sleep timer, headset buttons), listed in its Collaborators section; pure decisions go in `service/core/` with no Android imports. A new responsibility gets a collaborator, not more service. Ones that launch work are `by lazy`, built from the service's scopes.
- **The timeline is the play order.** Both engines use `UnshuffledShuffleOrder`, so with the shuffle flag on the player still walks the timeline in order, and shuffling rearranges the timeline itself (`QueueShuffle`, laid out by `Player.arrangeAs` in four calls). Queue screens draw `currentQueue`; a drag is one `moveMediaItem`. Off restores the order shuffling replaced. A Shuffle button sets the mode (`playQueueShuffled`), it does not play a shuffled copy.
- **Adding while shuffled**: Add to queue goes after the current song and the rows the listener queued earlier (`userQueuedIds`), Play next after the current song, recommendations at the end. `QueueShuffle.follow` keeps the remembered order in step, so they stay sensible when shuffle goes off.
- **The media notification is gated** (`MediaNotificationGate` in `onUpdateNotification`): Media3 re-posts it, cover and all, on every timeline change without comparing.
- **Anchor on the queue occurrence (`MusicQueueItem.id`), never an index or media id**, for anything planned across a suspension: crossfades, pending skips, prefetch, validation, error retries. Read `MusicServiceOccurrenceTest` and `CrossfadeEngineTest` before touching this.
- `replaceMusicSource` keeps index, position and play intent - replacing a stream is not a restart. Queue replacement is one atomic `setMediaItems`; from 150 songs its rows reach the service through `QueueHandover`, not the controller, which would pack and unpack each one on the main thread.
- Crossfades cancel on seeks and mode changes; clock checks use a net-displacement budget (1100ms), not a tight absolute cap - two earlier caps abandoned every fade. [scar]
- **AutoMix is a port of iOS's** (`service/automix/`: whole-song analysis stored per song, iOS's planner, gain and filter curves per song's own time); a mix loads 8 s ahead, logs every abandon, and the cover dissolves without animating the song change twice (`arrivedByAutoMix`).
- The user's speed is the engine's baseline (`setBaseSpeed`, floor 0.1x from Media3), and so is pitch (`setBasePitch`, behind the off-by-default Pitch control; off means the recorded key at once); session extras are replaced, not merged - publish via `publishSessionState`.
- **The listening history is written by the service**: `ListeningRecorder`, over the pure `ListeningLedger`, sampled every 250 ms from the audible player beside the Last.fm tracker. A play is recorded once heard for 15 s and its measured time (`listenedMs`) amended as it goes; repeat-one is a new play each time round. `PlayerViewModel` only reports the account-side play.
- Visualizer reads Koda's own PCM (`VisualizerAudioProcessor`), so no RECORD_AUDIO. Lyrics layout belongs to `SyncedLyricsView`, which reads the alignment setting itself (left by default), rests the sung line a third of the way down, cascades line changes, and draws a duet as a conversation from the provider's per-line singer (`LrcLine.voice`). `notify()` catches `SecurityException`.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| A ViewModel (or anything else) setting a restored or rearranged queue with `setMediaItems` while shuffle is on | The service sees a new queue and shuffles it again; restore through `CMD_RESTORE_PLAYBACK`, rearrange in the service |
| A queue reorder done as one `moveMediaItem` per row | A timeline per row to every controller: a 5,000-song shuffle floods the notification, Auto and the app. Use `Player.arrangeAs` |
| Media3's notification rebuilds left ungated | Every queue edit re-posts the cover, and notification-reading apps report new artwork every few seconds; `MediaNotificationGate` |
| A queue index held across a suspension point | The queue is replaced under it; playback lands on the wrong track |
| A start song absent from the list it is played from | Clamped to index 0, so a tap on one song plays another |
| A lyrics cascade hold-back set after the list jumps | One frame draws every line already moved: the whole lyrics flash on each line change |
| Media library session grants only session commands, or search omits its completion notification | Auto cannot browse, or search stays loading |
| Filters set straight to the equalizer's handle values, or `EqualizerAudioProcessor` missing from a chain | Neighbours add up and the sound overshoots the drawn curve; one side of a crossfade changes tone. Use `EqMath.solve`, and keep it in both music players and video |
