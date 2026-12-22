package com.ivor.ivormusic.service.automix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * AutoMix measures songs as they are decoded, without holding them, and reads
 * only the ends of a long one. Both must hear the song as reading it whole does.
 */
class MixMeasurerTest {
    private val rate = MixAnalyzer.SAMPLE_RATE

    // MixDecoder's HEAD_US and TAIL_US (it needs Android to load).
    private val headSeconds = 180.0
    private val tailSeconds = 300.0

    /** A made-up song: kicks at [bpm] over a hum, a quiet intro, and a ten-second fade-out. */
    private fun song(seconds: Double, bpm: Double, seed: Int): FloatArray {
        val random = Random(seed)
        val period = 60 / bpm
        return FloatArray((seconds * rate).toInt()) { i ->
            val t = i / rate
            if (t < 0.7) return@FloatArray 0f
            var gain = if (t < 8) 0.25 else 1.0
            if (t > seconds - 11) gain *= max(0.0, (seconds - 1 - t) / 10).pow(2)
            val phase = t % period
            val kick = if (phase < 0.06) sin(2 * PI * 60 * phase) * exp(-phase * 40) else 0.0
            val hum = 0.1 * sin(2 * PI * 220 * t) + 0.03 * (random.nextFloat() - 0.5)
            (gain * (0.6 * kick + hum)).toFloat()
        }
    }

    @Test fun `measuring a song in pieces as it decodes equals measuring it whole`() {
        val samples = song(150.0, 110.0, seed = 7)
        val measurer = MixMeasurer(rate)
        val random = Random(3)
        var i = 0
        while (i < samples.size) {
            val next = min(samples.size, i + random.nextInt(1, 5000))
            measurer.add(samples, i, next)
            i = next
        }
        assertEquals(MixAnalyzer.analyze(samples), measurer.finish())
    }

    @Test fun `a long song read only at its ends plans like the whole song`() {
        val seconds = 12 * 60.0
        val samples = song(seconds, 124.0, seed = 9)
        val whole = MixAnalyzer.analyze(samples)
        val measurer = MixMeasurer(rate)
        val head = (headSeconds * rate).toInt()
        // Not on a frame or hop boundary, as a decoder's first buffer after a seek won't be.
        val tailFrom = ((seconds - tailSeconds) * rate).toInt() + 337
        measurer.add(samples, 0, head)
        measurer.skipTo(tailFrom / rate)
        measurer.add(samples, tailFrom, samples.size)
        val ends = measurer.finish()

        assertEquals(whole.duration, ends.duration, 1e-9)
        assertEquals(whole.musicStart, ends.musicStart, 0.0)
        assertEquals(whole.musicEnd, ends.musicEnd, 0.11)
        assertEquals(whole.ending, ends.ending)
        assertNotNull(ends.fadeCue)
        assertEquals(whole.fadeCue!!, ends.fadeCue!!, 0.11)
        assertEquals(whole.introEnd, ends.introEnd, 0.11)
        assertEquals(whole.bodyDb, ends.bodyDb, 0.5)
        assertEquals(whole.bpm!!, ends.bpm!!, 0.1)
        assertEquals(whole.intro!!.anchor, ends.intro!!.anchor, 0.01)
        assertEquals(whole.outro!!.period, ends.outro!!.period, 1e-4)
        assertEquals(whole.grids.size, ends.grids.size)
        // A window a frame later may name the next beat of the same grid.
        for ((a, b) in whole.grids.zip(ends.grids)) {
            val beats = (b.anchor - a.anchor) / a.period
            assertEquals(beats.roundToInt().toDouble(), beats, 0.03)
        }
        // The unheard middle is neither a silence before a hidden track nor a level drop.
        assertEquals(0.0, ends.hiddenTail, 0.0)
        assertEquals(whole.envelope.size, ends.envelope.size)
        assertEquals(whole.bodyDb, ends.level(seconds / 2), 3.0)
        assertEquals(true, abs(ends.level(seconds - 30) - whole.level(seconds - 30)) < 0.5)
    }
}
