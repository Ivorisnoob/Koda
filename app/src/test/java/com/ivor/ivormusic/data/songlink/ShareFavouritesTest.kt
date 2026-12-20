package com.ivor.ivormusic.data.songlink

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareFavouritesTest {

    @Test
    fun `no history keeps the default order`() {
        assertEquals(ShareFavourites.DEFAULT_ORDER, ShareFavourites.order(emptyMap()))
    }

    @Test
    fun `the most shared services come first and ties keep the default order`() {
        val order = ShareFavourites.order(
            mapOf(MusicService.TIDAL to 5, MusicService.DEEZER to 2, MusicService.APPLE_MUSIC to 2)
        )
        assertEquals(
            listOf(
                MusicService.TIDAL,
                MusicService.APPLE_MUSIC,
                MusicService.DEEZER,
                MusicService.YOUTUBE_MUSIC,
                MusicService.SPOTIFY,
                MusicService.YOUTUBE,
                MusicService.JIOSAAVN,
                MusicService.AMAZON_MUSIC,
            ),
            order,
        )
    }

    @Test
    fun `every service is listed once`() {
        assertEquals(MusicService.entries.toSet(), ShareFavourites.order(emptyMap()).toSet())
        assertEquals(MusicService.entries.size, ShareFavourites.order(emptyMap()).size)
    }
}
