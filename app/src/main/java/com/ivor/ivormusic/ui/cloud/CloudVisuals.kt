package com.ivor.ivormusic.ui.cloud

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the field of squares draws. Every change starts from where each square
 * is and how it is moving, so a step never jumps: the squares fly from one
 * picture to the next on springs.
 */
sealed interface CloudFormation {
    /** A slowly turning globe: an account, in step. */
    data object Globe : CloudFormation
    /** Spiral arms: no account yet, or connecting. */
    data object Galaxy : CloudFormation
    /** A fast ring: working (syncing, finishing a pairing, recovering). */
    data object Ring : CloudFormation
    /**
     * The pairing QR code on its card, every module one square: they gather in
     * the middle and land from the centre out, then each finder draws itself.
     */
    data class Code(val qr: PairingQr) : CloudFormation
    /** Six digits as a dot matrix, to compare between two screens; [confirmed] lights them in the accent. */
    data class Digits(val digits: String, val confirmed: Boolean) : CloudFormation
    /** A check in a circle of squares, after a burst. */
    data object Check : CloudFormation
    /** Everything falls and greys; a "!" stays. */
    data object Fall : CloudFormation
}

private const val DIM = 0
private const val PRIMARY = 1
private const val ACCENT = 2
private const val ERROR = 3
/** The QR code's ink: dark on its white card, whatever the theme. */
private const val INK = 4

/** One square's target: where, how big, how bright, which colour. Unit space, -1..1 from the centre. */
private class Target {
    var x = 0f
    var y = 0f
    var size = 0.02f
    var alpha = 1f
    var tint = DIM
}

private fun hash(i: Int, salt: Int = 0): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xffff) / 65535f
}

/** 3x5 dot-matrix glyphs, rows top to bottom. */
private val GLYPHS = mapOf(
    '0' to "111101101101111", '1' to "010110010010111", '2' to "111001111100111",
    '3' to "111001111001111", '4' to "101101111001001", '5' to "111100111001111",
    '6' to "111100111101111", '7' to "111001010010010", '8' to "111101111101111",
    '9' to "111101111001111", '!' to "010010010000010",
)

/** The lit pixels of [text] as (column, row) in a grid, digits three wide with a gap, and a wider gap in the middle. */
private fun pixels(text: String): Pair<List<Pair<Int, Int>>, Int> {
    val out = ArrayList<Pair<Int, Int>>()
    var col = 0
    text.forEachIndexed { index, c ->
        if (index > 0) col += if (text.length == 6 && index == 3) 2 else 1
        val glyph = GLYPHS[c] ?: GLYPHS['0']!!
        for (r in 0 until 5) for (k in 0 until 3) if (glyph[r * 3 + k] == '1') out += (col + k) to r
        col += 3
    }
    return out to col
}

/** Where a QR code's modules go, nearest the centre first, in the field's unit space. */
private class CodePlan(qr: PairingQr) {
    val side = qr.side
    /** One module: the card is 86% of the field, the code inside it with a quiet zone of three modules a side. */
    val module = 1.72f / (side + 6)
    val xs: FloatArray
    val ys: FloatArray
    /** How far out each one is, 0 at the centre to 1 at the farthest: when it lands. */
    val order: FloatArray

    init {
        val middle = (side - 1) / 2f
        val points = ArrayList<Pair<Float, Float>>()
        for (row in 0 until side) for (column in 0 until side) {
            if (qr.isDark(column, row) && !qr.isFinder(column, row)) points += (column - middle) * module to (row - middle) * module
        }
        points.sortBy { (x, y) -> x * x + y * y }
        xs = FloatArray(points.size) { points[it].first }
        ys = FloatArray(points.size) { points[it].second }
        val far = points.maxOfOrNull { (x, y) -> sqrt(x * x + y * y) }?.coerceAtLeast(0.001f) ?: 1f
        order = FloatArray(points.size) { sqrt(xs[it] * xs[it] + ys[it] * ys[it]) / far }
    }

