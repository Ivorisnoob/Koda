package com.ivor.ivormusic.data.announcements

import android.content.Context
import com.ivor.ivormusic.data.proxy.buildThroughProxy
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Reads `announcements.md` from the repository's `main` branch, keeps the last
 * copy on the device, and remembers which entries this install has seen.
 *
 * **What is on the device decides, not the network.** The file is fetched when
 * Koda opens (at most every [CHECK_EVERY_MS], conditionally, so an unchanged
 * file costs a 304), and whether an entry is due is worked out from the copy
 * kept here against the phone's clock. A Christmas note read on the 20th opens
 * on the 25th with no connection at all.
 *
 * Not process-wide state (CLAUDE.md invariant 6): every instance reads the
 * same file and preference store fresh, so Home and the Software Update screen
 * each hold their own. Only the fetch is serialised, through [fetchMutex].
 *
 * Deliberately left out of the backup, like `UpdatePromptStore`: what this
 * phone has been shown is a fact about this install.
 */
class AnnouncementRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val directory = File(appContext.noBackupFilesDir, "announcements")
    private val feedFile = File(directory, "feed.md")

    private var parsed: Triple<Long, Long, AnnouncementFeed>? = null

    enum class Refresh { UPDATED, UNCHANGED, SKIPPED, FAILED }

    /**
     * Fetch the file if it is due (or [force]d). Never throws: a failure keeps
     * the copy already here, and is tried again after [RETRY_AFTER_FAILURE_MS].
     */
    suspend fun refresh(repoPath: String, force: Boolean = false): Refresh = withContext(Dispatchers.IO) {
        fetchMutex.withLock {
            val now = System.currentTimeMillis()
            val lastAttempt = prefs.getLong(KEY_LAST_ATTEMPT, 0L)
            val wait = if (prefs.getBoolean(KEY_LAST_FAILED, false)) RETRY_AFTER_FAILURE_MS else CHECK_EVERY_MS
            // A clock set backwards reads as due rather than as never.
            if (!force && lastAttempt in 1..now && now - lastAttempt < wait) return@withLock Refresh.SKIPPED
            prefs.edit().putLong(KEY_LAST_ATTEMPT, now).apply()
            fetch(repoPath)
        }
    }

    private fun fetch(repoPath: String): Refresh {
        val url = AnnouncementLinks.feedUrl(repoPath)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Koda-Android")
            .apply {
                prefs.getString(KEY_ETAG, null)?.takeIf { feedFile.exists() }?.let { header("If-None-Match", it) }
            }
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> {
                        val body = response.body ?: return fail("empty response")
                        val length = body.contentLength()
                        if (length > MAX_BYTES) return fail("file is $length bytes")
                        val bytes = body.byteStream().use { it.readNBytesCompat(MAX_BYTES + 1) }
                        if (bytes.size > MAX_BYTES) return fail("file is over $MAX_BYTES bytes")
                        write(String(bytes, Charsets.UTF_8))
                        succeed(response.header("ETag"))
                        Refresh.UPDATED
                    }
                    304 -> {
                        succeed(prefs.getString(KEY_ETAG, null))
                        Refresh.UNCHANGED
                    }
                    // No file on main is no announcements, not a failure: the
                    // copy here is emptied so a removed file takes its entries with it.
                    404 -> {
                        write("")
                        succeed(null)
                        Refresh.UPDATED
                    }
                    else -> fail("HTTP ${response.code}")
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun fail(reason: String): Refresh {
        KLog.w(TAG, "Could not read announcements: $reason")
        prefs.edit().putBoolean(KEY_LAST_FAILED, true).apply()
        return Refresh.FAILED
    }

    private fun succeed(etag: String?) {
        val editor = prefs.edit()
            .putBoolean(KEY_LAST_FAILED, false)
            .putLong(KEY_LAST_CHECKED, System.currentTimeMillis())
        if (etag != null) editor.putString(KEY_ETAG, etag) else editor.remove(KEY_ETAG)
        editor.apply()
    }

    private fun write(text: String) {
        directory.mkdirs()
        val temp = File(directory, "feed.md.tmp")
        temp.writeText(text)
        if (!temp.renameTo(feedFile)) {
            feedFile.delete()
            temp.renameTo(feedFile)
        }
        parsed = null
    }

    /** When the file was last read from GitHub, or null if never. */
    fun lastChecked(): Instant? = prefs.getLong(KEY_LAST_CHECKED, 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli)

    /** The copy on the device, read. Re-read only when the file changes. */
    fun feed(): AnnouncementFeed {
        if (!feedFile.exists()) return AnnouncementFeed.EMPTY
        val stamp = feedFile.lastModified()
        val size = feedFile.length()
        parsed?.takeIf { it.first == stamp && it.second == size }?.let { return it.third }
        val feed = try {
            AnnouncementParser.parse(feedFile.readText())
        } catch (e: java.io.IOException) {
            KLog.w(TAG, "Could not read the saved announcements", e)
            AnnouncementFeed.EMPTY
        }
        feed.problems.forEach { KLog.w(TAG, "announcements.md: $it") }
        parsed = Triple(stamp, size, feed)
        return feed
    }

    /** Every entry current now, for this build. */
    fun current(
        appVersion: String,
        isDebug: Boolean,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<AnnouncementOccurrence> = AnnouncementSchedule.current(feed(), now, zone, appVersion, isDebug)

    /**
     * The entry that should open by itself now, or null. At most one opens in
     * [MIN_GAP_MS], however many are due, so a busy file is read over several
     * visits rather than as a stack of sheets.
     */
    fun nextToShow(
        appVersion: String,
        isDebug: Boolean,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): AnnouncementOccurrence? {
        val lastShown = prefs.getLong(KEY_LAST_POPUP, 0L)
        val nowMs = now.toEpochMilli()
        if (lastShown in 1..nowMs && nowMs - lastShown < MIN_GAP_MS) return null
        val seen = seen()
        return AnnouncementSchedule.nextToShow(
            current = current(appVersion, isDebug, now, zone),
            seen = seen,
            shownOn = ::shownOn,
            today = AnnouncementSchedule.today(now, zone),
        )
    }

    fun seen(): Set<String> = prefs.getStringSet(KEY_SEEN, emptySet()).orEmpty()

    /**
     * Whether the list should show it as read: closed for good, or, for a
     * daily one, already opened today.
     */
    fun isRead(
        occurrence: AnnouncementOccurrence,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean = occurrence.key in seen() ||
        occurrence.announcement.show == AnnouncementShow.DAILY &&
        shownOn(occurrence.key) == AnnouncementSchedule.today(now, zone)

    /** It opened by itself: start the gap, and count the day for a daily one. */
    fun markShown(occurrence: AnnouncementOccurrence, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()) {
        prefs.edit()
            .putLong(KEY_LAST_POPUP, now.toEpochMilli())
            .putLong(KEY_SHOWN_ON + occurrence.key, AnnouncementSchedule.today(now, zone).toEpochDay())
            .apply()
    }

    /** Closed for good: it never opens by itself again (a yearly one, until next year). */
    fun markSeen(occurrence: AnnouncementOccurrence) {
        val seen = LinkedHashSet(seen())
        seen.remove(occurrence.key)
        seen.add(occurrence.key)
        // A string set has no order, so the cap drops arbitrary old keys; with
        // a few notes a year it is never reached.
        val kept = if (seen.size > MAX_SEEN) seen.toList().takeLast(MAX_SEEN).toSet() else seen
        prefs.edit().putStringSet(KEY_SEEN, kept).apply()
    }

    private fun shownOn(key: String): LocalDate? =
        prefs.getLong(KEY_SHOWN_ON + key, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)

    /** A link or picture path from the file, made absolute. */
    fun resolve(repoPath: String, value: String): String? = AnnouncementLinks.resolve(repoPath, value)

    companion object {
        private const val TAG = "Announcements"
        private const val PREFS = "announcements"
        private const val KEY_ETAG = "etag"
        private const val KEY_LAST_ATTEMPT = "last_attempt_at"
        private const val KEY_LAST_CHECKED = "last_checked_at"
        private const val KEY_LAST_FAILED = "last_failed"
        private const val KEY_LAST_POPUP = "last_popup_at"
        private const val KEY_SEEN = "seen"
        private const val KEY_SHOWN_ON = "shown_on:"

        /** How often an open app looks for a new file: a few times a day, each usually a 304. */
        const val CHECK_EVERY_MS = 3L * 60L * 60L * 1000L
        const val RETRY_AFTER_FAILURE_MS = 30L * 60L * 1000L

        /** The least time between two announcements opening by themselves. */
        const val MIN_GAP_MS = 30L * 60L * 1000L

        /** A notes file is a few kilobytes; more than this is not one. */
        const val MAX_BYTES = 256 * 1024
        private const val MAX_SEEN = 300

        private val fetchMutex = Mutex()
        private val client: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .buildThroughProxy()
        }

        /** `InputStream.readNBytes` is API 33; this reads at most [limit] bytes on any version. */
        private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            while (out.size() < limit) {
                val read = read(chunk, 0, minOf(chunk.size, limit - out.size()))
                if (read < 0) break
                out.write(chunk, 0, read)
            }
            return out.toByteArray()
        }
    }
}
