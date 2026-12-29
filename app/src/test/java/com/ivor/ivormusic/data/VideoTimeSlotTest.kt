package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoTimeSlotTest {
    private fun video(id: String, minutes: Int, live: Boolean = false) = VideoItem(
        videoId = id, title = id, channelName = "A", thumbnailUrl = null, duration = minutes * 60L, viewCount = "",
        isLive = live,
    )

    @Test
    fun `each length lands in exactly one slot, and live or unknown in none`() {
        val slots = VideoTimeSlot.entries - VideoTimeSlot.ANY
        for (minutes in listOf(5, 11, 12, 33, 34, 300)) assertEquals(1, slots.count { it.fits(video("v", minutes)) })
        assertEquals(0, slots.count { it.fits(video("live", 20, live = true)) })
        assertEquals(0, slots.count { it.fits(video("unknown", 0)) })
    }
}
