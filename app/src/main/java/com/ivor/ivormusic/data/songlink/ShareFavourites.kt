package com.ivor.ivormusic.data.songlink

import android.content.Context
import com.ivor.ivormusic.data.IncognitoMode

/**
 * Which services the user shares songs to, so the share sheet can put the
 * ones they use first and fold the rest behind More.
 *
 * Only a count per service is kept: no song, no time, no recipient. Shares made
 * while Incognito is on are not counted, since learning from them would be the
 * kind of quiet record that switch promises to stop.
 *
 * The keys are [MusicService] constant names, so those names are now persisted
 * and frozen: renaming one would forget that service's count.
 */
object ShareFavourites {

    private const val PREFS_NAME = "song_share_services"

    /**
     * The order a user with no history sees: the app a friend is most likely to
     * open first, ahead of the two links Koda always has. Ties keep this order too.
     */
    val DEFAULT_ORDER: List<MusicService> = listOf(
        MusicService.YOUTUBE_MUSIC,
        MusicService.SPOTIFY,
        MusicService.APPLE_MUSIC,
        MusicService.YOUTUBE,
        MusicService.JIOSAAVN,
        MusicService.DEEZER,
        MusicService.TIDAL,
        MusicService.AMAZON_MUSIC,
    )

    /** Every service, most shared to first, ties in [DEFAULT_ORDER]. Pure, so it is tested off the device. */
    fun order(counts: Map<MusicService, Int>): List<MusicService> {
        val rank = DEFAULT_ORDER.withIndex().associate { (index, service) -> service to index }
        val all = DEFAULT_ORDER + MusicService.entries.filter { it !in rank }
        return all.sortedWith(
            compareByDescending<MusicService> { counts[it] ?: 0 }
                .thenBy { rank[it] ?: Int.MAX_VALUE }
        )
    }

    fun order(context: Context): List<MusicService> = order(counts(context))

    fun record(context: Context, service: MusicService) {
        if (IncognitoMode.enabled(context).value) return
        val prefs = prefs(context)
        val current = prefs.getInt(service.name, 0)
        prefs.edit().putInt(service.name, (current + 1).coerceAtMost(MAX_COUNT)).apply()
    }

    private fun counts(context: Context): Map<MusicService, Int> {
        val prefs = prefs(context)
        return MusicService.entries.associateWith { prefs.getInt(it.name, 0) }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Far past any real use; keeps a count from ever overflowing. */
    private const val MAX_COUNT = 1_000_000
}
