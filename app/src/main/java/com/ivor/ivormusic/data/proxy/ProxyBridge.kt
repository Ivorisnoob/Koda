package com.ivor.ivormusic.data.proxy

import com.ivor.ivormusic.util.KLog
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * A small HTTP proxy on 127.0.0.1 that forwards through Koda's proxy, for the
 * one part of Koda that is not built on OkHttp: the WebView of the YouTube
 * sign-in page.
 *
 * A WebView can be pointed at a proxy, but Chromium neither signs in to a
 * SOCKS proxy nor offers a way to hand it a SOCKS password, and an HTTP
 * proxy's password would have to be typed into the page. So the WebView is
 * pointed here instead, with no password, and this bridge opens each tunnel
 * the way the rest of Koda does: through the active proxy, signed in, the
 * destination's name passed on unresolved.
 *
 * It listens on loopback only, on a random port, and only while the sign-in
 * page is open. Another app on the phone could find and use it in that time,
 * and its traffic would go out through the user's proxy, signed in. It would
 * see none of Koda's own traffic or the proxy's password. A per-session token
 * would close this, but the WebView's handling of a proxy's 407 can't be
 * relied on across versions, and a sign-in page that fails is worse.
 *
 * [routing] is read per connection, so a change of proxy while the page is
 * open applies to the next tunnel.
 */
