package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.NetworkPolicy

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ivor.ivormusic.BuildConfig
import com.ivor.ivormusic.R
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.ivor.ivormusic.data.proxy.buildThroughProxy

data class ListenBrainzState(
    val enabled: Boolean = false,
    val user: String = "",
    val connected: Boolean = false,
    val busy: Boolean = false,
    val queued: Int = 0,
    val listenCount: Long? = null,
    val recent: List<ListenBrainzTrack> = emptyList(),
    val playingNow: ListenBrainzTrack? = null,
    val refreshedAt: Long = 0,
    val error: String? = null,
)

/**
 * ListenBrainz scrobbling, beside Last.fm and independent of it (#390).
 *
 * Shaped on purpose like [LastFmRepository], for the same reasons: Settings and
 * `MusicService` hold one process-wide coordinator so they share connection
 * status, drain the offline queue one batch at a time, and cancel the same
 * calls when it is turned off. The two integrations share nothing else - each
 * has its own switch, store and queue, so either runs with the other off.
 *
 * Only a user token is needed (listenbrainz.org/settings), checked with
 * `GET /1/validate-token` before it is saved; there is no browser sign-in and
 * no application key. Listens follow the documented client rule: a play counts
 * after half the track or four minutes, whichever is lower, and is sent with
 * its playback start as `listened_at`.
 */
