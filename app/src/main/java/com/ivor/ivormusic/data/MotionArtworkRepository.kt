package com.ivor.ivormusic.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import com.ivor.ivormusic.util.KLog
import java.io.IOException

/** Owned by the player host, not process-global. No account, third-party proxy or listening-history store. */
internal class MotionArtworkRepository(context: Context) {
    private val tokens = AppleWebToken(context.cacheDir)
    private val lock = Mutex()
    private data class CachedArtwork(val urls: List<String>, val until: Long)
    /** Keyed by tier as well as track: changing the picker must not serve the old rendition for six hours. */
    private data class Key(val track: MotionArtworkResolver.Track, val quality: MotionArtworkQuality)
    private val results = object : LinkedHashMap<Key, CachedArtwork>(24, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, CachedArtwork>?) = size > 24
    }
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
            val bearer = tokens.get() ?: return emptyList()
            val request = Request.Builder().url(url).header("Authorization", "Bearer $bearer")
                .header("Origin", AppleWebToken.HOME).header("Referer", "${AppleWebToken.HOME}/").build()
            val response = AppleWebToken.read(request, 2_000_000)
            KLog.d(TAG, "Catalog search answered HTTP ${response.code}")
            if (response.code == 401 || response.code == 403) {
                tokens.forget(bearer)
                if (attempt == 0) return@repeat
            }
            if (response.code !in 200..299) throw IOException("Artwork catalog unavailable")
            val master = MotionArtworkResolver.masterUrl(JSONObject(response.text), track)
            if (master == null) {
                // Most songs simply have no animated cover; this is the ordinary outcome.
                KLog.d(TAG, "No matching album with motion artwork in the catalog reply")
                return emptyList()
            }
            val playlist = AppleWebToken.read(Request.Builder().url(master).build(), 256_000)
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

    companion object {
        private const val TAG = "MotionArtwork"
    }
}