    val count get() = xs.size

    /** The finders' centres, in modules from the code's middle. */
    val finders = listOf(3f to 3f, side - 4f to 3f, 3f to side - 4f).map { (c, r) -> (c - (side - 1) / 2f) * module to (r - (side - 1) / 2f) * module }
}

private fun smoothstep(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/** Grows quickly past its size and back: an expressive arrival. */
private fun pop(x: Float): Float = 1f - exp(-6f * x) * cos(9f * x)

private fun layout(formation: CloudFormation, i: Int, n: Int, t: Float, since: Float, still: Boolean, code: CodePlan?, into: Target) {
    when (formation) {
        is CloudFormation.Code -> {
            val plan = code ?: return
            if (i < plan.count) {
                val release = 0.08f + plan.order[i] * 0.62f
                if (!still && since < release) {
                    // Waiting its turn: turning in a tight knot at the centre.
                    val a = i * 2.39996f + t * 2.4f
                    val r = 0.05f + plan.order[i] * 0.1f
                    into.x = cos(a) * r
                    into.y = sin(a) * r
                    into.size = 0.012f
                    into.alpha = 0.9f
                    into.tint = PRIMARY
                } else {
                    into.x = plan.xs[i]
                    into.y = plan.ys[i]
                    into.size = plan.module * 0.94f
                    into.alpha = 1f
                    into.tint = INK
                }
            } else {
                // Not needed: off past the card's edge, fading as it goes.
                val a = hash(i, 11) * 2f * PI.toFloat()
                into.x = cos(a) * 1.5f
                into.y = sin(a) * 1.5f
                into.size = 0.01f
                into.alpha = 0f
                into.tint = DIM
            }
        }
        CloudFormation.Globe -> {
            val phi = acos(1f - 2f * (i + 0.5f) / n)
            val theta = (PI * (1 + sqrt(5.0)) * i).toFloat() + t * 0.35f
            val x = cos(theta) * sin(phi)
            val y = cos(phi)
            val z = sin(theta) * sin(phi)
            // A slight tilt, so the poles read as a globe and not a disc.
            val ty = y * 0.94f - z * 0.34f
            val depth = (z + 1f) / 2f
            into.x = x * 0.8f
            into.y = ty * 0.8f
            into.size = 0.014f + depth * 0.02f
            into.alpha = 0.18f + depth * 0.82f
            into.tint = if (hash(i, 3) > 0.9f) ACCENT else if (depth > 0.45f) PRIMARY else DIM
        }
        CloudFormation.Galaxy -> {
            val arm = i % 3
            val r = sqrt((i / 3f) / (n / 3f))
            val spread = (hash(i) - 0.5f) * 0.35f * r
            val angle = arm * (2f * PI.toFloat() / 3f) + r * 4.2f + t * 0.3f + spread
            into.x = cos(angle) * r * 0.92f + (hash(i, 1) - 0.5f) * 0.06f
            into.y = sin(angle) * r * 0.92f * 0.82f + (hash(i, 2) - 0.5f) * 0.06f
            into.size = 0.012f + (1f - r) * 0.022f
            into.alpha = 0.25f + (1f - r) * 0.75f
            into.tint = if (r < 0.32f) ACCENT else if (r < 0.7f) PRIMARY else DIM
        }
        CloudFormation.Ring -> {
            val a = i.toFloat() / n * 2f * PI.toFloat() + t * 1.7f
            val wave = sin(a * 5f - t * 5f)
            val r = 0.62f + wave * 0.07f + (hash(i) - 0.5f) * 0.05f
            into.x = cos(a) * r
            into.y = sin(a) * r
            into.size = 0.016f + (wave + 1f) * 0.008f
            into.alpha = 0.35f + (wave + 1f) * 0.32f
            into.tint = if (wave > 0.55f) ACCENT else PRIMARY
        }
        is CloudFormation.Digits -> {
            val (lit, width) = pixels(formation.digits)
            val pitch = 1.76f / width
            val sub = pitch / 2f
            val needed = lit.size * 4
            if (i < needed) {
                val (col, row) = lit[i / 4]
                val q = i % 4
                into.x = -0.88f + col * pitch + (q % 2) * sub + sub * 0.5f
                into.y = (row - 2.5f) * pitch + (q / 2) * sub + sub * 0.5f
                into.size = sub * 0.84f
                into.alpha = 1f
                // Confirmed: the digits light left to right.
                val digit = lit[i / 4].first * formation.digits.length / max(width, 1)
                into.tint = if (formation.confirmed && since * 6f > digit) ACCENT else PRIMARY
            } else {
                val a = (i - needed).toFloat() / max(n - needed, 1) * 2f * PI.toFloat() + t * 0.2f
                val r = 0.97f + (hash(i) - 0.5f) * 0.08f
                into.x = cos(a) * r
                into.y = sin(a) * r * 0.62f
                into.size = 0.01f
                into.alpha = 0.22f
                into.tint = DIM
            }
        }
        CloudFormation.Check -> {
            val stroke = (n * 0.45f).toInt()
            if (i < stroke) {
                // Two strokes, sampled evenly along their length.
                val f = i.toFloat() / stroke
                val ax = -0.36f; val ay = 0.02f; val bx = -0.1f; val by = 0.28f; val cx = 0.4f; val cy = -0.3f
                val first = 0.36f
                if (f < first) {
                    val u = f / first
                    into.x = ax + (bx - ax) * u; into.y = ay + (by - ay) * u
                } else {
                    val u = (f - first) / (1f - first)
                    into.x = bx + (cx - bx) * u; into.y = by + (cy - by) * u
                }
                into.x += (hash(i) - 0.5f) * 0.035f
                into.y += (hash(i, 1) - 0.5f) * 0.035f
                into.size = 0.03f
                into.alpha = 1f
                into.tint = ACCENT
            } else {
                val a = (i - stroke).toFloat() / (n - stroke) * 2f * PI.toFloat() + t * 0.25f
                val r = 0.8f + sin(a * 8f + t * 2f) * 0.015f
                into.x = cos(a) * r
                into.y = sin(a) * r
                into.size = 0.018f
                into.alpha = 0.55f
                into.tint = ACCENT
            }
        }
        CloudFormation.Fall -> {
            val (lit, width) = pixels("!")
            val needed = lit.size * 4
            if (i < needed) {
                val pitch = 0.11f
                val sub = pitch / 2f
                val (col, row) = lit[i / 4]
                val q = i % 4
                into.x = (col - width / 2f) * pitch + (q % 2) * sub
                into.y = (row - 2.5f) * pitch + (q / 2) * sub
                into.size = sub * 0.84f
                into.alpha = 1f
                into.tint = ERROR
            } else {
                into.x = (hash(i) - 0.5f) * 1.9f
                into.y = 0.95f - hash(i, 4) * 0.12f
                into.size = 0.016f
                into.alpha = 0.28f
                into.tint = DIM
            }
        }
    }
}

/**
 * About four hundred squares that fly between [CloudFormation]s on springs:
 * Koda Cloud's picture of what is happening. With animations turned off in
 * Android's settings, they land at once.
 */
@Composable
fun SquaresField(
    formation: CloudFormation,
    modifier: Modifier = Modifier,
    count: Int = 420,
    /**
     * How many squares the shapes other than the QR code use. A QR code needs more than
     * those look right with, so the rest wait unseen in the middle until one is shown.
     */
    resting: Int = count,
    description: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val ink = remember(colors) { inkOf(colors.primary) to inkOf(colors.tertiary) }
    val palette = remember(colors, ink) {
        arrayOf(colors.onSurfaceVariant, colors.primary, colors.tertiary, colors.error, ink.first)
    }
    val shadow = colors.scrim
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val px = remember { FloatArray(count) { (hash(it, 7) - 0.5f) * 0.2f } }
    val py = remember { FloatArray(count) { (hash(it, 8) - 0.5f) * 0.2f } }
    val vx = remember { FloatArray(count) }
    val vy = remember { FloatArray(count) }
    val size = remember { FloatArray(count) { 0.01f } }
    val alpha = remember { FloatArray(count) }
    val tint = remember { IntArray(count) }
    val stiffness = remember { FloatArray(count) { 34f + hash(it, 9) * 46f } }
    val target = remember { Target() }
    var frame by remember { mutableLongStateOf(0L) }
    var changedAt by remember { mutableLongStateOf(0L) }
    var current by remember { mutableStateOf(formation) }
    // The QR code being shown, or the last one, while its card goes.
    var code by remember { mutableStateOf<CodePlan?>(null) }
    // How much of the card shows (0 to 1), and how long the formation has shown, for its steps.
    val card = remember { FloatArray(1) }
    val clock = remember { FloatArray(1) }

    LaunchedEffect(formation) {
        val before = current
        if (formation is CloudFormation.Code) code = CodePlan(formation.qr)
        current = formation
        changedAt = 0L
        // A check arrives with a burst: every square is flung outward first.
        if (formation == CloudFormation.Check && before != CloudFormation.Check && !still) {
            for (i in 0 until count) {
                val d = max(sqrt(px[i] * px[i] + py[i] * py[i]), 0.05f)
                vx[i] += px[i] / d * (1.6f + hash(i, 5) * 1.8f)
                vy[i] += py[i] / d * (1.6f + hash(i, 6) * 1.8f)
            }
        }
    }

    LaunchedEffect(Unit) {
        var last = 0L
        var start = 0L
        while (true) {
            withFrameNanos { now ->
                if (start == 0L) start = now
                if (changedAt == 0L) changedAt = now
                val dt = if (last == 0L) 0.016f else min((now - last) / 1e9f, 0.05f)
                last = now
                val t = (now - start) / 1e9f
                val since = (now - changedAt) / 1e9f
                val f = current
                val plan = code
                card[0] = if (f is CloudFormation.Code) {
                    if (still) 1f else min(1f, card[0] + dt / 0.4f)
                } else {
                    if (still) 0f else max(0f, card[0] - dt / 0.35f)
                }
                clock[0] = since
                for (i in 0 until count) {
                    if (f !is CloudFormation.Code && i >= resting) {
                        target.x = 0f; target.y = 0f; target.size = 0.005f; target.alpha = 0f; target.tint = DIM
                    } else {
                        layout(f, i, if (f is CloudFormation.Code) count else resting, t, since, still, plan, target)
                    }
                    if (still) {
                        px[i] = target.x; py[i] = target.y; vx[i] = 0f; vy[i] = 0f
                    } else {
                        val k = stiffness[i]
                        val c = 2f * sqrt(k) * 0.62f
                        vx[i] += (k * (target.x - px[i]) - c * vx[i]) * dt
                        vy[i] += (k * (target.y - py[i]) - c * vy[i]) * dt
                        px[i] += vx[i] * dt
                        py[i] += vy[i] * dt
                    }
                    val ease = if (still) 1f else min(dt * 6f, 1f)
                    size[i] += (target.size - size[i]) * ease
                    alpha[i] += (target.alpha - alpha[i]) * ease
                    tint[i] = target.tint
                }
                frame = now
            }
        }
    }

    Canvas(
        modifier
            // Its own layer, so the light passing over the code touches only what is drawn.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .semantics { if (description != null) contentDescription = description }
    ) {
        frame // Read, so every frame redraws.
        val scale = min(this.size.width, this.size.height) / 2f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val plan = code
        val presence = smoothstep(card[0])
        val arriving = current is CloudFormation.Code
        val since = clock[0]
        val inkBrush = Brush.linearGradient(
            listOf(ink.first, ink.second),
            start = Offset(cx - scale, cy - scale), end = Offset(cx + scale, cy + scale),
        )
        if (plan != null && presence > 0f) {
            drawCodeCard(plan, presence, arriving, since, still, scale, cx, cy, shadow)
        }
        for (i in 0 until count) {
            val s = size[i] * scale
            if (s <= 0.2f || alpha[i] <= 0.01f) continue
            val topLeft = Offset(cx + px[i] * scale - s / 2f, cy + py[i] * scale - s / 2f)
            val a = alpha[i].coerceIn(0f, 1f)
            if (tint[i] == INK) {
                drawRoundRect(inkBrush, topLeft, Size(s, s), CornerRadius(s * 0.24f), alpha = a)
            } else {
                drawRoundRect(palette[tint[i]], topLeft, Size(s, s), CornerRadius(s * 0.28f), alpha = a)
            }
        }
        if (plan != null && presence > 0f) {
            // A code bigger than the field has squares for: the rest is printed straight on.
            for (k in count until plan.count) {
                val s = plan.module * 0.94f * scale
                drawRoundRect(
                    inkBrush, Offset(cx + plan.xs[k] * scale - s / 2f, cy + plan.ys[k] * scale - s / 2f),
                    Size(s, s), CornerRadius(s * 0.24f), alpha = presence,
                )
            }
            drawFinders(plan, presence, arriving, since, still, scale, cx, cy, inkBrush)
            if (arriving && !still && presence >= 1f) drawShimmer(since, scale, cx, cy)
        }
    }
}

/** The darkest a camera needs on white: [color] taken towards black until it reads as ink. */
private fun inkOf(color: Color): Color {
    var ink = color
    var steps = 0
    while (ink.luminance() > 0.07f && steps < 24) {
        ink = lerp(ink, Color.Black, 0.12f)
        steps++
    }
    return ink
}

/** The card's side in the field's unit space at [presence], arriving with a pop or leaving a little larger. */
private fun cardSide(presence: Float, arriving: Boolean, since: Float, still: Boolean): Float = 1.72f * when {
    still -> 1f
    arriving -> 0.86f + 0.14f * pop(min(1f, since / 0.7f))
    else -> 1f + 0.06f * (1f - presence)
}

/**
 * The QR code's card. White is the one colour here not taken from the theme: a
 * camera reads a code as dark modules on light, so in a dark theme too the code
 * must sit on white.
 */
private fun DrawScope.drawCodeCard(
    plan: CodePlan, presence: Float, arriving: Boolean, since: Float, still: Boolean,
    scale: Float, cx: Float, cy: Float, shadow: Color,
) {
    val side = cardSide(presence, arriving, since, still) * scale
    val corner = side * 0.12f
    val left = cx - side / 2f
    val top = cy - side / 2f
    drawIntoCanvas { canvas ->
        val paint = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            alpha = (presence * 255).toInt()
            setShadowLayer(22.dp.toPx(), 0f, 8.dp.toPx(), shadow.copy(alpha = 0.18f * presence).toArgb())
        }
        canvas.nativeCanvas.drawRoundRect(left, top, left + side, top + side, corner, corner, paint)
    }
}

