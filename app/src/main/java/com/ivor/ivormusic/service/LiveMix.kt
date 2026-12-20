package com.ivor.ivormusic.service

import android.os.SystemClock
import com.ivor.ivormusic.data.Song
import kotlinx.coroutines.flow.MutableStateFlow

/** Only the audible overlap. Preparation, manual crossfades and fallback are silent here. */
internal class LiveMix(val fromId: String, val target: Song, val style: TransitionStyle) {
    val repeating = fromId == target.id

    // Separate so a gain step invalidates drawing alone.
    val progress = MutableStateFlow(0f)
    val beatPhase = MutableStateFlow(1f)
}

internal val liveAutoMix = MutableStateFlow<LiveMix?>(null)

/**
 * A mix that has just handed the session over. The cover already shows the
 * next song by then, so the player must not animate the song change a second
 * time, and the outgoing song's artwork, still composed until the controller
 * reports the new item, must keep showing the cover it dissolved into rather
 * than flashing the old one back.
 */
internal class AutoMixArrival(val fromId: String, val target: Song, val atMs: Long) {
    fun freshAt(nowMs: Long) = nowMs - atMs < ARRIVAL_WINDOW_MS

    companion object {
        /** Long enough for the controller to report the new item and a song-change animation to have played. */
        const val ARRIVAL_WINDOW_MS = 1_500L
    }
}

internal val liveAutoMixArrival = MutableStateFlow<AutoMixArrival?>(null)

/** Whether [songId] has just arrived through an AutoMix, so its song change should not animate. */
internal fun arrivedByAutoMix(songId: String?): Boolean {
    val arrival = liveAutoMixArrival.value ?: return false
    return songId != null && arrival.target.id == songId && arrival.freshAt(SystemClock.uptimeMillis())
}

internal fun markAutoMixArrival(mix: LiveMix) {
    liveAutoMixArrival.value = AutoMixArrival(mix.fromId, mix.target, SystemClock.uptimeMillis())
}
