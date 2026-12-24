package com.ivor.ivormusic.ui.video

import androidx.media3.common.Player
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.cloud.HasOwnFiles
import com.ivor.ivormusic.cloud.RoomEntry
import com.ivor.ivormusic.cloud.RoomPlayer
import com.ivor.ivormusic.data.LocalVideo
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoQueue
import com.ivor.ivormusic.data.toVideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/** A video as it travels: to a friend, to another device, into a room. */
fun VideoItem.toSendItem(): CloudLive.SendItem = CloudLive.SendItem(
    kind = "video",
    youtubeId = videoId,
    title = title,
    artist = channelName,
    artworkUrl = thumbnailUrl,
    durationMs = duration * 1000,
)

/** Whether friends can be sent it: a file on this phone, one opened from another app or a broadcast has nothing to share. */
val VideoItem.canTravel: Boolean
    get() = !isLive && !LocalVideo.isDeviceVideoId(videoId) && !videoId.startsWith("external:")

/** A sent video as the video player takes it; null for what isn't one song or video. */
fun CloudLive.SendItem.toVideo(): VideoItem? = toSong()?.toVideoItem()

/**
 * The video player as a room sees it ([CloudRoom]): watching together. The
 * music player's side is `service/RoomPlayback.kt`.
 *
 * The video queue holds plain videos, so its rows get their ids here: the ones
 * the room gave while following, and for a host ids made from the video itself,
 * which stay the same however the queue is arranged.
 */
internal class VideoRoomPlayback(private val host: Host) : RoomPlayer, HasOwnFiles {
    /** What [VideoPlayerViewModel] does for it. */
    interface Host {
        val player: Player?
        val current: StateFlow<VideoItem?>
        val queue: MutableStateFlow<VideoQueue?>
        val isLive: Boolean

        /** Still finding or opening the stream. */
        val isLoading: Boolean
        val hasFailed: Boolean
        fun start(video: VideoItem, positionMs: Long, playing: Boolean)
        fun seekExactly(positionMs: Long)
        fun skip(forward: Boolean)
        fun enqueue(video: VideoItem, playNext: Boolean)
        fun moveRow(from: Int, to: Int)
        fun removeRow(at: Int)

        /** Speed, loop and silence skipping as the room needs them, or the viewer's own again. */
        fun roomChanged(role: CloudRoom.Role)
    }

    override val isVideo = true

    /** The room's own ids for what follows the video on now, while following. */
    private var rows: List<RoomEntry> = emptyList()

    /** Where a video being opened will start, and whether it will play. */
    private var opening: Pair<Long, Boolean>? = null

    override fun now(): RoomPlayer.Now? {
        val video = host.current.value?.takeIf { it.canTravel } ?: return null
        if (host.isLive) return null
        val player = host.player
        val opening = opening?.takeIf { host.isLoading }
        if (opening == null) this.opening = null
        val state = player?.playbackState ?: Player.STATE_IDLE
        val isOpen = state == Player.STATE_READY || state == Player.STATE_BUFFERING
        return RoomPlayer.Now(
            entry = RoomEntry(rowId(video, 0), video.toSendItem()),
            positionMs = opening?.first ?: player?.currentPosition?.coerceAtLeast(0) ?: 0,
            isPlaying = opening?.second ?: (player?.playWhenReady == true && (isOpen || host.isLoading)),
            isBuffering = host.isLoading || state == Player.STATE_BUFFERING,
        )
    }

    override fun isPlayingOwnFile(): Boolean = host.current.value != null && now() == null

    private fun upcomingVideos(): List<VideoItem> {
        val queue = host.queue.value ?: return emptyList()
        return queue.videos.drop(queue.index + 1)
    }

    /** The id of the [nth] row holding [video], the same wherever it is moved. */
    private fun rowId(video: VideoItem, nth: Int): String =
        UUID.nameUUIDFromBytes("koda-room:${video.videoId}:$nth".toByteArray()).toString()

    private fun rowIds(videos: List<VideoItem>): List<String> {
        val seen = HashMap<String, Int>()
        host.current.value?.let { seen[it.videoId] = 1 }
        return videos.map { video ->
            val nth = seen[video.videoId] ?: 0
            seen[video.videoId] = nth + 1
            rowId(video, nth)
        }
    }

    override fun upcoming(limit: Int): List<RoomEntry> {
        val videos = upcomingVideos()
        return videos.zip(rowIds(videos)) { video, id -> video to id }
            .filter { it.first.canTravel }
            .take(limit)
            .map { (video, id) -> RoomEntry(id, video.toSendItem()) }
    }

    /** The room's id of the queue row at [index], as a follower's button needs it. */
    fun occurrenceAt(index: Int): String? {
        val current = host.queue.value?.index ?: return null
        return rows.getOrNull(index - current - 1)?.occurrence
    }

    override fun roleChanged(role: CloudRoom.Role) {
        if (role != CloudRoom.Role.MEMBER) {
            rows = emptyList()
            opening = null
        }
        host.roomChanged(role)
    }

    // MARK: Following

    override fun load(entry: RoomEntry, next: List<RoomEntry>, positionMs: Long, playing: Boolean) {
        val video = entry.item.toVideo() ?: return
        if (host.current.value?.videoId == video.videoId && !host.hasFailed && !host.isLoading) {
            host.seekExactly(positionMs)
            host.player?.playWhenReady = playing
        } else {
            opening = positionMs to playing
            host.start(video, positionMs, playing)
        }
        arrange(next)
    }

    override fun arrange(next: List<RoomEntry>) {
        rows = next
        val current = host.current.value ?: return
        val videos = next.mapNotNull { it.item.toVideo() }
        host.queue.value = if (videos.isEmpty()) null else VideoQueue.adHoc(current, videos)
    }

    override fun setPlaying(playing: Boolean) {
        host.player?.playWhenReady = playing
    }

    /** The player is closed by whoever put it away; nothing is left to empty here. */
    override fun clear() = Unit

    override fun seekTo(positionMs: Long) = host.seekExactly(positionMs)

    override fun setRate(permille: Int) {
        host.player?.setPlaybackSpeed((permille / 1000f).coerceIn(0.9f, 1.1f))
    }

    // MARK: Hosting

    override fun skip(forward: Boolean) = host.skip(forward)

    override fun add(item: CloudLive.SendItem, playNext: Boolean): String? {
        val video = item.toVideo() ?: return null
        host.enqueue(video, playNext)
        val videos = upcomingVideos()
        val at = if (playNext) videos.indexOfFirst { it.videoId == video.videoId } else videos.indexOfLast { it.videoId == video.videoId }
        return rowIds(videos).getOrNull(at)
    }

    override fun playNow(item: CloudLive.SendItem): String? {
        val video = item.toVideo() ?: return null
        host.start(video, 0, playing = true)
        return rowId(video, 0)
    }

    override fun move(occurrence: String, upcomingIndex: Int) {
        val queue = host.queue.value ?: return
        val from = rowOf(occurrence) ?: return
        host.moveRow(from, (queue.index + 1 + upcomingIndex).coerceIn(0, queue.videos.lastIndex))
    }

    override fun remove(occurrence: String) {
        rowOf(occurrence)?.let(host::removeRow)
    }

    private fun rowOf(occurrence: String): Int? {
        val queue = host.queue.value ?: return null
        val at = rowIds(upcomingVideos()).indexOf(occurrence)
        return if (at < 0) null else queue.index + 1 + at
    }
}
