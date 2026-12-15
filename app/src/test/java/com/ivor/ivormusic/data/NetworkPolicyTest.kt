package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.NetworkPolicy.Mode
import com.sun.net.httpserver.HttpServer
import okhttp3.Request
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.net.UnknownHostException

class NetworkPolicyTest {
    @After fun reset() {
        NetworkPolicy.select(Mode.AUTO)
        NetworkPolicy.enable(false)
    }

    @Test fun ipv4() = exercise("127.0.0.1", Mode.V4, Mode.V6)
    @Test fun ipv6() = exercise("::1", Mode.V6, Mode.V4)

    private fun exercise(host: String, allowed: Mode, blocked: Mode) {
        val server = HttpServer.create(InetSocketAddress(host, 0), 0)
        server.createContext("/") {
            if (it.requestHeaders.getFirst("Range") == "bytes=1-2") {
                it.responseHeaders.add("Content-Range", "bytes 1-2/4")
                it.sendResponseHeaders(206, 2)
                it.responseBody.use { body -> body.write("bc".toByteArray()) }
            } else it.sendResponseHeaders(400, -1)
            it.close()
        }
        server.start()
        try {
            NetworkPolicy.enable(true)
            val client = NetworkPolicy.builder("Fixture").build()
            val authority = if (host.contains(':')) "[$host]" else host
            val request = Request.Builder().url("http://$authority:${server.address.port}/?token=secret")
                .header("Cookie", "secret").header("Range", "bytes=1-2").build()
            for (mode in listOf(Mode.AUTO, allowed)) {
                NetworkPolicy.select(mode)
                client.newCall(request).execute().use {
                    assertEquals(206, it.code)
                    assertEquals("bc", it.body!!.string())
                }
                assertEquals(1, client.connectionPool.idleConnectionCount())
            }
            NetworkPolicy.select(blocked)
            assertEquals(0, client.connectionPool.idleConnectionCount())
            assertThrows(UnknownHostException::class.java) { client.newCall(request).execute().close() }
            val events = NetworkPolicy.events.value.joinToString()
            assertTrue(events.contains("peer"))
            assertFalse(events.contains(host) || events.contains("secret"))
            repeat(30) { NetworkPolicy.playbackFailure(2001) }
            assertEquals(16, NetworkPolicy.events.value.size)
        } finally { server.stop(0) }
    }
}
