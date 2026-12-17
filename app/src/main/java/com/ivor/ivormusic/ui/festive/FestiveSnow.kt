package com.ivor.ivormusic.ui.festive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Surface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ivor.ivormusic.data.ThemePreferences
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The snow on Home in the holiday season.
 *
 * One overlay ([FestiveSnowOverlay]) draws every flake over Home. Surfaces
 * opt in to catching snow with [snowLedge] (or [rememberSnowLedge] and
 * [snowLedgePart] for a surface made of several pieces); each frame the
 * overlay reads where they are, so snow rides a card as its row scrolls and
 * falls off when the row is flung. Nothing here takes a touch.
 *
 * Null outside the season, with the setting off, under battery saver, with
 * animations removed, and while Koda is not in front: then no surface is
 * tracked, no frame runs and the sensor is off.
 */
val LocalFestiveSnow = compositionLocalOf<FestiveSnowState?> { null }

@Stable
class FestiveSnowState internal constructor() {
    internal val field = SnowField()
    internal val handles = ArrayList<SnowLedgeHandle>()
    internal var overlay: LayoutCoordinates? = null
    /** The covering bars' bounds, refilled each frame the snow is drawn. */
    internal val occluders = ArrayList<Rect>(4)

    /** Bumped every frame the snow moves; the overlay's drawing reads it. */
    internal var frame by mutableLongStateOf(0L)

    /**
     * Whether new snow falls: Home in front with nothing over it. Off, the sky
     * empties, the drifts melt, and the frames stop once all of it is gone.
     */
    var falling by mutableStateOf(false)

    internal fun add(handle: SnowLedgeHandle) {
        handles += handle
        // Bars sit over the page, so they are tried first when a flake lands.
        if (handle.ledge.layer == SnowLayer.CHROME) field.ledges.add(0, handle.ledge)
        else field.ledges += handle.ledge
    }

    internal fun remove(handle: SnowLedgeHandle) {
        handles -= handle
        field.ledges -= handle.ledge
    }

    /** Reads where every surface is now and hands it to the physics. */
    internal fun placeLedges(density: Density, layoutDirection: LayoutDirection) {
        val overlay = overlay?.takeIf { it.isAttached } ?: return
        for (handle in handles) handle.place(field, overlay, density, layoutDirection)
    }
}

/** A surface that catches snow; see [rememberSnowLedge]. */
class SnowLedgeHandle internal constructor(
    internal val ledge: SnowLedge,
    internal var shape: Shape,
    internal var outset: Dp,
) {
    internal val parts = ArrayList<SnowLedgePart>()

    // The shape's top edge, sampled once per size.
    private var sampledWidth = -1
    private var sampledHeight = -1
    private var sampledShape: Shape? = null
    // Made once: place() runs for every surface on every frame.
    private var lostTo: SnowField? = null
    private var lost: (Float, Float, Float) -> Unit = { _, _, _ -> }
    private var topEdge = FloatArray(0)
    private var columnsFor = -1
    private var base = FloatArray(0)

    /** Where the surface is drawn this instant, in the overlay. Null when off screen. */
    internal fun bounds(overlay: LayoutCoordinates, clip: Boolean, outsetPx: Float): Rect? {
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (part in parts) {
            val coordinates = part.coordinates?.takeIf { it.isAttached } ?: continue
            val box = overlay.localBoundingBoxOf(coordinates, clip)
            if (box.width <= 0f || box.height <= 0f) continue
            left = min(left, box.left)
            top = min(top, box.top)
            right = max(right, box.right)
            bottom = max(bottom, box.bottom)
        }
        if (left >= right || top >= bottom) return null
        return Rect(left - outsetPx, top - outsetPx, right + outsetPx, bottom + outsetPx)
    }

    internal fun place(field: SnowField, overlay: LayoutCoordinates, density: Density, layoutDirection: LayoutDirection) {
        val outsetPx = with(density) { outset.toPx() }
        val box = bounds(overlay, clip = false, outsetPx = outsetPx)
        val seen = bounds(overlay, clip = true, outsetPx = outsetPx)
        if (box == null || seen == null) {
            if (ledge.placed) ledge.hide()
            return
        }
        val w = box.width
        val h = box.height
        val columnPx = SnowField.COLUMN_DP * density.density
        val n = max(1, (w / columnPx).toInt())
        val wInt = ceil(w).toInt()
        val hInt = ceil(h).toInt()
        if (wInt != sampledWidth || hInt != sampledHeight || shape != sampledShape) {
            topEdge = sampleTopEdge(shape, wInt, hInt, density, layoutDirection)
            sampledWidth = wInt
            sampledHeight = hInt
            sampledShape = shape
            columnsFor = -1
        }
        if (columnsFor != n || base.size != n) {
            val fresh = FloatArray(n)
            val colW = w / n
            for (i in 0 until n) {
                val x = ((i + 0.5f) * colW).toInt().coerceIn(0, topEdge.size - 1)
                fresh[i] = topEdge[x]
            }
            base = fresh
            columnsFor = n
        }
        ledge.place(
            box.left, box.top, w, h,
            seen.left, seen.top, seen.right, seen.bottom,
            base, w / n,
            lost = lostFor(field),
        )
    }

    private fun lostFor(field: SnowField): (Float, Float, Float) -> Unit {
        if (lostTo !== field) {
            lostTo = field
            lost = { x, y, area -> field.release(ledge, x, y, area) }
        }
        return lost
    }
}

