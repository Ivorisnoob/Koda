---
paths:
  - "app/src/main/java/com/ivor/ivormusic/data/stream/**"
  - "app/src/main/java/com/ivor/ivormusic/data/lossless/**"
  - "app/src/main/java/com/ivor/ivormusic/data/ChunkedStreamDataSource.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/Download*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/CacheManager.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/*Quality*.kt"
---

# Streams, caching, quality

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/playback-streams.md`: read it before
changing code here.

- NewPipe `fetchPage()` blocks; **bound the wait, not the work** (`NewPipeAudioSource.withinBudget` detaches on `newPipeScope`). Rethrow `CancellationException` ahead of a general catch wherever the `try` body can suspend.
- `DeferredSingleFlight`: no resolution work inside `ConcurrentHashMap.compute*`.
- All googlevideo bytes go through bounded ranged requests (10 MB chunks); downloads use their own ranged loop with resumable checkpoints.
- **Music and video have separate caches.** Music is the user-sized LRU, evicted a whole song at a time; video/Shorts is a transient cache, five minutes and no limit unless `CacheChoices` says otherwise, also cleared at start. Turning a cache switch off makes it read-only, not bypassed; the preload switches gate work. What stays is `CacheChoices`, applied by a sweep after a song ends.
- **Adaptive manifests, playlists and live segments never touch a playback cache** (`isUncacheablePlaybackUrl`). [scar]
- Music downloads have their own quality (`currentDownloadMusicQuality`: `high` itag 140, `saver` itag 139, AAC/M4A only), carried on the request; until one is stored it follows the old streaming-quality rule.
- Scrubs seek `CLOSEST_SYNC`, precise jumps `EXACT`. Quality ladders are highest-first; HDR is opt-in, merged from a raw visionOS `/player`, and `dynamicRange` is part of a quality's identity. `VideoStreamResolutionCache` shares ladders across surfaces.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| An adaptive manifest or playlist served from the playback cache | Live stalls at the live edge; seeking behind it still works |
| A lossless row (`LosslessStreamUri` fragment) written through the music cache, or a new cache writer that does not skip it | FLAC bytes under the song id are later served as the YouTube stream |
| A reader or writer of the music cache that does not go through `createCacheDataSourceFactory` | Skips `settleSong`: two qualities of a song end up in one entry and it breaks where they meet |
| `MediaExtractor` asked for the track of the lossless server's FLAC-in-MP4 | Throws `IllegalArgumentException` from `getTrackFormatNative`; a complete download is retried and leaked. Read it with `Mp4FlacDemuxer` |
| jaudiotagger's `Artwork` overloads on a FLAC (`FlacTag.setField(Artwork)`) | `javax.imageio` is missing on Android: the whole tag write fails and the file ships untagged. Use `FlacTag.createArtworkField` |
| Catching `Exception` around a suspend body | Swallows `CancellationException`, breaks cooperative cancellation |
| A coroutine timeout around a blocking `fetchPage()` | Never fires early; the caller waits for the work it is abandoning |
| `VideoStreamResolutionCache.clear()` called from inside a resolution | Cancels every resolution in flight, the calling one included; use `dropResolved()` |
