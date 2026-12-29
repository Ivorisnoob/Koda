package com.ivor.ivormusic.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueReorderTest {
    /** A 70px row at [top] in a 1000px list, carried [travel] from where it was picked up. */
    private fun speed(top: Float, travel: Float) = reorderScrollSpeed(
        top = top, bottom = top + 70f, viewportStart = 0f, viewportEnd = 1000f,
        travel = travel, slop = 8f, edgeZone = 100f, maxSpeed = 800f,
    )

    @Test
    fun `a row picked up inside an edge zone does not send the list off`() {
        assertEquals(0f, speed(top = 930f, travel = 0f), 0f)
        assertEquals(0f, speed(top = 905f, travel = -25f), 0f)
        assertEquals(0f, speed(top = 25f, travel = 25f), 0f)
    }

    @Test
    fun `the list follows a row carried to an edge, faster the deeper it goes`() {
        assertEquals(0f, speed(top = 500f, travel = -300f), 0f)
        assertTrue(speed(top = 20f, travel = -300f) < speed(top = 80f, travel = -300f))
        assertEquals(-800f, speed(top = -200f, travel = -700f), 0f)
        assertEquals(800f, speed(top = 1100f, travel = 700f), 0f)
    }

    @Test
    fun `a taller neighbour does not move the held row off the finger`() {
        assertEquals(90f, slotShift(offset = 0, size = 70, targetOffset = 70, targetSize = 90), 0f)
        assertEquals(-90f, slotShift(offset = 90, size = 70, targetOffset = 0, targetSize = 90), 0f)
    }
}
