package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountLikesTest {
    private val now = 1_000_000_000L
    private val listed = AccountLikes(listed = setOf("a", "b"))

    @Test
    fun `an unlike made offline outlives every list until it is sent`() {
        val unliked = listed.changed("a", liked = false)
        val later = unliked.listed(setOf("a", "b"), complete = true, now = now + AccountLikes.SETTLE_MS * 5)
        assertEquals(setOf("b"), later.ids)
        assertEquals(mapOf("a" to false), later.waiting)
    }

    @Test
    fun `a sent unlike does not come back in a list that is behind`() {
        val sent = listed.changed("a", liked = false).accepted("a", liked = false, now = now)
        assertTrue(sent.waiting.isEmpty())
        val behind = sent.listed(setOf("a", "b"), complete = true, now = now + 5_000)
        assertEquals(setOf("b"), behind.ids)
        // Liked again somewhere else, long after: YouTube is right.
        val muchLater = behind.listed(setOf("a", "b"), complete = true, now = now + AccountLikes.SETTLE_MS + 1)
        assertEquals(setOf("a", "b"), muchLater.ids)
    }

    @Test
    fun `a change is dropped once the list agrees`() {
        val sent = listed.changed("c", liked = true).accepted("c", liked = true, now = now)
        val agreed = sent.listed(setOf("a", "b", "c"), complete = true, now = now + 5_000)
        assertTrue(agreed.changes.isEmpty())
        assertEquals(setOf("a", "b", "c"), agreed.ids)
    }

    @Test
    fun `an answer to an earlier tap does not settle a later one`() {
        val tappedTwice = listed.changed("c", liked = true).changed("c", liked = false)
        val answered = tappedTwice.accepted("c", liked = true, now = now)
        assertEquals(mapOf("c" to false), answered.waiting)
        assertFalse("c" in answered.ids)
    }

    @Test
    fun `a list cut short never empties a heart`() {
        assertEquals(setOf("a", "b", "c"), listed.listed(setOf("c"), complete = false, now = now).ids)
        assertEquals(setOf("c"), listed.listed(setOf("c"), complete = true, now = now).ids)
    }

    @Test
    fun `an unlike YouTube keeps refusing is let go`() {
        var likes = listed.changed("a", liked = false)
        repeat(AccountLikes.MAX_REFUSALS - 1) { likes = likes.refused("a", liked = false) }
        assertEquals(setOf("b"), likes.ids)
        likes = likes.refused("a", liked = false)
        assertEquals(setOf("a", "b"), likes.ids)
    }

    @Test
    fun `downloads are YouTube's songs and device files are not`() {
        fun song(id: String, source: SongSource) =
            Song(id = id, title = "", artist = "", album = "", duration = 0L, source = source)
        assertTrue(AccountLikes.knows(song("dQw4w9WgXcQ", SongSource.YOUTUBE)))
        assertTrue(AccountLikes.knows(song("dQw4w9WgXcQ", SongSource.LOCAL)))
        assertFalse(AccountLikes.knows(song("1000004211", SongSource.LOCAL)))
        assertFalse(AccountLikes.knows(song("10000042113", SongSource.LOCAL)))
    }
}
