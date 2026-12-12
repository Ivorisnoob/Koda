package com.ivor.ivormusic.service

import com.ivor.ivormusic.data.AudioProfile
import com.ivor.ivormusic.data.sustainedFadeMs
import org.junit.Assert.*
import org.junit.Test

class AutoMixTest {
    @Test fun `a self mix must leave the intro clear of the next preparation window`() {
        assertFalse(safeLoop(20_000, 3_000, 3_000, 0))
        assertFalse(safeLoop(30_000, 20_000, 4_000, 6_000))
        assertFalse(safeLoop(30_000, 10_000, 10_000, 0))
        assertTrue(safeLoop(180_000, 16_000, 12_000, 1_500))
    }

    private val outgoing = AudioProfile(
        songId = "a", tailFadeMs = 12_000, outroBpm = 120f, outroTempoConfidence = 0.9f
    )
    private val incoming = AudioProfile(songId = "b", bpm = 120f, tempoConfidence = 0.9f)
    private fun plan(a: AudioProfile = outgoing, b: AudioProfile? = incoming) =
        TransitionPlanner.plan(3_000, 15_000, a, b, 180_000)

    @Test fun `finds a recorded fade through drum hits but rejects a cut to silence`() {
        val fade = FloatArray(600) { (1f - it / 600f) * if (it % 5 == 0) 1f else 0.55f }
        assertEquals(12_000L, sustainedFadeMs(fade, 20, 0.002f))
        val cut = FloatArray(600) { if (it < 200) 1f else 0f }
        assertEquals(0L, sustainedFadeMs(cut, 20, 0.002f))
        assertEquals(0L, sustainedFadeMs(floatArrayOf(), 20, 0.002f))
    }

    @Test fun `long fade rides the recording only for compatible measured pairs`() {
        assertEquals(TransitionStyle.FADE_RIDE, plan().style)
        assertEquals(9_000L, plan().overlapMs)
        assertEquals(1_000L, plan(b = null).overlapMs)
        assertEquals(1_000L, plan(b = incoming.copy(bpm = 93f)).overlapMs)
        assertEquals(1_000L, plan(outgoing.copy(tailFadeMs = 2_000)).overlapMs)
    }

    @Test fun `measured dead air wins over decay and a late seek still skips it`() {
        val skip = plan(outgoing.copy(tailFadeMs = 18_000, trailingSilenceMs = 18_000))
        assertEquals(TransitionPlan.Reason.SILENCE_SKIP, skip.reason)
        assertSame(skip, skip.atRemaining(8_000))
    }

    @Test fun `missed cue drops effects and timing without resurrecting a gapless plan`() {
        val ride = plan()
        assertSame(ride, ride.atRemaining(ride.overlapMs))
        assertEquals(TransitionPlan(3_000, 0, TransitionPlan.Reason.FALLBACK), ride.atRemaining(4_000))
        val album = TransitionPlan(0, 0, TransitionPlan.Reason.PRESERVE_ALBUM)
        assertSame(album, album.atRemaining(100))
    }

    @Test fun `pulse uses the incoming grid and disappears on late fallback`() {
        val mix = plan(b = incoming.copy(beatOffsetMs = 120L))
        val beat = requireNotNull(mix.beat)
        assertEquals(1f, beat.phase(100L), 0f)
        assertEquals(0f, beat.phase(620L), 0f)
        assertEquals(0.5f, beat.phase(870L), 0f)
        assertNull(mix.atRemaining(2_000L).beat)
        assertNull(plan(b = null).beat)
    }

    @Test fun `gain curves stay monotone and reach both endpoints`() {
        for (style in TransitionStyle.entries) {
            val out = (0..100).map { style.outgoingGain(it / 100f) }
            val inc = (0..100).map { style.incomingGain(it / 100f) }
            assertTrue(out.zipWithNext().all { (a, b) -> a >= b })
            assertTrue(inc.zipWithNext().all { (a, b) -> a <= b })
            assertEquals(1f, out.first(), 0f)
            assertEquals(0f, out.last(), 0.0001f)
            assertEquals(0f, inc.first(), 0f)
            assertEquals(1f, inc.last(), 0.0001f)
            if (style != TransitionStyle.FADE_RIDE) {
                out.zip(inc).forEach { (a, b) -> assertEquals(1f, a * a + b * b, 0.0001f) }
            }
        }
        assertEquals(1f, TransitionStyle.FADE_RIDE.outgoingGain(0.6f), 0f)
        assertEquals(1f, TransitionStyle.FADE_RIDE.incomingGain(0.7f), 0f)
    }
}
