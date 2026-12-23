package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalScanIndexTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val song = ScannedFile("/music/a.mp3", size = 10, modified = 100, title = "A", track = 3)

    @Test
    fun `tags survive a restart and answer only for the same file`() {
        val file = folder.root.resolve("index.json")
        LocalScanIndex(file).apply { put(song); save() }

        val reopened = LocalScanIndex(file)
        assertEquals(song, reopened.find("/music/a.mp3", 10, 100))
        // Retagged or replaced: read it again.
        assertNull(reopened.find("/music/a.mp3", 11, 100))
        assertNull(reopened.find("/music/a.mp3", 10, 101))
    }

    @Test
    fun `a deleted file is forgotten and a damaged index starts empty`() {
        val file = folder.root.resolve("index.json")
        val index = LocalScanIndex(file)
        index.put(song)
        assertTrue(index.retain(emptySet()))
        assertTrue(index.all.isEmpty())

        file.writeText("[{\"path\":")
        assertTrue(LocalScanIndex(file).all.isEmpty())
    }
}
