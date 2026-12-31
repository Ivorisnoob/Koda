package com.ivor.ivormusic.cloud

import com.ivor.ivormusic.data.KodaAvatar

/**
 * A Koda face inside the picture on a friends' card.
 *
 * The card carries one picture, a JPEG, and every released app checks that it
 * is one (koda-cloud `core/src/friends/social.rs`). So a face travels as a
 * small JPEG of itself with its six numbers in a comment segment: an app that
 * knows the comment draws the face from the numbers, at any size, and one that
 * doesn't shows the picture it always showed.
 */
internal object FacePicture {
    private const val PREFIX = "koda-face:"
    private const val COMMENT = 0xFE
    private const val JFIF = 0xE0
    private const val SCAN = 0xDA

    /** Longer than any face, and all of another app's comment that is ever read. */
    private const val LONGEST = 64

    /** [jpeg] with [face] written into it, or as it was when it isn't a JPEG. */
    fun write(jpeg: ByteArray, face: KodaAvatar): ByteArray {
        if (!isJpeg(jpeg)) return jpeg
        val text = (PREFIX + face.encode()).toByteArray(Charsets.US_ASCII)
        val length = text.size + 2
        // After the JFIF header when there is one, which has to come first.
        val at = if (marker(jpeg, 2) == JFIF) 4 + size(jpeg, 2) - 2 else 2
        if (at > jpeg.size) return jpeg
        val segment = byteArrayOf(0xFF.toByte(), COMMENT.toByte(), (length shr 8).toByte(), length.toByte()) + text
        return jpeg.copyOfRange(0, at) + segment + jpeg.copyOfRange(at, jpeg.size)
    }

    /** The face in [jpeg], of which the first few hundred bytes are enough; null in anyone's ordinary picture. */
    fun read(jpeg: ByteArray): KodaAvatar? {
        if (!isJpeg(jpeg)) return null
        var at = 2
        while (true) {
            val marker = marker(jpeg, at) ?: return null
            if (marker == SCAN) return null
            val size = size(jpeg, at)
            if (size < 2) return null
            val start = at + 4
            val end = at + 2 + size
            if (marker == COMMENT && size - 2 <= LONGEST && end <= jpeg.size) {
                val text = String(jpeg, start, end - start, Charsets.US_ASCII)
                if (text.startsWith(PREFIX)) return KodaAvatar.decode(text.removePrefix(PREFIX))
            }
            at = end
        }
    }

    private fun isJpeg(b: ByteArray) =
        b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()

    /** The segment marker at [at], or null past the end or off a segment. */
    private fun marker(b: ByteArray, at: Int): Int? =
        if (at + 3 < b.size && b[at] == 0xFF.toByte()) b[at + 1].toInt() and 0xFF else null

    private fun size(b: ByteArray, at: Int): Int =
        ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)
}
