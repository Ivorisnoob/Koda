package com.ivor.ivormusic.data.lossless

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** A song found and opened on one of the listener's servers. */
data class LosslessHit(
    val server: LosslessServer,
    val track: LosslessTrack,
    val source: LosslessSource,
)

/** What asking one server about one song came to. */
enum class LosslessAttempt {
    /** It has the song (and, for a resolution, handed out a playable address). */
    FOUND,

    /** It answered and has no convincing copy. */
    MISSING,

    /** 401/403: the address or the secret is wrong. */
    REFUSED,

    /** No connection at all: down, offline, a wrong host, a certificate it cannot prove. */
    UNREACHABLE,

    /** It took longer than the lookup could wait. */
    TIMED_OUT,

    /** It answered with something else: a 5xx, a broken answer. */
    FAILED,
}

/**
 * Asks the listener's servers about one song, in the order they ranked them.
 *
 * [LosslessLookupOrder.IN_ORDER] asks the first server and moves on only when
 * it lacks the song or fails. [LosslessLookupOrder.ALL_AT_ONCE] searches every
 * server together and still lets rank decide: the answers are taken top down,
 * so a lower server that answered first waits for a higher one, up to the
 * budget. Either way only the chosen server is asked for a stream address, and
 * if that fails the next one that has the song is tried.
 *
 * The finding and opening are lambdas so the walk is tested without a network
 * ([forSong] builds the real ones). Every server's answer goes to [onAttempt]
 * and to [LosslessServerHealth], which is what lets the stream source rest a
 * server that refused and the settings page show how each one is doing.
 */
class LosslessServerChain(
    private val servers: List<LosslessServer>,
    private val order: LosslessLookupOrder,
    private val finder: suspend (LosslessServer) -> LosslessTrack?,
    private val opener: suspend (LosslessServer, LosslessTrack) -> LosslessSource,
    private val onAttempt: (LosslessServer, LosslessAttempt) -> Unit = { _, _ -> },
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    /**
     * The first server, by rank, that has the song and hands out an address
     * for it; null when none does in [budgetMs]. [perServerMs] caps one
     * server's turn in order, so a slow first server leaves the next some time.
     */
    suspend fun resolve(budgetMs: Long? = null, perServerMs: Long? = null): LosslessHit? {
        if (servers.isEmpty()) return null
        val deadline = budgetMs?.let { clock() + it }
        return if (order == LosslessLookupOrder.ALL_AT_ONCE && servers.size > 1) {
            together(deadline, open = true)
        } else {
            inOrder(deadline, perServerMs, open = true)
        }
    }

    /** Which server, by rank, has the song; nothing is opened. For the download sheet's card. */
    suspend fun find(budgetMs: Long? = null, perServerMs: Long? = null): Pair<LosslessServer, LosslessTrack>? {
        if (servers.isEmpty()) return null
        val deadline = budgetMs?.let { clock() + it }
        val hit = if (order == LosslessLookupOrder.ALL_AT_ONCE && servers.size > 1) {
            together(deadline, open = false)
        } else {
            inOrder(deadline, perServerMs, open = false)
        }
        return hit?.let { it.server to it.track }
    }

    private suspend fun inOrder(deadline: Long?, perServerMs: Long?, open: Boolean): LosslessHit? {
        for (server in servers) {
            val remaining = remaining(deadline) ?: Long.MAX_VALUE
            if (remaining <= 0L) break
            val cap = perServerMs?.let { minOf(it, remaining) } ?: deadline?.let { remaining }
            val track = findOn(server, cap) ?: continue
            if (!open) return LosslessHit(server, track, NOT_OPENED)
            val source = openOn(server, track, remaining(deadline)) ?: continue
            return LosslessHit(server, track, source)
        }
        return null
    }

    private suspend fun together(deadline: Long?, open: Boolean): LosslessHit? = coroutineScope {
        val searches = servers.map { server -> async { findOn(server, remaining(deadline)) } }
        for ((index, search) in searches.withIndex()) {
            val track = search.await() ?: continue
            val server = servers[index]
            val hit = if (!open) {
                LosslessHit(server, track, NOT_OPENED)
            } else {
                openOn(server, track, remaining(deadline))?.let { LosslessHit(server, track, it) }
            }
            if (hit != null) {
                // Lower servers are no longer needed; their calls end with them.
                searches.drop(index + 1).forEach { it.cancel() }
                return@coroutineScope hit
            }
        }
        null
    }

    private fun remaining(deadline: Long?): Long? = deadline?.let { it - clock() }

    /** The song on [server], or null for anything short of a match, reported either way. */
    private suspend fun findOn(server: LosslessServer, timeoutMs: Long?): LosslessTrack? {
        if (timeoutMs != null && timeoutMs <= 0L) return null
        return when (val outcome = attempt(timeoutMs) { finder(server) }) {
            is Outcome.Done -> {
                val track = outcome.value
                report(server, if (track != null) LosslessAttempt.FOUND else LosslessAttempt.MISSING)
                track
            }
            is Outcome.Failed -> {
                report(server, outcome.attempt)
                null
            }
        }
    }

    /** The address [server] hands out for [track]; a failure here is reported and moves on. */
    private suspend fun openOn(server: LosslessServer, track: LosslessTrack, timeoutMs: Long?): LosslessSource? {
        if (timeoutMs != null && timeoutMs <= 0L) return null
        return when (val outcome = attempt(timeoutMs) { opener(server, track) }) {
            is Outcome.Done -> outcome.value
            is Outcome.Failed -> {
                report(server, outcome.attempt)
                null
            }
        }
    }

    private fun report(server: LosslessServer, attempt: LosslessAttempt) {
        LosslessServerHealth.record(server.id, attempt)
        onAttempt(server, attempt)
    }

    private sealed interface Outcome<out T> {
        data class Done<T>(val value: T) : Outcome<T>
        data class Failed(val attempt: LosslessAttempt) : Outcome<Nothing>
    }

    /** Boxed so a null answer and a timeout read apart. */
    private class Box<T>(val value: T)

    private suspend fun <T> attempt(timeoutMs: Long?, block: suspend () -> T): Outcome<T> = try {
        val boxed = if (timeoutMs == null) Box(block()) else withTimeoutOrNull(timeoutMs) { Box(block()) }
        if (boxed == null) Outcome.Failed(LosslessAttempt.TIMED_OUT) else Outcome.Done(boxed.value)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failed(classify(e))
    }

    companion object {
        /** Stands in for a source on a [find], which never opens one. */
        private val NOT_OPENED = LosslessSource.File("")

        internal fun classify(error: Throwable): LosslessAttempt = when (error) {
            is LosslessAuthException -> LosslessAttempt.REFUSED
            is LosslessUnavailableException -> LosslessAttempt.MISSING
            is UnknownHostException, is ConnectException, is NoRouteToHostException, is SSLException ->
                LosslessAttempt.UNREACHABLE
            // OkHttp's own connect, read and call timeouts.
            is InterruptedIOException -> LosslessAttempt.TIMED_OUT
            is IOException -> error.cause?.let(::classify)?.takeIf { it != LosslessAttempt.FAILED }
                ?: LosslessAttempt.FAILED
            else -> LosslessAttempt.FAILED
        }

        /** A chain over [servers] (by default every active one) for one song, on the real network. */
        fun forSong(
            context: Context,
            config: LosslessConfig,
            title: String,
            artist: String,
            durationMs: Long,
            quality: LosslessQuality,
            servers: List<LosslessServer> = config.activeServers,
            onAttempt: (LosslessServer, LosslessAttempt) -> Unit = { _, _ -> },
        ): LosslessServerChain {
            val clients = servers.associate { it.id to LosslessClient(context, it) }
            return LosslessServerChain(
                servers = servers,
                order = config.lookupOrder,
                finder = { server -> clients.getValue(server.id).find(title, artist, durationMs, quality) },
                opener = { server, track ->
                    val client = clients.getValue(server.id)
                    client.source(client.streamUrl(track.id, quality))
                },
                onAttempt = onAttempt,
            )
        }
    }
}

