package com.ivor.ivormusic.cloud

import com.ivor.ivormusic.data.KodaAvatar
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A friend's picture is somebody else's data, so reading a face out of it may never throw. */
class FacePictureTest {
    private val face = KodaAvatar(shape = 8, color = 11, eyes = 5, mouth = 0, extra = 3, blush = true)
    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    private val jfif = bytes(0xFF, 0xD8, 0xFF, 0xE0, 0, 4, 1, 2)
    private val rest = bytes(0xFF, 0xDB, 0, 3, 9, 0xFF, 0xDA, 0, 2, 7, 7, 0xFF, 0xD9)

    @Test fun `a face comes back out of the picture it was written into`() {
        val written = FacePicture.write(jfif + rest, face)
        assertEquals(face, FacePicture.read(written))
        // The header stays first and nothing else moves.
        assertArrayEquals(jfif, written.copyOfRange(0, jfif.size))
        assertArrayEquals(rest, written.copyOfRange(written.size - rest.size, written.size))
    }

    @Test fun `a picture without the JFIF header takes one too`() {
        val written = FacePicture.write(bytes(0xFF, 0xD8) + rest, face)
        assertEquals(face, FacePicture.read(written))
    }

    @Test fun `an ordinary picture has no face`() {
        assertNull(FacePicture.read(jfif + rest))
        assertNull(FacePicture.read(bytes(0x89, 0x50, 0x4E, 0x47, 1, 2, 3)))
    }

    @Test fun `a broken picture has no face, wherever it is cut`() {
        val written = FacePicture.write(jfif + rest, face)
        for (length in 0 until jfif.size + 4 + "koda-face:8.11.5.0.3.1".length) {
            assertNull(FacePicture.read(written.copyOfRange(0, length)))
        }
        assertNull(FacePicture.read(bytes(0xFF, 0xD8, 0xFF, 0xFE, 0, 0, 0, 0)))
        assertNull(FacePicture.read(bytes(0xFF, 0xD8, 0xFF, 0xFE, 0xFF, 0xFF, 0, 0)))
    }
}