/** One piece of a [SnowLedgeHandle], holding the coordinates of the node it sits on. */
internal class SnowLedgePart {
    var coordinates: LayoutCoordinates? = null
}

/**
 * A surface snow can settle on, under the current [LocalFestiveSnow].
 *
 * Attach it with [snowLedgePart] to every node that makes up the surface;
 * their union, grown by [outset] on every side, is the surface, and [shape]
 * its outline (a pill's round ends shed snow; a dome holds it only on top).
 * [layer] says whether it scrolls with the page or stays over it; a bar that
 * [occludes] the page hides the page's snow underneath it, so a card passing
 * under the navigation bar does not show its drift through it. Null when
 * there is no snow.
 */
@Composable
fun rememberSnowLedge(
    shape: Shape,
    layer: SnowLayer = SnowLayer.CONTENT,
    occludes: Boolean = false,
    catches: Boolean = true,
    outset: Dp = 0.dp,
): SnowLedgeHandle? {
    val state = LocalFestiveSnow.current ?: return null
    val handle = remember(state, layer, occludes, catches) {
        SnowLedgeHandle(SnowLedge(layer, occludes, catches), shape, outset)
    }
    handle.shape = shape
    handle.outset = outset
    DisposableEffect(state, handle) {
        state.add(handle)
        onDispose { state.remove(handle) }
    }
    return handle
}

/** Makes this node part of [handle]'s surface. Does nothing without snow. */
fun Modifier.snowLedgePart(handle: SnowLedgeHandle?): Modifier =
    if (handle == null) this else composed {
        val part = remember(handle) { SnowLedgePart() }
        DisposableEffect(handle, part) {
            handle.parts += part
            onDispose {
                handle.parts -= part
                part.coordinates = null
            }
        }
        Modifier.onPlaced { part.coordinates = it }
    }

/** This node, in [shape], catches snow. Does nothing without snow. */
fun Modifier.snowLedge(
    shape: Shape,
    layer: SnowLayer = SnowLayer.CONTENT,
    occludes: Boolean = false,
): Modifier = composed {
    val handle = rememberSnowLedge(shape, layer, occludes)
    Modifier.snowLedgePart(handle)
}

/** A bar that hides the page under it but holds no snow of its own. */
fun Modifier.snowOccluder(): Modifier = composed {
    val handle = rememberSnowLedge(RectangleShape, SnowLayer.CHROME, occludes = true, catches = false)
    Modifier.snowLedgePart(handle)
}

/**
 * The snow, when it should be there: the setting on, December 1 to January 6
 * by the phone's calendar (looked at again each time Koda comes to the
 * front), and nothing asking the phone to save power or motion. Null
 * otherwise.
 */
