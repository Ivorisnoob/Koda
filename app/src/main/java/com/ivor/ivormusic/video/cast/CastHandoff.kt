package com.ivor.ivormusic.video.cast

import java.util.UUID

internal data class PlaybackPoint(val positionMs: Long, val play: Boolean)

/**
 * One media load, independent of how many times the route reconnects. The id
 * goes in MediaInfo.contentId, never a watch id or an expiring URL. Invalidate
 * the attempt before closing a session: even a retry of the same video is new.
 */
internal class CastHandoff {
    val id: String = UUID.randomUUID().toString()
    private var valid = true
    private var loadSucceeded = false
    private var ready = false
    private var returning = false
    var committed = false
        private set
    var point = PlaybackPoint(0, false)
        private set

    fun owns(contentId: String?) = valid && contentId == id

    fun acknowledge() {
        if (valid) loadSucceeded = true
    }

    fun observe(contentId: String?, event: ReceiverUpdate) {
        if (!committed) ready = owns(contentId) && event == ReceiverUpdate.PAUSED
    }

    /** Sample the phone *now*, after the network wait. Both acknowledgements are required. */
    fun commit(phone: PlaybackPoint): Boolean {
        if (!valid || committed || !loadSucceeded || !ready) return false
        point = phone
        committed = true
        return true
    }

    fun sample(contentId: String?, position: Long, playing: Boolean? = null) {
        if (!owns(contentId) || !committed || returning) return
        point = PlaybackPoint(position.takeIf { it >= 0 } ?: point.positionMs, playing ?: point.play)
    }

    fun beginReturn(contentId: String?): Boolean {
        if (!owns(contentId) || returning || !committed) return false
        returning = true
        return true
    }

    /** No confirmed stop means no automatic playback on the phone. */
    fun finish(stopped: Boolean = false, completed: Boolean = false): PlaybackPoint? {
        if (!valid) return null
        valid = false
        if (!committed) return null
        return if (completed) PlaybackPoint(0, false)
        else point.copy(play = returning && stopped && point.play)
    }
}
