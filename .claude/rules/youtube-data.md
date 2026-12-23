---
paths:
  - "app/src/main/java/com/ivor/ivormusic/data/youtube/**"
  - "app/src/main/java/com/ivor/ivormusic/data/YouTubeRepository.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/InnerTubeContinuations.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/NewPipeDownloaderImpl.kt"
  - "app/src/test/java/com/ivor/ivormusic/**/*Parser*"
---

# YouTube data layer

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/youtube-data.md`: read it before
changing code here.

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

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| NewPipe's playlist extractor signed out | Returns zero items and throws nothing |
| `subscription/subscribe` and `youtubei/v1/feedback` signed out | Answer HTTP 200 having done nothing |
| Timedtext `&fmt=` appended rather than replaced | Returns srv3 XML under a `text/vtt` MIME type |
| A playback 403 refreshing visitorData without the failing URL | A late refusal from an old queue or ladder throws away the good token that replaced it; pass `failedUrl` |
| The plain `ANDROID` client used as a resolver | `OK` with a full `adaptiveFormats` and no `url` on any entry |
| A parser writing "Unknown ..." where a response named nothing | Screens test `isNotBlank()`, so the made-up text is drawn as a real channel and can be blocked or searched on. Leave it blank (`isMissingChannelName`); songs use `UNKNOWN_ARTIST` / `UNKNOWN_TITLE` |
| `findObjectsByKey(root, ...)` then the first hit, for something with one home | Returns another object once the key appears twice (a featured channel's Subscribe state comes before the header's); nothing logged. Use `firstObjectByKey(container, root, key)`, and `entityKeyNames` for entities |
| A podcast's `MPSP` id browsed or shared as it is | Cards without exact lengths, twenty at most, or a dead link; strip the prefix to get the playlist, but keep it in the item's id so nothing offers to edit it |
