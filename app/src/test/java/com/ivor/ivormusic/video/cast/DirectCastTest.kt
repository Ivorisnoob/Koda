package com.ivor.ivormusic.video.cast

import com.ivor.ivormusic.data.VideoAccess
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoQuality
import com.ivor.ivormusic.data.VideoStreamResult
import com.ivor.ivormusic.data.parseDirectVideoQualities
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DirectCastTest {
    private val video = VideoItem("abcdefghijk", "Film", "Channel", thumbnailUrl = null, duration = 240, viewCount = "")
    private val now = 1_800_000_000L
    private val url = "https://rr1.example.googlevideo.com/videoplayback?expire=1800003600&source=youtube&itag=18&mime=video%2Fmp4&c=VISIONOS"
    private val muxed = VideoQuality("360p", url, "mp4", codec = "avc1.42001E, mp4a.40.2",
        width = 640, height = 360, frameRate = 30)
    private fun streams(vararg qualities: VideoQuality) = VideoStreamResult(qualities.toList(), anonymousPlayer = true)

    @Test fun resolvedLadderRetainsAMuxedChoiceBesideThePhonePair() {
        val parsed = parseDirectVideoQualities(JSONObject("""
            {"adaptiveFormats":[
                {"url":"https://example.org/audio","mimeType":"audio/mp4","bitrate":128000},
                {"url":"https://example.org/video","mimeType":"video/mp4","qualityLabel":"360p"}
            ], "formats":[
                {"url":"$url","qualityLabel":"360p","width":640,"height":360,"fps":30,
                 "mimeType":"video/mp4; codecs=\"avc1.42001E, mp4a.40.2\""}
            ]}
        """), includeHdr = false)
        assertTrue(parsed.any { it.audioUrl != null })
        assertEquals(url, directCastCandidate(video, VideoStreamResult(parsed, anonymousPlayer = true), now)?.url)
    }

    @Test fun aWatchIdOrAPotentiallyAccountBoundLadderCannotAuthorizeCasting() {
        assertNull(directCastCandidate(video, VideoStreamResult(listOf(muxed)), now))
        VideoAccess.entries.forEach { assertNull(directCastCandidate(video.copy(access = it), streams(muxed), now)) }
        assertNull(directCastCandidate(video.copy(isLive = true), streams(muxed), now))
        assertFalse(publicMediaUrl(video.videoId, now))
        assertFalse(publicMediaUrl("https://www.youtube.com/watch?v=abcdefghijk", now))
    }

    @Test fun neverSendsAnUnverifiedAudioOrVideoTrack() {
        val unsafe = listOf(
            muxed.copy(audioUrl = "https://example.org/audio"), muxed.copy(isLive = true),
            muxed.copy(isDASH = true, format = "DASH"), muxed.copy(isDASH = true, format = "HLS"),
            muxed.copy(codec = "avc1.42001E"), muxed.copy(codec = null),
            muxed.copy(codec = "vp9, mp4a.40.2"), muxed.copy(codec = "avc1.640033, mp4a.40.2"),
            muxed.copy(frameRate = 60), muxed.copy(format = "webm"),
        )
        unsafe.forEach { assertNull(directCastCandidate(video, streams(it), now)) }
    }

    @Test fun rejectExpiredAndAmbiguousOrSensitiveLinks() {
        assertFalse(publicMediaUrl(url, now + 3500))
        listOf("token", "cookie", "visitorData", "pot", "Authorization", "key", "session",
            "%63ookie", "expire", "itag", "unknown").forEach {
            assertFalse(publicMediaUrl("$url&$it=private", now))
        }
        listOf(url.replace("https:", "http:"), url.replace(".com/", ".com.invalid/"),
            url.replace("rr1", "user:pass@rr1"), url.replace("videoplayback", "other"),
            "$url#fragment", "$url&sig=https%3A%2F%2Fexample.org").forEach {
            assertFalse(publicMediaUrl(it, now))
        }
    }

    private fun probe(code: Int = 206, tailCode: Int = code, mime: String = "video/mp4",
                      body: String = "0000ftypisom0000"): Pair<Boolean, List<String>> {
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(setOf("Range"), request.headers.names())
            assertEquals(url, request.url.toString())
            val range = request.header("Range")!!
            requests += range
            val head = requests.size == 1
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (head) code else tailCode).message("test")
                .header("Content-Type", mime)
                .header("Content-Range", "bytes ${range.substringAfter('=')}/5000000")
                .body((if (head) body else "x").toResponseBody()).build()
        }.build()
        return probeDirectCast(url, now, client) to requests
    }

    @Test fun anonymousProbeChecksTheEndAndNeverRetriesWithCredentials() {
        assertEquals(true to listOf("bytes=0-15", "bytes=4999999-4999999"), probe())
        assertFalse(probe(tailCode = 403).first)
        for (code in listOf(200, 302, 401, 403, 429)) {
            assertEquals(false to listOf("bytes=0-15"), probe(code))
        }
        assertFalse(probe(mime = "text/html").first)
        assertFalse(probe(body = "0000bad!isom0000").first)
    }
}
