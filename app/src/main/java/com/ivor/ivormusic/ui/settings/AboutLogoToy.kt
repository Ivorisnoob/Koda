package com.ivor.ivormusic.ui.settings

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The secret in About: the logo is a toy.
 *
 * Drag round it and let go and it spins on like a top before finding upright
 * again. Tap it five times quickly and it goes to pieces: a handful of
 * Koda's shapes in the theme's colours, which fall down the dialog, bounce off
 * its sides and shrink away before the logo pops back.
 *
 * [AboutLogoToy] goes round the logo and [AboutLogoPieces] over the whole
 * dialog; the state is what the two share. Neither is announced: it is a
 * secret, and it does nothing anyone could need.
 */
@Stable
internal class LogoToyState {
    internal val pieces = ArrayList<LogoPiece>()
    internal var logo: LayoutCoordinates? = null
    internal var overlay: LayoutCoordinates? = null

    /** Bumped every frame the pieces move; the overlay's drawing reads it. */
    internal var frame by mutableLongStateOf(0L)

    /** Counts bursts, so each one starts the overlay's loop. */
    internal var bursts by mutableIntStateOf(0)

    /** Where the logo sits in the overlay, or null when either is off screen. */
    internal fun origin(): Offset? {
        val logo = logo?.takeIf { it.isAttached } ?: return null
        val overlay = overlay?.takeIf { it.isAttached } ?: return null
        val size = logo.size.toSize()
        return overlay.localPositionOf(logo, Offset(size.width / 2f, size.height / 2f))
    }
}

internal class LogoPiece(
    var x: Float,
    var y: Float,
    var velocityX: Float,
    var velocityY: Float,
    val radius: Float,
    var angle: Float,
    var spin: Float,
    val shape: Int,
    val color: Int,
)

@Composable
internal fun AboutLogoToy(state: LogoToyState, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val haptics = rememberKodaHaptics()
    val scope = rememberCoroutineScope()
    val angle = remember { Animatable(0f) }
    val squash = remember { Animatable(0f) }
    // The logo's own size: 0 while it is in pieces.
    val whole = remember { Animatable(1f) }

    // A click for every sixth of a turn, no faster than a hand could feel.
    LaunchedEffect(angle) {
        var last = 0L
        snapshotFlow { (angle.value / 60f).roundToInt() }.drop(1).collect {
            val now = SystemClock.uptimeMillis()
            if (now - last >= 60L) {
                last = now
                haptics.subtle()
            }
        }
    }

    Box(
        modifier = modifier
            .onPlaced { state.logo = it }
            .pointerInput(Unit) {
                var taps = 0
                var lastTap = 0L
                detectTapGestures {
                    if (whole.value < 0.9f) return@detectTapGestures
                    val now = SystemClock.uptimeMillis()
                    taps = if (now - lastTap < TAPS_WITHIN_MS) taps + 1 else 1
                    lastTap = now
                    // Without animations there is nothing to burst into.
                    if (taps >= TAPS_TO_BURST && ValueAnimator.areAnimatorsEnabled()) {
                        taps = 0
                        haptics.confirm()
                        state.bursts++
                        scope.launch {
                            whole.snapTo(0f)
                            delay(REBUILD_AFTER_MS)
                            haptics.tick()
                            whole.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
                        }
                    } else {
                        haptics.tick()
                        // Shakier with every tap, which is the only hint there is.
                        val strength = taps.toFloat()
                        scope.launch {
                            squash.snapTo(strength)
                            squash.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = Spring.StiffnessMedium))
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                var speed = 0f
                var lastMoved = 0L
                fun settle() {
                    // A finger that stopped before letting go is not a flick.
                    val thrown = if (SystemClock.uptimeMillis() - lastMoved > 80L) 0f else speed
                    scope.launch {
                        angle.animateDecay(
                            thrown.coerceIn(-MAX_SPIN, MAX_SPIN),
                            exponentialDecay(frictionMultiplier = 0.35f, absVelocityThreshold = 90f)
                        )
                        // Upright again, whichever way round is nearer.
                        val upright = (angle.value / 360f).roundToInt() * 360f
                        angle.animateTo(upright, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow))
                        angle.snapTo(0f)
                    }
                }
                detectDragGestures(
                    onDragStart = {
                        speed = 0f
                        scope.launch { angle.stop() }
                    },
                    onDragEnd = { settle() },
                    onDragCancel = { settle() },
                ) { change, _ ->
                    change.consume()
                    val middle = Offset(size.width / 2f, size.height / 2f)
                    val before = change.previousPosition - middle
                    val after = change.position - middle
                    var turned = (atan2(after.y, after.x) - atan2(before.y, before.x)) * DEGREES
                    // Across the seam at half a turn the plain difference is nearly a whole one.
                    if (turned > 180f) turned -= 360f
                    if (turned < -180f) turned += 360f
                    // Dead centre, a hair's movement is half a turn.
                    turned = turned.coerceIn(-40f, 40f)
                    val elapsed = max(1L, change.uptimeMillis - change.previousUptimeMillis) / 1000f
                    speed = speed * 0.6f + (turned / elapsed) * 0.4f
                    lastMoved = SystemClock.uptimeMillis()
                    scope.launch { angle.snapTo(angle.value + turned) }
                }
            }
            .graphicsLayer {
                val s = squash.value
                rotationZ = angle.value + s * 2.5f
                scaleX = whole.value * (1f + s * 0.035f)
                scaleY = whole.value * (1f - s * 0.035f)
            }
    ) {
        content()
    }
}

