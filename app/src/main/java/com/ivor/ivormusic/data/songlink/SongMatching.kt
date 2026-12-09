package com.ivor.ivormusic.data.songlink

import java.text.Normalizer
import java.util.Locale

/*
 * Deciding whether a song found on another service is the song being shared.
 *
 * Pure Kotlin, no Android, so every odd title can be tested on the JVM. The
 * approach follows idonthavespotify (MIT, see THIRD_PARTY_NOTICES.md): clean
 * both titles, compare them by character-bigram similarity, and compare the
 * artists the same way. Koda adds what a wrong link would cost: version tags
 * (live, remix, sped up...) must agree, the lengths must agree, and anything
 * short of a confident match is left out rather than shown.
 */

/** What is known about the song being shared, in matcher terms. */
data class SongQuery(
    val title: String,
    /** Credited artists, one name each. Empty when the artist is unknown. */
    val artists: List<String>,
    /** Length in milliseconds; 0 or less when unknown. */
    val durationMs: Long,
    /** A plain YouTube upload: its artist is a channel and its length may include an intro. */
    val isUpload: Boolean = false,
)

/** A song as another service returned it. */
data class MatchCandidate(
    val title: String,
    /** The artist as the service displays it; may join several names. */
    val artist: String,
    /** Length in milliseconds; 0 or less when the service gave none. */
    val durationMs: Long,
    val url: String,
    val album: String? = null,
    val isrc: String? = null,
)

/** A version tag that changes what is heard (a remix, a live take), with what sets it apart. */
data class VersionTag(val kind: String, val detail: String = "")

/** A title taken apart: the song's own words, what version it is, and who is featured. */
data class ParsedTitle(
    /** The title with tags, noise and features removed, bracketed words kept. */
    val core: String,
    /** [core] with every bracketed part removed too. */
    val bare: String,
    val versions: List<VersionTag>,
    val featured: List<String>,
)

object SongText {

