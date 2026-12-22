package com.ivor.ivormusic.service.automix

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * AutoMix's measurements, ported from Koda for iPhone and Mac
 * (`KodaCore/Playback/AutoMix/TrackAnalysis.swift`) so both apps hear a song
 * the same way and plan the same handovers. Keep the two in step: a change to
 * a threshold here wants the same change there.
 *
 * Pure: no Android imports, so the tests can feed it made-up signals.
 */

/**
 * Where a song pulses: a beat period and one beat time, found within a stretch
 * of the song (its opening or its close) rather than across all of it, so a
 * tempo that is slightly off can't drift the grid away from the beats where a
 * transition actually happens.
 */
@Serializable
data class BeatGrid(
    /** Seconds per beat. */
    val period: Double,
    /** A beat, in seconds into the song. */
    val anchor: Double,
    /**
     * How much stronger the onsets on the grid are than the stretch's average:
     * about 1 for music with no pulse, 2 or more for a steady beat.
     */
    val strength: Double,
) {
    val bpm: Double get() = 60 / period

    /** The first beat at or after [time]. */
    fun beatAtOrAfter(time: Double): Double = anchor + ceil((time - anchor) / period) * period

    /** The last beat at or before [time]. */
    fun beatAtOrBefore(time: Double): Double = anchor + floor((time - anchor) / period) * period
}

@Serializable
enum class MixEnding {
    /** The song fades itself out over several seconds. */
    FADE,

    /** The music stops within a second or so. */
    HARD,

    /** Neither: a quieter outro, a held chord ringing out. */
    DECAY,
}

/** What AutoMix measured in one song's audio, kept per song id. */
@Serializable
data class MixAnalysis(
    val version: Int = CURRENT_VERSION,
    val duration: Double,
    /** The first and last moments with sound, past leading and trailing silence. */
    val musicStart: Double,
    val musicEnd: Double,
    /** The song's usual loud level, dBFS (75th percentile of short-term level). */
    val bodyDb: Double,
    val ending: MixEnding,
    /** Where the song last plays near its usual level before its ending (fade or decay). */
    val outroStart: Double? = null,
    /** Where a fade-out has come down 8 dB: a natural moment for the next song to start. */
    val fadeCue: Double? = null,
    /** Where the song first reaches near its usual level; a long gap from [musicStart] is a quiet intro. */
    val introEnd: Double,
    val bpm: Double? = null,
    /** How clearly the song keeps one tempo, roughly 0 (none) to 0.5 and up (a steady beat). */
    val tempoConfidence: Double = 0.0,
    val intro: BeatGrid? = null,
    val outro: BeatGrid? = null,
    /**
     * Beat grids over overlapping 24-second stretches of the last two and a
     * half minutes, so a transition can lock beats well before the end.
     */
    val grids: List<BeatGrid> = emptyList(),
    /** The level over the whole song, dB every [ENVELOPE_STEP] seconds from the start. */
    val envelope: List<Float> = emptyList(),
    /**
     * Seconds of sound left out after a long silence near the end (a hidden
     * track): the song is treated as ending where the silence begins.
     */
    val hiddenTail: Double = 0.0,
) {
    val introLength: Double get() = max(0.0, introEnd - musicStart)

    /** The song's level around [time]. */
    fun level(time: Double): Double {
        if (envelope.isEmpty()) return bodyDb
        val i = min(envelope.size - 1, max(0, (time / ENVELOPE_STEP).roundToInt()))
        return envelope[i].toDouble()
    }

    /**
     * Where the song's last stretch, up to [musicEnd], quieter than [threshold]
     * dB begins: louder moments shorter than [blip] don't end it. Never before
     * [notBefore].
     */
    fun finalStretch(threshold: Double, notBefore: Double, blip: Double = 1.5): Double {
        if (envelope.isEmpty()) return musicEnd
        var k = min(envelope.size - 1, (musicEnd / ENVELOPE_STEP).toInt() - 1)
        var start = musicEnd
        var loudRun = 0
        while (k >= 0 && k * ENVELOPE_STEP >= notBefore) {
            if (envelope[k] > threshold) {
                loudRun += 1
                if (loudRun * ENVELOPE_STEP > blip) break
            } else {
                loudRun = 0
                start = k * ENVELOPE_STEP
            }
            k -= 1
        }
        return max(start, notBefore)
    }

    /** Seconds between [from] and [to] heard above [threshold] dB. */
    fun secondsAbove(threshold: Double, from: Double, to: Double): Double {
        if (envelope.isEmpty() || to <= from) return 0.0
        val first = max(0, (from / ENVELOPE_STEP).toInt())
        val last = min(envelope.size, (to / ENVELOPE_STEP).toInt())
        if (first >= last) return 0.0
        var count = 0
        for (i in first until last) if (envelope[i] > threshold) count++
        return count * ENVELOPE_STEP
    }

    /** The beat grid measured nearest [time]: the end grids, then the intro and outro ones. */
    fun gridNear(time: Double): BeatGrid? =
        (grids + listOfNotNull(intro, outro)).minByOrNull { abs(it.anchor - time) }

    val summary: String
        get() {
            val parts = mutableListOf(
                "dur ${duration.s1}", "music ${musicStart.s2}-${musicEnd.s2}",
                "body ${bodyDb.s1} dB", "ending ${ending.name.lowercase()}",
            )
            if (hiddenTail > 0) parts += "left out ${hiddenTail.s1} s after a long silence"
            outroStart?.let { parts += "outro from ${it.s1}" }
            fadeCue?.let { parts += "fade -8dB at ${it.s1}" }
            parts += "intro reaches body at ${introEnd.s1}"
            parts += bpm?.let { "bpm ${it.s1} conf ${tempoConfidence.s2}" }
                ?: "no tempo (conf ${tempoConfidence.s2})"
            intro?.let { parts += "intro grid ${it.bpm.s1} bpm @${it.anchor.s2} str ${it.strength.s2}" }
            outro?.let { parts += "outro grid ${it.bpm.s1} bpm @${it.anchor.s2} str ${it.strength.s2}" }
            if (grids.isNotEmpty()) {
                parts += "${grids.size} end grids (str ${grids.joinToString(" ") { it.strength.s1 }})"
            }
            return parts.joinToString(", ")
        }

    companion object {
        /** Bumped whenever the measurements change meaning, so older results are measured again. */
        const val CURRENT_VERSION = 1
        const val ENVELOPE_STEP = 0.5
    }
}

