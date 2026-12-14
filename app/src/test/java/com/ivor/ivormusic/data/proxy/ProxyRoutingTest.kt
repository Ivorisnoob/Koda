package com.ivor.ivormusic.data.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

class ProxyRoutingTest {

    private val socks = ProxyEntry(id = "a", kind = ProxyKind.SOCKS5, host = "proxy.example", port = 1080)
    private val http = ProxyEntry(id = "b", kind = ProxyKind.HTTP, host = "web.example", port = 3128)

    private fun config(
        active: ProxyEntry? = socks,
        enabled: Boolean = true,
        fallback: ProxyFallback = ProxyFallback.BLOCK,
        bypass: List<String> = emptyList(),
    ) = ProxyConfig(listOf(socks, http), active?.id, enabled, fallback, bypass)

    @Test
    fun offMeansNoOpinion() {
        val r = ProxyRouting(config(enabled = false))
        assertNull(r.proxy)
        assertNull(r.routeFor("www.youtube.com"))
    }

    @Test
    fun blockSendsEverythingThroughTheProxyOnly() {
        val r = ProxyRouting(config())
        val route = r.routeFor("www.youtube.com")!!
        assertEquals(1, route.size)
        assertEquals(Proxy.Type.SOCKS, route[0].type())
        val address = route[0].address() as InetSocketAddress
        assertTrue("proxy address stays unresolved", address.isUnresolved)
        assertEquals("proxy.example", address.hostString)
    }

    @Test
    fun directFallbackAddsADirectRouteAfterTheProxy() {
        val route = ProxyRouting(config(fallback = ProxyFallback.DIRECT)).routeFor("www.youtube.com")!!
        assertEquals(listOf(Proxy.Type.SOCKS, Proxy.Type.DIRECT), route.map { it.type() })
    }

    @Test
    fun localAndBypassedHostsGoDirect() {
        val r = ProxyRouting(config(bypass = listOf("cloud.example.org")))
        assertEquals(listOf(Proxy.NO_PROXY), r.routeFor("192.168.1.10"))
        assertEquals(listOf(Proxy.NO_PROXY), r.routeFor("nas.local"))
        assertEquals(listOf(Proxy.NO_PROXY), r.routeFor("my.cloud.example.org"))
        assertEquals(Proxy.Type.SOCKS, r.routeFor("example.org")!!.single().type())
    }

    @Test
    fun unreadableHostIsNotTakenForLocal() {
        assertEquals(Proxy.Type.SOCKS, ProxyRouting(config()).routeFor(null)!!.single().type())
    }

    @Test
    fun invalidSelectedProxyMeansOff() {
        val broken = socks.copy(host = "bad host")
        val r = ProxyRouting(ProxyConfig(listOf(broken), broken.id, enabled = true))
        assertNull(r.proxy)
    }

    @Test
    fun staleConnectionsAreNotPermitted() {
        val socksRouting = ProxyRouting(config())
        val socksProxy = socksRouting.proxy!!
        val httpRouting = ProxyRouting(config(active = http))
        assertTrue(socksRouting.permits("www.youtube.com", socksProxy))
        assertFalse(socksRouting.permits("www.youtube.com", Proxy.NO_PROXY))
        assertFalse(httpRouting.permits("www.youtube.com", socksProxy))
        // A connection the proxy made, after the proxy is turned off.
        assertFalse(ProxyRouting(config(enabled = false)).permits("www.youtube.com", socksProxy))
        // Direct connections stay fine once it is off.
        assertTrue(ProxyRouting(config(enabled = false)).permits("www.youtube.com", Proxy.NO_PROXY))
        // A resolved copy of the same proxy is the same proxy.
        val resolved = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 1080))
        val loopback = ProxyRouting(ProxyConfig(listOf(socks.copy(host = "127.0.0.1")), "a", true))
        assertTrue(loopback.permits("www.youtube.com", resolved))
    }

    @Test
    fun routeKeyIgnoresNamesAndOrder() {
        val a = config()
        val b = a.copy(entries = a.entries.reversed().map { it.copy(name = "renamed") })
        assertEquals(a.routeKey(), b.routeKey())
        val c = a.copy(entries = a.entries.map { if (it.id == "a") it.copy(password = "new") else it })
        assertFalse(a.routeKey() == c.routeKey())
    }

    @Test
    fun selectorAnswersPerScheme() {
        var routing = ProxyRouting(config())
        val system = object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> =
                listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("system.example", 8080)))
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
        val selector = KodaProxySelector({ routing }, { system })

        assertEquals(Proxy.Type.SOCKS, selector.select(URI("https://www.youtube.com/")).single().type())
        assertEquals(Proxy.Type.SOCKS, selector.select(URI("wss://cloud.example.com/v1/live")).single().type())
        assertEquals(listOf(Proxy.NO_PROXY), selector.select(URI("socket://proxy.example:1080")))
        assertEquals(listOf(Proxy.NO_PROXY), selector.select(URI("http://192.168.1.2:8000/x")))

        routing = ProxyRouting(config(enabled = false))
        val asSystem = selector.select(URI("https://www.youtube.com/")).single()
        assertEquals("system.example", (asSystem.address() as InetSocketAddress).hostString)
    }

    @Test
    fun localLookupsOnlyWhereTrafficMayGoDirect() {
        assertTrue(ProxyRouting(config(enabled = false)).mayResolveLocally("www.youtube.com"))
        val blocked = ProxyRouting(config(bypass = listOf("music.example")))
        assertFalse(blocked.mayResolveLocally("www.youtube.com"))
        assertFalse(blocked.mayResolveLocally("my_host.example"))
        assertFalse(blocked.mayResolveLocally("proxy.example"))
        assertTrue(blocked.mayResolveLocally("music.example"))
        assertTrue(blocked.mayResolveLocally("192.168.1.2"))
        assertTrue(ProxyRouting(config(fallback = ProxyFallback.DIRECT)).mayResolveLocally("www.youtube.com"))
        val viaHttp = ProxyRouting(config(active = http))
        assertTrue(viaHttp.mayResolveLocally("WEB.example"))
        assertFalse(viaHttp.mayResolveLocally("www.youtube.com"))
    }

    @Test
    fun hostOfReadsUnderscoreNames() {
        assertEquals("my_host.example", KodaProxySelector.hostOf(URI("https://my_host.example:8443/a")))
        assertEquals("2001:db8::1", KodaProxySelector.hostOf(URI("http://[2001:db8::1]:80/")))
    }
}
