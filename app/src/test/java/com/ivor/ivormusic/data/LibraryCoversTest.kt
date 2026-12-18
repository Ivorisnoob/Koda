package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LibraryCoversTest {

    private fun play(id: String, source: SongSource, thumbnail: String? = null) = PlayHistoryEntry(
        songId = id, title = id, artist = "A", album = "B",
        timestamp = 1L, duration = 1L, thumbnailUrl = thumbnail, source = source,
    )

    private val covers = mapOf("1" to "koda-art:/music/one.flac", "2" to "koda-art:/music/two.flac")

    @Test
    fun fillsDeviceSongsWithoutACover() {
        val filled = listOf(play("1", SongSource.LOCAL), play("3", SongSource.LOCAL)).withLibraryCovers(covers)
        assertEquals("koda-art:/music/one.flac", filled[0].thumbnailUrl)
        assertNull(filled[1].thumbnailUrl)
    }

    @Test
    fun keepsCoversHistoryAlreadyHas() {
        val kept = "content://media/external/audio/albumart/7"
        val filled = listOf(play("1", SongSource.LOCAL, kept)).withLibraryCovers(covers)
        assertEquals(kept, filled[0].thumbnailUrl)
    }

    @Test
    fun leavesStreamedSongsAlone() {
        val filled = listOf(play("2", SongSource.YOUTUBE)).withLibraryCovers(covers)
        assertNull(filled[0].thumbnailUrl)
    }

    @Test
    fun noCoversChangesNothing() {
        val plays = listOf(play("1", SongSource.LOCAL))
        assertSame(plays, plays.withLibraryCovers(emptyMap()))
    }

    @Test
    fun fillsTopSongsInStatistics() {
        val stats = GlobalStats(
            topSongs = listOf(
                SongStats("1", "One", "A", null, 3, 0, source = SongSource.LOCAL),
                SongStats("2", "Two", "A", null, 2, 0, source = SongSource.YOUTUBE),
            )
        ).withLibraryCovers(covers)
        assertEquals("koda-art:/music/one.flac", stats.topSongs[0].thumbnailUrl)
        assertNull(stats.topSongs[1].thumbnailUrl)
    }
}
