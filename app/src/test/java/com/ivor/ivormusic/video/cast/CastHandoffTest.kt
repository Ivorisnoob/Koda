package com.ivor.ivormusic.video.cast

import org.junit.Assert.*
import org.junit.Test

class CastHandoffTest {
    private val phone = PlaybackPoint(41_000, true)
    private fun loaded(point: PlaybackPoint = phone) = CastHandoff().apply {
        acknowledge()
        observe(id, ReceiverUpdate.PAUSED)
        assertTrue(commit(point))
    }

    @Test fun aRouteOrASuccessfulRequestDoesNotOwnPlayback() {
        val load = CastHandoff()
        assertFalse(load.commit(phone))
        load.acknowledge()
        listOf(ReceiverUpdate.WAIT, ReceiverUpdate.BUFFERING, ReceiverUpdate.PLAYING, ReceiverUpdate.FAILED).forEach {
            load.observe(load.id, it)
            assertFalse(load.commit(phone))
        }
        assertNull(load.finish())
    }

    @Test fun statusCanPrecedeLoadSuccessAndCommitUsesLatestPausedPositionOnlyOnce() {
        val load = CastHandoff()
        load.observe(load.id, ReceiverUpdate.PAUSED)
        assertFalse(load.commit(phone))
        load.acknowledge()
        val paused = PlaybackPoint(64_000, false)
        assertTrue(load.commit(paused))
        assertFalse(load.commit(phone))
        assertEquals(paused, load.point)
        assertTrue(load.beginReturn(load.id))
        assertEquals(paused, load.finish(stopped = true))
    }

    @Test fun cancellationAndReplacementRejectStaleCallbacksEvenForTheSameVideo() {
        val old = CastHandoff()
        old.observe(old.id, ReceiverUpdate.PAUSED)
        assertNull(old.finish())
        old.acknowledge()
        assertFalse(old.commit(phone))
        val next = CastHandoff()
        next.acknowledge()
        next.observe(old.id, ReceiverUpdate.PAUSED)
        assertFalse(next.commit(phone))
        next.observe(next.id, ReceiverUpdate.PAUSED)
        assertTrue(next.commit(phone))
        next.sample(old.id, 10, false)
        assertEquals(phone, next.point)
    }

    @Test fun disconnectKeepsLastKnownPositionAndReconnectionOnlyReadsOurItem() {
        val load = loaded()
        load.sample(load.id, 45_000)
        load.sample(null, 0)
        load.sample("another sender", 0, false)
        assertEquals(PlaybackPoint(45_000, true), load.point)
        load.sample(load.id, 50_000, false)
        load.sample(load.id, -1)
        assertEquals(PlaybackPoint(50_000, false), load.finish())
        assertNull(load.finish(stopped = true))
    }

    @Test fun explicitReturnRequiresConfirmedStopBeforeResuming() {
        val load = loaded()
        assertFalse(load.beginReturn("unrelated"))
        assertTrue(load.beginReturn(load.id))
        assertFalse(load.beginReturn(load.id))
        load.sample(load.id, 0, false)
        assertEquals(phone, load.finish(stopped = true))
        val timeout = loaded()
        timeout.beginReturn(timeout.id)
        assertEquals(phone.copy(play = false), timeout.finish())
        assertEquals(phone.copy(play = false), loaded().finish())
        assertEquals(PlaybackPoint(0, false), loaded().finish(completed = true))
    }
}
