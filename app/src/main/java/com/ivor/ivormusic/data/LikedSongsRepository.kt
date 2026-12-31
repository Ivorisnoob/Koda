package com.ivor.ivormusic.data

import com.ivor.ivormusic.util.KLog

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
 *
 * **Two kinds of like fill a heart** (December 2026): Koda's own, which this
 * store has always held and which backups and Koda Cloud carry, and the ones
 * on the profile's YouTube account ([AccountLikes]), kept beside them and
 * never copied into them. [likedSongIds] and [isLiked] are both together, for
 * drawing a heart; [likedSongs], [isLikedInKoda] and [getAllLikedSongIds] are
 * Koda's own. A tap on a heart goes through [LikeActions], which writes both.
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
        private val account = ProfileStore<AccountLikes>(AccountLikes())
        private val hearts = ProfileStore<Set<String>>(emptySet())

        // The account's half is changed from the main thread and from
        // [LikeActions]' sender, and [hearts] is worked out from both halves.
        private val accountLock = Any()

        // Not in a backup: YouTube has it, and no login travels with one.
        private const val ACCOUNT_PREFS_NAME = "account_likes"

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
            LikedSongsRepository(context).followAccount()
        }
    }

    private val accountPrefs: SharedPreferences = appContext.getSharedPreferences(
        ACCOUNT_PREFS_NAME, Context.MODE_PRIVATE
    )

    /** Every song whose heart is filled: liked in Koda or on the profile's YouTube account. */
    val likedSongIds: StateFlow<Set<String>>
        get() = if (profileId == null) hearts.shown else MutableStateFlow(heartsOf(profileId))

    /** Unliked in Koda, and possibly still in a list YouTube has answered with. */
    val unlikedOnAccount: Flow<Set<String>>
        get() = account.shown.map { it.unliked }.distinctUntilChanged()

    /** Full metadata for the songs liked in Koda, newest like first. */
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
        account.show(target) { loadAccount(target) }
        hearts.show(target) { heartsOf(target) }
        songs.show(target) { loadSongMetadata(songsFileFor(appContext, target)) }
    }

    private fun saveLikedIds(profileId: String, songIds: Set<String>) {
        prefs.edit().putStringSet(idsKeyFor(appContext, profileId), songIds).apply()
        ids.put(profileId, songIds)
        publishHearts(profileId)
    }

    // ---------------- The YouTube account's likes ----------------

    private fun hasAccount(target: String): Boolean =
        ProfileManager(appContext).get(target)?.isLocal == false

    private fun accountOf(target: String): AccountLikes =
        if (hasAccount(target)) account.of(target) { loadAccount(target) } else AccountLikes()

    private fun loadAccount(target: String): AccountLikes {
        if (!hasAccount(target)) return AccountLikes()
        val stored = accountPrefs.getString(target, null) ?: return AccountLikes()
        return try {
            json.decodeFromString<AccountLikes>(stored)
        } catch (e: Exception) {
            KLog.e(TAG, "Error loading the account's likes", e)
            AccountLikes()
        }
    }

    private fun heartsOf(target: String): Set<String> = idsOf(target) + accountOf(target).ids

    private fun publishHearts(target: String) = synchronized(accountLock) {
        hearts.put(target, heartsOf(target))
    }

    /** False, with nothing changed, for a profile without a YouTube account. */
    private fun updateAccount(target: String, change: (AccountLikes) -> AccountLikes): Boolean =
        synchronized(accountLock) {
            if (!hasAccount(target)) return false
            val before = accountOf(target)
            val after = change(before)
            if (after != before) {
                accountPrefs.edit().putString(target, json.encodeToString(after)).apply()
                account.put(target, after)
                publishHearts(target)
            }
            true
        }

    /** Signing out can keep the profile and drop its account; the account's likes go with it. */
    private fun followAccount() {
        val target = writeTarget()
        synchronized(accountLock) {
            if (!hasAccount(target)) {
                if (accountPrefs.contains(target)) accountPrefs.edit().remove(target).apply()
                account.put(target, AccountLikes())
            }
            publishHearts(target)
        }
    }

    /**
     * Record a heart tapped on or off for the account to be told about.
     * False when the profile has no YouTube account.
     */
    internal fun changeAccountLike(songId: String, liked: Boolean): Boolean =
        updateAccount(writeTarget()) { it.changed(songId, liked) }

    internal fun waitingForAccount(profileId: String): Map<String, Boolean> = accountOf(profileId).waiting

    internal fun accountAnswered(profileId: String, songId: String, liked: Boolean, accepted: Boolean) {
        updateAccount(profileId) {
            if (accepted) it.accepted(songId, liked, System.currentTimeMillis()) else it.refused(songId, liked)
        }
    }

    /** What [profileId]'s Liked Music on YouTube has just listed. */
    internal fun accountListed(profileId: String, songIds: Set<String>, complete: Boolean) {
        updateAccount(profileId) { it.listed(songIds, complete, System.currentTimeMillis()) }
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

    /** Whether a song's heart is filled, by a like in Koda or on the YouTube account. */
    fun isLiked(songId: String): Boolean {
        return likedSongIds.value.contains(songId)
    }

    /** Whether Koda itself holds the like, which is what backups and Koda Cloud go by. */
    fun isLikedInKoda(songId: String): Boolean = songId in getAllLikedSongIds()

    /**
     * In the library, a liked song's "date added" is when it was liked — not
     * when its file landed on the device, which is what a local [Song] carries.
     */
    private fun Song.likedNow(): Song = copy(dateAdded = System.currentTimeMillis())

    /** Like a song in Koda only. A tap on a heart goes through [LikeActions]. */
    fun likeSong(song: Song) {
        val profileId = writeTarget()
        saveLikedIds(profileId, idsOf(profileId) + song.id)
        saveSongMetadata(profileId, listOf(song.likedNow()) + songsOf(profileId).filter { it.id != song.id })
    }

    /**
     * Take over [newestFirst] in one write, for a library copied from an account. A song Koda has
     * a like for keeps its date; the others get one that keeps the order they came in.
     */
    internal fun addLikes(newestFirst: List<Song>) {
        if (newestFirst.isEmpty()) return
        val profileId = writeTarget()
        val known = songsOf(profileId).associateBy { it.id }
        var at = System.currentTimeMillis()
        val songs = newestFirst.distinctBy { it.id }.map { song ->
            at = known[song.id]?.dateAdded ?: (at - 1000L)
            known[song.id] ?: song.copy(dateAdded = at)
        }
        val added = songs.mapTo(HashSet()) { it.id }
        saveLikedIds(profileId, idsOf(profileId) + added)
        saveSongMetadata(profileId, songs + known.values.filter { it.id !in added })
    }

    /** Take back Koda's own like only. A tap on a heart goes through [LikeActions]. */
    fun unlikeSong(songId: String) {
        val profileId = writeTarget()
        saveLikedIds(profileId, idsOf(profileId) - songId)
        if (songsOf(profileId).any { it.id == songId }) {
            saveSongMetadata(profileId, songsOf(profileId).filter { it.id != songId })
        }
    }

    /** The ids Koda itself holds a like for, without the YouTube account's. */
    fun getAllLikedSongIds(): Set<String> = if (profileId == null) ids.shown.value else idsOf(profileId)
}
