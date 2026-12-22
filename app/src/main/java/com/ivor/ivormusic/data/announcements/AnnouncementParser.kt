package com.ivor.ivormusic.data.announcements

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoField
import java.util.Locale

/**
 * Reads `announcements.md` (format in `docs/announcements.md`).
 *
 * The file is a list of entries, each a block of `key: value` lines between two
 * `---` lines, followed by its Markdown body up to the next `---`:
 *
 * ```
 * ---
 * id: christmas-2026
 * date: 2026-12-25
 * title: Merry Christmas
 * ---
 * Body in Markdown.
 * ```
 *
 * It is written by hand and read by every install, so it is forgiving about
 * spacing and case but strict about anything that decides *when* or *to whom*
 * an entry shows: an entry that cannot be placed in time, or names a type or
 * audience this version does not know, is left out rather than guessed at.
 * Every entry left out is listed in [AnnouncementFeed.problems], so a typo is
 * visible on a debug build rather than silently missing.
 */
object AnnouncementParser {

    /** More than this is a mistake (a pasted log), not a list of notes. */
    const val MAX_ENTRIES = 50

    /** The longest a yearly entry may run: half a year. */
    const val MAX_YEARLY_DAYS = 183L

    // Any fixed moment works for measuring a yearly window's length; the
    // start of a year keeps this year's window the one measured.
    private val YEARLY_PROBE = java.time.Instant.parse("2027-01-01T00:00:00Z")

    private val ID = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
    private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val FIELD = Regex("^([A-Za-z][A-Za-z0-9_-]*)\\s*:\\s*(.*)$")

    fun parse(text: String): AnnouncementFeed {
        // Comments go first, so a note to the editor may say anything,
        // `---` included, without opening an entry.
        val lines = COMMENT.replace(text.replace("\r\n", "\n").replace('\r', '\n'), "")
            .removePrefix("\uFEFF")
            .split('\n')
        val fences = lines.indices.filter { lines[it].trim() == "---" }

        // A fence opens an entry only when what follows it reads as a header,
        // so a `---` rule inside a body stays part of that body instead of
        // shifting every entry after it by one.
        val headers = mutableListOf<Pair<Int, Int>>()
        // A header that never closes: the body before it ends there, so its
        // lines are reported rather than shown as text in someone else's note.
        var dangling: Int? = null
        var i = 0
        while (i < fences.size) {
            val next = fences.getOrNull(i + 1)
            if (next != null && looksLikeHeader(lines, fences[i] + 1, next)) {
                headers += fences[i] to next
                i += 2
            } else {
                if (next == null && looksLikeHeader(lines, fences[i] + 1, lines.size)) dangling = fences[i]
                i += 1
            }
        }

        val announcements = mutableListOf<Announcement>()
        val problems = mutableListOf<String>()
        val ids = mutableSetOf<String>()
        for ((position, fence) in headers.withIndex()) {
            val (open, close) = fence
            val bodyEnd = headers.getOrNull(position + 1)?.first ?: dangling ?: lines.size
            val header = lines.subList(open + 1, close)
            val body = lines.subList(close + 1, bodyEnd).joinToString("\n").trim()

            if (announcements.size >= MAX_ENTRIES) {
                problems += "Only the first $MAX_ENTRIES entries are read."
                break
            }
            when (val entry = readEntry(header, body, position)) {
                is Entry.Ok -> {
                    val announcement = entry.announcement
                    if (!ids.add(announcement.id.lowercase(Locale.ROOT))) {
                        problems += "\"${announcement.id}\": the id is used twice; only the first is read."
                    } else {
                        announcements += announcement
                        problems += entry.notes.map { "\"${announcement.id}\": $it" }
                    }
                }
                is Entry.Skipped -> problems += entry.reason
            }
        }
        if (dangling != null) problems += "The last entry's header has no closing ---."
        return AnnouncementFeed(announcements, problems)
    }

    private val KNOWN_KEYS = setOf(
        "id", "title", "type", "date", "until", "show", "priority", "style",
        "image", "button", "link", "min_version", "max_version", "audience",
    )

    /**
     * Whether lines [from] until [to] are an entry's header: some line in them
     * is a `key: value` line naming a key this format has. A header with a
     * typo (even in its first line) still counts, so the typo is reported and
     * the entry left out, rather than its lines turning up as text in the
     * previous entry's body.
     */
    private fun looksLikeHeader(lines: List<String>, from: Int, to: Int): Boolean {
        val content = lines.subList(from, to).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        return content.any { line ->
            FIELD.matchEntire(line)?.groupValues?.get(1)?.lowercase(Locale.ROOT)?.replace('-', '_') in KNOWN_KEYS
        }
    }

    private sealed interface Entry {
        data class Ok(val announcement: Announcement, val notes: List<String>) : Entry
        data class Skipped(val reason: String) : Entry
    }

