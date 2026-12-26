package com.ivor.ivormusic.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One profile for music and another for videos (#421).
 *
 * Changing mode makes an ordinary profile switch, through [AccountSwitcher],
 * so everything that already follows a switch follows this one. Switching by
 * hand while this is on changes the profile of the mode Koda is in
 * ([adoptActive]); otherwise the next change of mode would quietly undo it.
 *
 * Music can go on playing in video mode, under the video profile. What that
 * music does still belongs to the music profile, so listening history, likes
 * and the report to YouTube go by [musicProfileId] rather than by whichever
 * profile is active.
 */
object ModeAccounts {
    const val PREFS_NAME = "mode_accounts"
    const val KEY_ENABLED = "enabled"
    const val KEY_MUSIC = "music"
    const val KEY_VIDEO = "video"

    data class State(val enabled: Boolean = false, val music: String? = null, val video: String? = null)

    private val _state = MutableStateFlow(State())

    @Volatile
    private var loaded = false

    fun state(context: Context): StateFlow<State> {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                val prefs = prefs(context)
                _state.value = State(
                    prefs.getBoolean(KEY_ENABLED, false),
                    prefs.getString(KEY_MUSIC, null),
                    prefs.getString(KEY_VIDEO, null),
                )
                loaded = true
            }
        }
        return _state.asStateFlow()
    }

    /** The profile music belongs to: the one chosen for it, or the active one. */
    fun musicProfileId(context: Context): String =
        state(context).value.takeIf { it.enabled }?.music
            ?.takeIf { ProfileManager(context).get(it) != null }
            ?: ProfileManager.requireActiveProfileId(context)

    /** Whether videos have a profile of their own and another one is active. */
    fun videosUseAnotherProfile(context: Context): Boolean {
        val video = state(context).value.takeIf { it.enabled }?.video ?: return false
        return video != ProfileManager.requireActiveProfileId(context) &&
            ProfileManager(context).get(video) != null
    }

    fun setEnabled(context: Context, on: Boolean) {
        val active = ProfileManager.requireActiveProfileId(context)
        save(context, State(on, active.takeIf { on }, active.takeIf { on }))
        LikedSongsRepository.reloadForActiveProfile(context)
    }

    /** Use [profileId] in one mode; at once, when that is the mode Koda is in. */
    fun choose(context: Context, video: Boolean, profileId: String) {
        val now = state(context).value
        save(context, if (video) now.copy(video = profileId) else now.copy(music = profileId))
        if (isVideoMode(context) == video) AccountSwitcher(context).switchTo(profileId)
        LikedSongsRepository.reloadForActiveProfile(context)
    }

    /** The mode has just changed and is stored. */
    fun modeChanged(context: Context, video: Boolean) {
        val now = state(context).value
        if (!now.enabled) return
        val wanted = (if (video) now.video else now.music)?.takeIf { ProfileManager(context).get(it) != null }
        if (wanted == null) adoptActive(context) // Its profile was removed.
        else AccountSwitcher(context).switchTo(wanted)
    }

    /** The active profile has just changed: it is this mode's from now on. */
    fun adoptActive(context: Context) {
        val now = state(context).value
        if (!now.enabled) return
        val active = ProfileManager.requireActiveProfileId(context)
        val next = if (isVideoMode(context)) now.copy(video = active) else now.copy(music = active)
        if (next != now) save(context, next)
    }

    private fun isVideoMode(context: Context) = ThemePreferences.isVideoMode(context)

    private fun save(context: Context, state: State) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, state.enabled)
            .putString(KEY_MUSIC, state.music)
            .putString(KEY_VIDEO, state.video)
            .apply()
        loaded = true
        _state.value = state
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
