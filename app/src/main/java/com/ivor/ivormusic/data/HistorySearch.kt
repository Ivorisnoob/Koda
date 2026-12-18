package com.ivor.ivormusic.data

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * What someone typed into a history search, folded the way they type it.
 *
 * Case, accents and full-width forms are ignored ("beyonce" finds "Beyoncé",
 * "ｌｏｆｉ" finds "lofi"), and every word has to appear somewhere, in any field
 * and any order: "weeknd blinding" is a title word and an artist word, which a
 * plain substring test across one field at a time can never match. That is
 * the difference between a search people trust and one they retype.
 */
class HistoryQuery(val raw: String) {
    val terms: List<String> = foldForSearch(raw).text
        .split(WHITESPACE)
        .filter { it.isNotEmpty() }
        .distinct()

    val isEmpty: Boolean get() = terms.isEmpty()

    /** True when every term is found in at least one of [fields]. */
    fun matches(vararg fields: String?): Boolean = matchesFolded(foldFieldsForMatch(*fields))

    /**
     * [matches] against fields already passed through [foldFieldsForMatch],
     * so a long history is folded once rather than once per keystroke.
     */
    fun matchesFolded(folded: String): Boolean = terms.all { folded.contains(it) }

    /**
     * Where the terms occur in [text], as index ranges of [text] itself (not
     * of its folded form), sorted and merged, for highlighting.
     */
    fun highlights(text: String): List<IntRange> {
        if (terms.isEmpty() || text.isEmpty()) return emptyList()
        val folded = foldForSearch(text)
        val ranges = mutableListOf<IntRange>()
        for (term in terms) {
            var from = 0
            while (true) {
                val at = folded.text.indexOf(term, from)
                if (at < 0) break
                ranges += folded.start[at] until folded.end[at + term.length - 1]
                from = at + 1
            }
        }
        if (ranges.isEmpty()) return emptyList()
        val merged = mutableListOf<IntRange>()
        for (range in ranges.sortedBy { it.first }) {
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.last + 1) {
                merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
            } else {
                merged += range
            }
        }
        return merged
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}

/**
 * [text] folded for matching, with each folded character's source span so a
 * match can be mapped back onto the original for highlighting. Folding one
 * code point at a time is what keeps that map exact: decomposing the whole
 * string first would lose which accent belonged to which letter.
 */
internal class FoldedText(val text: String, val start: IntArray, val end: IntArray)

private val COMBINING_MARKS = Regex("\\p{M}+")

/**
 * [fields] folded and joined for [HistoryQuery.matchesFolded]. The separator
 * is a character nobody types, so a term never matches across two fields.
 */
fun foldFieldsForMatch(vararg fields: String?): String =
    fields.joinToString(FIELD_SEPARATOR) { foldTextOnly(it.orEmpty()) }

private const val FIELD_SEPARATOR = "\u0000"