internal val Double.s1: String get() = "%.1f".format(java.util.Locale.ROOT, this)
internal val Double.s2: String get() = "%.2f".format(java.util.Locale.ROOT, this)

/**
 * The measurements themselves, on mono samples. Pure functions, so tests can
 * feed them made-up signals.
 */
object MixAnalyzer {
    /** The rate songs are decoded at for analysis: enough for loudness and onsets, half the work of 44.1 kHz. */
    const val SAMPLE_RATE = 22_050.0

    fun analyze(samples: FloatArray, sampleRate: Double = SAMPLE_RATE): MixAnalysis =
        MixMeasurer(sampleRate).apply { add(samples, 0, samples.size) }.finish()

    /**
     * The measurements from what a [MixMeasurer] kept of a song: the power of
     * each frame of [frameSeconds] (false in [heard] where it was left out) and
     * the spectral flux of each [Onsets.HOP], over [totalSamples] samples.
     */
    internal fun analyze(
        power: FloatArray,
        flux: FloatArray,
        totalSamples: Long,
        sampleRate: Double,
        frameSeconds: Double = Levels.FRAME,
        heard: BooleanArray? = null,
    ): MixAnalysis {
        val duration = totalSamples / sampleRate
        val levels = Levels(power, duration, frameSeconds, heard)
        val onsets = Onsets(if (totalSamples > Onsets.WINDOW * 2) flux else FloatArray(0), sampleRate)
        var analysis = MixAnalysis(
            duration = duration, musicStart = levels.musicStart, musicEnd = levels.musicEnd,
            bodyDb = levels.bodyDb, ending = levels.ending, outroStart = levels.outroStart,
            fadeCue = levels.fadeCue, introEnd = levels.introEnd,
            envelope = levels.envelope, hiddenTail = levels.hiddenTail,
        )
        if (levels.musicEnd - levels.musicStart <= 20) return analysis
        val tempo = onsets.tempo(levels.musicStart + 2, levels.musicEnd - 2)
        analysis = analysis.copy(tempoConfidence = tempo.second)
        val period = tempo.first ?: return analysis
        // The grids are searched where transitions happen: the first and the last half minute of music.
        val introTo = min(levels.musicStart + 30, levels.musicEnd)
        val intro = onsets.grid(levels.musicStart, introTo, period)
        val outroTo = if (levels.ending == MixEnding.FADE) (levels.fadeCue ?: levels.musicEnd) else levels.musicEnd
        val outro = onsets.grid(max(levels.musicStart, outroTo - 30), outroTo, period)
        // Further back, every 12 s, a narrower search around the outro's own tempo.
        val refined = outro?.period ?: period
        val grids = mutableListOf<BeatGrid>()
        var windowEnd = levels.musicEnd
        val earliest = max(levels.musicStart, levels.musicEnd - 170)
        while (windowEnd - 24 >= earliest) {
            onsets.grid(windowEnd - 24, windowEnd, refined, spread = 0.008)?.let { grids += it }
            windowEnd -= 12
        }
        return analysis.copy(bpm = 60 / period, intro = intro, outro = outro, grids = grids)
    }

