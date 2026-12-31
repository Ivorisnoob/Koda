package com.ivor.ivormusic.data

import android.content.Context
import android.net.Uri
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * A Koda profile made out of a Google one, for whoever wants Koda Cloud and friends: a profile has
 * one account ([AccountChoice]). The Google profile is only read and stays as it is.
 *
 * Everything is fetched before anything is made, so a copy that fails leaves nothing behind. It
 * runs on its own and not in a screen: turning the phone mustn't start a library over.
 */
object KodaCopy {
    enum class Part { LIKES, PLAYLISTS, CHANNELS, HISTORY }

    /**
     * [from] is the profile being copied, [made] the new one once it is there. [counts] has a
     * number for each part that is done. [isPartial]: YouTube did not give all of it.
     */
    data class State(
        val from: String? = null,
        val isRunning: Boolean = false,
        val now: Part? = null,
        val counts: Map<Part, Int> = emptyMap(),
        val playlistsRead: Int = 0,
        val playlistsToRead: Int = 0,
        val isPartial: Boolean = false,
        val hasFailed: Boolean = false,
        val made: String? = null,
    )

    private const val TAG = "KodaCopy"

    /** Playlists asked for at once. */
    private const val AT_ONCE = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Copies the active profile, when it is a Google one, and switches to the copy. */
    @Synchronized
    fun start(context: Context) {
        if (_state.value.isRunning) return
        val app = context.applicationContext
        val from = ProfileManager(app).active()
        if (from.isLocal) return
        _state.value = State(from = from.id, isRunning = true)
        job = scope.launch {
            try {
                copy(app, from)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.e(TAG, "The profile wasn't copied", e)
                _state.update { it.copy(isRunning = false, now = null, hasFailed = true) }
            }
        }
    }

    /** Stops a copy that is still reading. One that is being written finishes, so there is never half a profile. */
    @Synchronized
    fun cancel() {
        if (!_state.value.isRunning || _state.value.now == Part.HISTORY) return
        job?.cancel()
        _state.value = State()
    }

    /** What came from the account. */
    private class Library(
        val likes: List<Song> = emptyList(),
        val playlists: List<Pair<PlaylistDisplayItem, List<Song>>> = emptyList(),
        val saved: List<PlaylistDisplayItem> = emptyList(),
        val channels: List<SubscribedChannel> = emptyList(),
        val videoPlaylists: List<Pair<String, List<VideoItem>>> = emptyList(),
        val watchLater: List<VideoItem> = emptyList(),
    )

    private suspend fun copy(app: Context, from: Profile) {
        // An expired login still leaves everything Koda itself kept for this profile.
        val library = if (ProfileManager(app).cookiesFor(from.id) == null) {
            _state.update { it.copy(isPartial = true) }
            Library()
        } else read(app, from.id)
        // Each request goes out as whoever is active: a switch in between would have mixed two libraries.
        check(ProfileManager(app).active().id == from.id) { "Another profile is active" }

        val here = currentCoroutineContext()
        // With [cancel]: either it stops here or it goes through.
        synchronized(this) {
            here.ensureActive()
            _state.update { it.copy(now = Part.HISTORY) }
        }
        withContext(NonCancellable) { write(app, from, library) }
    }

    private suspend fun write(app: Context, from: Profile, library: Library) {
        val made = withContext(Dispatchers.IO) { make(app, from, library) }
        // On the main thread like every other switch, with what only the active profile can be given right after it.
        withContext(Dispatchers.Main) {
            AccountSwitcher(app).switchTo(made.id)
            LocalSubscriptionsRepository(app).importAll(
                library.channels.map { LocalSubscription(it.channelId, it.name, it.avatarUrl, it.handle) }
            )
        }
        val videos = LocalVideoPlaylistsRepository(app)
        library.videoPlaylists.asReversed().forEach { (name, items) -> videos.createWithVideos(name, items) }
        if (library.watchLater.isNotEmpty()) {
            val id = videos.ensureWatchLater()
            videos.setVideos(id, (videos.videosOf(id) + library.watchLater).distinctBy { it.videoId })
        }
        val plays = StatsRepository(app, made.id).loadHistory().size
        _state.update { it.copy(isRunning = false, now = null, counts = it.counts + (Part.HISTORY to plays), made = made.id) }
    }

