package com.ivor.ivormusic.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.ui.theme.currentWindowLayout
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** What the cat on an empty screen is doing. */
enum class CatMood {
    /** Asleep on a cushion with headphones on: there is nothing here yet. */
    Sleeping,

    /** Sitting up with its head on one side: something was looked for and not found. */
    Puzzled,

    /** Caught with the plug in its mouth: there is no internet. */
    Unplugged,
}

/**
 * The cat that keeps an empty screen company.
 *
 * It is drawn rather than shipped as a file, so it wears whatever palette Koda
 * is in: its coat is the theme's fixed primary roles, which hold one tone in
 * light and dark, so it is the same cat in both. It breathes, blinks, looks
 * about and flicks its tail, and a tap gets an answer: the sleeping one opens
 * an eye to see who that was, the puzzled one is delighted, and the one with
 * the plug cannot look at you.
 *
 * Decoration only. The words beside it say everything, so it has no content
 * description, and with animations removed it simply sits still.
 */
@Composable
fun KodaCat(
    mood: CatMood,
    modifier: Modifier = Modifier,
    height: Dp = catHeight(),
    /** False for a picture of the cat: it holds still and takes no touch. */
    live: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val coat = remember(scheme) { CatCoat.from(scheme) }
    val haptics = rememberKodaHaptics()
    val scope = rememberCoroutineScope()
    val scratch = remember { Path() }

    // Seconds since it appeared; read only while drawing. The start is a
    // moment with the eyes open, which is what stands when nothing moves.
    var time by remember { mutableFloatStateOf(STILL_MOMENT) }
    LaunchedEffect(live) {
        if (!live || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // Sixty a second is plenty for a cat, on any screen.
                if (now - last >= FRAME_NANOS) {
                    // A long gap is Koda coming back to the front, not time to catch up on.
                    time += ((now - last) / 1e9f).coerceAtMost(0.1f)
                    last = now
                }
            }
        }
    }

    // 0 left alone, 1 answering a tap.
    val answer = remember { Animatable(0f) }
    val squash = remember { Animatable(0f) }
    var tappedAt by remember { mutableFloatStateOf(Float.NEGATIVE_INFINITY) }
    var answering by remember { mutableStateOf<Job?>(null) }

    Canvas(
        modifier = modifier
            .height(height)
            .aspectRatio(VIEW_WIDTH / VIEW_HEIGHT)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.92f)
                scaleX = 1f + squash.value * 0.05f
                scaleY = 1f - squash.value * 0.07f
            }
            .pointerInput(mood, live) {
                if (!live) return@pointerInput
                detectTapGestures {
                    haptics.tick()
                    tappedAt = time
                    scope.launch {
                        squash.snapTo(1f)
                        squash.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMediumLow))
                    }
                    answering?.cancel()
                    answering = scope.launch {
                        answer.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
                        delay(ANSWER_MS)
                        answer.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                }
            }
    ) {
        val unit = size.width / VIEW_WIDTH
        scale(unit, unit, pivot = Offset.Zero) {
            val pen = CatPen(this, coat, scratch)
            when (mood) {
                CatMood.Sleeping -> translate(0f, 14f) { pen.sleeping(time, answer.value.coerceIn(0f, 1f)) }
                CatMood.Puzzled -> translate(0f, 8f) { pen.puzzled(time, answer.value, time - tappedAt) }
                CatMood.Unplugged -> translate(0f, 8f) { pen.unplugged(time, answer.value.coerceIn(0f, 1f)) }
            }
        }
    }
}

/** Smaller on a short window, so the words under it stay on the screen. */
@Composable
private fun catHeight(): Dp = if (currentWindowLayout().isShort) 104.dp else 156.dp

private const val VIEW_WIDTH = 248f
private const val VIEW_HEIGHT = 200f
private const val STILL_MOMENT = 1.4f
private const val FRAME_NANOS = 15_000_000L
private const val ANSWER_MS = 1500L
private const val TAU = (2 * PI).toFloat()

