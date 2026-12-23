package com.ivor.ivormusic.data.youtube

import com.ivor.ivormusic.data.CaptionTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptionTranslatorTest {

    /** What youtubei.js 18.3 builds for the same text and language. */
    @Test
    fun `the action matches YouTube's own encoding`() {
        assertEquals(
            "CBYaASAqASAQAroBASD6ASYaHQobChlIZWxsbyB0aGVyZS4KSG93IGFyZSB5b3U%2FEgEgIgJoaQ%3D%3D",
            commentTranslationAction("Hello there.\nHow are you?", "hi")
        )
    }

    @Test
    fun `the translated text is read from the comment it comes back as`() {
        val answer = """{"frameworkUpdates":{"entityBatchUpdate":{"mutations":[{"payload":{
            "commentEntityPayload":{"translatedContent":{"content":"नमस्ते।\nआप कैसे हैं?"}}}}]}}}"""
        assertEquals("नमस्ते।\nआप कैसे हैं?", parseTranslatedText(answer))
        assertNull(parseTranslatedText("""{"actionResult":{"status":"STATUS_FAILED"}}"""))
        assertNull(parseTranslatedText("<html>Sorry...</html>"))
    }

    @Test
    fun `symbols go, letters with marks and line breaks stay`() {
        assertEquals("नमस्ते!  yes\nno", withoutSymbols("नमस्ते! 🎉 yes\nno"))
    }

    @Test
    fun `a caption URL is asked for as SubRip once, without an old translation`() {
        val track = CaptionTrack("en", "English", "https://www.youtube.com/api/timedtext?v=a&fmt=srv3&tlang=fr&lang=en")
        assertEquals("https://www.youtube.com/api/timedtext?v=a&lang=en&fmt=srt", track.srtUrl)
    }
}
