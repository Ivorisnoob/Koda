package com.ivor.ivormusic.video.cast

import java.io.Closeable
import java.io.FileInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.Executors

/** One open file, one network interface, one receiver. No filesystem or URL routing. */
internal class CastFileServer(
    private val file: FileInputStream,
    local: InetAddress,
    private val receiver: InetAddress,
) : Closeable {
    private val size = file.channel.size().also { require(it > 0) }
    private val path = "/${UUID.randomUUID()}.mp4"
    private val listener = ServerSocket(0, 4, local)
    private val clients = mutableSetOf<Socket>()
    private val workers = Executors.newFixedThreadPool(4)
    val url = "http://${local.hostAddress}:${listener.localPort}$path"

    init {
        // Accept separately so a seek can start before the old transfer finishes.
        kotlin.concurrent.thread(name = "Video Cast", isDaemon = true) {
            while (!listener.isClosed) {
                val client = runCatching { listener.accept() }.getOrNull() ?: break
                synchronized(clients) {
                    if (listener.isClosed || client.inetAddress != receiver || clients.size >= 4) {
                        client.close()
                    } else {
                        clients.add(client)
                        workers.execute {
                            try {
                                client.use { serve(it) }
                            } catch (_: java.io.IOException) {
                                // The receiver closes the previous range on seek.
                            } finally {
                                synchronized(clients) { clients.remove(client) }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun close() {
        listener.close()
        synchronized(clients) {
            clients.forEach { runCatching { it.close() } }
            workers.shutdownNow()
        }
        file.close()
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = 5_000
        val input = socket.getInputStream().buffered()
        val output = socket.getOutputStream()
        fun reply(status: String, length: Long = 0, range: String = "") {
            output.write((
                "HTTP/1.1 $status\r\nConnection: close\r\nCache-Control: no-store\r\n" +
                    "Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n" +
                    "Access-Control-Allow-Headers: Range\r\nAccess-Control-Expose-Headers: Content-Range, Accept-Ranges\r\n" +
                    "Content-Type: video/mp4\r\nAccept-Ranges: bytes\r\nContent-Length: $length\r\n$range\r\n"
                ).toByteArray(Charsets.US_ASCII))
        }

        val headers = input.readHeaders() ?: return
        val request = headers.first().split(' ')
        if (request.size != 3 || request[1] != path) return reply("404 Not Found")
        val method = request.first()
        if (method == "OPTIONS") return reply("204 No Content")
        if (method != "HEAD" && method != "GET") return reply("405 Method Not Allowed")

        val ranges = headers.drop(1).filter { it.startsWith("Range:", ignoreCase = true) }
        val span = if (ranges.isEmpty()) 0L until size else {
            val raw = ranges.singleOrNull()?.substringAfter(':')?.trim().orEmpty()
            byteRange(raw, size) ?: return reply("416 Range Not Satisfiable", 0, "Content-Range: bytes */$size\r\n")
        }
        val remaining = span.last - span.first + 1
        if (ranges.isEmpty()) reply("200 OK", remaining)
        else reply("206 Partial Content", remaining, "Content-Range: bytes ${span.first}-${span.last}/$size\r\n")
        if (method == "HEAD") return

        var offset = span.first
        val buffer = ByteBuffer.allocate(64 * 1024)
        while (offset <= span.last) {
            buffer.clear()
            buffer.limit(minOf(buffer.capacity().toLong(), span.last - offset + 1).toInt())
            val count = file.channel.read(buffer, offset)
            if (count <= 0) break
            output.write(buffer.array(), 0, count)
            offset += count
        }
    }

    private fun InputStream.readHeaders(): List<String>? {
        val text = StringBuilder()
        repeat(16 * 1024) {
            val byte = read()
            if (byte < 0) return null
            text.append(byte.toChar())
            if (byte == 10 && text.endsWith("\r\n\r\n")) return text.toString().split("\r\n")
        }
        return null
    }
}

internal fun byteRange(value: String, size: Long): LongRange? {
    val match = Regex("bytes=([0-9]*)-([0-9]*)", RegexOption.IGNORE_CASE).matchEntire(value) ?: return null
    val (left, right) = match.destructured
    if (size <= 0) return null
    if (left.isEmpty()) {
        val count = right.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return (size - count).coerceAtLeast(0) until size
    }
    val first = left.toLongOrNull() ?: return null
    val last = if (right.isEmpty()) size - 1 else right.toLongOrNull() ?: return null
    return (first..minOf(last, size - 1)).takeUnless { it.isEmpty() }
}
