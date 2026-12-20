package com.ivor.ivormusic.service.automix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * AutoMix's handover planner, ported from Koda for iPhone and Mac
 * (`KodaCore/Playback/AutoMix/TransitionPlan.swift`). Same styles, thresholds
 * and moves, so a pair of songs mixes the same on both. Keep the two in step.
 *
 * Pure: no Android imports.
 */

/**
 * Gain and filter moves over one song's own time, the way a mixer's faders and
 * EQ move in a DJ transition. Keyed to the song's time rather than the clock,
 * so the moves land on the music even if the main thread is late, and follow
 * the song if it plays a little faster.
 */
data class Automation(
    /** Linear gain; 1 outside any points. */
    val gain: List<Point> = emptyList(),
    /** High-pass cutoff in Hz; off ([HIGH_PASS_OFF]) outside any points. */
    val highPass: List<Point> = emptyList(),
    /** Low-pass cutoff in Hz; off outside any points. */
    val lowPass: List<Point> = emptyList(),
) {
    data class Point(val time: Double, val value: Float)

    val isEmpty: Boolean get() = gain.isEmpty() && highPass.isEmpty() && lowPass.isEmpty()

    fun gainAt(time: Double): Float = value(gain, time, 1f, logarithmic = false)
    fun highPassAt(time: Double): Float = value(highPass, time, HIGH_PASS_OFF, logarithmic = true)
    fun lowPassAt(time: Double): Float = value(lowPass, time, LOW_PASS_OPEN, logarithmic = true)

    fun shifted(by: Double): Automation {
        fun move(points: List<Point>) = points.map { Point(it.time + by, it.value) }
        return Automation(move(gain), move(highPass), move(lowPass))
    }

    enum class Shape {
        LINEAR,

        /** Rises like the first quarter of a sine: quick at first, easing into the top. */
        SINE_IN,

        /** Falls like a cosine quarter: holds near the top, then drops. */
        COSINE_OUT,

        /** Slow at both ends. */
        SMOOTH,
    }

    companion object {
        /** A high-pass at or below this does nothing audible; the filter is skipped. */
        const val HIGH_PASS_OFF = 12f

        /** A low-pass at or above this is skipped. */
        const val LOW_PASS_OFF = 19_000f
        const val LOW_PASS_OPEN = 20_000f

        /**
         * Between two points the value moves in a straight line; filter cutoffs
         * move evenly in pitch (log frequency), as an ear hears a sweep.
         */
        fun value(points: List<Point>, time: Double, fallback: Float, logarithmic: Boolean): Float {
            val first = points.firstOrNull() ?: return fallback
            val last = points.last()
            if (time <= first.time) return first.value
            if (time >= last.time) return last.value
            var lo = 0
            var hi = points.size - 1
            while (hi - lo > 1) {
                val mid = (lo + hi) / 2
                if (points[mid].time <= time) lo = mid else hi = mid
            }
            val a = points[lo]
            val b = points[hi]
            val f = ((time - a.time) / max(1e-9, b.time - a.time)).toFloat()
            if (logarithmic) {
                return exp(ln(max(1f, a.value)) * (1 - f) + ln(max(1f, b.value)) * f)
            }
            return a.value + (b.value - a.value) * f
        }

        /** Points for a move from [v0] at [t0] to [v1] at [t1]. */
        fun ramp(t0: Double, t1: Double, v0: Float, v1: Float, shape: Shape = Shape.LINEAR, steps: Int = 24): List<Point> {
            if (t1 <= t0) return listOf(Point(t0, v1))
            val count = if (shape == Shape.LINEAR) 1 else steps
            return (0..count).map { i ->
                val x = i.toDouble() / count
                val y = when (shape) {
                    Shape.LINEAR -> x
                    Shape.SINE_IN -> sin(x * PI / 2)
                    Shape.COSINE_OUT -> 1 - cos(x * PI / 2)
                    Shape.SMOOTH -> (1 - cos(x * PI)) / 2
                }
                Point(t0 + (t1 - t0) * x, v0 + (v1 - v0) * y.toFloat())
            }
        }
    }
}

/**
 * How one song hands over to the next: when the next starts, from where, how
 * fast, and what each song's gain and filters do meanwhile. Times are in
 * seconds of each song's own timeline.
 */