@Composable
fun rememberFestiveSnow(): FestiveSnowState? {
    val context = LocalContext.current
    val preferences = remember(context) { ThemePreferences(context) }
    val on by preferences.festiveSnow.collectAsState()
    val allowed = rememberFestiveSnowAllowed()
    // Kept while Koda is away, so the sky is as it was on the way back.
    val state = remember { FestiveSnowState() }
    return if (on && allowed) state else null
}

@Composable
private fun rememberFestiveSnowAllowed(): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var allowed by remember(lifecycle) { mutableStateOf(false) }
    DisposableEffect(context, lifecycle) {
        val handler = Handler(Looper.getMainLooper())
        val power = context.getSystemService(PowerManager::class.java)
        var disposed = false
        fun update() {
            if (disposed) return
            val animationsOff = Settings.Global.getFloat(
                context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) == 0f
            allowed = FestiveSeason.isOn(LocalDate.now()) &&
                power?.isPowerSaveMode != true &&
                !animationsOff &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { update() }
        }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) { update() }
        }
        val lifecycleObserver = LifecycleEventObserver { _, _ -> update() }
        context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer
        )
        lifecycle.addObserver(lifecycleObserver)
        update()
        onDispose {
            disposed = true
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(observer)
            lifecycle.removeObserver(lifecycleObserver)
        }
    }
    return allowed
}

/**
 * Draws the snow over everything under it and runs it, one step a frame.
 * Put it above the page and its bars, under anything that should cover the
 * snow (the expanded player, a video).
 */
@Composable
fun FestiveSnowOverlay(state: FestiveSnowState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val context = LocalContext.current
    val preferences = remember(context) { ThemePreferences(context) }
    val tilt by preferences.festiveSnowTilt.collectAsState()
    val falling = state.falling

    LaunchedEffect(state, falling) {
        val field = state.field
        field.snowing = falling
        if (falling && field.particleCount() == 0) field.restart()
        var last = -1L
        while (true) {
            val rest = withFrameNanos { now ->
                val dt = if (last < 0L) 0f else (now - last) / 1_000_000_000f
                last = now
                state.placeLedges(density, layoutDirection)
                if (dt > 0f) field.step(dt)
                state.frame++
                !falling && field.isIdle
            }
            if (rest) break
        }
    }

    TiltSensor(enabled = tilt && falling, field = state.field)

    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val snow = if (dark) scheme.onSurface else scheme.surfaceContainerLowest
    val shade = scheme.scrim
    val path = remember { Path() }

    Spacer(
        modifier
            .fillMaxSize()
            .onPlaced {
                state.overlay = it
                state.field.resize(it.size.width.toFloat(), it.size.height.toFloat(), density.density)
            }
            .drawBehind {
                // Read so every frame of snow redraws.
                if (state.frame < 0L) return@drawBehind
                drawSnow(state, snow, shade, dark, path)
            }
    )
}

/** Gravity from the phone's lean, only while snow falls and tilt is on. */
@Composable
private fun TiltSensor(enabled: Boolean, field: SnowField) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(enabled, field) {
        if (!enabled) {
            field.level()
            return@DisposableEffect onDispose { }
        }
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensors == null || sensor == null) {
            field.level()
            return@DisposableEffect onDispose { }
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val v0 = event.values[0]
                val v1 = event.values[1]
                // The sensor reads in the phone's own axes; the screen may be turned.
                val (x, y) = when (view.display?.rotation ?: Surface.ROTATION_0) {
                    Surface.ROTATION_90 -> -v1 to v0
                    Surface.ROTATION_180 -> -v0 to -v1
                    Surface.ROTATION_270 -> v1 to -v0
                    else -> v0 to v1
                }
                // It reads the push against gravity, so gravity on the screen
                // is its x reversed; the screen's y already runs downward.
                field.lean(-x / SensorManager.GRAVITY_EARTH * TILT_GAIN, y / SensorManager.GRAVITY_EARTH)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose {
            sensors.unregisterListener(listener)
            field.level()
        }
    }
}

/** A lean reads a little stronger than it is, so a slight tilt is seen. */
private const val TILT_GAIN = 1.2f

