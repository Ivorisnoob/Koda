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

## Where things are kept

Each profile's files are under `files/cloud/<profile id>/`:

- `keys.bin`: the account's keys, sealed by an AES key that never leaves the Android Keystore
- `state.json`: the client's state (chain, pending ops, cursor; nothing secret)
- `mirror.json`: the last synced value and clock of each key
- `history.json`: everything this device knows of the account's history

The whole folder is excluded from Android's backups and isn't in Koda's own. A restored device joins the account again rather than taking on another device's identity.
