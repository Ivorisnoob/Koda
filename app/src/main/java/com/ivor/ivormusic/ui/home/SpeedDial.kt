package com.ivor.ivormusic.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayHistoryEntry
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.isUnknownTitle

/**
 * The songs for music Home's speed dial (#373): what this profile plays most,
 * as YouTube Music's speed dial is, but read from Koda's own listening history
 * so it works signed out and with device files.
 *
 * Plays from the last [windowMs] count first, so the grid follows what someone
 * is into now; when that is not enough to fill it, older favourites fill the
 * rest. Ties go to the song played most recently. [history] is newest first,
 * as `StatsRepository.loadHistory` returns it; the entry kept for each song is
 * its newest, which carries its latest title and artwork.
 */
internal fun speedDialFrom(
    history: List<PlayHistoryEntry>,
    nowMs: Long,
    limit: Int = SPEED_DIAL_SIZE,
    windowMs: Long = SPEED_DIAL_WINDOW_MS,
): List<PlayHistoryEntry> {
    if (history.isEmpty() || limit <= 0) return emptyList()
    fun ranked(entries: List<PlayHistoryEntry>): List<PlayHistoryEntry> {
        val newest = LinkedHashMap<String, PlayHistoryEntry>()
        val counts = HashMap<String, Int>()
        entries.forEach { entry ->
            newest.putIfAbsent(entry.songId, entry)
            counts[entry.songId] = (counts[entry.songId] ?: 0) + 1
        }
        // Stable sort over newest-first order: equal counts keep recency.
        return newest.values.sortedByDescending { counts.getValue(it.songId) }
    }
    val recent = ranked(history.filter { nowMs - it.timestamp <= windowMs })
    if (recent.size >= limit) return recent.take(limit)
    val chosen = recent.mapTo(HashSet()) { it.songId }
    return (recent + ranked(history).filter { it.songId !in chosen }).take(limit)
}

/** Three rows of three, as YouTube Music lays it out. */
internal const val SPEED_DIAL_SIZE = 9

/** How many a history shelf's own page lists (HomeShelfScreen). */
internal const val SHELF_PAGE_ITEMS = 100

/** Fewer than this and the section is left out rather than drawn half empty. */
internal const val SPEED_DIAL_MIN = 3

private const val SPEED_DIAL_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
