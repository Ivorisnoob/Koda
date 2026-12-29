package com.ivor.ivormusic.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * How far somebody got through their subscriptions.
 *
 * [ids] is what does the work. Most upload times are read from prose ("3 hours
 * ago"), so the same video lands on a slightly different time at every refresh,
 * and a time alone would bring back videos already seen. [at] only settles the
 * ones that were never in the list: anything older than it is not news.
 */
data class CatchUpMark(val at: Long, val ids: Set<String> = emptySet())

/** One person's new videos, newest first. */
data class PersonUploads(val key: String, val videos: List<VideoItem>)

/**
 * The feed split at the mark: what is new, gathered by who made it, and the rest.
 * [reachedOlder] says the feed goes back past the mark, so [people] is everyone;
 * without it there may be more new videos on a page not loaded yet.
 */
data class CatchUp(
    val people: List<PersonUploads>,
    val older: List<VideoItem>,
    val reachedOlder: Boolean,
) {
    val newCount: Int = people.sumOf { it.videos.size }
}

/** Who a video is by: the channel's id, or its name where a feed gave no id. */
fun VideoItem.personKey(): String =
    channelId?.takeIf { it.isNotBlank() } ?: ("name:" + channelName.trim().lowercase())

/** Splits [newestFirst] at [mark]. A video in [watched] is never new. */
fun splitAtCatchUp(
    newestFirst: List<VideoItem>,
    mark: CatchUpMark,
    watched: Set<String>,
    now: Long,
): CatchUp {
    var reachedOlder = false
    val fresh = LinkedHashMap<String, MutableList<VideoItem>>()
    val older = ArrayList<VideoItem>()
    newestFirst.distinctBy { it.videoId }.forEach { video ->
        val time = video.publishedAtMs ?: VideoItem.parseRelativeTime(video.uploadedDate, now)
        val seen = video.videoId in mark.ids || (time != null && time <= mark.at)
        if (seen) reachedOlder = true
        if (seen || time == null || video.videoId in watched) {
            older += video
        } else {
            fresh.getOrPut(video.personKey()) { ArrayList() } += video
        }
    }
    return CatchUp(fresh.map { (key, videos) -> PersonUploads(key, videos) }, older, reachedOlder)
}

/** The mark after going through all of [newestFirst]. */
fun CatchUpMark.caughtUpWith(newestFirst: List<VideoItem>, now: Long): CatchUpMark {
    val newest = newestFirst.firstNotNullOfOrNull {
        it.publishedAtMs ?: VideoItem.parseRelativeTime(it.uploadedDate, now)
    } ?: return this
    return CatchUpMark(
        // A day short of the newest: a video can reach the feed late, or its
        // rounded time can fall before one already seen. The ids cover the day.
        at = maxOf(at, newest - DAY_MS),
        ids = newestFirst.take(REMEMBERED_IDS).mapTo(LinkedHashSet()) { it.videoId },
    )
}

/** Keeps the mark, one per profile. */
class SubscriptionCatchUpStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("subscription_catch_up", Context.MODE_PRIVATE)

    // Read fresh each time: a profile can change while this is held.
    private fun key(): String = ProfileManager.profileScopedKey(
        "mark",
        ProfileManager.activeProfileId(appContext),
        ProfileManager.legacyProfileId(appContext),
    )

    /** The first visit counts the last two days as new, so the page has something to say. */
    fun load(now: Long = System.currentTimeMillis()): CatchUpMark = runCatching {
        val json = JSONObject(prefs.getString(key(), null)!!)
        val ids = json.getJSONArray("ids")
        CatchUpMark(json.getLong("at"), (0 until ids.length()).mapTo(LinkedHashSet()) { ids.getString(it) })
    }.getOrElse { CatchUpMark(now - 2 * DAY_MS) }

    fun save(mark: CatchUpMark) {
        val json = JSONObject().put("at", mark.at).put("ids", JSONArray(mark.ids.toList()))
        prefs.edit().putString(key(), json.toString()).apply()
    }
}

private const val DAY_MS = 24L * 60L * 60L * 1000L
private const val REMEMBERED_IDS = 300
