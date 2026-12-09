package com.ivor.ivormusic.service.core

/**
 * When a song's play goes to the signed-in account's YouTube history.
 *
 * Counted the way [ListeningLedger] counts the on-device history: wall time
 * while playing, per queue occurrence, from samples of the audible player -
 * never a timer started when the song changed. The timer it replaces (fifteen
 * seconds after the transition, in `PlayerViewModel`) lost a play that was
 * paused at that moment and never came back to it, counted buffering as
 * listening, never reached a song shorter than its wait, and died with the
 * app's screen. Koda for iPhone and Mac counts heard time per play like this
 * (`HeardThreshold`), which is why its history kept up where Android's did not.
 *
 * A play is due once it has been heard for the sync threshold the listener
 * chose, or half the song when that is shorter, so a 20-second track still
 * reaches history. Each occurrence is due at most once; [restart] makes a
 * repeat-one pass a play of its own.
 *
 * Pure: the caller owns the clock, the player and the report.
 */
class AccountPlayCounter {

    private var occurrence: String? = null
    private var lastTick = 0L
    private var wasPlaying = false
    private var heard = 0L
    private var reported = false

    /** Time heard of the occurrence being counted. */
    val heardMs: Long get() = heard

    /**
     * One sample. [occurrence] is the queue occurrence playing now, or null
     * when nothing is; [durationMs] its length when known. True exactly once
     * per occurrence: on the sample that makes it due.
     */
    fun sample(
        occurrence: String?,
        playing: Boolean,
        nowMs: Long,
        thresholdMs: Long,
        durationMs: Long?,
    ): Boolean {
        if (occurrence != this.occurrence) {
            this.occurrence = occurrence
            heard = 0
            reported = false
            wasPlaying = false
            lastTick = nowMs
        }
        if (occurrence == null) return false
        // A long gap is the process frozen, not listening; capped as the ledger caps it.
        if (playing && wasPlaying) heard += (nowMs - lastTick).coerceIn(0, ListeningLedger.MAX_TICK_MS)
        lastTick = nowMs
        wasPlaying = playing
        if (reported || heard < neededMs(thresholdMs, durationMs)) return false
        reported = true
        return true
    }

    /** The same occurrence starts over (repeat-one): the next pass is a new play. */
    fun restart() {
        occurrence = null
        heard = 0
        reported = false
        wasPlaying = false
    }

    companion object {
        /**
         * How long [durationMs] has to be heard: the threshold, or half the song
         * when that is shorter, and never under a second so a skip straight
         * past a song is not a play.
         */
        fun neededMs(thresholdMs: Long, durationMs: Long?): Long {
            val threshold = thresholdMs.coerceAtLeast(MIN_MS)
            val half = durationMs?.takeIf { it > 0 }?.div(2) ?: return threshold
            return minOf(threshold, half.coerceAtLeast(MIN_MS))
        }

        private const val MIN_MS = 1_000L
    }
}
