package com.ivor.ivormusic.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import com.ivor.ivormusic.util.KLog
import java.io.File
import java.io.InputStream

/**
 * Covers for songs on the device, read from the files themselves when Android's
 * media library has none.
 *
 * A device song's cover used to be only `content://media/.../audio/albumart/<id>`,
 * the thumbnail MediaStore makes for the album. MediaStore builds it with the
 * platform's own decoder from one file of the album, and when that comes back
 * empty (it does for some FLAC files, whose picture tag editors and other
 * players read without trouble) the URI throws and Koda showed a blank. Songs
 * found by the manual folder scan had no cover URI at all. Both now fall back to
 * the picture embedded in the file:
 *
 * - MediaStore songs keep the album art URI, so nothing that already shows a
 *   cover changes. Only when MediaStore has no picture for the album are the
 *   album's own files read, in track order, until one holds a picture.
 * - Songs from the manual scan get a `koda-art:` URI naming their file, read the
 *   same way.
 *
 * In-app images (Coil, through [LocalArtworkFetcher]) and the media session's
 * covers (notification, lock screen, Android Auto's now playing, through
 * [LocalArtworkBitmapLoader]) both resolve these, so the cover shows wherever a
 * cover shows. `koda-art:` URIs never leave the app: the car's browse lists are
 * given none, since another process cannot open them.
 */
object LocalArtwork {

    const val FILE_SCHEME = "koda-art"

    private const val TAG = "LocalArtwork"

    /** Files of an album tried before giving up on it: a cover is on the first, if anywhere. */
    private const val MAX_ALBUM_FILES = 8

    /** The cover URI for a file found by the manual scan. */
    fun uriForFile(path: String): Uri = Uri.Builder().scheme(FILE_SCHEME).path(path).build()

    fun isFileArt(uri: Uri?): Boolean = uri?.scheme == FILE_SCHEME

    /** The MediaStore album id an album art URI names, or null if it is not one. */
    fun mediaStoreAlbumId(uri: Uri): Long? =
        albumIdFromParts(uri.scheme, uri.authority, uri.pathSegments)

    /**
     * `content://media/<volume>/audio/albumart/<id>`, the shape SongRepository
     * builds from [MediaStore.Audio.Albums] (`.../audio/albums/<id>` is the
     * album row itself, not art, so it is left alone).
     */
    internal fun albumIdFromParts(scheme: String?, authority: String?, segments: List<String>): Long? {
        if (scheme != "content" || authority != MediaStore.AUTHORITY) return null
        if (segments.size != 4 || segments[1] != "audio" || segments[2] != "albumart") return null
        return segments[3].toLongOrNull()?.takeIf { it > 0 }
    }

    /**
     * The picture inside a `koda-art:` URI's file, or null. Blocking: call it
     * off the main thread.
     */
    fun readFileArt(uri: Uri): ByteArray? {
        if (!isFileArt(uri)) return null
        val path = uri.path?.takeIf { it.isNotEmpty() } ?: return null
        if (FileMemory.hasNone(path)) return null
        val file = File(path)
        if (!file.isFile) return null
        return readEmbedded(open = { file.inputStream() }) { retriever ->
            retriever.setDataSource(path)
        } ?: run {
            FileMemory.rememberNone(path)
            null
        }
    }

    /**
     * The first picture embedded in a file of MediaStore album [albumId], or
     * null. Blocking: call it off the main thread. Remembers an album found to
     * hold none, for this run, so a list full of coverless albums does not
     * reread their files each time a row scrolls back into view.
     */
    fun readAlbumArt(context: Context, albumId: Long): ByteArray? {
        // One lookup per album at a time: a list shows several songs of an
        // album at once, and each would otherwise read the same files.
        return synchronized(AlbumMemory.lockFor(albumId)) {
            AlbumMemory.coverSong(albumId)?.let { known ->
                if (known == AlbumMemory.NONE) return null
                readSongArt(context, known)?.let { return it }
            }
            // Null when the album could not be listed (permission taken away,
            // say): not remembered, since that says nothing about the files.
            val songIds = albumSongIds(context, albumId) ?: return null
            for (songId in songIds) {
                val picture = readSongArt(context, songId) ?: continue
                AlbumMemory.remember(albumId, songId)
                return picture
            }
            AlbumMemory.remember(albumId, AlbumMemory.NONE)
            null
        }
    }

    private fun readSongArt(context: Context, songId: Long): ByteArray? {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
        return readEmbedded(
            open = { context.contentResolver.openInputStream(uri) },
        ) { retriever -> retriever.setDataSource(context, uri) }
    }

    private fun albumSongIds(context: Context, albumId: Long): List<Long>? = try {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.ALBUM_ID} = ?",
            arrayOf(albumId.toString()),
            // Track 1 first: if only some files carry the picture, it is
            // most often the opening track.
            "${MediaStore.Audio.Media.TRACK} ASC",
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            buildList {
                while (size < MAX_ALBUM_FILES && cursor.moveToNext()) add(cursor.getLong(idColumn))
            }
        }
    } catch (e: Exception) {
        // Permission taken away, or a provider that refuses the query.
        KLog.d(TAG, "Could not list album $albumId: ${e.message}")
        null
    }

    /**
     * Koda's own FLAC reader first, as it is the case the platform gets wrong,
     * then the platform's decoder for every other format (MP3's APIC, MP4's
     * covr, and so on). A file that is not FLAC costs the reader four bytes.
     */
    private fun readEmbedded(
        open: () -> InputStream?,
        setSource: (MediaMetadataRetriever) -> Unit,
    ): ByteArray? {
        try {
            open()?.buffered()?.use { stream -> FlacPictures.read(stream) }?.let { return it }
        } catch (e: Exception) {
            KLog.d(TAG, "Could not read tags: ${e.message}")
        }
        val retriever = MediaMetadataRetriever()
        return try {
            setSource(retriever)
            retriever.embeddedPicture
        } catch (e: Exception) {
            KLog.d(TAG, "No embedded picture: ${e.message}")
            null
        } finally {
            // release() rather than close(): close() is API 29+.
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Which file of an album holds its picture, or that none does. Small and
     * for this run only: a song added later, or a cover added with a tag
     * editor, is seen the next time Koda starts.
     */
    private object AlbumMemory {
        const val NONE = -1L
        private const val CAPACITY = 512

        private val entries = object : LinkedHashMap<Long, Long>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Long>?): Boolean =
                size > CAPACITY
        }

        fun coverSong(albumId: Long): Long? = synchronized(entries) { entries[albumId] }

        fun remember(albumId: Long, songId: Long) {
            synchronized(entries) { entries[albumId] = songId }
        }

        private val locks = java.util.concurrent.ConcurrentHashMap<Long, Any>()

        fun lockFor(albumId: Long): Any = locks.getOrPut(albumId) { Any() }
    }

    /**
     * Files found to hold no picture, for this run: Coil does not remember a
     * failed load, so without this a coverless song from the folder scan was
     * read again every time its row came back into view.
     */
    private object FileMemory {
        private const val CAPACITY = 2048

        private val none = object : LinkedHashMap<String, Unit>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?): Boolean =
                size > CAPACITY
        }

        fun hasNone(path: String): Boolean = synchronized(none) { none.containsKey(path) }

        fun rememberNone(path: String) {
            synchronized(none) { none[path] = Unit }
        }
    }
}
