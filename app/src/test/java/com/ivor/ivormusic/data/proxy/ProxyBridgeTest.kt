package com.ivor.ivormusic.data.proxy

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.net.Authenticator
import java.net.InetAddress
import java.net.PasswordAuthentication
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The sign-in bridge against small fake proxies on loopback: a SOCKS5 server
 * that wants a password and an HTTP proxy that wants one, each echoing what
 * comes through the tunnel.
 */
class ProxyBridgeTest {

    private val closeables = mutableListOf<AutoCloseable>()

    @After
    fun tearDown() {
        closeables.forEach { runCatching { it.close() } }
        Authenticator.setDefault(null)
    }

    /** What the fake proxy was asked for. */
    private class Seen {
        @Volatile var host: String? = null
        @Volatile var addressType: Int = -1
        @Volatile var port: Int = -1
        @Volatile var user: String? = null
        @Volatile var pass: String? = null
        val done = CountDownLatch(1)
    }

    private fun fakeSocks5(seen: Seen): ServerSocket {
        val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        closeables += server
        thread(isDaemon = true) {
            val s = runCatching { server.accept() }.getOrNull() ?: return@thread
            closeables += s
            val input = DataInputStream(s.getInputStream())
            val out = s.getOutputStream()
            check(input.read() == 5)
            val methods = ByteArray(input.read()).also { input.readFully(it) }
            if (2.toByte() in methods) {
                out.write(byteArrayOf(5, 2)); out.flush()
                check(input.read() == 1)
                seen.user = String(ByteArray(input.read()).also { input.readFully(it) })
                seen.pass = String(ByteArray(input.read()).also { input.readFully(it) })
                out.write(byteArrayOf(1, 0)); out.flush()
            } else {
                out.write(byteArrayOf(5, 0)); out.flush()
            }
            check(input.read() == 5); check(input.read() == 1); input.read()
            seen.addressType = input.read()
            seen.host = when (seen.addressType) {
                3 -> String(ByteArray(input.read()).also { input.readFully(it) })
                1 -> ByteArray(4).also { input.readFully(it) }.joinToString(".") { (it.toInt() and 0xff).toString() }
                else -> error("address type ${seen.addressType}")
            }
            seen.port = input.readUnsignedShort()
            out.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0)); out.flush()
            seen.done.countDown()
            echo(s)
        }
        return server
    }

    private fun fakeHttpProxy(seen: Seen): ServerSocket {
        val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        closeables += server
        thread(isDaemon = true) {
            val s = runCatching { server.accept() }.getOrNull() ?: return@thread
            closeables += s
            val head = ProxyBridge.readHead(s.getInputStream())!!
            val first = head.substringBefore("\r\n").split(' ')
            check(first[0] == "CONNECT")
            seen.host = first[1].substringBeforeLast(':')
            seen.port = first[1].substringAfterLast(':').toInt()
            head.lines().firstOrNull { it.startsWith("Proxy-Authorization: Basic ") }?.let {
                val (u, p) = String(Base64.getDecoder().decode(it.removePrefix("Proxy-Authorization: Basic ").trim()))
                    .split(':', limit = 2)
                seen.user = u
                seen.pass = p
            }
            s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\n\r\n".toByteArray()); flush() }
            seen.done.countDown()
            echo(s)
        }
        return server
    }

    private fun echo(s: Socket) {
        val buffer = ByteArray(1024)
        val input = s.getInputStream()
        val out = s.getOutputStream()
        while (true) {
            val n = runCatching { input.read(buffer) }.getOrDefault(-1)
            if (n < 0) break
            out.write(buffer, 0, n); out.flush()
        }
    }

    private fun routingTo(kind: ProxyKind, port: Int, user: String = "", pass: String = ""): ProxyRouting {
        val entry = ProxyEntry(id = "p", kind = kind, host = "127.0.0.1", port = port, username = user, password = pass)
        return ProxyRouting(ProxyConfig(listOf(entry), "p", enabled = true))
    }

    /** CONNECTs through the bridge and sends [payload]; returns the bridge's status line and the echo. */
    private fun tunnel(bridge: ProxyBridge, target: String, payload: String): Pair<String, String> {
        val client = Socket(InetAddress.getLoopbackAddress(), bridge.port)
        closeables += client
        client.soTimeout = 10_000
        client.getOutputStream().apply {
            write("CONNECT $target HTTP/1.1\r\nHost: $target\r\n\r\n".toByteArray())
            flush()
        }
        val status = ProxyBridge.readHead(client.getInputStream())!!.substringBefore("\r\n")
        if (!status.contains(" 200 ")) return status to ""
        client.getOutputStream().apply { write(payload.toByteArray()); flush() }
        val back = ByteArray(payload.length)
        DataInputStream(client.getInputStream()).readFully(back)
        return status to String(back)
    }

    @Test
    fun socksTunnelPassesTheNameUnresolvedAndSignsIn() {
        val seen = Seen()
        val socks = fakeSocks5(seen)
        // What KodaProxy installs process-wide, in miniature.
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? =
                if (requestingProtocol?.startsWith("SOCKS") == true) PasswordAuthentication("alice", "s3cret".toCharArray())
                else null
        })
        val bridge = ProxyBridge(routing = { routingTo(ProxyKind.SOCKS5, socks.localPort) }, credentials = { _, _ -> null })
            .start()
        closeables += bridge

        val (status, echoed) = tunnel(bridge, "music.youtube.example:443", "hello")
        assertTrue(status, status.contains(" 200 "))
        assertEquals("hello", echoed)
        assertTrue(seen.done.await(5, TimeUnit.SECONDS))
        assertEquals("the name reaches the proxy unresolved", 3, seen.addressType)
        assertEquals("music.youtube.example", seen.host)
        assertEquals(443, seen.port)
        assertEquals("alice", seen.user)
        assertEquals("s3cret", seen.pass)
    }

    @Test
    fun httpTunnelSignsInWithBasic() {
        val seen = Seen()
        val http = fakeHttpProxy(seen)
        val bridge = ProxyBridge(
            routing = { routingTo(ProxyKind.HTTP, http.localPort) },
            credentials = { host, port -> if (host == "127.0.0.1" && port == http.localPort) "bob" to "pa:ss" else null },
        ).start()
        closeables += bridge

        val (status, echoed) = tunnel(bridge, "accounts.google.example:443", "ping")
        assertTrue(status, status.contains(" 200 "))
        assertEquals("ping", echoed)
        assertEquals("accounts.google.example", seen.host)
        assertEquals(443, seen.port)
        assertEquals("bob", seen.user)
        assertEquals("pa:ss", seen.pass)
    }

    @Test
    fun deadProxyIsABadGatewayNotADirectConnection() {
        // A port nothing listens on: taken, then released.
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        val bridge = ProxyBridge(routing = { routingTo(ProxyKind.SOCKS5, port) }, credentials = { _, _ -> null }).start()
        closeables += bridge
        val (status, _) = tunnel(bridge, "www.youtube.example:443", "x")
        assertTrue(status, status.contains(" 502 "))
    }

    @Test
    fun readsHeadsAndAuthorities() {
        val head = ProxyBridge.readHead(ByteArrayInputStream("CONNECT a:1 HTTP/1.1\r\nX: y\r\n\r\nBODY".toByteArray()))
        assertEquals("CONNECT a:1 HTTP/1.1\r\nX: y", head)
        assertEquals("a.example" to 443, ProxyBridge.splitHostPort("a.example", 443))
        assertEquals("2001:db8::1" to 8443, ProxyBridge.splitHostPort("[2001:db8::1]:8443", 443))
    }
}
