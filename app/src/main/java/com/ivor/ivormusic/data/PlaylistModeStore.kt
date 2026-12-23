package com.ivor.ivormusic.data

import android.content.Context
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * The one mode a playlist is kept to. Persisted by [name]; these constants are frozen.
 */
enum class PlaylistMode {
    MUSIC,
    VIDEO;

    val other: PlaylistMode get() = if (this == MUSIC) VIDEO else MUSIC
}

/**
 * Playlists the user has kept to one mode (#357): a playlist of talks or vlogs
 * from the account has no place on music Home, and a playlist of songs may not
 * want to be in video mode's Library. A playlist with no entry shows in both,
 * as every playlist did before this existed.
 *
 * Like [HiddenPlaylistsRepository] it is a filter Koda applies to the lists it
 * draws, never a write to YouTube, and keyed by playlist id so one entry covers
 * the playlist whether it is the account's, saved or on the device. Unlike
 * hiding, the way back is in the other mode: a playlist kept to video mode
 * still shows there, and its menu there offers music mode again.
 *
 * Each profile has its own, with its playlists (#415, [ProfilePlaylists]).
 */
class PlaylistModeStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        target()
    }

    /** The active profile, put on screen if another still is. */
    private fun target(): String =
        ProfileManager.requireActiveProfileId(appContext).also { store.show(it) { load(it) } }

    /** Playlist id to the only mode it shows in. */
    val modes: StateFlow<Map<String, PlaylistMode>> get() = store.shown

    /** Keep [playlistId] to [mode], or show it in both modes again when null. */
    fun set(playlistId: String, mode: PlaylistMode?) {
        if (playlistId.isBlank()) return
        val target = target()
        val current = store.of(target) { load(target) }
        if (current[playlistId] == mode) return
        val next = if (mode == null) current - playlistId else current + (playlistId to mode)
        store.put(target, next)
        val json = JSONObject()
        next.forEach { (id, kept) -> json.put(id, kept.name) }
        prefs.edit().putString(ProfilePlaylists.key(appContext, KEY_MODES, target), json.toString()).apply()
    }

    private fun load(target: String): Map<String, PlaylistMode> {
        val raw = prefs.getString(ProfilePlaylists.key(appContext, KEY_MODES, target), null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { id ->
                    val mode = PlaylistMode.entries.firstOrNull { it.name == json.optString(id) }
                    if (mode != null && id.isNotBlank()) put(id, mode)
                }
            }
        } catch (e: org.json.JSONException) {
            // A corrupt store only brings every playlist back into both modes,
            // which is visible and fixable; it must not take the Library down.
            KLog.w(TAG, "Could not read playlist modes", e)
            emptyMap()
        }
    }

    companion object {
        private const val TAG = "PlaylistModes"
        const val PREFS_NAME = "playlist_modes"
        private const val KEY_MODES = "modes"

        private val store = ProfileStore<Map<String, PlaylistMode>>(emptyMap())

        /** Put the newly active profile's on screen; see [AccountSwitcher]. */
        fun reloadForActiveProfile(context: Context) {
            PlaylistModeStore(context)
        }
    }
}

/** Whether a playlist with this id is drawn in [mode]. */
fun Map<String, PlaylistMode>.showsIn(playlistId: String, mode: PlaylistMode): Boolean =
    this[playlistId]?.let { it == mode } ?: true
