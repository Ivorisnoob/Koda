package com.ivor.ivormusic.data.songlink

/** Uses the ISRC first, then tries a bounded, independent recording search when Spotify is missing. */
internal class MusicBrainzLookup(private val fetch: suspend (String) -> String?) {
    suspend fun links(query: SongQuery, isrc: String?): Map<MusicService, String> {
        val byCode = isrc?.let(SongLinkQueries::musicBrainzISRC)?.let { fetch(it) }
            ?.let { SongLinkParsers.musicBrainzISRC(it, query) }.orEmpty()
        if (MusicService.SPOTIFY in byCode) return byCode

        val search = SongLinkQueries.musicBrainzSearch(query) ?: return byCode
        val match = fetch(search)?.let { SongLinkParsers.musicBrainzMatch(it, query) } ?: return byCode
        val byRecording = fetch(match.url)?.let { SongLinkParsers.musicBrainzRecording(it, match.url) }.orEmpty()
        return byRecording + byCode // Keep any links already found by the exact recording code.
    }
}