data class MixPlan(
    val style: Style,
    /** The outgoing song's time at which the next starts. */
    val cue: Double,
    /** Where in the next song it starts. */
    val inStart: Double,
    /** How long the two play together, in the outgoing song's seconds. */
    val overlap: Double,
    /** The next song's playback rate while they overlap, matching its tempo to the outgoing one. */
    val rate: Double,
    val outgoing: Automation = Automation(),
    val incoming: Automation = Automation(),
    val reason: String,
    /** With beats locked: an outgoing-song moment where both songs' beats land, and the beat period. */
    val firstBeat: Double? = null,
    val beatPeriod: Double? = null,
) {
    enum class Style(val label: String) {
        /** Album tracks in order: no overlap, the next starts exactly as this one ends. */
        GAPLESS("gapless"),

        /** Beats locked, bass handed from one song to the other mid-way. */
        BEAT_MATCH("beatMatch"),

        /** The song fades itself out; the next comes in under the fade. */
        FADE_RIDE("fadeRide"),

        /** A ringing or quieter ending: the old song is filtered away as the next arrives. */
        FILTER_BLEND("filterBlend"),

        /** A hard ending with tempos that don't fit: a short overlap at the last note. */
        QUICK_BLEND("quickBlend"),
    }

    /** A moment of the overlap, in the outgoing song's time, as the incoming song's time. */
    fun incomingTime(outgoingTime: Double): Double = inStart + (outgoingTime - cue) * rate

    val summary: String
        get() = "${style.label}: cue ${cue.s2}, next from ${inStart.s2}, overlap ${overlap.s2} s, " +
            "rate ${"%.4f".format(java.util.Locale.ROOT, rate)} - $reason"
}

/** Picks the transition for a pair of analysed songs. */
object MixPlanner {
    /** Onsets on the beat grid at least this much above average count as a pulse to mix on. */
    const val GRID_STRENGTH = 1.5
    const val TEMPO_CONFIDENCE = 0.08

    /** Tempos further apart than this aren't stretched to meet; it would be heard. */
    const val MAX_STRETCH = 0.06

    /** A beat-matched blend lasts the most whole beats (32, 16 or 8) that fit this. */
    const val LONGEST_BLEND = 12.0

    /** An early mix into an outro section may run longer. */
    const val EARLY_BLEND = 18.0

    /**
     * The most audible music (within 20 dB of the song's level) an early mix may
     * leave out after it. Over 66 real songs (measured on iOS), outros worth
     * skipping left out 5.5 s at most; a soft final section only 4 to 12 dB
     * under the song left out 14.5 s and more. Beat strength doesn't tell them
     * apart.
     */
    const val MAX_LEFT_OUT = 8.0

    /** How long before a hard stop the next song comes in when the beats can't be locked. */
    const val HARD_STOP_BLEND = 3.0

    /**
     * Beats drifting apart by less than this over a whole blend aren't heard, so
     * the next song isn't stretched for it.
     */
    const val INAUDIBLE_DRIFT = 0.010

    /** How far back from the end a handover may start. */
    const val SEARCH_WINDOW = 150.0

    /** How long a ridden fade overlaps the next song, in seconds. */
    private const val FADE_OVERLAP_MIN = 6.0
    private const val FADE_OVERLAP_MAX = 12.0

    data class Context(
        /** The outgoing song's playable end (YouTube's length). */
        val outgoingEnd: Double,
        /** The two are tracks of one album played in order. */
        val albumNeighbours: Boolean,
        /** How fast the outgoing song is playing, relative to its own tempo. */
        val outgoingRate: Double = 1.0,
    )

    /**
     * `rate` (the next song's seconds per outgoing second), or the one that plays
     * the next song at its own tempo when that keeps the beats within
     * [INAUDIBLE_DRIFT] over [seconds].
     */
    internal fun rate(rate: Double, seconds: Double, outgoingRate: Double = 1.0): Double {
        val own = 1 / outgoingRate
        return if (abs(rate - own) * seconds <= INAUDIBLE_DRIFT) own else rate
    }

