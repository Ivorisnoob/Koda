package com.ivor.ivormusic.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlin.math.roundToInt

/**
 * Read a picture the user picked, scaled down and the right way up.
 *
 * [scar December 2026] A phone usually stores a portrait photo lying on its
 * side with a note saying how to turn it, and `BitmapFactory` ignores the
 * note, so profile photos and playlist covers came out sideways. Anything that
 * copies a picked photo into the app reads it through here.
 *
 * Blocking; call it on IO. Throws what the decoder throws.
 *
 * @param scale how much to shrink a picture of this width and height. Never
 *   enlarges, and the result can be a little larger than asked for.
 */
internal fun decodePickedPhoto(context: Context, source: Uri, scale: (width: Int, height: Int) -> Float): Bitmap? {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Turns the picture itself, HEIC included.
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val by = scale(info.size.width, info.size.height)
            if (by < 1f) {
                decoder.setTargetSize(
                    (info.size.width * by).roundToInt().coerceAtLeast(1),
                    (info.size.height * by).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val by = scale(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (by * sample * 2 <= 1f) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null

    // A picture without the note, a PNG say, is already the right way up.
    val orientation = runCatching {
        resolver.openInputStream(source)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull()
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return decoded
    }
    val turn = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, turn, true)
}
