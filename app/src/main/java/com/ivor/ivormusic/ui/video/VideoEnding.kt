package com.ivor.ivormusic.ui.video

/**
 * A video that has finished and is still on screen. What follows it is not
 * kept here: the queue and the related list can change while this is up, so
 * both the screen and the countdown's end ask them again.
 */
data class VideoEnding(
    /** The next video starts by itself when this runs out; null when it waits for a tap. */
    val countdown: Countdown? = null,
) {
    /** Both in elapsedRealtime, so rotating or going fullscreen does not restart it. */
    data class Countdown(val endsAtMs: Long, val lengthMs: Long) {
        fun leftMs(nowMs: Long): Long = (endsAtMs - nowMs).coerceIn(0L, lengthMs)

        /** Rounded up: 8 for the whole first second, and 0 only once it is over. */
        fun secondsLeft(nowMs: Long): Int = ((leftMs(nowMs) + 999L) / 1000L).toInt()

        fun fractionLeft(nowMs: Long): Float =
            if (lengthMs <= 0L) 0f else leftMs(nowMs).toFloat() / lengthMs
    }

    companion object {
        const val COUNTDOWN_MS = 8_000L

        /**
         * Whether the next video waits for the countdown or starts at once.
         * It only waits where someone can see it and stop it. Collapsed, in PiP
         * or with the screen off, a pause would be silence nobody asked for,
         * and with the screen off the phone may sleep through the wait.
         */
        fun waitsForCountdown(
            isExpanded: Boolean,
            isInPipMode: Boolean,
            isInBackground: Boolean,
            isLive: Boolean,
        ): Boolean = isExpanded && !isInPipMode && !isInBackground && !isLive
    }
}
