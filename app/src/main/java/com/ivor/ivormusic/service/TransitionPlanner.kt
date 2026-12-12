package com.ivor.ivormusic.service

import com.ivor.ivormusic.data.AudioProfile

/**
 * How two tracks are handed over during an overlap. One move for every pair
 * was the giveaway that a machine was mixing; which one fits is decided by
 * what the planner knows about the pair.
 */
enum class TransitionStyle {
    /** An equal-power fade, with the outgoing track's bass eased out when the keys call for it. */
    BLEND,

    /** Leave the recorded decay alone until its last stretch. */
    FADE_RIDE,

    /** Soften the high end of a short ringing tail as the next song enters. */
    FILTER_BLEND,

    /**
     * A long beat-matched blend in which the low end changes hands at the
     * midpoint, so there are never two basslines at once.
     */
    BASS_SWAP,

    /**
     * For two tempos that cannot be matched: the outgoing track is cut loose
     * into its own echo, and the new song comes in under the repeats.
     */
    ECHO_OUT,
}

/**
 * Leave a real body between successive loops, even after skipping a silent
 * lead-in, accelerating the incoming deck and preparing the next overlap.
 * Like iKoda, exclude short recordings from self-mixing.
 */
internal fun safeLoop(duration: Long, lead: Long, overlap: Long, intro: Long): Boolean =
    duration > 20_000L && overlap in 1L..duration / 4 &&
        lead in overlap..duration && intro in 0L..duration / 4 &&
        duration - lead - intro > overlap * 1.1 + 3_000L

/** A conservative, explainable decision for one automatic track change. */
data class TransitionPlan(
    val overlapMs: Long,
    val incomingStartMs: Long,
    val reason: Reason,
    val incomingSpeed: Float = 1f,
    val filterSweepStrength: Float = 0f,
    val harmonicMatch: HarmonicMatch = HarmonicMatch.UNKNOWN,
    /** Wall-clock delay from overlap start to the incoming downbeat. */
    val incomingDownbeatDelayMs: Long = 0L,
    /**
     * How far before the track's end the transition may be prepared and held
     * ready, when that distance is larger than [overlapMs]. Only the silence
     * skip sets this: the engine waits out the dead air, then runs a normal
     * length fade at the point the music actually stopped.
     */
    val prepareLeadMs: Long = 0L,
    val style: TransitionStyle = TransitionStyle.BLEND,
    /** The echo's repeat time, for [TransitionStyle.ECHO_OUT]. */
    val echoDelayMs: Int = 0,
    val beat: Beat? = null,
) {
    /** On the incoming source clock, so a tempo change also moves the pulse. */
    data class Beat(val offsetMs: Long, val periodMs: Float) {
        fun phase(positionMs: Long): Float {
            if (positionMs < offsetMs) return 1f
            return ((positionMs - offsetMs) % periodMs) / periodMs
        }
    }

    val shouldOverlap: Boolean get() = overlapMs > 0L

    val effectivePrepareLeadMs: Long
        get() = if (prepareLeadMs > overlapMs) prepareLeadMs else overlapMs

    // A seek or late profile can land past the musical cue. Never start a
    // stretched or filtered transition off its grid. Re-arm at the very end.
    internal fun atRemaining(remainingMs: Long): TransitionPlan {
        if (!shouldOverlap || reason == Reason.SILENCE_SKIP ||
            remainingMs >= effectivePrepareLeadMs
        ) return this
        return TransitionPlan(minOf(3_000L, overlapMs), 0L, Reason.FALLBACK)
    }

    enum class Reason {
        FALLBACK,
        OUTRO_BOUNDARY,
        PHRASE_BOUNDARY,
        NATURAL_FADE,
        ABRUPT_END,
        PRESERVE_ABRUPT_END,
        SILENCE_SKIP,
        TEMPO_MISMATCH,
        PRESERVE_ALBUM,
        SHORT_TRACK,
    }

    enum class HarmonicMatch { COMPATIBLE, NEUTRAL, CLASH, UNKNOWN }
}

/**
 * Turns cached audio measurements into safe transition parameters.
 *
 * This intentionally refuses to be clever when a measurement is absent or
 * ambiguous. A plain equal-power fade is already good; analysis only gets to
 * replace it when the signal describes an obvious musical boundary.
 */
