package com.ivor.ivormusic.data

import kotlin.math.sqrt

/**
 * Look through individual drum hits using half-second RMS buckets. Require
 * progressive loss in both halves. A loud passage followed by digital zero
 * or a single quiet break is not a recorded fade.
 */
internal fun sustainedFadeMs(envelope: FloatArray, windowMs: Int, silence: Float): Long {
    val step = 500 / windowMs
    val count = envelope.size / step
    if (count < 16) return 0L
    val levels = FloatArray(count) { index ->
        val start = envelope.size - (count - index) * step
        var power = 0f
        for (i in start until start + step) power += envelope[i] * envelope[i]
        sqrt(power / step)
    }
    val peak = levels.max()
    if (peak <= silence || levels.last() > peak * 0.15f) return 0L
    for (start in 0..count - 16) {
        val initial = levels[start]
        if (initial < peak * 0.6f) continue
        val length = count - start
        val middle = levels[start + length / 2]
        if (middle !in initial * 0.15f..initial * 0.75f) continue
        if (levels[start + 3 * length / 4] !in silence..middle * 0.85f) continue
        val falls = (start + 1 until count).count { levels[it] < levels[it - 1] }
        if (falls >= length * 0.65f) return length * 500L
    }
    return 0L
}
