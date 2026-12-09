package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Highlights slider is a picture slider like the others, so it has to go
 * everywhere they go: reset with them, saved into a look and put back by it.
 * A field left out of any of those is dropped silently.
 */
class VideoShaderHighlightsTest {

    private val lifted = VideoShaderCustomization(masterEnabled = true, highlights = -0.6f)

    @Test
    fun `highlights start where they leave the picture alone`() {
        val untouched = VideoShaderCustomization(masterEnabled = true)
        assertEquals(VideoShaderCustomization.NEUTRAL_HIGHLIGHTS, untouched.highlights)
        assertTrue(untouched.isPictureNeutral)
        assertFalse(untouched.isEffectActive)
    }

    @Test
    fun `moving highlights alone changes the picture`() {
        assertFalse(lifted.isPictureNeutral)
        assertTrue(lifted.isEffectActive)
    }

    @Test
    fun `reset picture puts highlights back`() {
        val reset = lifted.copy(brightness = 0.2f).withNeutralPicture()
        assertEquals(VideoShaderCustomization.NEUTRAL_HIGHLIGHTS, reset.highlights)
        assertTrue(reset.isPictureNeutral)
    }

    @Test
    fun `a saved look keeps its highlights and puts them back`() {
        val saved = lifted.savingAs("Sky")
        val look = saved.savedLooks.single()
        assertEquals(-0.6f, look.highlights)
        assertEquals(look, saved.matchingLook)

        val moved = saved.copy(highlights = 0.3f)
        assertNull(moved.matchingLook)
        assertEquals(-0.6f, moved.applying(look).highlights)
    }

    @Test
    fun `highlights survive the stored form of saved looks`() {
        val look = lifted.savingAs("Sky").savedLooks.single()
        val decoded = decodeSavedShaderLooks(encodeSavedShaderLooks(listOf(look)))
        assertEquals(listOf(look), decoded)
    }

    @Test
    fun `a look saved before the slider existed leaves highlights alone`() {
        val stored = """[{"id":"a","name":"Old","layers":"vivid@1.0","sharpness":0.0,""" +
            """"contrast":1.1,"brightness":0.0,"saturation":1.2}]"""
        val look = decodeSavedShaderLooks(stored).single()
        assertEquals(VideoShaderCustomization.NEUTRAL_HIGHLIGHTS, look.highlights)
        assertEquals(1.1f, look.contrast)
    }

    @Test
    fun `stored highlights out of range are held to it`() {
        val stored = """[{"id":"a","name":"Odd","layers":"","highlights":4.0}]"""
        val look = decodeSavedShaderLooks(stored).single()
        assertEquals(VideoShaderCustomization.HIGHLIGHTS_RANGE.endInclusive, look.highlights)
    }
}
