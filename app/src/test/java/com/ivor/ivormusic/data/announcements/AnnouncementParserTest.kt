package com.ivor.ivormusic.data.announcements

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.MonthDay

class AnnouncementParserTest {

    @Test
    fun `entries are read with their fields and bodies`() {
        val feed = AnnouncementParser.parse(
            """
            <!-- A note for whoever edits this file. It may even hold
            ---
            without opening an entry. -->

            ---
            id: christmas-2026
            type: dated
            date: 2026-12-25
            title: Merry Christmas
            style: celebrate
            ---
            Thank you for listening this year.

            - One
            - Two

            ---
            id: welcome
            title: "Hello there"
            show: quiet
            ---
            Hi.
            """.trimIndent()
        )
        assertEquals(emptyList<String>(), feed.problems)
        assertEquals(listOf("christmas-2026", "welcome"), feed.announcements.map { it.id })
        val christmas = feed.announcements[0]
        assertEquals(AnnouncementType.DATED, christmas.type)
        assertEquals(AnnouncementStyle.CELEBRATE, christmas.style)
        assertEquals(AnnouncementTime.Local(LocalDateTime.of(2026, 12, 25, 0, 0), hasTime = false), christmas.date)
        assertEquals("Thank you for listening this year.\n\n- One\n- Two", christmas.body)
        val welcome = feed.announcements[1]
        assertEquals("Hello there", welcome.title)
        assertEquals(AnnouncementType.INSTANT, welcome.type)
        assertEquals(AnnouncementShow.QUIET, welcome.show)
        assertEquals(1, welcome.order)
    }

    @Test
    fun `a date with no type makes it dated`() {
        val feed = AnnouncementParser.parse("---\nid: a\ntitle: A\ndate: 2027-01-01\n---\n")
        assertEquals(AnnouncementType.DATED, feed.announcements.single().type)
    }

    @Test
    fun `a rule inside a body stays in the body`() {
        val feed = AnnouncementParser.parse(
            "---\nid: a\ntitle: A\n---\nAbove\n\n---\n\nBelow\n---\nid: b\ntitle: B\n---\nB body"
        )
        assertEquals(listOf("a", "b"), feed.announcements.map { it.id })
        assertEquals("Above\n\n---\n\nBelow", feed.announcements[0].body)
        assertEquals("B body", feed.announcements[1].body)
    }

    @Test
    fun `anything that decides when or to whom is strict`() {
        val feed = AnnouncementParser.parse(
            """
            ---
            id: no-date
            type: dated
            title: X
            ---
            ---
            id: bad-date
            date: 2026-13-40
            title: X
            ---
            ---
            id: instant-with-date
            type: instant
            date: 2026-12-25
            title: X
            ---
            ---
            id: future-type
            type: hourly
            title: X
            ---
            ---
            id: drafts
            audience: testerz
            title: X
            ---
            ---
            id: backwards
            date: 2026-12-25
            until: 2026-12-20
            title: X
            ---
            ---
            id: no-title
            ---
            ---
            title: no id
            ---
            ---
            id: ok
            title: Fine
            ---
            """.trimIndent()
        )
        assertEquals(listOf("ok"), feed.announcements.map { it.id })
        assertEquals(8, feed.problems.size)
    }

    @Test
    fun `cosmetic mistakes keep the entry and say so`() {
        val feed = AnnouncementParser.parse(
            "---\nid: a\ntitle: A\nstyle: sparkly\npriority: urgent\nbutton: Open\nimage: ftp://x/y.png\n---\n"
        )
        val entry = feed.announcements.single()
        assertEquals(AnnouncementStyle.INFO, entry.style)
        assertEquals(AnnouncementPriority.NORMAL, entry.priority)
        assertNull(entry.button)
        assertNull(entry.image)
        assertEquals(4, feed.problems.size)
    }

    @Test
    fun `a repeated id keeps only the first`() {
        val feed = AnnouncementParser.parse("---\nid: a\ntitle: First\n---\n---\nid: A\ntitle: Second\n---\n")
        assertEquals("First", feed.announcements.single().title)
        assertEquals(1, feed.problems.size)
    }

    @Test
    fun `an unclosed header is reported`() {
        val feed = AnnouncementParser.parse("---\nid: a\ntitle: A\n---\nBody\n---\nid: b\ntitle: B\n")
        assertEquals(listOf("a"), feed.announcements.map { it.id })
        assertEquals("Body", feed.announcements.single().body)
        assertTrue(feed.problems.single().contains("no closing"))
    }

