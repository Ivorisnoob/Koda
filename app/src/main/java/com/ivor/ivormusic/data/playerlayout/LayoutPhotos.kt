package com.ivor.ivormusic.data.playerlayout

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.ivor.ivormusic.util.KLog
import com.ivor.ivormusic.util.decodePickedPhoto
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
            val picture = decodePickedPhoto(context, source) { width, height ->
                MAX_SIDE_PX.toFloat() / maxOf(width, height)
            } ?: return@withContext null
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
}
