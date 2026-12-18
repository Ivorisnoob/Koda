package com.ivor.ivormusic.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FlacPicturesTest {

    private val front = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
    private val back = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 9, 9)
    private val icon = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 7)

    @Test
    fun `reads a front cover picture block`() {
        val file = flac(streamInfo(), picture(type = 3, data = front, last = true))
        assertArrayEquals(front, read(file))
    }

    @Test
    fun `prefers the front cover over a back cover that comes first or last`() {
        assertArrayEquals(front, read(flac(streamInfo(), picture(4, back), picture(3, front, last = true))))
        assertArrayEquals(front, read(flac(streamInfo(), picture(3, front), picture(4, back, last = true))))
    }

    @Test
    fun `takes another picture when there is no front cover, and an icon only as a last resort`() {
        assertArrayEquals(back, read(flac(streamInfo(), picture(1, icon), picture(4, back, last = true))))
        assertArrayEquals(icon, read(flac(streamInfo(), picture(1, icon, last = true))))
        // An icon after a better picture is skipped unread, and the blocks after it still line up.
        val skipped = flac(streamInfo(), picture(4, back), picture(1, icon), padding(10), picture(3, front, last = true))
        assertArrayEquals(front, read(skipped))
    }

    @Test
    fun `reads past padding and an ID3 tag in front of the stream`() {
        val file = flac(streamInfo(), padding(4096), picture(3, front, last = true))
        assertArrayEquals(front, read(id3(300) + file))
    }

    @Test
    fun `reads a picture kept as a vorbis comment`() {
        val encoded = Base64.getEncoder().encodeToString(pictureBody(3, front))
        val comments = vorbisComments(listOf("TITLE=Song", "metadata_block_picture=$encoded"))
        assertArrayEquals(front, read(flac(streamInfo(), comments.withHeader(type = 4, last = true))))
    }

    @Test
    fun `ignores a picture that is only a link`() {
        val link = block(type = 6, body = pictureBody(3, "http://x/y.jpg".toByteArray(), mime = "-->"), last = true)
        assertNull(read(flac(streamInfo(), link)))
    }

    @Test
    fun `returns nothing for other formats, no picture, or a cut-off file`() {
        assertNull(read("ID3".toByteArray() + ByteArray(20)))
        assertNull(read("OggS".toByteArray() + ByteArray(20)))
        assertNull(read(flac(streamInfo(last = true))))
        val whole = flac(streamInfo(), picture(3, front, last = true))
        assertNull(read(whole.copyOf(whole.size - 2)))
        assertNull(read(ByteArray(0)))
    }

    @Test
    fun `album art uris are recognised by shape`() {
        assertEquals(42L, LocalArtwork.albumIdFromParts("content", "media", listOf("external", "audio", "albumart", "42")))
        assertNull(LocalArtwork.albumIdFromParts("content", "media", listOf("external", "audio", "albums", "42")))
        assertNull(LocalArtwork.albumIdFromParts("content", "media", listOf("external", "audio", "albumart", "0")))
        assertNull(LocalArtwork.albumIdFromParts("content", "other", listOf("external", "audio", "albumart", "42")))
        assertNull(LocalArtwork.albumIdFromParts("https", "media", listOf("external", "audio", "albumart", "42")))
    }

    private fun read(bytes: ByteArray) = FlacPictures.read(ByteArrayInputStream(bytes))

    private fun flac(vararg blocks: ByteArray) = "fLaC".toByteArray() + blocks.fold(ByteArray(0)) { a, b -> a + b }

    private fun streamInfo(last: Boolean = false) = block(type = 0, body = ByteArray(34), last = last)

    private fun padding(size: Int) = block(type = 1, body = ByteArray(size))

    private fun picture(type: Int, data: ByteArray, last: Boolean = false) =
        block(type = 6, body = pictureBody(type, data), last = last)

    private fun pictureBody(type: Int, data: ByteArray, mime: String = "image/jpeg"): ByteArray {
        val out = ByteArrayOutputStream()
        fun u32(v: Int) = out.write(byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte()))
        u32(type)
        u32(mime.length); out.write(mime.toByteArray())
        val description = "cover"
        u32(description.length); out.write(description.toByteArray())
        u32(500); u32(500); u32(24); u32(0)
        u32(data.size); out.write(data)
        return out.toByteArray()
    }

    private fun vorbisComments(entries: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        fun u32le(v: Int) = out.write(byteArrayOf(v.toByte(), (v ushr 8).toByte(), (v ushr 16).toByte(), (v ushr 24).toByte()))
        val vendor = "reference libFLAC"
        u32le(vendor.length); out.write(vendor.toByteArray())
        u32le(entries.size)
        entries.forEach { u32le(it.length); out.write(it.toByteArray()) }
        return out.toByteArray()
    }

    private fun ByteArray.withHeader(type: Int, last: Boolean) = block(type, this, last)

    private fun block(type: Int, body: ByteArray, last: Boolean = false): ByteArray {
        val first = (if (last) 0x80 else 0) or type
        return byteArrayOf(first.toByte(), (body.size ushr 16).toByte(), (body.size ushr 8).toByte(), body.size.toByte()) + body
    }

    /** An ID3v2.4 tag of [size] bytes after its header, size written syncsafe. */
    private fun id3(size: Int): ByteArray {
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 4, 0, 0,
            ((size ushr 21) and 0x7F).toByte(), ((size ushr 14) and 0x7F).toByte(),
            ((size ushr 7) and 0x7F).toByte(), (size and 0x7F).toByte(),
        )
        return header + ByteArray(size)
    }
}
