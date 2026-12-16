package com.ivor.ivormusic.data.proxy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.ProtocolException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** What a proxy test found. */
sealed interface ProxyCheck {
    val atMillis: Long

    /**
     * YouTube answered through the proxy. [country] is the two-letter code of
     * where the proxy comes out, as Cloudflare sees it; null when that second
     * question went unanswered.
     */
    data class Passed(
        val latencyMs: Long,
        val country: String?,
        val exitIp: String?,
        override val atMillis: Long = System.currentTimeMillis(),
    ) : ProxyCheck

    data class Failed(
        val problem: ProxyProblem,
        override val atMillis: Long = System.currentTimeMillis(),
    ) : ProxyCheck
}

enum class ProxyProblem {
    /** The proxy's name does not resolve. */
    NOT_FOUND,

    /** Nothing answers at the proxy's address and port. */
    UNREACHABLE,

    /** The proxy wants a user name and password, or turned the ones given down. */
    SIGN_IN_REFUSED,

    /** Something answers, but it does not speak the protocol picked. */
    NOT_A_PROXY,

    /** The proxy answered but would not or could not reach YouTube. */
    DESTINATION_REFUSED,

    /** The secure connection to YouTube did not check out: something in the path is tampering with it. */
    TLS_BROKEN,

    /** YouTube answered through the proxy, but with a refusal. */
    YOUTUBE_REFUSED,

    TIMED_OUT,

    OTHER,
}

/**
 * Tests a proxy, saved or still being typed, without touching the one in use:
 * the test client is pinned to the proxy under test, and its credentials are
 * offered to that address only while the test runs.
 *
 * It asks YouTube for an empty answer (what Koda can actually reach through
 * it), then Cloudflare's trace page for the country the proxy comes out in,
 * which is what decides the videos YouTube allows. Both requests go through
 * the proxy, so neither service sees this device's own address.
 */
object ProxyTester {

    private val _results = MutableStateFlow<Map<String, ProxyCheck>>(emptyMap())

    /** The last answer for each proxy id, for as long as the app runs. */
    val results: StateFlow<Map<String, ProxyCheck>> = _results.asStateFlow()

    fun forget(id: String) {
        _results.update { it - id }
    }

    suspend fun test(entry: ProxyEntry, remember: Boolean = true): ProxyCheck =
        withContext(Dispatchers.IO) {
            val outcome = KodaProxy.withTrialCredentials(entry) { run(entry) }
            if (remember) _results.update { it + (entry.id to outcome) }
            outcome
        }

    private fun run(entry: ProxyEntry): ProxyCheck {
        if (!entry.isValid) return ProxyCheck.Failed(ProxyProblem.NOT_FOUND)
        val client = OkHttpClient.Builder()
            .proxy(ProxyRouting.toProxy(entry))
            .proxyAuthenticator(KodaProxy.httpProxyAuthenticator)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        try {
            val started = System.nanoTime()
            val latency = client.newCall(request(PROBE_URL)).execute().use { response ->
                if (response.code != 204 && !response.isSuccessful) {
                    return ProxyCheck.Failed(ProxyProblem.YOUTUBE_REFUSED)
                }
                (System.nanoTime() - started) / 1_000_000
            }
            var country: String? = null
            var ip: String? = null
            try {
                client.newCall(request(TRACE_URL)).execute().use { response ->
                    if (response.isSuccessful) {
                        val fields = parseTrace(response.body?.string().orEmpty())
                        country = fields["loc"]?.takeIf { it.length == 2 && it != "XX" }
                        ip = fields["ip"]
                    }
                }
            } catch (_: IOException) {
                // The country is a nicety; YouTube answering is the test.
            }
            return ProxyCheck.Passed(latency, country, ip)
        } catch (e: IOException) {
            return ProxyCheck.Failed(classify(e))
        } catch (e: RuntimeException) {
            // OkHttp turns some refusals from Java's SOCKS client into these.
            return ProxyCheck.Failed(classify(e))
        } finally {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    private fun request(url: String) = Request.Builder()
        .url(url)
        .header("User-Agent", USER_AGENT)
        .build()

    /** Reads "key=value" lines. */
    fun parseTrace(body: String): Map<String, String> =
        body.lineSequence()
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
            }
            .toMap()

    /**
     * What went wrong, from the exception and its causes. Java's SOCKS client
     * and OkHttp's tunnel code report refusals only in their messages, so
     * those are read too.
     */
    fun classify(error: Throwable): ProxyProblem {
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth < 8) {
            val message = e.message.orEmpty()
            when {
                e is UnknownHostException -> return ProxyProblem.NOT_FOUND
                message.contains("authentication failed", ignoreCase = true) ||
                    message.contains("No acceptable methods", ignoreCase = true) ||
                    message.contains("Failed to authenticate with proxy", ignoreCase = true) ||
                    message.contains("CONNECT: 407") -> return ProxyProblem.SIGN_IN_REFUSED
                message.contains("bad version", ignoreCase = true) ||
                    message.contains("Malformed reply", ignoreCase = true) -> return ProxyProblem.NOT_A_PROXY
                message.contains("SOCKS", ignoreCase = false) &&
                    (message.contains("refused", true) || message.contains("unreachable", true) ||
                        message.contains("not allowed", true) || message.contains("TTL", false) ||
                        message.contains("failure", true)) -> return ProxyProblem.DESTINATION_REFUSED
                message.contains("Unexpected response code for CONNECT") -> return ProxyProblem.DESTINATION_REFUSED
                e is SSLException -> return ProxyProblem.TLS_BROKEN
                e is ConnectException || e is NoRouteToHostException || e is PortUnreachableException ->
                    return ProxyProblem.UNREACHABLE
                e is InterruptedIOException -> return ProxyProblem.TIMED_OUT
                e is ProtocolException -> return ProxyProblem.NOT_A_PROXY
            }
            e = e.cause
            depth++
        }
        return ProxyProblem.OTHER
    }

    private const val PROBE_URL = "https://www.youtube.com/generate_204"
    private const val TRACE_URL = "https://www.cloudflare.com/cdn-cgi/trace"

    /** An ordinary browser's, so the test looks like the traffic it stands for. */
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
