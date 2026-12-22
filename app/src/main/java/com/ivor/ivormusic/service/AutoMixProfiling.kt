package com.ivor.ivormusic.service

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import com.ivor.ivormusic.data.CacheManager
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.service.automix.MixAnalysisStore
import com.ivor.ivormusic.service.automix.MixAnalyzer
import com.ivor.ivormusic.service.automix.MixDecoder
import com.ivor.ivormusic.service.automix.s2
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Measures the songs AutoMix is about to mix, the way Koda for iPhone and Mac
 * does: the song decoded to mono at 22.05 kHz and measured by [MixAnalyzer] as
 * it is decoded (where the music starts and ends, its usual level, how it ends,
 * its tempo and beat grids near both ends), kept per song in
 * [MixAnalysisStore]. Songs over ten minutes are read only at their ends
 * ([MixDecoder.ranges]).
 *
 * Metered networks never fetch bytes for this; a song can still be measured
 * there once normal playback has cached it whole. One song at a time.
 *
 * @param enabled crossfade and AutoMix both on.
 */
@UnstableApi
internal class AutoMixProfiling(
    private val context: Context,
    private val ioScope: CoroutineScope,
    private val store: () -> MixAnalysisStore,
    private val cacheFactory: () -> CacheDataSource.Factory?,
    private val enabled: () -> Boolean,
) {
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val semaphore = Semaphore(1)

    fun profile(mediaItem: MediaItem, knownDurationMs: Long? = null) {
        if (!enabled()) return
        val id = mediaItem.mediaId
        val uri = mediaItem.localConfiguration?.uri ?: return
        if (uri.toString().startsWith(MusicStreamResolver.PLACEHOLDER_PREFIX)) return
        // Reading goes through the music cache under the song id, where a
        // lossless stream must not land (see LosslessStreamUri). Such a song
        // mixes as a plain crossfade.
        if (com.ivor.ivormusic.data.lossless.LosslessStreamUri.isLossless(uri)) {
            KLog.d(TAG, "analysis $id: skipped, lossless stream")
            return
        }
        val store = store()
        if (store.peek(id) != null) return
        val factory = cacheFactory()
        val title = mediaItem.mediaMetadata.title?.toString() ?: id
        val label = "$title [$id]"
        // Every way out below is logged: a song with no measurements mixes as
        // a plain crossfade, and a silent return made that impossible to
        // diagnose from a log.
        val durationMs = knownDurationMs?.takeIf { it > 0L }
            ?: mediaItem.mediaMetadata.durationMs?.takeIf { it > 0L }
            ?: run {
                KLog.d(TAG, "analysis $label: skipped, duration unknown")
                return
            }
        val isNetwork = uri.scheme == "http" || uri.scheme == "https"
        if (isNetwork && factory == null) {
            KLog.d(TAG, "analysis $label: skipped, no cache to read through")
            return
        }
        if (!inFlight.add(id)) return

        ioScope.launch {
            var acquired = false
            try {
                // Measured in an earlier session: into memory, nothing to do.
                store.get(id)?.let {
                    KLog.d(TAG, "analysis $label from disk: ${it.summary}")
                    return@launch
                }
                semaphore.acquire()
                acquired = true
                if (store.get(id) != null) return@launch
                if (isNetwork && ThemePreferences.isNetworkMetered(context) && !CacheManager.isFullyCached(id)) {
                    KLog.d(TAG, "analysis $label: skipped, metered network and not fully cached")
                    return@launch
                }
                val started = SystemClock.elapsedRealtime()
                val decoded = MixDecoder.decode(
                    context = context,
                    uri = uri,
                    cacheKey = id,
                    factory = factory,
                    durationMs = durationMs,
                    budgetMs = BUDGET_MS,
                    label = label,
                ) ?: run {
                    KLog.d(TAG, "analysis $label: none after ${SystemClock.elapsedRealtime() - started} ms")
                    return@launch
                }
                val decodedAt = SystemClock.elapsedRealtime()
                val analysis = withContext(Dispatchers.Default) { decoded.measurer.finish() }
                store.put(id, analysis)
                val decodeS = (decodedAt - started) / 1000.0
                val measureS = (SystemClock.elapsedRealtime() - decodedAt) / 1000.0
                KLog.d(
                    TAG,
                    "analysis $label via ${decoded.source}${if (decoded.endsOnly) " (ends only)" else ""}, " +
                        "decode ${decodeS.s2} s, " +
                        "measure ${measureS.s2} s: ${analysis.summary}"
                )
            } finally {
                if (acquired) semaphore.release()
                inFlight.remove(id)
            }
        }
    }

    private companion object {
        const val TAG = "AutoMix"

        /**
         * A song through the cache (all of it up to ten minutes, the first three
         * and last five of a longer one): generous, since uncached bytes come
         * over the network. Measuring runs as it decodes, inside this budget,
         * and takes a small share of it.
         */
        const val BUDGET_MS = 90_000L
    }
}
