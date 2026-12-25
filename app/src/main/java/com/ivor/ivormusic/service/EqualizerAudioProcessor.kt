package com.ivor.ivormusic.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.ivor.ivormusic.data.equalizer.EqFilter
import com.ivor.ivormusic.data.equalizer.EqFilterType
import com.ivor.ivormusic.data.equalizer.EqMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** What the processors should be doing, ready to run. Replaced whole, never changed. */
class EqProgram(
    /** Filter gains for the ten bands, already solved ([EqMath.solve]). */
    val bands: FloatArray,
    val headphone: List<EqFilter>,
    val levelDb: Float,
) {
    val isNeutral: Boolean = levelDb == 0f && headphone.isEmpty() && bands.all { it == 0f }

    companion object {
        val OFF = EqProgram(FloatArray(EqMath.BAND_COUNT), emptyList(), 0f)
    }
}

/**
 * Koda's equalizer on 16-bit PCM. One per player, all reading the same
 * [EqProgram], so both sides of a crossfade sound alike.
 *
 * Every change glides: gains move a little each [BLOCK] frames, and a
 * different headphone profile fades out before the next fades in, so dragging
 * the curve, switching off and comparing never click. A peaking or shelf
 * filter at 0 dB passes sound exactly, which is why it can also start and stop
 * without a seam. With nothing to do the buffer is copied through untouched.
 *
 * The level is normally already low enough for the curve (see
 * [EqualizerControl]); the limiter at the end is for the overshoot no response
 * curve can predict, and for a level set by hand.
 */
@UnstableApi
class EqualizerAudioProcessor(private val program: () -> EqProgram) : BaseAudioProcessor() {

    private val bands = FloatArray(EqMath.BAND_COUNT)
    private var headphone: List<EqFilter> = emptyList()
    private var headphoneAmount = 0f
    private var levelDb = 0f
    private var level = 1.0
    /** Nothing has played since a flush: take the sound as it is, there is nothing to glide from. */
    private var fresh = true

