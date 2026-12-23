package com.ivor.ivormusic.ui.equalizer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.equalizer.EqMath
import com.ivor.ivormusic.data.equalizer.EqSound
import com.ivor.ivormusic.data.equalizer.HeadphoneProfile
import com.ivor.ivormusic.service.EqualizerControl
import com.ivor.ivormusic.service.SongSpectrum
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Points the curve is drawn with; the filters are smooth enough that more adds nothing. */
private const val CURVE_POINTS = 97

/** A dB either side of the range, so a handle at the limit is not cut by the edge. */
private const val DRAWN_RANGE = EqSound.MAX_GAIN + 2f

/** The first and last band sit in from the edges by this much of the width. */
private const val SIDE = 0.055f

/** The width runs over the bands' nine octaves plus [SIDE] at each end. */
private fun xOf(frequency: Float): Float {
    val octaves = log10(frequency / EqMath.FREQUENCIES.first()) / log10(2f)
    return SIDE + octaves / (EqMath.BAND_COUNT - 1) * (1 - 2 * SIDE)
}

private val DRAWN_FREQUENCIES = FloatArray(CURVE_POINTS) { i ->
    val octaves = (i / (CURVE_POINTS - 1f) - SIDE) / (1 - 2 * SIDE) * (EqMath.BAND_COUNT - 1)
    EqMath.FREQUENCIES.first() * 2f.pow(octaves)
}

internal fun bandLabel(band: Int): String = when (band) {
    0 -> "31"; 1 -> "62"; 2 -> "125"; 3 -> "250"; 4 -> "500"
    else -> "${1 shl (band - 5)}k"
}

internal fun gainText(gain: Float): String = when {
    gain == 0f -> "0"
    gain % 1f == 0f -> String.format(Locale.getDefault(), "%+d", gain.toInt())
    else -> String.format(Locale.getDefault(), "%+.1f", gain)
}

/**
 * The sound as one line you shape with a finger.
 *
 * Not ten thin sliders: a drag bends the line at the band under the finger,
 * and moving sideways carries on drawing through its neighbours, so a whole
 * shape is one stroke. Values settle on half a dB with a tick at every whole
 * one and a firmer one at zero, which holds a little so flat is easy to find.
 * Two taps put a band back to zero.
 *
 * The line is the response the filters really have ([EqMath.solve] makes it
 * pass through the handles), and the song's own spectrum moves behind it with
 * the curve already applied. TalkBack gets the ten bands as ten sliders.
 */
