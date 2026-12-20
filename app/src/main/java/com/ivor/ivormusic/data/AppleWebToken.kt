package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.proxy.buildThroughProxy
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The public token Apple's own web player uses to read its catalogue, scraped
 * from music.apple.com's script bundle. Motion artwork and the share sheet both
 * read the catalogue with it.
 *
 * Each owner keeps its own instance; they share the token through one file in
 * the cache folder, so a token one scrapes is the other's next read and a
 * second scrape is rare. Nothing but the token is ever written to disk.
 */
internal class AppleWebToken(cacheDir: File) {
    private val file = File(cacheDir, FILE_NAME)
    private val lock = Mutex()
    private var token: String? = null

    /**
     * A usable token, or null when the web player carries none or a scrape failed
     * in the last minute; throws [IOException] when Apple can't be reached. Runs on
     * the IO dispatcher whoever calls it: the scrape reads files and runs regexes
     * over megabytes of script.
     */
    suspend fun get(): String? = withContext(Dispatchers.IO) { lock.withLock { read() } }

    private suspend fun read(): String? {
        val now = System.currentTimeMillis() / 1_000
        token?.takeIf { MotionArtworkResolver.usableWebToken(it, now) }?.let { return it }
        if (file.isFile && file.length() < 8_192) {
            file.readText().takeIf { MotionArtworkResolver.usableWebToken(it, now) }?.let {
                token = it
                return it
            }
        }
        if (System.currentTimeMillis() < failedUntil) return null
        return try {
            scrape(now)
        } catch (e: Throwable) {
            // A scrape is megabytes; on a slow connection one that failed would only
            // fail again, so every owner waits a minute before the next.
            failedUntil = System.currentTimeMillis() + RETRY_AFTER_MS
            throw e
        }
    }

    private suspend fun scrape(now: Long): String? {
        // Only the head is needed: the bundle link sits in <head> (byte ~30,000 of a page
        // that grew to 2.5 MB in December 2026, past the old 2 MB cap, and with it every
        // lookup failed). Reading a prefix keeps the bound without breaking as the page grows.
        val home = getWeb(HOME, 2_000_000, prefixOnly = true)
        if (home.code !in 200..299) throw IOException("Apple web player unavailable (HTTP ${home.code})")
        val asset = Regex("""/assets/[^"'<>\s]*index[^"'<>\s]*\.js""").find(home.text)?.value
        if (asset == null) {
            KLog.w(TAG, "Web player carries no asset bundle; no catalogue token")
            return null
        }
        val bundle = getWeb(HOME + asset, 12_000_000)
        if (bundle.code !in 200..299) throw IOException("Apple web bundle unavailable (HTTP ${bundle.code})")
        val found = Regex("""eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
            .findAll(bundle.text).map { it.value }
            .firstOrNull { MotionArtworkResolver.usableWebToken(it, now) }
        if (found == null) {
            KLog.w(TAG, "No usable web token in the asset bundle")
            return null
        }
        token = found
        // Cache only public authentication material, never song names or search responses on disk.
        try { file.writeText(found) } catch (_: IOException) { /* Memory cache still works. */ }
        return found
    }

    /** Apple refused the token: drop it here and on disk so the next read scrapes a fresh one. */
    suspend fun forget(refused: String): Unit = withContext(Dispatchers.IO) {
        lock.withLock {
            if (token == refused) token = null
            try {
                if (file.isFile && file.readText() == refused) file.delete()
            } catch (_: IOException) { /* Nothing to drop. */ }
        }
    }

    /**
     * Apple answers https://music.apple.com with a 301 to a locale path, so the token
     * scrape cannot be a single hop - and the client refusing redirects outright is what
     * made motion artwork a silent no-op. Redirects are followed here instead of by
     * OkHttp so each hop is still checked against [MotionArtworkResolver.isWebUrl]: an
     * off-Apple Location ends the walk rather than becoming a request.
     */
    private suspend fun getWeb(url: String, limit: Long, prefixOnly: Boolean = false): Reply {
        var current = url
        repeat(MAX_WEB_REDIRECTS) {
            if (!MotionArtworkResolver.isWebUrl(current)) {
                throw IOException("Apple web host not allowed")
            }
            val reply = read(Request.Builder().url(current).build(), limit, prefixOnly)
            val location = reply.location
            if (reply.code !in 300..399 || location == null) return reply
            current = (current.toHttpUrl().resolve(location) ?: throw IOException("Apple redirect unresolvable"))
                .toString()
        }
        throw IOException("Apple web player redirected too many times")
    }

    internal data class Reply(val code: Int, val text: String, val location: String?)

    companion object {
        private const val TAG = "AppleWebToken"
        /** The name motion artwork has always kept its token under, so an installed copy carries over. */
        private const val FILE_NAME = "motion-artwork-web-token"
        const val HOME = "https://music.apple.com"
        private const val MAX_WEB_REDIRECTS = 4
        private const val RETRY_AFTER_MS = 60_000L

        /**
         * Until when a failed scrape holds off the next. Shared by every owner, like
         * the OkHttp client below: it describes the connection, not either feature.
         */
        @Volatile private var failedUntil = 0L

        private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).buildThroughProxy()

        /**
         * Reads at most [limit] bytes with [client] (or [using]). Past it the response is
         * refused, or with [prefixOnly] the first [limit] bytes are kept and the rest is
         * never downloaded.
         */
        suspend fun read(
            request: Request,
            limit: Long,
            prefixOnly: Boolean = false,
            using: OkHttpClient = client,
        ): Reply = suspendCancellableCoroutine { continuation ->
            val call = using.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { continuation.resumeWithException(e) }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val reply = response.use {
                            val source = it.body?.source() ?: throw IOException("Missing Apple response")
                            val text = if (prefixOnly) {
                                source.request(limit)
                                source.buffer.readUtf8(minOf(limit, source.buffer.size))
                            } else {
                                if (source.request(limit + 1)) throw IOException("Apple response too large")
                                source.readUtf8()
                            }
                            Reply(it.code, text, it.header("Location"))
                        }
                        continuation.resume(reply)
                    } catch (e: IOException) { continuation.resumeWithException(e) }
                }
            })
        }
    }
}
