package com.ivor.ivormusic.data

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.util.Base64

/**
 * Reads the cover picture embedded in a FLAC file, without Android's decoder.
 *
 * Koda used to show only the cover Android's media library made for an album,
 * which it builds from the same platform decoder: when that decoder hands back
 * nothing for a FLAC file, the library has no cover and Koda showed a blank,
 * while tag editors and other players read the file's own PICTURE block and
 * show it. This reads that block directly, so the cover shows whatever the
 * platform made of the file.
 *
 * It walks only the metadata blocks at the head of the file and stops at the
 * first audio frame, so the cost is the tags, never the music. Pictures come
 * from PICTURE blocks and from base64 `METADATA_BLOCK_PICTURE` Vorbis comments
 * (what some taggers write, and what Ogg files carry). A file with a front
 * cover gets that one; otherwise the first picture that is not a 32-pixel file
 * icon; otherwise whatever picture there is. Android's decoder keeps the last
 * picture it meets, so a FLAC holding a front and a back cover could show the
 * back; this does not.
 *
 * A file with an ID3v2 tag stuck in front of `fLaC` (some rippers write one)
 * is read past it.
 */
internal object FlacPictures {

    /** FLAC's picture types (the ID3v2 APIC list). */
    private const val TYPE_FILE_ICON = 1
    private const val TYPE_OTHER_FILE_ICON = 2
    private const val TYPE_FRONT_COVER = 3

    private const val BLOCK_VORBIS_COMMENT = 4
    private const val BLOCK_PICTURE = 6
    private const val BLOCK_INVALID = 127

    /**
     * A metadata block's length is 24 bits, so 16 MiB is the format's own cap;
     * this is the guard against a corrupt length asking for more.
     */
    private const val MAX_BLOCK_BYTES = (1 shl 24) - 1

    /** Metadata blocks a sane file has; past this the file is not one. */
    private const val MAX_BLOCKS = 256

    private const val ID3_HEADER_BYTES = 10
    private const val MAX_ID3_TAGS = 4

    /** MIME types are a few dozen bytes; more means a damaged block. */
    private const val MAX_MIME_BYTES = 256L

    private const val VORBIS_PICTURE_KEY = "METADATA_BLOCK_PICTURE"

    /** One picture found in the file, with how good a cover it is. */
    private class Candidate(val data: ByteArray, val rank: Int)

    /**
     * The best cover in [input], which must start at the head of the file.
     * Null when it is not a FLAC stream or holds no picture. Never throws for
     * a malformed file: a cover is decoration, and a damaged tag must not stop
     * the song showing.
     */
    fun read(input: InputStream): ByteArray? {
        val data = DataInputStream(input)
        return try {
            if (!skipToFlacMarker(data)) return null
            var best: Candidate? = null
            for (index in 0 until MAX_BLOCKS) {
                val header = data.readUnsignedByte()
                val isLast = header and 0x80 != 0
                val type = header and 0x7F
                val length = readUInt24(data)
                if (type == BLOCK_INVALID) break
                when (type) {
                    BLOCK_PICTURE -> best = readPictureBlock(data, length, best)
                    BLOCK_VORBIS_COMMENT -> {
                        val block = readBlock(data, length) ?: break
                        vorbisPictures(block).forEach { best = better(best, it) }
                    }
                    else -> skipFully(data, length.toLong())
                }
                // A front cover cannot be beaten, so the rest is not worth reading.
                if (best?.rank == 0 || isLast) break
            }
            best?.data
        } catch (_: IOException) {
            null
        }
    }

    /**
     * Moves past `fLaC`, and past any ID3v2 tags ahead of it. False when the
     * stream is something else.
     */
    private fun skipToFlacMarker(data: DataInputStream): Boolean {
        repeat(MAX_ID3_TAGS + 1) {
            val marker = ByteArray(4)
            data.readFully(marker)
            if (marker.contentEquals(FLAC_MARKER)) return true
            if (marker[0] != 'I'.code.toByte() || marker[1] != 'D'.code.toByte() ||
                marker[2] != '3'.code.toByte()
            ) return false
            // marker[3] is the major version; then minor version, flags and
            // a four-byte syncsafe size of what follows the 10-byte header.
            val rest = ByteArray(ID3_HEADER_BYTES - marker.size)
            data.readFully(rest)
            val flags = rest[1].toInt() and 0xFF
            var size = 0L
            for (i in 2 until 6) size = (size shl 7) or (rest[i].toLong() and 0x7F)
            if (flags and 0x10 != 0) size += ID3_HEADER_BYTES // footer present
            skipFully(data, size)
        }
        return false
    }

    private fun better(current: Candidate?, found: Candidate?): Candidate? = when {
        found == null -> current
        current == null -> found
        found.rank < current.rank -> found
        else -> current
    }

    /** Lower is better: front cover, then any real picture, then icons. */
    private fun rankOf(type: Int): Int = when (type) {
        TYPE_FRONT_COVER -> 0
        TYPE_FILE_ICON, TYPE_OTHER_FILE_ICON -> 2
        else -> 1
    }

