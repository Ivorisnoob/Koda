package com.ivor.ivormusic.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A video left part way somewhere other than here, and where it was left. */
data class WatchedElsewhere(val video: VideoItem, val positionSeconds: Long) {
    val secondsLeft: Long get() = video.duration - positionSeconds
}

/**
 * Where each unfinished video of an FEhistory page was stopped, in seconds.
 *
 * The row's own tap carries it. A finished video has none, which is also how
 * the two are told apart: the progress bar never goes under 10 percent, so it
 * cannot say where. [verified on saved signed-in responses of September 2026,
 * Premium account: 137 unfinished rows all had it, 49 finished ones did not]
 */
internal fun parseHistoryStartSeconds(root: JSONObject): Map<String, Long> {
    val rows = mutableListOf<JSONObject>()
    com.ivor.ivormusic.data.youtube.findObjectsByKey(root, "lockupViewModel", rows)
    return buildMap {
        rows.forEach { row ->
            val id = row.optString("contentId").takeIf { it.isNotBlank() } ?: return@forEach
            val start = row.optJSONObject("rendererContext")?.optJSONObject("commandContext")
                ?.optJSONObject("onTap")?.optJSONObject("innertubeCommand")
                ?.optJSONObject("watchEndpoint")?.optLong("startTimeSeconds", 0L) ?: 0L
            if (start > 0L) putIfAbsent(id, start)
        }
    }
}

/**
 * The one video worth offering to go on with, or null, which is most of the time.
 *
 * Only the very last thing the account watched: anything before it was left
 * for something else. And never what Koda itself played, which the user knows
 * about: that shows in [koda], this device's history, at about the same place.
 */
internal fun watchedElsewhere(
    page: VideoFeedPage,
    koda: List<VideoItem>,
    dismissedId: String?,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): WatchedElsewhere? {
    val last = page.videos.firstOrNull { !it.isShort } ?: return null
    val start = page.startSeconds[last.videoId] ?: return null
    if (last.isLive || last.videoId == dismissedId) return null
    val day = last.watchedAtMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: return null
    if (day < today.minusDays(1)) return null
    if (start < 30 || last.duration - start < 60) return null
    val here = koda.firstOrNull { it.videoId == last.videoId }
    if (here != null) {
        val reached = (here.watchedProgress ?: return null) * last.duration
        if (start <= reached + 60) return null
    }
    return WatchedElsewhere(last, start)
}
