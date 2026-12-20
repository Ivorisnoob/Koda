package com.ivor.ivormusic.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.ivor.ivormusic.service.automix.MixAnalysisStore
import com.ivor.ivormusic.service.automix.MixPlan
import com.ivor.ivormusic.service.automix.MixPlanner
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Starts the overlap into the next song when the playing one reaches its cue:
 * the handover AutoMix plans from both songs' measurements, or a plain
 * crossfade of the user's length.
 *
 * AutoMix follows Koda for iPhone and Mac (`Player.planAutoMix` /
 * `startAutoMix`): the plan comes from [MixPlanner] once both songs are
 * measured; until then, or when the outgoing song is too short to mix, a
 * plain crossfade of the user's length stands in, and only for a song longer
 * than twice that plus ten seconds. Album tracks in order play gapless. A
 * plan whose cue has already gone by (a seek past it, measurements that came
 * late) is not started late: the plain crossfade takes its place.
 *
 * Runs while music plays, at [POLL_MS] rather than off the one-second progress
 * loop, which is too coarse to place the start of a fade. Manual skips do not
 * come through here.
 *
 * Main-thread owned.
 *
 * @param prefetch asked for when the next song has no stream yet.
 */
@UnstableApi
internal class AutomaticCrossfades(
    private val scope: CoroutineScope,
    private val engine: () -> CrossfadeEngine,
    private val analyses: () -> MixAnalysisStore,
    private val settings: () -> Settings,
    private val prefetch: () -> Unit,
) {
    /** What the decision reads, taken fresh on every poll. */
    data class Settings(
        val crossfade: Boolean,
        val autoMix: Boolean,
        val crossfadeDurationMs: Long,
        val playbackSpeed: Float,
        /** The sleep timer wants this song to be the last. */
        val stopAtEndOfSong: Boolean,
    )

    private var job: Job? = null

    /**
     * The outgoing and incoming occurrences of the last overlap started or
     * tried. A failed standby should not reopen its source every poll: that
     * pair advances normally, and a seek, mode change, new source or new queue
     * occurrence allows another attempt.
     */
    private var attempt: Pair<MediaItem, MediaItem>? = null

    /** The plan for the current pair, made once rather than every poll. */
    private var planned: Planned? = null

    private class Planned(
        val outgoing: MediaItem,
        val incoming: MediaItem,
        val durationMs: Long,
        val loop: Boolean,
        val plan: MixPlan?,
        /** Why there is no plan, for the log. */
        val missing: String?,
    )

    /** Allow the current pair another attempt, and plan it afresh. */
    fun forgetAttempt() {
        attempt = null
        planned = null
    }

    fun start() {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                delay(POLL_MS)
                poll()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private fun poll() {
        val settings = settings()
        val engine = engine()
        if (!settings.crossfade || engine.isFading) return
        // A beat-locked mix that started late was dropped rather than played
        // off the beat. Its pair may try again: past its cue, the plain
        // crossfade stands in (as on iOS) instead of the song simply ending.
        if (engine.takeMissedCue()) attempt = null
        val current = engine.active
        if (!current.isPlaying) return
        // Media3's next index is for a manual Next, which ignores Repeat
        // One. Only an automatic mix can deliberately target this occurrence.
        val loop = current.repeatMode == Player.REPEAT_MODE_ONE
        if (loop && !settings.autoMix) return
        // Starting the next song would be the app arguing with the sleep timer.
        if (settings.stopAtEndOfSong) return
        if (!loop && !current.hasNextMediaItem()) return

        val duration = current.duration
        if (duration <= 0) return
        val remaining = duration - current.currentPosition
        if (remaining <= 0) return

        val nextIndex = if (loop) current.currentMediaItemIndex else current.nextMediaItemIndex
        if (nextIndex !in 0 until current.mediaItemCount) return
        val nextItem = current.getMediaItemAt(nextIndex)
        val outgoingItem = current.currentMediaItem ?: return
        val alreadyAttempted = attempt?.let { (oldOutgoing, oldIncoming) ->
            oldOutgoing.isSameQueueItemAs(outgoingItem) &&
                oldIncoming.isSameQueueItemAs(nextItem) &&
                oldIncoming.localConfiguration?.uri == nextItem.localConfiguration?.uri
        } == true
        if (alreadyAttempted) return
        // An unresolved item has no stream to fade in. Let the normal
        // advance happen only as the degraded path; normally this
        // proactively resolves the real playback-order successor long
        // before the transition window.
        val nextUri = nextItem.localConfiguration?.uri
        if (nextUri == null || nextUri.toString().startsWith(MusicStreamResolver.PLACEHOLDER_PREFIX)) {
            if (!loop) prefetch()
            return
        }

        if (settings.autoMix) {
            autoMix(current, outgoingItem, nextItem, nextIndex, duration, remaining, settings, loop)
        } else {
            plainCrossfade(outgoingItem, nextItem, nextIndex, remaining, settings.crossfadeDurationMs, reason = null)
        }
    }

    private fun autoMix(
        current: Player,
        outgoingItem: MediaItem,
        nextItem: MediaItem,
        nextIndex: Int,
        duration: Long,
        remaining: Long,
        settings: Settings,
        loop: Boolean,
    ) {
        val planned = planFor(current, outgoingItem, nextItem, duration, loop)
        val plan = planned.plan
        if (plan == null) {
            // Until the plan is ready a plain crossfade stands in (as on iOS).
            // Under Repeat One a missed self-mix loops natively instead.
            if (loop) return
            plainCrossfade(outgoingItem, nextItem, nextIndex, remaining, settings.crossfadeDurationMs, planned.missing)
            return
        }
        // Neighbouring album tracks keep their own gap: Media3 advances gaplessly.
        if (plan.style == MixPlan.Style.GAPLESS || plan.overlap <= 0) return

        val cueRemainingMs = (duration - plan.cue * 1000).toLong()
        val overlapMs = (plan.overlap * 1000).toLong()
        if (cueRemainingMs <= 0 || overlapMs <= 0) return
        if (remaining < cueRemainingMs) {
            // The cue has gone by. Started late, the moves would land off the
            // music; the plain crossfade takes its place this time.
            if (loop) return
            plainCrossfade(
                outgoingItem, nextItem, nextIndex, remaining, settings.crossfadeDurationMs,
                "plan came after its cue (${(remaining / 1000.0)} s left, cue at ${cueRemainingMs / 1000.0} s)",
            )
            return
        }
        if (remaining > cueRemainingMs + MIX_PREPARE_LEAD_MS) return

        val beat = plan.firstBeat?.let { first ->
            val period = plan.beatPeriod ?: return@let null
            TransitionPlan.Beat(
                offsetMs = (plan.incomingTime(first) * 1000).toLong().coerceAtLeast(0L),
                periodMs = (period * plan.rate * 1000).toFloat(),
            )
        }
        val started = engine().startTransition(
            nextItem = nextItem,
            durationMs = overlapMs,
            targetIndex = nextIndex,
            incomingStartMs = (plan.inStart * 1000).toLong(),
            incomingSpeed = plan.rate.toFloat(),
            startAtRemainingMs = cueRemainingMs,
            style = plan.style.presentation(),
            autoMix = true,
            repeatOne = loop,
            beat = beat,
            automation = CrossfadeEngine.Moves(plan.outgoing, plan.incoming),
            strictCue = plan.firstBeat != null,
        )
        if (!started) return
        attempt = outgoingItem to nextItem
        KLog.d(
            TAG,
            "start ${outgoingItem.title()} -> ${nextItem.title()}: ${plan.summary}"
        )
    }

    /**
     * A crossfade of the user's length at the very end. Under AutoMix it is
     * the stand-in for a missing plan, and a short song keeps most of itself
     * unfaded, as on iOS.
     */
    private fun plainCrossfade(
        outgoingItem: MediaItem,
        nextItem: MediaItem,
        nextIndex: Int,
        remaining: Long,
        crossfadeMs: Long,
        reason: String?,
    ) {
        val engine = engine()
        val duration = engine.active.duration
        if (reason != null && duration <= crossfadeMs * 2 + SHORT_SONG_MARGIN_MS) return
        if (remaining > crossfadeMs + PREPARE_LEAD_MS) return
        val started = engine.startTransition(
            nextItem = nextItem,
            durationMs = crossfadeMs,
            targetIndex = nextIndex,
            startAtRemainingMs = crossfadeMs,
        )
        if (!started) return
        attempt = outgoingItem to nextItem
        if (reason != null) {
            KLog.d(TAG, "no plan for ${outgoingItem.title()} -> ${nextItem.title()} ($reason): plain ${crossfadeMs / 1000.0} s crossfade")
        } else {
            KLog.d(TAG, "Crossfade: ${crossfadeMs}ms into ${nextItem.mediaId}")
        }
    }

    private fun planFor(
        current: Player,
        outgoingItem: MediaItem,
        nextItem: MediaItem,
        duration: Long,
        loop: Boolean,
    ): Planned {
        planned?.let {
            if (it.outgoing.isSameQueueItemAs(outgoingItem) && it.incoming.isSameQueueItemAs(nextItem) &&
                it.durationMs == duration && it.loop == loop && it.plan != null
            ) return it
        }
        val store = analyses()
        val a = store.peek(outgoingItem.mediaId)
        val b = if (loop) a else store.peek(nextItem.mediaId)
        val made = when {
            a == null || b == null -> Planned(
                outgoingItem, nextItem, duration, loop, null,
                "not measured yet: " + listOfNotNull(
                    if (a == null) outgoingItem.title() else null,
                    if (b == null && !loop) nextItem.title() else null,
                ).joinToString(", "),
            )
            else -> {
                val sameAlbum = !loop && !current.shuffleModeEnabled &&
                    outgoingItem.mediaId != nextItem.mediaId &&
                    outgoingItem.mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
                        ?.let { album -> album == nextItem.mediaMetadata.albumTitle?.toString() } == true
                val plan = MixPlanner.plan(
                    a, b,
                    MixPlanner.Context(outgoingEnd = duration / 1000.0, albumNeighbours = sameAlbum),
                )
                if (plan != null) {
                    KLog.d(TAG, "plan ${outgoingItem.title()} -> ${nextItem.title()}: ${plan.summary}")
                }
                Planned(outgoingItem, nextItem, duration, loop, plan, if (plan == null) "too short to mix" else null)
            }
        }
        planned = made
        return made
    }

    private fun MediaItem.title(): String = mediaMetadata.title?.toString() ?: mediaId

    /** How the player screen names the handover while it plays. */
    private fun MixPlan.Style.presentation(): TransitionStyle = when (this) {
        MixPlan.Style.BEAT_MATCH -> TransitionStyle.BASS_SWAP
        MixPlan.Style.FADE_RIDE -> TransitionStyle.FADE_RIDE
        MixPlan.Style.FILTER_BLEND -> TransitionStyle.FILTER_BLEND
        MixPlan.Style.QUICK_BLEND, MixPlan.Style.GAPLESS -> TransitionStyle.BLEND
    }

    private companion object {
        const val TAG = "AutoMix"

        /**
         * How often the watcher checks whether the outgoing track has reached
         * its cue. Fine enough to place the start of a fade, which the
         * one-second progress tick never was.
         */
        const val POLL_MS = 200L

        /** How far ahead of its cue an overlap is prepared: the next song loads and waits at its entry. */
        const val PREPARE_LEAD_MS = 1_500L

        /**
         * A mix's next song loads this far ahead and waits at its entry, so a
         * slow stream or decoder start cannot make a beat-locked cue late.
         */
        const val MIX_PREPARE_LEAD_MS = 8_000L

        /** A plain crossfade needs a song longer than twice its length plus this. */
        const val SHORT_SONG_MARGIN_MS = 10_000L
    }
}
