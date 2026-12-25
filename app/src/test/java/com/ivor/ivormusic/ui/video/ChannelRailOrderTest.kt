package com.ivor.ivormusic.ui.video

import com.ivor.ivormusic.data.SubscribedChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChannelRailOrderTest {

    private fun channel(id: String, name: String = id) =
        SubscribedChannel(channelId = id, name = name, avatarUrl = null, subscriberCountText = null)

    private fun ids(channels: List<SubscribedChannel>) = channels.map { it.channelId }

    private val byName = compareBy<SubscribedChannel> { it.name }

    @Test
    fun theSavedOrderComesFirstAndNewFollowsGoToTheEnd() {
        val followed = listOf(channel("a"), channel("d"), channel("b"), channel("c"))
        val rail = arrangeChannels(listOf("c", "a", "b"), followed, byName)
        assertEquals(listOf("c", "a", "b", "d"), ids(rail))
    }

    @Test
    fun severalNewFollowsKeepTheNewcomerOrderAfterTheSavedOnes() {
        val followed = listOf(channel("z"), channel("a"), channel("y"), channel("b"))
        val rail = arrangeChannels(listOf("b", "a"), followed, byName)
        assertEquals(listOf("b", "a", "y", "z"), ids(rail))
    }

    @Test
    fun unfollowedChannelsInTheSavedOrderAreSkipped() {
        val followed = listOf(channel("a"), channel("c"))
        val rail = arrangeChannels(listOf("b", "c", "a"), followed, byName)
        assertEquals(listOf("c", "a"), ids(rail))
    }

    @Test
    fun aRepeatedSavedIdPlacesItsChannelOnce() {
        val followed = listOf(channel("a"), channel("b"))
        val rail = arrangeChannels(listOf("b", "a", "b"), followed, byName)
        assertEquals(listOf("b", "a"), ids(rail))
    }

    private fun save(
        order: List<String>,
        saved: List<String> = emptyList(),
        followed: Set<String> = order.toSet(),
        complete: Boolean = true
    ) = channelOrderToSave(order, saved, followed, complete)

    @Test
    fun savingDropsUnfollowedChannels() {
        assertEquals(
            listOf("c", "a"),
            save(listOf("c", "gone", "a"), saved = listOf("also-gone", "a", "c"), followed = setOf("a", "c"))
        )
    }

    @Test
    fun savingDropsDuplicatesAndBlanks() {
        assertEquals(listOf("a", "b"), save(listOf("a", "", "b", "a")))
        assertEquals(listOf("a", "b"), save(listOf("a", "", "b", "a"), complete = false))
    }

    @Test
    fun savingWhileTheAccountIsMissingKeepsItsChannelsInPlace() {
        // "x", "y" and "z" are account channels that have not loaded yet.
        assertEquals(
            listOf("x", "b", "z", "a", "y"),
            save(listOf("b", "a"), saved = listOf("x", "a", "y", "b", "z"), complete = false)
        )
    }

    @Test
    fun accountChannelsArrivingLateReturnToTheirSavedPlacesInTheDraft() {
        val draft = listOf(channel("b"), channel("a"))
        val rail = listOf(channel("x"), channel("b"), channel("z"), channel("a"), channel("new"))
        val refreshed = refreshReorderDraft(draft, rail, savedOrder = listOf("x", "b", "z", "a"))
        assertEquals(listOf("x", "b", "z", "a", "new"), ids(refreshed))
    }

    @Test
    fun aSwapOfOneFollowForAnotherReachesTheDraftThoughTheCountIsTheSame() {
        val draft = listOf(channel("b"), channel("a"), channel("c"))
        // Followed "d", unfollowed "a": still three channels.
        val rail = listOf(channel("c"), channel("b"), channel("d"))
        assertEquals(listOf("b", "c", "d"), ids(refreshReorderDraft(draft, rail)))
    }

    @Test
    fun theDraftKeepsItsOwnOrderWhenOnlyTheRailOrderChanged() {
        val draft = listOf(channel("c"), channel("a"), channel("b"))
        val rail = listOf(channel("a"), channel("b"), channel("c"))
        assertSame(draft, refreshReorderDraft(draft, rail))
    }

    @Test
    fun theDraftTakesTheRailsCopyOfARenamedChannel() {
        val draft = listOf(channel("b"), channel("a", name = "Old name"))
        val rail = listOf(channel("a", name = "New name"), channel("b"))
        val refreshed = refreshReorderDraft(draft, rail)
        assertEquals(listOf("b", "a"), ids(refreshed))
        assertEquals("New name", refreshed[1].name)
    }

    @Test
    fun anEmptyDraftIsRebuiltFromTheRail() {
        val rail = listOf(channel("a"), channel("b"))
        assertEquals(rail, refreshReorderDraft(emptyList(), rail))
    }
}
