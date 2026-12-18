package com.ivor.ivormusic.data.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyLinksTest {

    private fun parsed(text: String, kind: ProxyKind = ProxyKind.SOCKS5): ProxyEntry {
        val r = ProxyLinks.parse(text, kind)
        assertTrue("$text -> $r", r is ProxyLinks.Result.Parsed)
        return (r as ProxyLinks.Result.Parsed).entry
    }

    private fun rejected(text: String): ProxyLinks.Problem {
        val r = ProxyLinks.parse(text)
        assertTrue("$text -> $r", r is ProxyLinks.Result.Rejected)
        return (r as ProxyLinks.Result.Rejected).problem
    }

    @Test
    fun socksLinkWithSignIn() {
        val e = parsed("socks5://alice:p%40ss@proxy.example.com:1081#Home")
        assertEquals(ProxyKind.SOCKS5, e.kind)
        assertEquals("proxy.example.com", e.host)
        assertEquals(1081, e.port)
        assertEquals("alice", e.username)
        assertEquals("p@ss", e.password)
        assertEquals("Home", e.name)
    }

    @Test
    fun schemesAndDefaultPorts() {
        assertEquals(1080, parsed("socks5h://host.example").port)
        assertEquals(ProxyKind.SOCKS5, parsed("socks://host.example:9050").kind)
        val http = parsed("http://host.example")
        assertEquals(ProxyKind.HTTP, http.kind)
        assertEquals(8080, http.port)
    }

    @Test
    fun bareForms() {
        val a = parsed("1.2.3.4:3128", ProxyKind.HTTP)
        assertEquals(ProxyKind.HTTP, a.kind)
        assertEquals("1.2.3.4", a.host)
        assertEquals(3128, a.port)

        val b = parsed("host.example:1080:bob:secret")
        assertEquals("bob", b.username)
        assertEquals("secret", b.password)

        val c = parsed("[2001:db8::1]:1080")
        assertEquals("2001:db8::1", c.host)
        assertEquals(1080, c.port)
    }

    @Test
    fun refusals() {
        assertEquals(ProxyLinks.Problem.UNSUPPORTED_KIND, rejected("https://host.example:443"))
        assertEquals(ProxyLinks.Problem.UNSUPPORTED_KIND, rejected("socks4://host.example:1080"))
        assertEquals(ProxyLinks.Problem.BAD_PORT, rejected("host.example"))
        assertEquals(ProxyLinks.Problem.BAD_PORT, rejected("host.example:99999"))
        assertEquals(ProxyLinks.Problem.BAD_HOST, rejected("socks5://bad host:1080"))
    }

    @Test
    fun parseAllSkipsBlanksAndComments() {
        val results = ProxyLinks.parseAll(
            """
            // my proxies
            socks5://a.example:1080

            ; old one
            b.example:8080
            nonsense
            """.trimIndent(),
            ProxyKind.HTTP,
        )
        assertEquals(3, results.size)
        val ok = results.filterIsInstance<ProxyLinks.Result.Parsed>()
        assertEquals(2, ok.size)
        assertEquals(ProxyKind.HTTP, ok[1].entry.kind)
    }

    @Test
    fun formatLeavesThePasswordOutUnlessAsked() {
        val e = ProxyEntry(kind = ProxyKind.SOCKS5, host = "h.example", port = 1080, username = "u:1", password = "p@ss")
        val plain = ProxyLinks.format(e)
        assertTrue(plain, !plain.contains("p%40ss") && !plain.contains("p@ss"))
        val full = ProxyLinks.format(e, includePassword = true)
        val back = parsed(full)
        assertEquals("u:1", back.username)
        assertEquals("p@ss", back.password)
        assertEquals("h.example", back.host)
    }

    @Test
    fun truncatedPercentEscapeDoesNotCrash() {
        ProxyLinks.parse("socks5://us%4:pa%@host.example:1080")
        ProxyLinks.parse("socks5://%")
    }
}
