package com.ivor.ivormusic.ui.standby

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import com.ivor.ivormusic.R
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** How the Digital face draws its figures. Persisted by [id]: frozen, append only. */
internal enum class DigitStyle(val id: String, @StringRes val titleRes: Int) {
    BLOCK("block", R.string.standby_digits_block),
    OUTLINE("outline", R.string.standby_digits_outline),
    LINE("line", R.string.standby_digits_line),
    DOTS("dots", R.string.standby_digits_dots);

    companion object {
        fun fromId(id: String?): DigitStyle = entries.firstOrNull { it.id == id } ?: BLOCK
    }
}

/**
 * A figure as strokes through a unit box (x and y from 0 to 1). Drawn, not
 * typeset: these are the size of the screen, and a downloadable font that
 * arrives late or not at all would change the whole face.
 */
internal class DigitStroke(val points: List<Pair<Float, Float>>, val closed: Boolean = false)

private const val MID = 0.47f

internal val DIGIT_STROKES: Map<Char, List<DigitStroke>> = mapOf(
    '0' to listOf(DigitStroke(listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f), closed = true)),
    '1' to listOf(DigitStroke(listOf(0f to 0f, 1f to 0f, 1f to 1f))),
    '2' to listOf(DigitStroke(listOf(0f to 0f, 1f to 0f, 1f to MID, 0f to MID, 0f to 1f, 1f to 1f))),
    '3' to listOf(
        DigitStroke(listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f)),
        DigitStroke(listOf(0.25f to MID, 1f to MID)),
    ),
    '4' to listOf(
        DigitStroke(listOf(0f to 0f, 0f to MID, 1f to MID)),
        DigitStroke(listOf(1f to 0f, 1f to 1f)),
    ),
    '5' to listOf(DigitStroke(listOf(1f to 0f, 0f to 0f, 0f to MID, 1f to MID, 1f to 1f, 0f to 1f))),
    '6' to listOf(DigitStroke(listOf(1f to 0f, 0f to 0f, 0f to 1f, 1f to 1f, 1f to MID, 0f to MID))),
    '7' to listOf(DigitStroke(listOf(0f to 0f, 1f to 0f, 0.4f to 1f))),
    '8' to listOf(
        DigitStroke(listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f), closed = true),
        DigitStroke(listOf(0f to MID, 1f to MID)),
    ),
    '9' to listOf(DigitStroke(listOf(1f to MID, 0f to MID, 0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f))),
)

/** Width of a character's slot, as a fraction of the figures' height. */
internal fun digitSlotWidth(char: Char): Float = when (char) {
    ':' -> 0.17f
    '1' -> 0.29f
    else -> 0.46f
}

private const val SLOT_GAP = 0.075f

/** Width of [text] as a multiple of its height, with every figure at its widest, so the minute never resizes it. */
internal fun blockTimeAspect(text: String): Float {
    val slots = text.map { if (it == ':') digitSlotWidth(':') else digitSlotWidth('0') }
    return slots.sum() + SLOT_GAP * (slots.size - 1).coerceAtLeast(0)
}

/** [text] ("10:42", or just "10") as drawn figures [height] tall, each fading to its next value on its own. */
@Composable
internal fun BlockTime(
    text: String,
    height: Dp,
    style: DigitStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = text },
        horizontalArrangement = Arrangement.spacedBy(height * SLOT_GAP),
    ) {
        text.forEachIndexed { index, char ->
            // Keyed from the right: the minutes stay the minutes when the hour grows.
            key(text.length - index) {
                AnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        fadeIn(tween(420)) togetherWith fadeOut(tween(260)) using
                            SizeTransform(clip = false) { _, _ -> appleSpring(0.55f) }
                    },
                    label = "BlockDigit",
                ) { shown ->
                    Canvas(Modifier.size(width = height * digitSlotWidth(shown), height = height)) {
                        if (shown == ':') drawColon(style, color) else drawDigit(shown, style, color)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawColon(style: DigitStyle, color: Color) {
    val r = size.height * when (style) {
        DigitStyle.BLOCK, DigitStyle.OUTLINE -> 0.068f
        DigitStyle.LINE -> 0.03f
        DigitStyle.DOTS -> 0.036f
    }
    val stroke = if (style == DigitStyle.OUTLINE) Stroke(size.height * OUTLINE_WIDTH) else null
    listOf(0.29f, 0.71f).forEach { y ->
        val center = Offset(size.width / 2f, size.height * y)
        if (stroke != null) drawCircle(color, r, center, style = stroke) else drawCircle(color, r, center)
    }
}

private fun DrawScope.drawDigit(char: Char, style: DigitStyle, color: Color) {
    val strokes = DIGIT_STROKES[char] ?: return
    val weight = size.height * when (style) {
        DigitStyle.BLOCK, DigitStyle.OUTLINE -> 0.135f
        DigitStyle.LINE -> 0.035f
        DigitStyle.DOTS -> 0.072f
    }
    val inset = weight / 2f
    fun place(p: Pair<Float, Float>) = Offset(
        inset + p.first * (size.width - weight),
        inset + p.second * (size.height - weight),
    )
    if (style == DigitStyle.DOTS) {
        strokes.forEach { stroke -> dotsAlong(stroke.points.map(::place), stroke.closed, weight * 1.5f).forEach { drawCircle(color, inset, it) } }
        return
    }
    // One path for the whole figure, so a translucent colour does not show
    // where its strokes cross.
    val path = Path().apply {
        strokes.forEach { stroke ->
            stroke.points.map(::place).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            if (stroke.closed) close()
        }
    }
    val corners = PathEffect.cornerPathEffect(size.height * 0.1f)
    if (style != DigitStyle.OUTLINE) {
        drawPath(path, color, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = corners))
        return
    }
    // The figure's silhouette, then its inside taken back out, in a layer of
    // its own so the page behind is left alone.
    val canvas = drawContext.canvas
    canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint())
    drawPath(path, color, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = corners))
    drawPath(
        path,
        color,
        style = Stroke(weight - size.height * OUTLINE_WIDTH * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = corners),
        blendMode = androidx.compose.ui.graphics.BlendMode.Clear,
    )
    canvas.restore()
}

/** Dots on every corner and evenly between, about [gap] apart, none drawn twice. */
internal fun dotsAlong(points: List<Offset>, closed: Boolean, gap: Float): List<Offset> {
    val ends = if (closed) points + points.first() else points
    val dots = mutableListOf(points.first())
    ends.zipWithNext { a, b ->
        val n = max(1, (hypot(b.x - a.x, b.y - a.y) / gap).roundToInt())
        for (i in 1..n) dots += Offset(a.x + (b.x - a.x) * i / n, a.y + (b.y - a.y) * i / n)
    }
    return if (closed) dots.dropLast(1) else dots
}

private const val OUTLINE_WIDTH = 0.014f