    // MARK: Loudness over time

    /**
     * Loudness over time, from the power of each frame of the song: [FRAME]
     * long, or as near as whole samples allow ([frameSeconds]). Frames false
     * in [heard] were left out: they carry a stand-in level, and the usual
     * level is taken from the heard ones only.
     */
    internal class Levels(
        power: FloatArray,
        duration: Double,
        private val frameSeconds: Double = FRAME,
        private val heard: BooleanArray? = null,
    ) {
        var musicStart = 0.0
        var musicEnd = 0.0
        var bodyDb = -100.0
        var ending = MixEnding.HARD
        var outroStart: Double? = null
        var fadeCue: Double? = null
        var introEnd = 0.0
        var envelope: List<Float> = emptyList()
        var hiddenTail = 0.0

        init {
            measure(power, duration)
        }

        private fun measure(power: FloatArray, duration: Double) {
            val frameCount = power.size
            if (frameCount < 4) return
            val db = FloatArray(frameCount) { db(power[it]) }
            // Frames are timed by their real length: 50 ms at 22.05 kHz is 1102.5
            // samples, a frame is 1102, and timing them at 50 ms ran 1.6 s late an hour in.
            fun time(i: Int) = i * frameSeconds
            fun isHeard(i: Int) = heard?.get(i) ?: true

            // A first pass with a fixed floor finds the music, the body level, then the real floor.
            val rough = audibleRange(db, -55f) ?: (0 until frameCount)
            var body = percentile(rough.filter { isHeard(it) }.map { db[it] }.filter { it > -70f }, 0.75) ?: -20f
            bodyDb = body.toDouble()
            val floor = min(-40f, max(-60f, body - 35f))
            val range = audibleRange(db, floor) ?: rough
            musicStart = time(range.first)
            musicEnd = min(time(range.last + 1), duration)
            // A long silence in the second half (a hidden track after it) ends the song there.
            val gapFrames = (4 / frameSeconds).toInt()
            val half = range.first + (range.last + 1 - range.first) / 2
            var run = 0
            var gapStart: Int? = null
            for (j in half..range.last) {
                if (db[j] <= floor) {
                    run += 1
                    if (run == gapFrames) gapStart = j - run + 1
                } else {
                    run = 0
                }
            }
            gapStart?.let {
                if (time(it) < musicEnd) {
                    hiddenTail = musicEnd - time(it)
                    musicEnd = time(it)
                }
            }

            // The smoothed envelope: mean power over the second centred on each 0.1 s step.
            val perHop = (SMOOTH_HOP / frameSeconds).roundToInt()
            val halfWindow = (0.5 / frameSeconds).roundToInt()
            val smooth = ArrayList<Float>(frameCount / perHop + 1)
            val smoothHeard = ArrayList<Boolean>(frameCount / perHop + 1)
            var i = 0
            while (i < frameCount) {
                val lo = max(0, i - halfWindow)
                val hi = min(frameCount, i + halfWindow)
                var sum = 0f
                var allHeard = true
                for (j in lo until hi) {
                    sum += power[j]
                    if (!isHeard(j)) allHeard = false
                }
                smooth += db(sum / (hi - lo))
                smoothHeard += allHeard
                i += perHop
            }
            val smoothStep = perHop * frameSeconds
            fun smoothTime(k: Int) = k * smoothStep
            val startK = (musicStart / smoothStep).toInt()
            val endK = min(smooth.size - 1, (musicEnd / smoothStep).toInt())
            val measured = endK > startK + 20
            if (measured) {
                // The usual level as heard, over seconds: short frames between the hits of a sparse
                // beat would put it at the quiet underneath.
                val heardSmooth = (startK..endK).filter { smoothHeard[it] }.map { smooth[it] }
                body = percentile(heardSmooth, 0.75) ?: body
                bodyDb = body.toDouble()
            }
            // What was left out sits at the usual level as heard over seconds, which a stand-in
            // per frame can't give: on beat-driven music that runs several dB under it.
            for (k in smooth.indices) if (!smoothHeard[k]) smooth[k] = body
            val envelopeCount = ((smooth.size - 1) * smoothStep / MixAnalysis.ENVELOPE_STEP).toInt() + 1
            envelope = List(envelopeCount) { e ->
                val k = min(smooth.size - 1, (e * MixAnalysis.ENVELOPE_STEP / smoothStep).roundToInt())
                (smooth[k] * 10).roundToInt() / 10f
            }
            if (!measured) {
                introEnd = musicStart
                return
            }

            introEnd = musicStart
            for (k in startK..endK) {
                if (smooth[k] >= body - 6) {
                    introEnd = smoothTime(k)
                    break
                }
            }

            // The ending: from the end back to the last moment near the usual level.
            var lastLoud = endK
            while (lastLoud > startK && smooth[lastLoud] < body - 3) lastLoud -= 1
            val tailLength = musicEnd - smoothTime(lastLoud)
            if (tailLength <= 1.6) {
                ending = MixEnding.HARD
                return
            }
            outroStart = smoothTime(lastLoud)
            // A fade keeps falling; a quieter outro or a held chord wanders or holds. Compared a
            // second apart, so the pulse of the beat inside the one-second window doesn't count.
            val secondApart = (1 / smoothStep).roundToInt()
            var falling = 0
            var steps = 0
            var k = lastLoud
            while (k + secondApart <= endK) {
                steps += 1
                if (smooth[k + secondApart] <= smooth[k] + 1) falling += 1
                k += secondApart
            }
            val midpoint = min(endK, (lastLoud + endK) / 2)
            val fallsSteadily = steps >= 3 && falling.toDouble() / steps >= 0.75
            if (tailLength >= 3.5 && fallsSteadily && smooth[midpoint] <= body - 4) {
                ending = MixEnding.FADE
                for (j in lastLoud..endK) {
                    if (smooth[j] <= body - 8) {
                        fadeCue = smoothTime(j)
                        break
                    }
                }
            } else {
                ending = MixEnding.DECAY
            }
        }

        companion object {
            /** Short frames for finding where sound starts and stops. */
            const val FRAME = 0.05

            /** A one-second moving window, every 0.1 s, for the shape of fades and intros. */
            const val SMOOTH_HOP = 0.1

            fun db(power: Float): Float = if (power > 1e-10f) 10 * log10(power) else -100f

            /**
             * The frames between the first and the last with sound above [floor], two in a row
             * so a lone click isn't taken for music.
             */
            fun audibleRange(db: FloatArray, floor: Float): IntRange? {
                if (db.size <= 2) return null
                val first = (0 until db.size - 1).firstOrNull { db[it] > floor && db[it + 1] > floor }
                    ?: return null
                val last = (db.size - 1 downTo 1).firstOrNull { db[it] > floor && db[it - 1] > floor }
                    ?: return null
                if (last <= first) return null
                return first..last
            }

            fun percentile(values: List<Float>, p: Double): Float? {
                if (values.isEmpty()) return null
                val sorted = values.sorted()
                return sorted[min(sorted.size - 1, ((sorted.size - 1) * p).toInt())]
            }
        }
    }

