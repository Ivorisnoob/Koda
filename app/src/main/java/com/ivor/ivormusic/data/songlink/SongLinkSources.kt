package com.ivor.ivormusic.data.songlink

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/** The services a shared song can be linked on, in the order the share sheet lists them. */
enum class MusicService {
    YOUTUBE_MUSIC,
    YOUTUBE,
    SPOTIFY,
    APPLE_MUSIC,
    DEEZER,
    TIDAL,
    AMAZON_MUSIC,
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

    /** Spotify's search for one ISRC lands on that exact recording; no key needed. */
    fun spotifyIsrcSearch(isrc: String): String? =
        isrc.uppercase(Locale.ROOT).takeIf { ISRC.matches(it) }?.let { "https://open.spotify.com/search/isrc%3A$it" }

    fun spotifySearch(title: String, artist: String?): String =
        "https://open.spotify.com/search/" + encode(plainQuery(title, artist))

    private val QUOTES = Regex("[\"“”„«»]")
    private val SPACES = Regex("\\s+")
    internal val ISRC = Regex("^[A-Z]{2}[A-Z0-9]{3}\\d{7}$")
}

/** Links MusicBrainz knows for a recording, each checked to point where it claims. */
data class MusicBrainzLinks(
    val titles: List<String>,
    val links: Map<MusicService, String>,
)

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

    fun musicBrainz(body: String): MusicBrainzLinks = runCatching {
        val root = JSONObject(body)
        val recordings = root.optJSONArray("recordings")?.objects().orEmpty()
        val titles = recordings.mapNotNull { it.optString("title").takeIf(String::isNotBlank) }
        val urls = (recordings.flatMap { it.relationUrls() } + root.relationUrls())
        val links = LinkedHashMap<MusicService, String>()
        for (url in urls) {
            val service = serviceOf(url) ?: continue
            links.putIfAbsent(service, url)
        }
        MusicBrainzLinks(titles, links)
    }.getOrDefault(MusicBrainzLinks(emptyList(), emptyMap()))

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
