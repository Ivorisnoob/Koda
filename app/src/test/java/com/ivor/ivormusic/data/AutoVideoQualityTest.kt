package com.ivor.ivormusic.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoVideoQualityTest {
    private fun video(label: String, codecs: String, bitrate: Int, height: Int, hdr: Boolean = false) =
        JSONObject()
            .put("qualityLabel", if (hdr) "$label HDR" else label)
            .put("mimeType", "video/mp4; codecs=\"$codecs\"")
            .put("bitrate", bitrate)
            .put("url", "https://video.example/$label-$codecs?itag=1")
            .put("width", height * 16 / 9)
            .put("height", height)
            .put("fps", 30)
            .put("contentLength", "5000")
            .put("approxDurationMs", "60000")
            .put("initRange", JSONObject().put("start", "0").put("end", "739"))
            .put("indexRange", JSONObject().put("start", "740").put("end", "4000"))

    private val audio = JSONObject()
        .put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
        .put("bitrate", 129_000)
        .put("contentLength", "900")
        .put("url", "https://audio.example/140")

    private fun auto(vararg formats: JSONObject, includeHdr: Boolean = true): List<VideoQuality> {
        val data = JSONObject().put(
            "adaptiveFormats",
            JSONArray().put(audio).also { array -> formats.forEach(array::put) },
        )
        return autoVideoQualities(data, parseDirectVideoQualities(data, includeHdr), includeHdr)
    }

    @Test
    fun `every rendition keeps its ranges and the original sound`() {
        val entry = auto(
            video("720p", "avc1.4d401f", 2_000_000, 720),
            video("1080p", "avc1.640028", 4_000_000, 1080),
        ).single()
        assertEquals("Auto", entry.displayLabel)
        assertEquals("https://audio.example/140", entry.audioUrl)
        assertEquals(listOf("1080p", "720p"), entry.renditions.map { it.label })
        assertEquals(0L..739L, entry.renditions.first().header)
        assertEquals(740L..4000L, entry.renditions.first().index)
    }

    @Test
    fun `AV1 is used only when nothing else can adapt`() {
        val av1 = arrayOf(video("720p", "av01.0.05M.08", 1, 720), video("1080p", "av01.0.08M.08", 2, 1080))
        val avc = arrayOf(video("720p", "avc1.4d401f", 3, 720), video("1080p", "avc1.640028", 4, 1080))
        assertEquals(setOf("avc1"), auto(*av1, *avc).single().renditions.map { it.codecFamily }.toSet())
        assertEquals(setOf("av01"), auto(*av1).single().renditions.map { it.codecFamily }.toSet())
    }

    @Test
    fun `HDR gets an entry of its own and only when asked for`() {
        val formats = arrayOf(
            video("720p", "avc1.4d401f", 1, 720), video("1080p", "avc1.640028", 2, 1080),
            video("720p", "vp09.02.31.10", 3, 720, hdr = true), video("1080p", "vp09.02.41.10", 4, 1080, hdr = true),
        )
        assertEquals(listOf(true, false), auto(*formats).map { it.isHdr })
        assertEquals(listOf(false), auto(*formats, includeHdr = false).map { it.isHdr })
    }

    @Test
    fun `nothing to move between means no Auto`() {
        assertTrue(auto(video("720p", "avc1.4d401f", 1, 720)).isEmpty())
        val unindexed = video("1080p", "avc1.640028", 2, 1080).also { it.remove("indexRange") }
        assertTrue(auto(video("720p", "avc1.4d401f", 1, 720), unindexed).isEmpty())
    }
}
