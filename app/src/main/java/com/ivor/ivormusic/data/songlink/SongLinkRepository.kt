package com.ivor.ivormusic.data.songlink

import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.AppleWebToken
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.TimeUnit
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/** Where one service stands for the song being shared. */
sealed interface ServiceLink {
    data object Loading : ServiceLink

    /**
     * [detail] is what to show under the service (the album found there).
     * [isSearch] marks a link to the service's search rather than the song,
     * used only when no exact page was found and the service still has one.
     */
    data class Found(val url: String, val detail: String? = null, val isSearch: Boolean = false) : ServiceLink

    data object Missing : ServiceLink
}

data class SongLinks(val links: Map<MusicService, ServiceLink>) {
    val isDone: Boolean get() = links.values.none { it is ServiceLink.Loading }
}

/**
 * Finds the song being shared on other services, entirely from the device:
 * Apple's iTunes Search and Deezer's search are asked directly (and JioSaavn's
 * where people use it), and the song's recording code (ISRC) is looked up on
 * MusicBrainz for the Spotify, Tidal and Amazon Music pages it knows. The code
 * comes from Deezer's match, else from Apple's catalogue for Apple's match:
 * Deezer is not available everywhere (India among others), and there its search
 * finds nothing, which once left Spotify, Tidal and Amazon with no code to go
 * on. If Spotify still wasn't found, MusicBrainz is also searched by title and
 * artist. Nothing goes through a server of Koda's, and nothing is sent until the
 * user asks to share.
 *
 * Spotify has no search open to apps without a key, so it comes from
 * MusicBrainz, else Spotify's own search for the ISRC or title and artist,
 * labelled as a search.
 *
 * Every service answers on its own: one failing or timing out marks only its
 * row as not found. Only a search every service answered is remembered, so a
 * lookup lost to a slow network is asked again the next time the sheet opens.
 *
 * [appleToken] reads Apple's catalogue; without it the code comes from Deezer alone.
 */
class SongLinkRepository internal constructor(private val appleToken: AppleWebToken?) {

    constructor() : this(null)

