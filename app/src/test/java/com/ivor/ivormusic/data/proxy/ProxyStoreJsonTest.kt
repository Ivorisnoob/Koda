package com.ivor.ivormusic.data.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProxyStoreJsonTest {

    @Test
    fun roundTripKeepsEverythingButTheSignIn() {
        val config = ProxyConfig(
            entries = listOf(
                ProxyEntry(id = "a", name = "Home", kind = ProxyKind.SOCKS5, host = "h.example", port = 1080,
                    username = "u", password = "secret"),
                ProxyEntry(id = "b", kind = ProxyKind.HTTP, host = "1.2.3.4", port = 3128),
            ),
            activeId = "a",
            enabled = true,
            fallback = ProxyFallback.DIRECT,
            bypass = listOf("example.org"),
        )
        val json = ProxyStoreJson.encode(config)
        assertFalse("no password in the plain store", json.contains("secret"))
        val back = ProxyStoreJson.decode(json)
        assertEquals(config.copy(entries = config.entries.map { it.copy(username = "", password = "") }), back)
    }

    @Test
    fun unknownKindsAreSkipped() {
        val json = """{"v":1,"enabled":true,"active":"x","fallback":"block","bypass":[],
            "entries":[{"id":"x","kind":"wireguard","host":"h","port":1},
                       {"id":"y","kind":"socks5","host":"h.example","port":1080}]}"""
        val back = ProxyStoreJson.decode(json)
        assertEquals(listOf("y"), back.entries.map { it.id })
    }

    @Test
    fun secretsRoundTrip() {
        val encoded = ProxyStoreJson.encodeSecret("user", "p\"a:ss")
        assertEquals("user" to "p\"a:ss", ProxyStoreJson.decodeSecret(encoded))
    }
}