/** Every colour on the cat, worked out once per theme from the scheme's own roles. */
private class CatCoat(
    val fur: Color,
    val cream: Color,
    val ink: Color,
    val mark: Color,
    val rug: Color,
    val rugHigh: Color,
    val rugInk: Color,
    val iris: Color,
    val irisHigh: Color,
    /** Headphones, collar and tassels. */
    val gear: Color,
    /** Ears and cheeks. */
    val pink: Color,
    val heart: Color,
    val nose: Color,
    val shine: Color,
    val whisker: Color,
    val accent: Color,
) {
    val stripe = lerp(fur, mark, 0.46f)
    val shade = lerp(fur, mark, 0.14f)
    val body = Brush.verticalGradient(listOf(fur, shade), startY = 46f, endY = 184f)

    companion object {
        fun from(scheme: ColorScheme): CatCoat {
            val dark = scheme.background.luminance() < 0.5f
            val light = if (dark) scheme.onBackground else scheme.background
            val deep = if (dark) scheme.background else scheme.onBackground
            // A monochrome scheme turns its fixed roles inside out, pale ink on
            // dark fur, which draws a negative of a cat. It gets a grey coat.
            val inverted = scheme.primaryFixedDim.luminance() < scheme.onPrimaryFixed.luminance()
            fun grey(depth: Float) = lerp(light, deep, depth)

            val fur = if (inverted) grey(0.32f) else scheme.primaryFixedDim
            val cream = if (inverted) grey(0.1f) else scheme.primaryFixed
            val ink = if (inverted) grey(0.96f) else scheme.onPrimaryFixed
            val mark = if (inverted) grey(0.75f) else scheme.onPrimaryFixedVariant
            // The error roles are the one pink every palette has.
            val pink = if (dark) scheme.error else lerp(scheme.errorContainer, scheme.error, 0.25f)
            return CatCoat(
                fur = fur,
                cream = cream,
                ink = ink,
                mark = mark,
                rug = if (inverted) grey(0.45f) else scheme.secondaryFixedDim,
                rugHigh = if (inverted) grey(0.2f) else scheme.secondaryFixed,
                rugInk = if (inverted) grey(0.8f) else scheme.onSecondaryFixedVariant,
                iris = if (inverted) grey(0.3f) else scheme.tertiaryFixedDim,
                irisHigh = if (inverted) grey(0.08f) else scheme.tertiaryFixed,
                gear = if (inverted) grey(0.78f) else scheme.onTertiaryFixedVariant,
                pink = pink,
                heart = if (dark) scheme.error else lerp(scheme.errorContainer, scheme.error, 0.5f),
                nose = lerp(pink, ink, 0.28f),
                shine = lerp(cream, light, 0.6f),
                whisker = if (dark) cream.copy(alpha = 0.85f) else ink.copy(alpha = 0.5f),
                accent = if (dark) fur else lerp(mark, fur, 0.25f),
            )
        }
    }
}

/** The outlines that never change, in the cat's own 248 by 200 space. The head is centred on zero. */
private object CatShapes {
    private fun outline(data: String): Path = PathParser().parsePathString(data).toPath()

