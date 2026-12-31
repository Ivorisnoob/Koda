---
paths:
  - "app/src/main/java/com/ivor/ivormusic/MainActivity.kt"
  - "app/src/main/java/com/ivor/ivormusic/ui/home/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/library/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/search/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/taste/**"
  - "app/src/main/java/com/ivor/ivormusic/data/Playlist*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/LocalVideo*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/ExploreTopic.kt"
---

# Navigation and screens

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/screens.md`: read it before
changing code here.

- `NavHost` in `MainActivity`; the `home` route has its own tab system (`AnimatedContent` keyed on `HomeTabKey(tab, videoMode)`) and a floating toolbar using M3's scroll behaviour. Read `hiddenFraction()` only in deferred lambdas. With the liquid navigation bar on, `HomeDock` stands in for that toolbar.
- Both players are **overlays above the NavHost**. Something that owns the whole window must hide the other layer's mini bar (`miniBarHidden` via `isPlayerExpanded`). A mode switch pauses the other player, it does not dismantle it.
- The Home top bars float over their lists (`FloatingTopBarHost`: hidden after a real scroll down, back on any scroll up, a spacer item where the bar was) and are a `Box`: profile picture, `HomeGreeting`, then `ModeMorphButton` and the buttons, with downloads shown only while downloading unless Customization keeps it there (`TopBarDownloadsButton`, which carries its own gap). The start screen (`getStartHomeTab`) and start mode (`applyStartMode`, fresh launcher launch only) are settings.
- Library sub-screens are opened by hand-off (`initialArtist`/`initialPlaylist` + consumed callbacks). A YouTube album in the Albums tab opens its release page (`openAlbum`), not the songs the Library holds of it. A playlist's track sort is a per-playlist view (`PlaylistTrackSort`), never a rewrite.
- Device videos use `device:` ids through the local-playback path; `singleTask` exists because of PiP; quality/HDR come from the decoder.
- **Three playlist kinds**: local, the account's own, saved (references). A `PL` prefix does not mean yours - use `savedPlaylistIds`. Local video playlists use the `localvp_` prefix; routing lives in `addVideoToPlaylist`. Hidden playlists are a filter over the merged list; a playlist kept to one mode (`PlaylistModeStore`) is filtered only from the lists drawn (`musicModePlaylists`, `videoModePlaylists`), never from `userPlaylists`/`videoPlaylists`, which also answer ownership.
- Video Home's Explore row (tabs inside the floating top bar; `ExploreTopic`: the Hype leaderboard and YouTube's topic channels; Trending is gone) fetches a topic only on a tap and swaps it in for the feed; `VideoFeedCustomization.showExplore` hides it. The people row, the time picker and the "watching this on YouTube" row have switches there too.
- Video Library and video Search draw rows with `VideoLine`/`VideoPlaylistLine` as segmented groups, so their lists carry no spacing of their own.
- Members-only and paid videos carry `VideoItem.access`, badged by `VideoThumbnailBadge` and hidden where lists are drawn when `hideRestricted` is on. Music Home sections and Library tabs can be switched off (`HomeNavigationCustomization`); Classic's speed dial is ranked from local history (`speedDialFrom`). A Home shelf opens its own page (`HomeShelf`, `openHomeShelf`), and every card on it answers a hold: songs with `SongOptionsSheet`, the rest with `CollectionOptionsSheet`.
- `VideoOptionsSheet` is panes (actions, Share, playlist picker), and a new row needs a plain line saying what it does; every surface uses `VideoOptionsSheetHost`.
- The notification inbox is the website's `FEnotifications_inbox` (the old `get_notification_menu` is frozen), read a page at a time as the sheet scrolls, with what `NotificationHistoryStore` remembers under it once the last page is in; a hide is local. The video feeds are filtered where they are drawn (`VideoFeedFilter`), never in the fetch.
- The introduction to friends (`FriendsRoutes.INTRO`) opens from `home` once after an update, behind everything Home announces (`onNothingAnnounced`); a new pop-up on Home joins `isQuiet` in `HomeScreen` or the two stack.
- Taste setup is one route (`taste`), opened from the `home` route once per install (new users arrive there from onboarding) and from Settings; it marks itself seen on every way out.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| Bottom sheet content that does not scroll | Rows clipped away, nothing logged, identical at 0 and 300 items |
| A per-call-site wiring parameter defaulting to null | Feature ships half-wired, nothing compile-fails |
| A tab-index hand-off assigned across the video toggle | Tab 2 is two different screens, and `selectedTab`'s `videoMode` key discards the write; use `goToTab` |
| A swipe-to-dismiss row in a lazy list brought back under the same key | Its saved swipe state comes back with it: the row returns still swiped away, as an empty strip. Snap it to settled when composed |