    private fun readEntry(header: List<String>, body: String, order: Int): Entry {
        val fields = mutableMapOf<String, String>()
        for (raw in header) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val match = FIELD.matchEntire(line)
                ?: return Entry.Skipped("Entry ${order + 1}: \"$line\" is not a key: value line.")
            val key = match.groupValues[1].lowercase(Locale.ROOT).replace('-', '_')
            fields[key] = unquote(match.groupValues[2].trim())
        }

        val id = fields["id"].orEmpty()
        if (id.isEmpty()) return Entry.Skipped("Entry ${order + 1} has no id.")
        if (!ID.matches(id)) {
            return Entry.Skipped("\"$id\": an id is letters, digits, dots, dashes and underscores, up to 64.")
        }
        fun skip(reason: String) = Entry.Skipped("\"$id\": $reason")

        val title = fields["title"].orEmpty()
        if (title.isEmpty()) return skip("it has no title.")

        val notes = mutableListOf<String>()
        val dateText = fields["date"]?.takeIf { it.isNotEmpty() }
        val untilText = fields["until"]?.takeIf { it.isNotEmpty() }

        val type = when (val written = fields["type"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }) {
            null -> if (dateText != null) AnnouncementType.DATED else AnnouncementType.INSTANT
            else -> AnnouncementType.from(written) ?: return skip("\"$written\" is not a type this version knows.")
        }

        val yearly = type == AnnouncementType.YEARLY
        val date = dateText?.let { text ->
            parseTime(text, yearly) ?: return skip(
                if (yearly) "date \"$text\" is not a day like 12-25." else "date \"$text\" is not a date like 2026-12-25."
            )
        }
        val until = untilText?.let { text ->
            parseTime(text, yearly) ?: return skip(
                if (yearly) "until \"$text\" is not a day like 12-31." else "until \"$text\" is not a date like 2026-12-31."
            )
        }
        when (type) {
            AnnouncementType.INSTANT -> if (date != null) {
                // Showing it at once would be the wrong guess for someone who
                // meant it to wait, so the entry waits for a fix instead.
                return skip("an instant entry has no date; use type: dated to make it wait.")
            }
            AnnouncementType.DATED -> if (date == null) return skip("a dated entry needs a date.")
            AnnouncementType.YEARLY -> if (date == null) return skip("a yearly entry needs a date like 12-25.")
        }

