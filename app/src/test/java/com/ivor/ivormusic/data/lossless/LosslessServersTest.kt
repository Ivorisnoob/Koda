package com.ivor.ivormusic.data.lossless

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Collections

class LosslessServersTest {

    private fun server(id: String, url: String = "https://$id.example/a/token", enabled: Boolean = true) =
        LosslessServer(id = id, url = url, enabled = enabled)

    private fun track(id: String) = LosslessTrack(
        id = id, title = "Song", artist = "Artist", album = "", durationSec = 200, format = "flac", quality = ""
    )

    // ---- The list and its store ----

    @Test
    fun `the list survives the store with names, secrets and switches`() {
        val servers = listOf(
            LosslessServer(id = "a", name = "Home NAS", url = "https://nas.example/a/t1/", secret = "s1"),
            LosslessServer(id = "b", url = "https://b.example/a/t2", enabled = false),
        )
        assertEquals(servers, LosslessServer.listFromJson(LosslessServer.listToJson(servers)))
    }

    @Test
    fun `broken entries are dropped and a repeated id keeps its first`() {
        val json = """[{"id":"a","url":"https://a.example"},{"url":"https://no-id.example"},
            {"id":"b"},{"id":"a","url":"https://again.example"},"nonsense"]"""
        val servers = LosslessServer.listFromJson(json)
        assertEquals(listOf("a"), servers.map { it.id })
        assertEquals("https://a.example", servers.single().url)
        assertTrue(LosslessServer.listFromJson("not json").isEmpty())
        assertTrue(LosslessServer.listFromJson(null).isEmpty())
    }

    @Test
    fun `the one server of older builds becomes an unnamed first entry`() {
        val legacy = LosslessServer.fromLegacy(" https://old.example/a/tok/ ", " secret ")!!
        assertEquals("https://old.example/a/tok/", legacy.url)
        assertEquals("secret", legacy.secret)
        assertEquals("", legacy.name)
        assertEquals("old.example", legacy.displayName)
        assertTrue(legacy.enabled)
        assertNull(LosslessServer.fromLegacy("  ", "secret"))
        assertNull(LosslessServer.fromLegacy(null, null))
    }

    @Test
    fun `a server is called by its name, else its host, never its token`() {
        assertEquals("Home", LosslessServer(id = "a", name = " Home ", url = "https://h.example/a/SECRET").displayName)
        assertEquals("h.example", LosslessServer(id = "a", url = "https://h.example/a/SECRET").displayName)
    }

    @Test
    fun `addresses are checked and compared loosely`() {
        assertTrue(LosslessServer.isServerAddress("https://a.example/a/t"))
        assertTrue(LosslessServer.isServerAddress("http://192.168.1.5:8080/a/t"))
        assertFalse(LosslessServer.isServerAddress("ftp://a.example"))
        assertFalse(LosslessServer.isServerAddress("a.example/a/t"))
        assertFalse(LosslessServer.isServerAddress(""))
        assertTrue(LosslessServer.sameAddress("https://A.example/a/t/", "https://a.example/a/t"))
        assertFalse(LosslessServer.sameAddress("https://a.example/a/t1", "https://a.example/a/t2"))
        assertFalse(LosslessServer.sameAddress("", ""))
    }

    @Test
    fun `only switched on servers with an address count`() {
        val config = LosslessConfig(
            servers = listOf(server("off", enabled = false), server("bad", url = "nope"), server("on"))
        )
        assertEquals(listOf("on"), config.activeServers.map { it.id })
        assertEquals("on", config.primaryServer?.id)
        assertTrue(config.isConfigured)
        assertFalse(LosslessConfig(servers = listOf(server("off", enabled = false))).isConfigured)
    }

    @Test
    fun `the fingerprint follows the order and the secrets of the servers asked`() {
        val a = server("a")
        val b = server("b")
        val base = LosslessConfig(servers = listOf(a, b))
        assertNotEquals(base.fingerprint, base.copy(servers = listOf(b, a)).fingerprint)
        assertNotEquals(base.fingerprint, base.copy(servers = listOf(a, b.copy(secret = "x"))).fingerprint)
        assertNotEquals(base.fingerprint, base.copy(lookupOrder = LosslessLookupOrder.ALL_AT_ONCE).fingerprint)
        // A rename changes nothing that was learnt.
        assertEquals(base.fingerprint, base.copy(servers = listOf(a.copy(name = "Home"), b)).fingerprint)
    }

    @Test
    fun `stored lookup order ids are frozen`() {
        assertEquals("in_order", LosslessLookupOrder.IN_ORDER.id)
        assertEquals("all_at_once", LosslessLookupOrder.ALL_AT_ONCE.id)
        assertEquals(LosslessLookupOrder.IN_ORDER, LosslessLookupOrder.fromId("unknown"))
    }

    // ---- Walking the list ----

