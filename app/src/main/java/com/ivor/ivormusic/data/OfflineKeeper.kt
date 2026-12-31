package com.ivor.ivormusic.data

import android.content.Context
import android.util.AtomicFile
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Keep offline: albums, YouTube playlists and the listener's own playlists
 * whose songs this device keeps downloaded, songs added later included. With
 * Koda Cloud the marks travel (koda-cloud `spec/v1/collections.md`:
 * `keep_offline` for saved albums and playlists, the `offline` register of
 * `own_playlists` for the listener's own), and every device downloads for
 * itself; without it they stay on this device and work the same.
 *
 * A mark is a key: `album:<browse id>` and `playlist:<playlist id without VL>`
 * (the keys `likes` gives a saved album or playlist), or `own:<playlist id>`.
 * A mark counts only while its album or playlist is saved (or the own playlist
 * exists): unsaving drops it.
 *
 * Each kept item's songs are read again when the app starts and once a day
 * while it runs, so songs added later come too. Songs the listener marked here
 * download at once; marks from another device, and songs found on a later
 * read, wait for a network that isn't metered, and [waiting] says how many do.
 * When a mark goes, the songs this keeper downloaded for it are deleted unless
 * another kept item holds them; a song that was already downloaded, by hand or
 * otherwise, when the keeper wanted it is never the keeper's to delete.
 *
 * **Process-wide state**, the eighteenth: the playlist page sets marks, Koda
 * Cloud applies them from other devices, and the keeper's own loop reads and
 * downloads; two copies would each queue and delete the same songs. Everything
 * mutable is touched only on [confined], one coroutine at a time.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
object OfflineKeeper {
    private const val TAG = "OfflineKeeper"
    private const val OWN = "own:"
    private const val ALBUM = "album:"
    private const val PLAYLIST = "playlist:"

    /** A kept item's songs are read again after this long. */
    private const val READ_EVERY_MS = 24L * 60 * 60 * 1000

    /** How often the keeper looks for an unmetered network and for lists due a read. */
    private const val TICK_MS = 15L * 60 * 1000

    private val ID = Regex("[A-Za-z0-9_-]{2,200}")

    @Serializable
    private data class Saved(
        val marks: List<String> = emptyList(),
        /** Each kept item's songs as last read. */
        val lists: Map<String, List<Song>> = emptyMap(),
        /** When each kept item's songs were last read, in milliseconds. */
        val read: Map<String, Long> = emptyMap(),
        /** Songs the keeper queued that weren't downloaded before: the only ones it ever deletes. */
        val mine: List<String> = emptyList(),
        /** Downloaded-playlist cards the keeper made: the only ones it forgets. */
        val cards: List<String> = emptyList(),
    )

    private val confined = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + confined)
    private val json = Json { ignoreUnknownKeys = true }

    private val _marks = MutableStateFlow<Set<String>>(emptySet())

    /** Every key kept offline on this device. */
    val marks: StateFlow<Set<String>> = _marks.asStateFlow()

    private val _waiting = MutableStateFlow(0)

    /** Songs of kept items waiting for a network that isn't metered. */
    val waiting: StateFlow<Int> = _waiting.asStateFlow()

    private lateinit var app: Context
    private var started = false
    private val lists = HashMap<String, List<Song>>()
    private val read = HashMap<String, Long>()
    private val mine = HashSet<String>()
    private val cards = HashSet<String>()
    private val file: AtomicFile get() = AtomicFile(File(app.filesDir, "keep_offline.json"))

    // MARK: Keys

    /** The key of a YouTube album or playlist, or null for an id no other device could read. */
    fun keyFor(id: String, isAlbum: Boolean): String? = when {
        isAlbum && id.startsWith("MPRE") -> id.takeIf { ID.matches(it) }?.let { ALBUM + it }
        else -> id.removePrefix("VL").takeIf { ID.matches(it) }?.let { PLAYLIST + it }
    }

    /** The key of a saved album or playlist: the one `likes` holds it under. */
    fun savedKey(p: SavedPlaylist): String? = keyFor(p.id, p.isAlbum)

    /** The key of one of the listener's own playlists. */
    fun ownKey(playlistId: String): String = OWN + playlistId

    fun isKept(key: String?): Boolean = key != null && key in _marks.value

    // MARK: Starting

    /** Once, from the application: reads the marks, then keeps their songs downloaded. */
    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        load()
        scope.launch {
            // Saved items and own playlists that go take their marks with them.
            launch { SavedPlaylistsRepository(app).savedPlaylists.drop(1).debounce(500).collect { prune() } }
            launch {
                PlaylistRepository(app).userPlaylists.drop(1).debounce(2_000).collect {
                    prune()
                    // An own playlist's songs are here already: no read to wait for.
                    val own = _marks.value.filter { it.startsWith(OWN) }
                    if (own.isNotEmpty()) refresh(own, now = false)
                }
            }
            prune()
            // Read again on start, then whenever a read is a day old.
            refresh(_marks.value.toList(), now = false)
            while (true) {
                delay(TICK_MS)
                val due = _marks.value.filter { System.currentTimeMillis() - (read[it] ?: 0L) > READ_EVERY_MS }
                if (due.isNotEmpty()) refresh(due, now = false) else if (_waiting.value > 0) reconcile(now = false)
            }
        }
    }

    /** Reads every kept item again, for a pull to refresh. New songs still wait for a network that isn't metered. */
    fun readAgain() {
        if (!started) return
        scope.launch { refresh(_marks.value.toList(), now = false) }
    }

    // MARK: Marks

    /** The listener turned keeping offline on or off here: songs download now, on any network. */
    fun setKept(key: String, kept: Boolean) = change(key, kept, now = true)

    /** Another device's mark, through Koda Cloud: songs wait for a network that isn't metered. */
    fun setSynced(key: String, kept: Boolean) = change(key, kept, now = false)

    /** The mark changes at once, so a sync that reads it next writes it; the downloads follow on the keeper's thread. */
    private fun change(key: String, kept: Boolean, now: Boolean) {
        if (!started) return
        var changed = false
        _marks.update { marks ->
            changed = kept != key in marks
            if (kept) marks + key else marks - key
        }
        if (!changed) return
        scope.launch {
            if (kept) {
                refresh(listOf(key), now)
            } else {
                lists.remove(key)
                read.remove(key)
                reconcile(now)
            }
        }
    }

    /**
     * Drops marks whose album, playlist or own playlist is gone from every
     * profile. Downloads are shared, so what another profile keeps offline
     * stays while this one is looked at.
     */
    private suspend fun prune() {
        val saved = ProfilePlaylists.savedOfEveryProfile(app).mapNotNullTo(HashSet()) { savedKey(it) }
        val own = ProfilePlaylists.ownOfEveryProfile(app).mapTo(HashSet()) { ownKey(it.id) }
        val gone = _marks.value.filter { it !in saved && it !in own }
        if (gone.isEmpty()) return
        _marks.update { it - gone.toSet() }
        gone.forEach { lists.remove(it); read.remove(it) }
        reconcile(now = false)
    }

    // MARK: Reading and downloading

    /** What a kept item is called and looks like, for its card on the Downloads tab. */
    private data class Card(val id: String, val title: String, val artworkUrl: String?)

    private fun cardOf(key: String): Card? {
        if (key.startsWith(OWN)) {
            val p = ProfilePlaylists.ownOfEveryProfile(app).firstOrNull { ownKey(it.id) == key } ?: return null
            return Card(p.id, p.name, p.toDisplayItem().thumbnailUrl)
        }
        val p = ProfilePlaylists.savedOfEveryProfile(app).firstOrNull { savedKey(it) == key } ?: return null
        return Card(p.id, p.name, p.thumbnailUrl)
    }

    /** Reads the songs of [keys] (kept ones only), then downloads what is missing. */
    private suspend fun refresh(keys: List<String>, now: Boolean) {
        val local = ThemePreferences.isLocalOnly(app)
        val youtube by lazy { YouTubeRepository(app) }
        val downloads = DownloadRepository.getInstance(app)
        for (key in keys) {
            if (key !in _marks.value) continue
            val songs: List<Song>? = when {
                key.startsWith(OWN) ->
                    // Two profiles' copies of one playlist may have grown apart: both are kept.
                    ProfilePlaylists.ownOfEveryProfile(app).filter { ownKey(it.id) == key }
                        .flatMap { it.songs }.distinctBy { it.id }
                local -> null
                key.startsWith(ALBUM) -> runCatching { youtube.getAlbumSongs(key.removePrefix(ALBUM)) }.getOrNull()
                else -> runCatching { youtube.getPlaylist(key.removePrefix(PLAYLIST)) }.getOrNull()
            }
            // An empty answer is far more often a failed read than an emptied
            // album, and one less than half as long as the last a read cut
            // short: keep the last list rather than delete what it held.
            if (songs.isNullOrEmpty()) continue
            if (key !in _marks.value) continue
            val found = songs.filter { it.source == SongSource.YOUTUBE && it.id.isNotBlank() }
            val before = lists[key]?.size ?: 0
            if (!key.startsWith(OWN) && found.size * 2 < before) {
                lists[key] = (lists[key].orEmpty() + found).distinctBy { it.id }
                continue
            }
            lists[key] = found
            read[key] = System.currentTimeMillis()
            // The Downloads tab shows the item as a card, unless the listener
            // downloaded it by hand already: that card is theirs.
            cardOf(key)?.let { card ->
                val theirs = card.id !in cards && downloads.playlistStore.playlists.value.any { it.id == card.id }
                if (!theirs && downloads.rememberDownloadedPlaylist(card.id, card.title, card.artworkUrl, songs)) cards += card.id
            }
        }
        reconcile(now)
    }

    /**
     * Downloads every kept song not yet here, or counts it as waiting for an
     * unmetered network; deletes songs this keeper downloaded that no kept
     * item holds any more; forgets its cards of items no longer kept.
     */
    private suspend fun reconcile(now: Boolean) {
        val downloads = DownloadRepository.getInstance(app)
        val marked = _marks.value
        val wanted = LinkedHashMap<String, Song>()
        for (key in marked) lists[key]?.forEach { wanted.putIfAbsent(it.id, it) }
        val missing = wanted.values.filter {
            val status = downloads.getDownloadStatus(it.id)
            status == DownloadStatus.NOT_DOWNLOADED || status == DownloadStatus.FAILED
        }
        when {
            missing.isEmpty() -> _waiting.value = 0
            ThemePreferences.isLocalOnly(app) -> _waiting.value = 0
            now || !ThemePreferences.isNetworkMetered(app) -> {
                mine += missing.map { it.id }
                _waiting.value = 0
                try {
                    downloads.downloadPlaylist(missing)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KLog.w(TAG, "Keep offline couldn't queue downloads", e)
                }
            }
            else -> _waiting.value = missing.size
        }
        // Songs no kept item holds any more, that this keeper downloaded.
        for (id in mine.filter { it !in wanted }) {
            if (downloads.isDownloaded(id)) downloads.deleteDownload(id)
            else downloads.cancelDownload(id)
            mine -= id
        }
        val keptCards = marked.mapNotNullTo(HashSet()) { cardOf(it)?.id }
        val stale = cards.filter { it !in keptCards }.toSet()
        if (stale.isNotEmpty()) {
            runCatching { downloads.playlistStore.forget(stale) }
            cards -= stale
        }
        save()
    }

    // MARK: Keeping

    private fun load() {
        val saved = try {
            file.openRead().bufferedReader().use { json.decodeFromString<Saved>(it.readText()) }
        } catch (_: java.io.FileNotFoundException) {
            Saved()
        } catch (e: Exception) {
            KLog.e(TAG, "Keep offline's marks couldn't be read", e)
            Saved()
        }
        _marks.value = saved.marks.toSet()
        lists.putAll(saved.lists)
        read.putAll(saved.read)
        mine.addAll(saved.mine)
        cards.addAll(saved.cards)
    }

    private fun save() {
        val text = json.encodeToString(
            Saved(_marks.value.sorted(), HashMap(lists), HashMap(read), mine.sorted(), cards.sorted())
        )
        val target = file
        val out = try { target.startWrite() } catch (e: Exception) {
            KLog.e(TAG, "Keep offline's marks couldn't be written", e)
            return
        }
        try {
            out.write(text.toByteArray(Charsets.UTF_8))
            target.finishWrite(out)
        } catch (e: Exception) {
            target.failWrite(out)
            KLog.e(TAG, "Keep offline's marks couldn't be written", e)
        }
    }
}
