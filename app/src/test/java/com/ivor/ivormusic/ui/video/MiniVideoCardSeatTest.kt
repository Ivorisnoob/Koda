package com.ivor.ivormusic.ui.video

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniVideoCardSeatTest {

    private val bounds = MiniCardBounds(left = 40f, top = 100f, right = 440f, bottom = 1700f)
    private val still = Offset.Zero

    @Test
    fun `a card let go rests on the nearer side at the height it was left`() {
        val seat = bounds.seatFor(Offset(100f, 900f), still, magnet = 60f)
        assertFalse(seat.onRight)
        assertEquals(Offset(40f, 900f), bounds.rest(seat))
        assertTrue(bounds.seatFor(Offset(300f, 900f), still, magnet = 60f).onRight)
    }

    @Test
    fun `a throw carries it to the other side`() {
        assertTrue(bounds.seatFor(Offset(100f, 900f), Offset(3000f, 0f), magnet = 60f).onRight)
    }

    @Test
    fun `it takes the top and bottom exactly when close, and never rests outside`() {
        assertTrue(bounds.seatFor(Offset(440f, 1650f), still, magnet = 60f).atBottom)
        assertEquals(1f, bounds.seatFor(Offset(440f, 2500f), still, magnet = 60f).height, 0f)
        assertEquals(0f, bounds.seatFor(Offset(440f, -300f), still, magnet = 60f).height, 0f)
    }

    @Test
    fun `it follows the finger everywhere but past the top`() {
        // Past the bottom is how it is closed, past a side how it is tucked.
        assertEquals(Offset(-300f, 2000f), bounds.follow(Offset(-300f, 2000f), resist = 50f))
        val y = bounds.follow(Offset(200f, -1000f), resist = 50f).y
        assertTrue(y < 100f && y > 50f)
    }

    private val sides = bounds.copy(tuckedLeft = -500f, tuckedRight = 980f)
    private val feel = MiniCardFeel(magnet = 60f, tuck = 150f, untuck = 80f, fling = 1500f)
    private val right = MiniCardSeat(onRight = true)

    @Test
    fun `pushed far enough off a side it tucks away there`() {
        val seat = sides.release(Offset(700f, 900f), still, right, feel)
        assertTrue(seat.tucked && seat.onRight)
        assertEquals(980f, sides.rest(seat).x, 0f)
        assertFalse(sides.release(Offset(500f, 900f), still, right, feel).tucked)
        assertTrue(sides.release(Offset(-200f, 900f), still, right, feel).let { it.tucked && !it.onRight })
    }

    @Test
    fun `a flick tucks it from its own side but only lands it on the far one`() {
        assertTrue(sides.release(Offset(460f, 900f), Offset(2000f, 0f), right, feel).tucked)
        val thrown = sides.release(Offset(30f, 900f), Offset(-2000f, 0f), right, feel)
        assertFalse(thrown.tucked)
        assertFalse(thrown.onRight)
    }

    @Test
    fun `a tucked card stays for a nudge and comes out on its own side for a pull`() {
        val tucked = right.copy(tucked = true)
        val nudged = sides.release(Offset(950f, 900f), still, tucked, feel)
        assertTrue(nudged.tucked)
        assertEquals(0.5f, nudged.height, 0.001f)
        // Fast enough that the throw alone would have crossed the window.
        val pulled = sides.release(Offset(850f, 900f), Offset(-6000f, 0f), tucked, feel)
        assertFalse(pulled.tucked)
        assertTrue(pulled.onRight)
    }

    @Test
    fun `a window with no room for the card still has a rest`() {
        val tiny = MiniCardBounds(left = 40f, top = 100f, right = -80f, bottom = 20f)
        val seat = tiny.seatFor(Offset(0f, 60f), still, magnet = 10f)
        assertEquals(Offset(40f, 100f), tiny.rest(seat))
    }
}