@Composable
internal fun EqualizerCurve(
    bands: List<Float>,
    headphone: HeadphoneProfile?,
    enabled: Boolean,
    /** A change to hear now; the last one of a gesture is [onCommit]. */
    onChange: (List<Float>) -> Unit,
    onCommit: (List<Float>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberKodaHaptics()
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val latest by rememberUpdatedState(bands)
    val change by rememberUpdatedState(onChange)
    val commit by rememberUpdatedState(onCommit)

    // What is drawn. Follows the finger directly and springs everywhere else.
    val shown = remember { List(EqMath.BAND_COUNT) { Animatable(bands[it]) } }
    var held by remember { mutableIntStateOf(-1) }
    LaunchedEffect(bands) {
        if (held >= 0) return@LaunchedEffect
        // From the bass up, a beat apart: a new shape rolls through the line.
        shown.forEachIndexed { i, value ->
            if (value.targetValue != bands[i]) launch {
                delay(i * 14L)
                value.animateTo(bands[i], spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }

    val lift by animateFloatAsState(
        if (held >= 0) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "eqHandle",
    )
    // Which handle grows, kept while it shrinks back.
    var lastHeld by remember { mutableIntStateOf(0) }
    if (held >= 0) lastHeld = held

    val line by animateColorAsState(if (enabled) scheme.primary else scheme.outline, label = "eqLine")
    val bars by animateColorAsState(
        if (enabled) scheme.primary.copy(alpha = 0.16f) else scheme.onSurface.copy(alpha = 0.07f), label = "eqBars"
    )

    val response by remember {
        derivedStateOf {
            EqMath.response(EqMath.bandFilters(EqMath.solve(shown.map { it.value })), DRAWN_FREQUENCIES)
        }
    }
    val correction = remember(headphone) {
        headphone?.let { EqMath.response(it.filters, DRAWN_FREQUENCIES) }
    }
    val spectrum = rememberSpectrum()
    val comparing by EqualizerControl.comparing.collectAsState()

    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant)
    val bubbleStyle = MaterialTheme.typography.labelLarge.copy(color = scheme.onPrimary, fontWeight = FontWeight.Bold)
    val doubleTapMs = LocalViewConfiguration.current.doubleTapTimeoutMillis

    // Low notes are on the left in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier) {
            val width = maxWidth
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        var lastTapBand = -1
                        var lastTapAt = 0L
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val plotTop = PLOT_TOP.toPx()
                            val plotHeight = size.height - plotTop - PLOT_BOTTOM.toPx()
                            fun bandAt(x: Float) =
                                (((x / size.width - SIDE) / (1 - 2 * SIDE)) * (EqMath.BAND_COUNT - 1))
                                    .roundToInt().coerceIn(0, EqMath.BAND_COUNT - 1)
                            fun gainAt(y: Float) = (1 - 2 * (y - plotTop) / plotHeight) * DRAWN_RANGE

                            val working = latest.toMutableList()
                            val first = bandAt(down.position.x)
                            // The band keeps its distance from the finger, so
                            // touching it never makes it jump.
                            var grab = working[first] - gainAt(down.position.y)
                            if (abs(grab) > 5f) grab = 0f
                            held = first
                            haptics.subtle()
                            var moved = false
                            var previous = down.position

                            fun put(band: Int, raw: Float) {
                                val value = settle(raw)
                                val old = working[band]
                                if (value == old) return
                                working[band] = value
                                if (value == 0f) haptics.threshold()
                                else if (value.roundToInt() != old.roundToInt()) haptics.tick()
                                scope.launch { shown[band].snapTo(value) }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!pointer.pressed) { pointer.consume(); break }
                                val at = pointer.position
                                if (!moved && (at - down.position).getDistance() < viewConfiguration.touchSlop / 2) {
                                    pointer.consume()
                                    continue
                                }
                                moved = true
                                val from = bandAt(previous.x)
                                val to = bandAt(at.x)
                                if (from != to) {
                                    // Every band the stroke passed over takes the
                                    // height the finger had there.
                                    val step = if (to > from) 1 else -1
                                    var band = from + step
                                    while (true) {
                                        val bandX = (SIDE + band / (EqMath.BAND_COUNT - 1f) * (1 - 2 * SIDE)) * size.width
                                        val t = ((bandX - previous.x) / (at.x - previous.x)).coerceIn(0f, 1f)
                                        put(band, gainAt(previous.y + (at.y - previous.y) * t) + grab)
                                        if (band == to) break
                                        band += step
                                    }
                                    held = to
                                }
                                put(to, gainAt(at.y) + grab)
                                change(working.toList())
                                previous = at
                                pointer.consume()
                            }

                            if (!moved) {
                                val now = down.uptimeMillis
                                if (lastTapBand == first && now - lastTapAt < doubleTapMs) {
                                    haptics.confirm()
                                    working[first] = 0f
                                    held = -1
                                    commit(working.toList())
                                    lastTapBand = -1
                                } else {
                                    lastTapBand = first
                                    lastTapAt = now
                                }
                            } else {
                                commit(working.toList())
                            }
                            held = -1
                        }
                    }
            ) {
                val top = PLOT_TOP.toPx()
                val bottom = size.height - PLOT_BOTTOM.toPx()
                fun yOf(db: Float) = top + (1 - db.coerceIn(-DRAWN_RANGE, DRAWN_RANGE) / DRAWN_RANGE) / 2 * (bottom - top)
                val curve = response

                drawSpectrum(spectrum.value, curve, correction, enabled && !comparing, top, bottom, bars)

                // The scale: zero is where the recording is, the rest is quiet.
                val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))
                listOf(-12f, -6f, 6f, 12f).forEach { db ->
                    drawLine(
                        scheme.outlineVariant.copy(alpha = 0.55f), Offset(0f, yOf(db)), Offset(size.width, yOf(db)),
                        1.dp.toPx(), StrokeCap.Round, dash,
                    )
                }
                drawLine(
                    scheme.outlineVariant, Offset(0f, yOf(0f)), Offset(size.width, yOf(0f)), 1.5.dp.toPx(), StrokeCap.Round
                )

                val path = Path()
                for (i in curve.indices) {
                    val x = size.width * i / (CURVE_POINTS - 1)
                    if (i == 0) path.moveTo(x, yOf(curve[i])) else path.lineTo(x, yOf(curve[i]))
                }
                // Filled toward zero, so a cut reads as a hollow and a lift as a hill.
                val fill = Path().apply {
                    addPath(path)
                    lineTo(size.width, yOf(0f)); lineTo(0f, yOf(0f)); close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(
                        0f to line.copy(alpha = 0.42f), 0.5f to line.copy(alpha = 0.06f), 1f to line.copy(alpha = 0.42f),
                        startY = top, endY = bottom,
                    )
                )
                correction?.let { points ->
                    val under = Path()
                    for (i in points.indices) {
                        val x = size.width * i / (CURVE_POINTS - 1)
                        if (i == 0) under.moveTo(x, yOf(points[i])) else under.lineTo(x, yOf(points[i]))
                    }
                    drawPath(
                        under, scheme.tertiary.copy(alpha = if (enabled) 0.8f else 0.35f),
                        style = Stroke(
                            2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx())),
                        )
                    )
                }
                drawPath(path, line, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                for (band in 0 until EqMath.BAND_COUNT) {
                    val x = xOf(EqMath.FREQUENCIES[band]) * size.width
                    val y = yOf(shown[band].value)
                    val grown = if (band == lastHeld) lift else 0f
                    val radius = 7.dp.toPx() + 6.dp.toPx() * grown
                    if (grown > 0.01f) {
                        drawLine(
                            line.copy(alpha = 0.35f * grown.coerceIn(0f, 1f)), Offset(x, top), Offset(x, bottom), 2.dp.toPx(),
                            StrokeCap.Round
                        )
                    }
                    drawCircle(scheme.surfaceContainer, radius + 3.dp.toPx(), Offset(x, y))
                    drawCircle(line, radius, Offset(x, y))
                    if (grown < 0.5f) drawCircle(scheme.surfaceContainer, 2.5.dp.toPx() * (1 - 2 * grown.coerceAtLeast(0f)), Offset(x, y))
                    drawLabel(
                        measurer, bandLabel(band),
                        if (band == held) labelStyle.copy(color = line, fontWeight = FontWeight.Bold) else labelStyle,
                        Offset(x, bottom + (size.height - bottom) / 2 + 2.dp.toPx())
                    )
                }

                // The value rides above the finger, below it near the top.
                if (lift > 0.01f) {
                    val x = xOf(EqMath.FREQUENCIES[lastHeld]) * size.width
                    val y = yOf(shown[lastHeld].value)
                    val text = measurer.measure("${gainText(settle(shown[lastHeld].value))} dB", bubbleStyle)
                    val w = text.size.width + 22.dp.toPx()
                    val h = text.size.height + 12.dp.toPx()
                    val above = y - 26.dp.toPx() - h
                    val bubbleTop = if (above >= 0f) above else y + 26.dp.toPx()
                    val left = (x - w / 2).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
                    val alpha = lift.coerceIn(0f, 1f)
                    drawRoundRect(line, Offset(left, bubbleTop), Size(w, h), CornerRadius(h / 2), alpha = alpha)
                    drawText(text, topLeft = Offset(left + 11.dp.toPx(), bubbleTop + 6.dp.toPx()), alpha = alpha)
                }
            }

            // The same ten bands for a screen reader; nothing here takes touches.
            for (band in 0 until EqMath.BAND_COUNT) {
                val name = stringResource(R.string.eq_band_a11y, bandLabel(band))
                val value = stringResource(R.string.eq_db, gainText(bands[band]))
                Box(
                    Modifier
                        .offset(x = width * (xOf(EqMath.FREQUENCIES[band]) - 0.045f))
                        .width(width * 0.09f)
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = name
                            stateDescription = value
                            progressBarRangeInfo = ProgressBarRangeInfo(
                                bands[band], -EqSound.MAX_GAIN..EqSound.MAX_GAIN, (EqSound.MAX_GAIN * 2).toInt() - 1
                            )
                            setProgress { wanted ->
                                commit(latest.toMutableList().also {
                                    it[band] = settle(wanted)
                                })
                                true
                            }
                        }
                )
            }
        }
    }
}

