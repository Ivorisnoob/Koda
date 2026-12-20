package com.ivor.ivormusic.data

import com.ivor.ivormusic.util.KLog
import com.ivor.ivormusic.util.intOrDefault

import android.media.MediaCodec
import android.media.AudioFormat
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.content.Context
import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Measures the shape of a track's audio: where it starts, how it ends, and
 * whether it ends at all or runs straight into the next thing.
 *
 * **Only the ends are decoded.** Answering every question in [AudioProfile]
 * needs the first few seconds and the last few, so the extractor seeks rather
 * than walking the file: roughly twenty seconds of audio per track instead of
 * four minutes, which is the difference between this being a background detail
 * and being something the user notices.
 *
 * **The input is the playback cache, not a file.** Media3's `SimpleCache` has
 * no path to hand `MediaExtractor`, so [CacheBackedDataSource] adapts a
 * `CacheDataSource` to the `MediaDataSource` interface, which takes ranged
 * reads and is exactly what a seeking extractor wants. Nothing is downloaded
 * here on metered networks; the service admits uncached analysis only on an
 * unmetered connection. Missing or incomplete measurements remain unknown.
 */
@UnstableApi
object AudioProfiler {

    private const val TAG = "AudioProfiler"

    /** How much of each end to decode. */
    private const val HEAD_WINDOW_US = 15_000_000L
    private const val TAIL_WINDOW_US = 20_000_000L

    /** Loudness only, over the half minute before the tail, to find where an ending starts. */
    private const val STRUCTURE_WINDOW_US = 30_000_000L
    private const val MIN_STRUCTURE_WINDOW_US = 5_000_000L

    /** What the structure pass may spend, and what it must leave of the whole budget. */
    private const val STRUCTURE_BUDGET_MS = 6_000L
    private const val STRUCTURE_RESERVE_MS = 2_000L

    /** Envelope resolution. Fine enough to see a fade, coarse enough to be cheap. */
    private const val WINDOW_MS = 20

    /**
     * Below this RMS (of full scale) counts as silence. Chosen well above the
     * noise floor of a lossy encode, which is never digitally silent.
     */
    private const val SILENCE_RMS = 0.002f

    /**
     * A track still above this fraction of its own loud level at the very end
     * did not finish - it was cut into whatever followed.
     */
    private const val ABRUPT_END_RATIO = 0.25f

    /** Give up rather than block a transition that is seconds away. */
    private const val DECODE_TIMEOUT_US = 10_000L

