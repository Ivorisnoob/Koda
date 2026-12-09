package com.ivor.ivormusic.service

import android.os.SystemClock
import androidx.media3.common.Player
import com.ivor.ivormusic.data.LastFmListeningClock
import com.ivor.ivormusic.data.ListenBrainzRepository
import com.ivor.ivormusic.data.SongSource

/**
 * The ListenBrainz twin of [LastFmPlaybackTracker]: the same audible-time
 * clock, the same rules for what counts (non-live music with a title and an
 * artist, never an upload), sampled from the same main-thread player ticks.
 * Kept separate so each integration resets on its own switch and account.
 *
 * ListenBrainz documents the threshold as half the track or four minutes,
 * whichever is lower, which is exactly the rule [LastFmListeningClock] keeps.
 */
internal class ListenBrainzPlaybackTracker(
    private val repository: ListenBrainzRepository,
    private val monotonicMillis: () -> Long = SystemClock::elapsedRealtime,
    private val unixSeconds: () -> Long = { System.currentTimeMillis() / 1000 }
) {
    private val clock = LastFmListeningClock()
    private var announced: String? = null
    private var lastRetry = 0L
    private var identity = ""
    private var generation = -1

    fun reset() { clock.reset(); announced = null }

    /** A play another device handed over (Play here), until its occurrence plays here. */
    private var carried: com.ivor.ivormusic.cloud.CloudLive.CarriedPlay? = null

    /** The occurrence this device handed to another: not counted or scrobbled here. */
    private var handed: String? = null

    /** Counts [play]'s occurrence on from its heard time, scrobbling it only if it wasn't. */
    fun carryOn(play: com.ivor.ivormusic.cloud.CloudLive.CarriedPlay) { carried = play }

    /** Play here took the current play: whether it was scrobbled here. Not counted or scrobbled from now. */
    fun handOver(): Boolean {
        handed = clock.current
        return clock.hasSubmitted
    }

    /** The hand-over didn't happen and this device plays on: count it again. */
    fun keep() { handed = null }

    fun sample(player: Player) {
        val session = repository.state.value
        if (generation != repository.recordingGeneration) {
            reset(); generation = repository.recordingGeneration
        }
        if (!repository.canScrobble()) { reset(); return }
        if (identity != session.user) { reset(); identity = session.user }
        val item = player.currentMediaItem ?: run { reset(); return }
        val artist = item.mediaMetadata.artist?.toString().orEmpty().trim()
        val title = item.mediaMetadata.title?.toString().orEmpty().trim()
        if (artist.isBlank() || title.isBlank() || player.isCurrentMediaItemLive || item.isUpload) { reset(); return }
        val release = item.mediaMetadata.albumTitle?.toString().orEmpty().trim()
        val streamed = item.isStreamed
        val id = item.queueItemId ?: item.mediaId
        val elapsed = monotonicMillis()
        if (player.isPlaying && announced != id && !session.busy) {
            repository.nowPlaying(artist, title, release, player.duration, item.mediaId, streamed)
            announced = id
        }
        carried?.takeIf { it.occurrence == id && clock.current != id }?.let { play ->
            clock.carryOn(id, elapsed, play.heardMs, play.startedMs / 1000, play.scrobbled)
            carried = null
        }
        if (handed != null && handed != id) handed = null
        if (handed == id) return
        if (clock.sample(id, player.isPlaying, elapsed, unixSeconds(), player.duration)) {
            repository.enqueue(artist, title, release, player.duration, item.mediaId, streamed, clock.startedAt)
        }
        if (elapsed - lastRetry >= 300_000) {
            lastRetry = elapsed
            repository.syncPending()
        }
    }

    /**
     * Whether the song came from YouTube Music, so the listen can name the
     * service and link to it. A device file has no online home and says so
     * through its source; an item from an external controller carries none
     * of Koda's extras and is judged by its URI, as [toQueueSong] does.
     */
    private val androidx.media3.common.MediaItem.isStreamed: Boolean
        get() {
            val source = mediaMetadata.extras?.getString(MusicService.EXTRA_SONG_SOURCE)
            if (source != null) return source == SongSource.YOUTUBE.name
            val scheme = localConfiguration?.uri?.scheme
            return scheme != "content" && scheme != "file"
        }
}
