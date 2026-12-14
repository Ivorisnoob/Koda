package com.ivor.ivormusic.video.cast

import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoQuality
import com.ivor.ivormusic.data.VideoStreamDelivery
import com.ivor.ivormusic.data.VideoStreamResult
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/**
 * A watch id isn't a media resource. Only consider original, anonymous responses,
 * before Koda's phone quality picker collapses the muxed and split variants.
 * No DASH/HLS until we can verify the audio rendition, segments, DRM and CORS.
 */
internal fun directCastCandidate(
    item: VideoItem,
    result: VideoStreamResult,
    nowSeconds: Long,
): VideoQuality? {
    if (!result.anonymousPlayer || item.access != null || item.isLive ||
        result.audioTracks.isNotEmpty() || result.qualities.any { it.isLive }
    ) return null
    return result.qualities.filter { quality ->
        quality.delivery == VideoStreamDelivery.MUXED_PROGRESSIVE &&
            quality.isMp4Container && !quality.isHdr && compatibleCodecs(quality) &&
            publicMediaUrl(quality.url, nowSeconds)
    }.maxByOrNull { it.height }
}

private fun compatibleCodecs(quality: VideoQuality): Boolean {
    val codecs = quality.codec?.lowercase()?.split(',')?.map { it.trim() } ?: return false
    if (codecs.size != 2 || "mp4a.40.2" !in codecs) return false
    val video = codecs.singleOrNull { it.matches(Regex("avc1[.][0-9a-f]{6}")) } ?: return false
    return video.substring(5, 7).toInt(16) in setOf(66, 77, 100) &&
        video.takeLast(2).toInt(16) in 10..41 && quality.width in 1..1920 &&
        quality.height in 1..1080 && quality.frameRate in 1..30
}

// Only CDN delivery parameters. No app keys, proof tokens, session identifiers,
// visitor data, nested URLs or header overrides. Never rewrite the signed URL.
private val deliveryKeys = """
    expire ei ip id itag source requiressl xpc met mh mm mn ms mv mvi pl rms
    initcwndbps spc vprv svpuc mime ns gir clen ratebypass dur lmt mt fvip
    keepalive fexp c txp n sparams sig signature lsparams lsig alr cp rn rbuf
    bui smp is_replay xtags gcr geo redirect_counter cms_redirect rqh yes
    sgoap sgovp itct fvd chead stz eadir agara srfvp rbuf cver
""".trim().split(Regex("\\s+")).toSet()

internal fun publicMediaUrl(raw: String, nowSeconds: Long): Boolean {
    val url = raw.toHttpUrlOrNull() ?: return false
    if (!url.isHttps || url.port != 443 || url.fragment != null || url.username.isNotEmpty() ||
        url.password.isNotEmpty() || !url.host.endsWith(".googlevideo.com") ||
        url.encodedPath != "/videoplayback" || url.toString() != raw ||
        url.queryParameterNames.size != url.querySize || !deliveryKeys.containsAll(url.queryParameterNames)
    ) return false
    if ((0 until url.querySize).any { url.queryParameterValue(it)?.contains("://") == true }) return false
    val expiry = url.queryParameter("expire")?.toLongOrNull() ?: return false
    return expiry > nowSeconds + 120 && url.queryParameter("source") == "youtube" &&
        url.queryParameter("mime") == "video/mp4" && url.queryParameter("itag")?.toIntOrNull() != null
}

// Deliberately independent of YouTubeHttp. No cookies, account interceptors,
// impersonated client, redirects, retries or request logs. Only after consent.
private val probeClient by lazy {
    OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(5, TimeUnit.SECONDS).buildThroughProxy()
}

/** A phone-side rejection is conclusive. A pass only permits a paused receiver LOAD. */
internal fun probeDirectCast(
    raw: String,
    nowSeconds: Long = System.currentTimeMillis() / 1000,
    client: OkHttpClient = probeClient,
): Boolean {
    if (!publicMediaUrl(raw, nowSeconds)) return false
    fun checkRange(first: Long, last: Long): Long? {
        val request = Request.Builder().url(raw).header("Range", "bytes=$first-$last").build()
        return client.newCall(request).execute().use { response ->
            if (response.code != 206 || response.header("Content-Type")?.substringBefore(';') != "video/mp4") {
                return@use null
            }
            val range = response.header("Content-Range") ?: return@use null
            val size = range.substringAfter('/').toLongOrNull() ?: return@use null
            if (size <= last || range != "bytes $first-$last/$size") return@use null
            val bytes = response.body?.source()?.readByteArray(last - first + 1) ?: return@use null
            if (first == 0L && String(bytes, 4, 4, Charsets.US_ASCII) != "ftyp") return@use null
            size
        }
    }
    return try {
        val length = checkRange(0, 15) ?: return false
        checkRange(length - 1, length - 1) == length
    } catch (_: java.io.IOException) {
        false
    }
}
