# Koda Cloud's native client

Koda Cloud's protocol (keys, the device chain, pairing, sealing and opening ops, and every body of the server's API) is the Rust client in [koda-cloud](https://github.com/Ivorisnoob/koda-cloud) (`client/`). Koda for iPhone and Mac links the same client. The app calls it with JSON through `koda_call` and `koda_free`, wrapped for Java by `jni/koda_jni.c` and loaded as `libkodacloud.so` (`app/.../cloud/CloudCore.kt`).

## Building it

```sh
cloud/build-client.sh <path to koda-cloud>
```

This builds the client for `arm64-v8a` and `armeabi-v7a` and links each with the shim into `app/src/main/jniLibs/<abi>/libkodacloud.so`. The libraries are built, never committed (`.gitignore`). It needs:

- Rust, with `rustup target add aarch64-linux-android armv7-linux-androideabi`
- the Android NDK: `ANDROID_NDK_HOME`, or the newest under the SDK's `ndk/`

CI does the same in both jobs, from koda-cloud `main`.

Without the libraries the app still builds and runs. Settings, Koda Cloud then says it isn't in the build, and nothing else changes.

## What it syncs

- **likes**: liked songs, keyed `song:<video id>`, and saved albums and YouTube playlists, keyed `album:<browse id>` and `playlist:<playlist id>` (without `VL`), written as Koda for iPhone and Mac writes them. A saved album here has only its artist line, so the `artists` (and the artwork's size) another device wrote are kept from the last synced item. An album saved with a playlist id (`OLAK5uy_…`) travels as a playlist. Saved items are device-wide on Android, like playlists. The first sync after saved items began to sync saves here those another device saved, so both meet as the union. Followed artists (`artist:`) saved on iPhone or Mac are kept and passed on, never shown or changed here; a saved item this version can't read is kept the same way.
- **playlists**: your own playlists, keyed by their UUID in upper case. Covers and songs from this device's files stay on this device. Playlists are device-wide on Android, not per profile, so they sync with whichever profile has Koda Cloud.
- **own_playlists**: with a server whose `GET /v1/status` lists it, playlists sync here instead, merged field by field and song by song by the client's `playlists.*` calls (koda-cloud `core`), so a rename on one device and a reorder on another both stay. The first time, the client gets the `playlists` items this device has; after each full pull it converts the playlists not yet in `own_playlists`, and each playlist that differs here (name, description, songs), or that was deleted here since the last sync, is written as an edit. Every pulled change of either collection is shown here. Nothing more is written to `playlists`. A playlist's `offline` register is Keep offline (below): this device writes its own mark, and a pulled change sets it here (a playlist just converted keeps this device's mark). The first time, playlists another device kept offline are kept offline here. With a server that doesn't list it, playlists sync as `playlists`, as before, and Keep offline stays on this device.
- **history**: every YouTube play, keyed `play:<video id>:<start ms>`, with how long it was heard. Clearing history, or removing plays, writes a clear.
- **profile**: the profile's name (`name`, up to 64 bytes). The device that makes the account writes its profile's name, and writes it again when the profile is renamed. A device that joins, by pairing or with the recovery words, writes none until it has the account's; it then renames its profile to it and keeps it current from there. An account made before this has its first device write the name. No picture yet.
- **keep_offline**: saved albums and playlists kept offline everywhere, `{"offline": true}` under the item's `likes` key, written only to a server whose `GET /v1/status` lists it. A mark counts only while the item is saved: unsaving here writes its removal, and a mark pulled for an item not saved here is removed by the next sync. Saves are applied before marks in each pull.
- **inbox**: what one device sends another that isn't connected (Send to device, below). Kept as registers in `mirror.json` so snapshots hold it.

The formats are koda-cloud's `spec/v1/collections.md`, written exactly as Koda for iPhone and Mac writes them.

## The plan

Settings, Koda Cloud shows the account's plan as the server reports it (`GET /v1/account`, read through the client's `usage.read`): its name, storage (the encrypted library, ops and snapshots with their restore points) against its limit in binary megabytes, devices, and restore history. It is read after every sync, a refused one too, and kept in `plan.json`. At the device limit Add a device is turned off and says how to make room; a device past it, which the server keeps read-only, says it only receives changes. A `limit_reached` error names its limit. The app never checks a plan of its own: limits live in the server's configuration. A client without `usage.read` hides the card.

The same answer's `devices_seen` gives when the server last saw each device sign in. Each other device in the list says when it was last seen ("Not seen yet" for 0), and one not seen for 90 days (counted from when it was added if it was never seen) is offered for removal above the list, through the usual removal; "Not now" keeps it until it is seen again and then goes quiet again (`stale_kept_<device id>` in the `koda_cloud` preferences).

## Playing across devices

The live connection (koda-cloud `spec/v1/live.md`, client calls `live.*`) is `app/.../cloud/CloudLive.kt`: a WebSocket kept open while the profile has an account and Koda is on screen or playing, as Koda for iPhone keeps it. Local Only mode holds it, like sync.

- **Who's on and what they play**: Settings, Koda Cloud lists the devices on now under On now. This device says what it plays on every change and every 30 seconds while playing; a file on this device shows as idle, since no other device can play it.
- **Control another device**: while another device plays and this one doesn't, its pill ("Playing on <device>") stands where the music pill is. Play/pause and next act there; a tap opens its controls (progress, transport, volume, Play here), as does tapping a playing device under On now. A command given while the connection is down or coming back is held for up to 10 seconds and sent once it is back. It shows as pending (the play button turns to a loading indicator, the progress and volume stay where they were let go) until that device's next presence says what it did, never as done before; one that can't be sent in time, or that no presence answers within 10 seconds, rolls back and says "Couldn't reach <device>."
- **Play here**: brings that device's queue here, as the same occurrences with its shuffle order and repeat, from the same moment; the other device pauses once this one plays, never before. Songs are looked up by id: this device's queue and likes first, then YouTube Music's `music/get_queue`. The play itself carries on: just before the queue this device sends `handoff_play` (the play's start as its history key has it, the time heard, and whether Last.fm or ListenBrainz scrobbled it) and stops counting and scrobbling it, unless no answer comes in 10 seconds and it plays on. Taking a queue, this device records that play under the same `play:<song>:<start>` key, counts heard time on from where it was, and scrobbles it only if it wasn't and the total reaches the threshold.
- **Carried out here**: play, pause, next, previous, seek, volume (the phone's media volume), like, add to the queue, move and remove in it, play or open an item. `MusicService` attaches its player to `CloudLive`, so this works with Koda in the background; queue edits go through `PlayerViewModel` while it lives, so the queue on screen stays the one that plays.
- **Send to device**: Send to a device, in a song's options, a video's options, an album's or YouTube playlist's overflow, a channel's overflow and an artist page, sends it to another of the account's devices to play there or open there (`play_item` / `open_item`; albums, playlists and artists travel only in those two). A device on now gets a `command`; one that isn't gets it through the `inbox` collection, written only when the server's `GET /v1/status` lists `inbox` (read at most every 15 minutes, the last answer kept per server in the `koda_cloud` preferences), and takes it when it next syncs (a push sends it a sync hint, so a connected one takes it at once). Without either, the sheet says the device can't be reached.
- **Sent here**: an inbox item addressed to this device is removed (the removal written and saved) before it is carried out, so it happens once; a `play_item` sent more than 10 minutes before is opened instead, and one sent more than 30 days before is dropped. Playing an album, playlist or artist plays its songs from YouTube Music; with no player to play on it is opened instead. Opening goes to the album's or playlist's page or the channel; a song is offered in a snackbar with Play. With Koda off the screen an item to open waits in a notification ("Sent from your devices"), since a background app can't open a page.

## Keep offline

A Koda playlist, a saved album or a saved YouTube playlist can be kept offline: the switch is in the playlist or album page's overflow ("Keep offline everywhere" when Koda Cloud carries the mark, "Keep offline" when it stays on this device). Keeping one that isn't saved saves it. `data/OfflineKeeper.kt` does the downloads on each device:

- It reads a kept item's songs again when the app starts and once a day while it runs, so songs added later download too. A read that comes back empty, or less than half as long as the last, is taken for a failed one and the last list is kept.
- Songs marked here download at once, on any network. Marks from another device, and songs found on a later read, wait for a network that isn't metered; the overflow row then says "Waiting for Wi-Fi". Local Only mode holds them.
- The item shows on the Downloads tab as a downloaded playlist, unless it was downloaded by hand already (that card stays the listener's).
- When a mark goes (switched off, unsaved, the playlist deleted, or removed on another device), it deletes only the songs it downloaded itself that no other kept item holds; a song already downloaded when it wanted it is never its to delete. A song deleted by hand from a kept item downloads again.

The marks, each item's songs as last read, and what the keeper downloaded are in `files/keep_offline.json`, device-wide and outside Koda's backup.

## Where things are kept

Each profile's files are under `files/cloud/<profile id>/`:

- `keys.bin`: the account's keys, sealed by an AES key that never leaves the Android Keystore
- `state.json`: the client's state (chain, pending ops, cursor; nothing secret)
- `mirror.json`: the last synced value and clock of each key
- `history.json`: everything this device knows of the account's history
- `plan.json`: the account's plan as the server last reported it
- `playlists.json`: the client's merged playlists (`own_playlists`, and `playlists` to convert from), with the server that keeps them

The whole folder is excluded from Android's backups and isn't in Koda's own. A restored device joins the account again rather than taking on another device's identity.
