---
paths:
  - "app/src/main/java/com/ivor/ivormusic/data/SessionManager.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/ProfileManager.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/AccountSwitcher.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/IncognitoMode.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/LikedSongsRepository.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/LikeActions.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/AccountLikes.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/Backup*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/KodaProfile*.kt"
  - "app/src/main/java/com/ivor/ivormusic/data/TasteProfile*.kt"
  - "app/src/main/java/com/ivor/ivormusic/ui/account/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/auth/**"
  - "app/src/main/java/com/ivor/ivormusic/ui/profile/**"
---

# Identity

The rules most often needed in this area. The full reasoning, measurements and scars are in `docs/identity.md`: read it before
changing code here.

- Cookies are captured from the **`music.youtube.com` jar**; writes guard on `isLoggedIn()`.
- **A session is a login, not a cookie string** (`YouTubeSession`): Google rotates cookies mid-session, so identity is profile + generation. Authenticated requests go out through `authenticate()`, tagged with their session; anything applied on the way back (cookie refresh, `logged_in` verdict, account identity) goes through that tag, never the active profile. Re-read cookies via `currentSession` rather than replaying a held copy.
- Switching a profile is one preference write; `SessionManager`'s API stays as it is. `AccountSwitcher` does invalidation (drops `visitorData`); consumers observe `activeProfileId` with `drop(1)`.
- History and taste are profile-scoped (local subscriptions, blocklist, watch history, upload mutes, listening history, liked songs, search history), and so are playlists of every kind (`ProfilePlaylists`); downloads and playlist covers are shared. Settings are shared unless the listener separates them (`ProfileSettings`). Listening history, likes and searches key on `historyOwnerProfileId`, not the legacy profile. Signing in from a local profile copies it into the new account profile. A new per-profile store goes in `prepareForActiveProfile`, `copyProfileScopedData` and the backup.
- Stated taste (`TasteProfileStore`: picked and followed artists, genres, deck songs) is profile-scoped beside the history it supplements, and `RecommendationEngine` alternates it with the played artists. The taste deck previews through its own player (`TastePreviewPlayer`), never `MusicService`, so a sample is not a play.
- Koda profiles: a device-only profile has a name and a picture of its own, a drawn `KodaAvatar` (stored as indices, appended to and never reordered) or a photo copied into app storage (`KodaProfileStore`, device-wide, not yet in the backup). Draw any profile's picture with `ProfileAvatar`. In music mode a tap on the profile picture opens `KodaProfileScreen` and a long press the account switcher; in both modes a swipe up or down on it changes profile (`SwipeProfileAvatar`, which switches after the roll settles, not on release).
- Music and video mode can each have a profile (`ModeAccounts`); a mode change is then an ordinary switch. Liked songs, listening history and the YouTube play report follow `ModeAccounts.musicProfileId`, not the active profile.
- A heart shows Koda's own like or the YouTube account's (`LikedSongsRepository.isLiked`), and every tap on one goes through `LikeActions`, which writes both. The account's likes are never copied into Koda's own.
- Incognito is enforced inside each write store, suppresses recording only, and is persisted before the flag flips.
- Backups copy allowlisted stores (renames silently drop out), carry profile-scoped stores structurally, restore with `commit()` and restart the process.

## Silent failures

Compile-clean traps in this area that fail at runtime; the doc has each story.

| Trap | Symptom |
|---|---|
| A store renamed but not renamed in `BackupRepository` | Silently drops out of every backup taken afterwards |
| A new history/search/stats write not gated on `IncognitoMode` | Records silently while the switch says it is paused |
| A profile-scoped store left in `BackupRepository`'s raw preference copy | Restores onto whichever profile is that device's legacy one |
| Cookies captured from the page URL rather than the `music.youtube.com` jar | "Logged in but anonymous" |
| A login identified by its cookie string | Google rotates cookies hourly, so the first rotation reads as a different account and the write stops |
| A response applied to the active profile rather than the session it was sent for | A switch mid-flight files one account's cookies, expiry verdict or name onto another |
| A setting that describes the device, its storage or the current playback, left out of `ProfileSettings`' shared keys | With separate settings on, switching profile changes it |
| Koda Cloud or another long job reading a store without naming its profile | A switch mid-sync writes one account's library into the other's |
| An active-profile change without `AccountSwitcher.prepareForActiveProfile` as `setActive`'s `beforePublish` | Process-wide stores keep the last profile's likes and subscriptions, and their next write files them under the new one |
| A way of making a friend without `NewFriendsSee` or `ShareChoice` in view, or that skips `FriendsSharing.asked`/`usingLink` | What is played is shown to someone unasked, or never shown though the switch is on |
| `isLiked` instead of `isLikedInKoda` in Koda Cloud or a backup | A like the YouTube account also holds is never stored here, then syncs away as removed |
