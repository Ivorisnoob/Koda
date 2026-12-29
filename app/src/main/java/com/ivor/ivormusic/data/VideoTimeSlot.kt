package com.ivor.ivormusic.data

/** "How long have you got?" on video Home. Lengths in seconds, a little loose, as people are. */
enum class VideoTimeSlot(private val seconds: LongRange?) {
    ANY(null),
    TEN_MINUTES(60L..11 * 60L),
    HALF_HOUR(11 * 60L + 1..33 * 60L),
    EVENING(33 * 60L + 1..Long.MAX_VALUE);

    /** Whether [video] fits. A live stream has no end, and an unknown length is no promise. */
    fun fits(video: VideoItem): Boolean =
        seconds == null || (!video.isLive && video.duration in seconds)
}