    /** Null when the outgoing song is too short to mix. */
    fun plan(a: MixAnalysis, b: MixAnalysis, context: Context): MixPlan? {
        val plan = basePlan(a, b, context) ?: return null
        // Without locked beats the next song plays at its own tempo.
        return if (plan.firstBeat == null) plan.copy(rate = 1 / context.outgoingRate) else plan
    }

    internal fun basePlan(a: MixAnalysis, b: MixAnalysis, context: Context): MixPlan? {
        val end = min(a.musicEnd, context.outgoingEnd)
        if (context.outgoingEnd <= 20) return null
        if (context.albumNeighbours) {
            return MixPlan(
                MixPlan.Style.GAPLESS, cue = context.outgoingEnd, inStart = 0.0, overlap = 0.0, rate = 1.0,
                reason = "neighbouring album tracks keep their own gap",
            )
        }
        // Past a long silent lead-in, but never far into a song.
        val entry = min(max(0.0, b.musicStart - 0.02), 20.0)
        val outgoingRate = context.outgoingRate
        val match = tempoMatch(a, b, outgoingRate)
        val quietIntro = b.introLength >= 2.5

        // Look well back from the end for the best place to hand over, not only at it.
        val earliest = max(a.musicStart + 0.5 * (end - a.musicStart), end - SEARCH_WINDOW)
        val quietTail = a.finalStretch(a.bodyDb - 10, earliest)
        val outroSection = a.finalStretch(a.bodyDb - 4, earliest)
        if (match != null && end - outroSection >= 8 &&
            (outroSection < end - 12 || end - quietTail >= 12)
        ) {
            val blend = beatMatch(a, b, end, match, outroSection)
            if (blend != null &&
                a.secondsAbove(a.bodyDb - 20, blend.cue + blend.overlap, end) <= MAX_LEFT_OUT
            ) {
                // Tempos fit and the song settles into a quieter outro: mix there, beats
                // locked, as a DJ would, leaving the rest of the outro out.
                return blend
            }
        }
        var plan = if (end - quietTail >= 12) {
            // A long stretch well under the song's level up to its end (a long quiet
            // outro, a coda near silence): little is lost by leaving it, so hand over
            // where it begins.
            outroBlend(a, quietTail, end, entry, quietIntro)
        } else {
            endingPlan(a, b, end, entry, quietIntro, match)
        }
        // A pulse on both sides still gets its beats lined up and its tempo met, whatever the style.
        if (plan.style == MixPlan.Style.BEAT_MATCH) return plan
        val outro = a.gridNear(plan.cue)
        val intro = b.intro
        plan = if (match != null && outro != null && intro != null &&
            outro.strength >= GRID_STRENGTH && intro.strength >= GRID_STRENGTH
        ) {
            val rate = rate(match.rate, plan.overlap, outgoingRate)
            val snapped = snap(plan, outro, intro, rate, b.musicStart)
            snapped.copy(
                reason = snapped.reason + "; beats lined up (${outro.bpm.s1} -> ${intro.bpm.s1} bpm, " +
                    "rate ${"%.4f".format(java.util.Locale.ROOT, snapped.rate)})"
            )
        } else if (match != null) {
            plan.copy(
                reason = plan.reason + "; tempos fit (rate ${"%.3f".format(java.util.Locale.ROOT, match.rate)}) " +
                    "but the pulse is too weak to line up"
            )
        } else {
            plan.copy(reason = plan.reason + "; tempos " + tempoNote(a, b))
        }
        return plan
    }

    /** The handover at the song's own ending, by how it ends. */
    private fun endingPlan(
        a: MixAnalysis, b: MixAnalysis, end: Double, entry: Double, quietIntro: Boolean, match: Match?,
    ): MixPlan = when (a.ending) {
        MixEnding.HARD -> match?.let { beatMatch(a, b, end, it, null) }
            ?: quickBlend(a, end, entry, quietIntro)
        MixEnding.FADE -> fadeRide(a, end, entry, quietIntro)
        MixEnding.DECAY -> match?.takeIf { (a.outro?.strength ?: 0.0) >= GRID_STRENGTH * 1.2 }
            ?.let { beatMatch(a, b, end, it, null) }
            ?: filterBlend(a, end, entry, quietIntro)
    }

