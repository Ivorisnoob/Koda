package com.ivor.ivormusic.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptionLanguageSearchTest {
    private val video = listOf("ar", "bn", "nl", "en", "fr", "de", "hi", "it", "es")

    private fun find(query: String) = CaptionLanguages.search(
        video, query, codeOf = { it }, nameOf = { CaptionLanguages.nameOf(it, Locale.ENGLISH) }
    )

    private fun likely(count: Int, inUse: String? = null) = CaptionLanguages.likely(
        video, count, deviceLanguages = listOf("hi-IN"), codeOf = { it }, inUse = { it == inUse }
    )

    @Test
    fun `a language is found by its English name, its own name or its code`() {
        listOf("Spanish", "español", "espanol", "ES ").forEach { assertEquals(it, "es", find(it).first()) }
        assertEquals(video, find(" "))
        assertEquals(emptyList<String>(), find("klingon"))
    }

    @Test
    fun `the short list keeps the one in use, the phone's and English, in the video's order`() {
        assertEquals(listOf("en", "hi"), likely(2))
        assertEquals(listOf("en", "hi", "es"), likely(3, inUse = "es"))
        assertEquals(video, likely(20))
    }
}
