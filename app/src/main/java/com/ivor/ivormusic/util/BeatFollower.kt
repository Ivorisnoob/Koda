package com.ivor.ivormusic.util

/**
 * Turns the visualizer's band levels into one kick per beat, 0 to 1.
 *
 * It answers how far the bass stands above its own recent average, not how
 * loud it is: a loud song's bass never leaves the top of the scale, and a
 * piece following the level itself would swell once and stay there.
 */
class BeatFollower {
    private var average = 0f
    private var kick = 0f

    /** [bands] is empty when no audio has arrived lately. [seconds] since the last call. */
    fun next(bands: FloatArray, seconds: Float): Float {
        val low = (bands.size / 6).coerceAtLeast(1).coerceAtMost(bands.size)
        var bass = 0f
        for (i in 0 until low) bass += bands[i]
        if (low > 0) bass /= low
        val rise = ((bass - average) * RISE).coerceIn(0f, 1f)
        average += (bass - average) * (seconds / AVERAGE_SECONDS).coerceIn(0f, 1f)
        // Up at once, so it lands on the beat, and down like something heavy.
        kick = maxOf(rise, kick - seconds / FALL_SECONDS).coerceIn(0f, 1f)
        return kick
    }

    private companion object {
        const val RISE = 4f
        const val AVERAGE_SECONDS = 0.6f
        const val FALL_SECONDS = 0.32f
    }
}
