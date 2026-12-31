package com.ivor.ivormusic.data.youtube

import com.ivor.ivormusic.data.MusicMetadata
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.SessionManager
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.UNKNOWN_ALBUM
import com.ivor.ivormusic.data.UNKNOWN_ARTIST
import com.ivor.ivormusic.data.UNKNOWN_TITLE
import com.ivor.ivormusic.data.items
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Songs a generated mix (`RD...`) is read to; its continuation chain need not end. */
private const val MIX_SONG_CEILING = 500

/** Continuation pages any playlist walk follows before it stops. */
private const val MAX_PLAYLIST_PAGES = 80

/**
 * The account's liked songs. [named] are the ones its Liked Music playlist
 * listed, all of them when [complete]. The rest of [songs] came from the
 * Library's Songs shelf, which also holds songs that were saved but never
 * liked, so they may be shown in the list but must not fill a heart.
 */
class LikedMusic(val songs: List<Song>, val named: Set<String> = emptySet(), val complete: Boolean = false)

/** The account's playlists, and whether that is all of them or what arrived before a request failed. */
class AccountPlaylists(val playlists: List<PlaylistDisplayItem> = emptyList(), val complete: Boolean = false)

/**
 * The songs of a YouTube Music playlist or album, and the account's own
 * library of playlists and likes.
 *
 * One walker, [getBrowsePlaylistSongs], reads a playlist through WEB_REMIX
 * browse and its continuation chain for both session states. A page that
 * fails marks the load incomplete rather than ending it, so the NewPipe
 * fallback can still run; an HTTP error is never a playlist's end.
 */
