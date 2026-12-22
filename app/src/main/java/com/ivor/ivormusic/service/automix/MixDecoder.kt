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
 * Reads a song for AutoMix to measure: decoded, mixed down to mono at
 * [MixAnalyzer.SAMPLE_RATE] and handed straight to a [MixMeasurer], which
 * keeps only its measurements, so the samples themselves are never held. iOS
 * reads the whole file, not windows at its ends, because the planner looks for
 * the best handover up to two and a half minutes before the end and needs the
 * level over the whole song; Koda does too for songs up to [LONG_SONG_US].
 *
 * A longer song (a mix, a live set, an album as one video) is read only at its
 * ends: the first [HEAD_US] for the intro and its beat, the last [TAIL_US] for
 * everything the planner looks at before the end. The middle would only cost
 * data and time: no handover happens there.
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

    /** Songs longer than this are read only at their ends. */
    const val LONG_SONG_US = 10 * 60 * 1_000_000L

    /** How much of a long song's opening is read: the intro grid wants its first half minute of music. */
    const val HEAD_US = 3 * 60 * 1_000_000L

    /**
     * How much of a long song's close is read: the planner searches the last
     * 150 s and measures beat grids over the last 170 s of music, with room
     * left for trailing silence after it.
     */
    const val TAIL_US = 5 * 60 * 1_000_000L

    /** Decoded ahead of a range that starts mid-song, so the decoder is settled by the time it counts. */
    private const val PREROLL_US = 1_000_000L

    /**
     * How far short of a long song's close a seek may land and still be read
     * on from there. Further short, the container can't seek (a WebM file with
     * no cue index starts over from the top), and reading on would fetch the
     * whole middle only to run out of budget.
     */
    private const val MAX_SEEK_SHORTFALL_US = 30_000_000L

    class Decoded(val measurer: MixMeasurer, val source: String, val endsOnly: Boolean)

    /** The stretches of a song of [limitUs] that are read, in order. */
    internal fun ranges(limitUs: Long): List<LongRange> =
        if (limitUs <= LONG_SONG_US) listOf(0L..limitUs)
        else listOf(0L..HEAD_US, (limitUs - TAIL_US)..limitUs)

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

            val measurer = MixMeasurer(MixAnalyzer.SAMPLE_RATE)
            val ranges = ranges(limitUs)
            if (ranges.size > 1) {
                KLog.d(TAG, "analysis $label: ${limitUs / 60_000_000} min long, reading only its first " +
                    "${HEAD_US / 60_000_000} and last ${TAIL_US / 60_000_000} min")
            }
            for (range in ranges) {
                if (!decodeRange(extractor, format, mime, range, measurer, checkWork)) {
                    KLog.d(TAG, "analysis $label: could not seek to its last minutes")
                    return@withContext null
                }
                // A short read would look like a song that ends early, and the
                // planner would hand over in the middle of it.
                val expected = range.last / 1_000_000.0 * MixAnalyzer.SAMPLE_RATE
                if (measurer.position < expected - 2 * MixAnalyzer.SAMPLE_RATE) {
                    KLog.d(TAG, "analysis $label: decoded to ${measurer.position} of ${expected.toLong()} samples, not using it")
                    return@withContext null
                }
            }
            Decoded(measurer, if (network) "cache" else "file", endsOnly = ranges.size > 1)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.d(TAG, "analysis $label FAILED to decode: ${e.message}")
            null
        } finally {
            runCatching { extractor.release() }
            runCatching { source?.close() }
        }
    }

    /**
     * Decodes [range] (microseconds into the song) into [measurer], with a
     * decoder of its own so a seek never feeds one decoder two stretches as
     * if they were joined. False when the extractor could not get near the
     * range's start.
     */
    private fun decodeRange(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        range: LongRange,
        measurer: MixMeasurer,
        checkWork: () -> Unit,
    ): Boolean {
        val fromUs = range.first
        val toUs = range.last
        val readFromUs = if (fromUs > 0) {
            val at = (fromUs - PREROLL_US).coerceAtLeast(0)
            extractor.seekTo(at, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val landed = extractor.sampleTime
            if (landed < 0 || landed < at - MAX_SEEK_SHORTFALL_US) return false
            at
        } else 0L
        var sampleRate = format.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
        var channels = format.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        val output = Resampler(MixAnalyzer.SAMPLE_RATE, measurer)
        output.setInputRate(sampleRate)
        // A range from the start is heard from the first sample decoded, as
        // before; one from mid-song waits for its first buffer at or past its
        // start and places it there.
        var placed = fromUs == 0L

        val decoder = MediaCodec.createDecoderByType(mime)
        try {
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
                    // A seek that lands a little short of the range: step
                    // over what comes before it without decoding.
                    while (extractor.sampleTime in 0 until readFromUs) {
                        checkWork()
                        if (!extractor.advance()) break
                    }
                    val index = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = decoder.getInputBuffer(index)
                        buffer?.clear()
                        val size = if (buffer == null) -1 else extractor.readSampleData(buffer, 0)
                        val time = extractor.sampleTime
                        if (size < 0 || time > toUs) {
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
                        val inRange = info.presentationTimeUs <= toUs &&
                            (placed || info.presentationTimeUs >= fromUs)
                        if (buffer != null && info.size > 0 && inRange) {
                            if (!placed) {
                                measurer.skipTo(info.presentationTimeUs / 1_000_000.0)
                                placed = true
                            }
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
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
        }
        return true
    }

    /**
     * Box-filter resampling to the analysis rate: each output sample is the
     * mean of the input samples it covers, which is also the low-pass that
     * keeps the halved rate from folding treble back down.
     */
    private class Resampler(private val outputRate: Double, private val sink: MixMeasurer) {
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
                sink.add(value)
                last = value
                sum = 0f
                count = 0
                edge += ratio
            }
        }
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
