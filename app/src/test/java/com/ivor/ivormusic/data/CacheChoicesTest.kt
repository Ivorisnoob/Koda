package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheChoicesTest {

    private val high = "https://r1.googlevideo.com/videoplayback?expire=1&itag=140&clen=4000&dur=251.3&lmt=77&sig=a"

    @Test
    fun `a re-signed address is the same recording and another quality is not`() {
        val resigned = "https://r9.googlevideo.com/videoplayback?expire=9&sig=b&lmt=77&dur=251.3&clen=4000&itag=140"
        val low = high.replace("itag=140", "itag=139").replace("clen=4000", "clen=1500")

        assertEquals(songStreamIdentity(high), songStreamIdentity(resigned))
        assertNotEquals(songStreamIdentity(high), songStreamIdentity(low))
    }

    @Test
    fun `an address that names no recording has no identity`() {
        assertNull(songStreamIdentity("https://cached.ivormusic/abc"))
        assertEquals(0L, songStreamLength("https://cached.ivormusic/abc"))
        assertEquals(0L, songStreamSeconds("https://cached.ivormusic/abc"))
    }

    @Test
    fun `length and size are read from the address`() {
        assertEquals(4000L, songStreamLength(high))
        assertEquals(251L, songStreamSeconds(high))
    }

    @Test
    fun `every song stays unless something was asked for`() {
        assertTrue(CacheChoices().keeps("a", 90_000, emptySet()))
        assertFalse(CacheChoices(saveSongs = false).keeps("a", 100, setOf("a")))
    }

    @Test
    fun `liked only keeps liked songs`() {
        val choices = CacheChoices(likedOnly = true)
        assertTrue(choices.keeps("a", 100, setOf("a")))
        assertFalse(choices.keeps("b", 100, setOf("a")))
    }

    @Test
    fun `a song over the longest length goes and an unknown length stays`() {
        val choices = CacheChoices(longestMinutes = 10)
        assertTrue(choices.keeps("a", 600, emptySet()))
        assertFalse(choices.keeps("a", 601, emptySet()))
        assertTrue(choices.keeps("a", 0, emptySet()))
    }

    @Test
    fun `passing songs go first, then the longest unused, liked last`() {
        val liked = StoredFile("liked", lastUsed = 1, rank = 2, inUse = false)
        val old = StoredFile("old", lastUsed = 2, rank = 1, inUse = false)
        val recent = StoredFile("recent", lastUsed = 9, rank = 1, inUse = false)
        val passing = StoredFile("passing", lastUsed = 10, rank = 0, inUse = false)

        assertEquals(passing, fileToEvict(listOf(liked, old, recent, passing)))
        assertEquals(old, fileToEvict(listOf(liked, recent, old)))
        assertEquals(liked, fileToEvict(listOf(liked)))
    }

    @Test
    fun `a file in use is never picked`() {
        val playing = StoredFile("playing", lastUsed = 1, rank = 0, inUse = true)
        val other = StoredFile("other", lastUsed = 5, rank = 2, inUse = false)
        assertEquals(other, fileToEvict(listOf(playing, other)))
        assertNull(fileToEvict(listOf(playing)))
    }
}
