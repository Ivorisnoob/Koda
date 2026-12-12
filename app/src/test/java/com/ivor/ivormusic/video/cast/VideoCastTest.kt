package com.ivor.ivormusic.video.cast

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.Socket
import java.net.URI

class VideoCastTest {
    @get:Rule val files = TemporaryFolder()
    private val phone = InetAddress.getByName("127.0.0.1")

    @Test fun onlyLocalMediaStoreItemsAreCandidates() {
        assertTrue(castCandidate(true, "content", "media"))
        assertFalse(castCandidate(false, "content", "media"))
        assertFalse(castCandidate(false, "https", "googlevideo.com"))
        assertFalse(castCandidate(true, "content", "third.party"))
        assertFalse(castCandidate(true, "file", null))
        assertFalse(castCandidate(true, "https", "media"))
    }

    @Test fun rejectsUnknownOrExcessiveCodecRequirements() {
        assertTrue(supportedAvc(100, 41, 1920, 1080, 30, 2, 2))
        assertTrue(supportedAvc(66, 30, 640, 360, 24, 2, 1))
        assertFalse(supportedAvc(110, 41, 1280, 720, 30, 2, 2))
        assertFalse(supportedAvc(100, 42, 1920, 1080, 60, 2, 2))
        assertFalse(supportedAvc(100, 41, 3840, 2160, 30, 2, 2))
        assertFalse(supportedAvc(77, 31, 1280, 720, 0, 2, 2))
        assertFalse(supportedAvc(77, 31, 1280, 720, 24, 5, 2))
        assertFalse(supportedAvc(77, 31, 1280, 720, 24, 2, 6))
    }

    @Test fun addressMustBeDirectlyReachableOnTheLan() {
        val local = InetAddress.getByName("192.168.9.5")
        fun reachable(ip: String, prefix: Int) = sameLan(local, InetAddress.getByName(ip), prefix)
        assertTrue(reachable("192.168.9.32", 24))
        assertTrue(reachable("192.168.8.20", 23))
        assertFalse(reachable("192.168.8.20", 24))
        assertFalse(reachable("192.168.9.5", 24))
        assertFalse(reachable("192.168.9.99", 0))
        assertFalse(reachable("8.8.8.8", 24))
        assertFalse(reachable("::1", 24))
    }

    @Test fun handlesLongOffsetsAndRejectsInvalidRanges() {
        assertEquals(4_000_000_000L..4_999_999_999L, byteRange("bytes=4000000000-", 5_000_000_000))
        assertEquals(0L..9L, byteRange("bytes=-15", 10))
        assertEquals(3L..9L, byteRange("bytes=3-999", 10))
        listOf("bytes=-0", "bytes=10-", "bytes=8-1", "items=0-1", "bytes=1-2,5-7",
            "bytes=-", "bytes=0-9223372036854775808").forEach { assertNull(it, byteRange(it, 10)) }
    }

    private fun request(uri: URI, method: String = "GET", range: String = "", path: String = uri.path): String =
        Socket(phone, uri.port).use { socket ->
            socket.soTimeout = 3000
            val headers = if (range.isEmpty()) "" else "Range: $range\r\n"
            socket.getOutputStream().write("$method $path HTTP/1.1\r\nHost: test\r\n$headers\r\n".toByteArray())
            socket.getInputStream().readBytes().decodeToString()
        }

    @Test fun receiverCanProbeAndSeekButCannotBrowseOrReuseTheGrant() {
        val file = files.newFile("private-name.mp4").apply { writeText("0123456789") }
        val stream = file.inputStream()
        val uri = CastFileServer(stream, phone, phone).use { server ->
            val uri = URI(server.url)
            assertFalse(server.url.contains("private-name"))
            assertTrue(request(uri, "HEAD").endsWith("Content-Length: 10\r\n\r\n"))
            assertTrue(request(uri, "OPTIONS").contains("204 No Content"))
            assertTrue(request(uri).endsWith("\r\n\r\n0123456789"))
            val partial = request(uri, range = "bytes=3-6")
            assertTrue(partial.contains("206 Partial Content"))
            assertTrue(partial.endsWith("Content-Range: bytes 3-6/10\r\n\r\n3456"))
            assertTrue(request(uri, range = "bytes=-2").endsWith("\r\n\r\n89"))
            assertTrue(request(uri, range = "bytes=10-").contains("416 Range Not Satisfiable"))
            assertTrue(request(uri, "POST").contains("405 Method Not Allowed"))
            assertTrue(request(uri, path = "/../private-name.mp4").contains("404 Not Found"))
            uri
        }
        assertFalse(stream.channel.isOpen)
        assertTrue(runCatching { request(uri) }.isFailure)
    }

    @Test fun knowingTheUrlDoesNotAuthorizeAnotherAddress() {
        val file = files.newFile().apply { writeText("private bytes") }
        CastFileServer(file.inputStream(), phone, InetAddress.getByName("127.0.0.2")).use {
            val reply = runCatching { request(URI(it.url)) }.getOrNull()
            assertTrue(reply.isNullOrEmpty())
        }
    }
}
