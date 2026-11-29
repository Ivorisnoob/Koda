package com.ivor.ivormusic.video.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoEndClockTest {
    private val now = 1_700_000_000_000L

    @Test
    fun `the end is now plus the time left`() {
        assertEquals(now + 600_000L, videoEndsAtMs(now, 300_000L, 900_000L, 1f))
    }

    @Test
    fun `a faster speed brings the end closer`() {
        assertEquals(now + 300_000L, videoEndsAtMs(now, 300_000L, 900_000L, 2f))
        assertEquals(now + 1_200_000L, videoEndsAtMs(now, 300_000L, 900_000L, 0.5f))
    }

    @Test
    fun `an unknown length or a finished video has no end to show`() {
        assertNull(videoEndsAtMs(now, 0L, 0L, 1f))
        assertNull(videoEndsAtMs(now, 0L, -1L, 1f))
        assertNull(videoEndsAtMs(now, 900_000L, 900_000L, 1f))
    }

    @Test
    fun `a nonsense speed is read as normal speed`() {
        assertEquals(now + 600_000L, videoEndsAtMs(now, 300_000L, 900_000L, 0f))
        assertEquals(now + 600_000L, videoEndsAtMs(now, 300_000L, 900_000L, Float.NaN))
    }

    @Test
    fun `the next read waits for the end's minute to turn`() {
        val endsAt = 60_000L * 1_000 + 45_000L
        assertEquals(15_000L, msUntilEndMinuteChanges(endsAt))
        assertEquals(60_000L, msUntilEndMinuteChanges(60_000L * 1_000))
    }

    @Test
    fun `small wobbles keep the held end and real moves replace it`() {
        val hold = VideoEndClockHold(toleranceMs = 5_000L)
        assertEquals(now, hold.update(now))
        assertEquals(now, hold.update(now + 900L))
        assertEquals(now, hold.update(now - 1_200L))
        // A skip forward of ten seconds.
        assertEquals(now - 10_000L, hold.update(now - 10_000L))
        // A speed change.
        assertEquals(now + 300_000L, hold.update(now + 300_000L))
    }

    @Test
    fun `an exact end goes through however small the move`() {
        val hold = VideoEndClockHold(toleranceMs = 5_000L)
        hold.update(now)
        assertEquals(now + 200L, hold.update(now + 200L, exact = true))
    }

    @Test
    fun `losing the end clears the hold`() {
        val hold = VideoEndClockHold()
        hold.update(now)
        assertNull(hold.update(null))
        assertEquals(now + 1_000L, hold.update(now + 1_000L))
    }
}
