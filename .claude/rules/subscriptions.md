---
paths:
  - "app/src/main/java/com/ivor/ivormusic/data/*Subscription*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/NotInterested*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/ChannelBell*.kt"
  - "app/src/main/java/com/ivor/ivormusic/work/**"
---

# Subscriptions and blocklist

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/subscriptions.md`: read it before
changing code here.

- Account and device subscription stores; `SubscriptionActions` alone decides what a tap means. Unsubscribe clears both; the button binds to `isSubscribedToChannel`.
- The account bell (`ChannelBellActions`) shows only for account subscriptions, writes YouTube's served params back, and drives `UploadCheckWorker` for channels on All.
- The local feed is per-channel Atom RSS with a browse fallback (never on 429), 6 at a time, namespace-unaware parser.
- Only the account feed pages (`loadMoreSubscriptionFeed`); its first page is taken whole. Community posts in Home and Subscriptions are fetched from followed channels' Posts tabs as the feed scrolls (`ensureFeedPosts`, `ui/video/FeedPosts.kt`) - the feeds themselves carry none. In Subscriptions they are a Posts view of their own, newest first. Likes and poll votes go through `PostInteractions`, on tokens only a signed-in fetch carries.
- Imports are sniffed by content (NewPipe JSON, PipePipe/NewPipe zip, Takeout CSV, OPML); handles resolve to UC ids.
- `NotInterestedRepository` is the engine, applied as a **derived filter, never a write into the fetch** (Shorts filter on ingestion). Signed-in dismissals also go to YouTube, fire-and-forget. Music shares the store; the device library is never filtered.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| A `HomeViewModel` property declared below the init collector that touches it | Unset, or reset by its own initialiser afterwards; compiles |
| `subscription/subscribe` and `youtubei/v1/feedback` signed out | Answer HTTP 200 having done nothing |