    // MARK: Onsets, tempo and beat grids

    /** Onsets, tempo and beat grids, from the spectral flux of each [HOP] of the song. */
    internal class Onsets(flux: FloatArray, sampleRate: Double) {
        /** Onset strength per hop: spectral flux, with the local average taken away. */
        val values: FloatArray
        val fps = sampleRate / HOP

        /** The flux of a hop belongs to the moment its window's centre reaches, half a window in. */
        val offset = (WINDOW / 2) / sampleRate

        init {
            values = if (flux.isEmpty()) FloatArray(0) else strength(flux)
        }

        private fun strength(flux: FloatArray): FloatArray {
            val count = flux.size
            // Take away the moving average (0.4 s) so only peaks above the texture remain.
            val span = max(1, (0.2 * fps).toInt())
            val prefix = DoubleArray(count + 1)
            for (i in 0 until count) prefix[i + 1] = prefix[i] + flux[i]
            val onset = FloatArray(count)
            for (i in 0 until count) {
                val lo = max(0, i - span)
                val hi = min(count, i + span + 1)
                val mean = ((prefix[hi] - prefix[lo]) / (hi - lo)).toFloat()
                onset[i] = max(0f, flux[i] - mean)
            }
            // A light smoothing keeps a peak from falling between two hops.
            return FloatArray(count) { i ->
                val a = onset[max(0, i - 1)]
                val b = onset[i]
                val c = onset[min(count - 1, i + 1)]
                0.25f * a + 0.5f * b + 0.25f * c
            }
        }

