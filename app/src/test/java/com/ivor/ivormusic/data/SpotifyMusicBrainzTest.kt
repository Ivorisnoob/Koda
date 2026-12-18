package com.ivor.ivormusic.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Real MusicBrainz lookups and Spotify embed pages, the same ones iKoda's tests read. */
class SpotifyMusicBrainzTest {

    private val links: JSONObject = JSONObject(
        checkNotNull(javaClass.getResource("/spotify/spotify-links.json")).readText()
    )

    private fun brainz(name: String) = links.getJSONObject("musicbrainz").getJSONObject(name)

    /** The embed page's state around one saved entity. */
    private fun embed(name: String) =
        JSONObject().put("data", JSONObject().put("entity", links.getJSONObject("embed").getJSONObject(name)))

    @Test
    fun `a song link finds the YouTube Music song MusicBrainz files under it`() {
        assertEquals(
            "https://musicbrainz.org/ws/2/url?resource=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F1BxfuPKGuaTgP7aM0Bbdwr&inc=recording-rels&fmt=json",
            SpotifyMusicBrainz.lookupUrl(SpotifyRef("track", "1BxfuPKGuaTgP7aM0Bbdwr"))
        )
        assertEquals(listOf("f7f6fb88-e5b8-49aa-ad11-75f5416bad56"), SpotifyMusicBrainz.recordings(brainz("url-cruel-summer")))
        assertEquals(
            "https://musicbrainz.org/ws/2/recording/f7f6fb88-e5b8-49aa-ad11-75f5416bad56?inc=url-rels&fmt=json",
            SpotifyMusicBrainz.recordingUrl("f7f6fb88-e5b8-49aa-ad11-75f5416bad56")
        )

        assertEquals(listOf("D_3nlLlPMxA"), SpotifyMusicBrainz.youTube(brainz("recording-cruel-summer")).first)
        assertEquals(listOf("FWOXAPI5kZg", "FXovf5dsRTw"), SpotifyMusicBrainz.youTube(brainz("recording-despacito")).first)
        // Only the music video is listed for Kesariya, apart from the songs.
        val kesariya = SpotifyMusicBrainz.youTube(brainz("recording-kesariya"))
        assertTrue(kesariya.first.isEmpty())
        assertEquals(listOf("BddP6PYo2gs"), kesariya.second)
        val yoru = SpotifyMusicBrainz.youTube(brainz("recording-yoru"))
        assertTrue(yoru.first.isEmpty() && yoru.second.isEmpty())
        // A link MusicBrainz doesn't know.
        assertTrue(SpotifyMusicBrainz.recordings(brainz("url-never-gonna")).isEmpty())
    }

    @Test
    fun `an album link finds its YouTube Music audio playlist`() {
        assertTrue(
            SpotifyMusicBrainz.lookupUrl(SpotifyRef("album", "5C0YLr4OoRGFDaqdMQmkeH")).endsWith("&inc=release-rels&fmt=json")
        )
        assertEquals(listOf("de5997fc-0d90-4c45-a3ed-dab7d142ef23"), SpotifyMusicBrainz.releases(brainz("url-album-vida")))
        assertEquals("OLAK5uy_maaVAsTyTB6c-EPSUeUskM-PwCMt5EqKA", SpotifyMusicBrainz.audioPlaylist(brainz("release-vida")))
        assertNull(SpotifyMusicBrainz.audioPlaylist(brainz("release-lover")))
    }

    @Test
    fun `a song's embed page gives its title, artists and length`() {
        val track = SpotifyEmbedParser.track(embed("track-cruel-summer"))!!
        assertEquals("Cruel Summer", track.title)
        assertEquals("Taylor Swift", track.artists)
        assertEquals(178_426L, track.durationMs)
        assertEquals("1BxfuPKGuaTgP7aM0Bbdwr", track.id)
        assertNull(SpotifyEmbedParser.track(embed("album-lover")))
    }

    @Test
    fun `an album's and a playlist's embed pages give songs with their ids`() {
        val lover = SpotifyEmbedParser.collection(embed("album-lover"))!!
        assertEquals(18, lover.tracks.size)
        assertTrue(lover.tracks.all { it.id != null && it.artistNames.isNotEmpty() })
        val hits = SpotifyEmbedParser.collection(embed("playlist-top-hits"))!!
        assertTrue(hits.isPlaylist)
        assertTrue(hits.tracks.isNotEmpty())
    }

    @Test
    fun `a name with its own comma stays whole`() {
        assertEquals(
            listOf("Tyler, The Creator", "Kali Uchis"),
            SpotifyEmbedParser.artistsInSubtitle("Tyler, The Creator,\u00A0Kali Uchis")
        )
    }

    @Test
    fun `a lead artist whose name has a comma still matches`() {
        val track = SpotifyTrack(
            title = "See You Again",
            artists = "Tyler, The Creator, Kali Uchis",
            durationMs = 180_000L,
            artistNames = listOf("Tyler, The Creator", "Kali Uchis")
        )
        assertEquals("Tyler, The Creator", SpotifyMatcher.leadArtist(track))
        val song = Song.fromYouTube(
            videoId = "v",
            title = "See You Again",
            artist = "Tyler, The Creator & Kali Uchis",
            album = "",
            duration = 181_000L,
            thumbnailUrl = null
        )
        assertEquals(song, SpotifyMatcher.pick(track, listOf(song)))
    }
}
