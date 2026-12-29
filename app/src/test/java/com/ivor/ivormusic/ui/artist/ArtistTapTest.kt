package com.ivor.ivormusic.ui.artist

import com.ivor.ivormusic.data.ArtistCredit
import com.ivor.ivormusic.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistTapTest {

    private val calvin = ArtistCredit("Calvin Harris", "UCZ0Aezmtk-S2l8A9Ln-2lKw")
    private val dua = ArtistCredit("Dua Lipa", "UCzVb0SIXp9q9PeKCcFjsBtA")

    @Test
    fun `the joined line of a collaboration asks which artist`() {
        assertEquals(
            ArtistTap.Choose(listOf(calvin, dua)),
            resolveArtistTap("Calvin Harris, Dua Lipa", listOf(calvin, dua)),
        )
    }

    @Test
    fun `one credited name opens that channel`() {
        assertEquals(ArtistTap.Open("Dua Lipa", dua.id), resolveArtistTap("dua lipa ", listOf(calvin, dua)))
    }

    @Test
    fun `a single credit opens its channel even under another spelling`() {
        assertEquals(ArtistTap.Open("Calvin Harris", calvin.id), resolveArtistTap("CALVIN HARRIS", listOf(calvin)))
        assertEquals(ArtistTap.Open("Calvin Harris", calvin.id), resolveArtistTap("Calvin Harris - Topic", listOf(calvin)))
    }

    @Test
    fun `a song without credits opens by name`() {
        assertEquals(ArtistTap.Open("Tyler, The Creator", null), resolveArtistTap("Tyler, The Creator", emptyList()))
    }

    @Test
    fun `menus list each artist of a collaboration`() {
        assertEquals(listOf("Calvin Harris", "Dua Lipa"), artistMenuNames("Calvin Harris, Dua Lipa", listOf(calvin, dua)))
        assertEquals(listOf("Calvin Harris"), artistMenuNames("Calvin Harris", listOf(calvin)))
        assertEquals(emptyList<String>(), artistMenuNames(null, emptyList()))
    }

    private fun song(artist: String, vararg credits: ArtistCredit) =
        Song(id = "id", title = "Song", artist = artist, album = "", duration = 0, artistCredits = credits.toList())

    @Test
    fun `a collaboration is by each artist credited on it and nobody else`() {
        val both = song("Calvin Harris, Dua Lipa", calvin, dua)
        assertTrue(both.isBy(listOf("Another spelling"), dua.id))
        assertTrue(both.isBy(listOf("calvin harris"), null))
        assertFalse(both.isBy(listOf("Dua"), "UCsomebodyelse"))
    }

    @Test
    fun `a song without credits is matched on its artist line`() {
        assertTrue(song("Tyler, The Creator").isBy(listOf("Tyler, The Creator"), "UCtyler"))
        assertTrue(song("Calvin Harris feat. Dua Lipa").isBy(listOf("Dua Lipa"), dua.id))
        assertTrue(song("Red Velvet - Topic").isBy(listOf("Red Velvet"), null))
        assertFalse(song("Red Velvet").isBy(listOf("Velvet"), null))
        assertFalse(song("Unknown Artist").isBy(listOf("Unknown Artist"), null))
    }
}
