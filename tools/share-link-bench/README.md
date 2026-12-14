# Share link benchmark

Shares a fixed list of songs the way the share sheet does and reports, for every service, whether
it found the song's page, offered a search instead, or showed Not found, how long it took, and why.

It compiles the app's own `data/songlink` matching and parsing code (`SongLinkSources.kt`,
`SongMatching.kt`, `MusicBrainzLookup.kt`), so it needs only a JDK and network access: no
Android SDK, no phone. The request flow copies `SongLinkRepository.links`; keep them in step.

```
cd tools/share-link-bench
gradle run                                    # songs.tsv, iTunes country IN
gradle run --args="--country US songs.tsv"
```

It writes `build/share-link-benchmark.md` (tables plus per-song detail) and `.csv`, and prints
the summary. MusicBrainz allows one request a second, so 22 songs take three to four minutes.

What it does not do:
- Open the found Tidal and Amazon Music links. Those pages need JavaScript, so check a few by hand.
- Exercise the YouTube links, which come straight from the video id.

Columns in the details:
- `via` is where a found link came from (iTunes Search, Deezer search, or a MusicBrainz
  recording reached by ISRC or by text search).
- `not found` gives the reason, read from the same answer the app used, for example which
  services a MusicBrainz recording does link to.
- `search fallback (proposed)` is the Tidal or Amazon Music search link a fallback would show.
  The app does not offer these yet.
- `album page on MusicBrainz` lists Tidal or Amazon album pages attached to the song's releases,
  which the app ignores because they open the album rather than the song.
