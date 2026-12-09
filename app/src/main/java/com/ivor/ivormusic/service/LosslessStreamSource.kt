package com.ivor.ivormusic.service

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.lossless.LosslessAttempt
import com.ivor.ivormusic.data.lossless.LosslessCache
import com.ivor.ivormusic.data.lossless.LosslessConfig
import com.ivor.ivormusic.data.lossless.LosslessOrigin
import com.ivor.ivormusic.data.lossless.LosslessOrigins
import com.ivor.ivormusic.data.lossless.LosslessServer
import com.ivor.ivormusic.data.lossless.LosslessServerChain
import com.ivor.ivormusic.data.lossless.LosslessSettings
import com.ivor.ivormusic.data.lossless.LosslessSource
import com.ivor.ivormusic.data.lossless.LosslessStreamUri
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

/**
 * The lossless step of [MusicStreamResolver]: a song kept whole in
 * [LosslessCache] first, then the listener's lossless servers in the order
 * they ranked them ([LosslessServerChain]), all before YouTube is asked.
 *
 * It only ever adds a better source and never takes one away. Whatever goes
 * wrong - streaming off, a metered network the listener kept it off, Local
 * Only, every server slow, refusing, or without the song - the answer is null
 * and the resolver carries on to the disk cache and YouTube exactly as before.
 *
 * What a server said is remembered per server: a song one server lacks is not
 * asked of that server again for a while (the others still are), a server
 * that refused is left alone for minutes, and one that could not be reached
 * for a couple, so a dead first server costs one song its wait, not every song.
 *
 * Settings are read fresh on every call ([LosslessSettings] holds no copy), so
 * a switch flipped in Settings applies to the next song. Everything learnt
 * belongs to the servers, order and secrets it was learnt under
 * ([LosslessConfig.fingerprint]): a change of any forgets it at once, and
 * bumps [generation] so the resolver drops the addresses it remembered.
 */
@UnstableApi
internal class LosslessStreamSource(context: Context) {
    private val appContext = context.applicationContext

    /** "server id|song id" -> elapsedRealtime until which that server is not asked about that song. */
    private val restUntil = ConcurrentHashMap<String, Long>()

    /** Server id -> elapsed time until which the whole server is left alone. */
    private val serverRestUntil = ConcurrentHashMap<String, Long>()

    @Volatile
    private var fingerprint: String? = null

    /** Changes with the server's address or secret; see [MusicStreamResolver]'s URI cache. */
    @Volatile
    var generation: Int = 0
        private set

    /** A fresh read, with what was learnt under another address or secret forgotten. */
    private fun config(): LosslessConfig? {
        val config = runCatching { LosslessSettings.read(appContext) }.getOrNull() ?: return null
        LosslessCache.apply(config)
        val current = config.fingerprint
        if (current != fingerprint) {
            if (fingerprint != null) KLog.i(TAG, "Lossless server changed; forgetting what the old one said")
            fingerprint = current
            restUntil.clear()
            serverRestUntil.clear()
            generation++
        }
        return config
    }

    /** Whether lossless streaming is on at all, network aside. */
    fun enabled(): Boolean = config()?.streamsLossless == true

    /**
     * The song kept whole in [LosslessCache], marked, or null. Needs no
     * network, so it answers on mobile data, offline and in Local Only too.
     */
    fun kept(item: MediaItem): Uri? {
        val config = config() ?: return null
        if (!config.streamsLossless || !config.cacheEnabled) return null
        val quality = config.streamingQuality
        val kept = LosslessCache.kept(appContext, LosslessCache.prefix(quality, item.mediaId)) ?: return null
        KLog.d(TAG, "Lossless from the cache: ${item.mediaId}")
        LosslessOrigins.record(item.mediaId, LosslessOrigin.KEPT)
        return LosslessStreamUri.mark(kept.url, kept.dash, quality)
    }

    /** Whether a resolution of [videoId] should try a server at all right now. */
    fun wanted(videoId: String): Boolean {
        val config = config() ?: return false
        return candidates(config, videoId).isNotEmpty()
    }

    /** The active servers, in rank, that may be asked about [videoId] now. */
    private fun candidates(config: LosslessConfig, videoId: String): List<LosslessServer> {
        if (!config.streamsLossless) return emptyList()
        if (ThemePreferences.isLocalOnly(appContext)) return emptyList()
        if (config.streamingUnmeteredOnly && ThemePreferences.isNetworkMetered(appContext)) return emptyList()
        val now = SystemClock.elapsedRealtime()
        return config.activeServers.filter { server ->
            (serverRestUntil[server.id] ?: 0L) <= now &&
                (restUntil[key(server.id, videoId)] ?: 0L) <= now
        }
    }

