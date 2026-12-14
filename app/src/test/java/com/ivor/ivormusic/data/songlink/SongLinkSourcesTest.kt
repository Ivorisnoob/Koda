package com.ivor.ivormusic.data.songlink

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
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
        val links = SongLinkParsers.musicBrainzISRC(body, SongQuery("Espresso", listOf("Sabrina Carpenter"), 175_000))
        assertEquals("https://open.spotify.com/track/2qSkIjg1o9h3YT9RAgYN75", links[MusicService.SPOTIFY])
        assertEquals("https://tidal.com/browse/track/353727434", links[MusicService.TIDAL])
        assertTrue(links.containsKey(MusicService.APPLE_MUSIC))
        assertFalse(links.containsKey(MusicService.YOUTUBE_MUSIC))
    }

    @Test fun tidalAndAmazonFallBackToASearchForTheSong() {
        val tidal = "https://tidal.com/browse/track/353727434"
        assertEquals(ServiceLink.Found(tidal), exactOrSearch(tidal, SongLinkQueries.tidalSearch("Espresso", "Sabrina Carpenter")))

        val search = exactOrSearch(null, SongLinkQueries.tidalSearch("Espresso", "Sabrina Carpenter"))
        assertTrue(search.isSearch)
        assertEquals("https://listen.tidal.com/search?q=Espresso%20Sabrina%20Carpenter", search.url)

        // Characters that would end the query or the path are encoded, and non-Latin titles survive.
        val odd = SongLinkQueries.tidalSearch("夜に駆ける & More?", "YOASOBI")
        assertEquals("夜に駆ける & More? YOASOBI", URLDecoder.decode(URI(odd).rawQuery.removePrefix("q="), "UTF-8"))

        val amazon = SongLinkQueries.amazonMusicSearch("Kesariya", "Arijit Singh", Locale("en", "IN"))
        assertEquals("https://music.amazon.in/search/Kesariya%20Arijit%20Singh", amazon)
        assertEquals("music.amazon.co.uk", SongLinkQueries.amazonMusicHost(Locale.UK))
        assertEquals("music.amazon.com", SongLinkQueries.amazonMusicHost(Locale.US))
        assertEquals("music.amazon.com", SongLinkQueries.amazonMusicHost(Locale("en")))
        // A slash in a name stays inside the one path segment.
        assertEquals(
            "https://music.amazon.com/search/Back%20In%20Black%20AC%2FDC",
            SongLinkQueries.amazonMusicSearch("Back In Black", "AC/DC", Locale.US),
        )
    }

    @Test fun brokenAnswersReadAsNothingFound() {
        for (body in listOf("", "null", "<html>Too many requests</html>", "{\"data\":\"oops\"}", "[1,2,3]", "{")) {
            assertTrue(SongLinkParsers.deezer(body).isEmpty())
            assertTrue(SongLinkParsers.itunes(body).isEmpty())
            assertTrue(SongLinkParsers.musicBrainzISRC(body, asItWas).isEmpty())
        }
    }

    private val asItWas = SongQuery("As It Was", listOf("Harry Styles"), 167_000)
    private val recordingId = "53969964-673a-4407-9396-3087be9245f6"
    private val spotify = "https://open.spotify.com/track/4Dvkj6JhhA12EX05fT7y2e"

    @Test fun emptyDeezerCanStillGetADirectSpotifyTrack() = runBlocking {
        val emptyDeezer = SongLinkParsers.deezer("""{"data":[],"total":66}""")
        val requests = mutableListOf<String>()
        val lookup = MusicBrainzLookup { url ->
            requests += url
            when (URI(url).path) {
                "/ws/2/recording" -> """{"recordings":[
                    {"id":"11111111-1111-1111-1111-111111111111","title":"As It Was","disambiguation":"live at Wembley",
                     "artist-credit":[{"name":"Harry Styles"}],"length":167000},
                    {"id":"22222222-2222-2222-2222-222222222222","title":"As It Was",
                     "artist-credit":[{"name":"Another Artist"}],"length":167000},
                    {"id":"33333333-3333-3333-3333-333333333333","title":"As It Was",
                     "artist-credit":[{"name":"Harry Styles"}],"length":200000},
                    {"id":"$recordingId","title":"As It Was","artist-credit":[{"name":"Harry Styles"}],"length":167000}
                ]}"""
                "/ws/2/recording/$recordingId" ->
                    """{"id":"$recordingId","relations":[{"url":{"resource":"$spotify"}}]}"""
                else -> null
            }
        }
        val isrc = emptyDeezer.firstOrNull()?.isrc
        val links = lookup.links(asItWas, isrc)
        assertEquals(2, requests.size)
        assertEquals("""query=recording:"As It Was" AND artist:"Harry Styles"&limit=10&fmt=json""",
            URLDecoder.decode(URI(requests.first()).rawQuery, "UTF-8"))
        assertEquals(SongLinkQueries.musicBrainzRecording(recordingId), requests.last())
        assertEquals(ServiceLink.Found(spotify), spotifyServiceLink(links[MusicService.SPOTIFY], isrc, "As It Was", "Harry Styles", null))
    }

    @Test fun isrcLinksStayOnTheirRecordingAndBothSearchesAreLabelled() = runBlocking {
        val response = """{"recordings":[
            {"title":"As It Was (Live)","relations":[{"url":{"resource":"https://open.spotify.com/track/liveFixture"}}]},
            {"title":"As It Was","relations":[]}
        ]}"""
        val lookup = MusicBrainzLookup { url -> if ("/isrc/" in url) response else """{"recordings":[]}""" }
        val links = lookup.links(asItWas, "USSM12200612")
        assertTrue(links.isEmpty())
        val byCode = spotifyServiceLink(links[MusicService.SPOTIFY], "USSM12200612", "As It Was", "Harry Styles", null)
        val byTitle = spotifyServiceLink(null, null, "As It Was", "Harry Styles", null)
        assertTrue(byCode.isSearch)
        assertTrue(byTitle.isSearch)
        assertEquals("https://open.spotify.com/search/isrc%3AUSSM12200612", byCode.url)
        assertTrue(byTitle.url.startsWith("https://open.spotify.com/search/"))
    }

    @Test fun exactIsrcMatchSkipsTextSearch() = runBlocking {
        val requests = mutableListOf<String>()
        val response = """{"recordings":[{"title":"As It Was","relations":[{"url":{"resource":"$spotify"}}]}]}"""
        val links = MusicBrainzLookup { url -> requests += url; response }.links(asItWas, "USSM12200612")
        assertEquals(listOf("https://musicbrainz.org/ws/2/isrc/USSM12200612?inc=url-rels&fmt=json"), requests)
        assertEquals(spotify, links[MusicService.SPOTIFY])
    }

    @Test fun lookupIdsAreValidated() {
        assertEquals("https://api.deezer.com/track/1756569597", SongLinkQueries.deezerTrack("https://www.deezer.com/track/1756569597"))
        assertEquals("USSM12200612", SongLinkParsers.deezerISRC("""{"isrc":"USSM12200612"}"""))
        assertNull(SongLinkQueries.musicBrainzRecording("../recording"))
        assertTrue(SongLinkParsers.musicBrainzRecording(
            """{"id":"11111111-1111-1111-1111-111111111111","relations":[{"url":{"resource":"$spotify"}}]}""",
            SongLinkQueries.musicBrainzRecording(recordingId)!!,
        ).isEmpty())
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
