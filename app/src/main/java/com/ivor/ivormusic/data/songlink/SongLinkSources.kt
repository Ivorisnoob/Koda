package com.ivor.ivormusic.data.songlink

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

/** The services a shared song can be linked on, in the order the share sheet lists them. */
enum class MusicService {
    YOUTUBE_MUSIC,
    YOUTUBE,
    SPOTIFY,
    APPLE_MUSIC,
    DEEZER,
    TIDAL,
    AMAZON_MUSIC,

    /** Searched only where it is used: South Asia ([SongLinkQueries.usesJioSaavn]). */
    JIOSAAVN,
}

/**
 * Builds the queries sent to each service and the links handed to the user.
 * Pure Kotlin so the odd-title cases are tested off the device.
 */
object SongLinkQueries {

    /** Long enough for any real title; past it, search APIs start refusing or returning nothing. */
    const val MAX_QUERY = 80

    /**
     * A title fit for a search box: tags, features and upload noise removed by
     * [TitleParser], double quotes dropped (Deezer's advanced search wraps
     * fields in them), cut at a word boundary. Falls back to the raw title when
     * cleaning leaves nothing searchable.
     */
    fun searchTitle(title: String, artists: List<String>): String {
        val parsed = TitleParser.parse(title, artists)
        val cleaned = parsed.core.replace(QUOTES, " ").replace(SPACES, " ").trim()
        return truncate(cleaned.ifEmpty { title.replace(QUOTES, " ").trim() })
    }

    /** The words of each version tag, so a live take is searched for as one. */
    fun versionWords(title: String): String =
        TitleParser.parse(title).versions.joinToString(" ") { tag ->
            listOf(tag.detail, if (tag.kind == "version") "version" else tag.kind)
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        }

    fun truncate(text: String, max: Int = MAX_QUERY): String {
        if (text.length <= max) return text
        val cut = text.substring(0, max)
        val space = cut.lastIndexOf(' ')
        // A title with no spaces (Chinese, Japanese) is cut where it reaches the limit,
        // taking care not to split a surrogate pair.
        val end = if (space >= max / 2) space else if (Character.isHighSurrogate(cut.last())) max - 1 else max
        return text.substring(0, end).trim()
    }

    fun deezerStrictQuery(title: String, artist: String?): String {
        val t = title.replace(QUOTES, " ").replace(SPACES, " ").trim()
        val a = artist?.replace(QUOTES, " ")?.replace(SPACES, " ")?.trim().orEmpty()
        return if (a.isEmpty()) "track:\"$t\"" else "artist:\"$a\" track:\"$t\""
    }

    fun plainQuery(vararg parts: String?): String =
        truncate(parts.filterNotNull().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" "), MAX_QUERY * 2)

    /** The country the iTunes catalogue is searched in: the device's, else the US. */
    fun itunesCountry(locale: Locale): String =
        locale.country.uppercase(Locale.ROOT).takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } } ?: "US"

    fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    fun youtubeMusic(videoId: String) = "https://music.youtube.com/watch?v=${encode(videoId)}"

    fun youtube(videoId: String) = "https://www.youtube.com/watch?v=${encode(videoId)}"

    /** A Spotify search scoped to a recording code, not a direct track link. */
    fun spotifyIsrcSearch(isrc: String): String? =
        isrc.uppercase(Locale.ROOT).takeIf { ISRC.matches(it) }?.let { "https://open.spotify.com/search/isrc%3A$it" }

    fun spotifySearch(title: String, artist: String?): String =
        "https://open.spotify.com/search/" + encode(plainQuery(title, artist))

    /**
     * JioSaavn's own web search, the one its site calls. It is offered only where
     * people use it, and it is the one service there that Koda can search freely:
     * Deezer is not available in India, so neither is the recording code it gives.
     */
    fun jioSaavnSearch(title: String, artist: String?, versions: String): String =
        "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&cc=in&p=1&n=10&q=" +
            encode(plainQuery(title, artist, versions))

    /** JioSaavn is searched where it is used: South Asia. */
    fun usesJioSaavn(country: String): Boolean = country.lowercase(Locale.ROOT) in JIOSAAVN_COUNTRIES

    /** The song's id in an Apple Music link (`?i=`), the id Apple's catalogue files it under. */
    internal fun appleTrackId(url: String): String? =
        runCatching { URI(url).query }.getOrNull().orEmpty().split('&')
            .firstOrNull { it.startsWith("i=") }?.removePrefix("i=")?.takeIf { DEEZER_ID.matches(it) }

    /**
     * The song in Apple's catalogue, which lists its recording code (ISRC). The
     * storefront is the one iTunes Search was asked in, where that id exists.
     */
    internal fun appleCatalogSong(country: String, id: String): String? {
        val store = country.lowercase(Locale.ROOT).takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } } ?: return null
        return id.takeIf { DEEZER_ID.matches(it) }?.let { "https://amp-api-edge.music.apple.com/v1/catalog/$store/songs/$it" }
    }

    internal fun deezerTrack(url: String): String? =
        runCatching { URI(url).path.substringAfterLast('/') }.getOrNull()
            ?.takeIf { DEEZER_ID.matches(it) }?.let { "https://api.deezer.com/track/$it" }

    internal fun musicBrainzISRC(isrc: String): String? =
        isrc.takeIf { ISRC.matches(it) }?.let { "https://musicbrainz.org/ws/2/isrc/$it?inc=url-rels&fmt=json" }

    internal fun musicBrainzSearch(query: SongQuery): String? {
        val artist = query.artists.firstOrNull { it.isNotBlank() } ?: return null
        if (query.title.isBlank() || query.durationMs <= 0) return null
        val title = plainQuery(searchTitle(query.title, query.artists), versionWords(query.title))
        fun phrase(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        val terms = "recording:${phrase(title)} AND artist:${phrase(truncate(artist))}"
        return "https://musicbrainz.org/ws/2/recording?query=${encode(terms)}&limit=10&fmt=json"
    }

    internal fun musicBrainzRecording(id: String): String? =
        id.lowercase(Locale.ROOT).takeIf { RECORDING_ID.matches(it) }
            ?.let { "https://musicbrainz.org/ws/2/recording/$it?inc=url-rels&fmt=json" }

    private val JIOSAAVN_COUNTRIES = setOf("in", "pk", "bd", "np", "lk", "bt", "mv")
    private val RECORDING_ID = Regex("^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$")
    private val DEEZER_ID = Regex("^[0-9]+$")
    private val QUOTES = Regex("[\"“”„«»]")
    private val SPACES = Regex("\\s+")
    internal val ISRC = Regex("^[A-Z]{2}[A-Z0-9]{3}\\d{7}$")
}