/** Each finder's ring draws itself around, then its centre lands, one corner after another. */
private fun DrawScope.drawFinders(
    plan: CodePlan, presence: Float, arriving: Boolean, since: Float, still: Boolean,
    scale: Float, cx: Float, cy: Float, ink: Brush,
) {
    val m = plan.module * scale
    val measure = PathMeasure()
    plan.finders.forEachIndexed { k, (fx, fy) ->
        var ring = 1f
        var centre = 1f
        var grow = 1f
        if (!still) {
            if (arriving) {
                ring = smoothstep((since - 0.5f - 0.12f * k) / 0.5f)
                centre = pop(((since - 0.85f - 0.12f * k) / 0.5f).coerceIn(0f, 1f))
            } else {
                grow = 1f + 0.12f * (1f - presence)
            }
        }
        val x = cx + fx * scale
        val y = cy + fy * scale
        val outer = 6f * m * grow
        if (ring > 0f) {
            val path = Path().apply {
                addRoundRect(RoundRect(x - outer / 2f, y - outer / 2f, x + outer / 2f, y + outer / 2f, CornerRadius(1.5f * m * grow)))
            }
            val drawn = if (ring < 1f) {
                measure.setPath(path, false)
                Path().also { measure.getSegment(0f, measure.length * ring, it, true) }
            } else path
            drawPath(drawn, ink, alpha = presence, style = Stroke(width = m * 0.98f * grow, cap = StrokeCap.Round))
        }
        val inner = 3f * m * grow * centre.coerceAtLeast(0f)
        if (inner > 0.3f) {
            drawRoundRect(ink, Offset(x - inner / 2f, y - inner / 2f), Size(inner, inner), CornerRadius(0.8f * m * grow * centre), alpha = presence)
        }
    }
}

