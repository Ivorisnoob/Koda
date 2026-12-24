package com.ivor.ivormusic.ui.player

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import com.ivor.ivormusic.data.playerlayout.LayoutSticker
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Koda's stickers, drawn rather than shipped as files so they wear the theme,
 * or the colour someone picked, at any size. Each is drawn in a 100 by 100
 * square. They carry no outline of their own: the die-cut edge is the block's
 * outline effect, which can be turned off.
 */

internal class StickerColors(
    val body: Color,
    /** What reads on [body]: faces and markings. */
    val line: Color,
    /** The lightest and the darkest tone the theme has. */
    val bright: Color,
    val dark: Color,
    val blush: Color,
) {
    val shade = lerp(body, dark, 0.2f)
    val gleam = lerp(body, bright, 0.55f)
}

@Composable
internal fun stickerColors(roles: RoleColors): StickerColors {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > scheme.onSurface.luminance()
    return StickerColors(
        body = roles.role,
        line = roles.onRole,
        bright = if (light) scheme.surface else scheme.onSurface,
        dark = if (light) scheme.onSurface else scheme.surface,
        blush = scheme.error,
    )
}

private fun outline(data: String): Path = PathParser().parsePathString(data).toPath()

private object StickerShapes {
    val heart = outline(
        "M50 90 C22 70 7 53 7 33 C7 18 18 9 30 9 C39 9 46 14 50 22 C54 14 61 9 70 9 " +
            "C82 9 93 18 93 33 C93 53 78 70 50 90Z"
    )
    val heartGleam = outline("M20 34 C20 27 24 22 31 21")
    val beam = outline("M36 24 L80 14 L80 26 L36 36Z")
    val bolt = outline("M59 10 L22 56 L45 56 L39 90 L78 42 L54 42Z")
    val moon = outline(
        "M60 8 C34 10 14 30 14 54 C14 77 33 94 57 92 C71 91 82 84 88 73 C64 78 45 62 45 41 C45 27 51 16 60 8Z"
    )
    val moonEye = outline("M24 55 C26 60 32 61 36 57")
    val moonSmile = outline("M36 70 C38 74 42 76 46 75")
    val cassetteFoot = outline("M25 82 L32 67 L68 67 L75 82Z")
    val star = Path().apply {
        for (point in 0 until 10) {
            val far = if (point % 2 == 0) 40f else 21f
            val angle = (point * 36f - 90f) * PI.toFloat() / 180f
            val x = 50f + far * cos(angle)
            val y = 53f + far * sin(angle)
            if (point == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** A four-pointed twinkle about zero, reaching 1 each way. */
    val twinkle = outline(
        "M0 -1 C0.1 -0.32 0.32 -0.1 1 0 C0.32 0.1 0.1 0.32 0 1 C-0.1 0.32 -0.32 0.1 -1 0 C-0.32 -0.1 -0.1 -0.32 0 -1Z"
    )
}

/** Draws [sticker] as large as it fits, in the middle. */
internal fun DrawScope.drawSticker(sticker: LayoutSticker, colors: StickerColors) {
    val side = size.minDimension
    if (side <= 0f) return
    translate((size.width - side) / 2f, (size.height - side) / 2f) {
        scale(side / 100f, side / 100f, pivot = Offset.Zero) {
            when (sticker) {
                LayoutSticker.HEART -> heart(colors)
                LayoutSticker.STAR -> star(colors)
                LayoutSticker.SPARKLES -> sparkles(colors)
                LayoutSticker.NOTE -> note(colors)
                LayoutSticker.VINYL -> vinyl(colors)
                LayoutSticker.CASSETTE -> cassette(colors)
                LayoutSticker.HEADPHONES -> headphones(colors)
                LayoutSticker.BOLT -> bolt(colors)
                LayoutSticker.MOON -> moon(colors)
                LayoutSticker.CLOUD -> cloud(colors)
                LayoutSticker.RAINBOW -> rainbow(colors)
                LayoutSticker.SMILE -> smile(colors)
                LayoutSticker.FLOWER -> flower(colors)
                // The cat draws itself; a drawing this plain stands in where it cannot.
                LayoutSticker.CAT_SLEEPING, LayoutSticker.CAT_SITTING -> smile(colors)
            }
        }
    }
}

private fun DrawScope.dot(x: Float, y: Float, radius: Float, color: Color) = drawCircle(color, radius, Offset(x, y))

private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, corner: Float, color: Color) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(corner))

private fun DrawScope.pen(path: Path, color: Color, width: Float) =
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))

