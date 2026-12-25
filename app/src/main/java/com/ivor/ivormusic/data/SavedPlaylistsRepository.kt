package com.ivor.ivormusic.data

import com.ivor.ivormusic.util.KLog

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * A playlist or album the user kept, stored as a reference rather than a copy.
 *
 * Only enough to draw the card and open the page: the tracks are fetched live
 * every time it is opened, so a playlist that gains songs upstream gains them
 * here too. Copying the contents would have frozen someone else's playlist at
 * the moment it was saved, which is the opposite of what saving one is for.
 */
data class SavedPlaylist(
    val id: String,
    /**
     * The identity as the rest of the UI knows it - a real URL for a remote
     * playlist. Kept alongside [id] because [PlaylistDisplayItem] derives one
     * from the other and albums, playlists and browse pages do not agree on
     * the shape.
     */
    val url: String,
    val name: String,
    val uploaderName: String,
    val thumbnailUrl: String? = null,
    val itemCount: Int = -1,
    val isAlbum: Boolean = false,
    val savedAt: Long = System.currentTimeMillis(),
    val releaseType: MusicReleaseType? = null,
    val releaseYear: Int? = null
) {
    fun toDisplayItem(): PlaylistDisplayItem = PlaylistDisplayItem(
        name = name,
        url = url,
        uploaderName = uploaderName,
        itemCount = itemCount,
        thumbnailUrl = thumbnailUrl,
        releaseType = releaseType,
        releaseYear = releaseYear
    )

    /**
     * The same reference as video mode's Library and playlist pages take.
     *
     * One store serves both modes, because "saved to my library" means one
     * library: a playlist kept in video mode is in the music Library too, and
     * the other way around. The two modes only disagree on how a count reads,
     * so that is the only thing this rebuilds.
     */
    fun toVideoPlaylist(): VideoPlaylist = VideoPlaylist(
        playlistId = id,
        title = name,
        thumbnailUrl = thumbnailUrl,
        videoCountText = when {
            itemCount == 1 -> "1 video"
            itemCount > 1 -> "$itemCount videos"
            // -1 is "not counted yet", not "empty": saying "0 videos" would be
            // the card claiming something nobody measured.
            else -> null
        },
        subtitle = uploaderName.takeIf { it.isNotBlank() }
    )

    companion object {
        /**
         * Keep a playlist found in video mode. Video mode only ever offers this
         * on playlists the user does not own, which are search results and
         * channel pages, and there [VideoPlaylist.subtitle] is the author.
         */
        fun from(playlist: VideoPlaylist): SavedPlaylist = SavedPlaylist(
            id = playlist.playlistId,
            // Video mode addresses a playlist by id alone; the music side
            // derives the id back out of the url, so store the canonical form
            // rather than leaving it to guess.
            url = "https://www.youtube.com/playlist?list=${playlist.playlistId}",
            name = playlist.title,
            uploaderName = playlist.subtitle.orEmpty(),
            thumbnailUrl = playlist.thumbnailUrl,
            itemCount = parseVideoCount(playlist.videoCountText)
        )

        /**
         * "28 videos" or "1,234 videos" to a number. Anything with no digits in
         * it ("No videos", or a badge that said something else entirely) is
         * unknown rather than empty, and reports -1 like every other unknown
         * count here.
         */
        private fun parseVideoCount(text: String?): Int {
            val digits = text?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() } ?: return -1
            return digits.toIntOrNull() ?: -1
        }
    }
}

/**
 * Playlists and albums the user saved from search, an artist page or anywhere
 * else they found one, held on the device.
 *
 * Local rather than written to the YouTube account on purpose: most of this app
 * works signed out, and there is no known InnerTube endpoint for adding
 * somebody else's playlist to your library. Saving something you found should
 * not be the one thing that demands a Google login.
 *
 * **The backing state is process-wide**, for the same reason
 * [LocalSubscriptionsRepository]'s is: the save is taken on the playlist page,
 * which the search stack, Spotlight and the Library tab all open, and it has to
 * be visible in the Library the moment the user gets back there. With no DI
 * there is no shared instance to rely on, and a per-instance flow would leave
 * whichever ViewModel did not take the write showing a stale list.
 *
 * Each profile has its own (#415, [ProfilePlaylists]). An instance follows the
 * active profile, or keeps to the profile it is given, for Koda Cloud.
 *
 * **One store for both modes.** Music mode and video mode save into the same
 * list and read the same list back, so a playlist kept on the video side turns
 * up in the music Library and the other way around. A YouTube playlist id is
 * the same id whichever page found it, and splitting the store per mode would
 * make "saved" mean two different things and let one id be saved twice.
 */
