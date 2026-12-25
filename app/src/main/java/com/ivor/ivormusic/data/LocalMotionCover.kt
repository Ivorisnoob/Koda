package com.ivor.ivormusic.data

import java.io.File

/**
 * The moving cover somebody keeps beside their music: an animated `cover.webp`
 * in the song's folder, and `cover-tall.webp` for the players that fill the
 * screen. The names are the ones Jellyfin and Navidrome already read.
 *
 * Nothing here touches the network, so it works in Local Only mode.
 */
internal object LocalMotionCover {
    data class Found(val square: File?, val tall: File?)

    /** Two small reads at most. Null when there is none, or Koda may not read the folder. */
    fun find(song: Song): Found? {
        if (song.source != SongSource.LOCAL) return null
        val folder = song.filePath?.takeIf { it.isNotBlank() }?.let { File(it).parentFile } ?: return null
        val square = File(folder, "cover.webp").takeIf(::isAnimated)
        val tall = File(folder, "cover-tall.webp").takeIf(::isAnimated)
        return if (square == null && tall == null) null else Found(square, tall)
    }

    /** From the header alone: a still `cover.webp` is common, and is already the ordinary cover. */
    private fun isAnimated(file: File): Boolean = runCatching {
        if (!file.isFile) return false
        val head = ByteArray(21)
        file.inputStream().use { input ->
            var read = 0
            while (read < head.size) {
                val n = input.read(head, read, head.size - read)
                if (n < 0) return false
                read += n
            }
        }
        fun text(at: Int) = String(head, at, 4, Charsets.US_ASCII)
        text(0) == "RIFF" && text(8) == "WEBP" && text(12) == "VP8X" && head[20].toInt() and ANIMATION_FLAG != 0
    }.getOrDefault(false)

    private const val ANIMATION_FLAG = 0x02
}
