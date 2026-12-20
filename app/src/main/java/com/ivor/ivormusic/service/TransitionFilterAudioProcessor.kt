package com.ivor.ivormusic.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow

/**
 * The effects an AutoMix overlap puts on one track: a reset-safe high-pass,
 * and an echo for the echo-out.
 *
 * The filter is two gentle one-pole stages that remove bass progressively
 * without the resonance and clipping risk of an aggressive DJ-style filter.
 * The echo is a feedback delay whose input closes as it opens: at full amount
 * the track itself is silent and only its repeats are left, dying away.
 *
 * Both amounts are lock-free because playback writes them on the main thread
 * while Media3 consumes PCM on its audio thread. With both at zero the
 * processor is bit-for-bit bypassed.
 */
@UnstableApi
class TransitionFilterAudioProcessor : BaseAudioProcessor() {

    @Volatile private var requestedLowPass = 0f
    private var lowPass = FloatArray(0)
    private var lowPassPole = 0f

    fun setLowPass(amount: Float) {
        requestedLowPass = amount.coerceIn(0f, 1f)
    }

    @Volatile private var requestedSweep = 0f
    @Volatile private var requestedEcho = 0f
    @Volatile private var requestedEchoDelayMs = 0
    private var echoLine = FloatArray(0)
    private var echoIndex = 0
    private var echoFrames = 0
    private var currentEcho = 0f
    private var currentAlpha = 1f
    private var x1 = FloatArray(0)
    private var y1 = FloatArray(0)
    private var x2 = FloatArray(0)
    private var y2 = FloatArray(0)
    private var bypassed = true

    fun setSweep(amount: Float) {
        requestedSweep = amount.coerceIn(0f, 1f)
    }

    // AutoMix's filters, as iOS's mixer channel runs them (TransitionDSP):
    // a 4th-order high-pass (two Butterworth sections) and a 2nd-order
    // low-pass, by cutoff in Hz, the coefficients moved as the cutoff moves.
    @Volatile private var requestedHighPassHz = MIX_HIGH_PASS_OFF
    @Volatile private var requestedLowPassHz = MIX_LOW_PASS_OPEN
    private var highPassOn = false
    private var lowPassOn = false
    private var lastHighPassHz = 0f
    private var lastLowPassHz = 0f
    private var highPassA = arrayOf<Biquad>()
    private var highPassB = arrayOf<Biquad>()
    private var mixLowPass = arrayOf<Biquad>()

    /** At or below 12 Hz the high-pass is off; at or above 19 kHz the low-pass is. */
    fun setMixFilters(highPassHz: Float, lowPassHz: Float) {
        requestedHighPassHz = highPassHz
        requestedLowPassHz = lowPassHz
    }

    fun clearSweep() {
        requestedSweep = 0f
    }

    /**
     * [amount] 0..1: how far the track has been handed over to its own echo.
     * [delayMs] is the repeat time, read when the echo starts.
     */
    fun setEcho(amount: Float, delayMs: Int) {
        requestedEchoDelayMs = delayMs
        requestedEcho = if (delayMs > 0) amount.coerceIn(0f, 1f) else 0f
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        allocateChannels(inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // Media3 pumps EMPTY_BUFFER through the tail of a processing pipeline
        // to drain downstream processors. BaseAudioProcessor initially owns
        // that same singleton as its zero-capacity output buffer, so asking it
        // for a zero-byte replacement and then copying would be a buffer onto
        // itself. There is nothing to consume or emit in this case.
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining()).order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())
        val closing = requestedLowPass
        val sweep = requestedSweep
        val echo = requestedEcho
        updateMixFilters(requestedHighPassHz, requestedLowPassHz)
        if ((sweep <= BYPASS_EPSILON && echo <= BYPASS_EPSILON &&
                currentEcho <= BYPASS_EPSILON && closing <= BYPASS_EPSILON &&
                !highPassOn && !lowPassOn) ||
            inputAudioFormat.channelCount <= 0
        ) {
            if (!bypassed) clearHistory()
            bypassed = true
            output.put(inputBuffer)
            output.flip()
            return
        }
        bypassed = false