object TransitionPlanner {

    fun plan(
        fallbackOverlapMs: Long,
        maximumOverlapMs: Long = fallbackOverlapMs,
        outgoing: AudioProfile?,
        incoming: AudioProfile?,
        outgoingDurationMs: Long = 0L,
        preserveAbruptEnding: Boolean = false,
        preserveAlbumSequence: Boolean = false,
        incomingDurationMs: Long = incoming?.durationMs ?: 0L,
        /**
         * The user's playback rate. Tempo matching is unaffected by it - both
         * tracks are sped by the same factor, so their ratio is what it always
         * was - but [incomingCue] converts a distance on the source timeline
         * into a wall-clock delay, and that conversion is wrong by this factor
         * if it assumes the recorded speed.
         */
        baseSpeed: Float = 1f,
    ): TransitionPlan {
        val fallback = fallbackOverlapMs.coerceIn(MIN_OVERLAP_MS, MAX_OVERLAP_MS)
        var maximum = maximumOverlapMs.coerceIn(fallback, MAX_OVERLAP_MS)
        // Do not consume most of an interlude or a short incoming track.
        if (outgoingDurationMs > 0L) maximum = minOf(maximum, outgoingDurationMs / 4L)
        if (incomingDurationMs > 0L) maximum = minOf(maximum, incomingDurationMs / 4L)
        if (maximum < MIN_OVERLAP_MS) {
            return TransitionPlan(0L, 0L, TransitionPlan.Reason.SHORT_TRACK)
        }
        if (preserveAlbumSequence) {
            return TransitionPlan(0L, 0L, TransitionPlan.Reason.PRESERVE_ALBUM)
        }
        val silenceStart = (incoming?.leadInSilenceMs
            ?.minus(ATTACK_GUARD_MS)
            ?.coerceIn(0L, MAX_LEAD_IN_SKIP_MS)
            ?: 0L).coerceAtMost(
                if (incomingDurationMs > 0L) incomingDurationMs / 4L else MAX_LEAD_IN_SKIP_MS
            )
        val tempo = tempoMatch(outgoing, incoming)
        val harmonic = harmonicMatch(outgoing, incoming)
        val alignBars = (outgoing?.outroDownbeatConfidence ?: 0f) in MIN_GRID_CONFIDENCE..1f &&
            (incoming?.downbeatConfidence ?: 0f) in MIN_GRID_CONFIDENCE..1f
        val filterStrength = if (!tempo.compatible) 0f else when (harmonic) {
            TransitionPlan.HarmonicMatch.COMPATIBLE -> 0.3f
            TransitionPlan.HarmonicMatch.NEUTRAL -> 0.45f
            TransitionPlan.HarmonicMatch.CLASH -> 0.8f
            TransitionPlan.HarmonicMatch.UNKNOWN -> 0f
        }

        /**
         * @param startLeadMs where the outgoing track's ending begins, when
         *   that is further from the end than the overlap is long. The mix
         *   then starts there and the track is left once the overlap is over,
         *   with its outro unplayed - see [MAX_EARLY_EXIT_MS].
         */
        fun result(
            overlap: Long,
            reason: TransitionPlan.Reason,
            startLeadMs: Long = 0L,
        ): TransitionPlan {
            val harmonicallySafe = minOf(maximum, if (harmonic == TransitionPlan.HarmonicMatch.CLASH) {
                minOf(overlap, CLASH_MAX_OVERLAP_MS)
            } else overlap)
            // Beat snapping must never undo a reason-specific safety cap. A
            // natural fade stays at one second and a key clash stays at three.
            val ruleMaximum = minOf(maximum, harmonicallySafe)
            val canProcess = reason != TransitionPlan.Reason.FALLBACK &&
                tempo.compatible && harmonicallySafe > NATURAL_FADE_OVERLAP_MS
            // Leaving early is for a real mix only: both songs on one beat and
            // in keys that sit together. Anything less keeps the whole ending.
            val earlyExitCap = if (outgoingDurationMs > 0L) {
                minOf(MAX_EARLY_EXIT_MS, outgoingDurationMs / 4L)
            } else MAX_EARLY_EXIT_MS
            val leavesEarly = canProcess &&
                harmonic != TransitionPlan.HarmonicMatch.CLASH &&
                minOf(startLeadMs, earlyExitCap) > harmonicallySafe
            val requestedLead = if (leavesEarly) minOf(startLeadMs, earlyExitCap) else harmonicallySafe
            val cue = incomingCue(
                incoming,
                silenceStart,
                baseSpeed.coerceAtLeast(0.01f) * if (canProcess) tempo.speed else 1f,
                alignBars,
            )
            val alignedLead = if (canProcess) alignOutgoingBoundary(
                requestedLeadMs = requestedLead,
                maximumLeadMs = if (leavesEarly) earlyExitCap else ruleMaximum,
                durationMs = outgoingDurationMs,
                profile = outgoing,
                incomingDownbeatDelayMs = cue.downbeatDelayMs,
                alignBars = alignBars,
            ) else requestedLead
            val overlapMs = if (leavesEarly) minOf(harmonicallySafe, alignedLead) else alignedLead
            return TransitionPlan(
                overlapMs = overlapMs,
                incomingStartMs = cue.startMs,
                reason = reason,
                incomingSpeed = if (canProcess) tempo.speed else 1f,
                filterSweepStrength = if (canProcess) filterStrength else 0f,
                harmonicMatch = harmonic,
                incomingDownbeatDelayMs = if (canProcess) cue.downbeatDelayMs else 0L,
                prepareLeadMs = if (leavesEarly) alignedLead else 0L,
                beat = if (canProcess && incoming != null &&
                    incoming.tempoConfidence in MIN_GRID_CONFIDENCE..1f &&
                    incoming.beatOffsetMs in 0L..MAX_LEAD_IN_SKIP_MS
                ) incoming.bpm?.takeIf { it in 30f..300f }?.let {
                    TransitionPlan.Beat(incoming.beatOffsetMs, 60_000f / it)
                } else null,
                style = if (canProcess && overlapMs >= BASS_SWAP_MIN_OVERLAP_MS) {
                    TransitionStyle.BASS_SWAP
                } else TransitionStyle.BLEND,
            )
        }

        if (outgoing == null) {
            return result(minOf(fallback, maximum), TransitionPlan.Reason.FALLBACK)
        }

        // A loud final frame is commonly a deliberate cut into the next album
        // track. Overlap would duplicate that boundary; let Media3 advance
        // gaplessly instead.
        if (outgoing.endsAbruptly && preserveAbruptEnding) {
            return TransitionPlan(0L, 0L, TransitionPlan.Reason.PRESERVE_ABRUPT_END)
        }
        if (outgoing.endsAbruptly) {
            return result(
                minOf(fallback, ABRUPT_END_OVERLAP_MS),
                TransitionPlan.Reason.ABRUPT_END,
            )
        }

        // Dead air. The music has stopped and what follows is measured
        // silence, so the transition belongs at the point the music actually
        // ended - up to a minute before the track's nominal end - with the
        // fade running its usual short length once there. This is AutoMix's
        // alone: manual skips keep their own timing and never wait out dead
        // air they chose to skip through.
        if (outgoing.trailingSilenceMs >= MIN_SILENCE_SKIP_MS) {
            val lead = minOf(outgoing.trailingSilenceMs, MAX_SILENCE_SKIP_MS)
            return TransitionPlan(
                overlapMs = minOf(maximum, maxOf(minOf(fallback, NATURAL_FADE_OVERLAP_MS), MIN_OVERLAP_MS)),
                incomingStartMs = silenceStart,
                reason = TransitionPlan.Reason.SILENCE_SKIP,
                incomingSpeed = 1f,
                filterSweepStrength = 0f,
                harmonicMatch = harmonic,
                incomingDownbeatDelayMs = 0L,
                prepareLeadMs = if (outgoingDurationMs > 0L) {
                    minOf(lead, outgoingDurationMs * 2L / 3L)
                } else lead,
            )
        }

        // Enter a quarter of the way into a measured long fade, keeping
        // the recorded decay. A hard cut to silence can also look like a
        // long fade in older profiles. Exclude the silent portion first.
        val decayMs = (outgoing.tailFadeMs - outgoing.trailingSilenceMs).coerceAtLeast(0L)
        if (decayMs >= 8_000L && maximum >= 6_000L && tempo.compatible &&
            harmonic != TransitionPlan.HarmonicMatch.CLASH && outgoing.trailingSilenceMs < 500L
        ) {
            val ride = result(minOf(decayMs * 3 / 4, 12_000L), TransitionPlan.Reason.NATURAL_FADE)
            if (ride.overlapMs >= 6_000L) {
                return ride.copy(style = TransitionStyle.FADE_RIDE, filterSweepStrength = 0f)
            }
        }
        if (outgoing.tailFadeMs >= NATURAL_FADE_THRESHOLD_MS) {
            return result(minOf(fallback, NATURAL_FADE_OVERLAP_MS), TransitionPlan.Reason.NATURAL_FADE)
        }

        // Two tempos that are known and cannot be brought together. Blending
        // them is two beats fighting, so the outgoing track is echoed out
        // instead: four of its beats long, repeating on the half beat.
        if (tempo.confident && !tempo.compatible) {
            val beatMs = 60_000f / (outgoing.outroBpm ?: 120f)
            val overlap = (beatMs * 4f).toLong().coerceIn(MIN_ECHO_OUT_MS, MAX_ECHO_OUT_MS)
            return result(minOf(maximum, overlap), TransitionPlan.Reason.TEMPO_MISMATCH).copy(
                style = TransitionStyle.ECHO_OUT,
                echoDelayMs = (beatMs / 2f).toInt().coerceIn(MIN_ECHO_DELAY_MS, MAX_ECHO_DELAY_MS),
            )
        }

        // Long overlaps require a reliable matching pulse on both sides.
        // An energy dip alone can be a breath between lines, not an outro.
        if (!tempo.compatible) {
            return result(minOf(fallback, maximum), TransitionPlan.Reason.FALLBACK)
        }

        val phrase = outgoing.phraseOutroLeadMs
        // A boundary on a bar line can be acted on from further out than an
        // energy dip alone: the mix starts where the ending starts, even when
        // that is longer ago than the overlap lasts.
        if (outgoing.phraseConfidence >= MIN_PHRASE_CONFIDENCE &&
            phrase in MIN_OUTRO_BOUNDARY_MS..MAX_EARLY_EXIT_MS
        ) {
            return result(
                minOf(maximum, phrase),
                TransitionPlan.Reason.PHRASE_BOUNDARY,
                startLeadMs = phrase,
            )
        }

        // A measured outro is more useful than an arbitrary duration: begin
        // where the energy actually falls, up to AutoMix's conservative cap.
        // The ending is now looked for further back than an overlap can reach.
        // Without a bar line to trust, a longer one is not left early: the
        // overlap is capped and simply starts inside it.
        val outro = outgoing.outroLeadMs
        if (outro in MIN_OUTRO_BOUNDARY_MS..MAX_EARLY_EXIT_MS) {
            val blend = result(
                minOf(maximum, outro).coerceAtLeast(MIN_OVERLAP_MS),
                TransitionPlan.Reason.OUTRO_BOUNDARY,
            )
            // For a brief ring-out with a reliable pulse there is too
            // little room to trade basslines. Clear space above instead.
            return if (blend.overlapMs in 3_500L until BASS_SWAP_MIN_OVERLAP_MS &&
                harmonic != TransitionPlan.HarmonicMatch.CLASH && outgoing.trailingSilenceMs < 500L
            ) blend.copy(style = TransitionStyle.FILTER_BLEND, filterSweepStrength = 0f) else blend
        }

        return result(fallback, TransitionPlan.Reason.FALLBACK)
    }

