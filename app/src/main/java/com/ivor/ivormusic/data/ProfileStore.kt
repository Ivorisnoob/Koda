package com.ivor.ivormusic.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What a per-profile store holds in memory: each profile's value as last read
 * or written, and a flow of the one on screen.
 *
 * A write names the profile it is for ([put]), so one that began before an
 * account switch still lands where it started, and Koda Cloud can go on
 * syncing the account it opened while another is being looked at. Only the
 * profile being shown reaches [shown].
 */
internal class ProfileStore<T>(private val empty: T) {
    private val held = HashMap<String, T>()
    private val _shown = MutableStateFlow(empty)

    /** The value of the profile last given to [show]. */
    val shown: StateFlow<T> = _shown.asStateFlow()

    private var shownId: String? = null

    init {
        synchronized(stores) { stores += this }
    }

    /** Put [profileId]'s value on screen, reading it if nothing has yet. */
    @Synchronized
    fun show(profileId: String, read: () -> T) {
        if (shownId == profileId) return
        val value = held.getOrPut(profileId, read)
        shownId = profileId
        _shown.value = value
    }

    /** [profileId]'s value, on screen or not. */
    @Synchronized
    fun of(profileId: String, read: () -> T): T = held.getOrPut(profileId, read)

    @Synchronized
    fun put(profileId: String, value: T) {
        held[profileId] = value
        if (shownId == profileId) _shown.value = value
    }

    @Synchronized
    private fun drop(profileId: String) {
        if (shownId != profileId) held.remove(profileId)
    }

    companion object {
        private val stores = ArrayList<ProfileStore<*>>()

        /**
         * [profileId]'s data was just written underneath the stores (a new
         * profile's copy): anything read before that is out of date, and the
         * next write would put it back over the copy.
         */
        fun forget(profileId: String) {
            synchronized(stores) { stores.toList() }.forEach { it.drop(profileId) }
        }
    }
}
