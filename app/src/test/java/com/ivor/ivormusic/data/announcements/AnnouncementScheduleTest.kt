package com.ivor.ivormusic.data.announcements

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class AnnouncementScheduleTest {

    private val india = ZoneId.of("Asia/Kolkata")
    private val newYork = ZoneId.of("America/New_York")

    private fun at(text: String, zone: ZoneId = india) = LocalDateTime.parse(text).atZone(zone).toInstant()

    private fun feed(text: String) = AnnouncementParser.parse(text).also {
        assertEquals(emptyList<String>(), it.problems)
    }

    private fun one(text: String) = feed(text).announcements.single()

    @Test
    fun `a dated entry waits for its day on each phone's own clock, then shows for three days`() {
        val christmas = one("---\nid: x\ntitle: X\ndate: 2026-12-25\n---\n")
        assertNull(AnnouncementSchedule.occurrence(christmas, at("2026-12-24T23:59"), india))
        assertNotNull(AnnouncementSchedule.occurrence(christmas, at("2026-12-25T00:00"), india))
        assertNotNull(AnnouncementSchedule.occurrence(christmas, at("2026-12-27T23:59"), india))
        assertNull(AnnouncementSchedule.occurrence(christmas, at("2026-12-28T00:00"), india))
        // Midnight in India is still the 24th in New York: it waits there.
        assertNull(AnnouncementSchedule.occurrence(christmas, at("2026-12-25T00:30", india), newYork))
        assertNotNull(AnnouncementSchedule.occurrence(christmas, at("2026-12-25T00:30", newYork), newYork))
    }

    @Test
    fun `until a date means through the end of that day`() {
        val sale = one("---\nid: x\ntitle: X\ndate: 2026-12-20\nuntil: 2026-12-21\n---\n")
        assertNotNull(AnnouncementSchedule.occurrence(sale, at("2026-12-21T23:00"), india))
        assertNull(AnnouncementSchedule.occurrence(sale, at("2026-12-22T00:00"), india))
    }

    @Test
    fun `an exact time is the same instant everywhere`() {
        val launch = one("---\nid: x\ntitle: X\ndate: 2026-12-25T18:00+05:30\nuntil: 2026-12-26T18:00+05:30\n---\n")
        val instant = at("2026-12-25T18:00")
        assertNotNull(AnnouncementSchedule.occurrence(launch, instant, newYork))
        assertNull(AnnouncementSchedule.occurrence(launch, instant.minusSeconds(60), newYork))
    }

    @Test
    fun `an instant entry is current from the start until it ends`() {
        val news = one("---\nid: x\ntitle: X\nuntil: 2026-12-31\n---\n")
        assertNotNull(AnnouncementSchedule.occurrence(news, at("2020-01-01T00:00"), india))
        assertNull(AnnouncementSchedule.occurrence(news, at("2027-01-01T00:00"), india))
        val forever = one("---\nid: y\ntitle: Y\n---\n")
        assertNotNull(AnnouncementSchedule.occurrence(forever, at("2040-01-01T00:00"), india))
    }

    @Test
    fun `a yearly entry comes back every year under its own key`() {
        val newYear = one("---\nid: ny\ntitle: X\ntype: yearly\ndate: 12-31\nuntil: 01-02\n---\n")
        assertEquals("ny@2026", AnnouncementSchedule.occurrence(newYear, at("2026-12-31T10:00"), india)?.key)
        // Over New Year, the window that opened last year is still the one.
        assertEquals("ny@2026", AnnouncementSchedule.occurrence(newYear, at("2027-01-02T10:00"), india)?.key)
        assertNull(AnnouncementSchedule.occurrence(newYear, at("2027-01-03T00:00"), india))
        assertEquals("ny@2027", AnnouncementSchedule.occurrence(newYear, at("2027-12-31T00:00"), india)?.key)

        val leap = one("---\nid: leap\ntitle: X\ntype: yearly\ndate: 02-29\n---\n")
        // In a year with no 29 February, it falls on the 28th.
        assertNotNull(AnnouncementSchedule.occurrence(leap, at("2027-02-28T12:00"), india))
    }

    @Test
    fun `version and audience pick the builds an entry is for`() {
        val entry = one("---\nid: x\ntitle: X\nmin_version: 5.6\nmax_version: 5.7\n---\n")
        assertFalse(AnnouncementSchedule.isFor(entry, "5.5", isDebug = false))
        assertTrue(AnnouncementSchedule.isFor(entry, "5.6", isDebug = false))
        assertTrue(AnnouncementSchedule.isFor(entry, "5.6-debug", isDebug = true))
        assertTrue(AnnouncementSchedule.isFor(entry, "5.7", isDebug = false))
        assertFalse(AnnouncementSchedule.isFor(entry, "5.7.1", isDebug = false))
        assertFalse(AnnouncementSchedule.isFor(entry, "6.0", isDebug = false))

        val draft = one("---\nid: y\ntitle: Y\naudience: debug\n---\n")
        assertFalse(AnnouncementSchedule.isFor(draft, "5.6", isDebug = false))
        assertTrue(AnnouncementSchedule.isFor(draft, "5.6-debug", isDebug = true))
    }

    @Test
    fun `the most urgent unseen entry opens, and quiet ones never do`() {
        val feed = feed(
            """
            ---
            id: quiet
            title: Q
            show: quiet
            priority: high
            ---
            ---
            id: first
            title: F
            ---
            ---
            id: urgent
            title: U
            priority: high
            ---
            ---
            id: daily
            title: D
            show: daily
            priority: low
            ---
            """.trimIndent()
        )
        val now = at("2026-12-22T12:00")
        val today = LocalDate.of(2026, 12, 22)
        val current = AnnouncementSchedule.current(feed, now, india, "5.6", isDebug = false)
        assertEquals(listOf("quiet", "urgent", "first", "daily"), current.map { it.key })

        fun next(seen: Set<String>, shown: Map<String, LocalDate> = emptyMap()) =
            AnnouncementSchedule.nextToShow(current, seen, { shown[it] }, today)?.key

        assertEquals("urgent", next(emptySet()))
        assertEquals("first", next(setOf("urgent")))
        assertEquals("daily", next(setOf("urgent", "first")))
        // A daily one waits for tomorrow once it has opened today...
        assertNull(next(setOf("urgent", "first"), mapOf("daily" to today)))
        assertEquals("daily", next(setOf("urgent", "first"), mapOf("daily" to today.minusDays(1))))
        // ...and stops for good on "Don't show again".
        assertNull(next(setOf("urgent", "first", "daily")))
    }
}
