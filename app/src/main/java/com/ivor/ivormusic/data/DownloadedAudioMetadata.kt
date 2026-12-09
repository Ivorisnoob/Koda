package com.ivor.ivormusic.data

import android.graphics.BitmapFactory
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.flac.FlacTag
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.util.Locale

/**
 * Writes portable metadata into a completed M4A before it is published.
 *
 * Koda's private downloads JSON is an index, not a substitute for file tags:
 * files in public storage must retain their identity when opened in another
 * player or after Koda is uninstalled. Artwork and lyrics therefore live in
 * the M4A itself as well as in the optional companion files Koda keeps for
 * fast offline display.
 */
internal object DownloadedAudioMetadata {

    /**
     * Add portable tags without ever putting the downloaded media at risk.
     *
     * Some YouTube M4A layouts leave no free atom large enough for embedded
     * artwork. jaudiotagger then shifts the MP4 data and can reject its own
     * rewritten offsets. Performing that operation on the only downloaded
     * copy made an otherwise playable song fail. The caller can now publish
     * [sourceAudio] whenever this best-effort result fails.
     */
    fun writeCopy(
        sourceAudio: File,
        tempDirectory: File,
        song: Song,
        artworkFile: File?,
        lyrics: String?
    ): Result<File> = createMetadataCopy(sourceAudio, tempDirectory) { taggedCopy ->
        write(
            audioFile = taggedCopy,
            song = song,
            artworkFile = artworkFile,
            lyrics = lyrics
        )
    }

    private fun write(
        audioFile: File,
        song: Song,
        artworkFile: File?,
        lyrics: String?
    ) {
        val taggedAudio = AudioFileIO.read(audioFile)
        val tag = taggedAudio.tagOrCreateAndSetDefault

        tag.setField(FieldKey.TITLE, song.title.ifBlank { audioFile.nameWithoutExtension })
        song.artist.takeIf(String::isNotBlank)?.let { artist ->
            tag.setField(FieldKey.ARTIST, artist)
            tag.setField(FieldKey.ALBUM_ARTIST, artist)
        }
        song.album.takeIf(String::isNotBlank)?.let { tag.setField(FieldKey.ALBUM, it) }
        lyrics?.takeIf(String::isNotBlank)?.let { tag.setField(FieldKey.LYRICS, it) }

        artworkFile?.takeIf { it.isFile && it.length() > 0L }?.let { cover ->
            tag.deleteArtworkField()
            if (tag is FlacTag) {
                // [scar November 2026] FlacTag.setField(Artwork) reads the
                // picture's size through javax.imageio, which Android does not
                // have: NoClassDefFoundError, and a lossless download was
                // published with no tags at all. The picture block is built
                // directly, with the size Android reads from the JPEG itself.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(cover.path, bounds)
                tag.setField(
                    tag.createArtworkField(
                        cover.readBytes(),
                        FRONT_COVER_PICTURE_TYPE,
                        "image/jpeg",
                        "Cover",
                        bounds.outWidth.coerceAtLeast(0),
                        bounds.outHeight.coerceAtLeast(0),
                        24,
                        0
                    )
                )
            } else {
                tag.setField(
                    ArtworkFactory.createArtworkFromFile(cover).apply {
                        description = "Cover"
                        pictureType = FRONT_COVER_PICTURE_TYPE
                    }
                )
            }
        }

        taggedAudio.commit()
    }

    private const val FRONT_COVER_PICTURE_TYPE = 3
}

/**
 * Whether [file] is a fragmented MP4: any top-level `moof` box, the layout
 * YouTube serves its M4A audio in and jaudiotagger cannot tag (#386). Reads
 * only the box headers, walking from one to the next.
 */