class ProxyBridge(
    private val routing: () -> ProxyRouting,
    private val credentials: (host: String, port: Int) -> Pair<String, String>?,
) : Closeable {

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val pool: ExecutorService = Executors.newCachedThreadPool { r ->
        Thread(r, "KodaProxyBridge").apply { isDaemon = true }
    }

    @Volatile
    private var closed = false

    /** Every socket in use, so closing the bridge ends the tunnels too. */
    private val sockets = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Socket, Boolean>())

    val port: Int get() = server.localPort

    fun start(): ProxyBridge {
        pool.execute {
            while (!closed) {
                val client = try {
                    server.accept()
                } catch (e: IOException) {
                    if (!closed) KLog.w(TAG, "Bridge stopped accepting", e)
                    break
                }
                sockets += client
                try {
                    pool.execute { serve(client) }
                } catch (e: java.util.concurrent.RejectedExecutionException) {
                    // Closed between accept() and here.
                    runCatching { client.close() }
                    sockets -= client
                    break
                }
            }
        }
        return this
    }

    override fun close() {
        closed = true
        runCatching { server.close() }
        sockets.toList().forEach { runCatching { it.close() } }
        sockets.clear()
        pool.shutdownNow()
    }

    private fun serve(client: Socket) {
        var upstream: Socket? = null
        try {
            client.soTimeout = HEAD_TIMEOUT_MS
            val input = client.getInputStream()
            val head = readHead(input) ?: return client.close()
            val lines = head.split("\r\n")
            val parts = lines.first().split(' ')
            if (parts.size < 3) return reply(client, "400 Bad Request")
            val method = parts[0]
            val target = parts[1]
            if (method.equals("CONNECT", ignoreCase = true)) {
                val (host, port) = splitHostPort(target, 443) ?: return reply(client, "400 Bad Request")
                upstream = open(host, port) ?: return reply(client, "502 Bad Gateway")
                client.getOutputStream().apply {
                    write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                    flush()
                }
            } else {
                // A plain http:// request in absolute form: sent on in origin form.
                val uri = try {
                    java.net.URI(target)
                } catch (e: Exception) {
                    return reply(client, "400 Bad Request")
                }
                if (!uri.scheme.equals("http", ignoreCase = true)) return reply(client, "400 Bad Request")
                val host = KodaProxySelector.hostOf(uri) ?: return reply(client, "400 Bad Request")
                val port = if (uri.port > 0) uri.port else 80
                upstream = open(host, port) ?: return reply(client, "502 Bad Gateway")
                val path = (uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/") +
                    (uri.rawQuery?.let { "?$it" } ?: "")
                val rewritten = buildString {
                    append(method).append(' ').append(path).append(' ').append(parts[2]).append("\r\n")
                    lines.drop(1)
                        .filter { it.isNotEmpty() }
                        .filterNot { h ->
                            val name = h.substringBefore(':').trim()
                            name.equals("Proxy-Connection", true) || name.equals("Proxy-Authorization", true) ||
                                name.equals("Connection", true)
                        }
                        .forEach { append(it).append("\r\n") }
                    append("Connection: close\r\n\r\n")
                }
                upstream.getOutputStream().apply {
                    write(rewritten.toByteArray(Charsets.ISO_8859_1))
                    flush()
                }
            }
            sockets += upstream
            client.soTimeout = 0
            relay(client, upstream)
        } catch (e: IOException) {
            KLog.d(TAG, "Bridge connection ended: ${e.message}")
        } catch (e: RuntimeException) {
            // Includes the pool refusing work after close(); an uncaught
            // throw on this thread would end the app.
            if (!closed) KLog.w(TAG, "Bridge connection failed", e)
        } finally {
            runCatching { client.close() }
            runCatching { upstream?.close() }
            sockets -= client
            upstream?.let { sockets -= it }
        }
    }

    /** A connection to [host]:[port] the way Koda's routing says, or null when every way failed. */
    private fun open(host: String, port: Int): Socket? {
        val route = routing().routeFor(host) ?: listOf(Proxy.NO_PROXY)
        for (proxy in route) {
            try {
                return when (proxy.type()) {
                    Proxy.Type.SOCKS -> Socket(proxy).apply {
                        connect(InetSocketAddress.createUnresolved(host, port), CONNECT_TIMEOUT_MS)
                    }
                    Proxy.Type.HTTP -> httpTunnel(proxy.address() as InetSocketAddress, host, port)
                    else -> Socket().apply { connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS) }
                }
            } catch (e: IOException) {
                KLog.d(TAG, "Bridge could not open a route (${proxy.type()}): ${e.message}")
            }
        }
        return null
    }

    private fun httpTunnel(proxyAddress: InetSocketAddress, host: String, port: Int): Socket {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(proxyAddress.hostString, proxyAddress.port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = HEAD_TIMEOUT_MS
            val authority = ProxyAddress.format(host, port)
            val request = buildString {
                append("CONNECT ").append(authority).append(" HTTP/1.1\r\n")
                append("Host: ").append(authority).append("\r\n")
                credentials(proxyAddress.hostString, proxyAddress.port)?.let { (user, pass) ->
                    val token = Base64.getEncoder().encodeToString("$user:$pass".toByteArray(Charsets.UTF_8))
                    append("Proxy-Authorization: Basic ").append(token).append("\r\n")
                }
                append("\r\n")
            }
            socket.getOutputStream().apply {
                write(request.toByteArray(Charsets.ISO_8859_1))
                flush()
            }
            val head = readHead(socket.getInputStream()) ?: throw IOException("The proxy closed the tunnel")
            val status = head.substringBefore("\r\n").split(' ').getOrNull(1)?.toIntOrNull()
            if (status != 200) throw IOException("The proxy answered CONNECT with $status")
            socket.soTimeout = 0
            return socket
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw e
        }
    }

    /** Copies both ways until either side closes. */
    private fun relay(a: Socket, b: Socket) {
        val upward = pool.submit(Runnable {
            pump(a.getInputStream(), b.getOutputStream())
            runCatching { b.shutdownOutput() }
        })
        pump(b.getInputStream(), a.getOutputStream())
        runCatching { a.shutdownOutput() }
        runCatching { upward.get() }
    }

    private fun pump(from: InputStream, to: OutputStream) {
        val buffer = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = from.read(buffer)
                if (n < 0) break
                to.write(buffer, 0, n)
                to.flush()
            }
        } catch (_: IOException) {
            // Either side going away ends the copy.
        }
    }

    private fun reply(client: Socket, status: String) {
        runCatching {
            client.getOutputStream().apply {
                write("HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
                flush()
            }
        }
        runCatching { client.close() }
    }

    companion object {
        private const val TAG = "ProxyBridge"
        private const val HEAD_TIMEOUT_MS = 30_000
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val MAX_HEAD = 32 * 1024

        /**
         * The request or response head, up to and without the blank line, read
         * a byte at a time so nothing past it is taken from the stream.
         */
        internal fun readHead(input: InputStream): String? {
            val out = ByteArrayOutputStream()
            var match = 0
            while (out.size() < MAX_HEAD) {
                val b = input.read()
                if (b < 0) return null
                out.write(b)
                match = when {
                    b == '\r'.code && (match == 0 || match == 2) -> match + 1
                    b == '\n'.code && (match == 1 || match == 3) -> match + 1
                    else -> if (b == '\r'.code) 1 else 0
                }
                if (match == 4) {
                    val bytes = out.toByteArray()
                    return String(bytes, 0, bytes.size - 4, Charsets.ISO_8859_1)
                }
            }
            return null
        }

        /** "host:port" or "[v6]:port". */
        internal fun splitHostPort(authority: String, defaultPort: Int): Pair<String, Int>? {
            val a = authority.trim()
            val host: String
            val portText: String?
            if (a.startsWith("[")) {
                val close = a.indexOf(']')
                if (close < 0) return null
                host = a.substring(1, close)
                portText = a.substring(close + 1).removePrefix(":").takeIf { it.isNotEmpty() }
            } else {
                val colon = a.lastIndexOf(':')
                if (colon >= 0 && a.indexOf(':') == colon) {
                    host = a.substring(0, colon)
                    portText = a.substring(colon + 1)
                } else {
                    host = a
                    portText = null
                }
            }
            if (!ProxyAddress.isValidHost(host)) return null
            val port = portText?.toIntOrNull() ?: if (portText == null) defaultPort else return null
            if (port !in 1..65535) return null
            return host to port
        }
    }
}