    private data class TempoMatch(
        val speed: Float = 1f,
        val confident: Boolean = false,
        val compatible: Boolean = false,
    )

    private fun tempoMatch(outgoing: AudioProfile?, incoming: AudioProfile?): TempoMatch {
        val out = outgoing?.outroBpm ?: return TempoMatch()
        val rawIn = incoming?.bpm ?: return TempoMatch()
        if (!out.isFinite() || out <= 0f || !rawIn.isFinite() || rawIn <= 0f ||
            outgoing.outroTempoConfidence !in MIN_TEMPO_CONFIDENCE..1f ||
            incoming.tempoConfidence !in MIN_TEMPO_CONFIDENCE..1f
        ) return TempoMatch()

        val equivalent = listOf(rawIn * 0.5f, rawIn, rawIn * 2f)
            .minByOrNull { kotlin.math.abs(out / it - 1f) } ?: rawIn
        val ratio = out / equivalent
        return if (ratio in MIN_TEMPO_SPEED..MAX_TEMPO_SPEED) {
            TempoMatch(ratio, confident = true, compatible = true)
        } else TempoMatch(confident = true)
    }

    private data class IncomingCue(val startMs: Long, val downbeatDelayMs: Long)

    private fun incomingCue(
        incoming: AudioProfile?,
        minimumStartMs: Long,
        speed: Float,
        alignBars: Boolean,
    ): IncomingCue {
        val bpm = incoming?.bpm ?: return IncomingCue(minimumStartMs, 0L)
        val offsetMs = if (alignBars) incoming.downbeatOffsetMs else incoming.beatOffsetMs
        if (!bpm.isFinite() || bpm <= 0f ||
            incoming.tempoConfidence !in MIN_GRID_CONFIDENCE..1f ||
            offsetMs !in 0L..MAX_LEAD_IN_SKIP_MS
        ) {
            return IncomingCue(minimumStartMs, 0L)
        }
        // Seek positions are expressed on the source timeline. Playback speed
        // changes how long the bar takes after starting, not where it lives.
        val beatsPerGrid = if (alignBars) 4f else 1f
        val barMsOnSource = (beatsPerGrid * 60_000f / bpm).toLong().coerceAtLeast(1L)
        var downbeat = offsetMs
        while (downbeat < minimumStartMs) downbeat += barMsOnSource
        // Clamping a later downbeat to exactly 15 seconds creates a timestamp
        // that is not on the grid. Keep the audible cue and decline alignment.
        if (downbeat > MAX_LEAD_IN_SKIP_MS) return IncomingCue(minimumStartMs, 0L)
        val sourceDelay = (downbeat - minimumStartMs).coerceAtLeast(0L)
        val playbackDelay = (sourceDelay / speed.coerceAtLeast(0.01f)).toLong()
        return IncomingCue(minimumStartMs, playbackDelay)
    }