internal fun isFragmentedMp4(file: File): Boolean = try {
    java.io.RandomAccessFile(file, "r").use { raf ->
        val length = raf.length()
        var position = 0L
        val header = ByteArray(16)
        var found = false
        while (!found && position + 8 <= length) {
            raf.seek(position)
            raf.readFully(header, 0, 8)
            var size = ((header[0].toLong() and 0xFF) shl 24) or
                ((header[1].toLong() and 0xFF) shl 16) or
                ((header[2].toLong() and 0xFF) shl 8) or
                (header[3].toLong() and 0xFF)
            val type = String(header, 4, 4, Charsets.ISO_8859_1)
            if (size == 1L && position + 16 <= length) {
                raf.readFully(header, 8, 8)
                size = (8 until 16).fold(0L) { acc, i -> (acc shl 8) or (header[i].toLong() and 0xFF) }
            } else if (size == 0L) {
                size = length - position
            }
            if (type == "moof") found = true
            if (size < 8) break
            position += size
        }
        found
    }
} catch (e: java.io.IOException) {
    false
}

/**
 * Copy first, enrich second, and remove a rejected copy. Kept independent of
 * jaudiotagger so the non-destructive fallback contract has a JVM unit test.
 */
internal fun createMetadataCopy(
    sourceAudio: File,
    tempDirectory: File,
    writer: (File) -> Unit
): Result<File> {
    var taggedCopy: File? = null
    return runCatching {
        // jaudiotagger picks its reader by extension: a lossless download is
        // a FLAC (Vorbis comments and a picture block), not an M4A.
        val extension = sourceAudio.extension.takeIf { it.equals("flac", ignoreCase = true) } ?: "m4a"
        File.createTempFile("koda_tagged_", ".$extension", tempDirectory).also { copy ->
            taggedCopy = copy
            sourceAudio.copyTo(copy, overwrite = true)
            writer(copy)
        }
    }.onFailure {
        taggedCopy?.delete()
    }
}

/**
 * Serialize the exact lyric fidelity the player chose into a portable LRC
 * payload. Word timings use Enhanced LRC tags, line timings use ordinary LRC,
 * and unsynchronised lyrics remain plain text. [LyricsParser] reads all three,
 * so a downloaded track does not lose word highlighting when played offline.
 */
internal fun LyricsResult.Success.toDownloadLyrics(): String = when (syncType) {
    LyricsSyncType.PLAIN -> lines
        .asSequence()
        .map { it.text.singleLine() }
        .filter(String::isNotBlank)
        .joinToString("\n")

    LyricsSyncType.LINE -> lines
        .asSequence()
        .filter { it.timeMs >= 0L && it.text.isNotBlank() }
        .joinToString("\n") { line ->
            "[${line.timeMs.toLrcTimestamp()}]${line.text.singleLine()}"
        }

    LyricsSyncType.WORD -> lines
        .asSequence()
        .filter { it.timeMs >= 0L && it.text.isNotBlank() }
        .joinToString("\n") { line ->
            buildString {
                append('[')
                append(line.timeMs.toLrcTimestamp())
                append(']')
                if (line.contentSpans.isEmpty()) {
                    append(line.text.singleLine())
                } else {
                    line.contentSpans.forEach { span ->
                        append('<')
                        append(span.timeMs.coerceAtLeast(0L).toLrcTimestamp())
                        append('>')
                        append(span.text.singleLine(preserveEdgeSpaces = true))
                    }
                    // LRC has no place for background vocals, so they follow
                    // the line, as other players expect them.
                    line.background.forEachIndexed { index, span ->
                        if (index == 0 && !endsWith(' ')) append(' ')
                        append('<')
                        append(span.timeMs.coerceAtLeast(0L).toLrcTimestamp())
                        append('>')
                        append(span.text.singleLine(preserveEdgeSpaces = true))
                    }
                }
            }
        }
}

private fun Long.toLrcTimestamp(): String {
    val safe = coerceAtLeast(0L)
    val minutes = safe / 60_000L
    val seconds = (safe % 60_000L) / 1_000L
    val centiseconds = (safe % 1_000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centiseconds)
}

private fun String.singleLine(preserveEdgeSpaces: Boolean = false): String {
    val collapsed = replace(Regex("[\\r\\n]+"), " ")
    return if (preserveEdgeSpaces) collapsed else collapsed.trim()
}
