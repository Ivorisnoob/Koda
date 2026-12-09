package com.ivor.ivormusic.data.songlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SongLinkSourcesTest {

    @Test fun deezerAnswerIsRead() {
        val body = """
            {"data":[
              {"title":"Espresso","isrc":"usum72403305","duration":175,"link":"http://www.deezer.com/track/2801558052",
               "artist":{"name":"Sabrina Carpenter"},"album":{"title":"Espresso"}},
              {"title":"Elsewhere","duration":100,"link":"https://evil.example.com/track/1","artist":{"name":"X"}},
              {"title":"","link":"https://www.deezer.com/track/2"}
            ],"total":3}
        """.trimIndent()
        val found = SongLinkParsers.deezer(body)
        assertEquals(1, found.size)
        val song = found.single()
        assertEquals("https://www.deezer.com/track/2801558052", song.url)
        assertEquals(175_000L, song.durationMs)
        assertEquals("USUM72403305", song.isrc)
        assertEquals("Espresso", song.album)
    }

    @Test fun itunesAnswerKeepsSongsAndDropsTracking() {
        val body = """
            {"resultCount":2,"results":[
              {"wrapperType":"track","kind":"music-video","trackName":"Espresso","artistName":"Sabrina Carpenter",
               "trackViewUrl":"https://music.apple.com/us/music-video/espresso/1"},
              {"wrapperType":"track","kind":"song","trackName":"Espresso","artistName":"Sabrina Carpenter",
               "collectionName":"Espresso - Single","trackTimeMillis":175459,
               "trackViewUrl":"https://music.apple.com/us/album/espresso/1739079974?i=1739079976&uo=4"}
            ]}
        """.trimIndent()
        val song = SongLinkParsers.itunes(body).single()
        assertEquals("https://music.apple.com/us/album/espresso/1739079974?i=1739079976", song.url)
        assertEquals(175_459L, song.durationMs)
    }

    @Test fun musicBrainzLinksAreCheckedBeforeUse() {
        val body = """
            {"isrc":"USUM72403305","recordings":[{"title":"Espresso","relations":[
              {"url":{"resource":"https://tidal.com/browse/track/353727434"}},
              {"url":{"resource":"https://open.spotify.com/album/abc"}},
              {"url":{"resource":"http://open.spotify.com/track/insecure"}},
              {"url":{"resource":"https://open.spotify.com/track/2qSkIjg1o9h3YT9RAgYN75"}},
              {"url":{"resource":"https://music.apple.com/us/album/espresso/1739079974?i=1739079976"}},
              {"url":{"resource":"https://music.youtube.com/watch?v=x"}}
            ]}]}
        """.trimIndent()
        val links = SongLinkParsers.musicBrainz(body)
        assertEquals(listOf("Espresso"), links.titles)
        assertEquals("https://open.spotify.com/track/2qSkIjg1o9h3YT9RAgYN75", links.links[MusicService.SPOTIFY])
        assertEquals("https://tidal.com/browse/track/353727434", links.links[MusicService.TIDAL])
        assertTrue(links.links.containsKey(MusicService.APPLE_MUSIC))
        assertFalse(links.links.containsKey(MusicService.YOUTUBE_MUSIC))
    }

    @Test fun brokenAnswersReadAsNothingFound() {
        for (body in listOf("", "null", "<html>Too many requests</html>", "{\"data\":\"oops\"}", "[1,2,3]", "{")) {
            assertTrue(SongLinkParsers.deezer(body).isEmpty())
            assertTrue(SongLinkParsers.itunes(body).isEmpty())
            assertTrue(SongLinkParsers.musicBrainz(body).links.isEmpty())
        }
    }

    @Test fun searchTitlesAreCleanedAndBounded() {
        assertEquals("Espresso", SongLinkQueries.searchTitle("Espresso (Official Video)", listOf("Sabrina Carpenter")))
        assertEquals("Say My Name", SongLinkQueries.searchTitle("Say \"My\" Name", emptyList()))
        val long = ("word ".repeat(60)).trim()
        val cut = SongLinkQueries.searchTitle(long, emptyList())
        assertTrue(cut.length <= SongLinkQueries.MAX_QUERY)
        assertFalse(cut.endsWith(" "))
        val cjk = "夜".repeat(200)
        assertEquals(SongLinkQueries.MAX_QUERY, SongLinkQueries.truncate(cjk).length)
        // A cut never splits an emoji in half.
        val emoji = "a".repeat(79) + "🎵🎵"
        assertFalse(Character.isHighSurrogate(SongLinkQueries.truncate(emoji).last()))
    }

    @Test fun queriesAndLinksAreSafe() {
        assertEquals("artist:\"Guns N Roses\" track:\"Sweet Child O Mine\"",
            SongLinkQueries.deezerStrictQuery("Sweet Child \"O\" Mine", "Guns N\" Roses"))
        assertEquals("track:\"Song\"", SongLinkQueries.deezerStrictQuery("Song", null))
        assertEquals("https://open.spotify.com/search/isrc%3AUSUM72403305", SongLinkQueries.spotifyIsrcSearch("usum72403305"))
        assertNull(SongLinkQueries.spotifyIsrcSearch("not an isrc"))
        assertNull(SongLinkQueries.spotifyIsrcSearch("USUM7240330/../x"))
        assertEquals("https://open.spotify.com/search/%E5%A4%9C%E3%81%AB%E9%A7%86%E3%81%91%E3%82%8B%20YOASOBI",
            SongLinkQueries.spotifySearch("夜に駆ける", "YOASOBI"))
        assertEquals("live", SongLinkQueries.versionWords("Song (Live at Wembley)"))
        assertEquals("IN", SongLinkQueries.itunesCountry(Locale.forLanguageTag("en-IN")))
        assertEquals("US", SongLinkQueries.itunesCountry(Locale.forLanguageTag("en")))
    }
}
