package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionCatchUpTest {
    private val hour = 3_600_000L
    private val now = 1_000 * hour

    private fun video(id: String, channel: String, hoursAgo: Int?) = VideoItem(
        videoId = id, title = id, channelName = channel, channelId = channel, thumbnailUrl = null,
        duration = 60, viewCount = "", publishedAtMs = hoursAgo?.let { now - it * hour },
    )

    @Test
    fun `new videos are gathered by person and watched ones are not new`() {
        val feed = listOf(video("a1", "A", 1), video("b1", "B", 2), video("a2", "A", 3), video("w", "B", 4), video("old", "A", 90))
        val split = splitAtCatchUp(feed, CatchUpMark(now - 48 * hour), setOf("w"), now)
        assertEquals(listOf("A" to listOf("a1", "a2"), "B" to listOf("b1")), split.people.map { p -> p.key to p.videos.map { it.videoId } })
        assertEquals(listOf("w", "old"), split.older.map { it.videoId })
        assertTrue(split.reachedOlder)
    }

    @Test
    fun `everybody being new does not claim the end was reached`() {
        assertFalse(splitAtCatchUp(listOf(video("a", "A", 1)), CatchUpMark(now - 48 * hour), emptySet(), now).reachedOlder)
    }

    @Test
    fun `a seen video stays seen when its rounded time moves, and a late one is still new`() {
        val feed = listOf(video("a", "A", 5), video("undated", "B", null))
        val mark = CatchUpMark(now - 48 * hour).caughtUpWith(feed, now)
        val later = listOf(video("next", "A", 1), video("a", "A", 3), video("late", "B", 6), video("undated", "B", null))
        val split = splitAtCatchUp(later, mark, emptySet(), now)
        assertEquals(listOf("next", "late"), split.people.flatMap { p -> p.videos.map { it.videoId } })
    }
}
