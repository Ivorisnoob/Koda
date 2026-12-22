---
paths:
  - "app/src/main/java/com/ivor/ivormusic/ui/channel/**"
  - "app/src/main/java/com/ivor/ivormusic/data/ChannelPage.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/ChannelSortChips.kt"
---

# Channels

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/channels.md`: read it before
changing code here.

- **Tabs come from the response**, classified by `params` prefix, never title; no hardcoded tab list.
- One `LazyVerticalGrid` on a six-column base; use `spanItems` to avoid the `items` member-shadowing trap.
- Playlists open in-screen; another channel is a real navigation through `openChannel`. `accountSubscribed == null` means unknown.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| `LazyGridScope.items` member shadows the list extension | Fails on argument names rather than falling through |
