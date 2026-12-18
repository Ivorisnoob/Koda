package com.ivor.ivormusic.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.Normalizer
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/**
 * Reading a Spotify song, playlist or album so it can be found on YouTube
 * Music. Nothing is played or downloaded from Spotify, and there is no
 * Spotify account, key or token of the user's involved: the requests are for
 * the public embed page, the one a blog post showing the playlist loads, and,
 * for a playlist longer than that page shows, the anonymous session the page
 * itself carries (see [SpotifyWebList]).
 */

/** A song, playlist or album a Spotify link names. [kind] is `track`, `album` or `playlist`. */
data class SpotifyRef(val kind: String, val id: String) {
    val isCollection: Boolean get() = kind == "album" || kind == "playlist"

    /** The link as Spotify writes it, which is also how MusicBrainz files it. */
    val url: String get() = "https://open.spotify.com/$kind/$id"
}

data class SpotifyTrack(
    val title: String,
    /** The artist line as Spotify prints it: several names joined by commas. */
    val artists: String,
    val durationMs: Long,
    /** The song's own Spotify id, when the page gave it: the way to ask MusicBrainz about it. */
    val id: String? = null,
    /**
     * Each artist on their own, when Spotify gave them apart. Spotify joins
     * names with a comma and a no-break space, so a name's own comma
     * ("Tyler, The Creator") survives here where splitting [artists] would cut it.
     */
    val artistNames: List<String> = emptyList(),
)

data class SpotifyCollection(
    val name: String,
    val owner: String?,
    val tracks: List<SpotifyTrack>,
    val isPlaylist: Boolean,
    /**
     * How many songs the playlist really holds, when Spotify said. Null when
     * only the embed page could be read, which says nothing about it.
     */
    val total: Int? = null,
    /** How many entries the embed page listed, episodes included. */
    val embedCount: Int = tracks.size,
) {
    /**
     * Some songs may be missing: fewer than [total], or, with no total, as
     * many as the embed page ever lists, which may be where it stopped.
     */
    val mayBeTruncated: Boolean
        get() = isPlaylist && (total?.let { tracks.size < it } ?: (embedCount >= SPOTIFY_EMBED_TRACK_LIMIT))
}

/** The embed page lists no more than this many songs of a playlist. [verified October 2026] */
const val SPOTIFY_EMBED_TRACK_LIMIT = 100

object SpotifyLinks {
    private val web = Regex(
        """open\.spotify\.com/(?:intl-[a-z]{2,3}(?:-[a-z]{2,4})?/)?(?:embed/)?(track|playlist|album)/([A-Za-z0-9]{22})"""
    )
    private val uri = Regex("""spotify:(track|playlist|album):([A-Za-z0-9]{22})""")
    private val short = Regex("""https?://(?:spotify\.link|spotify\.app\.link)/[A-Za-z0-9_-]+""", RegexOption.IGNORE_CASE)

    /** The first song, playlist or album link in [text], which may be a whole shared message. */
    fun parse(text: String): SpotifyRef? {
        val match = web.find(text) ?: uri.find(text) ?: return null
        return SpotifyRef(match.groupValues[1], match.groupValues[2])
    }

    /** The first playlist or album link in [text]: what the import screen takes. */
    fun parseCollection(text: String): SpotifyRef? = parse(text)?.takeIf { it.isCollection }

    /**
     * A `spotify.link` short link in [text], which Spotify's share button
     * hands out. Where it leads is only known by following it.
     */
    fun shortLink(text: String): String? = short.find(text)?.value

    /** Whether [text] holds anything of Spotify's that Koda opens. */
    fun isSpotify(text: String): Boolean = parse(text) != null || shortLink(text) != null
}

internal object SpotifyEmbedParser {
    private val nextData = Regex(
        """<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""",
        RegexOption.DOT_MATCHES_ALL
    )

    /**
     * The embed page carries its state as JSON in a `__NEXT_DATA__` script,
     * at `props.pageProps.state`. Null when the page is not that shape.
     */
    fun state(html: String): JSONObject? {
        val json = nextData.find(html)?.groupValues?.get(1) ?: return null
        return runCatching {
            JSONObject(json).optJSONObject("props")?.optJSONObject("pageProps")?.optJSONObject("state")
        }.getOrNull()
    }

