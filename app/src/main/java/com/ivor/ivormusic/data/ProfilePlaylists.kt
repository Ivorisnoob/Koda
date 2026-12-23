package com.ivor.ivormusic.data

import android.content.Context
import com.ivor.ivormusic.util.KLog
import java.io.File

/**
 * Where each profile's playlists are kept (#415), and the one-time split from
 * when every profile shared one set.
 *
 * Covers the listener's own playlists, saved ones, hidden ones, the ones kept
 * to one mode, and video playlists. As with history and likes, the profile in
 * [ProfileManager.historyOwnerProfileId] keeps the old names, which is also
 * what an older build reads after a downgrade; every other profile has a
 * folder under `profiles/` and suffixed keys.
 *
 * **Nobody loses a playlist in the split**: every profile that existed starts
 * with a copy of all of them. Playlist ids stay the same in each copy, so
 * downloads, keep offline and favourites still find them, and cover pictures
 * stay in one shared folder (`playlist_covers`) rather than being copied:
 * [coverUsedElsewhere] is what stops one profile deleting another's.
 */
internal object ProfilePlaylists {
    private const val TAG = "ProfilePlaylists"

    const val DIR_PLAYLISTS = "playlists"
    const val DIR_VIDEO_PLAYLISTS = "video_playlists"
    const val PROFILES_DIR = "profiles"

    /** The preference files, each with the one key it holds per profile. */
    val PREFERENCES = mapOf(
        "saved_playlists" to "playlists",
        "hidden_playlists" to "hidden",
        "playlist_modes" to "modes",
    )

    private const val STATE_PREFS = "profile_playlists"
    private const val KEY_SPLIT = "split"

    private val LOCK = Any()

    @Volatile
    private var ready = false

    /** [profileId]'s folder for [base]. It may not exist until something is written. */
    fun dir(context: Context, base: String, profileId: String): File {
        ensureSplit(context)
        return dirFor(context.filesDir, base, profileId, ProfileManager.historyOwnerProfileId(context))
    }

    /** [profileId]'s key for [base] in one of [PREFERENCES]. */
    fun key(context: Context, base: String, profileId: String): String {
        ensureSplit(context)
        return ProfileManager.historyScopedKey(base, profileId, context)
    }

    internal fun dirFor(filesDir: File, base: String, profileId: String, ownerId: String): File =
        if (profileId == ownerId) File(filesDir, base)
        else File(filesDir, "$PROFILES_DIR/${ProfileManager.safeFileId(profileId)}/$base")

    /** Every profile's own playlists together, for what is shared between them (downloads kept offline). */
    fun ownOfEveryProfile(context: Context): List<UserPlaylist> =
        ProfileManager(context).profiles.value.flatMap { PlaylistRepository(context, it.id).userPlaylists.value }

    /** [ownOfEveryProfile] for saved albums and playlists. */
    fun savedOfEveryProfile(context: Context): List<SavedPlaylist> =
        ProfileManager(context).profiles.value.flatMap { SavedPlaylistsRepository(context, it.id).savedPlaylists.value }

    /** Whether a profile other than [profileId] has [playlistId] with the cover file [coverName]. */
    fun coverUsedElsewhere(context: Context, profileId: String, playlistId: String, coverName: String): Boolean =
        ProfileManager(context).profiles.value.any { other ->
            other.id != profileId && File(dir(context, DIR_PLAYLISTS, other.id), "$playlistId.json").let { file ->
                // Unreadable counts as used: a stray picture costs less than a lost one.
                file.isFile && runCatching { coverName in file.readText() }.getOrDefault(true)
            }
        }

    /** Give [toProfileId] a copy of [fromProfileId]'s playlists, where it has none. */
    fun copyProfileData(context: Context, fromProfileId: String, toProfileId: String) {
        ensureSplit(context)
        copy(context, fromProfileId, toProfileId)
    }

    /** A restore has just written every profile's playlists itself. */
    fun markSplit(context: Context) {
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SPLIT, true).commit()
        ready = true
    }

    private fun ensureSplit(context: Context) {
        if (ready) return
        synchronized(LOCK) {
            if (ready) return
            val app = context.applicationContext
            val state = app.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
            if (!state.getBoolean(KEY_SPLIT, false)) {
                val owner = ProfileManager.historyOwnerProfileId(app)
                for (profile in ProfileManager(app).profiles.value) copy(app, owner, profile.id)
                // Last, so a split cut short is finished on the next start.
                state.edit().putBoolean(KEY_SPLIT, true).commit()
            }
            ready = true
        }
    }

    private fun copy(context: Context, from: String, to: String) {
        if (from == to) return
        val owner = ProfileManager.historyOwnerProfileId(context)
        for (base in listOf(DIR_PLAYLISTS, DIR_VIDEO_PLAYLISTS)) {
            copyFolder(dirFor(context.filesDir, base, from, owner), dirFor(context.filesDir, base, to, owner))
        }
        for ((file, key) in PREFERENCES) {
            val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            ProfileManager.copyScopedPreferences(prefs, listOf(key), from, to) { base, id ->
                ProfileManager.historyScopedKey(base, id, context)
            }
            // On disk before the split is marked done.
            prefs.edit().commit()
        }
    }

    /**
     * Copies a folder of playlist files, unless [to] is there already. Made
     * beside it and renamed, so a copy cut short leaves nothing rather than
     * half the playlists.
     */
    internal fun copyFolder(from: File, to: File) {
        if (!from.isDirectory || to.exists()) return
        val partial = File(to.parentFile, "${to.name}.partial")
        runCatching {
            partial.deleteRecursively()
            partial.mkdirs()
            from.listFiles()?.filter { it.isFile }?.forEach { it.copyTo(File(partial, it.name)) }
            check(partial.renameTo(to)) { "could not be put in place" }
        }.onFailure {
            partial.deleteRecursively()
            KLog.e(TAG, "Playlists weren't copied to a profile", it)
        }
    }
}
