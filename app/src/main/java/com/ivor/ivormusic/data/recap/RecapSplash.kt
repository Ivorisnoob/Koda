package com.ivor.ivormusic.data.recap

import java.time.LocalDate

/**
 * When the "Your Recap is here" splash may come up, and for which year.
 *
 * The rules are kept apart from the store so they can be tested on their own.
 * The splash is a one-off at the turn of the year, not a feature of its own:
 * the Recap shelf is always there, so missing the splash loses nothing.
 */
object RecapSplash {

    /** Plays a year needs before its recap is worth announcing. */
    const val MIN_PLAYS = 30

    /** Days with listening a year needs, so a single binge does not count as a year. */
    const val MIN_DAYS = 5

    /**
     * The year whose recap the splash announces on [today], or null when it is
     * not the season: December announces the year that is ending, January the
     * one that has just ended.
     */
    fun year(today: LocalDate): Int? = when (today.monthValue) {
        12 -> today.year
        1 -> today.year - 1
        else -> null
    }

    /** Whether [recap] has enough in it to be worth a splash rather than a shrug. */
    fun worthShowing(recap: Recap?): Boolean =
        recap != null &&
            recap.plays >= MIN_PLAYS &&
            recap.activeDays >= MIN_DAYS &&
            recap.topSongs.isNotEmpty()
}