private fun DrawScope.drawSnow(state: FestiveSnowState, snow: Color, shade: Color, dark: Boolean, path: Path) {
    val field = state.field
    val overlay = state.overlay?.takeIf { it.isAttached } ?: return
    val dp = field.dp

    // Far flakes pass behind what has settled.
    drawFlakes(field, snow, shade, dark, near = false)

    // Where each surface is at this instant: the frame's layout may have
    // moved it since the physics read it, and snow must not lag its card.
    val occluders = state.occluders
    occluders.clear()
    for (handle in state.handles) {
        if (!handle.ledge.occludes) continue
        handle.bounds(overlay, clip = true, outsetPx = handle.outset.toPx())?.let { occluders += it }
    }
    for (handle in state.handles) {
        val ledge = handle.ledge
        if (!ledge.placed || !ledge.catches || !ledge.hasSnow()) continue
        val live = handle.bounds(overlay, clip = false, outsetPx = handle.outset.toPx()) ?: continue
        val dx = live.left - ledge.left
        val dy = live.top - ledge.top
        val content = ledge.layer == SnowLayer.CONTENT
        clipRect(
            ledge.visibleLeft + dx, ledge.visibleTop + dy - SnowField.MAX_DRIFT_DP * dp * 2f,
            ledge.visibleRight + dx, ledge.visibleBottom + dy,
        ) {
            if (content) {
                clipOut(occluders, 0) { drawDrift(ledge, dx, dy, snow, shade, dark, path) }
            } else {
                drawDrift(ledge, dx, dy, snow, shade, dark, path)
            }
        }
    }

    drawFlakes(field, snow, shade, dark, near = true)
}

/** Draws [block] everywhere but the rectangles from [index] on. */
private fun DrawScope.clipOut(rects: List<Rect>, index: Int, block: DrawScope.() -> Unit) {
    if (index >= rects.size) {
        block()
        return
    }
    val r = rects[index]
    clipRect(r.left, r.top, r.right, r.bottom, ClipOp.Difference) { clipOut(rects, index + 1, block) }
}

private fun DrawScope.drawDrift(
    ledge: SnowLedge, dx: Float, dy: Float,
    snow: Color, shade: Color, dark: Boolean, path: Path,
) {
    val n = ledge.columns
    val w = ledge.columnWidth
    val left = ledge.left + dx
    val top = ledge.top + dy
    var i = 0
    while (i < n) {
        if (ledge.base[i].isNaN() || ledge.drift[i] < MIN_DRAWN) {
            i++
            continue
        }
        var end = i
        while (end + 1 < n && !ledge.base[end + 1].isNaN() && ledge.drift[end + 1] >= MIN_DRAWN) end++
        path.reset()
        // Along the ground under the run, then back over the snow's top.
        val startX = left + i * w
        val endX = left + (end + 1) * w
        path.moveTo(startX, top + ledge.base[i])
        for (c in i..end) path.lineTo(left + (c + 0.5f) * w, top + ledge.base[c])
        path.lineTo(endX, top + ledge.base[end])
        // The snow's top, rounded through the column midpoints so it reads as a soft drift.
        var px = endX
        var py = top + ledge.base[end] - ledge.drift[end] * EDGE_SOFTEN
        path.lineTo(px, py)
        for (c in end downTo i) {
            val cx = left + (c + 0.5f) * w
            val cy = top + ledge.base[c] - ledge.drift[c]
            path.quadraticTo(px, py, (px + cx) / 2f, (py + cy) / 2f)
            px = cx
            py = cy
        }
        val sx = startX
        val sy = top + ledge.base[i] - ledge.drift[i] * EDGE_SOFTEN
        path.quadraticTo(px, py, (px + sx) / 2f, (py + sy) / 2f)
        path.lineTo(sx, sy)
        path.close()
        if (!dark) {
            // On a light page white needs a little shade under it to be seen.
            translate(0f, ledge.columnWidth * 0.2f) { drawPath(path, shade.copy(alpha = 0.14f)) }
        }
        drawPath(path, snow.copy(alpha = if (dark) 0.92f else 1f))
        i = end + 1
    }
}