class ListenBrainzRepository private constructor(private val context: Context) {
    private val prefs = openPrivatePrefs(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private var generation = 0
    internal val recordingGeneration get() = generation
    private var operation: Job? = null
    private var retryAfter = 0L
    // The documentation asks for at most one call per second, and paces
    // clients through the X-RateLimit headers; both are honoured in [call].
    private var lastCallAt = 0L
    private var rateLimitedUntil = 0L
    private val client = NetworkPolicy.builder("ListenBrainzRepository")
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .buildThroughProxy()
    private val mutable = MutableStateFlow(snapshot())
    val state = mutable.asStateFlow()
    private val privacyPreferences = ThemePreferences(context)

    init {
        scope.launch {
            state.map { it.enabled }.distinctUntilChanged().collect { enabled ->
                hintPrefs(context).edit().putBoolean(KEY_HINT_ENABLED, enabled).apply()
            }
        }
        scope.launch {
            combine(IncognitoMode.enabled(context), privacyPreferences.localOnlyMode) { incognito, local -> incognito || local }
                .collect { paused ->
                    if (paused) {
                        generation++
                        operation?.cancel()
                        client.dispatcher.cancelAll()
                        mutable.value = state.value.copy(busy = false)
                    }
                }
        }
    }

    private fun value(key: String) = prefs.getString(key, "").orEmpty()
    private fun queue() = runCatching { JSONArray(value(KEY_QUEUE).ifEmpty { "[]" }) }.getOrDefault(JSONArray())
    private fun snapshot(): ListenBrainzState {
        val playing = runCatching { ListenBrainzProtocol.listens(JSONObject(value(KEY_PLAYING))) }.getOrDefault(emptyList())
        return ListenBrainzState(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            user = value(KEY_USER),
            connected = value(KEY_TOKEN).isNotEmpty(),
            queued = queue().length(),
            listenCount = prefs.getLong(KEY_COUNT, -1).takeIf { it >= 0 },
            recent = runCatching { ListenBrainzProtocol.listens(JSONObject(value(KEY_RECENT))) }.getOrDefault(emptyList()),
            playingNow = playing.firstOrNull(),
            refreshedAt = prefs.getLong(KEY_REFRESHED, 0),
        )
    }

    fun allowed() = state.value.enabled && !IncognitoMode.isEnabled(context) && !ThemePreferences.isLocalOnly(context)
    fun canScrobble() = allowed() && state.value.connected

    fun setEnabled(enabled: Boolean) {
        generation++
        retryAfter = 0
        operation?.cancel()
        client.dispatcher.cancelAll()
        // Turning it off clears unsent listens, as Last.fm's switch does.
        prefs.edit().putBoolean(KEY_ENABLED, enabled).remove(KEY_QUEUE).apply()
        mutable.value = snapshot()
    }

    /** Forgets the token, the account and everything cached for it. */
    fun disconnect() {
        setEnabled(false)
        prefs.edit().clear().apply()
        mutable.value = snapshot()
    }

    fun reportBrowserFailure() {
        mutable.value = state.value.copy(error = context.getString(R.string.listenbrainz_error_browser))
    }

    /**
     * Checks [rawToken] with ListenBrainz and saves it only when it is valid.
     * Connecting a different account drops the previous account's queue and
     * cache, so no listen is ever sent under someone else's name.
     */
    fun connect(rawToken: String) {
        if (!allowed()) return
        val token = rawToken.trim()
        if (!ListenBrainzProtocol.isTokenShaped(token)) {
            mutable.value = state.value.copy(error = context.getString(R.string.listenbrainz_error_token_format))
            return
        }
        generation++
        operation?.cancel()
        client.dispatcher.cancelAll()
        retryAfter = 0
        work {
            val response = call(ListenBrainzProtocol.API_ROOT.toHttpUrl().newBuilder()
                .addPathSegment("1").addPathSegment("validate-token").build(), token = token)
            check(response.status == 200) { context.getString(R.string.listenbrainz_error_code, response.status) }
            val user = ListenBrainzProtocol.validatedUser(JSONObject(response.body))
            check(user != null) { context.getString(R.string.listenbrainz_error_token_invalid) }
            if (!user.equals(value(KEY_USER), ignoreCase = true)) {
                prefs.edit().remove(KEY_QUEUE).remove(KEY_COUNT).remove(KEY_RECENT).remove(KEY_PLAYING)
                    .remove(KEY_REFRESHED).apply()
            }
            prefs.edit().putString(KEY_TOKEN, token).putString(KEY_USER, user).apply()
            mutable.value = snapshot().copy(busy = true)
            flush()
            refreshData()
        }
    }

    fun refresh() = work { flush(); refreshData() }

    fun nowPlaying(artist: String, track: String, release: String, durationMs: Long, mediaId: String?, streamed: Boolean) {
        if (!canScrobble() || operation?.isActive == true) return
        val listen = ListenBrainzProtocol.listen(artist, track, release, durationMs, mediaId, streamed, BuildConfig.VERSION_NAME)
        // Best effort, like Last.fm's now playing: nothing is queued for it.
        work { submit(ListenBrainzProtocol.TYPE_PLAYING_NOW, listOf(listen)) }
    }

    fun enqueue(
        artist: String, track: String, release: String, durationMs: Long,
        mediaId: String?, streamed: Boolean, listenedAt: Long,
    ) {
        if (!canScrobble()) return
        if (listenedAt < ListenBrainzProtocol.LISTEN_MINIMUM_TS) return
        val entries = queue()
        if (entries.length() >= MAX_QUEUE) {
            mutable.value = state.value.copy(error = context.getString(R.string.listenbrainz_error_full))
            return
        }
        entries.put(ListenBrainzProtocol.listen(artist, track, release, durationMs, mediaId, streamed,
            BuildConfig.VERSION_NAME, listenedAt))
        prefs.edit().putString(KEY_QUEUE, entries.toString()).apply()
        mutable.value = state.value.copy(queued = entries.length())
        syncPending()
    }

    fun syncPending() {
        if (canScrobble() && state.value.queued > 0 && operation?.isActive != true) work { flush() }
    }

    /**
     * Sends the queue oldest first, a batch at a time, and persists after each
     * acknowledgement so a listen is never sent twice by Koda. A batch the
     * server refuses as malformed (400) is retried one listen at a time, and a
     * single listen it still refuses is dropped and reported: keeping it would
     * block every listen behind it forever. Network failures, rate limits and
     * server errors keep the queue as it is.
     */
    private suspend fun flush() {
        var batchSize = ListenBrainzProtocol.BATCH_SIZE
        while (canScrobble()) {
            val entries = queue()
            if (entries.length() == 0) return
            val count = minOf(batchSize, entries.length())
            val listens = (0 until count).map { entries.getJSONObject(it) }
            val status = submit(ListenBrainzProtocol.queuedType(count), listens)
            when {
                status == 200 -> dropFromQueue(count, error = state.value.error)
                status == 400 && count > 1 -> batchSize = 1
                status == 400 -> dropFromQueue(1, error = context.getString(R.string.listenbrainz_error_rejected))
                else -> error(context.getString(R.string.listenbrainz_error_code, status))
            }
        }
    }

    private fun dropFromQueue(count: Int, error: String?) {
        // Only flush removes, under the mutex; enqueue only appends. So the
        // first [count] entries are still the ones that were just sent.
        val current = queue()
        val rest = JSONArray()
        for (index in count until current.length()) rest.put(current.get(index))
        prefs.edit().putString(KEY_QUEUE, rest.toString()).apply()
        mutable.value = state.value.copy(queued = rest.length(), error = error)
    }

    /** Returns the HTTP status for 200 and 400; every other answer throws from [call]. */
    private suspend fun submit(listenType: String, listens: List<JSONObject>): Int {
        val url = ListenBrainzProtocol.API_ROOT.toHttpUrl().newBuilder()
            .addPathSegment("1").addPathSegment("submit-listens").build()
        return call(url, token = value(KEY_TOKEN), body = ListenBrainzProtocol.submission(listenType, listens)).status
    }

    private suspend fun refreshData() {
        if (!state.value.connected) return
        val user = value(KEY_USER)
        if (user.isBlank()) return
        fun userUrl(endpoint: String, count: Int? = null): HttpUrl = ListenBrainzProtocol.API_ROOT.toHttpUrl().newBuilder()
            .addPathSegment("1").addPathSegment("user").addPathSegment(user).addPathSegment(endpoint)
            .apply { if (count != null) addQueryParameter("count", count.toString()) }.build()
        val countResponse = call(userUrl("listen-count"), token = value(KEY_TOKEN))
        val count = if (countResponse.status == 200) ListenBrainzProtocol.listenCount(JSONObject(countResponse.body)) else null
        val listensResponse = call(userUrl("listens", RECENT_COUNT), token = value(KEY_TOKEN))
        check(listensResponse.status == 200) { context.getString(R.string.listenbrainz_error_code, listensResponse.status) }
        val recentJson = JSONObject(listensResponse.body)
        val recent = ListenBrainzProtocol.listens(recentJson)
        val playingResponse = call(userUrl("playing-now"), token = value(KEY_TOKEN))
        val playingJson = if (playingResponse.status == 200) playingResponse.body else ""
        val playing = runCatching { ListenBrainzProtocol.listens(JSONObject(playingJson)) }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
        if (count != null) editor.putLong(KEY_COUNT, count)
        editor.putString(KEY_RECENT, recentJson.toString())
            .putString(KEY_PLAYING, playingJson)
            .putLong(KEY_REFRESHED, now)
            .apply()
        mutable.value = state.value.copy(
            listenCount = count ?: state.value.listenCount,
            recent = recent,
            playingNow = playing.firstOrNull(),
            refreshedAt = now,
        )
    }

    private fun work(block: suspend () -> Unit) {
        if (!allowed() || operation?.isActive == true) return
        if (System.currentTimeMillis() < retryAfter) {
            mutable.value = state.value.copy(error = context.getString(R.string.listenbrainz_error_wait))
            return
        }
        val expected = generation
        operation = scope.launch {
            mutex.withLock {
                mutable.value = state.value.copy(busy = true, error = null)
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    if (e is IOException) retryAfter = System.currentTimeMillis() + RETRY_COOLDOWN_MS
                    if (expected == generation) mutable.value = state.value.copy(error = when (e) {
                        is IOException -> context.getString(R.string.listenbrainz_error_network)
                        is IllegalStateException -> e.message ?: context.getString(R.string.listenbrainz_error_generic)
                        else -> context.getString(R.string.listenbrainz_error_generic)
                    })
                } finally {
                    if (expected == generation) mutable.value = state.value.copy(busy = false)
                }
            }
        }
    }