    private fun chain(
        servers: List<LosslessServer>,
        order: LosslessLookupOrder,
        find: suspend (LosslessServer) -> LosslessTrack?,
        open: suspend (LosslessServer, LosslessTrack) -> LosslessSource = { s, _ -> LosslessSource.File("https://${s.id}/f.flac") },
        attempts: MutableList<Pair<String, LosslessAttempt>> = Collections.synchronizedList(mutableListOf()),
    ) = LosslessServerChain(servers, order, find, open, onAttempt = { s, a -> attempts += s.id to a })

    @Test
    fun `in order stops at the first server that has the song`() = runBlocking {
        val asked = mutableListOf<String>()
        val attempts = Collections.synchronizedList(mutableListOf<Pair<String, LosslessAttempt>>())
        val hit = chain(
            listOf(server("a"), server("b"), server("c")), LosslessLookupOrder.IN_ORDER,
            find = { s -> asked += s.id; if (s.id == "a") null else track(s.id) },
            attempts = attempts
        ).resolve()
        assertEquals("b", hit?.server?.id)
        assertEquals(listOf("a", "b"), asked)
        assertEquals(listOf("a" to LosslessAttempt.MISSING, "b" to LosslessAttempt.FOUND), attempts.toList())
    }

    @Test
    fun `a failing server is reported and the next one asked`() = runBlocking {
        val attempts = Collections.synchronizedList(mutableListOf<Pair<String, LosslessAttempt>>())
        val hit = chain(
            listOf(server("a"), server("b"), server("c")), LosslessLookupOrder.IN_ORDER,
            find = { s ->
                when (s.id) {
                    "a" -> throw LosslessAuthException(403)
                    "b" -> throw UnknownHostException("b")
                    else -> track(s.id)
                }
            },
            attempts = attempts
        ).resolve()
        assertEquals("c", hit?.server?.id)
        assertEquals(
            listOf("a" to LosslessAttempt.REFUSED, "b" to LosslessAttempt.UNREACHABLE, "c" to LosslessAttempt.FOUND),
            attempts.toList()
        )
    }

    @Test
    fun `a server that has the song but no address gives way to the next`() = runBlocking {
        val hit = chain(
            listOf(server("a"), server("b")), LosslessLookupOrder.IN_ORDER,
            find = { s -> track(s.id) },
            open = { s, _ ->
                if (s.id == "a") throw LosslessUnavailableException("no address")
                LosslessSource.File("https://b/f.flac")
            }
        ).resolve()
        assertEquals("b", hit?.server?.id)
    }

    @Test
    fun `a slow server is cut off at its share and the next one still answers`() = runBlocking {
        val attempts = Collections.synchronizedList(mutableListOf<Pair<String, LosslessAttempt>>())
        val hit = chain(
            listOf(server("slow"), server("quick")), LosslessLookupOrder.IN_ORDER,
            find = { s -> if (s.id == "slow") { delay(5_000); track(s.id) } else track(s.id) },
            attempts = attempts
        ).resolve(budgetMs = 2_000, perServerMs = 200)
        assertEquals("quick", hit?.server?.id)
        assertEquals("slow" to LosslessAttempt.TIMED_OUT, attempts.first())
    }

    @Test
    fun `all at once still lets rank decide`() = runBlocking {
        // The lower server answers first; the higher one has it too and wins.
        val hit = chain(
            listOf(server("first"), server("second")), LosslessLookupOrder.ALL_AT_ONCE,
            find = { s -> if (s.id == "first") delay(150); track(s.id) }
        ).resolve(budgetMs = 2_000)
        assertEquals("first", hit?.server?.id)
    }

    @Test
    fun `all at once falls to a lower server when the top one misses`() = runBlocking {
        val hit = chain(
            listOf(server("first"), server("second")), LosslessLookupOrder.ALL_AT_ONCE,
            find = { s -> if (s.id == "first") null else track(s.id) }
        ).find(budgetMs = 2_000)
        assertEquals("second", hit?.first?.id)
    }

    @Test
    fun `nobody has it is null`() = runBlocking {
        assertNull(chain(listOf(server("a"), server("b")), LosslessLookupOrder.ALL_AT_ONCE, find = { null }).resolve())
        assertNull(chain(emptyList(), LosslessLookupOrder.IN_ORDER, find = { track("x") }).resolve())
    }

    @Test
    fun `errors are told apart`() {
        assertEquals(LosslessAttempt.REFUSED, LosslessServerChain.classify(LosslessAuthException(401)))
        assertEquals(LosslessAttempt.MISSING, LosslessServerChain.classify(LosslessUnavailableException("x")))
        assertEquals(LosslessAttempt.UNREACHABLE, LosslessServerChain.classify(ConnectException()))
        assertEquals(LosslessAttempt.TIMED_OUT, LosslessServerChain.classify(SocketTimeoutException()))
        assertEquals(LosslessAttempt.FAILED, LosslessServerChain.classify(IOException("HTTP 500")))
        assertEquals(LosslessAttempt.UNREACHABLE, LosslessServerChain.classify(IOException("wrapped", UnknownHostException())))
    }
}
