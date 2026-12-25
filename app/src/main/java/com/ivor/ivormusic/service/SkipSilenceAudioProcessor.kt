package com.ivor.ivormusic.service

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** [SilenceShortener] as a Media3 processor. Out of the pipeline entirely while disabled. */
@UnstableApi
class SkipSilenceAudioProcessor : BaseAudioProcessor() {

    private var enabled = false
    private var shortener: SilenceShortener? = null
    private var sampleRate = 0
    private var scratch = ShortArray(0)

    /** Takes effect at the next flush, which the sink does right after calling this. */
    fun setEnabled(value: Boolean) {
        enabled = value
    }

    override fun isActive(): Boolean = super.isActive() && enabled

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val samples = inputBuffer.remaining() / 2
        if (scratch.size < samples) scratch = ShortArray(samples)
        inputBuffer.order(ByteOrder.nativeOrder()).asShortBuffer().get(scratch, 0, samples)
        inputBuffer.position(inputBuffer.limit())
        val active = shortener ?: return
        active.push(scratch, samples - samples % inputAudioFormat.channelCount)
        emit(active)
    }

    override fun onQueueEndOfStream() {
        val active = shortener ?: return
        active.drain()
        emit(active)
    }

    override fun onFlush() {
        val format = inputAudioFormat
        shortener = if (isActive && format.channelCount > 0 && format.sampleRate > 0) {
            sampleRate = format.sampleRate
            SilenceShortener(format.sampleRate, format.channelCount)
        } else null
    }

    override fun onReset() {
        enabled = false
        shortener = null
        scratch = ShortArray(0)
    }

    /** How much media [playedUs] of this processor's output covers. */
    fun getMediaDuration(playedUs: Long): Long {
        val active = shortener ?: return playedUs
        val frames = playedUs.toDouble() * sampleRate / C.MICROS_PER_SECOND
        return (active.inputFrameAt(frames) * C.MICROS_PER_SECOND / sampleRate).toLong()
    }

    private fun emit(active: SilenceShortener) {
        val count = active.outputSamples
        if (count == 0) return
        val out = replaceOutputBuffer(count * 2).order(ByteOrder.nativeOrder())
        out.asShortBuffer().put(active.output, 0, count)
        out.position(count * 2)
        out.flip()
        active.clearOutput()
    }
}

/**
 * The video player's processor chain: silence skipping, then Sonic for speed.
 *
 * [scar] Media3's own skipping was tried first (#414) and played badly. It
 * squeezes the gaps between words, ducks the room tone in every pause, and
 * moves the clock on by the skipped time as soon as the audio is processed,
 * ahead of it being heard, so the picture jumped and led the voice. Here the
 * time saved is part of [getMediaDuration], which is asked about the audio
 * playing now, and the sink's own skipped count stays at zero.
 */
@UnstableApi
class VideoAudioProcessorChain : AudioProcessorChain {

    private val skipSilence = SkipSilenceAudioProcessor()
    // After the silence check, which listens to the recording as it is.
    private val equalizer = EqualizerAudioProcessor { EqualizerControl.video }
    private val sonic = SonicAudioProcessor()
    private val all: Array<AudioProcessor> = arrayOf(skipSilence, equalizer, sonic)

    override fun getAudioProcessors(): Array<AudioProcessor> = all

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        sonic.setSpeed(playbackParameters.speed)
        sonic.setPitch(playbackParameters.pitch)
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        skipSilence.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long = skipSilence.getMediaDuration(
        if (sonic.isActive) sonic.getMediaDuration(playoutDuration) else playoutDuration
    )

    override fun getSkippedOutputFrameCount(): Long = 0L
}

/** Media3's renderers with [VideoAudioProcessorChain] in the audio sink. */
@UnstableApi
fun videoRenderersFactory(context: Context): DefaultRenderersFactory =
    object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = SpectrumAudioSink(DefaultAudioSink.Builder(context)
            .also { EqualizerControl.start(context) }
            .setAudioProcessorChain(VideoAudioProcessorChain())
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build())
    }
