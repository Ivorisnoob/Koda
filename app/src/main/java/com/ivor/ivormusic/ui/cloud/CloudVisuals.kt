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
import androidx.compose.ui.graphics.Color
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

private fun layout(formation: CloudFormation, i: Int, n: Int, t: Float, since: Float, into: Target) {
    when (formation) {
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
    description: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val palette = remember(colors) {
        arrayOf(colors.onSurfaceVariant, colors.primary, colors.tertiary, colors.error)
    }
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

    LaunchedEffect(formation) {
        val before = current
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
                for (i in 0 until count) {
                    layout(f, i, count, t, since, target)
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
        modifier.semantics { if (description != null) contentDescription = description }
    ) {
        frame // Read, so every frame redraws.
        val scale = min(this.size.width, this.size.height) / 2f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        for (i in 0 until count) {
            val s = size[i] * scale
            if (s <= 0.2f || alpha[i] <= 0.01f) continue
            drawRoundRect(
                color = palette[tint[i]],
                topLeft = Offset(cx + px[i] * scale - s / 2f, cy + py[i] * scale - s / 2f),
                size = Size(s, s),
                cornerRadius = CornerRadius(s * 0.28f),
                alpha = alpha[i].coerceIn(0f, 1f),
            )
        }
    }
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
