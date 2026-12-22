package com.ivor.ivormusic.data.announcements

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** An announcement as it stands right now: the window it is in, and the key it is remembered by. */
data class AnnouncementOccurrence(
    val announcement: Announcement,
    /** `id`, or `id@2026` for a yearly one, so each year's showing is its own. */
    val key: String,
    val start: Instant?,
    val end: Instant?,
)

/**
 * When an entry is current, who it is for, and which one (if any) opens by
 * itself. Pure: the clock, zone, version and what has been seen are passed in.
 */
object AnnouncementSchedule {

    /**
     * A dated or yearly entry with no `until` shows on its day and the two
     * after, so a Christmas note opened on the 27th still makes sense and one
     * opened in February never appears.
     */
    const val DEFAULT_DAYS = 3L

    /** The window [announcement] is in at [now], or null when it is not current. */
    fun occurrence(announcement: Announcement, now: Instant, zone: ZoneId): AnnouncementOccurrence? =
        windows(announcement, now, zone).firstOrNull { (_, start, end) ->
            (start == null || !now.isBefore(start)) && (end == null || now.isBefore(end))
        }?.let { (key, start, end) -> AnnouncementOccurrence(announcement, key, start, end) }

    /**
     * The window an entry covers, for checking it can ever be current. Null
     * start means "from whenever it is read". A yearly entry's window is
     * worked out for this year.
     */
    fun window(announcement: Announcement, zone: ZoneId, now: Instant = Instant.now()): Pair<Instant?, Instant?> =
        windows(announcement, now, zone).first().let { it.second to it.third }

    private fun windows(announcement: Announcement, now: Instant, zone: ZoneId): List<Triple<String, Instant?, Instant?>> {
        val id = announcement.id
        return when (announcement.type) {
            AnnouncementType.INSTANT -> listOf(Triple(id, null, announcement.until?.let { endOf(it, zone) }))
            AnnouncementType.DATED -> {
                val date = announcement.date ?: return emptyList()
                val start = startOf(date, zone) ?: return emptyList()
                val end = announcement.until?.let { endOf(it, zone) } ?: defaultEnd(date, zone)
                listOf(Triple(id, start, end))
            }
            AnnouncementType.YEARLY -> {
                val date = announcement.date as? AnnouncementTime.EveryYear ?: return emptyList()
                val year = now.atZone(zone).year
                // This year's first; last year's too, for a window that runs
                // over New Year and is still open in January.
                listOf(year, year - 1).map { y ->
                    val start = date.monthDay.atYear(y).atTime(date.hour, date.minute)
                    val end = when (val until = announcement.until) {
                        is AnnouncementTime.EveryYear -> {
                            val sameYear = yearlyEnd(until, y)
                            if (sameYear.isAfter(start)) sameYear else yearlyEnd(until, y + 1)
                        }
                        else -> if (date.hasTime) start.plusDays(DEFAULT_DAYS) else start.toLocalDate().plusDays(DEFAULT_DAYS).atStartOfDay()
                    }
                    Triple("$id@$y", start.atZone(zone).toInstant(), end.atZone(zone).toInstant())
                }
            }
        }
    }

    private fun yearlyEnd(until: AnnouncementTime.EveryYear, year: Int): LocalDateTime {
        val day = until.monthDay.atYear(year)
        // A day without a time means the whole of that day.
        return if (until.hasTime) day.atTime(until.hour, until.minute) else day.plusDays(1).atStartOfDay()
    }

    private fun startOf(time: AnnouncementTime, zone: ZoneId): Instant? = when (time) {
        is AnnouncementTime.Local -> time.dateTime.atZone(zone).toInstant()
        is AnnouncementTime.Exact -> time.instant
        is AnnouncementTime.EveryYear -> null
    }

    private fun endOf(time: AnnouncementTime, zone: ZoneId): Instant? = when (time) {
        is AnnouncementTime.Local ->
            if (time.hasTime) time.dateTime.atZone(zone).toInstant()
            else time.dateTime.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        is AnnouncementTime.Exact -> time.instant
        is AnnouncementTime.EveryYear -> null
    }

    private fun defaultEnd(date: AnnouncementTime, zone: ZoneId): Instant? = when (date) {
        is AnnouncementTime.Local ->
            if (date.hasTime) date.dateTime.plusDays(DEFAULT_DAYS).atZone(zone).toInstant()
            else date.dateTime.toLocalDate().plusDays(DEFAULT_DAYS).atStartOfDay(zone).toInstant()
        is AnnouncementTime.Exact -> date.instant.plusSeconds(DEFAULT_DAYS * 24 * 60 * 60)
        is AnnouncementTime.EveryYear -> null
    }

    /** Whether this build is one [announcement] is meant for. */
    fun isFor(announcement: Announcement, appVersion: String, isDebug: Boolean): Boolean {
        if (announcement.audience == AnnouncementAudience.DEBUG && !isDebug) return false
        val version = AnnouncementParser.versionParts(appVersion)
        announcement.minVersion?.let { if (compare(version, AnnouncementParser.versionParts(it)) < 0) return false }
        announcement.maxVersion?.let { if (compare(version, AnnouncementParser.versionParts(it)) > 0) return false }
        return true
    }

    private fun compare(left: List<Int>, right: List<Int>): Int {
        for (index in 0 until maxOf(left.size, right.size)) {
            val difference = left.getOrElse(index) { 0 } - right.getOrElse(index) { 0 }
            if (difference != 0) return difference
        }
        return 0
    }

    /**
     * Every entry current now and meant for this build, most urgent first:
     * by priority, then the order of the file (newest at the top, by the
     * format's convention).
     */
    fun current(
        feed: AnnouncementFeed,
        now: Instant,
        zone: ZoneId,
        appVersion: String,
        isDebug: Boolean,
    ): List<AnnouncementOccurrence> = feed.announcements
        .filter { isFor(it, appVersion, isDebug) }
        .mapNotNull { occurrence(it, now, zone) }
        .sortedWith(compareByDescending<AnnouncementOccurrence> { it.announcement.priority.rank }.thenBy { it.announcement.order })

    /**
     * The one entry that should open by itself, or null. [seen] holds the keys
     * closed for good; [shownOn] the day each daily one last opened.
     */
    fun nextToShow(
        current: List<AnnouncementOccurrence>,
        seen: Set<String>,
        shownOn: (String) -> LocalDate?,
        today: LocalDate,
    ): AnnouncementOccurrence? = current.firstOrNull { occurrence ->
        when (occurrence.announcement.show) {
            AnnouncementShow.QUIET -> false
            AnnouncementShow.ONCE -> occurrence.key !in seen
            AnnouncementShow.DAILY -> occurrence.key !in seen && shownOn(occurrence.key) != today
        }
    }

    /** The day [now] falls on in [zone]: what "once a day" counts by. */
    fun today(now: Instant, zone: ZoneId): LocalDate = now.atZone(zone).toLocalDate()
}