    private fun alignOutgoingBoundary(
        requestedLeadMs: Long,
        maximumLeadMs: Long,
        durationMs: Long,
        profile: AudioProfile?,
        incomingDownbeatDelayMs: Long,
        alignBars: Boolean,
    ): Long {
        val bpm = profile?.outroBpm ?: return requestedLeadMs
        if (durationMs <= 0 || !bpm.isFinite() || bpm <= 0f ||
            profile.outroTempoConfidence !in MIN_GRID_CONFIDENCE..1f
        ) {
            return requestedLeadMs
        }
        val barMs = (if (alignBars) 4.0 else 1.0) * 60_000.0 / bpm
        // Align the incoming downbeat, not necessarily the beginning of its
        // audio. A pickup can now play during the first part of the overlap.
        val desiredDownbeatPosition = durationMs - requestedLeadMs + incomingDownbeatDelayMs
        val lastDownbeat = durationMs -
            if (alignBars) profile.outroDownbeatLeadMs else profile.outroBeatLeadMs
        val nearestBar = kotlin.math.round((desiredDownbeatPosition - lastDownbeat) / barMs).toLong()
        return ((nearestBar - 2)..(nearestBar + 2))
            .map { bar ->
                val alignedDownbeat = lastDownbeat + (bar * barMs).toLong()
                val transitionStart = alignedDownbeat - incomingDownbeatDelayMs
                durationMs - transitionStart
            }
            .filter {
                it in maxOf(MIN_OVERLAP_MS, incomingDownbeatDelayMs)..maximumLeadMs
            }
            .minByOrNull { kotlin.math.abs(it - requestedLeadMs) }
            ?: requestedLeadMs
    }

