package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadedAudioMetadataTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun failedMetadataWritePreservesOriginalAndRemovesRejectedCopy() {
        val source = temporaryFolder.newFile("source.m4a").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }

        val result = createMetadataCopy(source, temporaryFolder.root) { copy ->
            copy.writeBytes(byteArrayOf(9, 9))
            error("MP4 offsets rejected")
        }

        assertTrue(result.isFailure)
        assertTrue(source.readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)))
        assertFalse(
            temporaryFolder.root.listFiles().orEmpty().any { it.name.startsWith("koda_tagged_") }
        )
    }

    @Test
    fun successfulMetadataWriteReturnsCopyAndPreservesOriginal() {
        val source = temporaryFolder.newFile("source.m4a").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }

        val result = createMetadataCopy(source, temporaryFolder.root) { copy ->
            copy.appendBytes(byteArrayOf(5, 6))
        }

        assertTrue(result.isSuccess)
        assertTrue(source.readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)))
        assertTrue(result.getOrThrow().readBytes().contentEquals(byteArrayOf(1, 2, 3, 4, 5, 6)))
    }

    @Test
    fun plainLyricsRemainPlainAndCollapseEmbeddedNewlines() {
        val lyrics = success(
            LyricsSyncType.PLAIN,
            LrcLine(-1L, " First\nline "),
            LrcLine(-1L, ""),
            LrcLine(-1L, "Second line")
        )

        val serialized = lyrics.toDownloadLyrics()
        val parsed = LyricsParser.parse(serialized)

        assertEquals("First line\nSecond line", serialized)
        assertNotNull(parsed)
        assertEquals(LyricsSyncType.PLAIN, parsed!!.syncType)
        assertEquals(listOf("First line", "Second line"), parsed.lines.map { it.text })
    }

    @Test
    fun lineSyncedLyricsRoundTripThroughLrc() {
        val lyrics = success(
            LyricsSyncType.LINE,
            LrcLine(1_230L, "Opening line"),
            LrcLine(3_661_990L, "Past an hour")
        )

        val serialized = lyrics.toDownloadLyrics()
        val parsed = LyricsParser.parse(serialized)

        assertEquals("[00:01.23]Opening line\n[61:01.99]Past an hour", serialized)
        assertNotNull(parsed)
        assertEquals(LyricsSyncType.LINE, parsed!!.syncType)
        assertEquals(listOf(1_230L, 3_661_990L), parsed.lines.map { it.timeMs })
        assertEquals(listOf("Opening line", "Past an hour"), parsed.lines.map { it.text })
    }

    @Test
    fun wordSyncedLyricsRoundTripThroughEnhancedLrc() {
        val lyrics = success(
            LyricsSyncType.WORD,
            LrcLine(
                timeMs = 10_000L,
                text = "Hello world",
                contentSpans = listOf(
                    LrcContentSpan(10_000L, "Hello ", 500L),
                    LrcContentSpan(10_500L, "world", 500L)
                )
            )
        )

        val serialized = lyrics.toDownloadLyrics()
        val parsed = LyricsParser.parse(serialized)

        assertEquals("[00:10.00]<00:10.00>Hello <00:10.50>world", serialized)
        assertNotNull(parsed)
        assertEquals(LyricsSyncType.WORD, parsed!!.syncType)
        assertEquals("Hello world", parsed.lines.single().text)
        assertEquals(listOf(10_000L, 10_500L), parsed.lines.single().contentSpans.map { it.timeMs })
        assertEquals(listOf("Hello ", "world"), parsed.lines.single().contentSpans.map { it.text })
    }

    @Test
    fun dashLayoutIsFragmentedAndPlainLayoutIsNot() {
        // YouTube's itag 140: ftyp, an empty moov, sidx, then moof/mdat pairs.
        val dash = temporaryFolder.newFile("dash.m4a").apply {
            writeBytes(box("ftyp", 16) + box("moov", 32) + box("sidx", 24) + box("moof", 40) + box("mdat", 64))
        }
        val plain = temporaryFolder.newFile("plain.m4a").apply {
            writeBytes(box("ftyp", 16) + box("moov", 32) + box("mdat", 64))
        }
        val garbage = temporaryFolder.newFile("garbage.m4a").apply { writeBytes(byteArrayOf(0, 0, 0, 2)) }

        assertTrue(isFragmentedMp4(dash))
        assertFalse(isFragmentedMp4(plain))
        assertFalse(isFragmentedMp4(garbage))
    }

    /** A box of [size] bytes: its header, then zeros. */
    private fun box(type: String, size: Int): ByteArray =
        java.nio.ByteBuffer.allocate(size).putInt(size).put(type.toByteArray(Charsets.ISO_8859_1)).array()

    private fun success(syncType: LyricsSyncType, vararg lines: LrcLine) =
        LyricsResult.Success(lines.toList(), "test", syncType)
}