private fun DrawScope.drawFlakes(field: SnowField, snow: Color, shade: Color, dark: Boolean, near: Boolean) {
    val dp = field.dp
    for (p in 0 until SnowField.MAX_PARTICLES) {
        val kind = field.kind[p]
        if (kind == SnowField.DEAD) continue
        val isNear = kind == SnowField.CLUMP || field.depth[p] >= SnowField.CATCH_DEPTH
        if (isNear != near) continue
        val r = field.radius[p]
        val center = Offset(field.x[p], field.y[p])
        if (center.x < -r * 3f || center.x > size.width + r * 3f || center.y < -r * 3f || center.y > size.height + r * 3f) continue
        val fadeIn = min(1f, field.age[p] / FADE_IN_S)
        if (kind == SnowField.CLUMP) {
            if (!dark) drawCircle(shade, r * 1.15f, center + Offset(0f, 0.6f * dp), alpha = 0.16f)
            drawCircle(snow, r, center, alpha = 0.95f)
            continue
        }
        val depth = field.depth[p]
        val alpha = (FAR_ALPHA + (NEAR_ALPHA - FAR_ALPHA) * depth) * fadeIn
        if (dark) {
            // A soft halo round a brighter core: a flake, not a dot.
            drawCircle(snow, r * 1.6f, center, alpha = alpha * 0.3f)
            drawCircle(snow, r * 0.8f, center, alpha = alpha)
        } else {
            // White on a light page shows only by a faint rim of shade.
            drawCircle(shade, r * 1.15f, center + Offset(0f, 0.4f * dp), alpha = alpha * 0.3f)
            drawCircle(snow, r * 0.95f, center, alpha = min(1f, alpha + 0.1f))
        }
    }
}

/**
 * Where the top of [shape] lies in each pixel column of a [width] x [height]
 * box, measured down from the box's top; NaN where the shape has no top.
 */
private fun sampleTopEdge(shape: Shape, width: Int, height: Int, density: Density, layoutDirection: LayoutDirection): FloatArray {
    val tops = FloatArray(max(1, width))
    if (width <= 0 || height <= 0) {
        tops.fill(Float.NaN)
        return tops
    }
    when (val outline = shape.createOutline(Size(width.toFloat(), height.toFloat()), layoutDirection, density)) {
        is Outline.Rectangle -> tops.fill(max(0f, outline.rect.top))
        is Outline.Rounded -> {
            val rr = outline.roundRect
            val tl = rr.topLeftCornerRadius
            val tr = rr.topRightCornerRadius
            for (x in 0 until width) {
                val fx = x + 0.5f
                tops[x] = when {
                    fx < rr.left || fx > rr.right -> Float.NaN
                    tl.x > 0f && fx < rr.left + tl.x -> {
                        val t = (rr.left + tl.x - fx) / tl.x
                        rr.top + tl.y * (1f - sqrt(max(0f, 1f - t * t)))
                    }
                    tr.x > 0f && fx > rr.right - tr.x -> {
                        val t = (fx - (rr.right - tr.x)) / tr.x
                        rr.top + tr.y * (1f - sqrt(max(0f, 1f - t * t)))
                    }
                    else -> rr.top
                }
            }
        }
        is Outline.Generic -> {
            tops.fill(Float.NaN)
            val region = android.graphics.Region()
            region.setPath(outline.path.asAndroidPath(), android.graphics.Region(0, 0, width, height))
            val iterator = android.graphics.RegionIterator(region)
            val rect = android.graphics.Rect()
            while (iterator.next(rect)) {
                for (x in max(0, rect.left) until min(width, rect.right)) {
                    val current = tops[x]
                    if (current.isNaN() || rect.top < current) tops[x] = rect.top.toFloat()
                }
            }
        }
    }
    return tops
}

private const val MIN_DRAWN = 0.35f
private const val EDGE_SOFTEN = 0.35f
private const val FADE_IN_S = 0.8f
private const val FAR_ALPHA = 0.32f
private const val NEAR_ALPHA = 0.92f