    val head = outline(
        "M-14 -34 C-5 -37 5 -37 14 -34 C34 -29 46 -13 47 3 C48 8 51 10 54 12 C51 14 48 14 46 14 " +
            "C47 17 49 20 50 22 C46 23 43 22 40 21 C32 33 16 38 0 38 C-16 38 -32 33 -40 21 " +
            "C-43 22 -46 23 -50 22 C-49 20 -47 17 -46 14 C-48 14 -51 14 -54 12 C-51 10 -48 8 -47 3 " +
            "C-46 -13 -34 -29 -14 -34Z"
    )
    val ear = outline(
        "M-46 -2 C-51 -22 -51 -42 -46 -54 C-44 -58 -40 -58 -36 -55 C-26 -49 -16 -41 -8 -31 " +
            "C-18 -20 -32 -8 -46 -2Z"
    )
    val earTip = outline(
        "M-46 -54 C-44 -58 -40 -58 -36 -55 C-33 -53 -30 -51 -27 -49 C-33 -47 -42 -44 -48.5 -40 " +
            "C-48.4 -46 -47.6 -51 -46 -54Z"
    )
    val earInner = outline("M-42 -14 C-45 -27 -45 -38 -42 -47 C-33 -42 -25 -36 -19 -29 C-25 -22 -33 -17 -42 -14Z")
    val earTufts = outline(
        "M-37 -16 C-37 -22 -37 -27 -39 -33 M-31 -20 C-31 -25 -32 -30 -34 -35 M-25 -24 C-26 -28 -27 -31 -28 -34"
    )
    val mask = outline(
        "M0 -16 C3 -10 5 -3 9 4 C20 5 30 12 30 24 C30 36 14 42 0 42 C-14 42 -30 36 -30 24 " +
            "C-30 12 -20 5 -9 4 C-5 -3 -3 -10 0 -16Z"
    )
    val browStripe = outline("M-3.2 -40 L3.2 -40 C3 -31 2 -25 0 -20 C-2 -25 -3 -31 -3.2 -40Z")
    val sideStripes = outline(
        "M8 -40 L15 -38 C14.5 -30 12.5 -25 9.5 -21.5 C8.5 -27 8 -33 8 -40Z " +
            "M50 -5 C43 -6 38 -5 33.5 -2 C38 0.6 44 1 50 0.5Z " +
            "M50 5.5 C44 5 39.5 6 35.5 9 C40 11 45 11.4 50 11Z"
    )
    val nose = outline(
        "M-4.8 9.4 C-3 8 3 8 4.8 9.4 C5.4 11.6 2 14.8 0 14.8 C-2 14.8 -5.4 11.6 -4.8 9.4Z"
    )
    val mouth = outline("M0 14.8 L0 18 C-1.4 22.4 -8 22.8 -10 18.6 M0 18 C1.4 22.4 8 22.8 10 18.6")
    val eyeShut = outline("M-8 0 C-5 6 5 6 8 0")
    val eyeGlad = outline("M-8 3 C-6 -6 6 -6 8 3")

    val band = outline("M-48 0 C-48 -26 -27 -39.5 0 -39.5 C27 -39.5 48 -26 48 0")
    val bandShine = outline("M-40 -23 C-32 -34 -18 -40.4 0 -40.8")
    val cup = outline("M41 -12 C41 -15 44 -16 47 -16 C55 -16 60 -8 60 2 C60 12 55 20 47 20 C44 20 41 19 41 16Z")
    val cupFace = outline("M50 -9 C54 -8 56 -3 56 2 C56 7 54 12 50 13Z")

    val cushion = outline(
        "M22 142 C18 128 46 124 124 124 C202 124 230 128 226 142 C230 158 210 167 124 167 C38 167 18 158 22 142Z"
    )
    val cushionTop = outline(
        "M28 138 C30 128 60 126 124 126 C188 126 218 128 220 138 C218 149 188 152 124 152 C60 152 30 149 28 138Z"
    )
    val cushionSeam = outline("M23 146 C32 157 70 160 124 160 C178 160 216 157 225 146")
    val tassel = outline("M0 3 L3 14 M0 3 L-2 15 M0 3 L6 12")
    val curled = outline(
        "M50 126 C42 84 82 46 134 46 C184 46 214 82 208 120 C205 140 176 146 128 146 C82 146 54 144 50 126Z"
    )
    val curledStripes = outline(
        "M110 40 L122 40 C124 56 122 70 114 82 C111 70 108 56 110 40Z " +
            "M134 40 L147 40 C150 58 149 74 141 88 C137 74 133 58 134 40Z " +
            "M160 42 L173 46 C175 62 173 76 164 90 C161 76 159 58 160 42Z " +
            "M186 56 L200 66 C196 78 190 88 180 96 C181 82 183 68 186 56Z " +
            "M212 88 L212 102 C203 106 195 109 186 110 C192 102 201 94 212 88Z"
    )
    val curledHaunch = outline("M146 143 C136 118 158 100 180 110 C190 115 195 124 194 134")
    val chinPaw = outline("M46 146 C40 146 37 141 40 136 C44 129 60 128 72 130 C80 132 82 142 76 146Z")
    val chinToes = outline("M47 145 L48 139.5 M54.5 145.6 L55 140")