    /** The anonymous session the page's own player uses. */
    fun accessToken(state: JSONObject): String? =
        state.optJSONObject("settings")?.optJSONObject("session")
            ?.optString("accessToken")?.trim()?.takeIf { it.isNotEmpty() }

    private fun entity(state: JSONObject): JSONObject? =
        state.optJSONObject("data")?.optJSONObject("entity")

    fun parse(html: String): SpotifyCollection? = state(html)?.let(::collection)

    /**
     * `data.entity`, with `name`, `subtitle` (the owner, or an album's artist)
     * and a `trackList` of `{uri, title, subtitle, duration, entityType}`
     * where `subtitle` is the artist line and `duration` is milliseconds. The
     * same shape serves playlists and albums. [verified October 2026, anonymous]
     *
     * Null when there is no entity - a private or removed playlist answers
     * with a page that has none.
     */
    fun collection(state: JSONObject): SpotifyCollection? {
        val entity = entity(state) ?: return null
        val list = entity.optJSONArray("trackList") ?: return null
        val tracks = buildList {
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                // Playlists can hold podcast episodes, which have no song to find.
                if (item.optString("entityType", "track") != "track") continue
                val title = item.optString("title").trim()
                if (title.isEmpty()) continue
                val subtitle = item.optString("subtitle").trim()
                add(
                    SpotifyTrack(
                        title = title,
                        artists = subtitle,
                        durationMs = item.optLong("duration", 0L),
                        id = trackId(item.optString("uri")),
                        artistNames = artistsInSubtitle(subtitle),
                    )
                )
            }
        }
        val name = entity.optString("name").ifBlank { entity.optString("title") }.trim()
        if (name.isEmpty() && tracks.isEmpty()) return null
        return SpotifyCollection(
            name = name,
            owner = entity.optString("subtitle").trim().takeIf { it.isNotEmpty() },
            tracks = tracks,
            isPlaylist = entity.optString("type") == "playlist",
            embedCount = list.length(),
        )
    }

    /**
     * A song's embed page: `data.entity` with `type` "track", `title` (or
     * `name`), `artists` of `{name}`, `duration` in milliseconds and `uri`.
     */
    fun track(state: JSONObject): SpotifyTrack? {
        val entity = entity(state) ?: return null
        if (entity.optString("type", "track") != "track") return null
        val title = entity.optString("title").ifBlank { entity.optString("name") }.trim()
        if (title.isEmpty()) return null
        val names = buildList {
            val artists = entity.optJSONArray("artists")
            for (i in 0 until (artists?.length() ?: 0)) {
                artists?.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        return SpotifyTrack(
            title = title,
            artists = names.joinToString(", "),
            durationMs = entity.optLong("duration", 0L),
            id = trackId(entity.optString("uri")) ?: entity.optString("id").takeIf { it.length == 22 },
            artistNames = names,
        )
    }

    /** Spotify joins a song's artists with ",\u00A0"; a name's own comma has a plain space after it. */
    fun artistsInSubtitle(subtitle: String): List<String> =
        subtitle.split(",\u00A0").map { it.trim() }.filter { it.isNotEmpty() }

    /** The id in a `spotify:track:…` uri; null for an episode or a local file. */
    fun trackId(uri: String?): String? =
        uri?.let(SpotifyLinks::parse)?.takeIf { it.kind == "track" }?.id
}

/**
 * Whether a YouTube Music song is the same recording as a Spotify track.
 *
 * Deliberately strict: an import that guesses fills a playlist with covers and
 * live versions nobody asked for, which is why this feature was once turned
 * down. A song is taken only when the title is the same, the artist is the
 * same and the length agrees to within a couple of seconds; anything less is
 * reported as not found and left out.
 */
internal object SpotifyMatcher {
    /** YouTube reports whole seconds, so identical recordings can differ by a second or two. */
    private const val DURATION_SLACK_MS = 2_500L

    private val featuring = Regex("""[(\[]\s*(feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val trailingFeaturing = Regex("""\s(feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
    private val marks = Regex("""\p{Mn}+""")
    private val notWord = Regex("""[^\p{L}\p{N}]+""")

    /** Lower case, accents and punctuation gone, so "Beyoncé" and "Song - Live" compare cleanly. */
    fun normalize(text: String): String =
        marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
            .lowercase()
            .replace("&", " and ")
            .replace(notWord, " ")
            .trim()

    /**
     * Guest credits live in the title on one service and in the artist line on
     * the other, so they are dropped from the title before comparing. Version
     * words (live, remaster, acoustic) stay: those are different recordings.
     */
    fun normalizeTitle(title: String): String =
        normalize(trailingFeaturing.replace(featuring.replace(title, " "), ""))

    private val between = Regex("""\s*(?:,|;|•|&|\band\b|\bx\b|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)

    /** The artists an artist line names, each normalized. */
    private fun names(line: String): List<String> =
        line.split(between).map(::normalize).filter { it.isNotEmpty() }

    private fun words(line: String): List<String> =
        normalize(line).split(" ").filter { it.isNotEmpty() && it != "and" }

    /**
     * The lead artist of either line is one of the artists the other names -
     * a whole name, so "Low" is not "Lowell" and "Band" is not "Tribute Band".
     * Names with a comma or an ampersand of their own ("Tyler, The Creator",
     * "Simon & Garfunkel") split wrongly on both sides alike, so the lines are
     * also compared whole: one may only add guests to the end of the other.
     */
    fun sameArtist(spotifyArtists: String, youtubeArtist: String): Boolean {
        val spotifyNames = names(spotifyArtists)
        val youtubeNames = names(youtubeArtist)
        if (spotifyNames.isEmpty() || youtubeNames.isEmpty()) return false
        if (spotifyNames.first() in youtubeNames || youtubeNames.first() in spotifyNames) return true
        val a = words(spotifyArtists)
        val b = words(youtubeArtist)
        val (short, long) = if (a.size <= b.size) a to b else b to a
        return short.isNotEmpty() && long.take(short.size) == short
    }

    /**
     * The same artist, when Spotify named them apart: the lead credited
     * whole on the other side, so "Tyler, The Creator" is one name.
     */
    private fun sameArtist(track: SpotifyTrack, youtubeArtist: String): Boolean {
        if (sameArtist(track.artists, youtubeArtist)) return true
        val lead = track.artistNames.firstOrNull()?.let(::normalize)?.takeIf { it.isNotEmpty() } ?: return false
        val line = normalize(youtubeArtist)
        return line == lead || line.startsWith("$lead ")
    }

    fun isExact(track: SpotifyTrack, song: Song): Boolean {
        if (song.duration <= 0L || track.durationMs <= 0L) return false
        if (abs(song.duration - track.durationMs) > DURATION_SLACK_MS) return false
        if (normalizeTitle(track.title) != normalizeTitle(song.title)) return false
        return sameArtist(track, song.artist)
    }

    /** The first exact match in search order, which is YouTube Music's own ranking. */
    fun pick(track: SpotifyTrack, candidates: List<Song>): Song? =
        candidates.firstOrNull { isExact(track, it) }

    /** The lead artist, whole when Spotify gave the names apart. */
    fun leadArtist(track: SpotifyTrack): String =
        track.artistNames.firstOrNull() ?: track.artists.split(",").first().trim()

    /** What to type into YouTube Music's search for this track. */
    fun query(track: SpotifyTrack): String = "${track.title} ${leadArtist(track)}".trim()

    /**
     * A YouTube Music album that is this Spotify album: the same name, by an
     * artist the album credits. A deluxe edition or a tribute has another
     * name and isn't taken; with several, YouTube's own order decides.
     */
    fun pickAlbum(name: String, byline: String?, albums: List<PlaylistDisplayItem>): PlaylistDisplayItem? {
        val wanted = normalize(name)
        if (wanted.isEmpty() || byline.isNullOrBlank()) return null
        val credit = SpotifyTrack(name, byline, 0L, artistNames = SpotifyEmbedParser.artistsInSubtitle(byline))
        return albums.firstOrNull { album ->
            album.url.contains("/browse/MPREb") &&
                normalize(album.name) == wanted && sameArtist(credit, album.uploaderName)
        }
    }
}

/** Spotify's public pages and, for a long playlist, its web player's anonymous session. */
internal class SpotifyPlaylistSource {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .buildThroughProxy()

    /**
     * Where a `spotify.link` short link leads. It answers with a redirect to
     * the song's page, or with a page that sends the browser on with a script,
     * so the landing page's own text is read when the address names nothing.
     */
    suspend fun follow(shortLink: String): SpotifyRef? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(shortLink)
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            SpotifyLinks.parse(response.request.url.toString())?.let { return@withContext it }
            val source = response.body?.source() ?: return@withContext null
            source.request(SHORT_LINK_PAGE_BYTES)
            val bytes = source.buffer.let { it.readByteArray(minOf(it.size, SHORT_LINK_PAGE_BYTES)) }
            SpotifyLinks.parse(bytes.toString(Charsets.UTF_8))
        }
    }

    /** The embed page's state; null when the item is private, gone, or the page unreadable. */
    private suspend fun embedState(ref: SpotifyRef): JSONObject? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://open.spotify.com/embed/${ref.kind}/${ref.id}")
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            response.body?.string()?.let(SpotifyEmbedParser::state)
        }
    }

    /** A song's title, artists and length. */
    suspend fun track(ref: SpotifyRef): SpotifyTrack? = embedState(ref)?.let(SpotifyEmbedParser::track)

    /**
     * A playlist's or album's songs. A playlist is read whole where Spotify's
     * web player gives it; the embed page's first 100 otherwise.
     */
    suspend fun load(ref: SpotifyRef): SpotifyCollection? {
        val state = embedState(ref) ?: return null
        val collection = SpotifyEmbedParser.collection(state) ?: return null
        if (ref.kind != "playlist") return collection
        val token = SpotifyEmbedParser.accessToken(state) ?: return collection
        // Asked for a short list too: the page leaves entries out of its 100,
        // so its own count doesn't tell whether there are more.
        val ids = trackIds(ref.id, token) ?: return collection
        if (ids.size <= collection.tracks.size) return collection.copy(total = ids.size)
        val (tracks, whole) = details(ids, token)
        return when {
            // Songs Spotify took down have no details, and aren't missing.
            whole -> collection.copy(tracks = tracks, total = tracks.size)
            tracks.size > collection.tracks.size -> collection.copy(tracks = tracks, total = ids.size)
            else -> collection.copy(total = ids.size)
        }
    }

    private suspend fun trackIds(id: String, token: String): List<String>? {
        val request = Request.Builder().url(SpotifyWebList.playlistUrl(id)).build()
        val body = webPlayer(request, "application/json", token) ?: return null
        // A long playlist's answer runs to megabytes, so it is read off the main thread.
        return withContext(Dispatchers.Default) {
            runCatching { SpotifyWebList.trackIds(JSONObject(body.toString(Charsets.UTF_8))) }.getOrNull()
        }
    }

    /**
     * The songs' titles, artists and lengths in the playlist's order, a few
     * batches at a time. When a batch fails, the songs before it are kept.
     */
    private suspend fun details(ids: List<String>, token: String): Pair<List<SpotifyTrack>, Boolean> {
        val batches = ids.chunked(SpotifyWebList.BATCH_SIZE)
        val tracks = ArrayList<SpotifyTrack>(ids.size)
        for (group in batches.chunked(SpotifyWebList.PARALLEL_BATCHES)) {
            val answers = coroutineScope {
                group.map { batch -> async { detailsBatch(batch, token) } }.awaitAll()
            }
            for ((batch, answer) in group.zip(answers)) {
                if (answer == null) return tracks to false
                batch.mapNotNullTo(tracks) { answer[it] }
            }
        }
        return tracks to true
    }

    private suspend fun detailsBatch(ids: List<String>, token: String): Map<String, SpotifyTrack>? {
        val request = Request.Builder()
            .url(SpotifyWebList.DETAILS_URL)
            .post(SpotifyWebList.detailsRequest(ids).toRequestBody(PROTOBUF.toMediaType()))
            .build()
        val body = webPlayer(request, PROTOBUF, token) ?: return null
        // An answer with none of them is one Koda can't read, not a batch of removed songs.
        return withContext(Dispatchers.Default) {
            runCatching { SpotifyWebList.details(body) }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
    }

    private suspend fun webPlayer(request: Request, accept: String, token: String): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                val signed = request.newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", accept)
                    .header("Authorization", "Bearer $token")
                    .build()
                client.newCall(signed).execute().use { response ->
                    if (response.code != 200) null else response.body?.bytes()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

    private companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0 Safari/537.36"
        const val PROTOBUF = "application/x-protobuf"
        /** A short link's landing page names its target early; no need to read it all. */
        const val SHORT_LINK_PAGE_BYTES = 200_000L
    }
}
