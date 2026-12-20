package com.ivor.ivormusic.service.automix

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import com.ivor.ivormusic.data.AudioProfiler
import com.ivor.ivormusic.util.KLog
import com.ivor.ivormusic.util.intOrDefault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

/**
 * A whole song as mono floats at [MixAnalyzer.SAMPLE_RATE], for AutoMix to
 * measure. iOS reads the same: the song's whole file, not windows at its ends,
 * because the planner looks for the best handover up to two and a half
 * minutes before the end and needs the level over the whole song.
 *
 * Network songs are read through the music cache under their song id, so the
 * playing song's bytes come from what playback has already cached and the rest
 * is fetched once, in bounded ranged blocks, and kept there for playback too.
 */
@UnstableApi
internal object MixDecoder {
    private const val TAG = "AutoMix"
    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val MAX_EMPTY_DRAINS = 5

    /** Bytes fetched per read through the cache: one request per block, not per extractor read. */
    private const val BLOCK_BYTES = 512 * 1024

    class Decoded(val samples: FloatArray, val source: String)

    /**
     * Null when the audio could not be read or decoded in [budgetMs], which is
     * a normal outcome: the pair then gets a plain crossfade.
     */
    suspend fun decode(
        context: Context,
        uri: Uri,
        cacheKey: String,
        factory: CacheDataSource.Factory?,
        durationMs: Long,
        budgetMs: Long,
        label: String,
    ): Decoded? = withContext(Dispatchers.Default) {
        val work = currentCoroutineContext()
        val deadline = SystemClock.elapsedRealtime() + budgetMs
        val checkWork = {
            work.ensureActive()
            check(SystemClock.elapsedRealtime() < deadline) { "AutoMix analysis budget exhausted" }
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var source: MediaDataSource? = null
        try {
            val network = uri.scheme == "http" || uri.scheme == "https"
            if (network) {
                val cacheFactory = factory ?: return@withContext null
                val direct = AudioProfiler.CacheBackedDataSource(cacheFactory, uri, cacheKey, checkWork)
                if (direct.size <= 0) {
                    KLog.d(TAG, "analysis $label: stream size unknown")
                    return@withContext null
                }
                source = BlockSource(direct).also { extractor.setDataSource(it) }
            } else {
                extractor.setDataSource(context, uri, emptyMap())
            }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            // YouTube's length is exact; the container's can run long.
            val limitUs = durationMs.takeIf { it > 0 }?.times(1000L)
                ?: runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrNull()
                ?: return@withContext null

            var sampleRate = format.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var channels = format.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val output = Resampler(MixAnalyzer.SAMPLE_RATE, (limitUs / 1_000_000.0 * MixAnalyzer.SAMPLE_RATE).toInt() + 4096)
            output.setInputRate(sampleRate)

            val decoder = MediaCodec.createDecoderByType(mime).also { codec = it }
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var emptyDrains = 0
            var channel = 0
            var mono = 0f
            while (!outputDone) {
                checkWork()
                if (!inputDone) {
                    val index = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = decoder.getInputBuffer(index)
                        buffer?.clear()
                        val size = if (buffer == null) -1 else extractor.readSampleData(buffer, 0)
                        val time = extractor.sampleTime
                        if (size < 0 || time > limitUs) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size, time, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = decoder.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                when {
                    index >= 0 -> {
                        emptyDrains = 0
                        val buffer = decoder.getOutputBuffer(index)
                        if (buffer != null && info.size > 0 && info.presentationTimeUs <= limitUs) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val pcm = buffer.slice().order(ByteOrder.nativeOrder())
                            if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floats = pcm.asFloatBuffer()
                                while (floats.hasRemaining()) {
                                    mono += floats.get()
                                    if (++channel == channels) {
                                        output.add(mono / channels); mono = 0f; channel = 0
                                    }
                                }
                            } else {
                                val shorts = pcm.asShortBuffer()
                                while (shorts.hasRemaining()) {
                                    mono += shorts.get() / 32768f
                                    if (++channel == channels) {
                                        output.add(mono / channels); mono = 0f; channel = 0
                                    }
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val changed = decoder.outputFormat
                        sampleRate = changed.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = changed.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceAtLeast(1)
                        encoding = if (changed.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            changed.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else AudioFormat.ENCODING_PCM_16BIT
                        output.setInputRate(sampleRate)
                        channel = 0
                        mono = 0f
                    }
                    index == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone -> {
                        if (++emptyDrains >= MAX_EMPTY_DRAINS) outputDone = true
                    }
                }
            }
            val samples = output.toArray()
            // A short read would look like a song that ends early, and the
            // planner would hand over in the middle of it.
            val expected = limitUs / 1_000_000.0 * MixAnalyzer.SAMPLE_RATE
            if (samples.size < expected - 2 * MixAnalyzer.SAMPLE_RATE) {
                KLog.d(TAG, "analysis $label: decoded ${samples.size} of ${expected.toInt()} samples, not using it")
                return@withContext null
            }
            Decoded(samples, if (network) "cache" else "file")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.d(TAG, "analysis $label FAILED to decode: ${e.message}")
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { source?.close() }
        }
    }

    /**
     * Box-filter resampling to the analysis rate: each output sample is the
     * mean of the input samples it covers, which is also the low-pass that
     * keeps the halved rate from folding treble back down.
     */
    private class Resampler(private val outputRate: Double, capacity: Int) {
        private var values = FloatArray(capacity.coerceAtLeast(1024))
        private var size = 0
        private var ratio = 2.0
        private var position = 0.0
        private var edge = 2.0
        private var sum = 0f
        private var count = 0
        private var last = 0f

        fun setInputRate(rate: Int) {
            val next = rate / outputRate
            if (next == ratio) return
            // Keep the boundary where it was in time; only the step changes.
            edge = position + (edge - position) / ratio * next
            ratio = next
        }

        fun add(sample: Float) {
            sum += sample
            count++
            position += 1.0
            while (position >= edge) {
                val value = if (count > 0) sum / count else last
                append(value)
                last = value
                sum = 0f
                count = 0
                edge += ratio
            }
        }

        private fun append(value: Float) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = value
        }

        fun toArray(): FloatArray = values.copyOf(size)
    }

    /**
     * Serves the extractor's small reads from one block at a time, so reading
     * a song through the cache is a few dozen bounded requests rather than one
     * per extractor read.
     */
    private class BlockSource(private val upstream: MediaDataSource) : MediaDataSource() {
        private val length = upstream.size
        private val block = ByteArray(BLOCK_BYTES)
        private var blockStart = -1L
        private var blockLength = 0

        override fun getSize(): Long = length

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= length) return -1
            var copied = 0
            while (copied < size) {
                val at = position + copied
                if (at >= length) break
                if (blockStart < 0 || at < blockStart || at >= blockStart + blockLength) {
                    if (!fill(at)) break
                }
                val from = (at - blockStart).toInt()
                val n = minOf(size - copied, blockLength - from)
                System.arraycopy(block, from, buffer, offset + copied, n)
                copied += n
            }
            return if (copied == 0) -1 else copied
        }

        private fun fill(at: Long): Boolean {
            val want = minOf(BLOCK_BYTES.toLong(), length - at).toInt()
            var read = 0
            while (read < want) {
                val n = upstream.readAt(at + read, block, read, want - read)
                if (n <= 0) break
                read += n
            }
            if (read <= 0) return false
            blockStart = at
            blockLength = read
            return true
        }

        override fun close() = upstream.close()
    }
}
