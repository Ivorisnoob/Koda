package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import com.ivor.ivormusic.data.youtube.parseHistorySectionDays
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class HistorySearchTest {

    // --- matching ---------------------------------------------------------

    @Test
    fun `matching ignores case and accents`() {
        val query = HistoryQuery("beyonce")
        assertTrue(query.matches("Halo", "Beyoncé", "I Am... Sasha Fierce"))
        assertTrue(HistoryQuery("BEYONCÉ").matches("beyonce"))
    }

    @Test
    fun `every word has to match, in any field`() {
        val query = HistoryQuery("halo sasha")
        assertTrue(query.matches("Halo", "Beyoncé", "I Am... Sasha Fierce"))
        assertFalse(query.matches("Halo", "Beyoncé", "4"))
    }

    @Test
    fun `a word never matches across two fields`() {
        // "lo" + "be" would only exist by gluing title and artist together.
        assertFalse(HistoryQuery("lobe").matches("Halo", "Beyoncé"))
    }

    @Test
    fun `a blank query is empty`() {
        assertTrue(HistoryQuery("   ").isEmpty)
        assertFalse(HistoryQuery(" a ").isEmpty)
    }

    @Test
    fun `highlights point into the original text, accents included`() {
        val text = "Café del Mar"
        val ranges = HistoryQuery("cafe mar").highlights(text)
        assertEquals(listOf(0..3, 9..11), ranges)
        assertEquals("Café", text.substring(ranges[0].first, ranges[0].last + 1))
    }

    @Test
    fun `overlapping and repeated matches merge into one range`() {
        assertEquals(listOf(0..4), HistoryQuery("abc bcd abcde").highlights("abcde"))
        assertEquals(listOf(0..1, 3..4), HistoryQuery("la").highlights("la la"))
    }

    @Test
    fun `highlights are empty when nothing matches`() {
        assertTrue(HistoryQuery("zzz").highlights("Halo").isEmpty())
        assertTrue(HistoryQuery("").highlights("Halo").isEmpty())
    }

    // --- when steps -------------------------------------------------------

    // A Thursday.
    private val today = LocalDate.of(2026, 12, 17)

    private fun step(day: LocalDate?, firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY) =
        HistoryWhen.of(day, today, firstDayOfWeek)

    @Test
    fun `days fall into the steps people remember them by`() {
        assertEquals(HistoryWhen.Today, step(today))
        assertEquals(HistoryWhen.Yesterday, step(today.minusDays(1)))
        // Monday the 14th starts this week.
        assertEquals(HistoryWhen.EarlierThisWeek, step(LocalDate.of(2026, 12, 14)))
        assertEquals(HistoryWhen.LastWeek, step(LocalDate.of(2026, 12, 13)))
        assertEquals(HistoryWhen.LastWeek, step(LocalDate.of(2026, 12, 7)))
        assertEquals(HistoryWhen.EarlierThisMonth, step(LocalDate.of(2026, 12, 6)))
        assertEquals(HistoryWhen.InMonth(2026, 11, 1), step(LocalDate.of(2026, 11, 30)))
        assertEquals(HistoryWhen.InMonth(2025, 12, 12), step(LocalDate.of(2025, 12, 31)))
        assertEquals(HistoryWhen.Unknown, step(null))
    }

    @Test
    fun `the week starts where the region starts it`() {
        // Sunday the 13th is this week for a Sunday-first calendar, last week
        // for a Monday-first one.
        val sunday = LocalDate.of(2026, 12, 13)
        assertEquals(HistoryWhen.EarlierThisWeek, step(sunday, DayOfWeek.SUNDAY))
        assertEquals(HistoryWhen.LastWeek, step(sunday, DayOfWeek.MONDAY))
    }

    @Test
    fun `a day in the future counts as today`() {
        assertEquals(HistoryWhen.Today, step(today.plusDays(2)))
    }

    @Test
    fun `early in a month, last week can reach into the month before`() {
        val first = LocalDate.of(2027, 1, 2) // a Saturday
        assertEquals(
            HistoryWhen.LastWeek,
            HistoryWhen.of(LocalDate.of(2026, 12, 24), first, DayOfWeek.MONDAY)
        )
        assertEquals(
            HistoryWhen.InMonth(2026, 12, 1),
            HistoryWhen.of(LocalDate.of(2026, 12, 20), first, DayOfWeek.MONDAY)
        )
    }

    @Test
    fun `groups come newest step first and keep their items in order`() {
        val items = listOf(
            "a" to today,
            "b" to LocalDate.of(2026, 10, 3),
            "c" to today,
            "d" to null,
            "e" to today.minusDays(1),
            "f" to LocalDate.of(2026, 10, 1)
        )
        val groups = groupHistoryByWhen(items, today, DayOfWeek.MONDAY) { it.second }
        assertEquals(
            listOf(
                HistoryWhen.Today,
                HistoryWhen.Yesterday,
                HistoryWhen.InMonth(2026, 10, 2),
                HistoryWhen.Unknown
            ),
            groups.map { it.whenAt }
        )
        assertEquals(listOf("a", "c"), groups[0].items.map { it.first })
        assertEquals(listOf("b", "f"), groups[2].items.map { it.first })
        assertEquals(groups.size, groups.map { it.whenAt.key }.distinct().size)
    }

    // --- YouTube's history headings ----------------------------------------

    @Test
    fun `history headings read as days`() {
        assertEquals(today, youTubeHistoryHeadingDay("Today", today))
        assertEquals(today.minusDays(1), youTubeHistoryHeadingDay(" yesterday ", today))
        // The Monday before yesterday.
        assertEquals(LocalDate.of(2026, 12, 14), youTubeHistoryHeadingDay("Monday", today))
        // A Thursday heading is last week's, never today.
        assertEquals(LocalDate.of(2026, 12, 10), youTubeHistoryHeadingDay("Thursday", today))
        assertEquals(LocalDate.of(2026, 12, 3), youTubeHistoryHeadingDay("Dec 3", today))
        assertEquals(LocalDate.of(2026, 11, 28), youTubeHistoryHeadingDay("November 28", today))
        assertEquals(LocalDate.of(2024, 5, 9), youTubeHistoryHeadingDay("May 9, 2024", today))
    }

    @Test
    fun `a heading without a year in the future is last year's`() {
        val january = LocalDate.of(2027, 1, 4)
        assertEquals(LocalDate.of(2026, 12, 30), youTubeHistoryHeadingDay("Dec 30", january))
    }

    @Test
    fun `headings that are not dates read as no date`() {
        assertNull(youTubeHistoryHeadingDay("", today))
        assertNull(youTubeHistoryHeadingDay("Shorts", today))
        assertNull(youTubeHistoryHeadingDay("Feb 30", today))
        assertNull(youTubeHistoryHeadingDay("Ma 3", today))
    }

    @Test
    fun `section days come from section headings`() {
        val root = org.json.JSONObject(
            """
            {"contents":[
              {"itemSectionRenderer":{
                "header":{"itemSectionHeaderRenderer":{"title":{"runs":[{"text":"Today"}]}}},
                "contents":[{"videoRenderer":{"videoId":"v1"}},{"lockupViewModel":{"contentId":"v2"}}]
              }},
              {"itemSectionRenderer":{
                "header":{"itemSectionHeaderRenderer":{"title":{"simpleText":"Dec 3"}}},
                "contents":[{"videoRenderer":{"videoId":"v3"}},{"videoRenderer":{"videoId":"v1"}}]
              }},
              {"itemSectionRenderer":{
                "header":{"itemSectionHeaderRenderer":{"title":{"simpleText":"Shorts"}}},
                "contents":[{"videoRenderer":{"videoId":"v4"}}]
              }}
            ]}
            """.trimIndent()
        )
        val days = parseHistorySectionDays(root, today)
        // v1 keeps its newest day; v4's heading is not a date.
        assertEquals(mapOf("v1" to today, "v2" to today, "v3" to LocalDate.of(2026, 12, 3)), days)
    }

    @Test
    fun `the pinned history fixture has no headings to read`() {
        val root = org.json.JSONObject(
            checkNotNull(javaClass.getResource("/pagination/history.json")).readText()
        )
        assertTrue(parseHistorySectionDays(root, today).isEmpty())
    }

    // --- Koda's own watch times over the account's ------------------------

    private fun video(id: String, at: Long?, dayOnly: Boolean = false) = VideoItem(
        videoId = id,
        title = id,
        channelName = "",
        thumbnailUrl = null,
        duration = 0,
        viewCount = "",
        watchedAtMs = at,
        watchedAtDayOnly = dayOnly
    )

    private fun at(day: LocalDate, hour: Int) =
        day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `local watch times fill in and sharpen the account's days`() {
        val account = listOf(
            video("undated", null),
            video("same_day", at(today, 12), dayOnly = true),
            video("rewatched_elsewhere", at(today, 12), dayOnly = true),
            video("exact_newer", at(today, 20))
        )
        val local = listOf(
            video("undated", at(today, 9)),
            video("same_day", at(today, 7)),
            video("rewatched_elsewhere", at(today.minusDays(3), 22)),
            video("exact_newer", at(today, 8))
        )
        val merged = withLocalWatchTimes(account, local, ZoneOffset.UTC).associateBy { it.videoId }

        assertEquals(at(today, 9), merged.getValue("undated").watchedAtMs)
        // The local moment is on the account's day, and more precise.
        assertEquals(at(today, 7), merged.getValue("same_day").watchedAtMs)
        assertFalse(merged.getValue("same_day").watchedAtDayOnly)
        // Watched again elsewhere since: the account's later day stands.
        assertEquals(at(today, 12), merged.getValue("rewatched_elsewhere").watchedAtMs)
        assertTrue(merged.getValue("rewatched_elsewhere").watchedAtDayOnly)
        assertEquals(at(today, 20), merged.getValue("exact_newer").watchedAtMs)
    }

    @Test
    fun `a local entry that is only a day stays a day`() {
        val account = listOf(
            video("restored", at(today, 12), dayOnly = true),
            video("exact_same_day", at(today, 18))
        )
        val local = listOf(
            // Put back by Undo from an account row: a day, not a moment.
            video("restored", at(today, 12), dayOnly = true),
            video("exact_same_day", at(today, 12), dayOnly = true)
        )
        val merged = withLocalWatchTimes(account, local, ZoneOffset.UTC).associateBy { it.videoId }

        assertTrue(merged.getValue("restored").watchedAtDayOnly)
        // A bare day never beats an exact time on that same day.
        assertEquals(at(today, 18), merged.getValue("exact_same_day").watchedAtMs)
        assertFalse(merged.getValue("exact_same_day").watchedAtDayOnly)
    }

    @Test
    fun `greek typed in capitals matches and highlights`() {
        val query = HistoryQuery("\u03A3\u039F\u03A6\u039F\u03A3")
        assertTrue(query.matches("\u03A3\u03BF\u03C6\u03BF\u03C2"))
        assertTrue(query.matchesFolded(foldFieldsForMatch("\u03A3\u03BF\u03C6\u03BF\u03C2")))
        assertEquals(listOf(0..4), query.highlights("\u03A3\u03BF\u03C6\u03BF\u03C2"))
    }
}