        fun index(time: Double) = (time - offset) * fps
        fun time(index: Double) = index / fps + offset

        fun valueAt(index: Double): Float {
            if (index < 0) return 0f
            val i = index.toInt()
            if (i + 1 >= values.size) return 0f
            val f = (index - i).toFloat()
            return values[i] * (1 - f) + values[i + 1] * f
        }

        /**
         * The song's beat period in seconds, by autocorrelation of the onsets between [from]
         * and [to], each candidate scored with its multiples and leaning towards 120 BPM the
         * way listeners do when a tempo could be heard as half or double.
         */
        fun tempo(from: Double, to: Double): Pair<Double?, Double> {
            val lo = max(0, index(from).toInt())
            val hi = min(values.size, index(to).toInt())
            if (hi - lo <= (fps * 15).toInt()) return null to 0.0
            val count = hi - lo
            val maxLag = (fps * 4).toInt() + 2
            if (count <= maxLag * 2) return null to 0.0
            val acf = DoubleArray(maxLag + 1)
            for (lag in 0..maxLag) {
                var dot = 0.0
                for (i in 0 until count - lag) dot += values[lo + i].toDouble() * values[lo + i + lag]
                acf[lag] = dot / (count - lag)
            }
            if (acf[0] <= 0) return null to 0.0
            val normal = DoubleArray(acf.size) { acf[it] / acf[0] }
            fun r(lag: Double): Double {
                val i = lag.toInt()
                if (i + 1 >= normal.size) return 0.0
                val f = lag - i
                return normal[i] * (1 - f) + normal[i + 1] * f
            }
            var bestScore = -1.0
            var bestBpm = 0.0
            var bpm = 60.0
            while (bpm <= 200) {
                val lag = fps * 60 / bpm
                val comb = r(lag) + r(2 * lag) / 2 + r(3 * lag) / 3 + r(4 * lag) / 4
                val octaves = ln(bpm / 120) / ln(2.0)
                val prior = exp(-0.5 * (octaves / 0.9) * (octaves / 0.9))
                val score = comb * prior
                if (score > bestScore) {
                    bestScore = score
                    bestBpm = bpm
                }
                bpm += 0.05
            }
            // Confidence: how far the chosen lag stands above the typical correlation.
            val lagFrom = (fps * 60 / 200).toInt()
            val lagTo = (fps * 60 / 60).toInt()
            val typical = (lagFrom..lagTo).map { normal[it] }.sorted()[(lagTo - lagFrom + 1) / 2]
            val confidence = max(0.0, r(fps * 60 / bestBpm) - typical)
            if (bestBpm <= 0) return null to confidence
            return 60 / bestBpm to confidence
        }