        val show = when (val written = fields["show"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }) {
            null -> AnnouncementShow.ONCE
            else -> AnnouncementShow.from(written) ?: return skip("show \"$written\" is not one this version knows.")
        }
        val audience = when (val written = fields["audience"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }) {
            null -> AnnouncementAudience.EVERYONE
            // Unknown is never read as everyone: a draft must not leak out
            // because its audience was misspelt.
            else -> AnnouncementAudience.from(written) ?: return skip("audience \"$written\" is not one this version knows.")
        }
        val priority = when (val written = fields["priority"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }) {
            null -> AnnouncementPriority.NORMAL
            else -> AnnouncementPriority.from(written) ?: AnnouncementPriority.NORMAL.also {
                notes += "priority \"$written\" is unknown, so it is normal."
            }
        }
        val style = when (val written = fields["style"]?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }) {
            null -> AnnouncementStyle.INFO
            else -> AnnouncementStyle.from(written) ?: AnnouncementStyle.INFO.also {
                notes += "style \"$written\" is unknown, so it is info."
            }
        }

        val image = fields["image"]?.takeIf { it.isNotEmpty() }?.let { written ->
            written.takeIf { AnnouncementLinks.isUsableImage(it) }
                ?: null.also { notes += "image \"$written\" is not https or a path in the repository, so it is left out." }
        }
        var button = fields["button"]?.takeIf { it.isNotEmpty() }
        var link = fields["link"]?.takeIf { it.isNotEmpty() }
        if (link != null && !AnnouncementLinks.isUsableLink(link)) {
            notes += "link \"$link\" is not https, so the button is left out."
            link = null
            button = null
        }
        if ((button == null) != (link == null)) {
            notes += "a button needs both button and link, so it is left out."
            button = null
            link = null
        }

        val minVersion = fields["min_version"]?.takeIf { it.isNotEmpty() }
        val maxVersion = fields["max_version"]?.takeIf { it.isNotEmpty() }
        for ((key, value) in listOf("min_version" to minVersion, "max_version" to maxVersion)) {
            if (value != null && versionParts(value).isEmpty()) return skip("$key \"$value\" is not a version like 5.6.")
        }

        val announcement = Announcement(
            id = id,
            title = title,
            body = body,
            type = type,
            date = date,
            until = until,
            show = show,
            priority = priority,
            style = style,
            image = image,
            button = button,
            link = link,
            minVersion = minVersion,
            maxVersion = maxVersion,
            audience = audience,
            order = order,
        )
        if (type == AnnouncementType.DATED) {
            // Any zone shows it: a window empty in one is empty in all.
            val (start, end) = AnnouncementSchedule.window(announcement, ZoneOffset.UTC)
            if (start != null && end != null && !end.isAfter(start)) return skip("until is not after date.")
        }
        if (type == AnnouncementType.YEARLY && until != null) {
            // An until "before" the date wraps into next year, which is what
            // New Year needs; one that wraps nearly all the way round (12-25
            // 18:00 until 12-25 09:00) is a mistake, not a window.
            val (start, end) = AnnouncementSchedule.window(announcement, ZoneOffset.UTC, YEARLY_PROBE)
            if (start != null && end != null && java.time.Duration.between(start, end).toDays() > MAX_YEARLY_DAYS) {
                return skip("until is more than $MAX_YEARLY_DAYS days after date; a yearly window must be shorter.")
            }
        }
        return Entry.Ok(announcement, notes)
    }

    private fun unquote(value: String): String =
        if (value.length >= 2 && (value.first() == '"' && value.last() == '"' || value.first() == '\'' && value.last() == '\'')) {
            value.substring(1, value.length - 1).trim()
        } else {
            value
        }

    /* -------------------------------------------------------------- */
    /* Times                                                           */
    /* -------------------------------------------------------------- */

    // "25 December 2026", "25 Dec 2026", "December 25, 2026" and "Dec 25 2026",
    // in English whatever the phone's language: the file is written once for
    // everyone, so its month names cannot follow each reader's locale.
    private val WRITTEN_DATES: List<DateTimeFormatter> = listOf(
        "d MMMM uuuu", "d MMM uuuu", "MMMM d, uuuu", "MMM d, uuuu", "MMMM d uuuu", "MMM d uuuu",
    ).map { pattern ->
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH)
    }
    private val WRITTEN_DAYS: List<DateTimeFormatter> = listOf(
        "d MMMM", "d MMM", "MMMM d", "MMM d",
    ).map { pattern ->
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
            // A month-day alone needs a year to resolve against; any leap year
            // keeps 29 February possible.
            .parseDefaulting(ChronoField.YEAR, 2000)
            .toFormatter(Locale.ENGLISH)
    }
    private val CLOCK = Regex("^(.*?)[ T]([0-9]{1,2}):([0-9]{2})$")
    private val MONTH_DAY = Regex("^([0-9]{1,2})-([0-9]{1,2})$")

    /**
     * A `date` or `until` value, or null when it is not one. A yearly entry
     * takes a day of the year (`12-25`); any other takes a calendar date, with
     * or without a time, with or without a zone.
     */
    internal fun parseTime(value: String, yearly: Boolean): AnnouncementTime? {
        val text = value.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return null

        if (!yearly) {
            // A zone makes it one instant for everyone.
            parseExact(text)?.let { return AnnouncementTime.Exact(it.toInstant()) }
        }

        val clock = CLOCK.matchEntire(text)
        val datePart = clock?.groupValues?.get(1)?.trim() ?: text
        val time = if (clock != null) {
            val hour = clock.groupValues[2].toInt()
            val minute = clock.groupValues[3].toInt()
            if (hour > 23 || minute > 59) return null
            LocalTime.of(hour, minute)
        } else {
            null
        }

        return if (yearly) {
            val day = parseMonthDay(datePart) ?: return null
            AnnouncementTime.EveryYear(day, time?.hour ?: 0, time?.minute ?: 0, hasTime = time != null)
        } else {
            val date = parseDate(datePart) ?: return null
            AnnouncementTime.Local(LocalDateTime.of(date, time ?: LocalTime.MIDNIGHT), hasTime = time != null)
        }
    }

    private fun parseExact(text: String): OffsetDateTime? {
        // Only a value that names a zone: `Z`, or an offset after the time.
        if (!text.endsWith("Z", ignoreCase = true) && !Regex("[0-9] ?[+-][0-9]{2}:?[0-9]{2}$").containsMatchIn(text)) {
            return null
        }
        val iso = text.replace(Regex("^([0-9]{4}-[0-9]{2}-[0-9]{2}) "), "$1T")
            .replace(Regex(" ?([+-][0-9]{2}):?([0-9]{2})$"), "$1:$2")
            .replace(Regex(" ?[zZ]$"), "Z")
        return try {
            OffsetDateTime.parse(iso)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    private fun parseDate(text: String): LocalDate? {
        try {
            return LocalDate.parse(text)
        } catch (e: DateTimeParseException) {
            // Not ISO; try the written forms.
        }
        for (format in WRITTEN_DATES) {
            try {
                return LocalDate.parse(text, format)
            } catch (e: DateTimeParseException) {
                continue
            }
        }
        return null
    }

    private fun parseMonthDay(text: String): MonthDay? {
        MONTH_DAY.matchEntire(text)?.let { match ->
            val month = match.groupValues[1].toInt()
            val day = match.groupValues[2].toInt()
            return try {
                MonthDay.of(month, day)
            } catch (e: java.time.DateTimeException) {
                null
            }
        }
        for (format in WRITTEN_DAYS) {
            try {
                return MonthDay.from(format.parse(text))
            } catch (e: java.time.DateTimeException) {
                continue
            }
        }
        return null
    }

    internal fun versionParts(version: String): List<Int> =
        Regex("\\d+").findAll(version.substringBefore('-')).mapNotNull { it.value.toIntOrNull() }.toList()
}