    /**
     * Leave a long quiet ending out: the next song starts a few seconds into it
     * and the old one is faded away under it, well before its own end.
     */
    private fun outroBlend(a: MixAnalysis, quiet: Double, end: Double, entry: Double, quietIntro: Boolean): MixPlan {
        val cue = quiet + min(3.0, 0.1 * (end - quiet))
        val length = min(12.0, end - cue)
        val plan = MixPlan(
            MixPlan.Style.FILTER_BLEND, cue = cue, inStart = entry, overlap = length, rate = 1.0,
            reason = "the last ${(end - quiet).s1} s sit well under the song's level; handing over " +
                "${(end - cue).s1} s before the end" +
                if (a.hiddenTail > 0) " (a hidden track after silence left out)" else "",
            outgoing = Automation(
                gain = listOf(Automation.Point(cue, 1f)) +
                    Automation.ramp(cue + 0.3 * length, cue + length, 1f, 0f, Automation.Shape.SMOOTH),
                lowPass = Automation.ramp(cue + 0.3 * length, cue + length, 18_000f, 1_200f, Automation.Shape.SMOOTH),
            ),
        )
        return plan.copy(incoming = entrance(plan, quietIntro, 0.6 * length))
    }

    internal data class Match(
        /** The next song's seconds per outgoing second that line their beats up. */
        val rate: Double,
        /** The incoming beat period as heard at that rate, folded to the outgoing one's octave. */
        val factor: Double,
        val outgoingRate: Double = 1.0,
    )

    /**
     * The rate that brings the incoming song's tempo onto the outgoing one's as
     * heard (at [outgoingRate]), allowing for one being heard at half or double
     * the other, when the player's rate for it stays within [MAX_STRETCH] of the
     * song's own tempo.
     */
    internal fun tempoMatch(a: MixAnalysis, b: MixAnalysis, outgoingRate: Double = 1.0): Match? {
        if (a.tempoConfidence < TEMPO_CONFIDENCE || b.tempoConfidence < TEMPO_CONFIDENCE) return null
        val outPeriod = a.outro?.period ?: a.bpm?.let { 60 / it } ?: return null
        val inPeriod = b.intro?.period ?: b.bpm?.let { 60 / it } ?: return null
        var best: Match? = null
        for (factor in listOf(0.5, 1.0, 2.0)) {
            // The incoming beats come every inPeriod / factor when folded; matching
            // them means playing it at this rate.
            val rate = inPeriod / (factor * outPeriod)
            val playerRate = rate * outgoingRate
            val better = best?.let { abs(playerRate - 1) < abs(it.rate * outgoingRate - 1) } ?: true
            if (abs(playerRate - 1) <= MAX_STRETCH && better) {
                best = Match(rate, factor, outgoingRate)
            }
        }
        return best
    }

    private fun tempoNote(a: MixAnalysis, b: MixAnalysis): String {
        val x = a.outro?.bpm ?: a.bpm ?: return "unknown"
        val y = b.intro?.bpm ?: b.bpm ?: return "unknown"
        return "${x.s1} vs ${y.s1} bpm don't fit"
    }

    // MARK: Styles

