package com.ivor.ivormusic.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Real answers from Spotify's web player, the same ones iKoda's tests read. */
class SpotifyWebListTest {

    private val web: JSONObject = JSONObject(
        checkNotNull(javaClass.getResource("/spotify/spotify-web.json")).readText()
    )

    @Test
    fun `a playlist's every entry is read, leaving out local files`() {
        assertEquals(3, SpotifyWebList.trackIds(web.getJSONObject("playlist"))?.size)
        assertNull(SpotifyWebList.trackIds(JSONObject("""{"length":5,"contents":{"truncated":true,"items":[]}}""")))
        assertEquals(
            "abc",
            SpotifyEmbedParser.accessToken(JSONObject("""{"settings":{"session":{"accessToken":"abc"}}}"""))
        )
    }

    @Test
    fun `the details request is the one Spotify's player sends`() {
        val ids = listOf("1BxfuPKGuaTgP7aM0Bbdwr", "4UMIv5jd9gK98a39BQRD9X")
        assertEquals(
            web.getString("request"),
            Base64.getEncoder().encodeToString(SpotifyWebList.detailsRequest(ids))
        )
    }

    @Test
    fun `songs' details are read from protocol buffers`() {
        val answer = Base64.getDecoder().decode(web.getString("tracks"))
        val tracks = SpotifyWebList.details(answer)
        // Four ids were asked for; one was no song.
        assertEquals(3, tracks.size)
        val cruelSummer = tracks.getValue("1BxfuPKGuaTgP7aM0Bbdwr")
        assertEquals("Cruel Summer", cruelSummer.title)
        assertEquals(listOf("Taylor Swift"), cruelSummer.artistNames)
        assertEquals(178_426L, cruelSummer.durationMs)
        assertEquals("1BxfuPKGuaTgP7aM0Bbdwr", cruelSummer.id)
        assertEquals(
            listOf("Pritam", "Arijit Singh", "Amitabh Bhattacharya"),
            tracks.getValue("4UMIv5jd9gK98a39BQRD9X").artistNames
        )
        assertEquals(listOf("Tyler, The Creator"), tracks.getValue("5hVghJ4KaYES3BFUATCYn0").artistNames)
    }

    @Test
    fun `a cut-short or foreign answer reads as nothing, without a crash`() {
        val answer = Base64.getDecoder().decode(web.getString("tracks"))
        for (length in 0 until answer.size step 97) SpotifyWebList.details(answer.copyOf(length))
        assertTrue(SpotifyWebList.details("<html>Busy</html>".toByteArray()).isEmpty())
    }

    @Test
    fun `a known total says whether a playlist is cut`() {
        val song = SpotifyTrack("Song", "Artist", 180_000L)
        val whole = SpotifyCollection("Long", null, List(250) { song }, isPlaylist = true, total = 250)
        assertFalse(whole.mayBeTruncated)
        val cut = whole.copy(tracks = List(100) { song })
        assertTrue(cut.mayBeTruncated)
        // With no total, a playlist at the embed page's limit may be cut.
        assertTrue(SpotifyCollection("x", null, List(100) { song }, isPlaylist = true).mayBeTruncated)
        assertFalse(SpotifyCollection("x", null, List(99) { song }, isPlaylist = true).mayBeTruncated)
        assertFalse(SpotifyCollection("x", null, List(100) { song }, isPlaylist = false).mayBeTruncated)
    }
}