    private fun harmonicMatch(
        outgoing: AudioProfile?,
        incoming: AudioProfile?,
    ): TransitionPlan.HarmonicMatch {
        val outgoingProfile = outgoing ?: return TransitionPlan.HarmonicMatch.UNKNOWN
        val a = outgoingProfile.outroKeyPitchClass ?: outgoingProfile.keyPitchClass
            ?: return TransitionPlan.HarmonicMatch.UNKNOWN
        val b = incoming?.keyPitchClass ?: return TransitionPlan.HarmonicMatch.UNKNOWN
        val outgoingConfidence = if (outgoingProfile.outroKeyPitchClass != null) {
            outgoingProfile.outroKeyConfidence
        } else {
            outgoingProfile.keyConfidence
        }
        val outgoingMode = outgoingProfile.outroKeyMode ?: outgoingProfile.keyMode
        if (outgoingConfidence !in MIN_KEY_CONFIDENCE..1f ||
            incoming.keyConfidence !in MIN_KEY_CONFIDENCE..1f ||
            a !in 0..11 || b !in 0..11 ||
            outgoingMode !in listOf("major", "minor") ||
            incoming.keyMode !in listOf("major", "minor")
        ) return TransitionPlan.HarmonicMatch.UNKNOWN
        val interval = ((b - a) % 12 + 12) % 12
        val sameMode = outgoingMode == incoming.keyMode
        return when {
            interval == 0 && sameMode -> TransitionPlan.HarmonicMatch.COMPATIBLE
            sameMode && (interval == 5 || interval == 7) -> TransitionPlan.HarmonicMatch.COMPATIBLE
            !sameMode && ((outgoingMode == "major" && interval == 9) ||
                (outgoingMode == "minor" && interval == 3)) -> TransitionPlan.HarmonicMatch.COMPATIBLE
            interval == 0 || interval == 3 || interval == 9 -> TransitionPlan.HarmonicMatch.NEUTRAL
            else -> TransitionPlan.HarmonicMatch.CLASH
        }
    }