/** Reads each service's answer. Anything unexpected reads as nothing found, never as an error. */
object SongLinkParsers {

    fun deezer(body: String): List<MatchCandidate> = runCatching {
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        data.objects().mapNotNull { item ->
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val link = item.optString("link").takeIf { isOn(it, "deezer.com") } ?: return@mapNotNull null
            MatchCandidate(
                title = title,
                artist = item.optJSONObject("artist")?.optString("name").orEmpty(),
                durationMs = item.optLong("duration", 0L) * 1000,
                url = link.replace("http://", "https://"),
                album = item.optJSONObject("album")?.optString("title")?.takeIf { it.isNotBlank() },
                isrc = item.optString("isrc").uppercase(Locale.ROOT).takeIf { SongLinkQueries.ISRC.matches(it) },
            )
        }
    }.getOrDefault(emptyList())

    fun itunes(body: String): List<MatchCandidate> = runCatching {
        val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
        results.objects().mapNotNull { item ->
            if (item.optString("kind") != "song") return@mapNotNull null
            val title = item.optString("trackName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val link = item.optString("trackViewUrl").takeIf { isOn(it, "music.apple.com") || isOn(it, "itunes.apple.com") }
                ?: return@mapNotNull null
            MatchCandidate(
                title = title,
                artist = item.optString("artistName"),
                durationMs = item.optLong("trackTimeMillis", 0L),
                url = appleMusicLink(link),
                album = item.optString("collectionName").takeIf { it.isNotBlank() },
            )
        }
    }.getOrDefault(emptyList())

    /** JioSaavn's search answer. Its text arrives HTML-escaped ("&quot;", "&amp;"). */
    fun jioSaavn(body: String): List<MatchCandidate> = runCatching {
        val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
        results.objects().mapNotNull { item ->
            val title = unescape(item.optString("song").ifBlank { item.optString("title") })
                .takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val link = item.optString("perma_url").takeIf { isJioSaavnSong(it) } ?: return@mapNotNull null
            val artist = listOf("primary_artists", "singers", "music")
                .map { item.optString(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
            MatchCandidate(
                title = title,
                artist = unescape(artist),
                durationMs = (item.optString("duration").toLongOrNull() ?: 0L) * 1000,
                url = link.replace("http://", "https://"),
                album = unescape(item.optString("album")).takeIf { it.isNotBlank() },
            )
        }
    }.getOrDefault(emptyList())

    /** The recording code Apple's catalogue lists for song [id], or null. */
    internal fun appleCatalogISRC(body: String, id: String): String? = runCatching {
        val song = JSONObject(body).optJSONArray("data")?.objects().orEmpty().firstOrNull { it.optString("id") == id }
        song?.optJSONObject("attributes")?.optString("isrc")?.uppercase(Locale.ROOT)
            ?.takeIf { SongLinkQueries.ISRC.matches(it) }
    }.getOrNull()

    private fun isJioSaavnSong(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return (host == "www.jiosaavn.com" || host == "jiosaavn.com") && uri.path.orEmpty().startsWith("/song/")
    }

    private fun unescape(text: String): String {
        if ('&' !in text) return text.trim()
        var out = text
        for ((entity, character) in HTML_ENTITIES) out = out.replace(entity, character)
        return out.trim()
    }

    // "&amp;" last, so "&amp;quot;" stays the text it was.
    private val HTML_ENTITIES = listOf(
        "&quot;" to "\"", "&#039;" to "'", "&#39;" to "'", "&apos;" to "'",
        "&lt;" to "<", "&gt;" to ">", "&amp;" to "&",
    )

    internal fun deezerISRC(body: String): String? = runCatching {
        JSONObject(body).optString("isrc").uppercase(Locale.ROOT).takeIf { SongLinkQueries.ISRC.matches(it) }
    }.getOrNull()

    /** An ISRC is strong evidence, but only use relations on a matching recording row. */
    internal fun musicBrainzISRC(body: String, query: SongQuery): Map<MusicService, String> = runCatching {
        val wanted = TitleParser.parse(query.title, query.artists)
        val links = linkedMapOf<MusicService, String>()
        for (row in JSONObject(body).optJSONArray("recordings")?.objects().orEmpty()) {
            val title = row.recordingTitle() ?: continue
            val found = TitleParser.parse(title)
            if (SongText.key(wanted.core) != SongText.key(found.core) ||
                !SongMatcher.versionsAgree(wanted.versions, found.versions)) continue
            for ((service, url) in row.recordingLinks()) links.putIfAbsent(service, url)
        }
        links
    }.getOrDefault(emptyMap())

    /** A text search needs matching title, artist, version and known duration. */
    internal fun musicBrainzMatch(body: String, query: SongQuery): MatchCandidate? = runCatching {
        if (query.durationMs <= 0 || query.artists.none { it.isNotBlank() }) return null
        val candidates = JSONObject(body).optJSONArray("recordings")?.objects().orEmpty().mapNotNull { row ->
            val title = row.recordingTitle() ?: return@mapNotNull null
            val url = SongLinkQueries.musicBrainzRecording(row.optString("id")) ?: return@mapNotNull null
            val length = row.optLong("length")
            if (length <= 0 || abs(length - query.durationMs) > 8_000L) return@mapNotNull null
            val artists = row.optJSONArray("artist-credit")?.objects().orEmpty().mapNotNull { credit ->
                credit.optString("name").takeIf(String::isNotBlank)
                    ?: credit.optJSONObject("artist")?.optString("name")?.takeIf(String::isNotBlank)
            }.joinToString(", ")
            if (artists.isBlank()) return@mapNotNull null
            MatchCandidate(title, artists, length, url)
        }
        SongMatcher.best(query, candidates)
    }.getOrNull()

    internal fun musicBrainzRecording(body: String, requestedUrl: String): Map<MusicService, String> = runCatching {
        val row = JSONObject(body)
        if (SongLinkQueries.musicBrainzRecording(row.optString("id")) != requestedUrl) return emptyMap()
        row.recordingLinks()
    }.getOrDefault(emptyMap())

    private fun JSONObject.recordingTitle(): String? {
        val title = optString("title").takeIf(String::isNotBlank) ?: return null
        val note = optString("disambiguation")
        val version = TitleParser.tag(SongText.normalize(note))
        // MusicBrainz sometimes puts "live" or "acoustic" here instead of in the title.
        return if (version != null && TitleParser.parse(title).versions.none { it.kind == version.kind }) {
            "$title ($note)"
        } else title
    }

    private fun JSONObject.recordingLinks(): Map<MusicService, String> {
        val links = linkedMapOf<MusicService, String>()
        for (url in relationUrls()) {
            val service = serviceOf(url) ?: continue
            links.putIfAbsent(service, url)
        }
        return links
    }

    /**
     * Which service a MusicBrainz link is a track page on, or null. Only https
     * links to a single track count: an album or artist page would share the
     * wrong thing.
     */
    internal fun serviceOf(url: String): MusicService? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val path = uri.path.orEmpty()
        return when {
            host == "open.spotify.com" && path.startsWith("/track/") -> MusicService.SPOTIFY
            (host == "tidal.com" || host == "listen.tidal.com") &&
                (path.startsWith("/track/") || path.startsWith("/browse/track/")) -> MusicService.TIDAL
            host == "music.apple.com" && (path.contains("/song/") || uri.query.orEmpty().contains("i=")) ->
                MusicService.APPLE_MUSIC
            host == "music.amazon.com" && (path.startsWith("/tracks/") || uri.query.orEmpty().contains("trackAsin=")) ->
                MusicService.AMAZON_MUSIC
            else -> null
        }
    }

    /** iTunes answers with tracking parameters on the link; the plain song link is what a friend needs. */
    internal fun appleMusicLink(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val track = uri.query.orEmpty().split('&').firstOrNull { it.startsWith("i=") }
        val base = "https://music.apple.com${uri.path}"
        return if (track != null) "$base?$track" else base
    }

    private fun isOn(url: String, domain: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase(Locale.ROOT) ?: return false
        return host == domain || host.endsWith(".$domain")
    }

    private fun JSONObject.relationUrls(): List<String> =
        optJSONArray("relations")?.objects().orEmpty().mapNotNull {
            it.optJSONObject("url")?.optString("resource")?.takeIf(String::isNotBlank)
        }

    private fun JSONArray.objects(): List<JSONObject> =
        (0 until length()).mapNotNull { optJSONObject(it) }
}