        val channels = inputAudioFormat.channelCount
        val frames = inputBuffer.remaining() / (2 * channels)
        // Sweep logarithmically from open to 900 Hz. Interpolate the
        // coefficient within a buffer, never per-channel or per UI step.
        val pole = if (closing > BYPASS_EPSILON) {
            val cutoff = 18_000f * 0.05f.pow(closing)
            exp(-2.0 * PI * cutoff / inputAudioFormat.sampleRate).toFloat()
        } else 0f
        val poleStep = (pole - lowPassPole) / frames.coerceAtLeast(1)
        val filtering = sweep > BYPASS_EPSILON
        val cutoffHz = MIN_CUTOFF_HZ * (MAX_CUTOFF_HZ / MIN_CUTOFF_HZ).pow(sweep)
        val targetAlpha = if (filtering) {
            exp((-2.0 * PI * cutoffHz / inputAudioFormat.sampleRate)).toFloat()
        } else 1f
        val alphaStep = if (frames > 0) (targetAlpha - currentAlpha) / frames else 0f
        if (echo > BYPASS_EPSILON && echoFrames == 0) startEcho(channels)
        val echoStep = if (frames > 0) (echo - currentEcho) / frames else 0f

        var frame = 0
        while (inputBuffer.remaining() >= 2 * channels) {
            lowPassPole += poleStep
            currentAlpha += alphaStep
            currentEcho += echoStep
            val dry = 1f - currentEcho
            for (channel in 0 until channels) {
                val sample = inputBuffer.short / 32768f
                var value = sample
                if (filtering || currentAlpha < 0.9999f) {
                    val first = currentAlpha * (y1[channel] + sample - x1[channel])
                    x1[channel] = sample
                    y1[channel] = first
                    val second = currentAlpha * (y2[channel] + first - x2[channel])
                    x2[channel] = first
                    y2[channel] = second
                    value = second
                }
                if (closing > BYPASS_EPSILON) {
                    value += lowPassPole * (lowPass[channel] - value)
                    lowPass[channel] = value
                }
                if (highPassOn) {
                    value = highPassA[channel].run(value)
                    value = highPassB[channel].run(value)
                }
                if (lowPassOn) value = mixLowPass[channel].run(value)
                if (echoFrames > 0) {
                    val slot = echoIndex * channels + channel
                    val repeat = echoLine[slot]
                    // The line is fed by what is still playing, so as the
                    // track closes the repeats are of its last moments.
                    echoLine[slot] = value * dry * ECHO_SEND + repeat * ECHO_FEEDBACK
                    value = value * dry + repeat
                }
                output.putShort((value.coerceIn(-1f, 0.999969f) * 32768f).toInt().toShort())
            }
            if (echoFrames > 0) echoIndex = (echoIndex + 1) % echoFrames
            frame++
        }
        // Defensive copy for a malformed partial PCM frame.
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    /**
     * Switch the AutoMix filters on or off and move their cutoffs, once per
     * buffer. A high-pass starts from a standstill; a low-pass starts primed,
     * as if it had always been passing the signal, so neither clicks.
     */
    private fun updateMixFilters(highPassHz: Float, lowPassHz: Float) {
        val channels = inputAudioFormat.channelCount
        val sampleRate = inputAudioFormat.sampleRate
        if (channels <= 0 || sampleRate <= 0 || highPassA.size != channels) {
            highPassOn = false
            lowPassOn = false
            return
        }
        val wantsHighPass = highPassHz > MIX_HIGH_PASS_OFF
        if (wantsHighPass && !highPassOn) {
            for (c in 0 until channels) { highPassA[c].reset(); highPassB[c].reset() }
            lastHighPassHz = 0f
        }
        highPassOn = wantsHighPass
        if (wantsHighPass && highPassHz != lastHighPassHz) {
            for (c in 0 until channels) {
                highPassA[c].setHighPass(highPassHz, sampleRate)
                highPassB[c].setHighPass(highPassHz, sampleRate)
            }
            lastHighPassHz = highPassHz
        }
        val wantsLowPass = lowPassHz < MIX_LOW_PASS_OFF
        if (wantsLowPass && !lowPassOn) {
            for (c in 0 until channels) mixLowPass[c].reset(primed = true)
            lastLowPassHz = 0f
        }
        lowPassOn = wantsLowPass
        if (wantsLowPass && lowPassHz != lastLowPassHz) {
            for (c in 0 until channels) mixLowPass[c].setLowPass(lowPassHz, sampleRate)
            lastLowPassHz = lowPassHz
        }
    }

    /**
     * One second-order section (Butterworth, from the Audio EQ Cookbook),
     * direct form I, which stays quiet while its cutoff moves. The same
     * section as iOS's `Biquad` in TransitionDSP.swift.
     */
    private class Biquad {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f
        private var primed = false

