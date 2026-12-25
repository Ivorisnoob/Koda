package com.ivor.ivormusic.service

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.ivor.ivormusic.util.VisualizerMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos

/**
 * What is coming out of the speaker right now, by frequency, for the editor.
 *
 * Not the player visualizer's tap, which has bands 47 Hz apart at best and
 * measures audio as it goes *into* the output buffer, up to three quarters of
 * a second before it is heard. This keeps the last moments of sound with the
 * time each belongs to, asks the sink what is audible now, and measures there.
 *
 * Transport like `VisualizerBus`: nothing is kept, and with no editor on
 * screen the players do not even copy.
 */
object SongSpectrum {
    private const val SIZE = 4096
    private val watchers = AtomicInteger(0)
    internal val sources = CopyOnWriteArraySet<SpectrumSource>()

    val isActive: Boolean get() = watchers.get() > 0

    fun acquire() { watchers.incrementAndGet() }

    fun release() {
        if (watchers.decrementAndGet() <= 0) sources.forEach { it.clear() }
    }

    private val hann = FloatArray(SIZE) { (0.5 - 0.5 * cos(2.0 * PI * it / (SIZE - 1))).toFloat() }

    /** Reused by one reader; make one per editor. */
    class Reader {
        private val re = FloatArray(SIZE)
        private val im = FloatArray(SIZE)
        private val power = FloatArray(SIZE / 2 + 1)

        /**
         * The energy between each pair of neighbouring [edges] (in Hz) into
         * [out], where 1 is a full-scale tone. False when nothing is audible.
         * Both songs of a crossfade count, at the volume each has.
         */
        fun read(edges: FloatArray, out: FloatArray): Boolean {
            out.fill(0f)
            val playing = sources.filter { it.isAudible() }
            val loudest = playing.maxOfOrNull { it.volume } ?: return false
            if (loudest <= 0f) return false
            var heard = false
            for (source in playing) {
                val rate = source.window(re)
                if (rate <= 0) continue
                heard = true
                val share = (source.volume / loudest).let { it * it }
                for (i in 0 until SIZE) { re[i] *= hann[i]; im[i] = 0f }
                VisualizerMath.fft(re, im)
                // A full-scale tone sums to 1 over the bins the window spreads it across.
                val scale = 1f / (SIZE / 4f * (SIZE / 4f) * 1.5f)
                for (i in power.indices) power[i] = (re[i] * re[i] + im[i] * im[i]) * scale
                for (band in out.indices) {
                    out[band] += share * between(edges[band] * SIZE / rate, edges[band + 1] * SIZE / rate)
                }
            }
            return heard
        }

        /** The energy between two fractional bins; a band thinner than a bin gets its part of it. */
        private fun between(from: Float, to: Float): Float {
            val low = from.coerceIn(0.5f, SIZE / 2f)
            val high = to.coerceIn(low, SIZE / 2f)
            var sum = 0f
            var bin = (low + 0.5f).toInt()
            while (bin - 0.5f < high && bin <= SIZE / 2) {
                val overlap = minOf(high, bin + 0.5f) - maxOf(low, bin - 0.5f)
                if (overlap > 0f) sum += power[bin] * overlap
                bin++
            }
            return sum
        }
    }
}

/** One player's recent sound, mixed to mono, and where in it the listener is. */
internal class SpectrumSource {
    private var ring = FloatArray(0)
    private var written = 0L
    private var endUs = 0L
    private var rate = 0

    @Volatile var volume = 1f
    @Volatile private var playing = false
    @Volatile private var audibleUs = Long.MIN_VALUE
    @Volatile private var audibleAtMs = 0L

    fun setPlaying(now: Boolean) { playing = now }

    fun isAudible(): Boolean = playing && audibleUs != Long.MIN_VALUE &&
        SystemClock.elapsedRealtime() - audibleAtMs < 1_500

