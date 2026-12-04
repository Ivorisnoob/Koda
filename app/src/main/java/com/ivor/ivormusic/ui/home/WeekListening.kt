package com.ivor.ivormusic.ui.home

import com.ivor.ivormusic.data.PlayHistoryEntry
import com.ivor.ivormusic.data.isUnknownArtist
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The last seven days of listening, for Spotlight's week card: what the play
 * history on this device says, and nothing it does not.
 */
data class WeekListening(
    /** The seven local days ending today, oldest first. */
    val firstDay: LocalDate,
    /** Time heard on each of those days, in step with [firstDay], ms. */
    val dayMs: List<Long>,
    val totalMs: Long,
    /**
     * Some plays in the total predate measured listening and count the
     * song's whole length instead, so the total is read as "about".
     */
    val approximate: Boolean,
    /** The one or two artists heard longest, longest first. */
    val topArtists: List<String>,
)

internal const val WEEK_DAYS = 7

/**
 * [history] (newest first, as `StatsRepository.loadHistory` returns it)
 * summed over the seven local days ending on [nowMs]'s day. Null when none
 * of those days has a play: a card of seven empty bars says nothing.
 */
fun weekListeningFrom(
    history: List<PlayHistoryEntry>,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): WeekListening? {
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val firstDay = today.minusDays((WEEK_DAYS - 1).toLong())
    val startMs = firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
    val dayMs = LongArray(WEEK_DAYS)
    val byArtist = HashMap<String, Long>()
    var approximate = false
    for (entry in history) {
        // Newest first: the first play before the window ends the walk.
        if (entry.timestamp < startMs) break
        if (entry.timestamp > nowMs) continue
        val day = Instant.ofEpochMilli(entry.timestamp).atZone(zone).toLocalDate()
        val index = (day.toEpochDay() - firstDay.toEpochDay()).toInt()
        if (index !in 0 until WEEK_DAYS) continue
        val heard = entry.heardMs.coerceAtLeast(0L)
        dayMs[index] += heard
        if (entry.listenedMs == null) approximate = true
        if (!isUnknownArtist(entry.artist)) {
            byArtist[entry.artist] = (byArtist[entry.artist] ?: 0L) + heard
        }
    }
    val total = dayMs.sum()
    if (total <= 0L) return null
    return WeekListening(
        firstDay = firstDay,
        dayMs = dayMs.toList(),
        totalMs = total,
        approximate = approximate,
        topArtists = byArtist.entries
            .sortedByDescending { it.value }
            .take(2)
            .map { it.key },
    )
}
