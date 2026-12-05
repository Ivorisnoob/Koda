package com.ivor.ivormusic.data

import java.text.Normalizer

/**
 * What the search box offers while someone is still typing: whole queries to
 * finish the words with, and, on YouTube Music, a few things to open or play
 * straight away. Both lists empty means nothing came back (offline, a 429
 * hold, or a query nobody has ever typed), which the screen reads as "show
 * only what the device itself knows".
 */
data class SearchSuggestions(
    val queries: List<String> = emptyList(),
    val results: List<SuggestedResult> = emptyList(),
) {
    val isEmpty: Boolean get() = queries.isEmpty() && results.isEmpty()
}

/** One row YouTube Music put under its suggested queries. */
sealed interface SuggestedResult {
    /** A track. [isVideo] when YouTube says it is a music video rather than the song itself. */
    data class SongResult(val song: Song, val isVideo: Boolean) : SuggestedResult
    data class ArtistResult(val artist: ArtistItem) : SuggestedResult
    data class AlbumResult(val album: PlaylistDisplayItem) : SuggestedResult
    data class PlaylistResult(val playlist: PlaylistDisplayItem) : SuggestedResult
}

/**
 * How the device's own lists are searched: the search screen's "On this
 * device" rows, a playlist's own search, and the Library's playlist filter all
 * answer the same way, so a song found in one is found in the others.
 *
 * Case, accents and punctuation are ignored ("beyonce" finds "Beyoncé",
 * "ac dc" finds "AC/DC"), and every word typed has to appear somewhere in the
 * fields given, in any order, so "creep radiohead" finds Radiohead's Creep.
 */
object LocalSearchMatcher {
    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    /** Lowercase, accents taken off, everything that is not a letter or digit a single space. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(separators, " ")
            .trim()

    /** The words of [query], normalised; empty for a query of only spaces or punctuation. */
    fun terms(query: String): List<String> =
        normalize(query).split(' ').filter(String::isNotEmpty)

    /** True when every one of [terms] appears in one of [fields]. No terms matches everything. */
    fun matches(terms: List<String>, vararg fields: String?): Boolean {
        if (terms.isEmpty()) return true
        val haystack = fields.joinToString(" ") { normalize(it.orEmpty()) }
        return terms.all { haystack.contains(it) }
    }

    /** [matches] for a song: its title, artist and album. */
    fun matchesSong(terms: List<String>, song: Song): Boolean =
        matches(terms, song.title, song.artist, song.album.takeUnless { it == UNKNOWN_ALBUM })

    /**
     * Songs matching [query], those whose title starts with what was typed
     * first, then the rest in the order given.
     */
    fun songs(query: String, songs: List<Song>): List<Song> {
        val terms = terms(query)
        if (terms.isEmpty()) return emptyList()
        val first = terms.joinToString(" ")
        return songs.filter { matchesSong(terms, it) }
            .sortedBy { if (normalize(it.title).startsWith(first)) 0 else 1 }
    }
}
