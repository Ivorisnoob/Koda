package com.ivor.ivormusic.service.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountPlayCounterTest {

    /** Samples every 250ms from [from] to [to] (ms, exclusive); how many samples said "report". */
    private fun AccountPlayCounter.run(
        occurrence: String?,
        playing: Boolean,
        from: Long,
        to: Long,
        thresholdMs: Long = 15_000,
        durationMs: Long? = 200_000,
    ): Int {
        var due = 0
        var t = from
        while (t < to) {
            if (sample(occurrence, playing, t, thresholdMs, durationMs)) due++
            t += 250
        }
        return due
    }

    @Test
    fun aSkipBeforeTheThresholdIsNotReported() {
        val counter = AccountPlayCounter()
        assertEquals(0, counter.run("a", true, 0, 14_000))
        assertFalse(counter.sample("b", true, 14_000, 15_000, 200_000))
    }

    @Test
    fun reportsOnceWhenTheThresholdIsHeard() {
        val counter = AccountPlayCounter()
        assertEquals(1, counter.run("a", true, 0, 60_000))
    }

    @Test
    fun aPauseAtTheThresholdOnlyDelaysTheReport() {
        // The old timer checked once, fifteen seconds after the song began:
        // paused then, the play never went to YouTube at all.
        val counter = AccountPlayCounter()
        assertEquals(0, counter.run("a", true, 0, 10_000))
        assertEquals(0, counter.run("a", false, 10_000, 120_000))
        assertEquals(1, counter.run("a", true, 120_000, 130_000))
    }

    @Test
    fun bufferingAndPausesAreNotListening() {
        val counter = AccountPlayCounter()
        counter.run("a", true, 0, 5_000)
        counter.run("a", false, 5_000, 60_000)
        assertTrue(counter.heardMs < 6_000)
    }

    @Test
    fun aShorterThresholdReportsSooner() {
        val counter = AccountPlayCounter()
        assertEquals(0, counter.run("a", true, 0, 2_750, thresholdMs = 3_000))
        assertEquals(1, counter.run("a", true, 2_750, 4_000, thresholdMs = 3_000))
    }

    @Test
    fun aSongShorterThanTwiceTheThresholdCountsAfterHalfOfIt() {
        // A 20-second track ends before fifteen seconds of a later sample; half of it is enough.
        val counter = AccountPlayCounter()
        assertEquals(1, counter.run("a", true, 0, 11_000, durationMs = 20_000))
        assertEquals(10_000, AccountPlayCounter.neededMs(15_000, 20_000))
    }

    @Test
    fun neededTimeFallsBackToTheThresholdAndNeverDropsUnderASecond() {
        assertEquals(15_000, AccountPlayCounter.neededMs(15_000, null))
        assertEquals(15_000, AccountPlayCounter.neededMs(15_000, 0))
        assertEquals(1_000, AccountPlayCounter.neededMs(15_000, 1_000))
        assertEquals(3_000, AccountPlayCounter.neededMs(3_000, 200_000))
    }

    @Test
    fun eachOccurrenceIsItsOwnPlay() {
        val counter = AccountPlayCounter()
        assertEquals(1, counter.run("a", true, 0, 20_000))
        assertEquals(1, counter.run("b", true, 20_000, 40_000))
        // The same song again later in the queue is another occurrence.
        assertEquals(1, counter.run("c", true, 40_000, 60_000))
    }

    @Test
    fun repeatOneIsANewPlayEachTimeRound() {
        val counter = AccountPlayCounter()
        assertEquals(1, counter.run("a", true, 0, 20_000))
        counter.restart()
        assertEquals(1, counter.run("a", true, 20_000, 40_000))
    }

    @Test
    fun aFrozenProcessAddsNoListening() {
        val counter = AccountPlayCounter()
        counter.sample("a", true, 0, 15_000, 200_000)
        // Suspended for a minute between two samples that both say playing.
        assertFalse(counter.sample("a", true, 60_000, 15_000, 200_000))
        assertTrue(counter.heardMs <= ListeningLedger.MAX_TICK_MS)
    }

    @Test
    fun nothingPlayingIsNeverDue() {
        val counter = AccountPlayCounter()
        assertEquals(0, counter.run(null, true, 0, 60_000))
    }
}