/** Filled with its corners rounded off, by a line of its own colour round it. */
private fun DrawScope.soft(path: Path, color: Color, round: Float) {
    drawPath(path, color)
    pen(path, color, round)
}

private fun DrawScope.twinkle(x: Float, y: Float, reach: Float, color: Color) =
    translate(x, y) { scale(reach, reach, pivot = Offset.Zero) { drawPath(StickerShapes.twinkle, color) } }

/** Two eyes, a smile and pink cheeks, [s] times life size about ([x], [y]). */
private fun DrawScope.face(x: Float, y: Float, s: Float, color: Color, blush: Color) {
    for (side in intArrayOf(-1, 1)) {
        dot(x + side * 10f * s, y, 2.9f * s, color)
        dot(x + side * 16f * s, y + 6.5f * s, 3.6f * s, blush.copy(alpha = 0.45f))
    }
    drawArc(
        color, startAngle = 15f, sweepAngle = 150f, useCenter = false,
        topLeft = Offset(x - 5f * s, y - 1f * s), size = Size(10f * s, 9f * s),
        style = Stroke(2.6f * s, cap = StrokeCap.Round)
    )
}

private fun DrawScope.heart(c: StickerColors) {
    drawPath(StickerShapes.heart, c.body)
    pen(StickerShapes.heartGleam, c.gleam, 6f)
}

private fun DrawScope.star(c: StickerColors) {
    soft(StickerShapes.star, c.body, 13f)
    face(50f, 50f, 1f, c.line, c.blush)
}

private fun DrawScope.sparkles(c: StickerColors) {
    twinkle(42f, 56f, 38f, c.body)
    twinkle(78f, 24f, 20f, c.gleam)
    twinkle(80f, 78f, 13f, c.shade)
}

private fun DrawScope.note(c: StickerColors) {
    drawLine(c.body, Offset(36f, 28f), Offset(36f, 76f), 8f, StrokeCap.Round)
    drawLine(c.body, Offset(80f, 18f), Offset(80f, 66f), 8f, StrokeCap.Round)
    soft(StickerShapes.beam, c.body, 8f)
    for ((x, y) in listOf(26f to 78f, 70f to 68f)) rotate(-20f, Offset(x, y)) {
        drawOval(c.body, Offset(x - 15f, y - 11f), Size(30f, 22f))
        drawOval(c.gleam, Offset(x - 9f, y - 7f), Size(9f, 5f))
    }
}

private fun DrawScope.vinyl(c: StickerColors) {
    dot(50f, 50f, 46f, lerp(c.dark, c.body, 0.12f))
    for (sweep in intArrayOf(-70, 110)) drawArc(
        c.bright.copy(alpha = 0.16f), startAngle = sweep.toFloat(), sweepAngle = 34f, useCenter = true,
        topLeft = Offset(6f, 6f), size = Size(88f, 88f)
    )
    for (groove in floatArrayOf(40f, 34f, 28f)) {
        drawCircle(c.bright.copy(alpha = 0.18f), groove, Offset(50f, 50f), style = Stroke(1f))
    }
    dot(50f, 50f, 18f, c.body)
    drawCircle(c.line.copy(alpha = 0.5f), 12f, Offset(50f, 50f), style = Stroke(1.6f))
    dot(50f, 50f, 3.6f, c.line)
}

