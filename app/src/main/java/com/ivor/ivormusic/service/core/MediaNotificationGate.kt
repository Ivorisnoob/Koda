package com.ivor.ivormusic.service.core

/**
 * Everything the media notification draws, and nothing it does not.
 *
 * Position is left out on purpose: the system draws the progress bar from the
 * session's playback state, which reaches it without a notification post.
 * The player is identified because a crossfade hands the session a different
 * engine, and the notification's actions have to be rebuilt against it.
 */
data class MediaNotificationState(
    val playerIdentity: Int,
    val mediaId: String?,
    val queueItemId: String?,
    val title: String?,
    val artist: String?,
    val album: String?,
    val artworkUri: String?,
    val playWhenReady: Boolean,
    val playbackState: Int,
    val suppressionReason: Int,
    val isPlaying: Boolean,
    val speed: Float,
    val canGoPrevious: Boolean,
    val canGoNext: Boolean,
    val canPlayPause: Boolean,
    val repeatMode: Int,
    val liked: Boolean,
    val promoted: Boolean,
)

/**
 * Lets a media notification be posted only when what it draws has changed.
 *
 * Media3 rebuilds the notification on every timeline change, and a timeline
 * change is any queue edit: each prefetched stream swapped into an upcoming
 * row, a shuffle order applied, a song added. Every rebuild is a fresh
 * `notify()` carrying the cover bitmap again, and apps that watch
 * notifications read each one as a new song or new artwork [verified October
 * 2026 against media3-session 1.11.0's MediaNotificationManager, which posts
 * without comparing]. The cover arriving after its bitmap loads is a separate
 * callback in Media3 and is never held back by this.
 *
 * And lets none be posted before playback is asked for. Opening Koda restores
 * the last queue, paused, and Media3 posts for any prepared player. The service
 * is not started by that, only bound, so a swipe from recents kills the process
 * with no `onTaskRemoved` and no `onDestroy`, and a notification posted by a
 * process outlives it: Koda opened and closed without a note played left its
 * notification behind [verified December 2026 against media3-session 1.11.2 and
 * Android 16's ActivityTaskSupervisor and NotificationManagerService].
 */
class MediaNotificationGate {
    private var last: MediaNotificationState? = null
    private var playbackAsked = false

    /**
     * Whether to post [state]: playback has been asked for, and it differs from
     * what was last posted. [foreground] is a request to start in the
     * foreground, which always goes through. Records what is posted.
     */
    fun shouldPost(state: MediaNotificationState, foreground: Boolean = false): Boolean {
        if (state.playWhenReady || foreground) playbackAsked = true
        if (!playbackAsked) return false
        if (state == last && !foreground) return false
        last = state
        return true
    }

    /** Forget what was posted, so the next request goes out whatever it holds. */
    fun reset() {
        last = null
    }
}
