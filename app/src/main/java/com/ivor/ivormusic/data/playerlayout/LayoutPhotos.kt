package com.ivor.ivormusic.data.playerlayout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ivor.ivormusic.util.KLog
import com.ivor.ivormusic.util.decodePickedPhoto
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The pictures behind and on custom layouts, copied into the app so the original can
 * be moved or deleted. In the backup: [DIRECTORY] is on `BackupRepository`'s
 * list, so rename it there too.
 */
object LayoutPhotos {
    const val DIRECTORY = "player_backgrounds"
    private const val MAX_SIDE_PX = 2400
    /** For a photo piece, which is smaller than the screen. */
    const val PIECE_SIDE_PX = 1600
    private const val PHOTO = ".jpg"
    /** A picture with see-through parts, which a JPEG cannot hold. */
    private const val CUT_OUT = ".png"
    private const val UNSAVED_GRACE_MS = 24 * 60 * 60 * 1000L

    /** Whether [name] is one of ours. A layout read from a backup must not name a path. */
    fun isName(name: String): Boolean =
        (name.endsWith(PHOTO) || name.endsWith(CUT_OUT)) && isPlainStem(name.dropLast(4))

    /** The part before the dot in a name we made: never a separator, never a dot. */
    internal fun isPlainStem(stem: String): Boolean =
        stem.isNotEmpty() && stem.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }

    fun file(context: Context, name: String): File = File(File(context.filesDir, DIRECTORY), name)

    fun isCutOut(name: String): Boolean = name.endsWith(CUT_OUT)

    /** Copies [source] in no larger than [maxSide]; its name, or null when it is not a picture we can read. */
    suspend fun add(context: Context, source: Uri, maxSide: Int = MAX_SIDE_PX): String? = withContext(Dispatchers.IO) {
        try {
            val picture = decodePickedPhoto(context, source) { width, height ->
                maxSide.toFloat() / maxOf(width, height)
            } ?: return@withContext null
            val cutOut = picture.hasClearParts()
            val name = "${UUID.randomUUID()}${if (cutOut) CUT_OUT else PHOTO}"
            val target = file(context, name)
            target.parentFile?.mkdirs()
            target.outputStream().use {
                picture.compress(if (cutOut) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it)
            }
            name
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w("LayoutPhotos", "Could not use that photo", e)
            null
        }
    }

    /** The picture's width over its height, or null when it cannot be read. */
    suspend fun aspect(context: Context, name: String): Float? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file(context, name).path, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) bounds.outWidth / bounds.outHeight.toFloat() else null
    }

    /**
     * Whether anything shows through. Having an alpha channel is not enough:
     * every screenshot has one, and would be kept as a PNG many times the size.
     */
    private fun Bitmap.hasClearParts(): Boolean {
        if (!hasAlpha()) return false
        val row = IntArray(width)
        for (y in 0 until height step 2) {
            getPixels(row, 0, width, 0, y, width, 1)
            if (row.any { it ushr 24 < 250 }) return true
        }
        return false
    }

    /** Every picture and drawing [layouts] show, behind them or on them. */
    fun usedBy(layouts: List<PlayerLayout>): Set<String> =
        layouts.flatMap { layout ->
            layout.blocks.flatMap { listOfNotNull(it.photo, it.svg, it.svgOn) } + listOfNotNull(layout.paint.photo)
        }.toSet()

    /**
     * Deletes the pictures no saved layout uses. A recent one is left alone:
     * an editor may be holding it in a draft.
     */
    suspend fun prune(context: Context, layouts: List<PlayerLayout>) = withContext(Dispatchers.IO) {
        val used = usedBy(layouts)
        val cutoff = System.currentTimeMillis() - UNSAVED_GRACE_MS
        File(context.filesDir, DIRECTORY).listFiles().orEmpty()
            .filter { it.name !in used && it.lastModified() < cutoff }
            .forEach { it.delete() }
    }
}
