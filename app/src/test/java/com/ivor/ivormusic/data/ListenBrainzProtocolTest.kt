package com.ivor.ivormusic.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contract examples from ListenBrainz's documentation; the server was not probed. */
class ListenBrainzProtocolTest {
    @Test fun streamedListenCarriesStartTimeServiceAndLink() {
        val listen = ListenBrainzProtocol.listen("Rick Astley", "Never Gonna Give You Up", "Whenever You Need Somebody",
            213_000, "dQw4w9WgXcQ", streamed = true, clientVersion = "5.4", listenedAt = 1_700_000_000)
        assertEquals(1_700_000_000L, listen.getLong("listened_at"))
        val metadata = listen.getJSONObject("track_metadata")
        assertEquals("Rick Astley", metadata.getString("artist_name"))
        assertEquals("Never Gonna Give You Up", metadata.getString("track_name"))
        assertEquals("Whenever You Need Somebody", metadata.getString("release_name"))
        val info = metadata.getJSONObject("additional_info")
        assertEquals("Koda", info.getString("media_player"))
        assertEquals("Koda", info.getString("submission_client"))
        assertEquals("5.4", info.getString("submission_client_version"))
        assertEquals(213_000L, info.getLong("duration_ms"))
        assertEquals("music.youtube.com", info.getString("music_service"))
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", info.getString("origin_url"))
    }

    @Test fun deviceFileOmitsServiceLinkAndUnknownFields() {
        val listen = ListenBrainzProtocol.listen("Artist", "Song", "", -1, "content://media/42", streamed = false,
            clientVersion = "5.4")
        assertFalse(listen.has("listened_at"))
        val metadata = listen.getJSONObject("track_metadata")
        assertFalse(metadata.has("release_name"))
        val info = metadata.getJSONObject("additional_info")
        assertFalse(info.has("music_service"))
        assertFalse(info.has("origin_url"))
        assertFalse(info.has("duration_ms"))
    }

    @Test fun streamedSongWithoutAVideoIdHasNoLink() {
        val info = ListenBrainzProtocol.listen("Artist", "Song", "", 1_000, "not a video id", streamed = true,
            clientVersion = "").getJSONObject("track_metadata").getJSONObject("additional_info")
        assertFalse(info.has("origin_url"))
        assertFalse(info.has("submission_client_version"))
    }

    @Test fun submissionTypesFollowTheDocumentedShape() {
        val one = ListenBrainzProtocol.listen("A", "B", "", 0, null, false, "1", listenedAt = 1_600_000_000)
        val body = JSONObject(ListenBrainzProtocol.submission(ListenBrainzProtocol.queuedType(1), listOf(one)))
        assertEquals("single", body.getString("listen_type"))
        assertEquals(1, body.getJSONArray("payload").length())
        val many = JSONObject(ListenBrainzProtocol.submission(ListenBrainzProtocol.queuedType(2), listOf(one, one)))
        assertEquals("import", many.getString("listen_type"))
        assertEquals(2, many.getJSONArray("payload").length())
    }

    @Test(expected = IllegalArgumentException::class)
    fun playingNowCarriesExactlyOneListen() {
        val one = ListenBrainzProtocol.listen("A", "B", "", 0, null, false, "1")
        ListenBrainzProtocol.submission(ListenBrainzProtocol.TYPE_PLAYING_NOW, listOf(one, one))
    }

    @Test fun validateTokenReadsUserOnlyWhenValid() {
        assertEquals("rob", ListenBrainzProtocol.validatedUser(JSONObject(
            """{"code":200,"message":"Token valid.","valid":true,"user_name":"rob"}""")))
        assertNull(ListenBrainzProtocol.validatedUser(JSONObject(
            """{"code":200,"message":"Token invalid.","valid":false}""")))
    }

    @Test fun tokenShape() {
        assertTrue(ListenBrainzProtocol.isTokenShaped("6d1a3f2e-9c4b-4f6e-8a3d-1b2c3d4e5f60"))
        assertFalse(ListenBrainzProtocol.isTokenShaped("short"))
        assertFalse(ListenBrainzProtocol.isTokenShaped("has spaces in it"))
    }

    @Test fun listensAndCountParse() {
        assertEquals(1234L, ListenBrainzProtocol.listenCount(JSONObject("""{"payload":{"count":1234}}""")))
        assertNull(ListenBrainzProtocol.listenCount(JSONObject("""{"payload":{}}""")))
        val tracks = ListenBrainzProtocol.listens(JSONObject("""
            {"payload":{"count":2,"user_id":"rob","listens":[
              {"listened_at":1700000000,"recording_msid":"x","user_name":"rob","track_metadata":{
                "artist_name":"Mdou Moctar","track_name":"Inizgam","release_name":"Ilana (The Creator)",
                "mbid_mapping":{"recording_mbid":"r","caa_id":12345,"caa_release_mbid":"bf9e91ea-8029-4a04-a26a-224e00a83266"}}},
              {"track_metadata":{"artist_name":"Artist","track_name":"Song"}}
            ]}}
        """.trimIndent()))
        assertEquals(2, tracks.size)
        assertEquals("Inizgam", tracks[0].title)
        assertEquals("Ilana (The Creator)", tracks[0].release)
        assertEquals(1_700_000_000L, tracks[0].listenedAt)
        assertEquals("https://coverartarchive.org/release/bf9e91ea-8029-4a04-a26a-224e00a83266/12345-250.jpg", tracks[0].artwork)
        assertNull(tracks[1].artwork)
        assertNull(tracks[1].listenedAt)
    }

    @Test fun playingNowParses() {
        val tracks = ListenBrainzProtocol.listens(JSONObject(
            """{"payload":{"count":1,"playing_now":true,"listens":[{"playing_now":true,"track_metadata":{"artist_name":"A","track_name":"B"}}]}}"""))
        assertTrue(tracks.single().playingNow)
        assertTrue(ListenBrainzProtocol.listens(JSONObject("""{"payload":{"count":0,"listens":[]}}""")).isEmpty())
    }

    @Test fun rateLimitHeaders() {
        assertEquals(0L, ListenBrainzProtocol.waitSeconds(200, "10", "5"))
        assertEquals(5L, ListenBrainzProtocol.waitSeconds(200, "0", "5"))
        assertEquals(7L, ListenBrainzProtocol.waitSeconds(429, null, "7"))
        assertEquals(10L, ListenBrainzProtocol.waitSeconds(429, null, null))
        assertEquals(1L, ListenBrainzProtocol.waitSeconds(429, "0", "0"))
    }
}
