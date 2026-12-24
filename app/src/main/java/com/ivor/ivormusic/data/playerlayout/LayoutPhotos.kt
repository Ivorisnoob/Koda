package com.ivor.ivormusic.data.playerlayout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.ivor.ivormusic.util.KLog
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The pictures behind custom layouts, copied into the app so the original can
 * be moved or deleted. In the backup: [DIRECTORY] is on `BackupRepository`'s
 * list, so rename it there too.
 */
object LayoutPhotos {
    const val DIRECTORY = "player_backgrounds"
    private const val MAX_SIDE_PX = 2400
    private const val UNSAVED_GRACE_MS = 24 * 60 * 60 * 1000L

    /** Whether [name] is one of ours. A layout read from a backup must not name a path. */
    fun isName(name: String): Boolean =
        name.endsWith(".jpg") && name.length > 4 &&
            name.dropLast(4).all { it in 'a'..'z' || it in '0'..'9' || it == '-' }

    fun file(context: Context, name: String): File = File(File(context.filesDir, DIRECTORY), name)

    /** Copies [source] in at a screen's size; its name, or null when it is not a picture we can read. */
    suspend fun add(context: Context, source: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val picture = decode(context, source) ?: return@withContext null
            val name = "${UUID.randomUUID()}.jpg"
            val target = file(context, name)
            target.parentFile?.mkdirs()
            target.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            name
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w("LayoutPhotos", "Could not use that photo", e)
            null
        }
    }

    /**
     * Deletes the pictures no saved layout uses. A recent one is left alone:
     * an editor may be holding it in a draft.
     */
    suspend fun prune(context: Context, layouts: List<PlayerLayout>) = withContext(Dispatchers.IO) {
        val used = layouts.mapNotNull { it.paint.photo }.toSet()
        val cutoff = System.currentTimeMillis() - UNSAVED_GRACE_MS
        File(context.filesDir, DIRECTORY).listFiles().orEmpty()
            .filter { it.name !in used && it.lastModified() < cutoff }
            .forEach { it.delete() }
    }

    private fun decode(context: Context, source: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Turns a phone's photo the right way up, which BitmapFactory does not.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE_PX) {
                    val scale = MAX_SIDE_PX.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = (maxOf(bounds.outWidth, bounds.outHeight) / MAX_SIDE_PX).coerceAtLeast(1)
        }
        return context.contentResolver.openInputStream(source)
            ?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}
