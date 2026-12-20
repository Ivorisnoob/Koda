package com.ivor.ivormusic.service

import android.net.Uri
import android.os.Bundle
import com.ivor.ivormusic.service.automix.MixAnalysis
import com.ivor.ivormusic.service.automix.MixAnalysisStore
import com.ivor.ivormusic.service.automix.MixEnding
import androidx.media3.common.MediaMetadata
import org.mockito.Mockito.*
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class CrossfadeEngineTest {
    private fun item(id: String, occurrence: String? = null): MediaItem {
        val extras = occurrence?.let { value ->
            mock(Bundle::class.java).also { `when`(it.getString(EXTRA_QUEUE_ITEM_ID)).thenReturn(value) }
        }
        return MediaItem.Builder().setMediaId(id)
            .setMediaMetadata(MediaMetadata.Builder().setExtras(extras).build()).build()
    }

    @Test fun `album ids preserve unnumbered neighbours without confusing different releases`() {
        fun track(id: String, album: String): MediaItem {
            val extras = mock(Bundle::class.java)
            `when`(extras.getString(EXTRA_MUSIC_ALBUM_ID)).thenReturn(album)
            return MediaItem.Builder().setMediaId(id)
                .setMediaMetadata(MediaMetadata.Builder().setExtras(extras).build()).build()
        }
        val first = track("a", "release")
        assertTrue(track("b", "release").isAlbumSuccessorOf(first))
        assertFalse(track("c", "other").isAlbumSuccessorOf(first))
    }

    private suspend fun awaitCondition(condition: () -> Boolean) {
        withTimeout(5_000L) { while (!condition()) delay(10L) }
    }

    /** A song with no measured tempo that ends hard: AutoMix plans a 3 s quick blend before its end. */
    private fun hardEnding(seconds: Double) = MixAnalysis(
        duration = seconds, musicStart = 0.0, musicEnd = seconds, bodyDb = -10.0,
        ending = MixEnding.HARD, introEnd = 0.0,
    )

    private fun analyses(vararg songs: Pair<String, MixAnalysis>): MixAnalysisStore =
        mock(MixAnalysisStore::class.java).also { store ->
            for ((id, analysis) in songs) `when`(store.peek(id)).thenReturn(analysis)
        }

    private class Pairing(scope: CoroutineScope, onSwap: (ExoPlayer) -> Unit = {}) {
        var repeats = 0
        val outgoing = ClockPlayer()
        val incoming = ClockPlayer()
        private var built = 0
        val engine = CrossfadeEngine(
            scope, playerFactory = { if (built++ == 0) outgoing.player else incoming.player },
            onActiveChanged = onSwap, gainFor = { 1f },
            onRepeatCommitted = { repeats++ },
        )
    }

    @Test fun `handoff retains incoming progress and splices the live queue`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        val songs = listOf(item("a"), item("b"), item("c"))
        pair.outgoing.items += songs
        try {
            assertTrue(pair.engine.startTransition(songs[1], 400L, targetIndex = 1))
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.incoming.player, pair.engine.active)
            assertEquals(1, swaps)
            assertEquals(songs, pair.incoming.items)
            assertEquals(1, pair.incoming.index)
            assertTrue(pair.incoming.position > 300L)
            assertTrue(pair.outgoing.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `same track cannot be mixed into itself under repeat all`() = runBlocking {
        val pair = Pairing(this)
        val same = item("same")
        pair.outgoing.items += listOf(same, same)
        try {
            assertFalse(pair.engine.startTransition(same, 400L, targetIndex = 1))
            assertFalse(pair.engine.isFading)
        } finally { pair.engine.release() }
    }

    @Test fun `removing the target during an overlap keeps the outgoing track`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"), item("c"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            awaitCondition { pair.incoming.playWhenReady }
            pair.outgoing.items.removeAt(1)
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(1f, pair.outgoing.volume, 0.001f)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `incoming clock that never starts cannot take the session`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"))
        pair.incoming.stalled = true
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 400L, targetIndex = 1))
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(1f, pair.outgoing.volume, 0.001f)
        } finally { pair.engine.release() }
    }

    @Test fun `a discontinuity larger than any sink correction aborts the handoff`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            awaitCondition { pair.incoming.volume > 0.05f }
            // Media3 refuses to smooth a discrepancy of 1s or more, so a
            // reported jump past that budget is a real discontinuity - an
            // unnoticed seek, a reset - and the plan behind the fade is
            // mistimed.
            pair.incoming.position += 1_500L
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(1f, pair.outgoing.volume, 0.001f)
        } finally { pair.engine.release() }
    }

    @Test fun `a single settle step of the output latency re-anchors instead of aborting`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 600L, targetIndex = 1))
            awaitCondition { pair.incoming.volume > 0.05f }
            // The app-thread position re-anchors onto the renderer clock in
            // one read, so the incoming sink's latency settle can arrive as a
            // single backward step rather than a slew - measured at 249-280ms
            // on an emulator, where it abandoned every overlap.
            pair.incoming.position -= 300L
            awaitCondition { !pair.engine.isFading }
            assertSame(
                "a one-off settle step was treated as a discontinuity",
                pair.incoming.player, pair.engine.active,
            )
            assertEquals(1, swaps)
        } finally { pair.engine.release() }
    }

    @Test fun `the incoming sink's startup latency correction cannot abandon the overlap`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 600L, targetIndex = 1))
            awaitCondition { pair.incoming.volume > 0.05f }
            // Media3's AudioTrackPositionTracker starts a fresh track on a
            // playhead estimate and slews onto the AudioTimestamp clock in
            // small steps; it smooths any discrepancy below its 1s
            // MAX_POSITION_DRIFT_FOR_SMOOTHING_US, so correct behaviour can
            // accrue up to just under 1000ms of gradual drift. Model it as
            // repeated small corrections: each step is far below a
            // discontinuity, and the total (900ms) sits inside what the sink
            // sanctions but past both the original 150ms cap and the 750ms
            // backstop that each abandoned overlaps on high-latency outputs.
            repeat(45) {
                pair.incoming.position -= 20L
                delay(20L)
            }
            awaitCondition { !pair.engine.isFading }
            assertSame(
                "a gradual clock correction was treated as divergence",
                pair.incoming.player, pair.engine.active,
            )
            assertEquals(1, swaps)
        } finally { pair.engine.release() }
    }

    @Test fun `a lagging incoming clock cannot let the outgoing track reach its own end`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            // Clamped to remaining minus the end guard: 1750ms of a 2000ms
            // tail. The curve advances on the slower clock, so a settle lag
            // larger than the guard would otherwise hold t below 1 until the
            // outgoing player runs out and Media3 advances it itself -
            // restarting, at full volume, the song the standby was fading in.
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 5_000L, targetIndex = 1))
            awaitCondition { pair.incoming.volume > 0.05f }
            pair.incoming.position -= 400L
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.incoming.player, pair.engine.active)
            assertEquals(1, swaps)
            assertTrue(
                "the swap happened only after the outgoing track's own end",
                pair.outgoing.position < 10_000L,
            )
            // The incoming player kept its fade progress rather than restarting.
            assertTrue(pair.incoming.position > 1_000L)
        } finally { pair.engine.release() }
    }

    @Test fun `an oscillating clock estimate cannot exhaust the re-anchor budget`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 600L, targetIndex = 1))
            awaitCondition { pair.incoming.volume > 0.05f }
            // Measured on an emulator: reads spike ~250ms off the trend and
            // return within a tick or two, in alternating-sign pairs. Summing
            // absolute steps burned an 1100ms budget in 1.5s of flicker while
            // the net displacement stayed near zero; the budget must be net.
            pair.incoming.position -= 260L
            delay(30L)
            repeat(4) {
                pair.incoming.position -= 250L
                delay(30L)
                pair.incoming.position += 250L
                delay(30L)
            }
            awaitCondition { !pair.engine.isFading }
            assertSame(
                "clock flicker was allowed to exhaust the settle budget",
                pair.incoming.player, pair.engine.active,
            )
            assertEquals(1, swaps)
        } finally { pair.engine.release() }
    }

    @Test fun `repeat mode change cancels a pending transition synchronously`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
            assertFalse(pair.engine.isFading)
            assertSame(pair.outgoing.player, pair.engine.active)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `failed session handoff restores the active player reference`() = runBlocking {
        val pair = Pairing(this) { error("Session rejected the swap") }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 400L, targetIndex = 1))
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals("a", pair.outgoing.items[pair.outgoing.index].mediaId)
            assertTrue(pair.outgoing.playWhenReady)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `pending skip index becomes unavailable immediately when its target moves`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a", "a1"), item("b", "b1"), item("c", "c1"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            delay(30L)
            pair.outgoing.items.add(1, item("inserted", "inserted1"))
            // Next/Previous may arrive before the fade coroutine's next tick.
            assertNull(pair.engine.pendingTargetIndex)
        } finally { pair.engine.release() }
    }

    @Test fun `same ids at the same indices in a rebuilt queue cannot finish preparation`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a", "a1"), item("b", "b1"))
        pair.incoming.readyOnPrepare = false
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 400L, targetIndex = 1))
            delay(30L)
            pair.outgoing.items[0] = item("a", "a2")
            pair.outgoing.items[1] = item("b", "b2")
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertTrue(pair.incoming.items.isEmpty())
            assertNull(pair.engine.pendingTargetIndex)
        } finally { pair.engine.release() }
    }

    @Test fun `substituting a duplicate target during mixing cannot take the session`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a", "a1"), item("b", "b1"), item("b", "b2"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            awaitCondition { pair.incoming.volume > 0.05f }
            pair.outgoing.items.removeAt(1)
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `cancelled fade cleanup cannot clear a newly prepared standby`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a", "a1"), item("b", "b1"), item("c", "c1"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            awaitCondition { pair.incoming.playWhenReady }
            pair.engine.cancelTransition()
            assertTrue(pair.engine.startTransition(pair.outgoing.items[2], 800L, targetIndex = 2))
            delay(40L)
            assertTrue(pair.engine.isFading)
            assertEquals("c1", pair.incoming.items.single().queueItemId)
        } finally { pair.engine.release() }
    }

    @Test fun `tempo release cannot write to a replacement occurrence after handoff`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"), item("c"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 400L, targetIndex = 1, incomingSpeed = 1.04f))
            awaitCondition { !pair.engine.isFading }
            delay(20L)
            pair.incoming.items[1] = item("replacement")
            val writes = pair.incoming.parameterWrites
            delay(650L)
            assertEquals("tempo release wrote into the replacement track", writes, pair.incoming.parameterWrites)
        } finally { pair.engine.release() }
    }

    @Test fun `a new overlap retires the previous tempo release before measuring clocks`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"), item("c"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 400L, targetIndex = 1, incomingSpeed = 1.04f))
            awaitCondition { !pair.engine.isFading }
            delay(20L)
            assertTrue(pair.engine.startTransition(pair.incoming.items[2], 2_000L, targetIndex = 2))
            assertEquals(1f, pair.incoming.player.playbackParameters.speed, 0.001f)
            val writes = pair.incoming.parameterWrites
            delay(650L)
            assertEquals("old release changed the outgoing clock during a new overlap", writes, pair.incoming.parameterWrites)
        } finally { pair.engine.release() }
    }

    @Test fun `a chosen speed survives a completed crossfade`() = runBlocking {
        val pair = Pairing(this)
        val songs = listOf(item("a"), item("b"), item("c"))
        pair.outgoing.items += songs
        try {
            pair.engine.setBaseSpeed(1.5f)
            assertEquals(1.5f, pair.outgoing.player.playbackParameters.speed, 0.001f)
            assertTrue(pair.engine.startTransition(songs[1], 400L, targetIndex = 1))
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.incoming.player, pair.engine.active)
            // Every resting tempo write in the engine used to be a literal
            // 1.0, so finishing a transition snapped a listener who had chosen
            // another speed back to the recorded one, mid-song.
            assertEquals(
                "the swap reset the listener's speed to the recorded one",
                1.5f, pair.incoming.player.playbackParameters.speed, 0.001f,
            )
        } finally { pair.engine.release() }
    }

    @Test fun `a tempo correction multiplies the chosen speed rather than replacing it`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"), item("c"))
        try {
            pair.engine.setBaseSpeed(1.5f)
            assertTrue(
                pair.engine.startTransition(
                    pair.outgoing.items[1], 800L, targetIndex = 1, incomingSpeed = 1.04f,
                )
            )
            assertEquals(1.56f, pair.incoming.player.playbackParameters.speed, 0.001f)
            assertEquals(1.5f, pair.outgoing.player.playbackParameters.speed, 0.001f)
        } finally { pair.engine.release() }
    }

    @Test fun `changing the speed during an overlap abandons it`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"), item("c"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 800L, targetIndex = 1))
            awaitCondition { pair.incoming.playWhenReady }
            // The plan behind a running overlap - its cue and the clock speeds
            // the fade captured before its loop - was made against the tempo
            // that just changed.
            pair.engine.setBaseSpeed(0.5f)
            assertFalse(pair.engine.isFading)
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(0.5f, pair.outgoing.player.playbackParameters.speed, 0.001f)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `a pause past the midpoint lands on the incoming track, paused`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 1_500L, targetIndex = 1))
            // sin(t * pi/2) > 0.8 is t past about 0.59.
            awaitCondition { pair.incoming.volume > 0.8f }
            pair.outgoing.playWhenReady = false
            pair.engine.settleForPause()

            assertSame(pair.incoming.player, pair.engine.active)
            assertEquals(1, swaps)
            assertFalse(pair.engine.isFading)
            assertFalse(pair.incoming.playWhenReady)
            assertEquals(listOf("a", "b"), pair.incoming.items.map { it.mediaId })
            assertEquals(1, pair.incoming.index)
            assertTrue(pair.outgoing.items.isEmpty())
            val heldAt = pair.incoming.position
            delay(100L)
            assertEquals("the handed-over track stays paused", heldAt, pair.incoming.position)
        } finally { pair.engine.release() }
    }

    @Test fun `a pause before the midpoint keeps the outgoing track`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 1_500L, targetIndex = 1))
            awaitCondition { pair.incoming.volume in 0.05f..0.4f }
            pair.outgoing.playWhenReady = false
            pair.engine.settleForPause()

            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(0, swaps)
            assertFalse(pair.engine.isFading)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `a pause before the overlap has a curve drops it`() = runBlocking {
        var swaps = 0
        val pair = Pairing(this) { swaps++ }
        pair.outgoing.items += listOf(item("a"), item("b"))
        pair.incoming.readyOnPrepare = false
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 1_500L, targetIndex = 1))
            pair.outgoing.playWhenReady = false
            pair.engine.settleForPause()

            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(0, swaps)
            assertFalse(pair.engine.isFading)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `only audible AutoMix publishes a destination and cancellation clears it`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            val next = pair.outgoing.items[1]
            assertTrue(pair.engine.startTransition(next, 900L, autoMix = true, startAtRemainingMs = 1_200L))
            assertNull(pair.engine.mixing.value)
            awaitCondition { pair.engine.mixing.value != null }
            val live = requireNotNull(pair.engine.mixing.value)
            assertEquals("a", live.fromId)
            assertEquals("b", live.target.id)
            assertTrue(live.progress.value > 0f)
            pair.engine.cancelTransition()
            assertNull(pair.engine.mixing.value)
            assertTrue(pair.engine.startTransition(next, 400L))
            awaitCondition { pair.incoming.volume > 0f }
            assertNull(pair.engine.mixing.value)
        } finally { pair.engine.release() }
    }

    @Test fun `a completed mix retires the old cover`() = runBlocking {
        val pair = Pairing(this)
        pair.outgoing.items += listOf(item("a"), item("b"))
        try {
            assertTrue(pair.engine.startTransition(pair.outgoing.items[1], 600L, autoMix = true))
            awaitCondition { pair.engine.mixing.value != null }
            awaitCondition { !pair.engine.isFading }
            assertNull(pair.engine.mixing.value)
            assertSame(pair.incoming.player, pair.engine.active)
        } finally { pair.engine.release() }
    }

    @Test fun `automatic watcher honours sleep timer then hands a real plan to the engine`() = runBlocking {
        val pair = Pairing(this)
        val profiles = analyses("a" to hardEnding(30.0), "b" to hardEnding(30.0))
        val uri = mock(Uri::class.java)
        `when`(uri.toString()).thenReturn("content://music/b")
        pair.outgoing.items += listOf(item("a"), item("b").buildUpon().setUri(uri).build())
        pair.outgoing.duration = 30_000L
        pair.outgoing.position = 26_000L
        var stop = true
        val watcher = AutomaticCrossfades(
            this, { pair.engine }, { profiles },
            { AutomaticCrossfades.Settings(true, true, 3_000, 1f, stop) },
            { fail("resolved item must not prefetch") }
        )
        try {
            watcher.start()
            delay(300L)
            assertFalse(pair.engine.isFading)
            stop = false
            awaitCondition { pair.engine.mixing.value != null }
            assertEquals("b", pair.engine.mixing.value?.target?.id)
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.incoming.player, pair.engine.active)
            assertNull(pair.engine.mixing.value)
        } finally {
            watcher.stop()
            pair.engine.release()
        }
    }

    private fun loopItem(occurrence: String = "selected"): MediaItem {
        val uri = mock(Uri::class.java)
        `when`(uri.toString()).thenReturn("content://music/loop")
        return item("loop", occurrence).buildUpon().setUri(uri).build()
    }

    @Test fun `repeat one swaps twice in place preserving duplicate rows without a storm`() = runBlocking {
        var swaps = 0
        lateinit var watcher: AutomaticCrossfades
        val pair = Pairing(this) { swaps++; watcher.forgetAttempt() }
        val rows = listOf(loopItem("other"), loopItem(), item("next"))
        pair.outgoing.items += rows
        pair.outgoing.index = 1
        pair.outgoing.duration = 60_000L
        pair.incoming.duration = 60_000L
        val profiles = analyses("loop" to hardEnding(60.0))
        pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
        watcher = AutomaticCrossfades(
            this, { pair.engine }, { profiles },
            { AutomaticCrossfades.Settings(true, true, 3_000, 1f, false) },
            { fail("repeat must not resolve a neighbour") }
        )
        try {
            watcher.start()
            for ((i, deck) in listOf(pair.outgoing, pair.incoming).withIndex()) {
                deck.position = 56_000L
                awaitCondition { pair.engine.mixing.value != null }
                assertTrue(pair.engine.mixing.value!!.repeating)
                assertSame(deck.player, pair.engine.active)
                assertEquals(2, pair.engine.active.manualSkipTarget(true, true))
                assertEquals(1, pair.engine.active.manualSkipTarget(false, true))
                assertEquals(0, pair.engine.active.manualSkipTarget(false, false))
                awaitCondition { !pair.engine.isFading }
                val active = pair.engine.active
                assertNotSame(deck.player, active)
                assertEquals(i + 1, swaps)
                assertEquals(i + 1, pair.repeats)
                assertEquals(0, active.manualSkipTarget(false, true))
                assertEquals(Player.REPEAT_MODE_ONE, active.repeatMode)
                assertEquals(1, active.currentMediaItemIndex)
                assertEquals("selected", active.currentMediaItem!!.queueItemId)
                assertEquals(rows, List(active.mediaItemCount) { active.getMediaItemAt(it) })
                assertTrue(active.currentPosition in 200L..4_000L)
                assertNull(pair.engine.mixing.value)
                delay(300L)
                assertFalse(pair.engine.isFading)
                assertEquals(i + 1, pair.outgoing.prepares + pair.incoming.prepares)
            }
        } finally {
            watcher.stop()
            pair.engine.release()
        }
    }

    @Test fun `a short single row or manual mode stays a native repeat and unready deck never takes over`() = runBlocking {
        val pair = Pairing(this) { fail("native loop must retain the original deck") }
        val song = loopItem()
        pair.outgoing.items += song
        pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
        val profiles = analyses("loop" to hardEnding(60.0))
        var auto = true
        val watcher = AutomaticCrossfades(
            this, { pair.engine }, { profiles },
            { AutomaticCrossfades.Settings(true, auto, 3_000, 1f, false) },
            { fail("single song must not prefetch") }
        )
        try {
            pair.outgoing.position = 6_000L
            watcher.start()
            delay(350L)
            assertEquals(0, pair.incoming.prepares)
            auto = false
            pair.outgoing.duration = 60_000L
            pair.outgoing.position = 56_000L
            delay(350L)
            assertEquals(0, pair.incoming.prepares)
            pair.incoming.readyOnPrepare = false
            auto = true
            awaitCondition { pair.engine.isFading }
            pair.incoming.state = Player.STATE_ENDED
            awaitCondition { !pair.engine.isFading }
            delay(300L)
            assertEquals(1, pair.incoming.prepares)
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(1f, pair.outgoing.volume, 0f)
            assertNull(pair.engine.mixing.value)
        } finally {
            watcher.stop()
            pair.engine.release()
        }
    }

    @Test fun `repeat one cancellation never hands off a changed row or mode`() = runBlocking {
        val pair = Pairing(this)
        val song = loopItem()
        pair.outgoing.duration = 60_000L
        pair.outgoing.items += song
        pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
        fun start(): Boolean {
            pair.outgoing.position = 58_750L
            return pair.engine.startTransition(
                song, 1_000L, targetIndex = 0, startAtRemainingMs = 1_000L,
                autoMix = true, repeatOne = true
            )
        }
        try {
            assertTrue(start())
            pair.outgoing.items[0] = loopItem("replacement")
            awaitCondition { !pair.engine.isFading }
            pair.outgoing.items[0] = song
            assertTrue(start())
            awaitCondition { pair.engine.mixing.value != null }
            pair.engine.setRepeatMode(Player.REPEAT_MODE_OFF)
            assertFalse(pair.engine.isFading)
            assertNull(pair.engine.mixing.value)
            assertFalse(start())
            pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
            assertTrue(start())
            pair.engine.setPauseAtEndOfMediaItems(true)
            assertFalse(pair.engine.isFading)
            assertSame(pair.outgoing.player, pair.engine.active)
            assertTrue(pair.incoming.items.isEmpty())
        } finally { pair.engine.release() }
    }

    @Test fun `self mix session rollback starts no new listen`() = runBlocking {
        val pair = Pairing(this) { error("session unavailable") }
        val song = loopItem()
        pair.outgoing.items += song
        pair.outgoing.duration = 60_000L
        pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
        try {
            pair.outgoing.position = 58_750L
            assertTrue(pair.engine.startTransition(
                song, 1_000L, 0, startAtRemainingMs = 1_000L, autoMix = true, repeatOne = true
            ))
            awaitCondition { pair.engine.mixing.value != null }
            awaitCondition { !pair.engine.isFading }
            assertSame(pair.outgoing.player, pair.engine.active)
            assertEquals(0, pair.repeats)
            assertNull(pair.engine.mixing.value)
        } finally { pair.engine.release() }
    }

    @Test fun `pausing late in a self mix lands paused in the intro of the same row`() = runBlocking {
        val pair = Pairing(this)
        val song = loopItem()
        pair.outgoing.items += song
        pair.outgoing.duration = 60_000L
        pair.engine.setRepeatMode(Player.REPEAT_MODE_ONE)
        try {
            pair.outgoing.position = 58_300L
            assertTrue(pair.engine.startTransition(
                song, 1_500L, 0, startAtRemainingMs = 1_500L, autoMix = true, repeatOne = true
            ))
            awaitCondition { pair.incoming.volume > 0.85f }
            pair.outgoing.playWhenReady = false
            pair.engine.settleForPause()
            assertSame(pair.incoming.player, pair.engine.active)
            assertFalse(pair.incoming.playWhenReady)
            assertEquals(listOf(song), pair.incoming.items)
            assertEquals(Player.REPEAT_MODE_ONE, pair.incoming.mode)
            assertNull(pair.engine.mixing.value)
        } finally { pair.engine.release() }
    }

    /** A queue and advancing playback clock, with no decoder or Android looper. */
    private class ClockPlayer {
        val items = mutableListOf<MediaItem>()
        var index = 0
        var duration = 10_000L
        var mode = Player.REPEAT_MODE_OFF
        var prepares = 0
        var volume = 1f
        var stalled = false
        var state = Player.STATE_READY
        var readyOnPrepare = true
        private var parameters = PlaybackParameters.DEFAULT
        var parameterWrites = 0
        private var storedPosition = 8_000L
        // Fixture/mock construction is not elapsed playback time.
        private var updatedAt: Long? = null
        var playWhenReady = true
            set(value) {
                position = position
                field = value
            }
        var position: Long
            get() {
                val now = System.nanoTime()
                val startedAt = updatedAt ?: now.also { updatedAt = it }
                return storedPosition + if (playWhenReady && state == Player.STATE_READY && !stalled) {
                    ((now - startedAt) / 1_000_000L * parameters.speed).toLong()
                } else 0L
            }
            set(value) { storedPosition = value; updatedAt = System.nanoTime() }

        val player = Proxy.newProxyInstance(
            ExoPlayer::class.java.classLoader, arrayOf(ExoPlayer::class.java),
        ) { _, method, args ->
            when (method.name) {
                "hasNextMediaItem" -> index + 1 < items.size
                "getRepeatMode" -> mode
                "setRepeatMode" -> { mode = args!![0] as Int; null }
                "setPauseAtEndOfMediaItems" -> null
                "getShuffleModeEnabled" -> false
                "getMediaItemCount" -> items.size
                "getCurrentMediaItemIndex" -> index
                "getCurrentMediaItem" -> items.getOrNull(index)
                "getMediaItemAt" -> items[args!![0] as Int]
                "getNextMediaItemIndex" -> if (index + 1 < items.size) index + 1 else -1
                "getDuration" -> duration
                "getCurrentPosition" -> position
                "getPlaybackParameters" -> parameters
                "setPlaybackParameters" -> { parameterWrites++; position = position; parameters = args!![0] as PlaybackParameters; null }
                "getPlaybackState" -> state
                "getPlayerError" -> null
                "isPlaying" -> playWhenReady && state == Player.STATE_READY
                "getPlayWhenReady" -> playWhenReady
                "setPlayWhenReady" -> { playWhenReady = args!![0] as Boolean; null }
                "getVolume" -> volume
                "setVolume" -> { volume = args!![0] as Float; null }
                "setMediaItem" -> {
                    items.clear(); items += args!![0] as MediaItem
                    index = 0; position = args[1] as Long
                    null
                }
                "addMediaItems" -> {
                    @Suppress("UNCHECKED_CAST")
                    if (args!!.size == 1) items.addAll(args[0] as List<MediaItem>)
                    else {
                        val at = args[0] as Int
                        val added = args[1] as List<MediaItem>
                        items.addAll(at, added)
                        if (at <= index) index += added.size
                    }
                    null
                }
                "prepare" -> { prepares++; state = if (readyOnPrepare) Player.STATE_READY else Player.STATE_BUFFERING; null }
                "stop" -> { position = position; state = Player.STATE_IDLE; null }
                "clearMediaItems" -> { items.clear(); index = 0; position = 0; null }
                "getShuffleOrder" -> androidx.media3.exoplayer.source.ShuffleOrder.UnshuffledShuffleOrder(items.size)
                "setShuffleOrder", "setShuffleModeEnabled",
                "addListener", "removeListener", "release" -> null
                else -> error("Unexpected player call: ${method.name}")
            }
        } as ExoPlayer
    }
}
