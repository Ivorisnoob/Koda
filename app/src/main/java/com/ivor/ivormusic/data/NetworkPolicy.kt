package com.ivor.ivormusic.data

import android.content.Context
import com.ivor.ivormusic.data.proxy.KodaProxy
import com.ivor.ivormusic.data.proxy.buildThroughProxy
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.*
import java.io.IOException
import java.net.*
import java.util.WeakHashMap
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/** Shared across clients, without sharing their cookies, caches or authentication. */
object NetworkPolicy {
    enum class Mode(val label: String) {
        AUTO("Automatic"), V4("IPv4 only"), V6("IPv6 only");

        fun accepts(ip: InetAddress) = when (this) {
            AUTO -> true
            V4 -> ip is Inet4Address
            V6 -> ip is Inet6Address
        }
    }

    val mode = MutableStateFlow(Mode.AUTO)
    val diagnostics = MutableStateFlow(false)
    val events = MutableStateFlow(emptyList<String>())
    private val pools = WeakHashMap<ConnectionPool, Boolean>()
    private fun prefs(context: Context) = context.getSharedPreferences("network", Context.MODE_PRIVATE)

    fun initialize(context: Context) {
        select(Mode.entries.find { it.name == prefs(context).getString("mode", null) } ?: Mode.AUTO)
    }

    fun save(context: Context, value: Mode) {
        prefs(context).edit().putString("mode", value.name).apply()
        select(value)
    }

    internal fun select(value: Mode) {
        val idle = synchronized(pools) {
            if (mode.value == value) return
            mode.value = value
            pools.keys.toList()
        }
        idle.forEach { it.evictAll() }
    }

    internal fun filter(addresses: List<InetAddress>, selected: Mode = mode.value): List<InetAddress> {
        if (selected == Mode.AUTO) return addresses
        return addresses.filter(selected::accepts).ifEmpty {
            throw UnknownHostException("${selected.label} unavailable. Try Automatic.")
        }
    }

    @Synchronized fun enable(value: Boolean) {
        diagnostics.value = value
        events.value = emptyList()
    }

    @Synchronized private fun record(message: String) {
        if (diagnostics.value) events.value = events.value.takeLast(15) + "${mode.value.label} $message"
    }

    fun playbackFailure(code: Int) = record("Playback error $code")

    private class Monitor(val category: String) : EventListener() {
        var start = 0L
        fun elapsed() = (System.nanoTime() - start) / 1_000_000
        override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
            start = System.nanoTime()
        }
        override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) =
            record("$category connected ${elapsed()}ms")
        override fun connectFailed(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?, ioe: IOException) =
            record("$category ${failure(ioe)} ${elapsed()}ms")
        override fun connectionAcquired(call: Call, connection: Connection) {
            val family = when {
                connection.route().proxy.type() == Proxy.Type.SOCKS -> "SOCKS"
                connection.socket().inetAddress is Inet4Address -> "IPv4"
                else -> "IPv6"
            }
            record("$category peer $family")
        }
        override fun responseHeadersEnd(call: Call, response: Response) {
            if (!response.isSuccessful) record("$category HTTP ${response.code}")
        }
        override fun callFailed(call: Call, ioe: IOException) = record("$category ${failure(ioe)}")
        fun failure(error: IOException) = when (error) {
            is UnknownHostException -> "DNS or family unavailable"
            is javax.net.ssl.SSLException -> "TLS"
            is java.io.InterruptedIOException -> "timeout or cancellation"
            is ConnectException -> "connection refused or unreachable"
            else -> "I/O"
        }
    }

    // OkHttp may skip DNS for literals. Check again just before the TCP connect.
    private object Sockets : SocketFactory() {
        override fun createSocket() = object : Socket() {
            override fun connect(endpoint: SocketAddress, timeout: Int) {
                (endpoint as? InetSocketAddress)?.address?.let { filter(listOf(it)) }
                super.connect(endpoint, timeout)
            }
        }
        override fun createSocket(host: String, port: Int) = createSocket(InetSocketAddress(host, port))
        override fun createSocket(host: InetAddress, port: Int) = createSocket(InetSocketAddress(host, port))
        private fun createSocket(address: InetSocketAddress) = createSocket().apply { connect(address) }
        override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int) =
            createSocket().apply { bind(InetSocketAddress(local, localPort)); connect(InetSocketAddress(host, port)) }
        override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int) =
            createSocket().apply { bind(InetSocketAddress(local, localPort)); connect(InetSocketAddress(host, port)) }
    }

    internal fun builder(category: String, pool: ConnectionPool = ConnectionPool()): OkHttpClient.Builder {
        synchronized(pools) { pools[pool] = true }
        return OkHttpClient.Builder().connectionPool(pool).socketFactory(Sockets)
            .dns(object : Dns {
              override fun lookup(hostname: String): List<InetAddress> {
                val start = System.nanoTime()
                try { return filter(KodaProxy.guardedDns.lookup(hostname)) }
                finally { record("$category DNS ${(System.nanoTime() - start) / 1_000_000}ms") }
              }
            })
            .eventListenerFactory { if (diagnostics.value) Monitor(category) else EventListener.NONE }
            .addNetworkInterceptor { chain ->
                // An HTTP/2 connection can still be active during a mode change.
                // SOCKS owns both resolution and the socket. Its reported peer
                // can be the unresolved origin rather than the physical endpoint.
                chain.connection()?.let { connection ->
                    if (connection.route().proxy.type() != Proxy.Type.SOCKS) {
                        connection.socket().inetAddress?.let { filter(listOf(it)) }
                    }
                }
                chain.proceed(chain.request())
            }
    }

    private val playback by lazy { builder("Playback").buildThroughProxy() }

    @androidx.media3.common.util.UnstableApi
    fun media(connect: Int, read: Int) = OkHttpDataSource.Factory(playback.newBuilder()
        .connectTimeout(connect.toLong(), TimeUnit.MILLISECONDS)
        .readTimeout(read.toLong(), TimeUnit.MILLISECONDS).build())
}
