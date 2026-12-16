package com.ivor.ivormusic.data.proxy

import com.ivor.ivormusic.data.NetworkPolicy
import com.ivor.ivormusic.data.NetworkPolicy.Mode
import com.ivor.ivormusic.data.lossless.LosslessTransport
import com.sun.net.httpserver.HttpServer
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class NetworkProxyTest {
    @After fun resetMode() = NetworkPolicy.select(Mode.AUTO)

    private val origin = "https://media.invalid/track".toHttpUrl()
    private val request = Request.Builder().url(origin).build()

    @Test fun httpProxyAuthenticatesWithoutResolvingOriginAndHonorsPeerFamily() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val calls = AtomicInteger()
        server.createContext("/") { exchange ->
            calls.incrementAndGet()
            val auth = exchange.requestHeaders.getFirst("Proxy-Authorization")
            if (auth == Credentials.basic("listener", "test")) {
                exchange.sendResponseHeaders(204, -1)
            } else {
                exchange.responseHeaders.add("Proxy-Authenticate", "Basic realm=fixture")
                exchange.sendResponseHeaders(407, -1)
            }
            exchange.close()
        }
        server.start()
        try {
            val entry = ProxyEntry(kind = ProxyKind.HTTP, host = "127.0.0.1", port = server.address.port,
                username = "listener", password = "test")
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(entry.host, entry.port))
            val client = NetworkPolicy.builder("Proxy fixture").proxy(proxy).buildThroughProxy()
            val plain = Request.Builder().url("http://media.invalid/track").build()
            NetworkPolicy.select(Mode.V4)
            KodaProxy.withTrialCredentials(entry) {
                client.newCall(plain).execute().use { assertEquals(204, it.code) }
            }
            assertEquals(2, calls.get())
            NetworkPolicy.select(Mode.V6)
            assertThrows(UnknownHostException::class.java) { client.newCall(plain).execute().close() }
            assertEquals(2, calls.get())
        } finally {
            server.stop(0)
        }
    }

    @Test fun proxyDnsGuardRunsBeforeFamilyFilteringAndTracksRouteChanges() {
        val v4 = java.net.InetAddress.getByName("192.0.2.1")
        val v6 = java.net.InetAddress.getByName("2001:db8::1")
        val answers = listOf(v6, v4)
        val lookups = mutableListOf<String>()
        val entry = ProxyEntry(host = "proxy.invalid", kind = ProxyKind.HTTP)
        val config = ProxyConfig(listOf(entry), entry.id, true, bypass = listOf("direct.invalid"))
        var routing = ProxyRouting(config)
        val dns = KodaProxy.GuardedDns({ routing }, object : okhttp3.Dns {
            override fun lookup(hostname: String) = answers.also { lookups += hostname }
        })
        for (mode in Mode.entries) {
            NetworkPolicy.select(mode)
            val expected = answers.filter(mode::accepts)
            for (host in listOf(entry.host, "direct.invalid", "nas.local")) {
                assertEquals(expected, NetworkPolicy.filter(dns.lookup(host)))
            }
            assertThrows(UnknownHostException::class.java) { dns.lookup(origin.host) }
        }
        routing = ProxyRouting(config.copy(entries = listOf(entry.copy(kind = ProxyKind.SOCKS5))))
        assertThrows(UnknownHostException::class.java) { dns.lookup(origin.host) }
        assertFalse(lookups.contains(origin.host))
        routing = ProxyRouting.OFF
        assertEquals(answers, dns.lookup(origin.host))
    }

    @Test fun externalLosslessCannotSkipAProxyEvenWithDirectFallback() {
        for (kind in ProxyKind.entries) {
            val entry = ProxyEntry(host = "proxy.invalid", kind = kind)
            for (fallback in ProxyFallback.entries) {
                val routes = ProxyRouting(ProxyConfig(listOf(entry), entry.id, true, fallback))
                val client = NetworkPolicy.builder("Fixture").buildThroughProxy().newBuilder()
                    .proxySelector(KodaProxySelector({ routes }, { null }))
                    .dns(object : okhttp3.Dns {
                        override fun lookup(hostname: String) = error("Unexpected lookup of $hostname")
                    }).build()
                val transport = LosslessTransport(client) { emptyList() }
                for (mode in Mode.entries) {
                    NetworkPolicy.select(mode)
                    val failure = assertThrows(IOException::class.java) {
                        transport.newCall(request).execute().close()
                    }
                    assertTrue(failure.message.orEmpty().contains("through a proxy"))
                }
            }
        }
    }

    @Test fun redirectsCannotSwitchToDirectOrCarrySecretsAcrossOrigins() {
        val entry = ProxyEntry(host = "proxy.invalid")
        val routes = ProxyRouting(ProxyConfig(listOf(entry), entry.id, true, bypass = listOf("direct.invalid")))
        for (url in listOf("https://direct.invalid", "https://127.0.0.1", "https://[::1]",
            "https://user@cdn.invalid", "http://media.invalid")) {
            assertFalse(KodaProxy.safeRedirect(request, url.toHttpUrl(), routes))
        }
        val cdn = "https://cdn.invalid".toHttpUrl()
        assertTrue(KodaProxy.safeRedirect(request, cdn, routes))
        for (name in listOf("Authorization", "Proxy-Authorization", "Cookie", "X-LW-Sign")) {
            val signed = request.newBuilder().header(name, "secret").build()
            assertFalse(KodaProxy.safeRedirect(signed, cdn, routes))
        }
    }

    @Test fun unreadableEnabledProxyDoesNotBecomeDirect() {
        val routes = ProxyRouting(ProxyConfig(enabled = true))
        assertFalse(routes.mayResolveLocally(origin.host))
        assertFalse(routes.permits(origin.host, Proxy.NO_PROXY))
        assertThrows(IOException::class.java) { KodaProxySelector({ routes }, { null }).select(origin.toUri()) }
    }
}