    @Test
    fun `a typo in a header's first line is reported, not shown as text`() {
        val feed = AnnouncementParser.parse("---\nid: a\ntitle: A\n---\nBody\n---\nid christmas\ntitle: C\n---\nC body\n")
        assertEquals("Body", feed.announcements.single().body)
        assertTrue(feed.problems.single().contains("not a key: value line"))
    }

    @Test
    fun `a yearly window may run over New Year but not nearly all year`() {
        val feed = AnnouncementParser.parse(
            "---\nid: ny\ntitle: X\ntype: yearly\ndate: 12-31\nuntil: 01-02\n---\n" +
                "---\nid: wrap\ntitle: X\ntype: yearly\ndate: 12-25 18:00\nuntil: 12-25 09:00\n---\n"
        )
        assertEquals(listOf("ny"), feed.announcements.map { it.id })
        assertEquals(1, feed.problems.size)
    }

    @Test
    fun `times are read in every written form`() {
        assertEquals(
            AnnouncementTime.Local(LocalDateTime.of(2026, 12, 25, 18, 30), hasTime = true),
            AnnouncementParser.parseTime("2026-12-25 18:30", yearly = false)
        )
        assertEquals(
            AnnouncementTime.Local(LocalDateTime.of(2026, 12, 25, 0, 0), hasTime = false),
            AnnouncementParser.parseTime("25 December 2026", yearly = false)
        )
        assertEquals(
            AnnouncementTime.Local(LocalDateTime.of(2026, 12, 25, 9, 0), hasTime = true),
            AnnouncementParser.parseTime("Dec 25, 2026 9:00", yearly = false)
        )
        assertEquals(
            AnnouncementTime.Exact(Instant.parse("2026-12-25T12:30:00Z")),
            AnnouncementParser.parseTime("2026-12-25T18:00+05:30", yearly = false)
        )
        assertEquals(
            AnnouncementTime.Exact(Instant.parse("2026-12-25T12:30:00Z")),
            AnnouncementParser.parseTime("2026-12-25 18:00 +05:30", yearly = false)
        )
        assertEquals(
            AnnouncementTime.Exact(Instant.parse("2026-12-25T18:00:00Z")),
            AnnouncementParser.parseTime("2026-12-25 18:00 Z", yearly = false)
        )
        assertEquals(
            AnnouncementTime.EveryYear(MonthDay.of(12, 25), 0, 0, hasTime = false),
            AnnouncementParser.parseTime("12-25", yearly = true)
        )
        assertEquals(
            AnnouncementTime.EveryYear(MonthDay.of(1, 1), 0, 5, hasTime = true),
            AnnouncementParser.parseTime("1 January 00:05", yearly = true)
        )
        assertEquals(
            AnnouncementTime.EveryYear(MonthDay.of(2, 29), 0, 0, hasTime = false),
            AnnouncementParser.parseTime("02-29", yearly = true)
        )
        assertNull(AnnouncementParser.parseTime("tomorrow", yearly = false))
        assertNull(AnnouncementParser.parseTime("2026-12-25 25:00", yearly = false))
        assertNull(AnnouncementParser.parseTime("2026-12-25", yearly = true))
    }

    @Test
    fun `links and pictures resolve against main only`() {
        assertEquals(
            "https://raw.githubusercontent.com/ivorisnoob/Koda/main/announcements/tree.png",
            AnnouncementLinks.resolve("ivorisnoob/Koda", "announcements/tree.png")
        )
        assertEquals(
            "https://raw.githubusercontent.com/ivorisnoob/Koda/main/a.png",
            AnnouncementLinks.resolve("ivorisnoob/Koda", "./a.png")
        )
        assertEquals("https://example.com/a.png", AnnouncementLinks.resolve("ivorisnoob/Koda", "https://example.com/a.png"))
        assertNull(AnnouncementLinks.resolve("ivorisnoob/Koda", "http://example.com/a.png"))
        assertNull(AnnouncementLinks.resolve("ivorisnoob/Koda", "javascript:alert(1)"))
        assertNull(AnnouncementLinks.resolve("ivorisnoob/Koda", "../secret.png"))
        assertEquals(
            "https://raw.githubusercontent.com/ivorisnoob/Koda/main/announcements.md",
            AnnouncementLinks.feedUrl("ivorisnoob/Koda")
        )
    }

    @Test
    fun `windows line endings and a byte order mark read the same`() {
        val feed = AnnouncementParser.parse("\uFEFF---\r\nid: a\r\ntitle: A\r\n---\r\nBody\r\n")
        assertEquals("Body", feed.announcements.single().body)
    }
}