    /**
     * Locked beats over 8 to 32 beats ending on the outgoing song's last beat:
     * the new song comes in without its bass, the bass changes hands half-way on
     * a beat, then the old song leaves.
     *
     * With [section], the blend instead starts on the beat where the song's
     * outro section begins, however far before the end, and the rest of the
     * outro is left out.
     */
    private fun beatMatch(a: MixAnalysis, b: MixAnalysis, end: Double, match: Match, section: Double?): MixPlan? {
        val outro = (if (section != null) a.gridNear(section + 6) else a.outro) ?: return null
        val intro = b.intro ?: return null
        if (outro.strength < GRID_STRENGTH || intro.strength < GRID_STRENGTH) return null
        val p = outro.period
        val candidates = listOf(32.0, 16.0, 8.0)
        val cueBeat: Double
        val beats: Double
        if (section != null) {
            cueBeat = outro.beatAtOrBefore(section + p / 2)
            beats = candidates.firstOrNull { n -> n * p <= EARLY_BLEND && cueBeat + n * p <= end } ?: return null
        } else {
            val lastBeat = outro.beatAtOrBefore(end - 0.15)
            val earliest = a.musicStart + 30
            beats = candidates.firstOrNull { n -> n * p <= LONGEST_BLEND && lastBeat - n * p > earliest }
                ?: return null
            cueBeat = lastBeat - beats * p
        }
        val inStart = min(max(0.0, b.musicStart - 0.02), 20.0)
        val inBeat = intro.beatAtOrAfter(inStart)
        val rate = rate(match.rate, beats * p, match.outgoingRate)
        // The next song starts at its first sound, early enough that its first beat lands on cueBeat.
        val lead = (inBeat - inStart) / rate
        val cue = cueBeat - lead
        val length = beats * p + lead
        val mid = cueBeat + beats / 2 * p
        val at = if (section != null) "mixing at the outro section, ${(end - cueBeat).s1} s before the end; " else ""
        val shell = MixPlan(
            MixPlan.Style.BEAT_MATCH, cue = cue, inStart = inStart, overlap = length, rate = rate,
            reason = at + "${beats.toInt()} beats at ${outro.bpm.s1} bpm locked to ${intro.bpm.s1} bpm, " +
                "bass swap at ${mid.s2}",
            firstBeat = cueBeat, beatPeriod = p,
        )
        val blendEnd = cue + length
        val off = Automation.HIGH_PASS_OFF
        // The outgoing song: full until the swap, then its bass goes over one beat, then it fades.
        val outgoing = Automation(
            gain = listOf(Automation.Point(cue, 1f), Automation.Point(mid, 1f)) +
                Automation.ramp(mid, blendEnd, 1f, 0f, Automation.Shape.COSINE_OUT),
            highPass = listOf(Automation.Point(mid - p / 2, off)) +
                Automation.ramp(mid - p / 2, mid + p / 2, off, 300f, Automation.Shape.SMOOTH),
        )
        // The incoming one: in under the old song without its bass, the bass arriving with the swap.
        val t = shell::incomingTime
        val incoming = Automation(
            gain = Automation.ramp(t(cue), t(cue + beats / 4 * p), 0f, 0.6f, Automation.Shape.SINE_IN) +
                Automation.ramp(t(cue + beats / 4 * p), t(mid), 0.6f, 0.85f) +
                Automation.ramp(t(mid), t(mid + p), 0.85f, 1f, Automation.Shape.SMOOTH),
            highPass = listOf(Automation.Point(t(cue), 300f)) +
                Automation.ramp(t(mid - p / 2), t(mid + p / 2), 300f, off, Automation.Shape.SMOOTH),
        )
        return shell.copy(outgoing = outgoing, incoming = incoming)
    }

    /**
     * The outgoing song fades itself out, so its own fade is left to do the
     * work: the next song comes in early, while the old one is still near full,
     * rises gently under it, and only the last moments of the old fade are
     * trimmed. Fading it again on top of its own fade made it drop away too fast.
     */
    private fun fadeRide(a: MixAnalysis, end: Double, entry: Double, quietIntro: Boolean): MixPlan {
        val fadeStart = a.outroStart ?: (end - 6)
        // A quarter into the fade, within six to twelve seconds of the end.
        val cue = min(max(fadeStart + 0.25 * (end - fadeStart), end - FADE_OVERLAP_MAX), end - FADE_OVERLAP_MIN)
        val length = end - cue
        val plan = MixPlan(
            MixPlan.Style.FADE_RIDE, cue = cue, inStart = entry, overlap = length, rate = 1.0,
            reason = "outgoing fades out over ${(end - fadeStart).s1} s; next enters ${length.s1} s before silence" +
                if (quietIntro) " with its quiet intro" else "",
            outgoing = Automation(
                gain = listOf(Automation.Point(cue, 1f)) +
                    Automation.ramp(cue + 0.6 * length, end, 1f, 0f, Automation.Shape.SMOOTH),
            ),
        )
        return plan.copy(incoming = entrance(plan, quietIntro, 0.7 * length))
    }