    /**
     * A PICTURE block read straight from the stream, so a large cover is held
     * once rather than as the block and then a copy of it, and one that would
     * not beat [current] is skipped unread. Always consumes exactly [length]
     * bytes, so the next block header is where it should be.
     */
    private fun readPictureBlock(data: DataInputStream, length: Int, current: Candidate?): Candidate? {
        var remaining = length.toLong()
        fun u32(): Long? {
            if (remaining < 4) return null
            remaining -= 4
            return data.readInt().toLong() and 0xFFFFFFFFL
        }
        fun skipRest(): Candidate? {
            skipFully(data, remaining)
            return current
        }

        val type = u32()?.toInt() ?: return skipRest()
        val mimeLength = u32() ?: return skipRest()
        if (mimeLength > remaining || mimeLength > MAX_MIME_BYTES) return skipRest()
        val mime = ByteArray(mimeLength.toInt()).also(data::readFully)
        remaining -= mimeLength
        val descriptionLength = u32() ?: return skipRest()
        if (descriptionLength > remaining) return skipRest()
        skipFully(data, descriptionLength)
        remaining -= descriptionLength
        repeat(4) { u32() ?: return skipRest() }
        val dataLength = u32() ?: return skipRest()
        val rank = rankOf(type)
        val wanted = dataLength in 1..remaining &&
            !mime.contentEquals(LINK_MIME) &&
            (current == null || rank < current.rank)
        if (!wanted) return skipRest()
        val picture = ByteArray(dataLength.toInt()).also(data::readFully)
        remaining -= dataLength
        skipFully(data, remaining)
        return Candidate(picture, rank)
    }

    /** A Vorbis picture comment's decoded payload: a PICTURE block's body. */
    private fun parsePicture(block: ByteArray): Candidate? {
        var offset = 0
        fun u32(): Long? {
            if (offset + 4 > block.size) return null
            var value = 0L
            repeat(4) { value = (value shl 8) or (block[offset++].toLong() and 0xFF) }
            return value
        }

        val type = u32()?.toInt() ?: return null
        val mimeLength = u32() ?: return null
        if (mimeLength > block.size - offset) return null
        val mime = String(block, offset, mimeLength.toInt(), Charsets.ISO_8859_1)
        offset += mimeLength.toInt()
        val descriptionLength = u32() ?: return null
        if (descriptionLength > block.size - offset) return null
        offset += descriptionLength.toInt()
        // Width, height, colour depth and palette size: not needed, the
        // image decoder reads the real ones from the picture itself.
        repeat(4) { u32() ?: return null }
        val dataLength = u32() ?: return null
        if (dataLength <= 0 || dataLength > block.size - offset) return null
        // "-->" marks a link to a picture elsewhere rather than the picture.
        if (mime == "-->") return null
        val picture = block.copyOfRange(offset, offset + dataLength.toInt())
        return Candidate(picture, rankOf(type))
    }

    /** Pictures carried as base64 `METADATA_BLOCK_PICTURE` comments. */
    private fun vorbisPictures(block: ByteArray): List<Candidate> {
        var offset = 0
        fun u32le(): Long? {
            if (offset + 4 > block.size) return null
            var value = 0L
            for (i in 3 downTo 0) value = (value shl 8) or (block[offset + i].toLong() and 0xFF)
            offset += 4
            return value
        }

        val vendorLength = u32le() ?: return emptyList()
        if (vendorLength > block.size - offset) return emptyList()
        offset += vendorLength.toInt()
        val count = u32le() ?: return emptyList()
        val found = mutableListOf<Candidate>()
        var index = 0L
        while (index < count) {
            val length = u32le() ?: break
            if (length > block.size - offset) break
            val start = offset
            offset += length.toInt()
            val keyLength = VORBIS_PICTURE_KEY.length
            if (length <= keyLength || block[start + keyLength] != '='.code.toByte()) {
                index++
                continue
            }
            val key = String(block, start, keyLength, Charsets.US_ASCII)
            if (key.equals(VORBIS_PICTURE_KEY, ignoreCase = true)) {
                val encoded = String(
                    block, start + keyLength + 1, length.toInt() - keyLength - 1, Charsets.US_ASCII
                )
                val decoded = runCatching { Base64.getMimeDecoder().decode(encoded) }.getOrNull()
                decoded?.let(::parsePicture)?.let(found::add)
            }
            index++
        }
        return found
    }

    private fun readUInt24(data: DataInputStream): Int =
        (data.readUnsignedByte() shl 16) or (data.readUnsignedByte() shl 8) or data.readUnsignedByte()

    private fun readBlock(data: DataInputStream, length: Int): ByteArray? {
        if (length < 0 || length > MAX_BLOCK_BYTES) return null
        return ByteArray(length).also(data::readFully)
    }

    /** `InputStream.skip` may skip less than asked, or nothing, without being at the end. */
    private fun skipFully(data: DataInputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = data.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (data.read() < 0) throw EOFException()
                remaining--
            }
        }
    }

    /** "-->": a link to a picture elsewhere rather than the picture. */
    private val LINK_MIME = byteArrayOf('-'.code.toByte(), '-'.code.toByte(), '>'.code.toByte())

    private val FLAC_MARKER = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())
}