    val sitting = outline(
        "M120 92 C98 92 90 106 86 122 C80 140 74 154 76 168 C78 180 92 182 120 182 " +
            "C148 182 162 180 164 168 C166 154 160 140 154 122 C150 106 142 92 120 92Z"
    )
    val sittingStripes = outline(
        "M170 118 C158 118 150 121 143 127 C152 131 162 131 172 128Z " +
            "M172 134 C160 134 153 137 147 143 C156 147 164 146 172 143Z"
    )
    val bib = outline(
        "M120 100 C104 100 98 108 100 122 L105 128 L104 134 L110 138 L111 146 L117 146 L120 154 " +
            "L123 146 L129 146 L130 138 L136 134 L135 128 L140 122 C142 108 136 100 120 100Z"
    )
    val haunch = outline("M146 184 C142 170 146 152 156 151 C168 151 173 168 170 177 C168 183 158 184 146 184Z")
    val haunchLine = outline("M145 178 C142 166 147 153 156 152")
    val backPaw = outline("M141 184 C139 177 146 174 154 174 C163 174 169 177 168 181 C167 184 160 185 152 185Z")
    val leg = outline("M122 184 C121 168 122 152 124 146 C130 142 138 146 139 154 C140 164 139 174 141 184Z")
    val frontPaw = outline(
        "M121 184 C120 176 125 171 131 171 C138 171 143 176 143 181 C143 185 140 186 132 186 C126 186 121 187 121 184Z"
    )
    val frontToes = outline("M128 185 L128.4 180.5 M135 185 L135 180.5")
    val collar = outline("M94 101 C102 113 138 113 146 101")

    val spark = outline("M0 -8 L0 -3 M7 -4 L3 -1.5 M-7 -4 L-3 -1.5")

    val zed = outline("M-6 -7 L6 -7 L-6 7 L6 7")
    val noteStem = outline("M0.2 6.4 L0.2 -9 C3 -5 8 -5 7.4 0")
    val question = outline("M-8 -8 C-8 -20 10 -20 9.5 -8 C9 -1 1 -1 1 7")
    val heart = outline(
        "M0 7 C-12 -1 -8 -10 -2.6 -9 C-1 -8.6 0 -7 0 -6 C0 -7 1 -8.6 2.6 -9 C8 -10 12 -1 0 7Z"
    )
}

/** How the face is set for one frame. */
private class CatFace(
    val leftOpen: Float,
    val rightOpen: Float,
    val glad: Boolean,
    val gazeX: Float,
    val gazeY: Float,
    val leftEar: Float,
    val rightEar: Float,
    val whiskers: Float,
)

private class CatPen(private val scope: DrawScope, private val coat: CatCoat, private val scratch: Path) {

    private fun DrawScope.fill(path: Path, color: Color) = drawPath(path, color)