    /**
     * @param uri the resolved stream URI, needed so an uncached read could fall
     *   through to it; [cacheKey] is what the cache is actually keyed by.
     * @return null when the audio could not be read or decoded, which is a
     *   normal outcome and not an error worth surfacing.
     */
    suspend fun profile(
        songId: String,
        context: Context,
        uri: android.net.Uri,
        cacheKey: String,
        factory: CacheDataSource.Factory?,
        durationMs: Long,
        budgetMs: Long = 30_000L,
    ): AudioProfile? = withContext(Dispatchers.Default) {
        if (durationMs <= 0) return@withContext null
        val analysisContext = currentCoroutineContext()
        val deadlineMs = SystemClock.elapsedRealtime() + budgetMs
        val checkWork = {
            analysisContext.ensureActive()
            check(SystemClock.elapsedRealtime() < deadlineMs) { "Audio analysis budget exhausted" }
        }
        var extractor: MediaExtractor? = null
        var source: CacheBackedDataSource? = null
        try {
            extractor = MediaExtractor()
            if (uri.scheme == "http" || uri.scheme == "https") {
                val cacheFactory = factory ?: return@withContext null
                source = CacheBackedDataSource(cacheFactory, uri, cacheKey, checkWork)
                if (source.getSize() <= 0) {
                    KLog.d(TAG, "No profile for $songId: stream size unknown")
                    return@withContext null
                }
                extractor.setDataSource(source)
            } else {
                extractor.setDataSource(context, uri, emptyMap())
            }

            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i)
                    .getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: return@withContext null

            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val measuredDurationMs = runCatching {
                format.getLong(MediaFormat.KEY_DURATION) / 1000L
            }.getOrNull()?.takeIf { it > 0L } ?: durationMs

            val headWindowUs = minOf(HEAD_WINDOW_US, measuredDurationMs * 1000L)
            val tailWindowUs = minOf(TAIL_WINDOW_US, measuredDurationMs * 1000L)
            val head = decodeAudio(extractor, format, 0L, headWindowUs, checkWork)
            val tailStartUs = ((measuredDurationMs * 1000L) - TAIL_WINDOW_US).coerceAtLeast(0L)
            val tail = decodeAudio(extractor, format, tailStartUs, tailWindowUs, checkWork)

            // A timeout or truncated read can leave plausible-looking samples.
            // Never persist those as the true opening/ending of the recording.
            if (!head.complete || !tail.complete) {
                KLog.d(
                    TAG,
                    "No profile for $songId: incomplete decode " +
                        "head=${head.complete}(${head.samples.size}) " +
                        "tail=${tail.complete}(${tail.samples.size})"
                )
                return@withContext null
            }

            val rhythm = analyseRhythm(head)
            val outroRhythm = analyseRhythm(tail)
            val tailStartMs = tailStartUs / 1000L
            val outroDownbeatLeadMs = lastDownbeatLead(
                rhythm = outroRhythm,
                windowStartMs = tailStartMs,
                durationMs = measuredDurationMs,
            )
            val outroBeatLeadMs = lastDownbeatLead(
                rhythm = outroRhythm,
                windowStartMs = tailStartMs,
                durationMs = measuredDurationMs,
                beatsPerGrid = 1,
            )
            val measuredSilenceMs = measuredTailSilenceMs(tail.envelope)
                .coerceAtMost(tailWindowUs / 1000L)
            val trailingSilenceMs = if (tailWindowUs == TAIL_WINDOW_US &&
                measuredSilenceMs >= TAIL_WINDOW_US / 1000L - 50L
            ) {
                // Extend only a wholly silent tail. A quiet final half-second
                // says nothing about the music in the preceding twenty seconds.
                probeTrailingSilence(extractor, format, measuredDurationMs, checkWork)
            } else {
                measuredSilenceMs
            }
            val key = analyseKey(head.samples, head.sampleRate)
            val outroKey = analyseKey(tail.samples, tail.sampleRate, fromEnd = true)
            checkWork()

            // Where the ending starts can be further back than the tail
            // window: a song often drops into its outro half a minute out.
            // The stretch before the tail is decoded for its loudness alone,
            // and only the ending's start is read from it - tempo, key and
            // silence still come from the tail, where they are measured
            // without a long window's drift.
            //
            // Last, and on a budget of its own. [scar October 2026] It first
            // ran before the rest, against the profile's whole budget: that
            // stretch is rarely cached, fetching it on a slow connection used
            // the budget up, and the song ended with no profile at all - so
            // every mix fell back to a plain fade. Everything above is already
            // measured; this can only add to it, and an attempt that runs out
            // of time is dropped and the ending looked for in the tail.
            val structureUs = minOf(STRUCTURE_WINDOW_US, tailStartUs)
            val structureDeadlineMs = minOf(
                deadlineMs - STRUCTURE_RESERVE_MS,
                SystemClock.elapsedRealtime() + STRUCTURE_BUDGET_MS,
            )
            val structure = if (structureUs >= MIN_STRUCTURE_WINDOW_US &&
                SystemClock.elapsedRealtime() < structureDeadlineMs
            ) {
                val checkStructure = {
                    analysisContext.ensureActive()
                    check(SystemClock.elapsedRealtime() < structureDeadlineMs) { "Structure budget exhausted" }
                }
                try {
                    decodeAudio(extractor, format, tailStartUs - structureUs, structureUs, checkStructure)
                        .takeIf { it.complete }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            } else null
            val rawOutroLead = outroLead(
                if (structure != null) structure.envelope + tail.envelope else tail.envelope
            )
            val phrase = analysePhraseBoundary(
                rawOutroLeadMs = rawOutroLead,
                durationMs = measuredDurationMs,
                rhythm = outroRhythm,
                gridOriginMs = tailStartMs + outroRhythm.downbeatOffsetMs,
            )

            AudioProfile(
                songId = songId,
                durationMs = measuredDurationMs,
                leadInSilenceMs = leadInSilence(head.envelope),
                tailFadeMs = maxOf(
                    tailFadeLength(tail.envelope),
                    sustainedFadeMs(tail.envelope, WINDOW_MS, SILENCE_RMS)
                ),
                endsAbruptly = endsAbruptly(tail.envelope),
                outroLeadMs = rawOutroLead,
                bpm = rhythm.bpm,
                tempoConfidence = rhythm.confidence,
                beatOffsetMs = rhythm.beatOffsetMs,
                downbeatOffsetMs = rhythm.downbeatOffsetMs,
                downbeatConfidence = rhythm.barConfidence,
                outroBpm = outroRhythm.bpm,
                outroTempoConfidence = outroRhythm.confidence,
                outroDownbeatLeadMs = outroDownbeatLeadMs,
                outroBeatLeadMs = outroBeatLeadMs,
                outroDownbeatConfidence = outroRhythm.barConfidence,
                phraseOutroLeadMs = phrase.first,
                phraseConfidence = phrase.second,
                keyPitchClass = key.pitchClass,
                keyMode = key.mode,
                keyConfidence = key.confidence,
                outroKeyPitchClass = outroKey.pitchClass,
                outroKeyMode = outroKey.mode,
                outroKeyConfidence = outroKey.confidence,
                trailingSilenceMs = trailingSilenceMs,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.d(TAG, "No profile for $songId: ${e.message}")
            null
        } finally {
            runCatching { extractor?.release() }
            runCatching { source?.close() }
        }
    }

    /**
     * Decode [windowUs] from [fromUs] into a per-window RMS envelope.
     *
     * Synchronous `MediaCodec`, because this is a short one-shot job on a
     * background dispatcher and the async callback API buys nothing here.
     */
    private fun decodeAudio(
        extractor: MediaExtractor,
        format: MediaFormat,
        fromUs: Long,
        windowUs: Long,
        checkWork: () -> Unit,
    ): DecodedAudio {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return DecodedAudio.EMPTY
        val codec = runCatching { MediaCodec.createDecoderByType(mime) }.getOrNull()
            ?: return DecodedAudio.EMPTY

        val envelope = ArrayList<Float>(512)
        var sampleRate = format.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44_100)
        var channels = format.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceAtLeast(1)
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        val mono = FloatCollector((sampleRate * (windowUs / 1_000_000L)).toInt())
        var firstAcceptedPresentationUs = Long.MIN_VALUE
        var failed = false
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEnd = false
            var sawOutputEnd = false
            var emptyDrains = 0
            var samplesPerWindow = (sampleRate * channels * WINDOW_MS / 1000).coerceAtLeast(1)
            val decodeDeadlineMs = SystemClock.elapsedRealtime() + DECODE_BUDGET_MS

            var acc = 0.0
            var accCount = 0
            var channelIndex = 0
            var monoAcc = 0f

            fun collect(sample: Float) {
                acc += (sample * sample).toDouble()
                accCount++
                monoAcc += sample
                channelIndex++
                if (channelIndex == channels) {
                    mono.add(monoAcc / channels)
                    channelIndex = 0
                    monoAcc = 0f
                }
                if (accCount >= samplesPerWindow) {
                    envelope.add(sqrt(acc / accCount).toFloat())
                    acc = 0.0
                    accCount = 0
                }
            }

            while (!sawOutputEnd && SystemClock.elapsedRealtime() < decodeDeadlineMs) {
                checkWork()
                if (!sawInputEnd) {
                    val inIndex = codec.dequeueInputBuffer(DECODE_TIMEOUT_US)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)
                        inBuffer?.clear()
                        val size = if (inBuffer == null) -1 else extractor.readSampleData(inBuffer, 0)
                        val presentationUs = extractor.sampleTime
                        if (size < 0 || presentationUs > fromUs + windowUs) {
                            codec.queueInputBuffer(
                                inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEnd = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, presentationUs, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, DECODE_TIMEOUT_US)
                if (outIndex >= 0) {
                    emptyDrains = 0
                    val outBuffer = codec.getOutputBuffer(outIndex)
                    if (outBuffer != null && bufferInfo.size > 0 &&
                        bufferInfo.presentationTimeUs >= fromUs
                    ) {
                        if (firstAcceptedPresentationUs == Long.MIN_VALUE) {
                            firstAcceptedPresentationUs = bufferInfo.presentationTimeUs
                        }
                        outBuffer.position(bufferInfo.offset)
                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        val pcm = outBuffer.slice().order(ByteOrder.nativeOrder())
                        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                            val floats = pcm.asFloatBuffer()
                            while (floats.hasRemaining()) {
                                collect(floats.get().coerceIn(-1f, 1f))
                            }
                        } else {
                            val shorts = pcm.asShortBuffer()
                            while (shorts.hasRemaining()) {
                                collect(shorts.get() / 32768f)
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEnd = true
                    }
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val output = codec.outputFormat
                    sampleRate = output.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                    channels = output.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        .coerceAtLeast(1)
                    pcmEncoding = if (output.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        output.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    } else {
                        AudioFormat.ENCODING_PCM_16BIT
                    }
                    samplesPerWindow = (sampleRate * channels * WINDOW_MS / 1000)
                        .coerceAtLeast(1)
                } else if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER && sawInputEnd) {
                    // Some decoders return TRY_AGAIN while delayed output is
                    // still pending. A small drain grace avoids truncating the
                    // final PCM buffer and corrupting the tail measurements.
                    emptyDrains++
                    if (emptyDrains >= MAX_EMPTY_DRAINS) sawOutputEnd = true
                }
            }
            if (accCount > 0) envelope.add(sqrt(acc / accCount).toFloat())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
            KLog.d(TAG, "Decode window failed: ${e.message}")
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
        val firstPresentationUs = if (firstAcceptedPresentationUs == Long.MIN_VALUE) {
            fromUs
        } else {
            firstAcceptedPresentationUs
        }
        val samples = mono.toArray()
        val decodedEndUs = firstPresentationUs + samples.size.toLong() * 1_000_000L / sampleRate
        return DecodedAudio(
            envelope = envelope.toFloatArray(),
            samples = samples,
            sampleRate = sampleRate,
            startOffsetMs = ((firstPresentationUs - fromUs) / 1000L).coerceAtLeast(0L),
            complete = !failed && samples.isNotEmpty() &&
                firstPresentationUs <= fromUs + 50_000L &&
                decodedEndUs >= fromUs + windowUs - 50_000L,
        )
    }

    /** Tempo and phase from spectral transients plus broad energy changes. */
    internal fun analyseRhythm(audio: DecodedAudio): RhythmAnalysis {
        val envelope = audio.envelope
        if (envelope.size < 180) return RhythmAnalysis.NONE
        val onset = onsetStrength(audio)
        val mean = onset.average().toFloat()
        if (mean <= 0.0001f) return RhythmAnalysis.NONE
        for (i in onset.indices) onset[i] = (onset[i] - mean * 0.35f).coerceAtLeast(0f)

        val minLag = (60_000f / (MAX_BPM * WINDOW_MS)).roundToInt()
        val maxLag = (60_000f / (MIN_BPM * WINDOW_MS)).roundToInt()
        val scores = DoubleArray(maxLag + 1)
        for (lag in minLag..maxLag) {
            var dot = 0.0
            var left = 0.0
            var right = 0.0
            for (i in lag until onset.size) {
                val a = onset[i].toDouble()
                val b = onset[i - lag].toDouble()
                dot += a * b
                left += a * a
                right += b * b
            }
            val correlation = if (left > 0 && right > 0) dot / sqrt(left * right) else 0.0
            // Prefer the faster member of common half/double-time ambiguity,
            // but only very slightly; evidence remains the deciding factor.
            scores[lag] = correlation * (1.0 + (maxLag - lag) * 0.001)
        }
        val bestLag = (minLag..maxLag).maxByOrNull { scores[it] } ?: return RhythmAnalysis.NONE
        val best = scores[bestLag]
        val second = (minLag..maxLag)
            .filter { kotlin.math.abs(it - bestLag) > 2 }
            .maxOfOrNull { scores[it] } ?: 0.0
        if (bestLag == 0) return RhythmAnalysis.NONE
        // Broadly correlated noise is not a beat. Demand a distinct periodic
        // peak above the other lags before trusting the tempo estimate.
        val baseline = (minLag..maxLag).map { scores[it] }.sorted().let { it[it.size / 2] }
        val prominence = ((best - baseline) / 0.25).coerceIn(0.0, 1.0)
        val confidence = (((best - second) * 2.5 + best * 0.55) * prominence)
            .toFloat().coerceIn(0f, 1f)
        if (confidence < MIN_TEMPO_CONFIDENCE_TO_STORE) return RhythmAnalysis.NONE

        var beatPhase = 0
        var beatScore = -1.0
        for (phase in 0 until bestLag) {
            var score = 0.0
            var i = phase
            while (i < onset.size) {
                score += onset[i]
                i += bestLag
            }
            if (score > beatScore) { beatScore = score; beatPhase = phase }
        }

        // Of four consecutive beat phases, call the strongest accent the bar
        // downbeat. This is deliberately ignored downstream at low confidence.
        var downbeatBeat = 0
        var downbeatScore = -1.0
        val accents = DoubleArray(4)
        for (candidate in 0..3) {
            var score = 0.0
            var beat = candidate
            var count = 0
            while (beatPhase + beat * bestLag < onset.size) {
                score += onset[beatPhase + beat * bestLag]
                count++
                beat += 4
            }
            score /= count.coerceAtLeast(1)
            accents[candidate] = score
            if (score > downbeatScore) { downbeatScore = score; downbeatBeat = candidate }
        }
        val left = scores.getOrElse(bestLag - 1) { best }
        val right = scores.getOrElse(bestLag + 1) { best }
        val denominator = left - 2.0 * best + right
        val fractional = if (kotlin.math.abs(denominator) > 1e-9) {
            (0.5 * (left - right) / denominator).coerceIn(-0.5, 0.5)
        } else 0.0
        val refinedLag = bestLag + fractional
        val otherAccent = accents.filterIndexed { i, _ -> i != downbeatBeat }.max()
        val barConfidence = (confidence * ((downbeatScore - otherAccent) /
            downbeatScore.coerceAtLeast(1e-7)).coerceIn(0.0, 1.0)).toFloat()
        return RhythmAnalysis(
            bpm = (60_000.0 / ((bestLag + fractional) * WINDOW_MS)).toFloat(),
            confidence = confidence,
            barConfidence = barConfidence,
            beatOffsetMs = audio.startOffsetMs + beatPhase.toLong() * WINDOW_MS,
            downbeatOffsetMs = audio.startOffsetMs +
                ((beatPhase + downbeatBeat * refinedLag) * WINDOW_MS).toLong(),
        )
    }

    /**
     * Percussive attacks change the spectrum even when total loudness barely
     * moves. Spectral flux therefore carries most of the onset score, while a
     * smaller RMS derivative keeps soft broadband attacks visible.
     */
    private fun onsetStrength(audio: DecodedAudio): FloatArray {
        val energy = FloatArray(audio.envelope.size)
        for (i in 2 until audio.envelope.size) {
            val local = (audio.envelope[i - 1] + audio.envelope[i - 2]) * 0.5f
            energy[i] = (audio.envelope[i] - local).coerceAtLeast(0f)
        }
        normaliseOnsets(energy)

        val flux = spectralFlux(audio.samples, audio.sampleRate, audio.envelope.size)
        if (flux.none { it > 0f }) return energy
        normaliseOnsets(flux)
        return FloatArray(audio.envelope.size) { index ->
            flux.getOrElse(index) { 0f } * 0.78f + energy[index] * 0.22f
        }
    }

    private fun normaliseOnsets(values: FloatArray) {
        val positive = values.filter { it > 0f }
        if (positive.isEmpty()) return
        val scale = positive.average().toFloat().coerceAtLeast(1e-7f)
        for (i in values.indices) values[i] /= scale
    }

    private fun spectralFlux(
        samples: FloatArray,
        sampleRate: Int,
        outputSize: Int,
    ): FloatArray {
        if (sampleRate <= 0 || samples.size < TRANSIENT_FFT_SIZE) return FloatArray(outputSize)
        val hop = (sampleRate * WINDOW_MS / 1000).coerceAtLeast(1)
        val real = DoubleArray(TRANSIENT_FFT_SIZE)
        val imag = DoubleArray(TRANSIENT_FFT_SIZE)
        val previous = DoubleArray(TRANSIENT_FFT_SIZE / 2)
        val result = FloatArray(outputSize)
        val firstBin = (60.0 * TRANSIENT_FFT_SIZE / sampleRate).roundToInt().coerceAtLeast(1)
        val lastBin = (8_000.0 * TRANSIENT_FFT_SIZE / sampleRate).roundToInt()
            .coerceAtMost(TRANSIENT_FFT_SIZE / 2 - 1)
        var offset = 0
        var frame = 0
        while (offset + TRANSIENT_FFT_SIZE <= samples.size && frame < outputSize) {
            for (i in 0 until TRANSIENT_FFT_SIZE) {
                val window = 0.5 - 0.5 * cos(2.0 * PI * i / (TRANSIENT_FFT_SIZE - 1))
                real[i] = samples[offset + i] * window
                imag[i] = 0.0
            }
            fft(real, imag)
            var change = 0.0
            for (bin in firstBin..lastBin) {
                val magnitude = ln(
                    1.0 + sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
                )
                change += (magnitude - previous[bin]).coerceAtLeast(0.0)
                previous[bin] = magnitude
            }
            // The first spectrum has no predecessor and is not an onset.
            if (frame > 0) result[frame] = (change / (lastBin - firstBin + 1)).toFloat()
            offset += hop
            frame++
        }
        return result
    }

    /** Snap a measured energy boundary to the nearest bar line. */
    private fun analysePhraseBoundary(
        rawOutroLeadMs: Long,
        durationMs: Long,
        rhythm: RhythmAnalysis,
        gridOriginMs: Long,
    ): Pair<Long, Float> {
        val bpm = rhythm.bpm ?: return 0L to 0f
        if (rawOutroLeadMs <= 0 || rhythm.barConfidence < MIN_GRID_CONFIDENCE) return 0L to 0f
        val barMs = 4.0 * 60_000.0 / bpm
        val rawPosition = durationMs - rawOutroLeadMs
        val bars = ((rawPosition - gridOriginMs) / barMs).roundToInt()
        val snappedPosition = gridOriginMs + (bars * barMs).toLong()
        val distance = kotlin.math.abs(snappedPosition - rawPosition)
        if (distance > barMs * 0.32) return 0L to 0f
        val lead = (durationMs - snappedPosition).coerceAtLeast(0L)
        val proximity = (1.0 - distance / (barMs * 0.32)).toFloat().coerceIn(0f, 1f)
        return lead to (rhythm.barConfidence * (0.65f + 0.35f * proximity)).coerceIn(0f, 1f)
    }

    private fun lastDownbeatLead(
        rhythm: RhythmAnalysis,
        windowStartMs: Long,
        durationMs: Long,
        beatsPerGrid: Int = 4,
    ): Long {
        val bpm = rhythm.bpm ?: return 0L
        val confidence = if (beatsPerGrid == 4) rhythm.barConfidence else rhythm.confidence
        if (confidence < MIN_GRID_CONFIDENCE) return 0L
        val barMs = (beatsPerGrid * 60_000f / bpm).toLong().coerceAtLeast(1L)
        var downbeat = windowStartMs +
            if (beatsPerGrid == 4) rhythm.downbeatOffsetMs else rhythm.beatOffsetMs
        if (downbeat > durationMs) return 0L
        downbeat += ((durationMs - downbeat) / barMs) * barMs
        return (durationMs - downbeat).coerceAtLeast(0L)
    }

    /** FFT chroma followed by the standard major/minor key templates. */
    private fun analyseKey(
        samples: FloatArray,
        sampleRate: Int,
        fromEnd: Boolean = false,
    ): KeyAnalysis {
        if (samples.size < FFT_SIZE || sampleRate <= 0) return KeyAnalysis.NONE
        val chroma = DoubleArray(12)
        val real = DoubleArray(FFT_SIZE)
        val imag = DoubleArray(FFT_SIZE)
        var frameCount = 0
        val keySampleCount = minOf(samples.size, sampleRate * KEY_WINDOW_SECONDS)
        var offset = if (fromEnd) samples.size - keySampleCount else 0
        val endOffset = offset + keySampleCount
        // The longer head window is for silence/rhythm coverage. Eight seconds
        // already gives chroma hundreds of spectra and avoids nearly doubling
        // the most expensive part of profiling just to support a 15s intro.
        while (offset + FFT_SIZE <= endOffset) {
            var energy = 0.0
            for (i in 0 until FFT_SIZE) {
                val window = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
                val value = samples[offset + i] * window
                real[i] = value
                imag[i] = 0.0
                energy += value * value
            }
            if (energy > 0.0001) {
                fft(real, imag)
                for (bin in 1 until FFT_SIZE / 2) {
                    val hz = bin.toDouble() * sampleRate / FFT_SIZE
                    if (hz !in 55.0..5000.0) continue
                    val midi = 69.0 + 12.0 * (ln(hz / 440.0) / ln(2.0))
                    val pitchClass = ((midi.roundToInt() % 12) + 12) % 12
                    val magnitude = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin])
                    chroma[pitchClass] += magnitude
                }
                frameCount++
            }
            offset += FFT_HOP
        }
        val total = chroma.sum()
        if (frameCount < 8 || total <= 0.0) return KeyAnalysis.NONE
        for (i in chroma.indices) chroma[i] /= total

