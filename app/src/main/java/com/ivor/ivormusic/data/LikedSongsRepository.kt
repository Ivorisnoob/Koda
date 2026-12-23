package com.ivor.ivormusic.data

import com.ivor.ivormusic.util.KLog

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Manages liked songs persistence.
 *
 * - Song IDs live in SharedPreferences (fast lookup, backwards compatible).
 * - Full [Song] metadata lives in a JSON file, so liked YouTube songs can be
 *   shown in the Library even without a YouTube login.
 * - State is held in companion-level flows shared across instances: several
 *   ViewModels construct their own repository, and a like toggled in the
 *   player must be visible to the Library immediately.
 *
 * **Scoped per profile** (September 2026), with the listening and search
 * history: likes are taste - they weight the signed-out recommendations and
 * fill Liked Songs - and one profile's are not another's. The profile active
 * when this shipped kept the existing ids and file (see
 * [ProfileManager.historyOwnerProfileId]). Because the state is process-wide,
 * a switch has to push the new profile's likes through it
 * ([reloadForActiveProfile]), and every write names the profile it is for:
 * writing a stale set would put one profile's likes into another's store.
 *
 * Liked songs are music's, so an instance follows the profile music belongs to
 * ([ModeAccounts.musicProfileId]), which in video mode can be another one than
 * is active. Given a [profileId] it keeps to that one, for Koda Cloud.
 */
class LikedSongsRepository(context: Context, private val profileId: String? = null) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    companion object {
        private const val TAG = "LikedSongsRepository"
        internal const val PREFS_NAME = "ivor_music_liked_songs"
        internal const val KEY_LIKED_SONGS = "liked_song_ids"
        internal const val SONGS_FILE_BASE = "liked_songs_meta"

        private val json = Json { ignoreUnknownKeys = true }

        // Process-wide state (see class doc).
        private val ids = ProfileStore<Set<String>>(emptySet())
        private val songs = ProfileStore<List<Song>>(emptyList())

        /** [profileId]'s liked-id key, for backups and a new profile's copy. */
        internal fun idsKeyFor(context: Context, profileId: String): String =
            ProfileManager.historyScopedKey(KEY_LIKED_SONGS, profileId, context)

        /** [profileId]'s metadata file, for backups and a new profile's copy. */
        internal fun songsFileFor(context: Context, profileId: String): File = File(
            context.applicationContext.filesDir,
            ProfileManager.historyScopedFileName(SONGS_FILE_BASE, "json", profileId, context)
        )

        /** Give [toProfileId] a copy of [fromProfileId]'s likes, if it has none. */
        internal fun copyProfileData(context: Context, fromProfileId: String, toProfileId: String) {
            ProfileManager.copyScopedPreferences(
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                listOf(KEY_LIKED_SONGS), fromProfileId, toProfileId
            ) { _, profileId -> idsKeyFor(context, profileId) }
            ProfileManager.copyScopedFile(
                songsFileFor(context, fromProfileId),
                songsFileFor(context, toProfileId)
            )
        }

