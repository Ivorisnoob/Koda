package com.ivor.ivormusic.data.announcements

import java.time.Instant
import java.time.LocalDateTime
import java.time.MonthDay

/**
 * One note from the owner to everyone using Koda, written in `announcements.md`
 * on the repository's `main` branch. The format and its rules are in
 * `docs/announcements.md`; this file is what one entry becomes once read.
 *
 * Everything here is plain data with no Android types, so the parser and the
 * schedule are tested on the JVM.
 */
data class Announcement(
    /** Stable name of the entry. It is what "already seen" is remembered by. */
    val id: String,
    val title: String,
    /** Markdown, shown under the title. */
    val body: String,
    val type: AnnouncementType,
    /** When it starts. Null for an instant one. */
    val date: AnnouncementTime?,
    /** When it stops being shown, if it was given. */
    val until: AnnouncementTime?,
    val show: AnnouncementShow,
    val priority: AnnouncementPriority,
    val style: AnnouncementStyle,
    /** A picture across the top of the sheet: https, or a path in the repository. */
    val image: String?,
    /** The main button's label and where it goes. Both or neither. */
    val button: String?,
    val link: String?,
    /** The app versions it is for, both ends included. */
    val minVersion: String?,
    val maxVersion: String?,
    val audience: AnnouncementAudience,
    /** Where it stood in the file, top first: the tie-break between two equally urgent ones. */
    val order: Int,
)

enum class AnnouncementType(val key: String) {
    /** Shows the first time Koda opens after reading it. */
    INSTANT("instant"),

    /** Waits for its date, then shows for a few days (or until `until`). */
    DATED("dated"),

    /** Comes back on the same day every year, like Christmas or New Year. */
    YEARLY("yearly");

    companion object {
        fun from(value: String): AnnouncementType? = entries.firstOrNull { it.key == value }
    }
}

enum class AnnouncementShow(val key: String) {
    /** Opens by itself once; closing it is final. */
    ONCE("once"),

    /** Opens by itself once a day while it is current, until "Don't show again". */
    DAILY("daily"),

    /** Never opens by itself: it waits in Software Update's Announcements. */
    QUIET("quiet");

    companion object {
        fun from(value: String): AnnouncementShow? = entries.firstOrNull { it.key == value }
    }
}

enum class AnnouncementPriority(val key: String, val rank: Int) {
    HIGH("high", 2),
    NORMAL("normal", 1),
    LOW("low", 0);

    companion object {
        fun from(value: String): AnnouncementPriority? = entries.firstOrNull { it.key == value }
    }
}

/** How the sheet looks: its hero shape, icon and colours, all from the theme. */
enum class AnnouncementStyle(val key: String) {
    INFO("info"),
    CELEBRATE("celebrate"),
    UPDATE("update"),
    WARNING("warning");

    companion object {
        fun from(value: String): AnnouncementStyle? = entries.firstOrNull { it.key == value }
    }
}

enum class AnnouncementAudience(val key: String) {
    EVERYONE("everyone"),

    /** Debug builds only: a way to try an entry on `main` before anyone else sees it. */
    DEBUG("debug");

    companion object {
        fun from(value: String): AnnouncementAudience? = entries.firstOrNull { it.key == value }
    }
}

/**
 * A moment as written in the file.
 *
 * A time with no zone is the reader's own clock ("Christmas morning wherever
 * you are"); a time with a zone is the same instant for everyone. A date with
 * no time means the start of that day, and as an end it means the whole day.
 */
sealed interface AnnouncementTime {
    /** `2026-12-25` or `2026-12-25 18:00`: on each phone's own clock. */
    data class Local(val dateTime: LocalDateTime, val hasTime: Boolean) : AnnouncementTime

    /** `2026-12-25T18:00+05:30` or `...Z`: one instant, wherever the phone is. */
    data class Exact(val instant: Instant) : AnnouncementTime

    /** `12-25` or `12-25 18:00` for a yearly entry: the day, any year. */
    data class EveryYear(val monthDay: MonthDay, val hour: Int, val minute: Int, val hasTime: Boolean) :
        AnnouncementTime
}

/** What reading the file gave: the usable entries, and why any others were left out. */
data class AnnouncementFeed(
    val announcements: List<Announcement>,
    val problems: List<String>,
) {
    companion object {
        val EMPTY = AnnouncementFeed(emptyList(), emptyList())
    }
}
