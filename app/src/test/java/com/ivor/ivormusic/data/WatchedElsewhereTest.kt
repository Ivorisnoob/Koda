package com.ivor.ivormusic.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WatchedElsewhereTest {
    private val today = LocalDate.of(2026, 12, 29)

    private fun video(id: String, daysAgo: Long = 0, progress: Float? = null) = VideoItem(
        videoId = id, title = id, channelName = "A", thumbnailUrl = null, duration = 1200, viewCount = "",
        watchedProgress = progress,
        watchedAtMs = today.minusDays(daysAgo).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
    )

    private fun pick(page: VideoFeedPage, koda: List<VideoItem> = emptyList(), dismissed: String? = null) =
        watchedElsewhere(page, koda, dismissed, today, ZoneOffset.UTC)?.video?.videoId

    @Test
    fun `only the last thing watched, left part way, today or yesterday`() {
        assertEquals("a", pick(VideoFeedPage(listOf(video("a", 1)), startSeconds = mapOf("a" to 600L))))
        // Something else was watched to the end since.
        assertNull(pick(VideoFeedPage(listOf(video("b"), video("a")), startSeconds = mapOf("a" to 600L))))
        assertNull(pick(VideoFeedPage(listOf(video("a", 2)), startSeconds = mapOf("a" to 600L))))
        assertNull(pick(VideoFeedPage(listOf(video("a")), startSeconds = mapOf("a" to 1190L))))
        assertNull(pick(VideoFeedPage(listOf(video("a")), startSeconds = mapOf("a" to 600L)), dismissed = "a"))
    }

    @Test
    fun `what Koda played is not elsewhere, unless it went on elsewhere`() {
        val page = VideoFeedPage(listOf(video("a")), startSeconds = mapOf("a" to 600L))
        assertNull(pick(page, koda = listOf(video("a", progress = 0.5f))))
        assertNull(pick(page, koda = listOf(video("a"))))
        assertEquals("a", pick(page, koda = listOf(video("a", progress = 0.2f))))
    }

    @Test
    fun `the place comes from the row's own tap, and a finished row has none`() {
        val root = JSONObject("""{"contents":[
            {"lockupViewModel":{"contentId":"half","rendererContext":{"commandContext":{"onTap":{"innertubeCommand":
              {"watchEndpoint":{"videoId":"half","startTimeSeconds":540}}}}}}},
            {"lockupViewModel":{"contentId":"done","rendererContext":{"commandContext":{"onTap":{"innertubeCommand":
              {"watchEndpoint":{"videoId":"done"}}}}}}}
        ]}""")
        assertEquals(mapOf("half" to 540L), parseHistoryStartSeconds(root))
    }
}