        /**
         * The beat grid within [from]-[to]: the period within 3 % of [period] and the phase
         * whose beats land on the strongest onsets.
         */
        fun grid(from: Double, to: Double, period: Double, spread: Double = 0.03): BeatGrid? {
            val lo = index(from)
            val hi = index(to)
            val approx = period * fps
            if (hi - lo <= approx * 8) return null
            val a = max(0, lo.toInt())
            val b = min(values.size, hi.toInt())
            if (b <= a) return null
            var total = 0.0
            for (i in a until b) total += values[i]
            val mean = (total / (b - a)).toFloat()
            if (mean <= 0) return null
            var bestScore = -1f
            var bestPeriod = approx
            var bestPhase = 0.0
            var scale = 1 - spread
            while (scale <= 1 + spread) {
                val p = approx * scale
                val beats = ((hi - lo) / p).toInt()
                var phase = 0.0
                while (phase < p) {
                    var sum = 0f
                    for (k in 0 until beats) sum += valueAt(lo + phase + k * p)
                    val score = sum / max(1, beats)
                    if (score > bestScore) {
                        bestScore = score
                        bestPeriod = p
                        bestPhase = phase
                    }
                    phase += 0.25
                }
                scale += 0.0005
            }
            return BeatGrid(
                period = bestPeriod / fps,
                anchor = time(lo + bestPhase),
                strength = (bestScore / mean).toDouble(),
            )
        }

        companion object {
            const val HOP = 256
            const val WINDOW = 1024
        }
    }

    /** An in-place radix-2 complex FFT of one fixed size, its tables built once. */
    internal class Fft(private val n: Int) {
        private val cosTable = FloatArray(n / 2) { cos(-2 * PI * it / n).toFloat() }
        private val sinTable = FloatArray(n / 2) { sin(-2 * PI * it / n).toFloat() }
        private val reversed = IntArray(n).also { table ->
            val bits = Integer.numberOfTrailingZeros(n)
            for (i in 0 until n) table[i] = Integer.reverse(i) ushr (32 - bits)
        }

        init {
            require(n > 1 && n and (n - 1) == 0) { "FFT size must be a power of two" }
        }

        fun transform(re: FloatArray, im: FloatArray) {
            for (i in 0 until n) {
                val j = reversed[i]
                if (i < j) {
                    val tr = re[i]; re[i] = re[j]; re[j] = tr
                    val ti = im[i]; im[i] = im[j]; im[j] = ti
                }
            }
            var size = 2
            while (size <= n) {
                val half = size / 2
                val step = n / size
                var start = 0
                while (start < n) {
                    var t = 0
                    for (k in start until start + half) {
                        val wr = cosTable[t]
                        val wi = sinTable[t]
                        val odd = k + half
                        val xr = re[odd] * wr - im[odd] * wi
                        val xi = re[odd] * wi + im[odd] * wr
                        re[odd] = re[k] - xr
                        im[odd] = im[k] - xi
                        re[k] += xr
                        im[k] += xi
                        t += step
                    }
                    start += size
                }
                size *= 2
            }
        }
    }
}

/**
 * Takes a song's samples as they are decoded and keeps only what
 * [MixAnalyzer] measures from them: the power of each 50 ms frame and the
 * spectral flux of each 256-sample hop. That is under 500 bytes for each second
 * of song, where the samples themselves are 88 KB, so no song is ever held
 * whole in memory. Holding it whole cost about 5 MB a minute, twice that while
 * it was copied out, and ran phones out of memory on hour-long mixes.
 *
 * The same samples measured here in pieces or all at once give the same numbers.
 *
 * [skipTo] leaves a stretch unheard, the middle of a long song: it is filled
 * in at the song's usual level, so it neither ends the music early nor reads as
 * a silence before a hidden track, it carries no onsets, and the usual level is
 * measured from what was heard.
 */
internal class MixMeasurer(private val sampleRate: Double = MixAnalyzer.SAMPLE_RATE) {
    private val frameLength = max(1, (sampleRate * MixAnalyzer.Levels.FRAME).toInt())

    /** Samples into the song so far, the skipped ones included. */
    var position = 0L
        private set

    // Loudness: the power of each frame, NaN for one that was not all heard.
    private val power = Floats()
    private var frameSum = 0.0
    private var frameFill = 0
    private var frameHeard = true

