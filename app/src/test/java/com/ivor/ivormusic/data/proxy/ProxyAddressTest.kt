package com.ivor.ivormusic.data.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyAddressTest {

    @Test
    fun validHosts() {
        listOf("proxy.example.com", "1.2.3.4", "::1", "[2001:db8::1]", "my_host.example", "LOCALHOST").forEach {
            assertTrue(it, ProxyAddress.isValidHost(it))
        }
        listOf("", " ", "1.2.3", "300.1.1.1", "a..b", ".example.com", "host name", "2001:db8:::1", "ex/ample").forEach {
            assertFalse(it, ProxyAddress.isValidHost(it))
        }
    }

    @Test
    fun formatsIpv6InBrackets() {
        assertEquals("[2001:db8::1]:1080", ProxyAddress.format("2001:DB8::1", 1080))
        assertEquals("proxy.example.com:8080", ProxyAddress.format("Proxy.Example.com.", 8080))
    }

    @Test
    fun localAddressesAreLocal() {
        listOf(
            "localhost", "127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.20",
            "169.254.1.1", "100.64.0.1", "::1", "fe80::1", "fd12:3456::1", "::ffff:192.168.1.1",
            "nas", "printer.local", "media.lan", "box.home.arpa", "router.internal",
        ).forEach { assertTrue(it, ProxyAddress.isLocal(it)) }
        listOf(
            "8.8.8.8", "172.32.0.1", "192.169.0.1", "100.128.0.1", "2001:4860::8888",
            "www.youtube.com", "music.youtube.com", "localhost.example.com",
        ).forEach { assertFalse(it, ProxyAddress.isLocal(it)) }
    }

    @Test
    fun bypassMatchesDomainAndSubdomainsOnly() {
        val rules = listOf("example.com", "10.0.0.5")
        assertTrue(ProxyAddress.matchesBypass("example.com", rules))
        assertTrue(ProxyAddress.matchesBypass("cloud.example.com", rules))
        assertTrue(ProxyAddress.matchesBypass("Cloud.Example.COM.", rules))
        assertFalse(ProxyAddress.matchesBypass("notexample.com", rules))
        assertFalse(ProxyAddress.matchesBypass("example.com.evil.net", rules))
        assertTrue(ProxyAddress.matchesBypass("10.0.0.5", rules))
        assertFalse(ProxyAddress.matchesBypass("110.0.0.5", rules))
    }

    @Test
    fun bypassListIsReadLeniently() {
        assertEquals(
            listOf("example.com", "cloud.example.org", "10.0.0.5"),
            ProxyAddress.parseBypassList("*.example.com, .cloud.example.org\n10.0.0.5;; ")
        )
        assertNull(ProxyAddress.normalizeBypassRule("   "))
    }
}
