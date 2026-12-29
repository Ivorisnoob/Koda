package com.ivor.ivormusic.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEndingTest {

    private fun waits(
        expanded: Boolean = true,
        pip: Boolean = false,
        background: Boolean = false,
        live: Boolean = false,
    ) = VideoEnding.waitsForCountdown(expanded, pip, background, live)

    @Test
    fun `counts down only where someone can see and stop it`() {
        assertTrue(waits())
        assertFalse(waits(expanded = false))
        assertFalse(waits(pip = true))
        assertFalse(waits(background = true))
        assertFalse(waits(live = true))
    }

    @Test
    fun `seconds start at the full count and reach zero only at the end`() {
        val countdown = VideoEnding.Countdown(endsAtMs = 18_000L, lengthMs = 8_000L)
        assertEquals(8, countdown.secondsLeft(10_000L))
        assertEquals(8, countdown.secondsLeft(10_999L))
        assertEquals(1, countdown.secondsLeft(17_999L))
        assertEquals(0, countdown.secondsLeft(18_000L))
        assertEquals(0f, countdown.fractionLeft(30_000L), 0f)
    }
}
