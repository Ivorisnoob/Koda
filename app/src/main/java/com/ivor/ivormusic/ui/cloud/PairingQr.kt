package com.ivor.ivormusic.ui.cloud

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/**
 * The pairing link (koda-cloud pairing.md, "Starting") as a QR code's grid of
 * modules rather than a picture, so the field of squares can land on every
 * module one by one. Medium error correction, as Koda for iPhone draws it, so
 * either app's camera reads either app's code.
 */
class PairingQr private constructor(val side: Int, private val modules: BooleanArray) {

    fun isDark(column: Int, row: Int): Boolean = modules[row * side + column]

    /** The three 7 x 7 finder patterns, which the field draws as shapes of their own. */
    fun isFinder(column: Int, row: Int): Boolean =
        (column < 7 && row < 7) || (column >= side - 7 && row < 7) || (column < 7 && row >= side - 7)

    override fun equals(other: Any?): Boolean =
        other is PairingQr && other.side == side && other.modules.contentEquals(modules)

    override fun hashCode(): Int = 31 * side + modules.contentHashCode()

    companion object {
        fun of(link: String): PairingQr? = runCatching {
            val matrix = Encoder.encode(
                link, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"),
            ).matrix
            val side = matrix.width
            PairingQr(side, BooleanArray(side * side) { matrix.get(it % side, it / side).toInt() == 1 })
        }.getOrNull()
    }
}
