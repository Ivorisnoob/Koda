package com.ivor.ivormusic.service

import androidx.media3.common.MediaItem

/**
 * A long queue on its way from the player screen to [MusicService].
 *
 * The two share a process, but a `MediaController` does not know that about
 * the rows it is given: `setMediaItems` packs every one into a `Bundle` and
 * the session unpacks every one again, all on the main thread. For a playlist
 * of two thousand songs that held up the player as it opened. The rows are
 * left here instead, already built, and `CMD_PLAY_HANDED_QUEUE` tells the
 * service to collect them.
 *
 * Only the newest queue is kept, and collecting it takes it away: a second
 * tap replaces the first rather than playing after it.
 */
internal object QueueHandover {
    class Rows(val items: List<MediaItem>, val startIndex: Int, val startPositionMs: Long, val play: Boolean)

    private var waiting: Rows? = null

    @Synchronized
    fun leave(rows: Rows) {
        waiting = rows
    }

    @Synchronized
    fun take(): Rows? = waiting.also { waiting = null }
}