        var best = Double.NEGATIVE_INFINITY
        var second = Double.NEGATIVE_INFINITY
        var bestRoot = 0
        var bestMode = "major"
        for (root in 0..11) {
            for ((mode, template) in listOf("major" to MAJOR_KEY, "minor" to MINOR_KEY)) {
                var score = 0.0
                for (pc in 0..11) score += chroma[pc] * template[(pc - root + 12) % 12]
                if (score > best) {
                    second = best; best = score; bestRoot = root; bestMode = mode
                } else if (score > second) second = score
            }
        }
        val confidence = ((best - second) / kotlin.math.abs(best).coerceAtLeast(0.001) * 4.0)
            .toFloat().coerceIn(0f, 1f)
        return if (confidence < MIN_KEY_CONFIDENCE_TO_STORE) KeyAnalysis.NONE
        else KeyAnalysis(bestRoot, bestMode, confidence)
    }

    private fun fft(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var i = 0
            while (i < n) {
                var wr = 1.0; var wi = 0.0
                for (k in 0 until len / 2) {
                    val even = i + k; val odd = even + len / 2
                    val vr = real[odd] * wr - imag[odd] * wi
                    val vi = real[odd] * wi + imag[odd] * wr
                    val ur = real[even]; val ui = imag[even]
                    real[even] = ur + vr; imag[even] = ui + vi
                    real[odd] = ur - vr; imag[odd] = ui - vi
                    val nextWr = wr * wLenR - wi * wLenI
                    wi = wr * wLenI + wi * wLenR; wr = nextWr
                }
                i += len
            }
            len = len shl 1
        }
    }

    internal data class DecodedAudio(
        val envelope: FloatArray,
        val samples: FloatArray,
        val sampleRate: Int,
        /** Actual first PCM timestamp relative to the requested seek point. */
        val startOffsetMs: Long,
        val complete: Boolean = false,
    ) {
        companion object { val EMPTY = DecodedAudio(FloatArray(0), FloatArray(0), 0, 0L) }
    }
    internal data class RhythmAnalysis(
        val bpm: Float?, val confidence: Float, val beatOffsetMs: Long, val downbeatOffsetMs: Long,
        val barConfidence: Float = 0f,
    ) { companion object { val NONE = RhythmAnalysis(null, 0f, 0L, 0L) } }
    private data class KeyAnalysis(val pitchClass: Int?, val mode: String?, val confidence: Float) {
        companion object { val NONE = KeyAnalysis(null, null, 0f) }
    }
    private class FloatCollector(initialCapacity: Int) {
        private var values = FloatArray(initialCapacity.coerceAtLeast(1024))
        private var size = 0
        fun add(value: Float) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = value
        }
        fun toArray(): FloatArray = values.copyOf(size)
    }

    private val MAJOR_KEY = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR_KEY = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
    private const val FFT_SIZE = 4096
    private const val FFT_HOP = 2048
    private const val TRANSIENT_FFT_SIZE = 1024
    private const val KEY_WINDOW_SECONDS = 8
    private const val DECODE_BUDGET_MS = 12_000L
    private const val MAX_EMPTY_DRAINS = 5
    private const val MIN_BPM = 70f
    private const val MAX_BPM = 180f

    private const val SILENCE_PROBE_SAMPLE_US = 400_000L
    private const val MIN_TEMPO_CONFIDENCE_TO_STORE = 0.12f
    private const val MIN_GRID_CONFIDENCE = 0.28f
    private const val MIN_KEY_CONFIDENCE_TO_STORE = 0.025f

    private fun leadInSilence(head: FloatArray): Long {
        if (head.isEmpty()) return 0
        val firstSound = head.indexOfFirst { it > SILENCE_RMS }
        if (firstSound <= 0) return 0
        return firstSound.toLong() * WINDOW_MS
    }

    /**
     * The length of the track's own fade-out.
     *
     * Walks back from the end while the envelope is climbing: a real fade is
     * monotonic-ish decay into silence, so the point where it stops rising as
     * you walk backwards is where the fade began. Zero when the track ends
     * loud, which is [endsAbruptly]'s case rather than this one.
     */
    private fun tailFadeLength(tail: FloatArray): Long {
        if (tail.size < 4) return 0
        val peak = tail.max()
        if (peak <= SILENCE_RMS) return 0
        val last = tail.last()
        if (last > peak * ABRUPT_END_RATIO) return 0

        var i = tail.size - 1
        var previous = last
        while (i > 0) {
            val value = tail[i]
            // Allow small rises so vibrato or a reverb tail does not end the walk.
            if (value < previous * 0.9f) break
            previous = maxOf(previous, value)
            if (value > peak * 0.7f) break
            i--
        }
        return (tail.size - 1 - i).toLong() * WINDOW_MS
    }

    /**
     * True when the final moments are still at real level relative to the
     * track's own loud passages - a cut rather than an ending.
     */
    private fun endsAbruptly(tail: FloatArray): Boolean {
        if (tail.size < 4) return false
        val peak = tail.max()
        if (peak <= SILENCE_RMS) return false
        // The very last few windows, so a single clipped sample cannot decide.
        val finalWindows = tail.takeLast(5)
        val finalLevel = finalWindows.average().toFloat()
        return finalLevel > peak * ABRUPT_END_RATIO
    }

    /**
     * How long before the end the energy last dropped and stayed down.
     *
     * Used to anchor an overlap at a musical boundary rather than at a fixed
     * offset that might land mid-phrase.
     */
    private fun outroLead(tail: FloatArray): Long {
        if (tail.size < 8) return 0
        val peak = tail.max()
        if (peak <= SILENCE_RMS) return 0
        val threshold = peak * 0.5f
        var i = tail.size - 1
        while (i > 0 && tail[i] < threshold) i--
        val windowsAfter = tail.size - 1 - i
        if (windowsAfter < 4) return 0
        return windowsAfter.toLong() * WINDOW_MS
    }

    /**
     * How much silence follows the last audible sound, probing backwards.
     *
     * The continuous tail decode only sees twenty seconds, but recordings do
     * carry longer stretches of nothing: hidden-track gaps, minute-long
     * silence pads. Rather than decoding the whole stretch, sample short
     * windows at coarse steps walking back from the tail window's start until
     * something audible turns up or the one-minute budget is spent. Five
     * seconds of granularity is deliberate - the consumer anchors a transition
     * to this boundary, and being one step off is inaudible when everything on
     * both sides of it was silence anyway.
     */
    private fun probeTrailingSilence(
        extractor: MediaExtractor,
        format: MediaFormat,
        durationMs: Long,
        checkWork: () -> Unit,
    ): Long {
        return probeTrailingSilenceMs(durationMs) { sampleStartMs ->
            val audio = runCatching {
                decodeAudio(extractor, format, sampleStartMs * 1000L, SILENCE_PROBE_SAMPLE_US, checkWork)
            }.getOrNull()
            audio?.takeIf { it.complete }?.envelope?.takeIf { it.isNotEmpty() }
                ?.let { it.all { level -> level.isFinite() && level <= SILENCE_RMS } }
        }
    }

    /**
     * `MediaDataSource` over the playback cache.
     *
     * `MediaExtractor` wants random access and `SimpleCache` has no file path,
     * so each read opens a bounded `DataSpec` at the requested offset. Opening
     * per read is not as wasteful as it looks: the extractor reads in large
     * chunks and seeks rarely, and a cache hit costs a file handle rather than
     * a request.
     */
    internal class CacheBackedDataSource(
        private val factory: CacheDataSource.Factory,
        private val uri: android.net.Uri,
        private val cacheKey: String,
        private val checkWork: () -> Unit,
    ) : MediaDataSource() {

        // A bounded head warm does not necessarily publish total cache length.
        // googlevideo's signed URL supplies it before playback fills the cache.
        private val length: Long = uri.getQueryParameter("clen")?.toLongOrNull()
            ?.takeIf { it > 0L } ?: CacheManager.getCachedLength(cacheKey)

        override fun getSize(): Long = length

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= length) return -1
            val source = factory.createDataSource()
            return try {
                checkWork()
                val spec = DataSpec.Builder()
                    .setUri(uri)
                    .setPosition(position)
                    .setLength(size.toLong().coerceAtMost(length - position))
                    .setKey(cacheKey)
                    .build()
                source.open(spec)
                var read = 0
                while (read < size) {
                    checkWork()
                    val n = source.read(buffer, offset + read, size - read)
                    if (n == androidx.media3.common.C.RESULT_END_OF_INPUT) break
                    read += n
                }
                if (read == 0) -1 else read
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                -1
            } finally {
                runCatching { source.close() }
            }
        }

        override fun close() = Unit
    }
}
