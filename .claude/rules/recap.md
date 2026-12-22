---
paths:
  - "app/src/main/java/com/ivor/ivormusic/data/recap/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/recap/**"
  - "app/src/main/java/com/ivor/ivormusic/data/StatsRepository.kt"
  - "app/src/main/java/com/ivor/ivormusic/service/ListeningRecorder.kt"
---

# Listening history and Recap

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/recap.md`: read it before
changing code here.

- **The history has no cap and is appended, one play per line, oldest first** (`StatsRepository`, file name unchanged so backups and profile copies find it). The old JSON array still reads, and the first write converts it; a play's time is amended by rewriting the last line in place. Backups carry it as the array (`exportForBackup`), so they restore on older builds. Sum time with `heardMs` (measured, else the song's length) and say "about" while unmeasured plays are in a total.
- **`RecapEngine` is pure** (`java.time`, any Week / Month / Year / All time) and computes every story from the plays; a story the plays do not support is null and its card is left out, so a quiet week is a short story, never a padded one.
- The shelf is the `recap` route and the story an overlay above everything in `MainActivity`, like Standby; both share one activity-scoped `RecapViewModel`. Screens open it through `LocalRecapLauncher`, which throws without its provider rather than shipping half-wired.
- **One travelling window** crosses the story: a card marks where it goes with `RecapStoryScope.slot(...)`, the slot lives in its own state (read only by the window and the room) so a moving one does not recompose the story, and `follow` snaps it to a moving target. A card's choreography is a function of its own clock (`springAt`, `rise`), so any frame draws on its own.
- Cover colours are extracted once per song (`RecapCoverColours`, 64 px through Coil, a file cache kept out of backups) and are data (invariant 1); `onRoom()` holds their lightness so a black sleeve still reads on the dark room.
- Share images are three designs by three formats on a 360-unit grid exported at 1080 px, through `LyricsShareExport.shareImage` / `saveImage`; "Show numbers" hides counts.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| Reading `play_history*.json` as one JSON array | Since November 2026 it holds one play per line; an array parser reads nothing. Read through `StatsRepository.readHistory`; a backup takes `exportForBackup` |
| A play recorded from a screen or ViewModel | Lost whenever the app's screen is gone (swiped away, headset, Auto) and doubled beside the service's; only `ListeningRecorder` writes the history |
| A Recap window slot whose cover changes in place | `onGloballyPositioned` does not fire for a new callback alone, so the window keeps the old cover; report through `RecapStoryScope.slot`, which re-reports on change |
