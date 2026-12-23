package com.ivor.ivormusic.service

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceShortenerTest {

    private val rate = 48_000

    private fun ms(value: Int) = rate * value / 1000

    /** Stereo: [loudMs] of tone, [quietMs] of room tone, [loudMs] of tone. */
    private fun speech(loudMs: Int, quietMs: Int): ShortArray {
        val loud = ms(loudMs)
        val quiet = ms(quietMs)
        return ShortArray((loud * 2 + quiet) * 2) { sample ->
            val frame = sample / 2
            val inPause = frame in loud until loud + quiet
            if (inPause) (frame % 200).toShort() else (4000 + frame % 3000).toShort()
        }
    }

    private fun run(input: ShortArray, pushFrames: Int): Pair<SilenceShortener, ShortArray> {
        val shortener = SilenceShortener(rate, 2)
        val out = ArrayList<Short>()
        fun take() {
            for (i in 0 until shortener.outputSamples) out += shortener.output[i]
            shortener.clearOutput()
        }
        for (start in input.indices step pushFrames * 2) {
            val piece = input.copyOfRange(start, minOf(start + pushFrames * 2, input.size))
            shortener.push(piece, piece.size)
            take()
        }
        shortener.drain()
        take()
        return shortener to out.toShortArray()
    }

    @Test
    fun `the gap between two words is left exactly as it was`() {
        val input = speech(loudMs = 200, quietMs = 300)
        val (shortener, out) = run(input, 1024)
        assertArrayEquals(input, out)
        assertEquals(5000.0, shortener.inputFrameAt(5000.0), 0.0)
    }

    @Test
    fun `a long pause is hurried and the speech around it is untouched`() {
        val input = speech(loudMs = 200, quietMs = 2250)
        val (_, out) = run(input, 1024)
        // 250 ms kept, 2000 ms at four times the speed.
        assertEquals(ms(400 + 250 + 500) * 2, out.size)
        val loud = ms(200) * 2
        assertArrayEquals(input.copyOf(loud), out.copyOf(loud))
        assertArrayEquals(
            input.copyOfRange(input.size - loud, input.size),
            out.copyOfRange(out.size - loud, out.size)
        )
    }

    @Test
    fun `the clock runs smoothly through a pause and is exact when speech returns`() {
        val input = speech(loudMs = 200, quietMs = 2250)
        val (shortener, out) = run(input, 1024)
        val outFrames = out.size / 2
        assertEquals((input.size / 2 - ms(200)).toDouble(), shortener.inputFrameAt((outFrames - ms(200)).toDouble()), 0.001)
        var last = 0.0
        for (frame in 1..outFrames) {
            val now = shortener.inputFrameAt(frame.toDouble())
            assertTrue(now - last in 0.999..SilenceShortener.SPEED + 0.001)
            last = now
        }
        assertEquals((input.size / 2).toDouble(), last, 0.001)
    }

    @Test
    fun `the size of the buffers it is fed makes no difference`() {
        val input = speech(loudMs = 120, quietMs = 1111)
        assertArrayEquals(run(input, 1024).second, run(input, 77).second)
    }
}