private val PLOT_TOP = 10.dp
private val PLOT_BOTTOM = 30.dp

/** To the nearest half, inside the range, with a little hold at zero. */
private fun settle(raw: Float): Float {
    if (abs(raw) < 0.6f) return 0f
    return ((raw * 2).roundToInt() / 2f).coerceIn(-EqSound.MAX_GAIN, EqSound.MAX_GAIN)
}

private fun DrawScope.drawLabel(measurer: TextMeasurer, text: String, style: TextStyle, center: Offset) {
    val laid = measurer.measure(text, style, maxLines = 1)
    drawText(laid, topLeft = Offset(center.x - laid.size.width / 2f, center.y - laid.size.height / 2f))
}

/** The song behind the line: one bar for each slice of the scale, already lifted and cut by the curve. */
private fun DrawScope.drawSpectrum(
    levels: FloatArray, curve: FloatArray, correction: FloatArray?, shaped: Boolean, top: Float, bottom: Float,
    color: androidx.compose.ui.graphics.Color,
) {
    if (levels.isEmpty()) return
    val slot = size.width / SPECTRUM_BARS
    val bar = slot * 0.66f
    for (i in 0 until SPECTRUM_BARS) {
        val point = ((i + 0.5f) / SPECTRUM_BARS * (CURVE_POINTS - 1)).roundToInt()
        val base = levels[i]
        if (base <= 0f) continue
        // Eased in from nothing, so a lift does not raise bars out of silence.
        val shift = if (shaped) (curve[point] + (correction?.get(point) ?: 0f)) / SPECTRUM_RANGE_DB * (base * 6f).coerceAtMost(1f) else 0f
        val height = (base + shift).coerceIn(0f, 1f) * (bottom - top) * 0.9f
        drawRoundRect(
            color, Offset(i * slot + (slot - bar) / 2, bottom - height), Size(bar, height),
            CornerRadius(minOf(bar, height) / 2)
        )
    }
}

