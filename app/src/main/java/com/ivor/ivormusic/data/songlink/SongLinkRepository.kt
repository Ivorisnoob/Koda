package com.ivor.ivormusic.data.songlink

import com.ivor.ivormusic.BuildConfig
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.isUnknownArtist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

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
 * Apple's iTunes Search and Deezer's search are asked directly, and the
 * recording code (ISRC) Deezer reports is looked up on MusicBrainz for the
 * Spotify, Tidal and Amazon Music pages it knows. If Spotify wasn't found,
 * MusicBrainz is also searched by title and artist. Nothing goes through a
 * server of Koda's, and nothing is sent until the user asks to share.
 *
 * Spotify has no search open to apps without a key, so it comes from
 * MusicBrainz, else Spotify's own search for the ISRC or title and artist,
 * labelled as a search. TIDAL and Amazon Music have no open search either,
 * and MusicBrainz rarely knows their track pages, so where it doesn't they
 * get a search for the title and artist on the service, labelled the same way.
 *
 * Every service answers on its own: one failing or timing out marks only its
 * row as not found.
 */
class SongLinkRepository {

    fun links(song: Song): Flow<SongLinks> = channelFlow {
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

        val state = LinkedHashMap<MusicService, ServiceLink>()
        if (song.source == SongSource.YOUTUBE && song.id.isNotBlank()) {
            state[MusicService.YOUTUBE_MUSIC] = ServiceLink.Found(SongLinkQueries.youtubeMusic(song.id))
            state[MusicService.YOUTUBE] = ServiceLink.Found(SongLinkQueries.youtube(song.id))
        }
        state[MusicService.SPOTIFY] = ServiceLink.Loading
        state[MusicService.APPLE_MUSIC] = ServiceLink.Loading
        state[MusicService.DEEZER] = ServiceLink.Loading
        state[MusicService.TIDAL] = ServiceLink.Loading
        state[MusicService.AMAZON_MUSIC] = ServiceLink.Loading
        val lock = Mutex()
        suspend fun update(change: (MutableMap<MusicService, ServiceLink>) -> Unit) = lock.withLock {
            change(state)
            send(SongLinks(state.toMap()))
        }
        send(SongLinks(state.toMap()))

        coroutineScope {
            launch {
                val apple = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { searchApple(query, title, artist, versions) }
                update {
                    if (apple != null) {
                        it[MusicService.APPLE_MUSIC] = ServiceLink.Found(apple.url, apple.album)
                    } else if (it[MusicService.APPLE_MUSIC] is ServiceLink.Loading) {
                        it[MusicService.APPLE_MUSIC] = ServiceLink.Missing
                    }
                }
            }
            launch {
                val deezer = withTimeoutOrNull(SERVICE_TIMEOUT_MS) { searchDeezer(query, title, artist, versions) }
                update {
                    it[MusicService.DEEZER] = deezer?.let { d -> ServiceLink.Found(d.url, d.album) } ?: ServiceLink.Missing
                }
                val isrc = deezer?.isrc ?: deezer?.url?.let(SongLinkQueries::deezerTrack)?.let { url ->
                    withTimeoutOrNull(SERVICE_TIMEOUT_MS) { get(url, USER_AGENT)?.let(SongLinkParsers::deezerISRC) }
                }
                val brainz = MusicBrainzLookup(::getMusicBrainz).links(query, isrc)
                update {
                    val spotify = spotifyServiceLink(brainz[MusicService.SPOTIFY], isrc, title, artist, deezer?.album)
                    it[MusicService.SPOTIFY] = spotify
                    if (it[MusicService.APPLE_MUSIC] !is ServiceLink.Found) {
                        brainz[MusicService.APPLE_MUSIC]?.let { url ->
                            it[MusicService.APPLE_MUSIC] = ServiceLink.Found(url, deezer?.album)
                        }
                    }
                    it[MusicService.TIDAL] = exactOrSearch(
                        brainz[MusicService.TIDAL],
                        SongLinkQueries.tidalSearch(title, artist),
                    )
                    it[MusicService.AMAZON_MUSIC] = exactOrSearch(
                        brainz[MusicService.AMAZON_MUSIC],
                        SongLinkQueries.amazonMusicSearch(title, artist, Locale.getDefault()),
                    )
                }
            }
        }

        val done = SongLinks(state.toMap())
        if (done.isDone) synchronized(cache) { cache[song.id] = done }
    }

    private suspend fun searchApple(query: SongQuery, title: String, artist: String?, versions: String): MatchCandidate? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", SongLinkQueries.plainQuery(title, artist, versions))
            .addQueryParameter("media", "music")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "25")
            .addQueryParameter("country", SongLinkQueries.itunesCountry(Locale.getDefault()))
            .build()
        val body = get(url.toString(), USER_AGENT) ?: return null
        return SongMatcher.best(query, SongLinkParsers.itunes(body))
    }

    /** Deezer's field search first, which is precise; its plain search when that finds nothing confident. */
    private suspend fun searchDeezer(query: SongQuery, title: String, artist: String?, versions: String): MatchCandidate? {
        for (q in listOf(
            SongLinkQueries.deezerStrictQuery(title, artist),
            SongLinkQueries.plainQuery(title, artist, versions),
        )) {
            val url = "https://api.deezer.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("limit", "25")
                .build()
            val body = get(url.toString(), USER_AGENT) ?: continue
            SongMatcher.best(query, SongLinkParsers.deezer(body))?.let { return it }
        }
        return null
    }

    private suspend fun getMusicBrainz(url: String): String? = withTimeoutOrNull(SERVICE_TIMEOUT_MS) {
        // MusicBrainz asks apps not to start requests more than once a second.
        musicBrainzGate.withLock {
            val waitMs = TimeUnit.NANOSECONDS.toMillis(nextMusicBrainzRequest - System.nanoTime())
            if (waitMs >= 0) delay(waitMs + 1)
            nextMusicBrainzRequest = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1_100)
        }
        get(url, MUSICBRAINZ_AGENT)
    }

    private suspend fun get(url: String, agent: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", agent)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val SERVICE_TIMEOUT_MS = 8_000L
        private const val USER_AGENT = "Koda Android (https://github.com/Ivorisnoob/Koda)"
        // MusicBrainz asks every app to name itself, its version and a contact.
        private val MUSICBRAINZ_AGENT = "Koda/${BuildConfig.VERSION_NAME} ( https://github.com/Ivorisnoob/Koda )"
        private val musicBrainzGate = Mutex()
        private var nextMusicBrainzRequest = System.nanoTime()
        private val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .build()
        private val cache = object : LinkedHashMap<String, SongLinks>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongLinks>) = size > 50
        }
    }
}

/** The service's own track page when one was found, else a search for the song there, said to be one. */
internal fun exactOrSearch(direct: String?, search: String): ServiceLink.Found =
    if (direct != null) ServiceLink.Found(direct) else ServiceLink.Found(search, isSearch = true)

internal fun spotifyServiceLink(direct: String?, isrc: String?, title: String, artist: String?, album: String?): ServiceLink.Found =
    if (direct != null) {
        ServiceLink.Found(direct, album)
    } else {
        val search = isrc?.let(SongLinkQueries::spotifyIsrcSearch) ?: SongLinkQueries.spotifySearch(title, artist)
        ServiceLink.Found(search, isSearch = true)
    }
