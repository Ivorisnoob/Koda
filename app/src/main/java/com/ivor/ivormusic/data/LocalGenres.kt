package com.ivor.ivormusic.data

import java.util.Locale

/**
 * The genres a file's genre tag names.
 *
 * Taggers write the tag several ways, and each one is read here rather than
 * shown raw:
 *  - several genres in one tag, separated by ";", "|" or a NUL (ID3v2.4's own
 *    separator, which some readers hand over as is);
 *  - ID3v1's numbered genres, bare ("17") or in brackets ("(17)", "(17)(26)"),
 *    with any words after the brackets taking their place ("(17)Rock Opera"),
 *    and the "(RX)" / "(CR)" shorthands for Remix and Cover.
 *
 * "/" and "," are deliberately not separators: "Hip-Hop/Rap", "Pop/Funk" and
 * "Folk, World, & Country" are single genres as the stores and ID3v1 itself
 * spell them, and splitting them would invent genres nobody tagged.
 *
 * Placeholder values ("Unknown", "<unknown>", "Other genre"...) are dropped, and
 * the same genre named twice in different case comes back once.
 */
fun parseGenreTag(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    val genres = ArrayList<String>()
    val seen = HashSet<String>()
    for (part in raw.split(';', '|', '\u0000')) {
        for (genre in readId3Genre(part.trim())) {
            val name = genre.trim().replace(WHITESPACE, " ")
            if (name.isEmpty() || isPlaceholderGenre(name)) continue
            if (seen.add(genreKey(name))) genres += name
        }
    }
    return genres
}

/** The key two spellings of one genre share: case and spacing do not split a genre. */
fun genreKey(name: String): String = name.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

private val WHITESPACE = Regex("\\s+")

private fun isPlaceholderGenre(name: String): Boolean =
    genreKey(name) in PLACEHOLDER_GENRES

private val PLACEHOLDER_GENRES = setOf(
    "unknown", "<unknown>", "unknown genre", "genre", "none", "null", "n/a", "-",
)

/**
 * One part of a genre tag with ID3v1's numbering resolved.
 *
 * "(17)(26)" names two genres, "(17)Rock Opera" names one (the words refine
 * the number and win), "((Live)" is the escape for a genre that really starts
 * with a bracket. A bracketed number with no genre behind it names nothing.
 */
private fun readId3Genre(part: String): List<String> {
    if (part.isEmpty()) return emptyList()
    part.toIntOrNull()?.let { code -> return listOf(ID3V1_GENRES[code] ?: part) }
    if (!part.startsWith("(")) return listOf(part)
    if (part.startsWith("((")) return listOf(part.substring(1))

    val references = ArrayList<String>()
    var rest = part
    while (rest.startsWith("(")) {
        val close = rest.indexOf(')')
        if (close < 0) break
        val inner = rest.substring(1, close).trim()
        val name = when {
            inner.equals("RX", ignoreCase = true) -> "Remix"
            inner.equals("CR", ignoreCase = true) -> "Cover"
            else -> inner.toIntOrNull()?.let { ID3V1_GENRES[it] }
        }
        // Not a reference after all ("(Live) Recordings"): the whole part is
        // the genre's own name.
        if (name == null && inner.toIntOrNull() == null) return listOf(part)
        name?.let { references += it }
        rest = rest.substring(close + 1)
    }
    val refinement = rest.trim()
    return if (refinement.isNotEmpty()) listOf(refinement) else references
}

/**
 * ID3v1's genre list with Winamp's extensions, as the numbers are still found
 * in older files. 133 is left out: its name is a slur, and a file tagged with
 * it reads as having no genre.
 */
private val ID3V1_GENRES: Map<Int, String> = listOf(
    "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
    "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap",
    "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks",
    "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance",
    "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
    "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop", "Instrumental Rock",
    "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance", "Dream",
    "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
    "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi",
    "Tribal", "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
    "Folk", "Folk-Rock", "National Folk", "Swing", "Fast Fusion", "Bebop", "Latin", "Revival",
    "Celtic", "Bluegrass", "Avantgarde", "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock",
    "Big Band", "Chorus", "Easy Listening", "Acoustic", "Humour", "Speech", "Chanson", "Opera",
    "Chamber Music", "Sonata", "Symphony", "Booty Bass", "Primus", "Porn Groove", "Satire", "Slow Jam",
    "Club", "Tango", "Samba", "Folklore", "Ballad", "Power Ballad", "Rhythmic Soul", "Freestyle",
    "Duet", "Punk Rock", "Drum Solo", "A Cappella", "Euro-House", "Dance Hall", "Goa", "Drum & Bass",
    "Club-House", "Hardcore Techno", "Terror", "Indie", "Britpop", "", "Polsk Punk", "Beat",
    "Christian Gangsta Rap", "Heavy Metal", "Black Metal", "Crossover", "Contemporary Christian", "Christian Rock", "Merengue", "Salsa",
    "Thrash Metal", "Anime", "J-Pop", "Synthpop",
).withIndex().filter { it.value.isNotEmpty() }.associate { it.index to it.value }

/**
 * Group things that carry a genre tag into genres. A song tagged with two
 * genres is in both. The display name is the spelling most of the songs use
 * (ties go to the first seen), and the genres come back sorted by
 * [librarySortKey]. Songs without a usable genre are in none.
 */
fun <T> groupByGenre(items: List<T>, tag: (T) -> String?): List<Pair<String, List<T>>> {
    class Bucket {
        val items = ArrayList<T>()
        val spellings = LinkedHashMap<String, Int>()
    }
    val buckets = LinkedHashMap<String, Bucket>()
    for (item in items) {
        for (genre in parseGenreTag(tag(item))) {
            val bucket = buckets.getOrPut(genreKey(genre)) { Bucket() }
            bucket.items += item
            bucket.spellings[genre] = (bucket.spellings[genre] ?: 0) + 1
        }
    }
    return buckets.values
        .map { bucket ->
            val name = bucket.spellings.entries.maxBy { it.value }.key
            name to bucket.items.toList()
        }
        .sortedBy { (name, _) -> librarySortKey(name) }
}

/**
 * The Library's genres: device songs grouped by their genre tag, each genre's
 * songs ordered the way a genre page reads best, artist by artist and each
 * artist's albums in track order. A song in the Library twice (a scan and its
 * download) counts once.
 */
fun List<Song>.groupSongsByGenre(): List<Pair<String, List<Song>>> =
    groupByGenre(distinctBy { it.id }) { it.genre }
        .map { (name, songs) -> name to songs.sortedInGenreOrder() }

private fun List<Song>.sortedInGenreOrder(): List<Song> =
    groupBy { librarySortKey(it.artist) }
        .toSortedMap()
        .values
        .flatMap { byArtist ->
            byArtist.groupBy { librarySortKey(it.album) }
                .toSortedMap()
                .values
                .flatMap { it.sortedInAlbumOrder() }
        }
