package com.ivor.ivormusic.data.playerlayout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import com.caverock.androidsvg.SVG
import com.ivor.ivormusic.util.KLog
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The SVG files on custom layouts, kept beside the photos ([LayoutPhotos]) as
 * they were given, so they are sharp at any size.
 *
 * Only shapes are ever drawn. AndroidSVG runs no script, and it opens a file or
 * an address a drawing points at only through a resolver, which Koda must never
 * register: a drawing someone was sent would then tell its author when it is
 * looked at.
 */
object LayoutDrawings {
    private const val DRAWING = ".svg"
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_SIDE_PX = 2048
    private const val LOOK_PX = 72

    sealed interface Added {
        /** [oneColor]: a plain icon, which can take the theme's colour with nothing lost. */
        class Drawing(val name: String, val aspect: Float, val oneColor: Boolean) : Added
        data object TooLarge : Added
        data object Unreadable : Added
    }

    /** Whether [name] is one of ours; see [LayoutPhotos.isName]. */
    fun isName(name: String): Boolean =
        name.endsWith(DRAWING) && LayoutPhotos.isPlainStem(name.removeSuffix(DRAWING))

    /** Copies [source] in, once it is known to draw something. */
    suspend fun add(context: Context, source: Uri): Added = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(source)?.use { input ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                while (buffer.size() <= MAX_BYTES) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return@withContext Added.Unreadable
            if (bytes.size > MAX_BYTES) return@withContext Added.TooLarge
            if (hasNestedEntities(bytes.decodeToString())) return@withContext Added.Unreadable
            val svg = parse(bytes) ?: return@withContext Added.Unreadable
            val box = svg.documentViewBox
            val look = draw(svg, LOOK_PX, LOOK_PX)
            val pixels = IntArray(LOOK_PX * LOOK_PX)
            look.getPixels(pixels, 0, LOOK_PX, 0, 0, LOOK_PX, LOOK_PX)
            // Nothing to see: empty, or made of parts the library cannot draw.
            if (pixels.none { it ushr 24 > 24 }) return@withContext Added.Unreadable
            val name = "${UUID.randomUUID()}$DRAWING"
            val target = LayoutPhotos.file(context, name)
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            Added.Drawing(name, (box.width() / box.height()).coerceIn(0.1f, 10f), isOneColor(pixels))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Throwable: a drawing nested deep enough runs out of stack or memory.
            KLog.w("LayoutDrawings", "Could not use that drawing", e)
            Added.Unreadable
        }
    }

    /** The drawing [name] fitted in the middle of [width] by [height], or null when it cannot be drawn. */
    suspend fun render(context: Context, name: String, width: Int, height: Int): Bitmap? =
        withContext(Dispatchers.Default) {
            try {
                val shrink = minOf(1f, MAX_SIDE_PX / maxOf(width, height).toFloat())
                parse(LayoutPhotos.file(context, name).readBytes())?.let { svg ->
                    draw(
                        svg,
                        (width * shrink).roundToInt().coerceAtLeast(1),
                        (height * shrink).roundToInt().coerceAtLeast(1)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                KLog.w("LayoutDrawings", "Could not draw $name", e)
                null
            }
        }

    /** Read, and set to fill whatever it is drawn into. Null when it does not say how large it is. */
    private fun parse(bytes: ByteArray): SVG? {
        val svg = SVG.getFromInputStream(bytes.inputStream())
        if (svg.documentViewBox == null) {
            val width = svg.documentWidth
            val height = svg.documentHeight
            if (width <= 0f || height <= 0f) return null
            svg.setDocumentViewBox(0f, 0f, width, height)
        }
        val box = svg.documentViewBox
        if (box.width() <= 0f || box.height() <= 0f) return null
        svg.setDocumentWidth("100%")
        svg.setDocumentHeight("100%")
        return svg
    }

    private fun draw(svg: SVG, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bitmap))
        return bitmap
    }

    /**
     * Whether an entity is built from other entities: the way a tiny file grows
     * to fill the memory. Illustrator writes entities too, but plain ones.
     */
    internal fun hasNestedEntities(text: String): Boolean = NestedEntity.containsMatchIn(text)

    private val NestedEntity = Regex("<!ENTITY[^>]*&(?!#)")

    /** Whether everything solid in these ARGB [pixels] is about the same colour. */
    internal fun isOneColor(pixels: IntArray): Boolean {
        val solid = pixels.filter { it ushr 24 > 200 }
        val first = solid.firstOrNull() ?: return true
        fun near(a: Int, b: Int, shift: Int) = abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) <= 24
        return solid.all { near(it, first, 16) && near(it, first, 8) && near(it, first, 0) }
    }
}