/** The pieces, over everything in the dialog. Takes no touches. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AboutLogoPieces(state: LogoToyState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val colors = remember(scheme) {
        listOf(
            scheme.primary, scheme.tertiary, scheme.secondary,
            scheme.primaryContainer, scheme.tertiaryContainer, scheme.inversePrimary,
        )
    }
    val shapes = remember {
        listOf(
            MaterialShapes.Cookie9Sided, MaterialShapes.Flower, MaterialShapes.Clover4Leaf,
            MaterialShapes.SoftBurst, MaterialShapes.Sunny, MaterialShapes.Heart,
            MaterialShapes.Pill, MaterialShapes.Gem, MaterialShapes.Puffy,
        ).map { it.centredPath() }
    }

    LaunchedEffect(state.bursts) {
        if (state.bursts == 0) return@LaunchedEffect
        val overlay = state.overlay ?: return@LaunchedEffect
        val from = state.origin() ?: return@LaunchedEffect
        val bounds = overlay.size.toSize()
        // The physics is in dp, so it falls alike on every screen.
        val dp = density.density
        state.pieces.clear()
        repeat(PIECES) { i ->
            val direction = (i + Random.nextFloat()) / PIECES * 2f * PI.toFloat()
            val speed = (220f + Random.nextFloat() * 480f) * dp
            state.pieces += LogoPiece(
                x = from.x + cos(direction) * 24f * dp,
                y = from.y + sin(direction) * 24f * dp,
                velocityX = cos(direction) * speed,
                velocityY = sin(direction) * speed - 260f * dp,
                radius = (9f + Random.nextFloat() * 13f) * dp,
                angle = Random.nextFloat() * 360f,
                spin = (Random.nextFloat() - 0.5f) * 900f,
                shape = i % shapes.size,
                color = i % colors.size,
            )
        }
        val start = withFrameNanos { it }
        var last = start
        while (last - start < LIFE_NANOS) {
            withFrameNanos { now ->
                val step = ((now - last) / 1e9f).coerceAtMost(1f / 30f)
                last = now
                state.pieces.forEach { it.fall(step, bounds, gravity = 1900f * dp) }
                state.frame = now - start
            }
        }
        state.pieces.clear()
        state.frame = 0L
    }

    Canvas(modifier.onPlaced { state.overlay = it }) {
        val age = state.frame
        if (age == 0L) return@Canvas
        // Shrinks away over its last moments.
        val left = ((LIFE_NANOS - age) / FADE_NANOS.toFloat()).coerceIn(0f, 1f)
        for (piece in state.pieces) {
            val span = piece.radius * 2f * left
            if (span <= 0f) continue
            translate(piece.x, piece.y) {
                rotate(piece.angle, pivot = Offset.Zero) {
                    scale(span, span, pivot = Offset.Zero) {
                        drawPath(shapes[piece.shape], colors[piece.color])
                    }
                }
            }
        }
    }
}

private fun LogoPiece.fall(step: Float, bounds: Size, gravity: Float) {
    velocityY += gravity * step
    x += velocityX * step
    y += velocityY * step
    angle += spin * step
    if (x < radius || x > bounds.width - radius) {
        x = if (x < radius) radius else bounds.width - radius
        velocityX = -velocityX * BOUNCE
    }
    if (y > bounds.height - radius) {
        y = bounds.height - radius
        // Below this it would buzz on the floor rather than rest.
        velocityY = if (abs(velocityY) < gravity * 0.05f) 0f else -velocityY * BOUNCE
        velocityX *= 0.86f
        // On the floor it rolls the way it is going.
        spin = velocityX / radius * DEGREES
    }
}

/** The shape one unit across with its middle on zero, so it turns about itself. */
private fun RoundedPolygon.centredPath(): Path {
    val bounds = calculateBounds()
    val span = max(bounds[2] - bounds[0], bounds[3] - bounds[1])
    val path = toPath().asComposePath()
    path.transform(Matrix().apply {
        scale(1f / span, 1f / span)
        translate(-(bounds[0] + bounds[2]) / 2f, -(bounds[1] + bounds[3]) / 2f)
    })
    return path
}

private const val TAPS_TO_BURST = 5
private const val TAPS_WITHIN_MS = 700L
private const val REBUILD_AFTER_MS = 2600L
private const val PIECES = 28
private const val LIFE_NANOS = 4_200_000_000L
private const val FADE_NANOS = 700_000_000L
private const val BOUNCE = 0.66f
private const val MAX_SPIN = 3600f
private const val DEGREES = (180.0 / PI).toFloat()