    /** A ring-out or a quieter outro: let it breathe a moment, then filter it away under the next. */
    private fun filterBlend(a: MixAnalysis, end: Double, entry: Double, quietIntro: Boolean): MixPlan {
        val outro = a.outroStart ?: (end - 4)
        val cue = min(max(outro + 1.5, end - 8), end - 5)
        val length = end - cue
        val plan = MixPlan(
            MixPlan.Style.FILTER_BLEND, cue = cue, inStart = entry, overlap = length, rate = 1.0,
            reason = "outgoing rings out over ${(end - outro).s1} s; filtered away over ${length.s1} s" +
                if (quietIntro) ", next's quiet intro at full level" else "",
            outgoing = Automation(
                gain = Automation.ramp(cue, end, 1f, 0f, Automation.Shape.COSINE_OUT),
                lowPass = Automation.ramp(cue, end, 18_000f, 900f, Automation.Shape.SMOOTH),
            ),
        )
        return plan.copy(incoming = entrance(plan, quietIntro, 0.7 * length))
    }

    /**
     * A hard stop the next can't be beat-matched to: the next song comes in on
     * one of the old song's beats a few seconds before the stop and takes the
     * bass at once, while the old one loses its bass and fades under it, so two
     * kicks at different tempos never run together.
     */
    private fun quickBlend(a: MixAnalysis, end: Double, entry: Double, quietIntro: Boolean): MixPlan {
        var cue = end - HARD_STOP_BLEND
        a.gridNear(cue)?.takeIf { it.strength >= GRID_STRENGTH }?.let { grid ->
            cue = grid.beatAtOrBefore(cue + grid.period / 2)
        }
        cue = min(max(cue, end - 4.5), end - 1.5)
        val length = end - cue
        return MixPlan(
            MixPlan.Style.QUICK_BLEND, cue = cue, inStart = entry, overlap = length, rate = 1.0,
            reason = "outgoing ends hard; next comes in on a beat ${length.s1} s before the stop",
            outgoing = Automation(
                gain = listOf(Automation.Point(cue, 1f)) +
                    Automation.ramp(cue + 0.3 * length, end, 1f, 0f, Automation.Shape.COSINE_OUT),
                highPass = Automation.ramp(cue, cue + 0.4 * length, Automation.HIGH_PASS_OFF, 300f, Automation.Shape.SMOOTH),
            ),
            // Full-on, the next song arrives with its bass: the old one has just handed it over.
            incoming = Automation(
                gain = Automation.ramp(
                    entry, entry + min(if (quietIntro) 1.5 else 0.5 * length, length), 0f, 1f, Automation.Shape.SMOOTH,
                ),
            ),
        )
    }

    /**
     * How the next song comes in when beats aren't locked: a quiet intro, which
     * fades itself in, rises over a second and a half; a full-on start rises
     * slowly at first over [seconds], its bass following.
     */
    private fun entrance(plan: MixPlan, quietIntro: Boolean, seconds: Double): Automation {
        val start = plan.inStart
        return if (quietIntro) {
            Automation(gain = Automation.ramp(start, start + min(1.5, seconds), 0f, 1f, Automation.Shape.SMOOTH))
        } else {
            Automation(
                gain = Automation.ramp(start, start + seconds, 0f, 1f, Automation.Shape.SMOOTH),
                highPass = Automation.ramp(start, start + seconds, 160f, Automation.HIGH_PASS_OFF, Automation.Shape.SMOOTH),
            )
        }
    }

    /**
     * Moves a plan's cue so the next song's first beat lands on one of the
     * outgoing song's beats, playing it at [rate]. The next song still starts at
     * its first sound: moving its start onto the beat cut off whatever came
     * before it.
     */
    private fun snap(plan: MixPlan, outro: BeatGrid, intro: BeatGrid, rate: Double, musicStart: Double): MixPlan {
        val inBeat = intro.beatAtOrAfter(max(0.0, musicStart - 0.02))
        // Outgoing seconds from the cue until the next song reaches that beat.
        val lead = max(0.0, inBeat - plan.inStart) / rate
        val landing = outro.beatAtOrBefore(plan.cue + lead + outro.period / 2)
        val cue = landing - lead
        return plan.copy(
            cue = cue,
            rate = rate,
            firstBeat = landing,
            beatPeriod = outro.period,
            outgoing = plan.outgoing.shifted(cue - plan.cue),
        )
    }
}