class SavedPlaylistsRepository(context: Context, private val profileId: String? = null) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        if (profileId == null) target()
    }

    /** The profile a write is for, put on screen if it is the active one. */
    private fun target(): String = profileId
        ?: ProfileManager.requireActiveProfileId(appContext).also { store.show(it) { load(it) } }

    private fun savedOf(target: String): List<SavedPlaylist> = store.of(target) { load(target) }

    /** Everything saved, most recently saved first. */
    val savedPlaylists: StateFlow<List<SavedPlaylist>>
        get() = if (profileId == null) store.shown else MutableStateFlow(savedOf(profileId))

    fun isSaved(playlistId: String?): Boolean {
        if (playlistId.isNullOrBlank()) return false
        return savedPlaylists.value.any { it.id == playlistId }
    }

    /**
     * Keep [item]. Re-saving one already held refreshes its metadata (track
     * counts and cover art drift) without moving it up the list, so the Library
     * does not reshuffle itself when a page is merely reopened.
     */
    fun save(item: SavedPlaylist) {
        if (item.id.isBlank()) return
        val target = target()
        val current = savedOf(target)
        val existing = current.firstOrNull { it.id == item.id }
        val next = if (existing == null) {
            listOf(item) + current
        } else {
            current.map {
                if (it.id != item.id) it else it.copy(
                    name = item.name.takeIf { n -> n.isNotBlank() } ?: it.name,
                    uploaderName = item.uploaderName.takeIf { u -> u.isNotBlank() } ?: it.uploaderName,
                    thumbnailUrl = item.thumbnailUrl ?: it.thumbnailUrl,
                    // A page that has not counted its tracks yet reports -1;
                    // that is "unknown", not "empty", and must not overwrite a
                    // count we already have.
                    itemCount = if (item.itemCount >= 0) item.itemCount else it.itemCount,
                    releaseType = item.releaseType ?: it.releaseType,
                    releaseYear = item.releaseYear ?: it.releaseYear
                )
            }
        }
        persist(target, next)
    }

    fun remove(playlistId: String) {
        val target = target()
        val current = savedOf(target)
        val next = current.filterNot { it.id == playlistId }
        if (next.size == current.size) return
        persist(target, next)
    }

    /** Returns the state after the toggle: true = now saved. */
    fun toggle(item: SavedPlaylist): Boolean =
        if (isSaved(item.id)) {
            remove(item.id)
            false
        } else {
            save(item)
            true
        }

    // ---------------- Persistence ----------------

    private fun persist(target: String, items: List<SavedPlaylist>) {
        store.put(target, items)
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("url", item.url)
                    put("name", item.name)
                    put("uploader", item.uploaderName)
                    item.thumbnailUrl?.let { put("thumbnail", it) }
                    put("count", item.itemCount)
                    put("album", item.isAlbum)
                    put("savedAt", item.savedAt)
                    item.releaseType?.let { put("releaseType", it.name) }
                    item.releaseYear?.let { put("releaseYear", it) }
                }
            )
        }
        prefs.edit().putString(ProfilePlaylists.key(appContext, KEY_SAVED, target), array.toString()).apply()
    }

    private fun load(target: String): List<SavedPlaylist> {
        val raw = prefs.getString(ProfilePlaylists.key(appContext, KEY_SAVED, target), null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                SavedPlaylist(
                    id = id,
                    url = obj.optString("url").takeIf { it.isNotBlank() } ?: id,
                    name = obj.optString("name").takeIf { it.isNotBlank() } ?: "Playlist",
                    uploaderName = obj.optString("uploader"),
                    thumbnailUrl = obj.optString("thumbnail").takeIf { it.isNotBlank() },
                    itemCount = obj.optInt("count", -1),
                    isAlbum = obj.optBoolean("album", false),
                    savedAt = obj.optLong("savedAt", 0L),
                    releaseType = MusicReleaseType.entries.firstOrNull { it.name == obj.optString("releaseType") },
                    releaseYear = obj.optInt("releaseYear").takeIf { it in 1900..2099 }
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(TAG, "Could not read saved playlists", e)
            emptyList()
        }
    }

    companion object {
        private const val TAG = "SavedPlaylistsRepo"
        private const val PREFS_NAME = "saved_playlists"
        private const val KEY_SAVED = "playlists"

        private val store = ProfileStore<List<SavedPlaylist>>(emptyList())

        /** Put the newly active profile's on screen; see [AccountSwitcher]. */
        fun reloadForActiveProfile(context: Context) {
            SavedPlaylistsRepository(context)
        }
    }
}