/** [foldForSearch] without the index map; most titles are plain ASCII and skip the normaliser. */
private fun foldTextOnly(text: String): String =
    if (text.all { it.code < 0x80 }) {
        text.lowercase(Locale.ROOT)
    } else {
        Normalizer.normalize(text, Normalizer.Form.NFKD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
            .replace(FINAL_SIGMA, SIGMA)
    }

// Lowercasing a whole string turns a word-final capital sigma into the final
// form, one letter at a time never does; both folds use the plain form so a
// title typed in capitals still matches, and still highlights.
private const val FINAL_SIGMA = '\u03C2'
private const val SIGMA = '\u03C3'

internal fun foldForSearch(text: String): FoldedText {
    val out = StringBuilder(text.length)
    val starts = ArrayList<Int>(text.length)
    val ends = ArrayList<Int>(text.length)
    var i = 0
    while (i < text.length) {
        val codePoint = text.codePointAt(i)
        val width = Character.charCount(codePoint)
        val piece = Normalizer.normalize(text.substring(i, i + width), Normalizer.Form.NFKD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
            .replace(FINAL_SIGMA, SIGMA)
        for (c in piece) {
            out.append(c)
            starts += i
            ends += i + width
        }
        i += width
    }
    return FoldedText(out.toString(), starts.toIntArray(), ends.toIntArray())
}

/**
 * The coarse "when" a history result is filed under while searching.
 *
 * A day-by-day list is right for browsing, where the question is "what was I
 * playing on Tuesday". A search is a different question - "when did I last
 * have this on" - and fifty day headers with one row each answer it badly.
 * These steps widen as they go back, the way people remember: today and
 * yesterday exactly, then this week and last week, then the rest of this month,
 * then by month.
 */
sealed class HistoryWhen(internal val rank: Long) {
    /** Stable and unique per step, for list keys. */
    val key: String get() = rank.toString()

    data object Today : HistoryWhen(0)
    data object Yesterday : HistoryWhen(1)
    data object EarlierThisWeek : HistoryWhen(2)
    data object LastWeek : HistoryWhen(3)
    data object EarlierThisMonth : HistoryWhen(4)
    /** A whole month, [month] being 1 to 12. */
    data class InMonth(val year: Int, val month: Int, private val monthsAgo: Int) :
        HistoryWhen(4L + monthsAgo)
    /** Entries with no date to go by: older entries from before dates were kept. */
    data object Unknown : HistoryWhen(Long.MAX_VALUE)

    companion object {
        /**
         * The step [day] falls in, seen from [today]. A day in the future (a
         * clock that moved back) counts as today rather than vanishing.
         */
        fun of(day: LocalDate?, today: LocalDate, firstDayOfWeek: DayOfWeek): HistoryWhen {
            if (day == null) return Unknown
            if (!day.isBefore(today)) return Today
            if (day == today.minusDays(1)) return Yesterday
            val weekStart = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            if (!day.isBefore(weekStart)) return EarlierThisWeek
            if (!day.isBefore(weekStart.minusWeeks(1))) return LastWeek
            if (day.year == today.year && day.month == today.month) return EarlierThisMonth
            val monthsAgo = (today.year - day.year) * 12 + (today.monthValue - day.monthValue)
            return InMonth(day.year, day.monthValue, monthsAgo)
        }
    }
}

/** One "when" step and the results filed under it, newest first. */
data class HistoryWhenGroup<T>(val whenAt: HistoryWhen, val items: List<T>)

/**
 * File [items] (newest first) under their [HistoryWhen] steps, newest step
 * first. Items keep their order inside a step, so whatever ordering the caller
 * chose - most recent play, the account's own order - survives the grouping.
 */
fun <T> groupHistoryByWhen(
    items: List<T>,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    dayOf: (T) -> LocalDate?
): List<HistoryWhenGroup<T>> {
    val groups = LinkedHashMap<HistoryWhen, MutableList<T>>()
    for (item in items) {
        groups.getOrPut(HistoryWhen.of(dayOf(item), today, firstDayOfWeek)) { mutableListOf() } += item
    }
    return groups.entries
        .sortedBy { it.key.rank }
        .map { HistoryWhenGroup(it.key, it.value) }
}

/**
 * The day a YouTube watch-history section heading names, or null when the
 * heading is not one of the forms the WEB client sends under `hl=en`
 * ("Today", "Yesterday", a weekday, "Dec 3", "Dec 3, 2024").
 *
 * Unverified against a live signed-in response (the pinned history fixtures
 * have their section headers stripped), so anything else - another wording,
 * a future layout - reads as "no date" rather than a guessed one.
 */
fun youTubeHistoryHeadingDay(heading: String, today: LocalDate): LocalDate? {
    val text = heading.trim().lowercase(Locale.ROOT)
    if (text.isEmpty()) return null
    when (text) {
        "today" -> return today
        "yesterday" -> return today.minusDays(1)
    }
    WEEKDAYS[text]?.let { weekday ->
        // A weekday name stands for the last week, before yesterday.
        var day = today.minusDays(2)
        repeat(7) {
            if (day.dayOfWeek == weekday) return day
            day = day.minusDays(1)
        }
        return null
    }
    val match = MONTH_DAY.matchEntire(text) ?: return null
    val month = monthNamed(match.groupValues[1]) ?: return null
    val dayOfMonth = match.groupValues[2].toIntOrNull() ?: return null
    val explicitYear = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
    return try {
        if (explicitYear != null) {
            LocalDate.of(explicitYear, month, dayOfMonth)
        } else {
            // No year means this year, unless that would be in the future: a
            // December heading read in January is last December.
            val thisYear = LocalDate.of(today.year, month, dayOfMonth)
            if (thisYear.isAfter(today)) LocalDate.of(today.year - 1, month, dayOfMonth) else thisYear
        }
    } catch (_: java.time.DateTimeException) {
        null
    }
}

private val WEEKDAYS: Map<String, DayOfWeek> =
    DayOfWeek.entries.associateBy { it.name.lowercase(Locale.ROOT) }

private val MONTH_DAY = Regex("([a-z]+)\\.?\\s+(\\d{1,2})(?:,\\s*(\\d{4}))?")

private fun monthNamed(name: String): Month? =
    Month.entries.firstOrNull { month ->
        val full = month.name.lowercase(Locale.ROOT)
        name == full || (name.length >= 3 && full.startsWith(name))
    }

/**
 * [account] history rows with Koda's own watch times laid over them.
 *
 * The account's section headings give a day at best; Koda's store knows the
 * moment, for anything watched here. The local time wins when it is on or
 * after the account's day: a re-watch elsewhere since then moves the video
 * under a later heading, and that later day is the truer answer.
 */
fun withLocalWatchTimes(
    account: List<VideoItem>,
    local: List<VideoItem>,
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
): List<VideoItem> {
    if (local.isEmpty()) return account
    val localById = local.associateBy { it.videoId }
    return account.map { video ->
        val localVideo = localById[video.videoId] ?: return@map video
        val localAt = localVideo.watchedAtMs ?: return@map video
        val accountAt = video.watchedAtMs
        // A local entry can itself be only a day: an account row put back by
        // Undo keeps the heading's day, and that must not turn into a clock time.
        // Against a bare day it wins only on a later day; on the same day the
        // account's exact time, if it has one, is the better answer.
        val localWins = when {
            accountAt == null -> true
            localVideo.watchedAtDayOnly ->
                localDayOf(localAt, zone).isAfter(localDayOf(accountAt, zone))
            video.watchedAtDayOnly ->
                !localDayOf(localAt, zone).isBefore(localDayOf(accountAt, zone))
            else -> localAt > accountAt
        }
        if (localWins) {
            video.copy(watchedAtMs = localAt, watchedAtDayOnly = localVideo.watchedAtDayOnly)
        } else {
            video
        }
    }
}

/** The calendar day [epochMs] falls on in [zone]. */
fun localDayOf(epochMs: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): LocalDate =
    java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
