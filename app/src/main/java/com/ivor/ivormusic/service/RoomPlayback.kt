package com.ivor.ivormusic.service

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.cloud.HasOwnFiles
import com.ivor.ivormusic.cloud.RoomEntry
import com.ivor.ivormusic.cloud.RoomPlayer
import com.ivor.ivormusic.data.MusicQueueItem

/**
 * The music player as a room sees it ([CloudRoom]): what it says for a room
 * this device hosts, and what a room it follows has it do.
 *
 * It lives in MusicService so a room goes on with the app in the background,
 * and acts on the player itself rather than through a controller: the session's
 * commands are the listener's own, which a room takes first
 * ([CloudRoom.takes]). Every call is on the service's thread.
 *
 * While following, the timeline is the room's: the song on now and the shared
 * queue after it, under the queue rows' own ids, so the next songs are resolved
 * ahead as ever and go on without a gap.
 *
 * @param setSpeed the engine's speed, not kept as the listener's choice.
 * @param listenersSpeed the speed to go back to once out of the room.
 * @param settle drops an overlap under way: one song at a time in a room.
 * @param skip next or previous as the listener's own.
 * @param keepOrder has shuffle take the queue as it is when it comes back on.
 */
internal class RoomPlayback(
    private val player: () -> Player,
    private val setSpeed: (Float) -> Unit,
    private val listenersSpeed: () -> Float,
    private val settle: () -> Unit,
    private val skip: (forward: Boolean) -> Unit,
    private val keepOrder: () -> Unit,
) : RoomPlayer, HasOwnFiles {
    override val isVideo = false

    /** The listener's own repeat and shuffle while a room has the queue; null outside one. */
    private var modesBefore: Pair<Int, Boolean>? = null

    /** The queue is a room's: its repeat and shuffle are not the listener's choice to keep. */
    val isFollowing: Boolean get() = modesBefore != null

    /** True while the room moves this player, so its own seeks aren't taken for the listener's. */
    var isDriving = false
        private set

    private inline fun drive(body: () -> Unit) {
        isDriving = true
        try {
            body()
        } finally {
            isDriving = false
        }
    }

    override fun now(): RoomPlayer.Now? {
        val player = player()
        val entry = player.currentMediaItem?.entry() ?: return null
        val state = player.playbackState
        return RoomPlayer.Now(
            entry = entry,
            positionMs = player.currentPosition.coerceAtLeast(0),
            isPlaying = player.playWhenReady && (state == Player.STATE_READY || state == Player.STATE_BUFFERING),
            isBuffering = state == Player.STATE_BUFFERING,
        )
    }

    override fun isPlayingOwnFile(): Boolean = player().currentMediaItem != null && now() == null

    override fun upcoming(limit: Int): List<RoomEntry> {
        val player = player()
        return (player.currentMediaItemIndex + 1 until player.mediaItemCount)
            .asSequence()
            .mapNotNull { player.getMediaItemAt(it).entry() }
            .take(limit)
            .toList()
    }

    override fun roleChanged(role: CloudRoom.Role) {
        val player = player()
        settle()
        when (role) {
            CloudRoom.Role.MEMBER -> {
                if (modesBefore == null) modesBefore = player.repeatMode to player.shuffleModeEnabled
                // The room's order is the order.
                player.repeatMode = Player.REPEAT_MODE_OFF
                player.shuffleModeEnabled = false
                setSpeed(1f)
            }
            CloudRoom.Role.HOST -> {
                giveBackModes(player)
                setSpeed(1f)
            }
            CloudRoom.Role.NONE -> {
                giveBackModes(player)
                setSpeed(listenersSpeed())
            }
        }
    }

    private fun giveBackModes(player: Player) {
        val (repeat, shuffle) = modesBefore ?: return
        modesBefore = null
        player.repeatMode = repeat
        if (shuffle) {
            // On again for what they play next; what is left of the room's queue keeps its order.
            keepOrder()
            player.shuffleModeEnabled = true
        }
    }

    // MARK: Following

    override fun load(entry: RoomEntry, next: List<RoomEntry>, positionMs: Long, playing: Boolean): Unit = drive {
        val player = player()
        settle()
        setSpeed(1f)
        val at = (player.currentMediaItemIndex until minOf(player.mediaItemCount, player.currentMediaItemIndex + 2))
            .firstOrNull { it >= 0 && player.getMediaItemAt(it).mediaId == entry.item.youtubeId }
        if (at != null) {
            // Already here, and the next one probably resolved already.
            player.seekTo(at, positionMs)
            arrange(next)
        } else {
            val rows = (listOf(entry) + next).mapNotNull(::row)
            if (rows.firstOrNull()?.mediaId != entry.item.youtubeId) return
            player.setMediaItems(rows, 0, positionMs)
        }
        if (player.playbackState == Player.STATE_IDLE || at == null) player.prepare()
        player.playWhenReady = playing
    }

    override fun arrange(next: List<RoomEntry>) {
        val player = player()
        if (player.mediaItemCount == 0) return
        val from = player.currentMediaItemIndex + 1
        val here = (from until player.mediaItemCount).map(player::getMediaItemAt)
        if (here.map { it.queueItemId } == next.map { it.occurrence }) return
        // A row that stays keeps its item, resolved stream and all.
        val known = here.associateBy { it.queueItemId }
        val rows = next.mapNotNull { known[it.occurrence] ?: row(it) }
        // Only from the first row that differs, so a song added at the end
        // leaves the one about to play alone.
        var same = 0
        while (same < here.size && same < rows.size && here[same].queueItemId == rows[same].queueItemId) same++
        player.replaceMediaItems(from + same, player.mediaItemCount, rows.drop(same))
    }

    override fun setPlaying(playing: Boolean) {
        val player = player()
        if (playing && player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
        player.playWhenReady = playing
    }

    override fun clear() {
        player().stop()
        player().clearMediaItems()
    }

    override fun seekTo(positionMs: Long) = drive {
        val player = player()
        settle()
        val length = player.duration
        val end = if (length == C.TIME_UNSET || length <= 0) Long.MAX_VALUE else (length - 250).coerceAtLeast(0)
        player.seekTo(positionMs.coerceIn(0, end))
    }

    override fun setRate(permille: Int) = setSpeed((permille / 1000f).coerceIn(0.9f, 1.1f))

    // MARK: Hosting

    override fun skip(forward: Boolean) = skip.invoke(forward)

    override fun add(item: CloudLive.SendItem, playNext: Boolean): String? {
        val player = player()
        val song = item.toSong() ?: return null
        val row = MusicQueueItem(song = song)
        if (player.mediaItemCount == 0) return playNow(item)
        player.addMediaItem(if (playNext) player.currentMediaItemIndex + 1 else player.mediaItemCount, row.toPlaybackMediaItem())
        return row.id
    }

    override fun playNow(item: CloudLive.SendItem): String? {
        val player = player()
        val song = item.toSong() ?: return null
        val row = MusicQueueItem(song = song)
        settle()
        if (player.mediaItemCount == 0) {
            player.setMediaItem(row.toPlaybackMediaItem())
        } else {
            val at = player.currentMediaItemIndex + 1
            player.addMediaItem(at, row.toPlaybackMediaItem())
            player.seekTo(at, 0)
        }
        player.prepare()
        player.play()
        return row.id
    }

    override fun move(occurrence: String, upcomingIndex: Int) {
        val player = player()
        val from = indexOf(player, occurrence) ?: return
        val to = (player.currentMediaItemIndex + 1 + upcomingIndex).coerceIn(0, player.mediaItemCount - 1)
        if (from != to) player.moveMediaItem(from, to)
    }

    override fun remove(occurrence: String) {
        val player = player()
        val at = indexOf(player, occurrence) ?: return
        if (at != player.currentMediaItemIndex) player.removeMediaItem(at)
    }

    private fun indexOf(player: Player, occurrence: String): Int? =
        (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).queueItemId == occurrence }

    private fun MediaItem.entry(): RoomEntry? {
        val item = toQueueSong()?.let(CloudLive.SendItem::of) ?: return null
        // An upload playing as a song is one here: a room opens a "video" to watch it.
        return RoomEntry(queueItemId ?: return null, item.copy(kind = "song"))
    }

    private fun row(entry: RoomEntry): MediaItem? =
        entry.item.toSong()?.let { MusicQueueItem(id = entry.occurrence, song = it).toPlaybackMediaItem() }
}