private const val SPECTRUM_BARS = 40

/** From the quietest bar worth drawing to the tallest. */
private const val SPECTRUM_RANGE_DB = 54f
private const val SPECTRUM_FLOOR_DB = -62f

/** Where one bar ends and the next begins, on the curve's own scale. */
private val SPECTRUM_EDGES = FloatArray(SPECTRUM_BARS + 1) { i ->
    val octaves = (i / SPECTRUM_BARS.toFloat() - SIDE) / (1 - 2 * SIDE) * (EqMath.BAND_COUNT - 1)
    EqMath.FREQUENCIES.first() * 2f.pow(octaves)
}

/**
 * Recorded music carries less and less toward the top; without this gentle
 * lift the treble would look missing in a song where it is plainly there.
 */
private val SPECTRUM_TILT_DB = FloatArray(SPECTRUM_BARS) { i ->
    1.8f * log10(SPECTRUM_EDGES[i] / 1000f) / log10(2f)
}

/** The bars' heights, 0 to 1, for the sound being heard; empty while nothing plays. */
@Composable
private fun rememberSpectrum(): androidx.compose.runtime.State<FloatArray> {
    val state = remember { mutableStateOf(FloatArray(0)) }
    DisposableEffect(Unit) {
        SongSpectrum.acquire()
        onDispose { SongSpectrum.release() }
    }
    LaunchedEffect(Unit) {
        val reader = SongSpectrum.Reader()
        val energy = FloatArray(SPECTRUM_BARS)
        while (true) {
            withFrameNanos { }
            val heard = withContext(Dispatchers.Default) { reader.read(SPECTRUM_EDGES, energy) }
            val now = state.value
            if (!heard && now.all { it < 0.004f }) {
                if (now.isNotEmpty()) state.value = FloatArray(0)
                delay(100)
                continue
            }
            state.value = FloatArray(SPECTRUM_BARS) { i ->
                val db = 10f * log10(energy[i].coerceAtLeast(1e-9f)) + SPECTRUM_TILT_DB[i]
                val goal = if (heard) ((db - SPECTRUM_FLOOR_DB) / SPECTRUM_RANGE_DB).coerceIn(0f, 1f) else 0f
                val old = now.getOrElse(i) { 0f }
                // Up with the beat, down like something falling.
                old + (goal - old) * if (goal > old) 0.5f else 0.14f
            }
        }
    }
    return state
}