/**
 * Light passing across the code every few seconds, only over its ink (the layer's
 * source-atop), faint enough that it always reads. White, as the card is: it is the
 * card's light, not the theme's.
 */
private fun DrawScope.drawShimmer(since: Float, scale: Float, cx: Float, cy: Float) {
    val e = since - 1.8f
    if (e <= 0f) return
    val cycle = (e % 4.2f) / 1.5f
    if (cycle >= 1f) return
    val half = 0.86f * scale
    val along = -1.3f + 2.6f * smoothstep(cycle)
    val band = half * 0.3f
    drawRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0f)),
            start = Offset(cx + along * half - band, cy + along * half - band),
            end = Offset(cx + along * half + band, cy + along * half + band),
        ),
        topLeft = Offset(cx - half, cy - half), size = Size(2f * half, 2f * half),
        blendMode = BlendMode.SrcAtop,
    )
}

/**
 * The pairing code as a row of split-flap tiles: each letter flickers through
 * a few others before it lands, left to right, the way a departures board
 * settles.
 */
@Composable
fun SplitFlapCode(code: String, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics { contentDescription = code.toList().joinToString(" ") },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        code.forEachIndexed { index, letter ->
            if (index == 4 && code.length == 8) Spacer(Modifier.width(8.dp))
            FlapTile(letter, settleAfterMs = 240L + index * 110L)
        }
    }
}

