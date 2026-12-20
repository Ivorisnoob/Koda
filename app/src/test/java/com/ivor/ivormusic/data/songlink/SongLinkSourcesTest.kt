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

    @Test fun jioSaavnAnswerIsUnescapedAndChecked() {
        // Shaped like JioSaavn's search.getResults answer, HTML escapes included.
        val body = """
            {"results":[
              {"song":"Kesariya (From &quot;Brahmastra&quot;)","primary_artists":"Pritam, Arijit Singh","singers":"",
               "album":"Arijit Singh - India Tour Hits","duration":"268",
               "perma_url":"https://www.jiosaavn.com/song/kesariya-from-brahmastra/Lw0echxhRXU"},
              {"song":"Cruel Summer","primary_artists":"","singers":"Calming &amp; Relaxing Beats","album":"Cruel Summer",
               "duration":150,"perma_url":"https://www.jiosaavn.com/song/cruel-summer/Oj0CdzlycGY"},
              {"song":"Elsewhere","primary_artists":"X","duration":"100","perma_url":"https://evil.example.com/song/x/1"},
              {"song":"An album","primary_artists":"X","duration":"100","perma_url":"https://www.jiosaavn.com/album/x/1"},
              {"song":"","primary_artists":"X","perma_url":"https://www.jiosaavn.com/song/y/2"}
            ]}
        """.trimIndent()
        val found = SongLinkParsers.jioSaavn(body)
        assertEquals(2, found.size)
        assertEquals("Kesariya (From \"Brahmastra\")", found[0].title)
        assertEquals("Pritam, Arijit Singh", found[0].artist)
        assertEquals(268_000L, found[0].durationMs)
        assertEquals("https://www.jiosaavn.com/song/kesariya-from-brahmastra/Lw0echxhRXU", found[0].url)
        assertEquals("Calming & Relaxing Beats", found[1].artist)
        assertEquals(150_000L, found[1].durationMs)
        assertTrue(SongLinkParsers.jioSaavn("not json").isEmpty())
    }

    @Test fun jioSaavnMatchSkipsOtherVersions() {
        // Shaped like JioSaavn's answer for "Kesariya", trimmed to the fields read.
        val body = """
            {"results":[
              {"song":"Kesariya (Dance Mix)","primary_artists":"Pritam, Shashwat Singh, Antara Mitra, Arijit Singh","duration":"197",
               "perma_url":"https://www.jiosaavn.com/song/kesariya-dance-mix/AEUiZzp1Rko"},
              {"song":"Kesariya Audio Teaser (From &quot;Brahmastra&quot;)","primary_artists":"Pritam, Arijit Singh, Amitabh Bhattacharya",
               "duration":"44","perma_url":"https://www.jiosaavn.com/song/kesariya-audio-teaser-from-brahmastra/BioIUgJyZwU"},
              {"song":"Kesariya (Remix) (From &quot;Brahmastra&quot;)","primary_artists":"Pritam, Arijit Singh, Dj Chetas","duration":"228",
               "perma_url":"https://www.jiosaavn.com/song/kesariya-remix-from-brahmastra/BF85eTxAcQY"},
              {"song":"Kesariya","primary_artists":"Pritam, Arijit Singh, Amitabh Bhattacharya","album":"Brahmastra","duration":"268",
               "perma_url":"https://www.jiosaavn.com/song/kesariya/AgIAQyBeWlI"}
            ]}
        """.trimIndent()
        val match = SongMatcher.best(
            SongQuery("Kesariya (From \"Brahmastra\")", listOf("Pritam", "Arijit Singh"), 268_000),
            SongLinkParsers.jioSaavn(body),
        )
        assertEquals("https://www.jiosaavn.com/song/kesariya/AgIAQyBeWlI", match?.url)
    }

    @Test fun onlyLastingAnswersAreRemembered() {
        assertTrue(isAnswer(200))
        assertTrue(isAnswer(404))
        assertTrue(isAnswer(400))
        assertFalse(isAnswer(429))
        assertFalse(isAnswer(503))
        assertFalse(isAnswer(301))
    }

    @Test fun jioSaavnIsSearchedOnlyInSouthAsia() {
        assertTrue(SongLinkQueries.usesJioSaavn("IN"))
        assertTrue(SongLinkQueries.usesJioSaavn("np"))
        assertFalse(SongLinkQueries.usesJioSaavn("US"))
        assertFalse(SongLinkQueries.usesJioSaavn(""))
        val url = SongLinkQueries.jioSaavnSearch("Kesariya", "Arijit Singh", "")
        assertTrue(url.startsWith("https://www.jiosaavn.com/api.php?__call=search.getResults&"))
        assertTrue(url.endsWith("&q=Kesariya%20Arijit%20Singh"))
    }

    @Test fun appleCatalogGivesTheRecordingCode() {
        val apple = "https://music.apple.com/in/album/i-think-they-call-this-love-cover/1782052415?i=1782052417"
        assertEquals("1782052417", SongLinkQueries.appleTrackId(apple))
        assertNull(SongLinkQueries.appleTrackId("https://music.apple.com/in/album/x/1782052415"))
        assertNull(SongLinkQueries.appleTrackId("https://music.apple.com/in/album/x/1?i=../evil"))
        assertEquals(
            "https://amp-api-edge.music.apple.com/v1/catalog/in/songs/1782052417",
            SongLinkQueries.appleCatalogSong("IN", "1782052417"),
        )
        assertNull(SongLinkQueries.appleCatalogSong("../x", "1782052417"))
        assertNull(SongLinkQueries.appleCatalogSong("in", "abc"))

        val body = """
            {"data":[{"id":"1782052417","type":"songs","attributes":{"name":"I Think They Call This Love (Cover)",
              "isrc":"gbkqu2400123","durationInMillis":196000}}]}
        """.trimIndent()
        assertEquals("GBKQU2400123", SongLinkParsers.appleCatalogISRC(body, "1782052417"))
        assertNull(SongLinkParsers.appleCatalogISRC(body, "1"))
        assertNull(SongLinkParsers.appleCatalogISRC("""{"data":[{"id":"1","attributes":{"isrc":"nonsense"}}]}""", "1"))
        assertNull(SongLinkParsers.appleCatalogISRC("""{"errors":[{"status":"401"}]}""", "1"))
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
