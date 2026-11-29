package com.ivor.ivormusic.video.core

import kotlin.math.abs

/**
 * The wall-clock time, in epoch milliseconds, at which a video playing from
 * [positionMs] of [durationMs] at [speed] reaches its end, or null when there
 * is no end to show: the length is not known yet, or the video has finished.
 *
 * The time left is divided by the speed because that is how long it takes in
 * the room, not in the video: twenty minutes at 2x are over in ten.
 */
fun videoEndsAtMs(nowMs: Long, positionMs: Long, durationMs: Long, speed: Float): Long? {
    if (durationMs <= 0L) return null
    val remainingMs = durationMs - positionMs.coerceAtLeast(0L)
    if (remainingMs <= 0L) return null
    val rate = if (speed.isFinite() && speed > 0f) speed else 1f
    return nowMs + (remainingMs / rate).toLong()
}

/**
 * Milliseconds until the minute shown for [endsAtMs] next changes. A paused
 * video's end moves with the clock, so this is when the label has to be read
 * again, and nothing sooner.
 */
fun msUntilEndMinuteChanges(endsAtMs: Long): Long {
    val intoMinute = Math.floorMod(endsAtMs, MINUTE_MS)
    return MINUTE_MS - intoMinute
}

/**
 * Keeps the end time steady while a video plays normally.
 *
 * The end is recomputed from every position sample, and each sample is up to a
 * poll late, so the raw figure wobbles by a second or so. Near the turn of a
 * minute that wobble would flick the label between two minutes. Anything that
 * really moves the end - a seek, a skip, a speed change, a stall, time passing
 * while paused - moves it by more than [toleranceMs] and goes through at once.
 */
class VideoEndClockHold(private val toleranceMs: Long = DEFAULT_TOLERANCE_MS) {
    private var held: Long? = null

    /**
     * The end time to show, given the newest computed [candidate]. An [exact]
     * candidate - a paused video, whose figure has no poll in it - always goes
     * through.
     */
    fun update(candidate: Long?, exact: Boolean = false): Long? {
        val current = held
        if (exact || candidate == null || current == null || abs(candidate - current) > toleranceMs) {
            held = candidate
        }
        return held
    }

    companion object {
        const val DEFAULT_TOLERANCE_MS = 5_000L
    }
}

private const val MINUTE_MS = 60_000L