internal class MusicPlaylists(
    private val musicApi: MusicApi,
    private val sessionManager: SessionManager,
) {
    suspend fun getPlaylist(playlistId: String): List<Song> = withContext(Dispatchers.IO) {
        // For "Your Likes" playlist, use getLikedMusic which handles pagination
        if (playlistId == "LM" || playlistId == "VLLM") {
            return@withContext getLikedMusic()
        }

        // Album browse ids aren't playlists; they only resolve via /browse
        if (playlistId.startsWith("MPRE")) {
            return@withContext getAlbumSongs(playlistId)
        }

        // A podcast show is `MPSP` and the id of the playlist with its episodes.
        // Everything else goes in as it is.
        getPlaylistInternal(playlistId.removePrefix("MPSP"))
    }

    /**
     * Fetch an album's tracks by its browse id (MPREb…).
     * Album pages aren't playlists, so they must go through /browse.
     */
    suspend fun getAlbumSongs(browseId: String): List<Song> = withContext(Dispatchers.IO) {
        try {
            val body = musicApi.browseMusic(browseId) ?: return@withContext emptyList()
            val root = JSONObject(body)
            val songs = MusicMetadata.albumSongs(root, browseId)
            // Signed out, the page lists each track's video where it has one.
            // The album's audio playlist has the songs; one more request, and
            // only for an album that needs it.
            if (songs.isEmpty() || !MusicMetadata.albumHasVideoVersions(root)) return@withContext songs
            val audioPlaylist = MusicMetadata.albumAudioPlaylistId(root) ?: return@withContext songs
            val audio = getBrowsePlaylistSongs(audioPlaylist)
            if (audio.songs.isEmpty()) songs else MusicMetadata.withSongVersions(songs, audio.songs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(YOUTUBE_TAG, "Error fetching album $browseId", e)
            emptyList()
        }
    }

    /**
     * The account's liked songs: the Liked Music playlist (`VLLM`), read
     * through the same walker as every other playlist.
     *
     * [verified November 2026, signed in] `VLLM` is what YouTube Music calls
     * Liked songs: its header read "1,286 songs" and the walk returned 1,048
     * rows over 11 pages of 100 (993 distinct; the rest are unavailable rows
     * the page does not draw). This used to walk `FEmusic_liked_videos`
     * instead, the Library's Songs shelf: a smaller, music-only subset (459
     * on the same account) in pages of 25 then about 45, which a failed
     * continuation cut short with nothing logged - the 71 of 292 in #370 is
     * its first two pages. That shelf stays as the fallback for an account
     * whose playlist walk fails, and the longer of the two wins.
     */
    suspend fun getLikedMusic(): List<Song> = loadLikedMusic().songs

    /** [getLikedMusic], with which of its songs YouTube's Liked Music itself named. */
    suspend fun loadLikedMusic(): LikedMusic = withContext(Dispatchers.IO) {
        if (!sessionManager.isLoggedIn()) {
            return@withContext LikedMusic(getPlaylistInternal("LM"))
        }

        val playlist = getBrowsePlaylistSongs("LM")
        val likedPlaylist = playlist.songs.distinctBy { it.id }
        val named = likedPlaylist.mapTo(HashSet()) { it.id }
        if (playlist.complete && likedPlaylist.isNotEmpty()) {
            return@withContext LikedMusic(likedPlaylist, named, complete = true)
        }
        KLog.w(
            YOUTUBE_TAG,
            "Liked Music walk incomplete at ${likedPlaylist.size} songs; trying the Library songs shelf"
        )
        val shelf = getLibrarySongsShelf()
        if (likedPlaylist.size >= shelf.size && likedPlaylist.isNotEmpty()) {
            return@withContext LikedMusic(likedPlaylist, named)
        }
        if (shelf.isNotEmpty()) return@withContext LikedMusic(shelf, named)

        // Fallback to NewPipe method
        LikedMusic(getPlaylistInternal("LM"), named)
    }

    /**
     * Like a song on [profileId]'s account, or take the like back. Asked of
     * YouTube Music, whose Liked Music is the list Koda reads. Null when that
     * profile is not the one music belongs to or has no login.
     */
    suspend fun rateSong(profileId: String, videoId: String, liked: Boolean): Boolean? = withContext(Dispatchers.IO) {
        val session = sessionManager.captureMusicSession()?.takeIf { it.profileId == profileId }
            ?: return@withContext null
        val body = JSONObject()
            .put("context", musicApi.musicContext())
            .put("target", JSONObject().put("videoId", videoId))
        musicApi.postMusicApi(if (liked) "like/like" else "like/removelike", body, session) != null
    }

    /** The Library's Songs shelf, `FEmusic_liked_videos`, every page of it. */
    private suspend fun getLibrarySongsShelf(): List<Song> {
        try {
            val allSongs = mutableListOf<Song>()
            var continuationToken: String? = null
            var pageCount = 0
            val maxPages = 500 // Increased limit to fetch all liked songs
            
            do {
                val json = if (continuationToken == null) {
                    musicApi.fetchInternalApi("FEmusic_liked_videos")
                } else {
                    musicApi.fetchContinuation(continuationToken)
                }
                
                if (json.isEmpty()) {
                    KLog.w(YOUTUBE_TAG, "Library songs shelf stopped at page ${pageCount + 1}, ${allSongs.size} songs")
                    break
                }

                val songs = parseSongsFromInternalJson(json)
                allSongs.addAll(songs)
                
                // Extract continuation token for next page
                continuationToken = extractContinuationToken(json)
                pageCount++
                
                KLog.d(YOUTUBE_TAG, "Liked songs page $pageCount: ${songs.size} songs, total: ${allSongs.size}")
                
            } while (continuationToken != null && pageCount < maxPages)
            
            return allSongs.distinctBy { it.id }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(YOUTUBE_TAG, "Error fetching the Library songs shelf", e)
        }
        return emptyList()
    }

    /**
     * Get the user's playlists.
     * Uses Internal YTM API with Cookies.
     */
    suspend fun getUserPlaylists(): List<PlaylistDisplayItem> = loadUserPlaylists().playlists

    /**
     * [getUserPlaylists], saying whether every page answered. "Your Likes" is
     * added here and not by YouTube, so a list whose request failed still holds
     * one playlist: its size says nothing about whether it was read.
     */
    suspend fun loadUserPlaylists(): AccountPlaylists = withContext(Dispatchers.IO) {
        if (!sessionManager.isLoggedIn()) return@withContext AccountPlaylists()

        try {
            val playlists = mutableListOf<PlaylistDisplayItem>()

            // Likes has a real account browse id; mixes must come from the API.
            playlists.add(PlaylistDisplayItem(
                name = "Your Likes",
                url = "https://music.youtube.com/playlist?list=LM",
                uploaderName = "You"
            ))

            // Fetch Library (Liked Playlists), following grid continuations so
            // large libraries come back in full rather than just the first page.
            // Note: FEmusic_liked_playlists gets playlists you've saved/liked
            var json = musicApi.fetchInternalApi("FEmusic_liked_playlists")
            var pageCount = 0
            val maxPages = 20
            var complete = json.isNotEmpty()
            while (json.isNotEmpty() && pageCount < maxPages) {
                val parsed = parsePlaylistsFromInternalJson(json)
                playlists.addAll(parsed)
                pageCount++
                KLog.d(YOUTUBE_TAG, "Library playlists page $pageCount: ${parsed.size} items")
                if (parsed.isEmpty()) break
                val token = extractContinuationToken(json) ?: break
                json = musicApi.fetchContinuation(token)
                if (json.isEmpty()) complete = false
            }

            // Followed podcasts are on a library page of their own. An account
            // with none, or a page that fails, only leaves them out.
            val podcasts = runCatching {
                parsePlaylistsFromInternalJson(musicApi.fetchInternalApi("FEmusic_library_non_music_audio_list"))
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
            playlists.addAll(podcasts)

            // The library grid can include "Your Likes" (VLLM) which we already synthesized
            AccountPlaylists(playlists.distinctBy { it.id }, complete)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(YOUTUBE_TAG, "Error fetching user playlists", e)
            AccountPlaylists()
        }
    }

    /**
     * Internal playlist fetching without the LM redirect to avoid infinite recursion.
     */
    suspend fun getPlaylistInternal(playlistId: String): List<Song> = withContext(Dispatchers.IO) {

        // WEB_REMIX first for both session states: NewPipe drops album links
        // and cannot distinguish a playlist's title from a track's album.
        val accountResult = getBrowsePlaylistSongs(playlistId)
        if (accountResult.complete && accountResult.songs.isNotEmpty()) {
            return@withContext accountResult.songs
        }

        var newPipeComplete = true
        val newPipeSongs = try {
            val urlId = if (playlistId.startsWith("VL")) playlistId.removePrefix("VL") else playlistId
            val playlistUrl = "https://www.youtube.com/playlist?list=$urlId"

            val playlistExtractor = youtubeService.getPlaylistExtractor(playlistUrl)
            playlistExtractor.fetchPage()

            val allItems = mutableListOf<StreamInfoItem>()
            allItems.addAll(playlistExtractor.initialPage.items.filterIsInstance<StreamInfoItem>())

            var currentPage = playlistExtractor.initialPage
            while (currentPage.hasNextPage()) {
                try {
                    currentPage = playlistExtractor.getPage(currentPage.nextPage)
                    allItems.addAll(currentPage.items.filterIsInstance<StreamInfoItem>())
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    newPipeComplete = false
                    KLog.w(
                        YOUTUBE_TAG,
                        "NewPipe playlist continuation failed for $playlistId after ${allItems.size} items",
                        e
                    )
                    break
                }
            }

            allItems.mapNotNull { item ->
                Song.fromYouTube(
                    videoId = extractVideoId(item.url),
                    title = item.name ?: UNKNOWN_TITLE,
                    artist = item.uploaderName ?: UNKNOWN_ARTIST,
                    album = UNKNOWN_ALBUM,
                    duration = item.duration * 1000L,
                    thumbnailUrl = item.thumbnails?.firstOrNull()?.url
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            newPipeComplete = false
            emptyList()
        }

        if (newPipeComplete && newPipeSongs.isNotEmpty()) return@withContext newPipeSongs

        // Do not throw away useful rows if every complete path failed, but log
        // loudly that this is degraded rather than pretending the exact page
        // boundary is the playlist's real end.
        val partial = listOf(accountResult.songs, newPipeSongs)
            .maxByOrNull { it.size }
            .orEmpty()
        if (partial.isNotEmpty()) {
            KLog.w(
                YOUTUBE_TAG,
                "Returning incomplete playlist $playlistId (${partial.size} songs) after all full-load paths failed"
            )
        }
        partial
    }

    private data class PlaylistLoadResult(
        val songs: List<Song>,
        val complete: Boolean
    )

    /**
     * WEB_REMIX playlist browse, including every continuation.
     *
     * Account cookies are attached by [MusicApi.browseMusic] and [MusicApi.fetchContinuation]
     * when there is a session and omitted when there is not, so this one walker
     * serves both: a public playlist pages to its end anonymously, and an owned
     * or private one needs the session that those two helpers already apply.
     */
    private fun getBrowsePlaylistSongs(playlistId: String): PlaylistLoadResult {
        val browseId = if (playlistId.startsWith("VL") || playlistId.startsWith("FE")) {
            playlistId
        } else {
            "VL$playlistId"
        }
        val isMix = browseId.removePrefix("VL").startsWith("RD")
        val allSongs = mutableListOf<Song>()
        val seenTokens = mutableSetOf<String>()
        var json = musicApi.browseMusic(browseId)
            ?: return PlaylistLoadResult(emptyList(), complete = false)

        while (true) {
            if (json.isBlank()) return PlaylistLoadResult(allSongs, complete = false)
            val page = parseSongsFromInternalJson(json, preserveDuplicates = true)
            if (isMix) {
                // A mix is topped up as it is read and repeats songs to do it;
                // a repeat there is filler, not a second occurrence.
                val seen = allSongs.mapTo(HashSet()) { it.id }
                page.filterTo(allSongs) { seen.add(it.id) }
                // [verified October 2026] A mix's chain need not end: one
                // personal mix still offered a token after 110 pages and 2,600
                // songs, and the walk below would follow it for as long as the
                // screen waited. The ceiling still holds a Replay Mix whole
                // (412 songs, a chain that does end).
                if (allSongs.size >= MIX_SONG_CEILING) {
                    return PlaylistLoadResult(allSongs.take(MIX_SONG_CEILING), complete = true)
                }
            } else {
                allSongs += page
            }
            if (seenTokens.size >= MAX_PLAYLIST_PAGES) {
                // Past YouTube's 5,000-item playlist limit at 100 rows a page:
                // whatever this is, it is not ending.
                KLog.w(YOUTUBE_TAG, "Stopped playlist $playlistId at ${allSongs.size} songs, page limit")
                return PlaylistLoadResult(allSongs, complete = true)
            }
            val token = extractPlaylistContinuationToken(json)
                ?: return PlaylistLoadResult(allSongs, complete = true)
            if (!seenTokens.add(token)) {
                KLog.w(YOUTUBE_TAG, "Repeated playlist continuation for $playlistId")
                return PlaylistLoadResult(allSongs, complete = false)
            }
            json = musicApi.fetchContinuation(token)
            if (json.isEmpty()) {
                KLog.w(
                    YOUTUBE_TAG,
                    "Authenticated playlist continuation failed for $playlistId after ${allSongs.size} songs"
                )
                return PlaylistLoadResult(allSongs, complete = false)
            }
        }
    }
}
