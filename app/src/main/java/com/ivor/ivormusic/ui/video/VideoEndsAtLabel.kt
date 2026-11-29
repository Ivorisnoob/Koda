package com.ivor.ivormusic.ui.video

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R
import com.ivor.ivormusic.video.core.VideoEndClockHold
import com.ivor.ivormusic.video.core.msUntilEndMinuteChanges
import com.ivor.ivormusic.video.core.videoEndsAtMs
import kotlinx.coroutines.delay
import java.util.Date

/**
 * "Ends at 22:41": the time on the phone's clock when the video will finish,
 * in the phone's own 12 or 24-hour format, or null when there is nothing to
 * show (switched off, a live stream, or a length not known yet).
 *
 * While the video plays the label is recomputed from each position sample,
 * which is what makes a seek, a skip or a speed change show at once; the hold
 * keeps the poll's jitter from flicking it between two minutes. While it is
 * paused or stalled nothing else recomposes, but the end still moves with the
 * clock, so a timer wakes the label exactly when its minute turns.
 */
@Composable
internal fun rememberVideoEndsAtLabel(
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    isPlaying: Boolean,
    isLive: Boolean,
    enabled: Boolean,
): String? {
    val context = LocalContext.current
    val hold = remember { VideoEndClockHold() }
    // Written by the paused timer below; reading it is what recomposes the label then.
    var pausedClockMs by remember { mutableLongStateOf(0L) }
    val active = enabled && !isLive && durationMs > 0L

    LaunchedEffect(active, isPlaying, positionMs, durationMs, playbackSpeed) {
        if (!active || isPlaying) return@LaunchedEffect
        while (true) {
            val endsAt = videoEndsAtMs(
                System.currentTimeMillis(), positionMs, durationMs, playbackSpeed
            ) ?: break
            // A little past the turn, so the read lands in the new minute.
            delay(msUntilEndMinuteChanges(endsAt) + END_TICK_SLACK_MS)
            pausedClockMs = System.currentTimeMillis()
        }
    }

    val nowMs = maxOf(pausedClockMs, System.currentTimeMillis())
    val candidate = if (active) {
        videoEndsAtMs(nowMs, positionMs, durationMs, playbackSpeed)
    } else {
        null
    }
    // Paused, the figure is exact and moves only with the clock, so it goes
    // straight through; the hold is for the wobble of a playing video.
    val endsAt = hold.update(candidate, exact = !isPlaying)
    val minute = endsAt?.div(MINUTE_MS)
    val use24Hour = DateFormat.is24HourFormat(context)
    val time = remember(minute, use24Hour) {
        minute?.let { DateFormat.getTimeFormat(context).format(Date(it * MINUTE_MS)) }
    } ?: return null
    return stringResource(R.string.vp_ends_at, time)
}

private const val MINUTE_MS = 60_000L
private const val END_TICK_SLACK_MS = 50L