private fun DrawScope.cassette(c: StickerColors) {
    box(5f, 19f, 90f, 63f, 9f, c.body)
    box(13f, 26f, 74f, 36f, 5f, lerp(c.bright, c.body, 0.12f))
    box(13f, 33f, 74f, 4f, 0f, c.body)
    box(26f, 42f, 48f, 15f, 7.5f, c.dark)
    for (x in floatArrayOf(35f, 65f)) {
        dot(x, 49.5f, 5.5f, c.bright)
        dot(x, 49.5f, 2.2f, c.dark)
    }
    drawPath(StickerShapes.cassetteFoot, c.shade)
    for (x in floatArrayOf(39f, 50f, 61f)) dot(x, 75f, 2f, c.line)
}

private fun DrawScope.headphones(c: StickerColors) {
    drawArc(
        c.shade, startAngle = 180f, sweepAngle = 180f, useCenter = false,
        topLeft = Offset(17f, 14f), size = Size(66f, 76f), style = Stroke(9f, cap = StrokeCap.Round)
    )
    box(9f, 50f, 22f, 38f, 11f, c.body)
    box(69f, 50f, 22f, 38f, 11f, c.body)
    box(28f, 55f, 8f, 28f, 4f, c.shade)
    box(64f, 55f, 8f, 28f, 4f, c.shade)
    box(14f, 57f, 5f, 14f, 2.5f, c.gleam)
}

private fun DrawScope.bolt(c: StickerColors) {
    soft(StickerShapes.bolt, c.body, 9f)
    drawLine(c.gleam, Offset(52f, 26f), Offset(38f, 44f), 5f, StrokeCap.Round)
}

private fun DrawScope.moon(c: StickerColors) {
    drawPath(StickerShapes.moon, c.body)
    pen(StickerShapes.moonEye, c.line, 2.8f)
    pen(StickerShapes.moonSmile, c.line, 2.6f)
    dot(27f, 67f, 4f, c.blush.copy(alpha = 0.45f))
    twinkle(74f, 34f, 13f, c.gleam)
    twinkle(88f, 54f, 7f, c.gleam)
}

private fun DrawScope.puff(x: Float, y: Float, s: Float, color: Color) {
    dot(x - 22f * s, y + 5f * s, 17f * s, color)
    dot(x - 2f * s, y - 9f * s, 24f * s, color)
    dot(x + 23f * s, y + 3f * s, 19f * s, color)
    box(x - 39f * s, y + 2f * s, 81f * s, 20f * s, 10f * s, color)
}

private fun DrawScope.cloud(c: StickerColors) {
    puff(49f, 54f, 1.14f, c.body)
    face(49f, 57f, 1f, c.line, c.blush)
}

private fun DrawScope.rainbow(c: StickerColors) {
    listOf(43f to c.body, 33f to lerp(c.body, c.bright, 0.35f), 23f to lerp(c.body, c.bright, 0.65f))
        .forEach { (radius, color) ->
            drawArc(
                color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(50f - radius, 70f - radius), size = Size(radius * 2, radius * 2),
                style = Stroke(10.5f)
            )
        }
    puff(19f, 74f, 0.42f, c.bright)
    puff(80f, 74f, 0.42f, c.bright)
}

private fun DrawScope.smile(c: StickerColors) {
    dot(50f, 50f, 44f, c.body)
    drawArc(
        c.gleam, startAngle = 195f, sweepAngle = 50f, useCenter = false,
        topLeft = Offset(14f, 14f), size = Size(72f, 72f), style = Stroke(5f, cap = StrokeCap.Round)
    )
    face(50f, 47f, 1.75f, c.line, c.blush)
}

private fun DrawScope.flower(c: StickerColors) {
    for (petal in 0 until 6) {
        val angle = (petal * 60f - 90f) * PI.toFloat() / 180f
        dot(50f + 27f * cos(angle), 50f + 27f * sin(angle), 18f, c.body)
    }
    dot(50f, 50f, 20f, lerp(c.body, c.bright, 0.75f))
    face(50f, 48f, 0.85f, c.dark, c.blush)
}
