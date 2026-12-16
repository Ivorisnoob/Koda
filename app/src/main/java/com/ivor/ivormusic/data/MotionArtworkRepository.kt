package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.NetworkPolicy

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import com.ivor.ivormusic.util.KLog
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/** Owned by the player host, not process-global. No account, third-party proxy or listening-history store. */
internal class MotionArtworkRepository(context: Context) {
    private val tokenFile = File(context.cacheDir, "motion-artwork-web-token")
    private val lock = Mutex()
    private val client = NetworkPolicy.builder("MotionArtworkRepository").connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).buildThroughProxy()
    private data class CachedArtwork(val urls: List<String>, val until: Long)
    /** Keyed by tier as well as track: changing the picker must not serve the old rendition for six hours. */
    private data class Key(val track: MotionArtworkResolver.Track, val quality: MotionArtworkQuality)
    private val results = object : LinkedHashMap<Key, CachedArtwork>(24, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, CachedArtwork>?) = size > 24
    }
    private var token: String? = null
    private var retryAfter = 0L

    /** An ordered fallback chain for the surface to work down, or empty when there is no cover. */
    suspend fun resolve(song: Song, quality: MotionArtworkQuality): List<String> = withContext(Dispatchers.IO) {
        lock.withLock {
            val track = MotionArtworkResolver.Track(song.title, song.artist, song.album, song.duration)
            val key = Key(track, quality)
            val now = System.currentTimeMillis()
            results[key]?.takeIf { it.until > now }?.let { return@withLock it.urls }
            if (now < retryAfter || track.title.isBlank() || track.artist.isBlank()) return@withLock emptyList()
            val urls = try {
                withTimeoutOrNull(25_000) { lookup(track, quality) } ?: emptyList()
            } catch (e: IOException) {
                // Provider failures must never turn every skip into another request storm,
                // but they must not be invisible either: this whole feature shipped as a
                // silent no-op because nothing here said why it had given up.
                KLog.w(TAG, "Motion artwork lookup failed; using static cover", e)
                retryAfter = now + 60_000
                emptyList()
            } catch (e: org.json.JSONException) {
                KLog.w(TAG, "Motion artwork catalog reply was not readable JSON", e)
                emptyList()
            }
            results[key] = CachedArtwork(urls, now + if (urls.isEmpty()) 15 * 60_000 else 6 * 60 * 60_000)
            urls
        }
    }

    private suspend fun lookup(track: MotionArtworkResolver.Track, quality: MotionArtworkQuality): List<String> {
        val url = "https://amp-api-edge.music.apple.com/v1/catalog/us/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "${track.title} ${track.artist}")
            .addQueryParameter("types", "songs").addQueryParameter("include[songs]", "albums")
            .addQueryParameter("format[resources]", "map").addQueryParameter("extend", "editorialVideo")
            .addQueryParameter("l", "en-US").addQueryParameter("limit", "10")
            .addQueryParameter("platform", "web").build()
        repeat(2) { attempt ->
            val bearer = webToken() ?: return emptyList()
            val request = Request.Builder().url(url).header("Authorization", "Bearer $bearer")
                .header("Origin", HOME).header("Referer", "$HOME/").build()
            val response = get(request, 2_000_000)
            KLog.d(TAG, "Catalog search answered HTTP ${response.code}")
            if (response.code == 401 || response.code == 403) {
                token = null
                tokenFile.delete()
                if (attempt == 0) return@repeat
            }
            if (response.code !in 200..299) throw IOException("Artwork catalog unavailable")
            val master = MotionArtworkResolver.masterUrl(JSONObject(response.text), track)
            if (master == null) {
                // Most songs simply have no animated cover; this is the ordinary outcome.
                KLog.d(TAG, "No matching album with motion artwork in the catalog reply")
                return emptyList()
            }
            val playlist = get(Request.Builder().url(master).build(), 256_000)
            if (playlist.code !in 200..299) {
                throw IOException("Artwork playlist unavailable (HTTP ${playlist.code})")
            }
            val chain = MotionArtworkResolver.renditions(master, playlist.text, quality)
            KLog.i(TAG, if (chain.isEmpty()) "Motion artwork found but no rendition the $quality tier admits"
                else "Motion artwork rendition selected for $quality with ${chain.size - 1} fallback(s)")
            return chain
        }
        return emptyList()
    }

    private suspend fun webToken(): String? {
        val now = System.currentTimeMillis() / 1_000
        token?.takeIf { MotionArtworkResolver.usableWebToken(it, now) }?.let { return it }
        if (tokenFile.isFile && tokenFile.length() < 8_192) {
            tokenFile.readText().takeIf { MotionArtworkResolver.usableWebToken(it, now) }?.let {
                token = it
                return it
            }
        }
        // Only the head is needed: the bundle link sits in <head> (byte ~30,000 of a page
        // that grew to 2.5 MB in December 2026, past the old 2 MB cap, and with it every
        // lookup failed). Reading a prefix keeps the bound without breaking as the page grows.
        val home = getWeb(HOME, 2_000_000, prefixOnly = true)
        if (home.code !in 200..299) throw IOException("Artwork web player unavailable (HTTP ${home.code})")
        val asset = Regex("""/assets/[^"'<>\s]*index[^"'<>\s]*\.js""").find(home.text)?.value
        if (asset == null) {
            KLog.w(TAG, "Web player carries no asset bundle; motion artwork unavailable")
            return null
        }
        val bundle = getWeb(HOME + asset, 12_000_000)
        if (bundle.code !in 200..299) throw IOException("Artwork web bundle unavailable (HTTP ${bundle.code})")
        val found = Regex("""eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
            .findAll(bundle.text).map { it.value }
            .firstOrNull { MotionArtworkResolver.usableWebToken(it, now) }
        if (found == null) {
            KLog.w(TAG, "No usable web token in the asset bundle; motion artwork unavailable")
            return null
        }
        token = found
        // Cache only public authentication material, never song names or search responses on disk.
        try { tokenFile.writeText(found) } catch (_: IOException) { /* Memory cache still works. */ }
        return found
    }

    /**
     * Apple answers https://music.apple.com with a 301 to a locale path, so the token
     * scrape cannot be a single hop - and the client refusing redirects outright is what
     * made the whole feature a silent no-op. Redirects are followed here instead of by
     * OkHttp so each hop is still checked against [MotionArtworkResolver.isWebUrl]: an
     * off-Apple Location ends the walk rather than becoming a request.
     */
    private suspend fun getWeb(url: String, limit: Long, prefixOnly: Boolean = false): Reply {
        var current = url
        repeat(MAX_WEB_REDIRECTS) {
            if (!MotionArtworkResolver.isWebUrl(current)) {
                throw IOException("Artwork web host not allowed")
            }
            val reply = get(Request.Builder().url(current).build(), limit, prefixOnly)
            val location = reply.location
            if (reply.code !in 300..399 || location == null) return reply
            current = (current.toHttpUrl().resolve(location) ?: throw IOException("Artwork redirect unresolvable"))
                .toString()
        }
        throw IOException("Artwork web player redirected too many times")
    }

    private data class Reply(val code: Int, val text: String, val location: String?)

    /**
     * Reads at most [limit] bytes. Past it the response is refused, or with [prefixOnly]
     * the first [limit] bytes are kept and the rest is never downloaded.
     */
    private suspend fun get(request: Request, limit: Long, prefixOnly: Boolean = false): Reply =
        suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { continuation.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                try {
                    val reply = response.use {
                        val source = it.body?.source() ?: throw IOException("Missing artwork response")
                        val text = if (prefixOnly) {
                            source.request(limit)
                            source.buffer.readUtf8(minOf(limit, source.buffer.size))
                        } else {
                            if (source.request(limit + 1)) throw IOException("Artwork response too large")
                            source.readUtf8()
                        }
                        Reply(it.code, text, it.header("Location"))
                    }
                    continuation.resume(reply)
                } catch (e: IOException) { continuation.resumeWithException(e) }
            }
        })
    }

    companion object {
        private const val TAG = "MotionArtwork"
        private const val HOME = "https://music.apple.com"
        private const val MAX_WEB_REDIRECTS = 4
    }
}
