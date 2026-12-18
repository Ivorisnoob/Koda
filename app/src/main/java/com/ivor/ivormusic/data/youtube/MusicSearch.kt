package com.ivor.ivormusic.data.youtube

import com.ivor.ivormusic.data.ArtistItem
import com.ivor.ivormusic.data.MusicMetadata
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.SearchSuggestions
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.YouTubeRateLimit
import com.ivor.ivormusic.data.UNKNOWN_ARTIST
import com.ivor.ivormusic.data.UNKNOWN_TITLE
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.items
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * Search on YouTube Music: songs, albums, artists and playlists.
 *
 * Every search asks WEB_REMIX first, because its rows carry the album and
 * artist links that NewPipe's `StreamInfoItem` throws away; NewPipe sits behind
 * it only as [searchFallbackAllowed] permits. Each query keeps its own cursor
 * so "load more" walks forward instead of repeating page two, and a cursor
 * never crosses from one source to the other.
 */
internal class MusicSearch(
    private val musicApi: MusicApi,
    private val newPipeGateway: NewPipeGateway,
) {
    // Cache extractors for pagination. Synchronized, as is the page map
    // below: the Spotify import searches a few names at once.
    private val searchExtractorCache = Collections.synchronizedMap(mutableMapOf<String, SearchExtractor>())

    // The next continuation Page per query. Advanced by every searchNext call
    // so repeated "Load More" presses walk pages 2, 3, 4... instead of
    // refetching page 2 forever. A null value means the query is exhausted.
    private val searchNextPageCache = Collections.synchronizedMap(mutableMapOf<String, Page?>())

    // A present null is an exhausted InnerTube search, not a NewPipe search.
    private val musicSearchContinuations = Collections.synchronizedMap(
        object : LinkedHashMap<String, String?>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String?>): Boolean = size > 32
        }
    )

    /** Forget every cursor: they belong to the profile that searched. */
    fun clearCaches() {
        searchExtractorCache.clear()
        searchNextPageCache.clear()
        musicSearchContinuations.clear()
    }

    /**
     * Search for songs on YouTube Music.
     * @param query The search query
     * @param filter The content filter (FILTER_SONGS, FILTER_ALBUMS, etc.)
     * @return List of songs matching the query
     */
    suspend fun search(query: String, filter: String = FILTER_SONGS): List<Song> = withContext(Dispatchers.IO) {
        // Read album links directly: StreamInfoItem loses that relationship.
        if (filter == FILTER_SONGS) {
            musicSearchContinuations.remove(query)
            val response = musicApi.postMusicMetadata("search", JSONObject()
                .put("query", query).put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"))
            if (response != null) {
                val songs = parseSongsFromInternalJson(response.toString())
                if (songs.isNotEmpty()) {
                    musicSearchContinuations[query] = MusicMetadata.continuation(response)
                    searchExtractorCache.remove(query)
                    searchNextPageCache.remove(query)
                    return@withContext songs
                }
            }
            if (!searchFallbackAllowed(response?.let(::isEmptyMusicSearch) == true)) {
                return@withContext emptyList()
            }
        }
        try {
            // YouTube Music search often uses the search extractor with specific filters
            val searchExtractor = newPipeGateway.regionalSearchExtractor(query, listOf(filter), "")
            searchExtractor.fetchPage()
            
            // Cache for pagination
            searchExtractorCache[query] = searchExtractor
            searchNextPageCache[query] =
                if (searchExtractor.initialPage.hasNextPage()) searchExtractor.initialPage.nextPage else null

            searchExtractor.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { item: StreamInfoItem ->
                try {
                    Song.fromYouTube(
                        videoId = extractVideoId(item.url),
                        title = item.name ?: UNKNOWN_TITLE,
                        artist = item.uploaderName ?: UNKNOWN_ARTIST,
                        album = "",
                        duration = item.duration * 1000L,
                        thumbnailUrl = item.thumbnails?.firstOrNull()?.url
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * What YouTube Music suggests for a partly typed [query]: queries to
     * finish it with and a few rows to open straight away. Typing is not a
     * search anyone has asked for yet, so a 429 hold keeps it on the device,
     * and any failure answers empty rather than throwing at the search box.
     */
    suspend fun suggestions(query: String): SearchSuggestions = withContext(Dispatchers.IO) {
        if (query.isBlank() || YouTubeRateLimit.isHeld()) return@withContext SearchSuggestions()
        musicApi.postMusicMetadata("music/get_search_suggestions", JSONObject().put("input", query))
            ?.let(::parseMusicSearchSuggestions)
            ?: SearchSuggestions()
    }

    /**
     * Fetch next page of results for a previous query.
     */
    suspend fun searchNext(query: String): List<Song> = withContext(Dispatchers.IO) {
        if (musicSearchContinuations.containsKey(query)) {
            val token = musicSearchContinuations[query] ?: return@withContext emptyList()
            val root = musicApi.postMusicMetadata("search", JSONObject().put("continuation", token))
                ?: return@withContext emptyList()
            val songs = parseSongsFromInternalJson(root.toString())
            musicSearchContinuations[query] = MusicMetadata.continuation(root)?.takeUnless { it == token }
            return@withContext songs
        }
        try {
            val extractor = searchExtractorCache[query] ?: return@withContext emptyList()

            // Continuation cursor from the previous page; null = exhausted
            val pageInfo = searchNextPageCache[query] ?: return@withContext emptyList()

            val nextPage = extractor.getPage(pageInfo)
            searchNextPageCache[query] = if (nextPage.hasNextPage()) nextPage.nextPage else null

            nextPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { item: StreamInfoItem ->
                try {
                    Song.fromYouTube(
                        videoId = extractVideoId(item.url),
                        title = item.name ?: UNKNOWN_TITLE,
                        artist = item.uploaderName ?: UNKNOWN_ARTIST,
                        album = "",
                        duration = item.duration * 1000L,
                        thumbnailUrl = item.thumbnails?.firstOrNull()?.url
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Search for albums on YouTube Music.
     */
    suspend fun searchAlbums(query: String): List<PlaylistDisplayItem> = withContext(Dispatchers.IO) {
        var noResults = false
        musicApi.postMusicMetadata("search", JSONObject().put("query", query)
            .put("params", "EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D"))?.let { root ->
            val releases = MusicMetadata.releaseRows(root)
            if (releases.isNotEmpty()) return@withContext releases
            noResults = isEmptyMusicSearch(root)
        }
        if (!searchFallbackAllowed(noResults)) return@withContext emptyList()
        try {
            val searchExtractor = newPipeGateway.regionalSearchExtractor(query, listOf(FILTER_ALBUMS), "")
            searchExtractor.fetchPage()
            
            searchExtractor.initialPage.items.filterIsInstance<PlaylistInfoItem>().mapNotNull { item ->
                PlaylistDisplayItem(
                    name = item.name.orEmpty(),
                    url = item.url, // Album URL usually works like a playlist
                    uploaderName = item.uploaderName.orEmpty(),
                    itemCount = item.streamCount.toInt(),
                    thumbnailUrl = item.thumbnails?.firstOrNull()?.url
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Search for artists on YouTube Music.
     */
    suspend fun searchArtists(query: String): List<ArtistItem> = withContext(Dispatchers.IO) {
        var noResults = false
        musicApi.postMusicMetadata("search", JSONObject().put("query", query)
            .put("params", PARAMS_ARTISTS))?.let { root ->
            val artists = MusicMetadata.artistRows(root)
            if (artists.isNotEmpty()) return@withContext artists
            noResults = isEmptyMusicSearch(root)
        }
        if (!searchFallbackAllowed(noResults)) return@withContext emptyList()
        try {
            val searchExtractor = newPipeGateway.regionalSearchExtractor(query, listOf(FILTER_ARTISTS), "")
            searchExtractor.fetchPage()
            
            searchExtractor.initialPage.items.filterIsInstance<ChannelInfoItem>().mapNotNull { item ->
                ArtistItem(
                    id = item.url.substringAfterLast("/"), // Extract Browse ID from URL
                    name = item.name.orEmpty(),
                    thumbnailUrl = item.thumbnails?.firstOrNull()?.url,
                    subscriberCount = item.subscriberCount?.let { VideoItem.formatViewCount(it) }, // Reusing helper
                    description = item.description,
                    isVerified = item.isVerified
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Search for playlists on YouTube Music.
     */
    suspend fun searchPlaylists(query: String): List<PlaylistDisplayItem> = withContext(Dispatchers.IO) {
        var noResults = false
        musicApi.postMusicMetadata("search", JSONObject().put("query", query)
            .put("params", PARAMS_PLAYLISTS))?.let { root ->
            val playlists = MusicMetadata.playlistRows(root)
            if (playlists.isNotEmpty()) return@withContext playlists
            noResults = isEmptyMusicSearch(root)
        }
        if (!searchFallbackAllowed(noResults)) return@withContext emptyList()
        try {
            val searchExtractor = newPipeGateway.regionalSearchExtractor(query, listOf(FILTER_PLAYLISTS), "")
            searchExtractor.fetchPage()
            
            searchExtractor.initialPage.items.filterIsInstance<PlaylistInfoItem>().mapNotNull { item ->
                PlaylistDisplayItem(
                    name = item.name.orEmpty(),
                    url = item.url,
                    uploaderName = item.uploaderName.orEmpty(),
                    itemCount = item.streamCount.toInt(),
                    thumbnailUrl = item.thumbnails?.firstOrNull()?.url
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
}

// The `params` NewPipe's own filters send. Verified November 2026.
private const val PARAMS_ARTISTS = "Eg-KAQwIABAAGAAgASgAMABqChAEEAMQCRAFEAo%3D"
private const val PARAMS_PLAYLISTS = "Eg-KAQwIABAAGAAgACgBMABqChAEEAMQCRAFEAo%3D"

// NewPipe's content filters for a YouTube Music search.
internal const val FILTER_SONGS = "music_songs"
internal const val FILTER_ALBUMS = "music_albums"
internal const val FILTER_PLAYLISTS = "music_playlists"
internal const val FILTER_ARTISTS = "music_artists"
