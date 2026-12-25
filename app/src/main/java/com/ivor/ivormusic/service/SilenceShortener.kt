package com.ivor.ivormusic.service

import kotlin.math.abs

/**
 * Hurries 16-bit PCM through its quiet stretches.
 *
 * The start and the end of a pause play as they are, so the gaps between words
 * keep their rhythm and a soft first syllable is never clipped. What lies
 * between runs at [SPEED]: of every [CHUNK_MS] one [KEEP_MS] slice is kept,
 * faded from the chunk's opening into its close, so each slice carries on
 * exactly where the next one starts and room tone passes without a click or a
 * dip in volume.
 *
 * [inputFrameAt] says which input frame an output frame came from. The
 * player's clock is read through it, which is what lets the picture run fast
 * through a pause in step with what is being heard.
 */
class SilenceShortener(sampleRate: Int, private val channels: Int) {

    private val holdFrames = sampleRate * HOLD_MS / 1000
    private val tailFrames = sampleRate * TAIL_MS / 1000
    private val keepFrames = maxOf(1, sampleRate * KEEP_MS / 1000)
    private val chunkFrames = keepFrames * SPEED

    private val pending = ShortArray((tailFrames + chunkFrames) * channels)
    private var pendingFrames = 0
    private var quietFrames = 0

    var output = ShortArray(0)
        private set
    var outputSamples = 0
        private set

    private var framesOut = 0L
    private var framesIn = 0L

    // The two ends of every hurried stretch, as output frame and input frame.
    private var pointsOut = LongArray(64)
    private var pointsIn = LongArray(64)
    private var points = 0

    /** Takes the first [count] samples of [samples], which must be whole frames. */
    fun push(samples: ShortArray, count: Int) {
        reserve(count + pending.size)
        var at = 0
        while (at < count) {
            if (isLoud(samples, at)) {
                releasePending()
                quietFrames = 0
                emit(samples, at, 1)
            } else if (quietFrames < holdFrames) {
                quietFrames++
                emit(samples, at, 1)
            } else {
                samples.copyInto(pending, pendingFrames * channels, at, at + channels)
                pendingFrames++
                if (pendingFrames == tailFrames + chunkFrames) hurryOneChunk()
            }
            at += channels
        }
    }

    /** Hands over what was being held back, at the end of the stream. */
    fun drain() {
        reserve(pending.size)
        releasePending()
    }

    fun clearOutput() {
        outputSamples = 0
    }

    /** The input frame heard at [outputFrame]; one to one outside the hurried stretches. */
    fun inputFrameAt(outputFrame: Double): Double {
        var low = 0
        var high = points
        while (low < high) {
            val middle = (low + high) / 2
            if (pointsOut[middle] <= outputFrame) low = middle + 1 else high = middle
        }
        val before = low - 1
        if (before < 0) return outputFrame
        val since = outputFrame - pointsOut[before]
        if (before == points - 1) return pointsIn[before] + since
        val rate = (pointsIn[before + 1] - pointsIn[before]).toDouble() / (pointsOut[before + 1] - pointsOut[before])
        return pointsIn[before] + since * rate
    }

    private fun isLoud(samples: ShortArray, at: Int): Boolean {
        for (channel in 0 until channels) {
            if (abs(samples[at + channel].toInt()) >= QUIET_LEVEL) return true
        }
        return false
    }

    private fun releasePending() {
        if (pendingFrames == 0) return
        emit(pending, 0, pendingFrames)
        pendingFrames = 0
    }

    private fun emit(from: ShortArray, at: Int, frames: Int) {
        from.copyInto(output, outputSamples, at, at + frames * channels)
        outputSamples += frames * channels
        framesOut += frames
        framesIn += frames
    }

    private fun hurryOneChunk() {
        val close = (chunkFrames - keepFrames) * channels
        for (frame in 0 until keepFrames) {
            val share = frame.toFloat() / keepFrames
            for (channel in 0 until channels) {
                val i = frame * channels + channel
                output[outputSamples++] = (pending[i] * (1 - share) + pending[close + i] * share).toInt().toShort()
            }
        }
        // A chunk following straight on from another only moves its end along.
        if (points > 0 && pointsOut[points - 1] == framesOut) points-- else addPoint()
        framesOut += keepFrames
        framesIn += chunkFrames
        addPoint()
        pending.copyInto(pending, 0, chunkFrames * channels, pendingFrames * channels)
        pendingFrames -= chunkFrames
    }

    private fun addPoint() {
        if (points == pointsOut.size) {
            pointsOut = pointsOut.copyOf(points * 2)
            pointsIn = pointsIn.copyOf(points * 2)
        }
        pointsOut[points] = framesOut
        pointsIn[points] = framesIn
        points++
    }

    private fun reserve(extra: Int) {
        if (output.size < outputSamples + extra) output = output.copyOf(outputSamples + extra)
    }

    companion object {
        /** Peak level, of 32767, under which a frame counts as quiet: about -30 dB. */
        const val QUIET_LEVEL = 1024
        const val HOLD_MS = 150
        const val TAIL_MS = 100
        const val KEEP_MS = 20
        /** Fast enough to save the time, slow enough for a phone to decode the picture at. */
        const val SPEED = 4
        const val CHUNK_MS = KEEP_MS * SPEED
    }
}