        fun reset(primed: Boolean = false) {
            x1 = 0f; x2 = 0f; y1 = 0f; y2 = 0f
            this.primed = primed
        }

        fun setHighPass(frequency: Float, sampleRate: Int) {
            val (cosw, alpha) = terms(frequency, sampleRate)
            val a0 = 1 + alpha
            b0 = (1 + cosw) / 2 / a0; b1 = -(1 + cosw) / a0; b2 = (1 + cosw) / 2 / a0
            a1 = -2 * cosw / a0; a2 = (1 - alpha) / a0
        }

        fun setLowPass(frequency: Float, sampleRate: Int) {
            val (cosw, alpha) = terms(frequency, sampleRate)
            val a0 = 1 + alpha
            b0 = (1 - cosw) / 2 / a0; b1 = (1 - cosw) / a0; b2 = (1 - cosw) / 2 / a0
            a1 = -2 * cosw / a0; a2 = (1 - alpha) / a0
        }

        private fun terms(frequency: Float, sampleRate: Int): Pair<Float, Float> {
            val nyquist = sampleRate / 2f
            val f = frequency.coerceIn(5f, nyquist * 0.95f)
            val w = (2 * PI * f / sampleRate).toFloat()
            return kotlin.math.cos(w) to (kotlin.math.sin(w) / (2 * 0.7071f))
        }

        fun run(x: Float): Float {
            if (primed) {
                primed = false
                x1 = x; x2 = x; y1 = x; y2 = x
            }
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x
            y2 = y1; y1 = y
            return y
        }
    }

    override fun onFlush() = clearHistory()

    override fun onReset() {
        requestedLowPass = 0f
        lowPass = FloatArray(0)
        lowPassPole = 0f
        requestedSweep = 0f
        requestedEcho = 0f
        requestedEchoDelayMs = 0
        echoLine = FloatArray(0)
        echoFrames = 0
        echoIndex = 0
        currentEcho = 0f
        x1 = FloatArray(0); y1 = FloatArray(0)
        x2 = FloatArray(0); y2 = FloatArray(0)
        currentAlpha = 1f
        bypassed = true
        requestedHighPassHz = MIX_HIGH_PASS_OFF
        requestedLowPassHz = MIX_LOW_PASS_OPEN
        highPassOn = false
        lowPassOn = false
        highPassA = arrayOf(); highPassB = arrayOf(); mixLowPass = arrayOf()
    }

    private fun allocateChannels(channels: Int) {
        highPassA = Array(channels) { Biquad() }
        highPassB = Array(channels) { Biquad() }
        mixLowPass = Array(channels) { Biquad() }
        highPassOn = false
        lowPassOn = false
        lowPass = FloatArray(channels)
        lowPassPole = 0f
        x1 = FloatArray(channels); y1 = FloatArray(channels)
        x2 = FloatArray(channels); y2 = FloatArray(channels)
        currentAlpha = 1f
        bypassed = true
    }

    private fun clearHistory() {
        lowPass.fill(0f)
        lowPassPole = 0f
        x1.fill(0f); y1.fill(0f); x2.fill(0f); y2.fill(0f)
        currentAlpha = 1f
        // Switched on again from a standstill (high-pass) or primed (low-pass).
        highPassOn = false
        lowPassOn = false
        // An echo that has been switched off starts from silence next time.
        echoFrames = 0
        echoIndex = 0
        currentEcho = 0f
    }

    private fun startEcho(channels: Int) {
        val frames = (inputAudioFormat.sampleRate.toLong() * requestedEchoDelayMs / 1000L)
            .toInt().coerceIn(1, inputAudioFormat.sampleRate)
        if (echoLine.size < frames * channels) echoLine = FloatArray(frames * channels)
        else echoLine.fill(0f)
        echoFrames = frames
        echoIndex = 0
    }

    private companion object {
        const val BYPASS_EPSILON = 0.001f
        const val MIX_HIGH_PASS_OFF = 12f
        const val MIX_LOW_PASS_OFF = 19_000f
        const val MIX_LOW_PASS_OPEN = 20_000f
        const val MIN_CUTOFF_HZ = 20f
        const val MAX_CUTOFF_HZ = 1_800f
        /** How much of the playing track feeds the echo, and how much of each repeat survives. */
        const val ECHO_SEND = 0.7f
        const val ECHO_FEEDBACK = 0.5f
    }
}