    fun heard(positionUs: Long) {
        audibleUs = positionUs
        audibleAtMs = SystemClock.elapsedRealtime()
    }

    @Synchronized
    fun clear() {
        written = 0
        ring = FloatArray(0)
        audibleUs = Long.MIN_VALUE
    }

    @Synchronized
    fun write(buffer: ByteBuffer, startUs: Long, sampleRate: Int, channels: Int, encoding: Int) {
        val bytes = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        if (sampleRate <= 0 || channels <= 0) return
        // A seek or another song's own timeline: what is kept no longer lines up.
        if (rate != sampleRate || kotlin.math.abs(startUs - endUs) > 50_000) written = 0
        rate = sampleRate
        // Longer than any output buffer, plus the window around "now".
        if (ring.size != sampleRate * 2) { ring = FloatArray(sampleRate * 2); written = 0 }
        val input = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frames = input.remaining() / (bytes * channels)
        repeat(frames) {
            var sum = 0f
            repeat(channels) {
                sum += when (encoding) {
                    C.ENCODING_PCM_16BIT -> input.short / 32768f
                    C.ENCODING_PCM_24BIT ->
                        ((input.get().toInt() and 0xFF) or ((input.get().toInt() and 0xFF) shl 8) or (input.get().toInt() shl 16)) / 8388608f
                    C.ENCODING_PCM_32BIT -> input.int / 2147483648f
                    else -> input.float
                }
            }
            ring[(written % ring.size).toInt()] = sum / channels
            written++
        }
        endUs = startUs + frames * 1_000_000L / sampleRate
    }

    /** Fills [out] with the sound centred on what is audible now. The sample rate, or 0 when it is not here. */
    @Synchronized
    fun window(out: FloatArray): Int {
        if (written == 0L || ring.isEmpty()) return 0
        // The sink is asked every few milliseconds; carry on from its last answer in between.
        val since = (SystemClock.elapsedRealtime() - audibleAtMs).coerceIn(0, 60)
        val nowUs = audibleUs + since * 1000
        val end = written - (endUs - nowUs) * rate / 1_000_000 + out.size / 2
        val start = end - out.size
        val oldest = (written - ring.size).coerceAtLeast(0)
        if (end <= oldest || start >= written) return 0
        for (i in out.indices) {
            val at = start + i
            out[i] = if (at in oldest until written) ring[(at % ring.size).toInt()] else 0f
        }
        return rate
    }
}

/** An audio sink that lets [SongSpectrum] follow what it plays. The sound itself passes untouched. */
@UnstableApi
class SpectrumAudioSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    private val source = SpectrumSource()
    private var format: Format? = null
    private var lastTimeUs = Long.MIN_VALUE

    init { SongSpectrum.sources.add(source) }

    override fun configure(config: AudioSink.AudioSinkConfig) {
        super.configure(config)
        format = config.format
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // A buffer the sink had no room for is offered again with the same time.
        if (SongSpectrum.isActive && presentationTimeUs != lastTimeUs) {
            format?.takeIf { it.sampleMimeType == MimeTypes.AUDIO_RAW }?.let {
                source.write(buffer, presentationTimeUs, it.sampleRate, it.channelCount, it.pcmEncoding)
            }
        }
        lastTimeUs = presentationTimeUs
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val position = super.getCurrentPositionUs(sourceEnded)
        if (position != AudioSink.CURRENT_POSITION_NOT_SET && SongSpectrum.isActive) source.heard(position)
        return position
    }

    override fun play() { source.setPlaying(true); super.play() }

    override fun pause() { source.setPlaying(false); super.pause() }

    override fun setVolume(volume: Float) { source.volume = volume; super.setVolume(volume) }

    override fun flush() { source.clear(); lastTimeUs = Long.MIN_VALUE; super.flush() }

    override fun reset() { source.setPlaying(false); source.clear(); super.reset() }

    override fun release() { SongSpectrum.sources.remove(source); super.release() }
}