    private fun DrawScope.line(path: Path, color: Color, width: Float) =
        drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))

    private fun DrawScope.oval(x: Float, y: Float, rx: Float, ry: Float, color: Color) =
        drawOval(color, topLeft = Offset(x - rx, y - ry), size = Size(rx * 2, ry * 2))

    /** Draws [block], then its reflection across the vertical line at [axis]. */
    private inline fun DrawScope.both(axis: Float = 0f, block: DrawScope.() -> Unit) {
        block()
        scale(-1f, 1f, pivot = Offset(axis, 0f)) { block() }
    }

    // ---- asleep on the cushion

    fun sleeping(t: Float, peek: Float) = with(scope) {
        val breath = (sin(t * TAU / 3.6f) + 1f) / 2f

        oval(124f, 167f, 104f, 8f, coat.ink.copy(alpha = 0.16f))
        fill(CatShapes.cushion, coat.rug)
        fill(CatShapes.cushionTop, coat.rugHigh)
        line(CatShapes.cushionSeam, coat.rugInk.copy(alpha = 0.35f), 1.6f)
        both(axis = 124f) {
            oval(227f, 146f, 4.5f, 4.5f, coat.gear)
            translate(227f, 146f) { line(CatShapes.tassel, coat.gear, 2f) }
        }

        scale(1f + breath * 0.006f, 1f + breath * 0.03f, pivot = Offset(128f, 146f)) {
            drawPath(CatShapes.curled, coat.body)
            clipPath(CatShapes.curled) {
                fill(CatShapes.curledStripes, coat.stripe)
                // The head's shadow, which is what lifts it off its own back.
                translate(85f, 110f) {
                    rotate(-7f, pivot = Offset(0f, 30f)) {
                        scale(1.1f, 1.12f, pivot = Offset.Zero) {
                            val shadow = coat.mark.copy(alpha = 0.3f)
                            fill(CatShapes.head, shadow)
                            both { fill(CatShapes.ear, shadow) }
                        }
                    }
                }
            }
            line(CatShapes.curledHaunch, coat.mark.copy(alpha = 0.4f), 2.2f)
        }

        // Wrapped round the front, with a flick of the tip every so often.
        val flickAt = t % 4.5f
        val flick = if (flickAt < 1f) sin(flickAt * TAU) * sin(flickAt * PI.toFloat()) * 9f else 0f
        tail(
            floatArrayOf(196f, 210f, 176f, 146f, 128f, 112f, 98f),
            floatArrayOf(132f, 153f, 156f, 152f, 150f, 150f - flick * 0.4f, 144f - flick),
            from = 19f, to = 15f, root = coat.shade,
        )

        fill(CatShapes.chinPaw, coat.cream)
        line(CatShapes.chinToes, coat.mark.copy(alpha = 0.6f), 1.6f)

        val twitchAt = (t + 1.2f) % 5f
        val twitch = if (twitchAt < 0.5f) sin(twitchAt * TAU * 2f) * 9f else 0f
        translate(82f, 108f - breath * 1.6f) {
            rotate(-7f + peek * 5f, pivot = Offset(0f, 30f)) {
                head(
                    CatFace(
                        leftOpen = 0f, rightOpen = peek * 0.85f, glad = false,
                        gazeX = 0.2f, gazeY = -0.2f,
                        leftEar = twitch, rightEar = peek * -6f, whiskers = breath * 1.2f,
                    )
                )
                headphones()
            }
        }

        // Two "z"s and a note, drifting up out of the headphones.
        for (i in 0..2) {
            val p = (t / 4.2f + i / 3f) % 1f
            val ink = coat.accent.copy(alpha = min(min(p * 5f, 1f), (1f - p) * 2.4f).coerceIn(0f, 1f))
            val grown = 0.42f + p * 0.6f
            translate(34f + sin(p * 5f + i * 2f) * 6f - p * 14f, 66f - p * 70f) {
                rotate(-10f + sin(p * 6f) * 10f, pivot = Offset.Zero) {
                    scale(grown, grown, pivot = Offset.Zero) {
                        if (i == 1) {
                            oval(-3.4f, 7f, 4.2f, 3.2f, ink)
                            line(CatShapes.noteStem, ink, 2.4f)
                        } else {
                            line(CatShapes.zed, ink, 3f)
                        }
                    }
                }
            }
        }
    }

    // ---- sitting up, looking for it

    fun puzzled(t: Float, answer: Float, sinceTap: Float) = with(scope) {
        val breath = (sin(t * TAU / 3f) + 1f) / 2f
        val glad = answer > 0.4f
        val sway = sin(t * TAU / 2.8f)
        sittingBody(breath, sway, sin(t * TAU / 2.8f - 1f))

        // The head goes over to one side, stays there thinking, then the other.
        val side = if (t % 7f < 3.5f) 1f else -1f
        val turn = ((t % 3.5f) * 2.6f).coerceAtMost(1f)
        val tilt = side * (turn * turn * (3f - 2f * turn) * 2f - 1f) * 9f
        val blinkAt = t % 3.9f
        val open = if (blinkAt < 0.2f) abs(blinkAt - 0.1f) / 0.1f else 1f
        translate(120f, 68f - breath * 1.2f) {
            rotate(tilt, pivot = Offset(0f, 34f)) {
                head(
                    CatFace(
                        leftOpen = open, rightOpen = open, glad = glad,
                        gazeX = tilt / 10f, gazeY = -0.35f,
                        leftEar = 1f - tilt * 0.45f, rightEar = 1f + tilt * 0.45f,
                        whiskers = sin(t * 3f) * 0.8f,
                    )
                )
            }
        }

        val asking = (1f - answer).coerceIn(0f, 1f)
        if (asking > 0f) {
            questionMark(188f, 34f, 1f, t, 0f, asking)
            questionMark(38f, 44f, 0.6f, t, 2f, asking)
        }
        for (i in 0..4) {
            val p = (sinceTap - i * 0.14f) / 1.3f
            if (p !in 0f..1f) continue
            val grown = 0.6f + p * 0.7f
            translate(48f + i * 36f + sin(p * 6f + i) * 5f, 46f - p * 38f) {
                scale(grown, grown, pivot = Offset.Zero) {
                    fill(CatShapes.heart, coat.heart.copy(alpha = min(1f, (1f - p) * 2.5f)))
                }
            }
        }
    }

    // ---- sitting up, and it was not me

    fun unplugged(t: Float, answer: Float) = with(scope) {
        val breath = (sin(t * TAU / 3f) + 1f) / 2f
        val sway = sin(t * TAU / 4f) * 0.5f

        sittingBody(breath, sway, sin(t * TAU / 4f - 1f) * 0.5f)

        // It looks at you, then away, and away for longer once tapped.
        val away = maxOf(answer, if (t % 5f > 2.4f) 1f else 0f)
        val blinkAt = t % 3.1f
        val open = if (blinkAt < 0.2f) abs(blinkAt - 0.1f) / 0.1f else 1f
        val headY = 69f - breath * 1.2f
        val turn = -3f - answer * 6f
        translate(120f, headY) {
            rotate(turn, pivot = Offset(0f, 34f)) {
                head(
                    CatFace(
                        leftOpen = open * 0.86f, rightOpen = open * 0.86f, glad = false,
                        gazeX = 0.1f + away, gazeY = 0.2f - away * 0.7f,
                        // Out to the sides, as ears go when a cat knows.
                        leftEar = -20f - answer * 8f, rightEar = -20f - answer * 8f,
                        whiskers = -1f,
                    )
                )
            }
        }

        // The lead: out of the plug, down past its chest and away over the
        // floor. Its top end follows the head round.
        val angle = turn * PI.toFloat() / 180f
        val fromX = 120f - 13f * cos(angle) + 11f * sin(angle)
        val fromY = headY + 34f - 13f * sin(angle) - 11f * cos(angle)
        scratch.rewind()
        scratch.moveTo(fromX, fromY)
        scratch.cubicTo(fromX - 34f, fromY + 2f, 50f, 112f, 58f, 142f)
        scratch.cubicTo(66f, 172f, 62f, 190f, 36f, 186f)
        scratch.cubicTo(18f, 183f, 8f, 170f, -2f, 176f)
        line(scratch, coat.gear, 8f)
        line(scratch, coat.irisHigh, 4.2f)

        translate(120f, headY) {
            rotate(turn, pivot = Offset(0f, 34f)) {
                for (y in PRONGS) {
                    drawLine(coat.gear, Offset(12f, y), Offset(25f, y), strokeWidth = 6f, cap = StrokeCap.Round)
                    drawLine(coat.shine, Offset(12f, y), Offset(25f, y), strokeWidth = 2.6f, cap = StrokeCap.Round)
                }
                drawRoundRect(coat.gear, Offset(-15f, 13.5f), Size(30f, 19f), CornerRadius(7f))
                drawRoundRect(coat.irisHigh, Offset(-13f, 15.5f), Size(26f, 15f), CornerRadius(5f))
                // Two teeth over the edge of it.
                both { drawLine(coat.shine, Offset(4.5f, 14.5f), Offset(4.5f, 18.5f), strokeWidth = 3.4f, cap = StrokeCap.Round) }

                // A spark off the prongs now and then.
                val sparkAt = t % 2.6f
                if (sparkAt < 0.5f) {
                    val lit = sin(sparkAt / 0.5f * PI.toFloat())
                    translate(35f + lit * 3f, 23f) {
                        rotate(90f, pivot = Offset.Zero) { line(CatShapes.spark, coat.accent.copy(alpha = lit), 2.6f) }
                    }
                }
            }
        }
    }

    /** Everything under the head of a cat that is sitting up. */
    private fun DrawScope.sittingBody(breath: Float, sway: Float, swayTip: Float) {
        oval(124f, 184f, 66f, 7f, coat.ink.copy(alpha = 0.16f))
        tail(
            floatArrayOf(150f, 184f, 206f, 200f, 196f, 186f + sway * 8f, 200f + swayTip * 14f),
            floatArrayOf(172f, 182f, 168f, 142f, 124f, 112f, 94f),
            from = 17f, to = 13f, root = coat.fur,
        )

        scale(1f + breath * 0.01f, 1f + breath * 0.012f, pivot = Offset(120f, 182f)) {
            drawPath(CatShapes.sitting, coat.body)
            clipPath(CatShapes.sitting) {
                both(axis = 120f) { fill(CatShapes.sittingStripes, coat.stripe) }
                oval(120f, 96f, 44f, 26f, coat.mark.copy(alpha = 0.2f))
                fill(CatShapes.bib, coat.cream)
            }
            both(axis = 120f) {
                fill(CatShapes.haunch, coat.fur)
                line(CatShapes.haunchLine, coat.mark.copy(alpha = 0.4f), 2f)
                fill(CatShapes.backPaw, coat.cream)
            }
            both(axis = 120f) {
                fill(CatShapes.leg, coat.fur)
                fill(CatShapes.frontPaw, coat.cream)
                line(CatShapes.frontToes, coat.mark.copy(alpha = 0.6f), 1.6f)
            }
            drawLine(
                coat.mark.copy(alpha = 0.35f), Offset(120f, 150f), Offset(120f, 182f),
                strokeWidth = 1.8f, cap = StrokeCap.Round,
            )
        }

        line(CatShapes.collar, coat.gear, 6.5f)
        rotate(sway * 8f, pivot = Offset(120f, 108f)) {
            oval(120f, 117f, 7.4f, 7.4f, coat.irisHigh)
            oval(117.6f, 114.4f, 2.2f, 1.8f, coat.shine.copy(alpha = 0.8f))
            drawLine(coat.gear, Offset(114f, 118f), Offset(126f, 118f), strokeWidth = 1.5f, cap = StrokeCap.Round)
            oval(120f, 121f, 1.5f, 1.5f, coat.gear)
        }
    }

    private fun DrawScope.questionMark(x: Float, y: Float, size: Float, t: Float, phase: Float, alpha: Float) {
        val ink = coat.accent.copy(alpha = alpha)
        translate(x, y + sin(t * 2.2f + phase) * 4f) {
            rotate(sin(t * 1.7f + phase) * 9f + 10f, pivot = Offset.Zero) {
                scale(size, size, pivot = Offset.Zero) {
                    line(CatShapes.question, ink, 5f)
                    oval(1f, 16f, 3.1f, 3.1f, ink)
                }
            }
        }
    }

    // ---- the parts both share

    /**
     * A tapering, banded tail along two joined curves: [xs] and [ys] are four
     * points of the first and, from the fourth, four of the second.
     */
    private fun DrawScope.tail(xs: FloatArray, ys: FloatArray, from: Float, to: Float, root: Color) {
        fun along(p: FloatArray, t: Float): Float {
            val start = if (t < 0.5f) 0 else 3
            val f = if (t < 0.5f) t * 2f else t * 2f - 1f
            val u = 1f - f
            return u * u * u * p[start] + 3f * u * u * f * p[start + 1] +
                3f * u * f * f * p[start + 2] + f * f * f * p[start + 3]
        }
        for (i in 0..TAIL_BEADS) {
            val t = i / TAIL_BEADS.toFloat()
            val radius = (from + (to - from) * t) / 2f
            val color = when {
                t > 0.86f -> coat.cream
                t > 0.12f && (t * 9f) % 1f < 0.36f -> coat.stripe
                // Starts in the colour of the body it comes out of.
                t < 0.2f -> lerp(root, coat.fur, t * 5f)
                else -> coat.fur
            }
            drawCircle(color, radius, Offset(along(xs, t), along(ys, t)))
        }
    }

    private fun DrawScope.head(face: CatFace) {
        ear(face.leftEar)
        scale(-1f, 1f, pivot = Offset.Zero) { ear(face.rightEar) }

        fill(CatShapes.head, coat.fur)
        clipPath(CatShapes.head) {
            oval(0f, 46f, 44f, 20f, coat.shade)
            fill(CatShapes.mask, coat.cream)
            fill(CatShapes.browStripe, coat.stripe)
            both { fill(CatShapes.sideStripes, coat.stripe) }
        }
        both { oval(31f, 14f, 6.6f, 4.2f, coat.pink.copy(alpha = 0.55f)) }

        eye(-1f, face.leftOpen, face)
        eye(1f, face.rightOpen, face)

        fill(CatShapes.nose, coat.nose)
        oval(-1.4f, 10.4f, 1.5f, 0.8f, coat.shine.copy(alpha = 0.7f))
        if (face.glad) {
            scratch.rewind()
            scratch.moveTo(-4.5f, 19.5f)
            scratch.cubicTo(-3f, 28.8f, 3f, 28.8f, 4.5f, 19.5f)
            scratch.close()
            fill(scratch, coat.ink)
            oval(0f, 24f, 2.6f, 1.6f, coat.pink)
        }
        line(CatShapes.mouth, coat.ink, 1.9f)

        val speck = coat.ink.copy(alpha = 0.45f)
        val w = face.whiskers
        scratch.rewind()
        scratch.moveTo(24f, 13f)
        scratch.cubicTo(36f, 10f + w, 48f, 7f + w, 60f, 7f + w * 2f)
        scratch.moveTo(24.5f, 17f)
        scratch.cubicTo(38f, 17f + w, 50f, 17.5f + w, 62f, 19f + w * 2f)
        scratch.moveTo(23.5f, 21f)
        scratch.cubicTo(34f, 23.5f + w, 46f, 27f + w, 56f, 31f + w * 2f)
        both {
            oval(13f, 14.5f, 0.9f, 0.9f, speck)
            oval(16.5f, 17.6f, 0.9f, 0.9f, speck)
            oval(12.6f, 19.5f, 0.9f, 0.9f, speck)
            line(scratch, coat.whisker, 1.2f)
        }
    }

    private fun DrawScope.ear(angle: Float) {
        rotate(angle, pivot = Offset(-28f, -24f)) {
            fill(CatShapes.ear, coat.fur)
            fill(CatShapes.earTip, coat.stripe)
            fill(CatShapes.earInner, coat.pink)
            line(CatShapes.earTufts, coat.cream, 2.1f)
        }
    }

    private fun DrawScope.eye(side: Float, open: Float, face: CatFace) {
        translate(side * 19.5f, 0f) {
            if (face.glad) {
                line(CatShapes.eyeGlad, coat.ink, 2.8f)
                return@translate
            }
            if (open < 0.12f) {
                line(CatShapes.eyeShut, coat.ink, 2.8f)
                lash(side, 8f, 0f, 11f, -1.6f)
                return@translate
            }
            scale(1f, open, pivot = Offset(0f, 2f)) {
                oval(0f, 0f, 10.4f, 11.6f, coat.ink)
                oval(0f, 0.6f, 8.8f, 9.8f, coat.iris)
                oval(0f, 3.6f, 6.6f, 6f, coat.irisHigh)
                oval(face.gazeX * 2.4f, face.gazeY * 2f, 5.9f, 7.8f, coat.ink)
                oval(face.gazeX * 2f - 2.8f, face.gazeY * 2f - 4f, 2.8f, 3.1f, coat.shine)
                oval(face.gazeX * 2f + 2.8f, face.gazeY * 2f + 3.6f, 1.4f, 1.5f, coat.shine)
            }
            lash(side, 8.6f, -7f * open, 12.6f, -9.6f * open)
        }
    }

    private fun DrawScope.lash(side: Float, x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(
        coat.ink, Offset(side * x0, y0), Offset(side * x1, y1), strokeWidth = 2.1f, cap = StrokeCap.Round,
    )

    private fun DrawScope.headphones() {
        line(CatShapes.band, coat.gear, 6.4f)
        line(CatShapes.bandShine, coat.shine.copy(alpha = 0.35f), 1.6f)
        both {
            fill(CatShapes.cup, coat.gear)
            fill(CatShapes.cupFace, coat.iris)
        }
    }

    private companion object {
        const val TAIL_BEADS = 96
        val PRONGS = floatArrayOf(18.8f, 27.2f)
    }
}