    /** Five coefficients per running filter, and which are running. */
    private var coefficients = DoubleArray(0)
    private var filterCount = 0
    /** Two states per filter per channel (transposed direct form II). */
    private var state = DoubleArray(0)
    private var frame = DoubleArray(0)
    private var limiter = 1.0
    private var limiterRelease = 0.0
    private var glide = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // See TransitionFilterAudioProcessor: Media3 drains with an empty buffer.
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining()).order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())
        val target = program()
        val channels = inputAudioFormat.channelCount
        if (channels <= 0 || (target.isNeutral && (fresh || isAtRest()))) {
            fresh = false
            state.fill(0.0)
            output.put(inputBuffer)
            output.flip()
            return
        }
        prepare(channels)
        if (fresh) {
            fresh = false
            snapTo(target)
        }

        var moving = !matches(target)
        while (inputBuffer.remaining() >= 2 * channels) {
            if (moving) moving = step(target)
            val frames = minOf(BLOCK, inputBuffer.remaining() / (2 * channels))
            repeat(frames) { runFrame(inputBuffer, output, channels) }
        }
        while (inputBuffer.hasRemaining()) output.put(inputBuffer.get())
        output.flip()
    }

    private fun runFrame(input: ByteBuffer, output: ByteBuffer, channels: Int) {
        var peak = 0.0
        for (c in 0 until channels) {
            var x = input.short / 32768.0 * level
            var s = c * filterCount * 2
            var k = 0
            repeat(filterCount) {
                val y = coefficients[k] * x + state[s]
                state[s] = coefficients[k + 1] * x - coefficients[k + 3] * y + state[s + 1]
                state[s + 1] = coefficients[k + 2] * x - coefficients[k + 4] * y
                x = y
                s += 2
                k += 5
            }
            frame[c] = x
            val size = abs(x)
            if (size > peak) peak = size
        }
        // All channels together, so a loud side never shifts the image.
        limiter += (1.0 - limiter) * limiterRelease
        if (peak * limiter > CEILING) limiter = CEILING / peak
        for (c in 0 until channels) {
            output.putShort((frame[c] * limiter * 32768.0).toInt().coerceIn(-32768, 32767).toShort())
        }
    }

    private fun prepare(channels: Int) {
        if (frame.size != channels) {
            frame = DoubleArray(channels)
            layOut(headphone, channels)
        }
        val rate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        limiterRelease = 1 - exp(-1.0 / (rate * LIMITER_RELEASE_S))
        glide = (1 - exp(-BLOCK / (rate * GLIDE_S))).toFloat()
    }

    /** Room for the bands and this profile, keeping the bands' own history. */
    private fun layOut(profile: List<EqFilter>, channels: Int) {
        val count = EqMath.BAND_COUNT + profile.size
        val next = DoubleArray(count * 2 * channels)
        if (filterCount > 0 && state.size == filterCount * 2 * channels) {
            for (c in 0 until channels) {
                System.arraycopy(state, c * filterCount * 2, next, c * count * 2, EqMath.BAND_COUNT * 2)
            }
        }
        headphone = profile
        filterCount = count
        state = next
        coefficients = DoubleArray(count * 5)
        recompute()
    }

    private fun isAtRest(): Boolean =
        levelDb == 0f && (headphone.isEmpty() || headphoneAmount == 0f) && bands.all { it == 0f }

    private fun matches(target: EqProgram): Boolean =
        levelDb == target.levelDb && bands.contentEquals(target.bands) && headphone == target.headphone &&
            (target.headphone.isEmpty() || headphoneAmount == 1f)

    private fun snapTo(target: EqProgram) {
        target.bands.copyInto(bands)
        levelDb = target.levelDb
        headphoneAmount = if (target.headphone.isEmpty()) 0f else 1f
        limiter = 1.0
        filterCount = 0
        layOut(target.headphone, frame.size)
    }

    /** One step of the glide. False once there is nowhere left to go. */
    private fun step(target: EqProgram): Boolean {
        for (i in bands.indices) bands[i] = toward(bands[i], target.bands[i], SETTLED_DB)
        levelDb = toward(levelDb, target.levelDb, SETTLED_DB)
        if (headphone == target.headphone) {
            headphoneAmount = if (headphone.isEmpty()) 0f else toward(headphoneAmount, 1f, SETTLED_AMOUNT)
        } else {
            headphoneAmount = toward(headphoneAmount, 0f, SETTLED_AMOUNT)
            if (headphoneAmount == 0f) layOut(target.headphone, frame.size)
        }
        recompute()
        return !matches(target)
    }

    private fun toward(now: Float, target: Float, settled: Float): Float =
        if (abs(target - now) < settled) target else now + (target - now) * glide

    private fun recompute() {
        val rate = inputAudioFormat.sampleRate
        level = 10.0.pow(levelDb / 20.0)
        for (i in bands.indices) {
            EqMath.coefficients(
                EqFilterType.PEAK, EqMath.FREQUENCIES[i], bands[i], EqMath.BAND_Q, rate, coefficients, i * 5
            )
        }
        headphone.forEachIndexed { i, f ->
            EqMath.coefficients(
                f.type, f.frequency, f.gain * headphoneAmount, f.q, rate, coefficients, (bands.size + i) * 5
            )
        }
    }

    override fun onFlush() {
        state.fill(0.0)
        limiter = 1.0
        fresh = true
    }

    override fun onReset() {
        bands.fill(0f)
        headphone = emptyList()
        headphoneAmount = 0f
        levelDb = 0f
        level = 1.0
        filterCount = 0
        coefficients = DoubleArray(0)
        state = DoubleArray(0)
        frame = DoubleArray(0)
        fresh = true
    }

    private companion object {
        /** Frames between steps of a glide: under a millisecond, too short to hear as steps. */
        const val BLOCK = 32
        const val GLIDE_S = 0.03f
        const val SETTLED_DB = 0.02f
        const val SETTLED_AMOUNT = 0.002f
        const val LIMITER_RELEASE_S = 0.12
        const val CEILING = 0.98
    }
}