        /**
         * Put the likes of the profile music now belongs to on screen.
         * Resolves the profile from the stored id, so it is safe to call before
         * [ProfileManager.activeProfileId] has emitted.
         */
        fun reloadForActiveProfile(context: Context) {
            LikedSongsRepository(context)
        }
    }

    /** IDs of all liked songs (local and YouTube). */
    val likedSongIds: StateFlow<Set<String>>
        get() = if (profileId == null) ids.shown else MutableStateFlow(idsOf(profileId))

    /** Full metadata for liked songs, newest like first. */
    val likedSongs: StateFlow<List<Song>>
        get() = if (profileId == null) songs.shown else MutableStateFlow(songsOf(profileId))

    init {
        if (profileId == null) writeTarget()
    }

    private fun idsOf(target: String): Set<String> = ids.of(target) { loadIds(target) }

    private fun songsOf(target: String): List<Song> =
        songs.of(target) { loadSongMetadata(songsFileFor(appContext, target)) }

    private fun loadIds(target: String): Set<String> =
        prefs.getStringSet(idsKeyFor(appContext, target), emptySet()) ?: emptySet()

    /**
     * The profile a write lands on, with its likes put on screen first if
     * another's still are. The switch does that already; this is the backstop
     * for a path that changes the profile without going through
     * [AccountSwitcher].
     */
    private fun writeTarget(): String = profileId ?: ModeAccounts.musicProfileId(appContext).also { target ->
        ids.show(target) { loadIds(target) }
        songs.show(target) { loadSongMetadata(songsFileFor(appContext, target)) }
    }

    private fun saveLikedIds(profileId: String, songIds: Set<String>) {
        prefs.edit().putStringSet(idsKeyFor(appContext, profileId), songIds).apply()
        ids.put(profileId, songIds)
    }

    private fun loadSongMetadata(songsFile: File): List<Song> {
        if (!songsFile.exists()) return emptyList()
        return try {
            val stored = json.decodeFromString<List<Song>>(songsFile.readText())
            // Likes saved before songs carried a timestamp have none. The list
            // is newest-first, so counting backwards from the file's mtime
            // preserves the order the user actually liked them in. Written back
            // immediately so this only ever runs once.
            if (stored.any { it.dateAdded == null }) {
                val anchor = songsFile.lastModified().takeIf { it > 0 }
                    ?: System.currentTimeMillis()
                val backfilled = stored.mapIndexed { index, song ->
                    song.dateAdded?.let { song } ?: song.copy(dateAdded = anchor - index * 1000L)
                }
                try {
                    songsFile.writeText(json.encodeToString(backfilled))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KLog.e(TAG, "Error persisting backfilled like timestamps", e)
                }
                backfilled
            } else stored
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error loading liked song metadata", e)
            emptyList()
        }
    }

    private fun saveSongMetadata(profileId: String, songs: List<Song>) {
        LikedSongsRepository.songs.put(profileId, songs)
        try {
            songsFileFor(appContext, profileId).writeText(json.encodeToString(songs))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error saving liked song metadata", e)
        }
    }

    /**
     * Check if a song is liked.
     */
    fun isLiked(songId: String): Boolean {
        return likedSongIds.value.contains(songId)
    }

    /**
     * Toggle the liked status of a song, storing its full metadata on like.
     * Prefer this over the ID-only overload whenever the [Song] is available.
     * @return true if the song is now liked, false if unliked
     */
    fun toggleLike(song: Song): Boolean {
        val isNowLiked = toggleLike(song.id)
        if (isNowLiked) {
            val profileId = writeTarget()
            saveSongMetadata(profileId, listOf(song.likedNow()) + songsOf(profileId).filter { it.id != song.id })
        }
        return isNowLiked
    }

    /**
     * In the library, a liked song's "date added" is when it was liked — not
     * when its file landed on the device, which is what a local [Song] carries.
     */
    private fun Song.likedNow(): Song = copy(dateAdded = System.currentTimeMillis())

    /**
     * Toggle the liked status of a song by ID only (no metadata stored).
     * @return true if the song is now liked, false if unliked
     */
    fun toggleLike(songId: String): Boolean {
        val profileId = writeTarget()
        val currentLiked = idsOf(profileId).toMutableSet()
        val isNowLiked = if (currentLiked.contains(songId)) {
            currentLiked.remove(songId)
            false
        } else {
            currentLiked.add(songId)
            true
        }
        saveLikedIds(profileId, currentLiked)
        if (!isNowLiked && songsOf(profileId).any { it.id == songId }) {
            saveSongMetadata(profileId, songsOf(profileId).filter { it.id != songId })
        }
        return isNowLiked
    }

    /**
     * Add a song to liked.
     */
    fun likeSong(song: Song) {
        val profileId = writeTarget()
        saveLikedIds(profileId, idsOf(profileId) + song.id)
        saveSongMetadata(profileId, listOf(song.likedNow()) + songsOf(profileId).filter { it.id != song.id })
    }

    /**
     * Remove a song from liked.
     */
    fun unlikeSong(songId: String) {
        val profileId = writeTarget()
        saveLikedIds(profileId, idsOf(profileId) - songId)
        if (songsOf(profileId).any { it.id == songId }) {
            saveSongMetadata(profileId, songsOf(profileId).filter { it.id != songId })
        }
    }

    /**
     * Get all liked song IDs.
     */
    fun getAllLikedSongIds(): Set<String> {
        return likedSongIds.value
    }

    /**
     * Get the count of liked songs.
     */
    fun getLikedCount(): Int {
        return likedSongIds.value.size
    }
}
