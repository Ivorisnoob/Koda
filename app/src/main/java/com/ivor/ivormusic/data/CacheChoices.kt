package com.ivor.ivormusic.data

import android.content.Context

/**
 * What the listener wants kept in the caches, beyond the on and off switches
 * and the music limit in [ThemePreferences].
 *
 * Stored in the same preferences file, so backups carry it, and read fresh
 * where it is needed: the readers are data sources and background sweeps that
 * hold a Context and no [ThemePreferences].
 */
data class CacheChoices(
    /** The Cache music switch, read here so one object answers "is this song kept". */
    val saveSongs: Boolean = true,
    /** Only songs in Liked Songs stay after they have played. */
    val likedOnly: Boolean = false,
    /** Songs longer than this many minutes do not stay; 0 keeps every length. */
    val longestMinutes: Int = 0,
    /** Songs that were only partly played or prepared stay as well. */
    val keepUnfinished: Boolean = true,
    /** Liked songs are the last to go when room is needed. */
    val likedLast: Boolean = true,
    /** Minutes a watched video or Short stays once nothing is playing. */
    val videoKeepMinutes: Int = VIDEO_KEEP_SHORTEST,
    /** Room for videos and Shorts together; 0 is no limit. */
    val videoLimitMb: Int = 0,
    val pictureLimitMb: Int = DEFAULT_PICTURE_LIMIT_MB,
    val preloadShorts: Boolean = true,
    val preloadWifiOnly: Boolean = false,
    /** How many of the next songs are prepared. */
    val preloadSongs: Int = 3,
    /** Prepare the whole song instead of its beginning. */
    val preloadWhole: Boolean = false,
) {

    /**
     * Whether a song stays once it is over. [seconds] is its length, 0 when
     * the stream did not say: an unknown length is not a reason to drop it.
     */
    fun keeps(songId: String, seconds: Long, liked: Set<String>): Boolean =
        saveSongs &&
            (!likedOnly || songId in liked) &&
            (longestMinutes <= 0 || seconds <= longestMinutes * 60L)

    fun write(context: Context) {
        context.getSharedPreferences(ThemePreferences.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(LIKED_ONLY, likedOnly)
            .putInt(LONGEST_MINUTES, longestMinutes)
            .putBoolean(KEEP_UNFINISHED, keepUnfinished)
            .putBoolean(LIKED_LAST, likedLast)
            .putInt(VIDEO_KEEP_MINUTES, videoKeepMinutes)
            .putInt(VIDEO_LIMIT_MB, videoLimitMb)
            .putInt(PICTURE_LIMIT_MB, pictureLimitMb)
            .putBoolean(PRELOAD_SHORTS, preloadShorts)
            .putBoolean(PRELOAD_WIFI_ONLY, preloadWifiOnly)
            .putInt(PRELOAD_SONGS, preloadSongs)
            .putBoolean(PRELOAD_WHOLE, preloadWhole)
            .apply()
    }

    companion object {
        /** The grace a closed video has always had, for a quick reopen or swipe back. */
        const val VIDEO_KEEP_SHORTEST = 5
        const val DEFAULT_PICTURE_LIMIT_MB = 250

        private const val LIKED_ONLY = "cache_liked_only"
        private const val LONGEST_MINUTES = "cache_longest_minutes"
        private const val KEEP_UNFINISHED = "cache_keep_unfinished"
        private const val LIKED_LAST = "cache_liked_last"
        private const val VIDEO_KEEP_MINUTES = "cache_video_keep_minutes"
        private const val VIDEO_LIMIT_MB = "cache_video_limit_mb"
        private const val PICTURE_LIMIT_MB = "cache_picture_limit_mb"
        private const val PRELOAD_SHORTS = "preload_shorts_enabled"
        private const val PRELOAD_WIFI_ONLY = "preload_wifi_only"
        private const val PRELOAD_SONGS = "preload_song_count"
        private const val PRELOAD_WHOLE = "preload_whole_songs"

        /** Defaults when there are no preferences, which is how the JVM tests' Context answers. */
        fun read(context: Context): CacheChoices {
            val p = context.getSharedPreferences(ThemePreferences.PREFS_NAME, Context.MODE_PRIVATE)
                ?: return CacheChoices()
            return CacheChoices(
                saveSongs = p.getBoolean(ThemePreferences.KEY_CACHE_ENABLED, true),
                likedOnly = p.getBoolean(LIKED_ONLY, false),
                longestMinutes = p.getInt(LONGEST_MINUTES, 0),
                keepUnfinished = p.getBoolean(KEEP_UNFINISHED, true),
                likedLast = p.getBoolean(LIKED_LAST, true),
                videoKeepMinutes = p.getInt(VIDEO_KEEP_MINUTES, VIDEO_KEEP_SHORTEST),
                videoLimitMb = p.getInt(VIDEO_LIMIT_MB, 0),
                pictureLimitMb = p.getInt(PICTURE_LIMIT_MB, DEFAULT_PICTURE_LIMIT_MB),
                // One switch covered songs and Shorts before; what it said still
                // stands for Shorts until they are given an answer of their own.
                preloadShorts = p.getBoolean(
                    PRELOAD_SHORTS, p.getBoolean(ThemePreferences.KEY_PLAYBACK_PRELOAD_ENABLED, true)
                ),
                preloadWifiOnly = p.getBoolean(PRELOAD_WIFI_ONLY, false),
                preloadSongs = p.getInt(PRELOAD_SONGS, 3).coerceIn(1, 5),
                preloadWhole = p.getBoolean(PRELOAD_WHOLE, false),
            )
        }
    }
}

private val STREAM_ITAG = Regex("[?&]itag=([^&#]+)")
private val STREAM_LENGTH = Regex("[?&]clen=(\\d+)")
private val STREAM_MODIFIED = Regex("[?&]lmt=(\\d+)")
private val STREAM_SECONDS = Regex("[?&]dur=(\\d+)")

/**
 * Which recording of a song a stream address serves, the same across the
 * re-signing of the address and different for every quality. Null for an
 * address that does not say.
 */
internal fun songStreamIdentity(url: String): String? {
    val itag = STREAM_ITAG.find(url)?.groupValues?.get(1) ?: return null
    return "$itag|${STREAM_MODIFIED.find(url)?.groupValues?.get(1).orEmpty()}|${songStreamLength(url)}"
}

/** The size of the file behind [url], 0 when the address does not say. */
internal fun songStreamLength(url: String): Long =
    STREAM_LENGTH.find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

/** The length of the song behind [url] in seconds, 0 when the address does not say. */
internal fun songStreamSeconds(url: String): Long =
    STREAM_SECONDS.find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

/** One stored file, as the eviction choice sees it. Lower [rank] goes sooner. */
internal data class StoredFile(val key: String, val lastUsed: Long, val rank: Int, val inUse: Boolean)

/** The file to give up next: lowest rank, then longest unused. Null when all are in use. */
internal fun fileToEvict(files: List<StoredFile>): StoredFile? =
    files.filterNot { it.inUse }.minWithOrNull(compareBy({ it.rank }, { it.lastUsed }))
