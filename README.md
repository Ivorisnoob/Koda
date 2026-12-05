<p align="center">
  <img src="icon.svg" width="110" alt="Koda logo"/>
</p>

<h1 align="center">Koda</h1>

<p align="center">A music and video player for Android, running on YouTube Music and YouTube.</p>

Koda is two apps in one. Flip the switch on Home and it goes from a music player to a video app and back, with its own feed, search, library and player for each.

There are no ads, no API keys, and you don't need an account. Searching, streaming, downloads, playlists, likes and subscriptions all work on your phone alone. Sign in if you want your YouTube feeds and library too.

<p align="center">
  <img src="https://raw.githubusercontent.com/Ivorisnoob/Koda/main/Screenshots/01-home-music-your-mix.png" width="24%" alt="Music home"/>
  <img src="https://raw.githubusercontent.com/Ivorisnoob/Koda/main/Screenshots/03-player-editorial.png" width="24%" alt="Music player"/>
  <img src="https://raw.githubusercontent.com/Ivorisnoob/Koda/main/Screenshots/41-home-video-recommended.png" width="24%" alt="Video home"/>
  <img src="https://raw.githubusercontent.com/Ivorisnoob/Koda/main/Screenshots/42-video-watch-page.png" width="24%" alt="Video player"/>
</p>

## Download

Get the latest APK from [Releases](https://github.com/Ivorisnoob/Koda/releases/latest). You need Android 8.0 or newer. Most phones want the `arm64-v8a` file; `universal` works on anything but is bigger.

Koda checks for updates on its own after that. Official builds only come from this page and the [Telegram group](https://t.me/ivorisnoob_chat), so please don't install it from anywhere else.

## What's in it

**Music**

- Search, stream and download songs, albums, artists and playlists
- Ten player styles, one of them built by you
- Synced lyrics, and lyric cards to share
- Crossfade and AutoMix, speed and pitch, a sleep timer
- Your own playlists, likes and history, with or without an account
- Recap, your listening told as a story for any week, month or year
- Music already on your phone plays here too

**Video**

- Your feed, subscriptions, channels, comments and live chat
- Up to 4K, captions, chapters and picture-in-picture
- SponsorBlock, dubbed audio, video shaders and smooth motion
- Shorts, or no Shorts at all if you'd rather not see them
- Follow channels without an account, or bring them over from NewPipe

**All over**

- Downloads that play offline
- Several accounts and profiles, incognito and backups
- Colours from your wallpaper or the song you're playing
- Widgets, Android Auto, tablets and keyboard shortcuts
- 25 languages besides English

## Koda on other devices

Koda also has its own apps for other platforms. They're written from scratch for each one rather than ported, and they can all import a backup from the Android app, so your library comes with you. They're newer, so they don't have everything above yet.

| Platform | App | Download |
|---|---|---|
| Android 8.0+ | Koda (this repository) | [Releases](https://github.com/Ivorisnoob/Koda/releases/latest) |
| iPhone and Mac (iOS and macOS 26+) | [Koda for iPhone and Mac](https://github.com/Ivorisnoob/iKoda) | [Releases](https://github.com/Ivorisnoob/iKoda/releases/latest), or the AltStore and SideStore source |
| Windows 11 | [Koda for Windows](https://github.com/Ivorisnoob/koda-windows) | [Releases](https://github.com/Ivorisnoob/koda-windows/releases/latest) |

## Building it

```bash
git clone https://github.com/Ivorisnoob/Koda.git
cd Koda
./gradlew assembleDebug
```

Release builds need a keystore at `keystore/ivormusic.jks`, with its passwords in `local.properties` or the `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` environment variables. If you want to know how the app fits together, start with [CLAUDE.md](CLAUDE.md) and the [docs](docs/) folder.

## Helping out

Bugs and ideas go in [Issues](https://github.com/Ivorisnoob/Koda/issues). For questions, beta builds or just chatting, come to [Telegram](https://t.me/ivorisnoob_chat). Pull requests are welcome; please open them against `beta`, not `main`. [CONTRIBUTING.md](CONTRIBUTING.md) has the rest.

If you find a security problem, please report it privately through [Security Advisories](https://github.com/Ivorisnoob/Koda/security/advisories) rather than in public. See [SECURITY.md](SECURITY.md).

## Thanks

Smooth motion draws its in-between frames with a port of [open-svpflow](https://github.com/Z1xus/open-svpflow) (Apache 2.0), and learned from AMD's [FidelityFX SDK](https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK) and FFmpeg's [`minterpolate`](https://github.com/FFmpeg/FFmpeg/blob/master/libavfilter/vf_minterpolate.c). [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) has the details and licences, and every library Koda uses is listed under Open-source licences in the app's settings.

## License

[GPL-3.0](LICENSE). Made by ivorisnoob.

Koda isn't affiliated with, endorsed by or connected to Google, YouTube or YouTube Music. Those names belong to Google LLC.
