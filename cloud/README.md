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

- **likes**: liked songs, keyed `song:<video id>`. Albums, playlists and artists saved on iPhone or Mac are kept and passed on, never shown or changed here.
- **playlists**: your own playlists, keyed by their UUID in upper case. Covers and songs from this device's files stay on this device. Playlists are device-wide on Android, not per profile, so they sync with whichever profile has Koda Cloud.
- **history**: every YouTube play, keyed `play:<video id>:<start ms>`, with how long it was heard. Clearing history, or removing plays, writes a clear.

The formats are koda-cloud's `spec/v1/collections.md`, written exactly as Koda for iPhone and Mac writes them.

## The plan

Settings, Koda Cloud shows the account's plan as the server reports it (`GET /v1/account`, read through the client's `usage.read`): its name, storage (the encrypted library, ops and snapshots with their restore points) against its limit in binary megabytes, devices, and restore history. It is read after every sync, a refused one too, and kept in `plan.json`. At the device limit Add a device is turned off and says how to make room; a device past it, which the server keeps read-only, says it only receives changes. A `limit_reached` error names its limit. The app never checks a plan of its own: limits live in the server's configuration. A client without `usage.read` hides the card.

The same answer's `devices_seen` gives when the server last saw each device sign in. Each other device in the list says when it was last seen ("Not seen yet" for 0), and one not seen for 90 days (counted from when it was added if it was never seen) is offered for removal above the list, through the usual removal; "Not now" keeps it until it is seen again and then goes quiet again (`stale_kept_<device id>` in the `koda_cloud` preferences).

## Playing across devices

The live connection (koda-cloud `spec/v1/live.md`, client calls `live.*`) is `app/.../cloud/CloudLive.kt`: a WebSocket kept open while the profile has an account and Koda is on screen or playing, as Koda for iPhone keeps it. Local Only mode holds it, like sync.

- **Who's on and what they play**: Settings, Koda Cloud lists the devices on now under On now. This device says what it plays on every change and every 30 seconds while playing; a file on this device shows as idle, since no other device can play it.
- **Control another device**: while another device plays and this one doesn't, its pill ("Playing on <device>") stands where the music pill is. Play/pause and next act there; a tap opens its controls (progress, transport, volume, Play here), as does tapping a playing device under On now.
- **Play here**: brings that device's queue here, as the same occurrences with its shuffle order and repeat, from the same moment; the other device pauses once this one plays, never before. Songs are looked up by id: this device's queue and likes first, then YouTube Music's `music/get_queue`.
- **Carried out here**: play, pause, next, previous, seek, volume (the phone's media volume), like, add to the queue, move and remove in it, play an item. `MusicService` attaches its player to `CloudLive`, so this works with Koda in the background; queue edits go through `PlayerViewModel` while it lives, so the queue on screen stays the one that plays.

## Where things are kept

Each profile's files are under `files/cloud/<profile id>/`:

- `keys.bin`: the account's keys, sealed by an AES key that never leaves the Android Keystore
- `state.json`: the client's state (chain, pending ops, cursor; nothing secret)
- `mirror.json`: the last synced value and clock of each key
- `history.json`: everything this device knows of the account's history
- `plan.json`: the account's plan as the server last reported it

The whole folder is excluded from Android's backups and isn't in Koda's own. A restored device joins the account again rather than taking on another device's identity.