    /** The lossless URI for [item], marked, or null to let YouTube have it. */
    suspend fun resolve(item: MediaItem): Uri? {
        val videoId = item.mediaId
        val config = config() ?: return null
        val servers = candidates(config, videoId)
        if (servers.isEmpty()) return null
        val metadata = item.mediaMetadata
        val title = metadata.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val artist = metadata.artist?.toString().orEmpty()
        val duration = metadata.durationMs ?: 0L
        val quality = config.streamingQuality
        val chain = LosslessServerChain.forSong(
            appContext, config, title, artist, duration, quality,
            servers = servers,
            onAttempt = { server, attempt -> learn(server, videoId, attempt) }
        )

        return try {
            // With servers after it, one server's turn is capped, so a slow
            // first server still leaves the next one time inside the budget.
            val hit = chain.resolve(
                budgetMs = BUDGET_MS,
                perServerMs = if (servers.size > 1) PER_SERVER_MS else null
            )
            if (hit == null) {
                KLog.d(TAG, "No lossless copy of $videoId on ${servers.size} server(s)")
                null
            } else {
                val source = hit.source
                KLog.d(TAG, "Lossless: $videoId -> ${hit.track.quality.ifBlank { "lossless" }} from ${hit.server.displayName}")
                LosslessCache.prepareFresh(
                    appContext,
                    LosslessCache.prefix(quality, videoId),
                    source.url,
                    dash = source is LosslessSource.Dash
                )
                LosslessOrigins.record(videoId, LosslessOrigin.SERVER, hit.server)
                LosslessStreamUri.mark(source, quality)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The chain reports each server's own failure; this is anything else.
            KLog.w(TAG, "Lossless lookup failed for $videoId", e)
            null
        }
    }

    /** What one server's answer means for the next songs. */
    private fun learn(server: LosslessServer, videoId: String, attempt: LosslessAttempt) {
        when (attempt) {
            LosslessAttempt.FOUND -> Unit
            LosslessAttempt.MISSING -> rest(server.id, videoId, NOT_FOUND_REST_MS)
            LosslessAttempt.REFUSED -> {
                // A wrong address or secret fails every song the same way; stop
                // asking until it changes (see config()) or a few minutes pass.
                KLog.w(TAG, "Lossless server ${server.displayName} refused access; pausing it")
                restServer(server.id, SERVER_REST_MS)
            }
            LosslessAttempt.UNREACHABLE -> {
                // Down or offline: every song would wait on it the same way.
                KLog.w(TAG, "Lossless server ${server.displayName} unreachable; pausing it briefly")
                restServer(server.id, UNREACHABLE_REST_MS)
                rest(server.id, videoId, FAILURE_REST_MS)
            }
            // Slow or broken for this song: the next song still asks it.
            LosslessAttempt.TIMED_OUT, LosslessAttempt.FAILED -> rest(server.id, videoId, FAILURE_REST_MS)
        }
    }

    /**
     * The lossless stream for [videoId] failed to play: the server it came
     * from is not asked about it for a while, so the next resolution tries the
     * next server, then YouTube.
     */
    fun playbackFailed(videoId: String) {
        val serverId = LosslessOrigins.info(videoId)?.serverId
        if (serverId != null) {
            rest(serverId, videoId, FAILURE_REST_MS)
        } else {
            // Kept on disk with no server remembered: every server rests it.
            config()?.activeServers?.forEach { rest(it.id, videoId, FAILURE_REST_MS) }
        }
    }

    fun clear() {
        restUntil.clear()
        serverRestUntil.clear()
    }

    private fun key(serverId: String, videoId: String) = "$serverId|$videoId"

    private fun rest(serverId: String, videoId: String, durationMs: Long) {
        restUntil[key(serverId, videoId)] = SystemClock.elapsedRealtime() + durationMs
        if (restUntil.size > MAX_REMEMBERED) {
            val now = SystemClock.elapsedRealtime()
            restUntil.entries.removeAll { it.value <= now }
        }
    }

    private fun restServer(serverId: String, durationMs: Long) {
        serverRestUntil[serverId] = SystemClock.elapsedRealtime() + durationMs
    }

    companion object {
        private const val TAG = "LosslessStream"

        /**
         * Search, stream address and a look at what it points to. Kept well
         * under the resolver's own 20s so YouTube still has its full budget
         * when the server is slow.
         */
        const val BUDGET_MS = 7_000L

        /** One server's turn when others follow it in order. */
        private const val PER_SERVER_MS = 4_500L

        private const val NOT_FOUND_REST_MS = 30 * 60 * 1000L
        private const val FAILURE_REST_MS = 10 * 60 * 1000L
        private const val SERVER_REST_MS = 5 * 60 * 1000L
        private const val UNREACHABLE_REST_MS = 2 * 60 * 1000L
        private const val MAX_REMEMBERED = 512

        /** How long a resolved lossless address is replayed from memory. */
        const val URI_TTL_MS = 20 * 60 * 1000L
    }
}
