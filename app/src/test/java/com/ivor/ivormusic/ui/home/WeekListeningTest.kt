package com.ivor.ivormusic.ui.home

import com.ivor.ivormusic.data.PlayHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WeekListeningTest {
    private val zone = ZoneOffset.UTC
    private val minute = 60_000L
    private val hour = 60 * minute
    private val today = LocalDate.of(2026, 12, 4)
    private val now = today.atStartOfDay(zone).toInstant().toEpochMilli() + 20 * hour

    private fun play(daysAgo: Long, artist: String, heard: Long?, duration: Long = 3 * minute, atHour: Int = 12) =
        PlayHistoryEntry(
            songId = "s$daysAgo$artist",
            title = "t",
            artist = artist,
            album = "a",
            timestamp = today.minusDays(daysAgo).atStartOfDay(zone).toInstant().toEpochMilli() + atHour * hour,
            duration = duration,
            listenedMs = heard,
        )

    @Test
    fun `sums each of the seven days and stops at the window`() {
        // Newest first, as the history file is read.
        val history = listOf(
            play(0, "A", 10 * minute),
            play(0, "B", 5 * minute),
            play(3, "A", 20 * minute),
            play(6, "C", 1 * minute),
            play(7, "C", 99 * minute),
        )
        val week = weekListeningFrom(history, now, zone)!!
        assertEquals(today.minusDays(6), week.firstDay)
        assertEquals(listOf(1, 0, 0, 20, 0, 0, 15).map { it * minute }, week.dayMs)
        assertEquals(36 * minute, week.totalMs)
        assertFalse(week.approximate)
        assertEquals(listOf("A", "B"), week.topArtists)
    }

    @Test
    fun `an unmeasured play counts its length and makes the total approximate`() {
        val week = weekListeningFrom(listOf(play(1, "A", null, duration = 4 * minute)), now, zone)!!
        assertEquals(4 * minute, week.totalMs)
        assertTrue(week.approximate)
    }

    @Test
    fun `a quiet week is no card`() {
        assertNull(weekListeningFrom(listOf(play(9, "A", 10 * minute)), now, zone))
        assertNull(weekListeningFrom(emptyList(), now, zone))
    }

    @Test
    fun `unknown artists are not named`() {
        val week = weekListeningFrom(listOf(play(0, "", 10 * minute), play(0, "B", minute)), now, zone)!!
        assertEquals(listOf("B"), week.topArtists)
    }
}
