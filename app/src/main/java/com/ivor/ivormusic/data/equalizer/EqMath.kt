package com.ivor.ivormusic.data.equalizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The equalizer's arithmetic, shared by the audio thread that runs it and the
 * editor that draws it, so the curve on screen is the curve that is heard.
 *
 * Ten peaking filters an octave apart overlap: asking each for +6 dB gives
 * about +9 in the middle of the row, and the handles would float off the line
 * they are meant to hold. [solve] works backwards instead, finding the filter
 * gains whose *sum* passes through what was asked for at every band.
 */
object EqMath {
    /** The bands, frozen: stored curves are ten numbers in this order. */
    val FREQUENCIES = floatArrayOf(31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    val BAND_COUNT = FREQUENCIES.size

    /**
     * Two octaves wide, so neighbours join up: with ten bands all at +6 dB the
     * sound sags 0.4 dB between them, against 2.2 dB at a Q of 1.2.
     */
    const val BAND_Q = 0.7f

    /** What the editor draws at; close enough to 44.1 kHz that nobody could see the difference. */
    const val DRAWN_RATE = 48_000

    /** The most any one filter may be asked for by [solve]. */
    private const val MAX_FILTER_GAIN = 24f

    /**
     * One filter's coefficients (Audio EQ Cookbook, normalised by a0) as
     * b0, b1, b2, a1, a2 into [out] at [at]. A filter too close to the top of
     * a low sample rate passes the sound untouched.
     */
    fun coefficients(
        type: EqFilterType, frequency: Float, gain: Float, q: Float, sampleRate: Int, out: DoubleArray, at: Int = 0,
    ) {
        if (gain == 0f || frequency >= sampleRate * 0.475f) {
            out[at] = 1.0
            for (i in 1..4) out[at + i] = 0.0
            return
        }
        val a = 10.0.pow(gain / 40.0)
        val w = 2.0 * PI * frequency / sampleRate
        val c = cos(w)
        val alpha = sin(w) / (2.0 * q)
        val a0: Double
        when (type) {
            EqFilterType.PEAK -> {
                a0 = 1 + alpha / a
                out[at] = (1 + alpha * a) / a0
                out[at + 1] = -2 * c / a0
                out[at + 2] = (1 - alpha * a) / a0
                out[at + 3] = -2 * c / a0
                out[at + 4] = (1 - alpha / a) / a0
            }
            EqFilterType.LOW_SHELF, EqFilterType.HIGH_SHELF -> {
                // The two shelves are mirror images: the sign of the cosine terms.
                val s = if (type == EqFilterType.LOW_SHELF) 1.0 else -1.0
                val root = 2 * sqrt(a) * alpha
                a0 = (a + 1) + s * (a - 1) * c + root
                out[at] = a * ((a + 1) - s * (a - 1) * c + root) / a0
                out[at + 1] = s * 2 * a * ((a - 1) - s * (a + 1) * c) / a0
                out[at + 2] = a * ((a + 1) - s * (a - 1) * c - root) / a0
                out[at + 3] = s * -2 * ((a - 1) + s * (a + 1) * c) / a0
                out[at + 4] = ((a + 1) + s * (a - 1) * c - root) / a0
            }
        }
    }

    /** What the coefficients at [at] do to a tone of [frequency], in dB. */
    fun responseDb(k: DoubleArray, at: Int, frequency: Float, sampleRate: Int): Double {
        val w = 2.0 * PI * frequency / sampleRate
        val c1 = cos(w); val c2 = cos(2 * w)
        val b0 = k[at]; val b1 = k[at + 1]; val b2 = k[at + 2]; val a1 = k[at + 3]; val a2 = k[at + 4]
        val top = b0 * b0 + b1 * b1 + b2 * b2 + 2 * (b0 * b1 + b1 * b2) * c1 + 2 * b0 * b2 * c2
        val bottom = 1 + a1 * a1 + a2 * a2 + 2 * (a1 + a1 * a2) * c1 + 2 * a2 * c2
        return 10 * log10((top / bottom).coerceAtLeast(1e-12))
    }

    /** The summed response of [filters] at each of [at], in dB. */
    fun response(filters: List<EqFilter>, at: FloatArray, sampleRate: Int = DRAWN_RATE): FloatArray {
        val sum = DoubleArray(at.size)
        val k = DoubleArray(5)
        filters.forEach { f ->
            if (f.gain == 0f) return@forEach
            coefficients(f.type, f.frequency, f.gain, f.q, sampleRate, k)
            for (i in at.indices) sum[i] += responseDb(k, 0, at[i], sampleRate)
        }
        return FloatArray(at.size) { sum[it].toFloat() }
    }

    /** The ten band filters for these gains. */
    fun bandFilters(gains: FloatArray): List<EqFilter> =
        List(BAND_COUNT) { EqFilter(EqFilterType.PEAK, FREQUENCIES[it], gains[it], BAND_Q) }

    /** Evenly spaced by ear (logarithmically) from 20 Hz to 20 kHz. */
    fun logFrequencies(count: Int): FloatArray =
        FloatArray(count) { frequencyAt(it / (count - 1f)) }

    /** The frequency at a fraction of the way across the editor. */
    fun frequencyAt(fraction: Float): Float = 20f * 1000f.pow(fraction)

    fun fractionOf(frequency: Float): Float = log10(frequency / 20f) / 3f

    /**
     * The filter gains whose combined response is [wanted] at every band.
     *
     * Each filter's shape barely changes with its gain, so the sum is nearly
     * linear: one solve against the shapes at a typical gain lands close, and
     * two corrections by what is still missing bring it within a tenth of a dB.
     */
    fun solve(wanted: List<Float>): FloatArray {
        val gains = FloatArray(BAND_COUNT)
        if (wanted.all { it == 0f }) return gains
        val missing = DoubleArray(BAND_COUNT) { wanted[it].toDouble() }
        repeat(3) {
            for (i in 0 until BAND_COUNT) {
                var step = 0.0
                for (j in 0 until BAND_COUNT) step += INVERSE[i][j] * missing[j]
                gains[i] = (gains[i] + step).toFloat().coerceIn(-MAX_FILTER_GAIN, MAX_FILTER_GAIN)
            }
            val now = response(bandFilters(gains), FREQUENCIES)
            for (i in missing.indices) missing[i] = (wanted[i] - now[i]).toDouble()
        }
        // A band nobody asked anything of stays exactly out of the way of the bypass.
        for (i in gains.indices) if (abs(gains[i]) < 0.01f) gains[i] = 0f
        return gains
    }

    /** How far the response rises above the original anywhere, in dB; never negative. */
    fun peakDb(filters: List<EqFilter>): Float =
        response(filters, PEAK_POINTS).max().coerceAtLeast(0f)

    private val PEAK_POINTS = logFrequencies(160)

    /** The inverse of "what one dB on filter j does at band i", measured at 6 dB. */
    private val INVERSE: Array<DoubleArray> = run {
        val n = BAND_COUNT
        val reference = 6f
        val k = DoubleArray(5)
        val m = Array(n) { DoubleArray(2 * n) }
        for (j in 0 until n) {
            coefficients(EqFilterType.PEAK, FREQUENCIES[j], reference, BAND_Q, DRAWN_RATE, k)
            for (i in 0 until n) m[i][j] = responseDb(k, 0, FREQUENCIES[i], DRAWN_RATE) / reference
            m[j][n + j] = 1.0
        }
        for (col in 0 until n) {
            // Each filter is strongest on its own band, so no pivoting is needed.
            val pivot = m[col][col]
            for (x in 0 until 2 * n) m[col][x] /= pivot
            for (row in 0 until n) if (row != col) {
                val factor = m[row][col]
                for (x in 0 until 2 * n) m[row][x] -= factor * m[col][x]
            }
        }
        Array(n) { i -> DoubleArray(n) { j -> m[i][n + j] } }
    }
}