    private const val MIN_OVERLAP_MS = 750L
    private const val MAX_OVERLAP_MS = 15_000L
    private const val MIN_OUTRO_BOUNDARY_MS = 750L
    private const val NATURAL_FADE_THRESHOLD_MS = 900L
    private const val NATURAL_FADE_OVERLAP_MS = 1_000L
    private const val ABRUPT_END_OVERLAP_MS = 750L
    private const val MAX_LEAD_IN_SKIP_MS = 15_000L
    private const val ATTACK_GUARD_MS = 60L
    private const val MIN_TEMPO_CONFIDENCE = 0.35f
    private const val MIN_GRID_CONFIDENCE = 0.4f
    private const val MIN_PHRASE_CONFIDENCE = 0.4f
    private const val MIN_KEY_CONFIDENCE = 0.08f
    // Eight percent, up from four: the tempo change now goes through a
    // stretcher made for music (MusicTimeStretcher), and this is as far as a
    // DJ's pitch fader goes with key lock on. Matches CrossfadeEngine's clamp.
    private const val MIN_TEMPO_SPEED = 0.92f
    private const val MAX_TEMPO_SPEED = 1.08f
    private const val CLASH_MAX_OVERLAP_MS = 3_000L

    /** A blend at least this long is long enough to swap the bass in. */
    private const val BASS_SWAP_MIN_OVERLAP_MS = 6_000L

    /**
     * How far before its end a song may be left, when its ending is known to
     * start there. The song's last half minute is the most a mix gives up;
     * the planner also never takes more than a quarter of a track.
     */
    private const val MAX_EARLY_EXIT_MS = 32_000L

    private const val MIN_ECHO_OUT_MS = 1_500L
    private const val MAX_ECHO_OUT_MS = 3_000L
    private const val MIN_ECHO_DELAY_MS = 150
    private const val MAX_ECHO_DELAY_MS = 450

    /** Dead air worth special handling starts where the ordinary outro
     *  boundary search gives up; it may extend to a full minute. */
    private const val MIN_SILENCE_SKIP_MS = 16_000L
    private const val MAX_SILENCE_SKIP_MS = 60_000L
}