    /** [country] is the user's two-letter country, which decides whether JioSaavn is searched. */
    fun links(song: Song, country: String = ""): Flow<SongLinks> = channelFlow {
        synchronized(cache) { cache[song.id] }?.let {
            send(it)
            return@channelFlow
        }

        val artists = if (isUnknownArtist(song.artist)) {
            emptyList()
        } else {
            song.artistCredits.map { it.name }.filter { it.isNotBlank() }.ifEmpty { splitArtists(song.artist) }
        }
        val query = SongQuery(song.title, artists, song.duration, song.isUpload)
        val title = SongLinkQueries.searchTitle(song.title, artists)
        val artist = artists.firstOrNull()
        val versions = SongLinkQueries.versionWords(song.title)
        // Where the user is, before what the phone's language says: many phones in
        // India are set to English (US), and the US store lacks songs India's has.
        val store = country.uppercase(Locale.ROOT).takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } }
            ?: SongLinkQueries.itunesCountry(Locale.getDefault())
        val searchesJioSaavn = SongLinkQueries.usesJioSaavn(country)
        // Cleared by any request that got no answer, so its "not found" isn't kept.
        val complete = AtomicBoolean(true)
        val answered: (Boolean) -> Unit = { if (!it) complete.set(false) }

        val state = LinkedHashMap<MusicService, ServiceLink>()
        if (song.source == SongSource.YOUTUBE && song.id.isNotBlank()) {
            state[MusicService.YOUTUBE_MUSIC] = ServiceLink.Found(SongLinkQueries.youtubeMusic(song.id))
            state[MusicService.YOUTUBE] = ServiceLink.Found(SongLinkQueries.youtube(song.id))
        }
        state[MusicService.SPOTIFY] = ServiceLink.Loading
        state[MusicService.APPLE_MUSIC] = ServiceLink.Loading
        state[MusicService.DEEZER] = ServiceLink.Loading
        if (searchesJioSaavn) state[MusicService.JIOSAAVN] = ServiceLink.Loading
        val lock = Mutex()
        suspend fun update(change: (MutableMap<MusicService, ServiceLink>) -> Unit) = lock.withLock {
            change(state)
            send(SongLinks(state.toMap()))
        }
        send(SongLinks(state.toMap()))

        coroutineScope {
            val appleSearch = async {
                val apple = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { searchApple(query, title, artist, versions, store) }
                answered(apple != null)
                val match = apple?.value
                update {
                    if (match != null) {
                        it[MusicService.APPLE_MUSIC] = ServiceLink.Found(match.url, match.album)
                    } else if (it[MusicService.APPLE_MUSIC] is ServiceLink.Loading) {
                        it[MusicService.APPLE_MUSIC] = ServiceLink.Missing
                    }
                }
                match
            }
            if (searchesJioSaavn) launch {
                val jio = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { searchJioSaavn(query, title, artist, versions) }
                answered(jio != null)
                update {
                    it[MusicService.JIOSAAVN] = jio?.value?.let { j -> ServiceLink.Found(j.url, j.album) } ?: ServiceLink.Missing
                }
            }
            launch {
                val search = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { searchDeezer(query, title, artist, versions) }
                answered(search != null)
                val deezer = search?.value
                update {
                    it[MusicService.DEEZER] = deezer?.let { d -> ServiceLink.Found(d.url, d.album) } ?: ServiceLink.Missing
                }
                val isrc = deezer?.isrc
                    ?: deezer?.url?.let(SongLinkQueries::deezerTrack)?.let { url ->
                        val reply = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { get(url, USER_AGENT) }
                        answered(reply?.answered == true)
                        reply?.body?.let(SongLinkParsers::deezerISRC)
                    }
                    ?: appleSearch.await()?.let { apple -> appleISRC(apple.url, store, answered) }
                val album = deezer?.album ?: appleSearch.await()?.album
                val brainz = MusicBrainzLookup { url -> getMusicBrainz(url, answered) }.links(query, isrc)
                update {
                    val spotify = spotifyServiceLink(brainz[MusicService.SPOTIFY], isrc, title, artist, album)
                    it[MusicService.SPOTIFY] = spotify
                    if (it[MusicService.APPLE_MUSIC] !is ServiceLink.Found) {
                        brainz[MusicService.APPLE_MUSIC]?.let { url ->
                            it[MusicService.APPLE_MUSIC] = ServiceLink.Found(url, album)
                        }
                    }
                    brainz[MusicService.TIDAL]?.let { url -> it[MusicService.TIDAL] = ServiceLink.Found(url) }
                    brainz[MusicService.AMAZON_MUSIC]?.let { url ->
                        it[MusicService.AMAZON_MUSIC] = ServiceLink.Found(url)
                    }
                }
            }
        }

        val done = SongLinks(state.toMap())
        if (done.isDone && complete.get()) synchronized(cache) { cache[song.id] = done }
    }.flowOn(Dispatchers.Default) // Parsing and matching stay off the sheet's frame.

    /** One service's search: [value] is its match, or null when it answered with none. */
    private class Searched(val value: MatchCandidate?)

    /** Null when iTunes never answered. */
    private suspend fun searchApple(
        query: SongQuery,
        title: String,
        artist: String?,
        versions: String,
        store: String,
    ): Searched? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", SongLinkQueries.plainQuery(title, artist, versions))
            .addQueryParameter("media", "music")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "25")
            .addQueryParameter("country", store)
            .build()
        val reply = get(url.toString(), USER_AGENT)?.takeIf { it.answered } ?: return null
        return Searched(reply.body?.let { SongMatcher.best(query, SongLinkParsers.itunes(it)) })
    }

    /** Deezer's field search first, which is precise; its plain search when that finds nothing confident. */
    private suspend fun searchDeezer(query: SongQuery, title: String, artist: String?, versions: String): Searched? {
        for (q in listOf(
            SongLinkQueries.deezerStrictQuery(title, artist),
            SongLinkQueries.plainQuery(title, artist, versions),
        )) {
            val url = "https://api.deezer.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("limit", "25")
                .build()
            val reply = get(url.toString(), USER_AGENT)?.takeIf { it.answered } ?: return null
            reply.body?.let { SongMatcher.best(query, SongLinkParsers.deezer(it)) }?.let { return Searched(it) }
        }
        return Searched(null)
    }

    private suspend fun searchJioSaavn(query: SongQuery, title: String, artist: String?, versions: String): Searched? {
        val reply = get(SongLinkQueries.jioSaavnSearch(title, artist, versions), USER_AGENT)?.takeIf { it.answered }
            ?: return null
        return Searched(reply.body?.let { SongMatcher.best(query, SongLinkParsers.jioSaavn(it)) })
    }

    /**
     * The recording code Apple's catalogue lists for the Apple Music song at
     * [url], read with the web player's public token. One refused token is
     * replaced and tried once more.
     */
    private suspend fun appleISRC(url: String, store: String, answered: (Boolean) -> Unit): String? {
        val tokens = appleToken ?: return null
        val id = SongLinkQueries.appleTrackId(url) ?: return null
        val song = SongLinkQueries.appleCatalogSong(store, id) ?: return null
        var reply: AppleWebToken.Reply? = null
        withTimeoutOrNull(APPLE_CATALOG_TIMEOUT_MS) {
            try {
                for (attempt in 0..1) {
                    val bearer = tokens.get() ?: break
                    val request = Request.Builder().url(song)
                        .header("Authorization", "Bearer $bearer")
                        .header("Origin", AppleWebToken.HOME)
                        .header("Referer", "${AppleWebToken.HOME}/")
                        .build()
                    val answer = AppleWebToken.read(request, 512_000)
                    if (answer.code == 401 || answer.code == 403) {
                        tokens.forget(bearer)
                        continue
                    }
                    reply = answer
                    break
                }
            } catch (e: IOException) {
                KLog.w(TAG, "Apple catalogue unavailable for a recording code", e)
            }
        }
        val answer = reply
        if (answer == null || !isAnswer(answer.code)) {
            answered(false)
            return null
        }
        return if (answer.code in 200..299) SongLinkParsers.appleCatalogISRC(answer.text, id) else null
    }

    /**
     * MusicBrainz's body for [url]. "Not found" (a 4xx) reads as an empty answer,
     * since it is one; no answer at all, or MusicBrainz too busy to give one,
     * marks the search as unfinished.
     */
    private suspend fun getMusicBrainz(url: String, answered: (Boolean) -> Unit): String? {
        val answer = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { MusicBrainzGate.answer(url) }
        return when {
            answer == null || !isAnswer(answer.code) -> { answered(false); null }
            answer.code in 200..299 -> answer.body
            else -> "{}"
        }
    }

    /** [body] only for a success; [answered] unless the service was down or asked Koda to slow down. */
    private class Reply(val code: Int, val body: String?) {
        val answered: Boolean get() = isAnswer(code)
    }

    /** Null when the service never answered: no connection, a timeout. */
    private suspend fun get(url: String, agent: String): Reply? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", agent)
                .build()
            client.newCall(request).execute().use { response ->
                Reply(response.code, if (response.isSuccessful) response.body?.string() else null)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "SongLinks"
        private const val SERVICE_TIMEOUT_MS = 8_000L
        /** A first share may scrape the token too, which takes two reads of Apple's web player. */
        private const val APPLE_CATALOG_TIMEOUT_MS = 25_000L
        private const val USER_AGENT = "Koda Android (https://github.com/Ivorisnoob/Koda)"
        private val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .buildThroughProxy()
        private val cache = object : LinkedHashMap<String, SongLinks>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongLinks>) = size > 50
        }
    }
}

/**
 * Whether an HTTP status is the service's answer about the song: a success, or a
 * refusal that will be the same next time (a 404, a 400). A 5xx or a 429 is the
 * service being down or busy, worth asking again rather than remembering.
 */
internal fun isAnswer(code: Int): Boolean = code in 200..299 || (code in 400..499 && code != 429)

internal fun spotifyServiceLink(direct: String?, isrc: String?, title: String, artist: String?, album: String?): ServiceLink.Found =
    if (direct != null) {
        ServiceLink.Found(direct, album)
    } else {
        val search = isrc?.let(SongLinkQueries::spotifyIsrcSearch) ?: SongLinkQueries.spotifySearch(title, artist)
        ServiceLink.Found(search, isSearch = true)
    }