@Composable
private fun FlapTile(letter: Char, settleAfterMs: Long) {
    var shown by remember(letter) { mutableStateOf(' ') }
    LaunchedEffect(letter) {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        var waited = 0L
        var n = 0
        while (waited < settleAfterMs) {
            shown = alphabet[(n * 7 + letter.code) % alphabet.length]
            n++
            delay(55)
            waited += 55
        }
        shown = letter
    }
    val landed = shown == letter
    val lift by animateFloatAsState(
        if (landed) 1f else 0.94f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "flap",
    )
    Box(
        Modifier
            .size(width = 34.dp, height = 46.dp)
            .graphicsLayer { scaleX = lift; scaleY = lift }
            .clip(RoundedCornerShape(10.dp))
            .background(if (landed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = shown,
            transitionSpec = {
                (slideInVertically { -it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut())
            },
            label = "flapLetter",
        ) { c ->
            Text(
                c.toString(),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = 24.sp,
                color = if (c == letter) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The hinge across the middle of every flap.
        Box(
            Modifier
                .align(Alignment.Center)
                .size(width = 34.dp, height = 1.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
        )
    }
}

/** A short row of squares that breathe one after another: waiting on the other device. */
@Composable
fun WaitingSquares(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { tick = it }
        }
    }
    Canvas(modifier.size(width = 64.dp, height = 12.dp)) {
        val t = tick / 1e9f
        val s = this.size.height
        val gap = (this.size.width - s * 4) / 3f
        for (i in 0 until 4) {
            val wave = (sin(t * 5f - i * 0.8f) + 1f) / 2f
            val side = s * (0.55f + 0.45f * wave)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (s + gap) + (s - side) / 2f, (s - side) / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(side * 0.3f),
                alpha = 0.35f + 0.65f * wave,
            )
        }
    }
}
