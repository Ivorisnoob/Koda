package com.ivor.ivormusic.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who is shown what is played without being asked about one by one: only friends made from this device. */
class SharingWatchTest {
    private fun friend(username: String? = null, byInvite: Boolean = false, sharing: Boolean = false) = FriendsState.Friend(
        accountId = "a", name = "A", username = username, bio = "", favourite = null, picture = null, sinceMs = 0,
        byInvite = byInvite, isVerified = false, isForked = false, sharing = sharing, sharesWithMe = false, activity = null,
    )

    private fun link(uses: Int, id: String = "1", expires: Long = 1_000) = FriendsState.Invite(id, null, expires, uses)

    @Test
    fun aFriendAnotherDeviceMadeIsLeftAlone() {
        val watch = SharingWatch()
        watch.invites(listOf(link(1)), 0)
        assertFalse(watch.added(friend("bob"), isOn = true))
        assertFalse(watch.added(friend(byInvite = true), isOn = true))
    }

    @Test
    fun someoneAskedFromHereIsShownOnce() {
        val watch = SharingWatch()
        watch.asked("Bob", share = true)
        assertTrue(watch.added(friend("bob"), isOn = true))
        assertFalse(watch.added(friend("bob"), isOn = true))
    }

    @Test
    fun turningTheSwitchOffBeforeTheyAnswerHolds() {
        val watch = SharingWatch(setOf("bob"))
        assertFalse(watch.added(friend("bob"), isOn = false))
        watch.asked("eve", share = false)
        assertFalse(watch.added(friend("eve"), isOn = true))
    }

    @Test
    fun aUsedLinkIsMatchedToOneFriend() {
        val watch = SharingWatch()
        watch.invites(listOf(link(2)), 0)
        watch.invites(listOf(link(1)), 0)
        assertTrue(watch.added(friend(byInvite = true), isOn = true))
        assertFalse(watch.added(friend(byInvite = true), isOn = true))
        // Its last use takes it off the list.
        watch.invites(emptyList(), 0)
        assertTrue(watch.added(friend(byInvite = true), isOn = true))
    }

    @Test
    fun aLinkThatRanOutOrWasTakenBackBroughtNobody() {
        val expired = SharingWatch()
        expired.invites(listOf(link(1, expires = 5)), 0)
        expired.invites(emptyList(), 10)
        assertFalse(expired.added(friend(byInvite = true), isOn = true))
        val withdrawn = SharingWatch()
        withdrawn.invites(listOf(link(1)), 0)
        withdrawn.withdrew("1")
        withdrawn.invites(emptyList(), 0)
        assertFalse(withdrawn.added(friend(byInvite = true), isOn = true))
    }

    @Test
    fun anAnswerBesideALinkGoesBeforeTheSwitch() {
        val watch = SharingWatch()
        watch.usingLink(share = false)
        assertFalse(watch.added(friend(byInvite = true), isOn = true))
        watch.usingLink(share = true)
        assertTrue(watch.added(friend(byInvite = true), isOn = false))
    }
}