    private suspend fun read(app: Context, from: String): Library {
        val youtube = YouTubeRepository(app)
        // With an account for each mode, music may belong to a profile other than this one.
        val hasMusic = ModeAccounts.musicProfileId(app) == from

        _state.update { it.copy(now = Part.LIKES) }
        val likes = if (hasMusic) youtube.loadLikedMusic() else null
        _state.update { it.copy(counts = it.counts + (Part.LIKES to (likes?.songs?.size ?: 0)), now = Part.PLAYLISTS) }

        val listed = if (hasMusic) youtube.loadUserPlaylists() else null
        val all = listed?.playlists.orEmpty().filter { it.id != "LM" && it.id != "RTM" && !isPersonalMix(it.id) }
        val (public, own) = all.partition { isPublic(it.id) }
        val hasVideos = ThemePreferences.areVideosEnabled(app)
        val known = all.mapTo(HashSet()) { it.id }
        val videoLists = if (hasVideos) youtube.getVideoPlaylists().filter { it.playlistId !in known } else emptyList()
        _state.update { it.copy(playlistsToRead = own.size + videoLists.size) }
        val songs = each(own) { it to youtube.getPlaylist(it.id) }
        val videos = each(videoLists) { it.title to youtube.getCompletePlaylistVideos(it.playlistId).orEmpty() }
        val watchLater = if (hasVideos) youtube.getCompletePlaylistVideos("WL").orEmpty() else emptyList()
        val readable = songs.filter { it.second.isNotEmpty() }
        _state.update { it.copy(counts = it.counts + (Part.PLAYLISTS to readable.size + public.size + videos.count { v -> v.second.isNotEmpty() }), now = Part.CHANNELS) }

        val channels = youtube.getSubscribedChannels()
        _state.update { it.copy(counts = it.counts + (Part.CHANNELS to channels.size)) }

        if (likes?.songs.isNullOrEmpty() && listed?.complete != true && channels.isEmpty()) error("YouTube gave nothing")
        val isWhole = likes?.complete == true && listed?.complete == true &&
            // An empty playlist reads the same as one that didn't answer, unless its count says so.
            songs.none { (item, found) -> found.isEmpty() && item.itemCount != 0 } && videos.none { it.second.isEmpty() }
        if (!isWhole) _state.update { it.copy(isPartial = true) }
        return Library(likes?.songs.orEmpty(), readable, public, channels, videos.filter { it.second.isNotEmpty() }, watchLater)
    }

    /** [read] of each, a few at a time and in the same order. */
    private suspend fun <T, R> each(items: List<T>, read: suspend (T) -> R): List<R> = coroutineScope {
        val gate = Semaphore(AT_ONCE)
        items.map { item ->
            async {
                gate.withPermit { read(item) }.also { _state.update { it.copy(playlistsRead = it.playlistsRead + 1) } }
            }
        }.awaitAll()
    }

    private suspend fun make(app: Context, from: Profile, library: Library): Profile {
        val made = ProfileManager(app).addLocalProfile(from.name)
        // Koda's own half: listening, searches, Koda likes and playlists, the blocklist, taste.
        AccountSwitcher.copyProfileScopedData(app, from.id, made.id)
        val cards = KodaProfileStore(app)
        val card = cards.cardFor(from.id)
        card.avatar?.let { cards.setAvatar(made.id, it) }
        card.photoPath?.let { cards.setPhoto(made.id, Uri.fromFile(File(it))) }

        LikedSongsRepository(app, made.id).addLikes(library.likes)
        val saved = SavedPlaylistsRepository(app, made.id)
        library.saved.asReversed().forEach {
            saved.save(SavedPlaylist(it.id, it.url, it.name, it.uploaderName, it.thumbnailUrl, it.itemCount))
        }
        val playlists = PlaylistRepository(app, made.id)
        val now = System.currentTimeMillis()
        library.playlists.forEachIndexed { index, (item, songs) ->
            // Newest first is how they are listed, so the account's order is kept in the times.
            playlists.applySyncedPlaylist(
                UUID.randomUUID().toString(), item.name, item.description, now - index * 1000L, songs.distinctBy { it.id },
            ) { true }
        }
        return made
    }

    /**
     * YouTube Music's own playlists, albums and podcasts open without an account and go on being
     * updated, so the new profile keeps the thing itself. Any other may be private: its songs are copied.
     */
    private fun isPublic(id: String) = id.startsWith("RDCLAK") || id.startsWith("OLAK") || id.startsWith("MPSP")

    /** Made for the account while it listens, and nothing without it. */
    private fun isPersonalMix(id: String) = id.startsWith("RD") && !id.startsWith("RDCLAK")
}
