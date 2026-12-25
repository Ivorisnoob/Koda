package com.ivor.ivormusic.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatFollowerTest {

    private val frame = 1f / 60f

    private fun bands(bass: Float) = FloatArray(32) { if (it < 5) bass else 0.3f }

    @Test
    fun `a steady loud bass comes to rest and a beat over it kicks`() {
        val follower = BeatFollower()
        var kick = 0f
        repeat(300) { kick = follower.next(bands(0.6f), frame) }
        assertEquals(0f, kick, 0.02f)
        assertTrue(follower.next(bands(0.9f), frame) > 0.9f)
    }

    @Test
    fun `silence settles to nothing`() {
        val follower = BeatFollower()
        follower.next(bands(0.9f), frame)
        var kick = 1f
        repeat(120) { kick = follower.next(FloatArray(0), frame) }
        assertEquals(0f, kick, 0f)
    }
}