    private class Answer(val status: Int, val body: String)

    /**
     * One API call, paced to the documented one-per-second limit and to what
     * the rate-limit headers say. Answers 200 and 400 are returned; 401 means
     * the token was revoked and forgets it (keeping the queue, which belongs to
     * the same account and goes once it is connected again), 429 and server
     * errors hold further calls back, and any other status is an error.
     */
    private suspend fun call(url: HttpUrl, token: String, body: String? = null): Answer {
        check(allowed()) { context.getString(R.string.listenbrainz_error_paused) }
        val expected = generation
        val waitForLimit = rateLimitedUntil - System.currentTimeMillis()
        check(waitForLimit <= MAX_INLINE_WAIT_MS) { context.getString(R.string.listenbrainz_error_limit) }
        val wait = maxOf(waitForLimit, lastCallAt + MIN_CALL_GAP_MS - System.currentTimeMillis())
        if (wait > 0) delay(wait)
        ensureActiveRequest(expected)
        val builder = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Authorization", "Token $token")
        if (body != null) builder.post(body.toRequestBody(JSON))
        val request = client.newCall(builder.build())
        lastCallAt = System.currentTimeMillis()
        val answer = suspendCancellableCoroutine<Triple<Int, String, Pair<String?, String?>>> { continuation ->
            continuation.invokeOnCancellation { request.cancel() }
            request.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val result = response.use {
                            Triple(it.code, it.body?.string().orEmpty(),
                                it.header("X-RateLimit-Remaining") to it.header("X-RateLimit-Reset-In"))
                        }
                        if (continuation.isActive) continuation.resume(result)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
        ensureActiveRequest(expected)
        val (status, text, limits) = answer
        val waitSeconds = ListenBrainzProtocol.waitSeconds(status, limits.first, limits.second)
        if (waitSeconds > 0) rateLimitedUntil = System.currentTimeMillis() + waitSeconds * 1000
        return when {
            status == 200 || status == 400 -> Answer(status, text)
            status == 401 -> {
                prefs.edit().remove(KEY_TOKEN).apply()
                mutable.value = state.value.copy(connected = false)
                error(context.getString(R.string.listenbrainz_error_revoked))
            }
            status == 429 -> {
                retryAfter = rateLimitedUntil
                error(context.getString(R.string.listenbrainz_error_limit))
            }
            status >= 500 -> {
                retryAfter = System.currentTimeMillis() + RETRY_COOLDOWN_MS
                error(context.getString(R.string.listenbrainz_error_server))
            }
            else -> error(context.getString(R.string.listenbrainz_error_code, status))
        }
    }

    private fun ensureActiveRequest(expected: Int) {
        if (generation != expected || !allowed()) throw CancellationException("ListenBrainz disabled or identity changed")
    }

    companion object {
        private const val TAG = "ListenBrainzRepository"
        private const val PRIVATE_PREFS = "listenbrainz_private"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER = "user"
        private const val KEY_QUEUE = "queue"
        private const val KEY_COUNT = "listen_count"
        private const val KEY_RECENT = "recent"
        private const val KEY_PLAYING = "playing_now"
        private const val KEY_REFRESHED = "refreshed"

        private const val MAX_QUEUE = 1000
        private const val RECENT_COUNT = 20
        private const val MIN_CALL_GAP_MS = 1_000L
        private const val MAX_INLINE_WAIT_MS = 60_000L
        private const val RETRY_COOLDOWN_MS = 300_000L

        // The documentation requires a User-Agent of the form
        // "Application/<version> ( contact-url )" and may block requests without one.
        private val USER_AGENT = "Koda/${BuildConfig.VERSION_NAME} ( https://github.com/Ivorisnoob/Koda )"
        private val JSON = "application/json".toMediaType()

        // Plain mirror of the enabled flag, as for Last.fm: the music service
        // reads it to skip the encrypted store when ListenBrainz is off.
        private const val HINT_PREFS = "listenbrainz_hint"
        private const val KEY_HINT_ENABLED = "enabled"

        @Volatile private var instance: ListenBrainzRepository? = null
        fun get(context: Context): ListenBrainzRepository = instance ?: synchronized(this) {
            instance ?: ListenBrainzRepository(context.applicationContext).also { instance = it }
        }

        /** See [LastFmRepository.mayBeEnabled]; the same rules for this store. */
        fun mayBeEnabled(context: Context): Boolean {
            val hints = hintPrefs(context)
            if (hints.contains(KEY_HINT_ENABLED)) return hints.getBoolean(KEY_HINT_ENABLED, false)
            val storeExists =
                File(context.applicationContext.dataDir, "shared_prefs/$PRIVATE_PREFS.xml").exists()
            if (!storeExists) hints.edit().putBoolean(KEY_HINT_ENABLED, false).apply()
            return storeExists
        }

        private fun hintPrefs(context: Context): SharedPreferences =
            context.applicationContext.getSharedPreferences(HINT_PREFS, Context.MODE_PRIVATE)

        @Suppress("DEPRECATION")
        private fun buildPrivatePrefs(context: Context): SharedPreferences =
            EncryptedSharedPreferences.create(context, PRIVATE_PREFS,
                MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)

        /**
         * The recovery [LastFmRepository] uses, for the reasons written there:
         * an unreadable store is deleted and rebuilt, and failing that a
         * volatile store keeps the app up. Only this file is deleted, never the
         * shared master key.
         */
        private fun openPrivatePrefs(context: Context): SharedPreferences = try {
            buildPrivatePrefs(context)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Encrypted ListenBrainz store unreadable, resetting", e)
            try {
                context.deleteSharedPreferences(PRIVATE_PREFS)
                buildPrivatePrefs(context)
            } catch (retry: kotlinx.coroutines.CancellationException) {
                throw retry
            } catch (retry: Exception) {
                KLog.e(TAG, "Encrypted ListenBrainz store unavailable; using volatile store", retry)
                VolatileSharedPreferences()
            }
        }
    }
}
