package com.ivor.ivormusic.data.songlink

import com.ivor.ivormusic.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/**
 * Every request Koda makes to MusicBrainz, from the share sheet and from a
 * Spotify import alike. MusicBrainz asks apps not to start requests more than
 * once a second and to name themselves, so both go through one gate: two
 * features each keeping their own second would together break the limit.
 */
internal object MusicBrainzGate {
    // MusicBrainz asks every app to name itself, its version and a contact.
    private val AGENT = "Koda/${BuildConfig.VERSION_NAME} ( https://github.com/Ivorisnoob/Koda )"
    private const val SPACING_MS = 1_100L
    /** A 503 is MusicBrainz saying "too fast"; one more try after a pause. */
    private const val BUSY_RETRY_MS = 1_600L

    private val gate = Mutex()
    private var nextRequest = System.nanoTime()
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .buildThroughProxy()

    /** The JSON body, or null for any failure. */
    suspend fun get(url: String): String? = answer(url)?.takeIf { it.code in 200..299 }?.body

    /** What MusicBrainz answered, or null when it never answered (no connection, a timeout). */
    data class Answer(val code: Int, val body: String?)

    /**
     * MusicBrainz's answer with its status, so a caller can tell "no such
     * recording" (a 404, an answer worth keeping) from no answer at all.
     */
    suspend fun answer(url: String): Answer? {
        for (attempt in 0..1) {
            gate.withLock {
                val waitMs = TimeUnit.NANOSECONDS.toMillis(nextRequest - System.nanoTime())
                if (waitMs >= 0) delay(waitMs + 1)
                nextRequest = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SPACING_MS)
            }
            val (code, body) = fetch(url) ?: return null
            if (code == 503 && attempt == 0) {
                delay(BUSY_RETRY_MS)
                continue
            }
            return Answer(code, body)
        }
        return null
    }

    private suspend fun fetch(url: String): Pair<Int, String?>? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                response.code to (if (response.isSuccessful) response.body?.string() else null)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
}
