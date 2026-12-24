package com.ivor.ivormusic.cloud

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The friends state is another program's JSON: what it leaves out or adds must never cost a screen. */
class FriendsStateTest {
    private val song = """{"kind":"song","youtube_id":"dQw4w9WgXcQ","title":"T","artist":"A","artwork_url":"","duration_ms":200000}"""

    @Test
    fun anEmptyStateIsALoadingOne() {
        val state = FriendsState.from(JSONObject("{}"))
        assertFalse(state.ready)
        assertEquals(0, state.waiting)
        assertNull(state.room)
    }

    @Test
    fun whatCannotBeReadIsLeftOutAndTheRestStays() {
        val state = FriendsState.from(
            JSONObject(
                """{"ready":true,"novelty":[1],"me":{"account_id":"me","username":null},
                "friends":[{"name":"no id"},{"account_id":"a","name":"Ana","surprise":{},"warning":"other"}],
                "received":[{"letter_id":"1","from":"a","item":$song,"seen":false},
                            {"letter_id":"2","from":"a","item":{"kind":"hologram"},"seen":false}],
                "blends":[{"blend":"b","with":"a","status":"new","songs":[{"item":$song,"from":"nobody"}],"match_percent":140}],
                "busy":["set_username"]}""",
            ),
        )
        assertEquals(listOf("a"), state.friends.map { it.accountId })
        assertFalse(state.friends.single().isForked)
        assertNull(state.me.username)
        assertEquals(1, state.waiting)
        assertFalse(state.blends.single().isReady)
        assertEquals(100, state.blends.single().matchPercent)
        assertEquals(setOf("set_username"), state.busy)
    }

    /** Every list on screen keys its rows by these ids, and a repeated key ends the app. */
    @Test
    fun anIdSaidTwiceIsOneRow() {
        val state = FriendsState.from(
            JSONObject(
                """{"friends":[{"account_id":"a","name":"Ana"},{"account_id":"a","name":"Ana"}],
                "playlists":[{"playlist":"p","members":["a","a"]},{"playlist":"p"}]}""",
            ),
        )
        assertEquals(1, state.friends.size)
        assertEquals(listOf("a"), state.playlists.single().members)
    }

    @Test
    fun aRoomRunsOnFromWhenItWasSaid() {
        val room = FriendsState.from(
            JSONObject(
                """{"room":{"room":"r","joined":true,"host":"a","state":{"version":3,"playing":true,"rate_permille":1000,
                "position_ms":5000,"at_server_ms":100000,"current":{"occurrence_id":"o","item":$song,"added_by":null},"queue":[]}}}""",
            ),
        ).room!!
        assertEquals(8_000, room.state!!.positionAt(103_000))
        // A clock behind the server's never runs it backwards, and it stops at the song's end.
        assertEquals(5_000, room.state.positionAt(90_000))
        assertEquals(200_000, room.state.positionAt(900_000))
    }

    @Test
    fun anInviteIsFoundInTheMessageItCameIn() {
        val link = "koda-cloud://invite?v=1&s=https%3A%2F%2Fcloud.example&i=ab12#c2VjcmV0.0f0f"
        assertEquals(link, CloudFriends.inviteIn("Add me on Koda: $link."))
        assertEquals(link, CloudFriends.inviteIn("($link)\nSee you there"))
        assertNull(CloudFriends.inviteIn("koda-cloud://pair?x=1"))
        assertTrue(CloudFriends.isInvite(" $link"))
    }
}
