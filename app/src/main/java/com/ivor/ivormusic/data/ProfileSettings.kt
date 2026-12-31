package com.ivor.ivormusic.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Settings of its own for each profile (#415), when the listener turns that on.
 *
 * The settings file everything reads stays the one it always was; it holds the
 * active profile's settings. A switch puts them away in the profile being
 * left's own file and brings the arriving profile's in, as one edit, so every
 * [ThemePreferences] hears each changed key as if it had been set by hand and
 * nothing that reads a setting has to know about profiles.
 *
 * [LIVE] in the settings file names whose settings are in it. It is written by
 * that same edit, so if Koda dies between a switch's two writes the next
 * [follow] finishes the job instead of filing one profile's settings under
 * another.
 *
 * A few keys describe playlists rather than taste ([isPlaylistKey]: favourites,
 * the custom order, a playlist's own sort). Those go with the profile always.
 */
internal object ProfileSettings {
    /** In the settings file: the profile whose settings it holds. */
    const val LIVE = "settings_profile"

    const val STATE_PREFS = "profile_settings"
    const val KEY_SEPARATE = "separate"

    /** In a profile's file: it holds all the settings, not only the playlist keys. */
    private const val COMPLETE = "settings_complete"

    private val _separate = MutableStateFlow(false)
    private var loaded = false

    fun separate(context: Context): StateFlow<Boolean> {
        load(context)
        return _separate.asStateFlow()
    }

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return
        _separate.value = state(context).getBoolean(KEY_SEPARATE, false)
        loaded = true
    }

    /**
     * On: every profile starts from the settings in use now. Off: the settings
     * in use now become everyone's, and the others are forgotten.
     */
    @Synchronized
    fun setSeparate(context: Context, on: Boolean) {
        follow(context)
        if (_separate.value == on) return
        val live = live(context).all
        for (profile in ProfileManager(context).profiles.value) {
            val stored = snapshot(context, profile.id)
            val editor = stored.edit()
            val unused = stored.all.isEmpty()
            stored.all.keys.filter { !isPlaylistKey(it) }.forEach(editor::remove)
            if (on) {
                for ((key, value) in live) {
                    // Favourites and the like stay the profile's own.
                    if (if (isPlaylistKey(key)) unused else isPersonal(key)) editor.putAny(key, value)
                }
            }
            if (on || !unused) editor.putBoolean(COMPLETE, on)
            editor.commit()
        }
        state(context).edit().putBoolean(KEY_SEPARATE, on).commit()
        _separate.value = on
    }

    /** Bring the active profile's settings in, if another's are there. */
    @Synchronized
    fun follow(context: Context) {
        load(context)
        val arriving = ProfileManager.requireActiveProfileId(context)
        val prefs = live(context)
        val leaving = prefs.getString(LIVE, null)
        if (leaving == arriving) return
        val editor = prefs.edit().putString(LIVE, arriving)
        if (leaving != null) {
            val separate = _separate.value
            val live = prefs.all
            // Put away first and for certain: the edit below is the only
            // other place these values are.
            val away = snapshot(context, leaving)
            away.edit().apply {
                val moving = live.filterKeys { moves(it, separate) }
                away.all.keys.filter { it != COMPLETE && moves(it, separate) && it !in moving }.forEach(::remove)
                moving.forEach { (key, value) -> putAny(key, value) }
                putBoolean(COMPLETE, separate)
            }.commit()

            val stored = snapshot(context, arriving).all
            val change = change(live, stored, separate && stored[COMPLETE] == true)
            change.remove.forEach(editor::remove)
            change.put.forEach { (key, value) -> editor.putAny(key, value) }
        }
        editor.apply()
    }

    class Change(val put: Map<String, Any?>, val remove: Set<String>)

    /**
     * What turns [live] into the profile whose file is [stored]. With nothing
     * stored the profile has not been used since the split, and carries on
     * from what is there. [settings]: move every personal setting, not only
     * the playlist keys.
     */
    internal fun change(live: Map<String, *>, stored: Map<String, *>, settings: Boolean): Change {
        if (stored.isEmpty()) return Change(emptyMap(), emptySet())
        val put = stored.filter { (key, value) -> key != COMPLETE && moves(key, settings) && live[key] != value }
        val remove = live.keys.filterTo(HashSet()) { moves(it, settings) && it !in stored }
        return Change(put, remove)
    }

    private fun moves(key: String, settings: Boolean) = isPlaylistKey(key) || (settings && isPersonal(key))

    /** Keys that go with a profile's playlists, whatever the switch says. */
    internal fun isPlaylistKey(key: String): Boolean =
        key == "library_playlist_order" || key == "favorite_playlists" || key.startsWith("playlist_track_sort_")

    /**
     * Whether a setting can differ between profiles. Everything can, except
     * what describes the device, its storage or what is happening right now.
     */
    internal fun isPersonal(key: String): Boolean =
        key !in SHARED && SHARED_PREFIXES.none { key.startsWith(it) }

    private val SHARED_PREFIXES = listOf(
        "last_song_", "last_music_tab", "last_video_tab", "sleep_timer_", "time_limit_",
        "cache_", "preload_", "festive_icon_",
    )

    private val SHARED = setOf(
        LIVE,
        // Once per install.
        "onboarding_completed", "load_local_songs_default_migrated", "dark_mode",
        // Where Koda is, not how it is set up. The mode must never move with
        // a profile: changing mode is what changes profile in ModeAccounts.
        "videos_enabled", "video_mode", "playback_shuffle", "playback_repeat_mode", "playback_speed",
        "playback_pitch_semitones", "video_repeat", "video_brightness", "video_playback_speed",
        // The device: its files, storage, launcher and background work.
        "load_local_songs", "excluded_folders", "scan_koda_music_folder", "manual_scan_enabled", "oem_fix_enabled",
        "private_downloads", "video_cache_enabled", "shorts_cache_enabled", "max_cache_size_mb",
        "playback_preload_enabled", "app_icon", "icon_before_christmas", "icon_style_before_christmas",
        "upload_notifications_enabled", "report_verbose_logs",
        // A promise about the whole app, so no switch may undo it.
        "local_only_mode",
    )

    // ---------------- Storage ----------------

    private fun live(context: Context): SharedPreferences =
        context.getSharedPreferences(ThemePreferences.PREFS_NAME, Context.MODE_PRIVATE)

    private fun state(context: Context): SharedPreferences =
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

    /** A profile's own settings, put away while another is active. */
    fun snapshot(context: Context, profileId: String): SharedPreferences =
        context.getSharedPreferences("${STATE_PREFS}_${ProfileManager.safeFileId(profileId)}", Context.MODE_PRIVATE)

    private fun SharedPreferences.Editor.putAny(key: String, value: Any?) {
        when (value) {
            is String -> putString(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Boolean -> putBoolean(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
}