    /**
     * Lower case, compatibility forms folded, accents dropped from Latin, Greek
     * and Cyrillic letters only, and everything that is not a letter, number or
     * mark turned into a space. Marks stay on other scripts because there they
     * are part of the spelling: dropping a Devanagari vowel sign changes the word.
     */
    fun normalize(text: String): String {
        val folded = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(APOSTROPHES, "")
            .replace("&", " and ")
        val decomposed = Normalizer.normalize(folded, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        var baseScript: Character.UnicodeScript? = null
        var i = 0
        while (i < decomposed.length) {
            val cp = decomposed.codePointAt(i)
            i += Character.charCount(cp)
            val type = Character.getType(cp)
            val isMark = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            when {
                isMark -> if (baseScript !in ACCENTED_SCRIPTS) out.appendCodePoint(cp)
                Character.isLetterOrDigit(cp) -> {
                    baseScript = Character.UnicodeScript.of(cp)
                    out.appendCodePoint(cp)
                }
                else -> {
                    baseScript = null
                    out.append(' ')
                }
            }
        }
        return Normalizer.normalize(out, Normalizer.Form.NFC)
            .replace(SPACES, " ")
            .trim()
    }

    /**
     * The form two strings are compared in: [normalize] without spaces, so
     * "AC/DC" meets "ACDC" and Chinese or Japanese titles, written without
     * spaces, compare like any other. A title made only of symbols or emoji
     * would normalize to nothing; it is compared as written instead, so two
     * different emoji titles never look the same.
     */
    fun key(text: String): String {
        val compact = normalize(text).replace(" ", "")
        if (compact.isNotEmpty()) return compact
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .filterNot { it.isWhitespace() }
    }

    /**
     * Sorensen-Dice similarity of the two keys' character pairs, 0 to 1. Pairs
     * are taken by code point, so emoji and rarer CJK characters count as one.
     */
    fun similarity(a: String, b: String): Double {
        val x = key(a)
        val y = key(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        val xs = bigrams(x)
        val ys = bigrams(y)
        if (xs.isEmpty() || ys.isEmpty()) return 0.0
        val counts = HashMap<String, Int>()
        for (pair in xs) counts[pair] = (counts[pair] ?: 0) + 1
        var shared = 0
        for (pair in ys) {
            val left = counts[pair] ?: 0
            if (left > 0) {
                shared++
                counts[pair] = left - 1
            }
        }
        return 2.0 * shared / (xs.size + ys.size)
    }

    private fun bigrams(text: String): List<String> {
        val points = text.codePoints().toArray()
        if (points.size < 2) return emptyList()
        return (0 until points.size - 1).map { String(points, it, 2) }
    }

    private val APOSTROPHES = Regex("['\u2018\u2019\u02bc`\u00b4]")
    private val SPACES = Regex("\\s+")
    private val ACCENTED_SCRIPTS = setOf(
        Character.UnicodeScript.LATIN,
        Character.UnicodeScript.GREEK,
        Character.UnicodeScript.CYRILLIC,
    )
}

object TitleParser {

    fun parse(raw: String, artists: List<String> = emptyList()): ParsedTitle {
        var title = Normalizer.normalize(raw, Normalizer.Form.NFKC).trim()
        val versions = mutableListOf<VersionTag>()
        val featured = mutableListOf<String>()

        // Bracketed parts: a tag, a feature or noise is taken out; anything else
        // is part of the title, as in "(I Can't Get No) Satisfaction".
        val kept = StringBuilder()
        var last = 0
        for (match in BRACKETED.findAll(title)) {
            kept.append(title, last, match.range.first)
            val inner = match.groupValues[1].trim()
            if (!absorb(inner, versions, featured)) kept.append(match.value)
            last = match.range.last + 1
        }
        kept.append(title, last, title.length)
        title = kept.toString()

        // " - " parts after the first: "Song - Live at Wembley", "Song - 2011 Remaster".
        // A part with no tag word stays, since dashes also sit inside real titles.
        // A first part naming the artist is a video title's "Artist - Song".
        val parts = title.split(DASH).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size > 1) {
            val rest = mutableListOf<String>()
            val head = parts.first()
            val headKey = SongMatcher.artistKey(head)
            val headIsArtist = artists.any {
                val key = SongMatcher.artistKey(it)
                key == headKey || SongText.similarity(key, headKey) >= 0.9
            }
            val body = if (headIsArtist) parts.drop(1) else parts
            body.forEachIndexed { index, part ->
                if (index == 0 || !absorb(part, versions, featured)) rest += part
            }
            title = rest.joinToString(" - ")
        }

        // An unbracketed "feat." runs to the end of the title.
        FEAT_TAIL.find(title)?.let { match ->
            featured += splitArtists(match.groupValues[2])
            title = title.substring(0, match.range.first)
        }

        title = title.replace(SPACES, " ").trim().trimEnd('-', ' ').ifEmpty { raw.trim() }
        val bare = title.replace(BRACKETED, " ").replace(SPACES, " ").trim().ifEmpty { title }
        return ParsedTitle(core = title, bare = bare, versions = versions, featured = featured)
    }

    /**
     * Files [text] as a feature, a version tag, or noise to drop. Returns false
     * when it is none of these and belongs to the title.
     */
    private fun absorb(text: String, versions: MutableList<VersionTag>, featured: MutableList<String>): Boolean {
        FEAT_HEAD.find(text)?.let {
            featured += splitArtists(it.groupValues[2])
            return true
        }
        val words = SongText.normalize(text)
        if (words.isEmpty()) return false
        tag(words)?.let {
            versions += it
            return true
        }
        return isNeutral(words) || isNoise(words)
    }

    /** The tag a bracket or dash part names, if it changes what is heard. */
    internal fun tag(words: String): VersionTag? {
        val tokens = words.split(' ')
        fun has(vararg w: String) = w.any { it in tokens }
        fun detail(vararg drop: String) = tokens.filter { it !in drop && it !in FILLER }.joinToString(" ")
        return when {
            has("remix", "rmx", "rework", "bootleg", "flip", "vip", "mashup") ||
                (has("mix") && !has("original", "album", "radio", "extended")) ->
                VersionTag("remix", detail("remix", "rmx", "rework", "bootleg", "flip", "vip", "mashup", "mix", "edit"))
            has("live", "unplugged") || words.startsWith("en vivo") || words.startsWith("ao vivo") ->
                VersionTag("live")
            has("acoustic", "stripped") -> VersionTag("acoustic")
            has("instrumental", "inst") || words.contains("off vocal") -> VersionTag("instrumental")
            has("nightcore") || words.contains("sped up") || words.contains("speed up") -> VersionTag("sped up")
            has("slowed", "reverb") -> VersionTag("slowed")
            has("karaoke") -> VersionTag("karaoke")
            has("acapella", "acappella") || words.contains("a cappella") -> VersionTag("acapella")
            has("cover") -> VersionTag("cover")
            has("demo") -> VersionTag("demo")
            has("extended") -> VersionTag("extended")
            has("edit") && !has("radio", "single", "album", "clean", "explicit") ->
                VersionTag("remix", detail("edit"))
            tokens.lastOrNull() == "version" && tokens.size > 1 && !isNeutral(words) ->
                VersionTag("version", detail("version"))
            else -> null
        }
    }

    /** A tag that names the same recording: remasters, clean or explicit, album or single cut, a soundtrack. */
    private fun isNeutral(words: String): Boolean {
        val tokens = words.split(' ')
        if (tokens.all { it.all(Char::isDigit) || it in NEUTRAL_WORDS }) return true
        if (tokens.any { it.startsWith("remaster") }) return true
        if (tokens.first() in setOf("from", "prod", "produced", "theme", "soundtrack", "ost")) return true
        return NEUTRAL_PHRASES.any { words.contains(it) }
    }

    /** Upload clutter that says nothing about the recording. */
    private fun isNoise(words: String): Boolean =
        words.split(' ').all { it in NOISE_WORDS }

    private val BRACKETED = Regex("[(\\[{【〔]([^)\\]}】〕]*)[)\\]}】〕]")
    private val DASH = Regex("\\s+[-\u2013\u2014]\\s+")
    private val SPACES = Regex("\\s+")
    private val FEAT_HEAD = Regex("^(feat\\.?|ft\\.?|featuring|with)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val FEAT_TAIL = Regex("\\s(feat\\.?|ft\\.?|featuring)\\s+(.+)$", RegexOption.IGNORE_CASE)

    private val FILLER = setOf("version", "the", "a", "by", "x", "and", "official", "extended", "radio", "edit", "s")
    private val NEUTRAL_WORDS = setOf(
        "remaster", "remastered", "explicit", "clean", "dirty", "mono", "stereo", "deluxe", "bonus", "track",
        "single", "album", "version", "radio", "edit", "original", "mix", "lp", "ep", "uncensored", "censored",
    )
    private val NEUTRAL_PHRASES = listOf(
        "album version", "single version", "radio edit", "radio version", "original version",
        "original mix", "remastered version", "explicit version", "clean version", "bonus track",
    )
    private val NOISE_WORDS = setOf(
        "official", "video", "music", "audio", "lyric", "lyrics", "visualizer", "visualiser", "hd", "hq",
        "4k", "mv", "m", "v", "color", "colour", "coded", "full", "song", "clip", "officiel", "videoclip",
        "performance", "with", "subtitles", "sub", "eng", "han", "rom", "the", "new",
    )
}

/**
 * Splits a display artist into names for matching only: "A, B & C", "A x B",
 * "A feat. B". Display strings are never rebuilt from this, since a duo named
 * with an ampersand would come apart; [Song.artistCredits] is used when there.
 */
fun splitArtists(display: String): List<String> =
    display.split(ARTIST_SEPARATORS)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .ifEmpty { listOf(display.trim()).filter { it.isNotEmpty() } }

private val ARTIST_SEPARATORS = Regex(
    "\\s*,\\s*|\\s+&\\s+|\\s+x\\s+|\\s+and\\s+|\\s+(?:feat\\.?|ft\\.?|featuring|with)\\s+|\\s*/\\s*",
    RegexOption.IGNORE_CASE,
)

object SongMatcher {

    const val MIN_TITLE = 0.85
    const val MIN_TITLE_LOOSE = 0.92
    const val MIN_ARTIST = 0.8

    /**
     * How well [candidate] matches [query], 0 to 1, or null when it is not a
     * confident match: a different version, another artist, a length too far
     * off, or a title only somewhat alike.
     */
    fun score(query: SongQuery, candidate: MatchCandidate): Double? {
        // An upload's artist is a channel; its title often names the real artist first, "Artist - Song".
        val uploadArtist = if (query.isUpload) UPLOAD_HEAD.find(query.title)?.groupValues?.get(1) else null
        val named = query.artists + listOfNotNull(uploadArtist)
        val ours = TitleParser.parse(query.title, named)
        val queryArtists = (named + ours.featured).map(::artistKey).filter { it.isNotEmpty() }.distinct()
        val theirArtists = splitArtists(candidate.artist).map(::artistKey).filter { it.isNotEmpty() }
        val theirs = TitleParser.parse(candidate.title, splitArtists(candidate.artist))

        if (!versionsAgree(ours.versions, theirs.versions)) return null

        val title = titleScore(ours, theirs)
        val diffSeconds = if (query.durationMs > 0 && candidate.durationMs > 0) {
            kotlin.math.abs(query.durationMs - candidate.durationMs) / 1000.0
        } else {
            null
        }

        if (queryArtists.isEmpty()) {
            // No artist to go on: only an exact title at the same length will do.
            if (title < 1.0 || diffSeconds == null || diffSeconds > 2.0) return null
            return 0.6 * title + 0.1
        }

        val loose = query.isUpload || diffSeconds == null
        if (title < if (loose) MIN_TITLE_LOOSE else MIN_TITLE) return null

        val artist = artistScore(queryArtists, theirArtists + theirs.featured.map(::artistKey))
        if (artist < MIN_ARTIST) return null

        val limit = if (query.isUpload) 30.0 else 10.0
        val durationScore = when {
            diffSeconds == null -> 0.5
            diffSeconds > limit -> return null
            diffSeconds <= 3.0 -> 1.0
            else -> 1.0 - (diffSeconds - 3.0) / (limit - 3.0)
        }
        return 0.6 * title + 0.3 * artist + 0.1 * durationScore
    }

    /** The best confident match, or null. Ties go to the service's own ranking. */
    fun best(query: SongQuery, candidates: List<MatchCandidate>): MatchCandidate? {
        var best: MatchCandidate? = null
        var bestScore = 0.0
        for (candidate in candidates) {
            val score = score(query, candidate) ?: continue
            if (score > bestScore) {
                best = candidate
                bestScore = score
            }
        }
        return best
    }

    private fun titleScore(ours: ParsedTitle, theirs: ParsedTitle): Double =
        listOf(
            ours.core to theirs.core,
            ours.bare to theirs.bare,
            ours.core to theirs.bare,
            ours.bare to theirs.core,
        ).maxOf { (a, b) -> SongText.similarity(a, b) }

    /**
     * Every version that changes the sound must be on both sides, and two
     * remixes must be by the same hand. A side that names no remixer agrees
     * with any, since services often shorten it.
     */
    internal fun versionsAgree(a: List<VersionTag>, b: List<VersionTag>): Boolean {
        val kindsA = a.map { it.kind }.toSet()
        val kindsB = b.map { it.kind }.toSet()
        if (kindsA != kindsB) return false
        for (kind in kindsA) {
            val detailsA = a.filter { it.kind == kind }.map { it.detail }.filter { it.isNotEmpty() }
            val detailsB = b.filter { it.kind == kind }.map { it.detail }.filter { it.isNotEmpty() }
            if (detailsA.isEmpty() || detailsB.isEmpty()) continue
            val agree = detailsA.any { x ->
                detailsB.any { y ->
                    val kx = SongText.key(x)
                    val ky = SongText.key(y)
                    SongText.similarity(x, y) >= 0.8 || kx.contains(ky) || ky.contains(kx)
                }
            }
            if (!agree) return false
        }
        return true
    }

    private fun artistScore(ours: List<String>, theirs: List<String>): Double {
        var best = 0.0
        for (a in ours) for (b in theirs) {
            if (a.isEmpty() || b.isEmpty()) continue
            val contained = minOf(a.length, b.length) >= 3 && (a.contains(b) || b.contains(a))
            val score = if (contained) 1.0 else SongText.similarity(a, b)
            if (score > best) best = score
        }
        return best
    }

    /** An artist name as compared: channel decorations ("- Topic", "VEVO", "Official") removed. */
    internal fun artistKey(name: String): String {
        var key = SongText.key(name.replace(TOPIC, ""))
        for (suffix in listOf("vevo", "official", "officiel")) {
            if (key.length > suffix.length + 1 && key.endsWith(suffix)) key = key.removeSuffix(suffix)
        }
        return key
    }

    private val UPLOAD_HEAD = Regex("^\\s*([^-\u2013\u2014]+?)\\s+[-\u2013\u2014]\\s+\\S")
    private val TOPIC = Regex("\\s*-\\s*topic\\s*$", RegexOption.IGNORE_CASE)
}