/**
 * How each server last answered, for the settings page: the stream source and
 * the downloads record, the page reads and tests. Keyed by the server's id, so
 * a rename keeps it.
 *
 * Transport in the sense invariant 6 draws, like [LosslessOrigins]: bounded by
 * the server list, never persisted, nothing a listener entered, and wrong only
 * in the harmless direction (an answer one lookup old).
 */
object LosslessServerHealth {
    data class Report(
        val attempt: LosslessAttempt,
        /** Wall-clock time of the answer. */
        val atMillis: Long,
        /** How long a connection test took; only tests measure. */
        val latencyMs: Long? = null,
    )

    private val reports = java.util.concurrent.ConcurrentHashMap<String, Report>()
    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Bumps on every new report, so an open page redraws its status lines. */
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    fun record(serverId: String, attempt: LosslessAttempt, latencyMs: Long? = null) {
        if (reports.size > 64) reports.clear()
        // A miss says the server is fine; it must not wipe a measured latency.
        val previous = reports[serverId]
        reports[serverId] = Report(
            attempt = attempt,
            atMillis = System.currentTimeMillis(),
            latencyMs = latencyMs ?: previous?.latencyMs?.takeIf { attempt.answered },
        )
        _version.value++
    }

    fun of(serverId: String): Report? = reports[serverId]

    fun forget(serverId: String) {
        if (reports.remove(serverId) != null) _version.value++
    }
}

/** The server was there and spoke: a find, a miss. */
val LosslessAttempt.answered: Boolean
    get() = this == LosslessAttempt.FOUND || this == LosslessAttempt.MISSING
