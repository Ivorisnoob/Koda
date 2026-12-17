package com.ivor.ivormusic.data.recap

import com.ivor.ivormusic.data.PlayHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class RecapSplashTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 17)

    private fun play(id: String, at: LocalDateTime) = PlayHistoryEntry(
        songId = id, title = "Song $id", artist = "Artist $id", album = "",
        timestamp = at.toInstant(zone).toEpochMilli(), duration = 200_000L, listenedMs = 200_000L,
    )

    private fun year(history: List<PlayHistoryEntry>): Recap? {
        val first = LocalDate.of(2026, 1, 1)
        val period = RecapPeriod.containing(RecapKind.YEAR, first, today, DayOfWeek.MONDAY, first)
        return RecapEngine.build(period, history, zone, today)
    }

    /** [plays] plays spread over [days] days of March. */
    private fun listening(plays: Int, days: Int): List<PlayHistoryEntry> =
        List(plays) { i -> play("s${i % 7}", LocalDateTime.of(2026, 3, 1 + i % days, 9 + i / days % 12, 0)) }

    @Test
    fun decemberAnnouncesTheYearEndingAndJanuaryTheOneJustEnded() {
        assertEquals(2026, RecapSplash.year(LocalDate.of(2026, 12, 1)))
        assertEquals(2026, RecapSplash.year(LocalDate.of(2026, 12, 31)))
        assertEquals(2026, RecapSplash.year(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, RecapSplash.year(LocalDate.of(2027, 1, 31)))
    }

    @Test
    fun outsideTheSeasonThereIsNoSplash() {
        assertNull(RecapSplash.year(LocalDate.of(2026, 11, 30)))
        assertNull(RecapSplash.year(LocalDate.of(2027, 2, 1)))
        assertNull(RecapSplash.year(LocalDate.of(2026, 7, 4)))
    }

    @Test
    fun aYearWithNoPlaysIsNotWorthAnnouncing() {
        assertFalse(RecapSplash.worthShowing(year(emptyList())))
    }

    @Test
    fun aFewPlaysAreNotAYear() {
        assertFalse(RecapSplash.worthShowing(year(listening(plays = RecapSplash.MIN_PLAYS - 1, days = 10))))
    }

    @Test
    fun oneLongBingeIsNotAYear() {
        assertFalse(RecapSplash.worthShowing(year(listening(plays = 120, days = RecapSplash.MIN_DAYS - 1))))
    }

    @Test
    fun enoughPlaysOverEnoughDaysAreAnnounced() {
        val recap = year(listening(plays = RecapSplash.MIN_PLAYS, days = RecapSplash.MIN_DAYS))
        assertTrue(RecapSplash.worthShowing(recap))
        assertTrue(recap!!.period.inProgress)
    }
}