    // Onsets: the last window of samples, and the spectrum of the hop before.
    private val window = MixAnalyzer.Onsets.WINDOW
    private val hop = MixAnalyzer.Onsets.HOP
    private val ring = FloatArray(window)
    private var run = 0
    private val hann = FloatArray(window) { (0.5 - 0.5 * cos(2 * PI * it / window)).toFloat() }

    // Up to 8 kHz: drums and attacks, without cymbal hiss swamping them.
    private val bins = min(window / 2, (8000 / sampleRate * window).toInt())
    private val fft = MixAnalyzer.Fft(window)
    private val re = FloatArray(window)
    private val im = FloatArray(window)
    private var previous = FloatArray(bins)
    private var magnitude = FloatArray(bins)
    private var previousHeard = true
    private val flux = Floats()

    fun add(samples: FloatArray, from: Int, to: Int) {
        for (i in from until to) add(samples[i])
    }

    fun add(sample: Float) {
        val at = position
        ring[(at % window).toInt()] = sample
        if (run < window) run++
        frameSum += sample * sample
        if (++frameFill == frameLength) {
            power.add(if (frameHeard) (frameSum / frameLength).toFloat() else Float.NaN)
            frameSum = 0.0
            frameFill = 0
            frameHeard = true
        }
        position = at + 1
        val end = at + 1
        if (end >= window && (end - window) % hop == 0L) {
            val index = ((end - window) / hop).toInt()
            while (flux.size < index) flux.add(0f)
            if (run >= window) {
                flux.add(spectralFlux(end - window))
            } else {
                // The window reaches back into a skipped stretch.
                flux.add(0f)
                previousHeard = false
            }
        }
    }

    /** Leaves out everything up to [seconds] into the song: the next sample added is heard there. */
    fun skipTo(seconds: Double) {
        val target = (seconds * sampleRate).roundToLong()
        if (target <= position) return
        val targetFrame = target / frameLength
        frameHeard = if (targetFrame > power.size) {
            while (power.size < targetFrame) power.add(Float.NaN)
            target % frameLength == 0L
        } else {
            false
        }
        frameFill = (target % frameLength).toInt()
        frameSum = 0.0
        run = 0
        position = target
    }

    fun finish(): MixAnalysis {
        val levels = power.toArray()
        val heard = BooleanArray(levels.size) { !levels[it].isNaN() }
        fillUnheard(levels)
        return MixAnalyzer.analyze(
            levels, flux.toArray(), position, sampleRate,
            frameSeconds = frameLength / sampleRate,
            heard = if (heard.all { it }) null else heard,
        )
    }

    /** Positive change in log magnitude, up to 8 kHz, from the hop before to the window at [start]. */
    private fun spectralFlux(start: Long): Float {
        var index = (start % window).toInt()
        for (i in 0 until window) {
            re[i] = ring[index] * hann[i]
            im[i] = 0f
            if (++index == window) index = 0
        }
        fft.transform(re, im)
        var sum = 0f
        for (k in 1 until bins) {
            // Log compression, so quiet attacks count, not only the loudest.
            val m = ln(1f + 100f * sqrt(re[k] * re[k] + im[k] * im[k]))
            magnitude[k] = m
            val rise = m - previous[k]
            if (rise > 0) sum += rise
        }
        val swap = previous
        previous = magnitude
        magnitude = swap
        // The first hop after a skip has nothing heard to rise from.
        val value = if (previousHeard) sum else 0f
        previousHeard = true
        return value
    }

    /**
     * Unheard frames at the level of the heard ones (75th percentile of those
     * with sound), so they neither end the music nor make a silence; the usual
     * level itself is taken from heard frames only.
     */
    private fun fillUnheard(levels: FloatArray) {
        if (levels.none { it.isNaN() }) return
        val heard = levels.filter { !it.isNaN() && MixAnalyzer.Levels.db(it) > -70f }.sorted()
        val fill = if (heard.isEmpty()) 0f else heard[((heard.size - 1) * 0.75).toInt()]
        for (i in levels.indices) if (levels[i].isNaN()) levels[i] = fill
    }

    /** A growable float array: a boxed list of an hour's hops would be several times the size. */
    private class Floats {
        private var values = FloatArray(4096)
        var size = 0
            private set

        fun add(value: Float) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = value
        }

        fun toArray(): FloatArray = values.copyOf(size)
    }
}
