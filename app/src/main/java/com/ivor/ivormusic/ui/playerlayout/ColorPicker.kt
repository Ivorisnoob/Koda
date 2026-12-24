package com.ivor.ivormusic.ui.playerlayout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.playerlayout.BackgroundPaint
import com.ivor.ivormusic.ui.player.gradientColors

/** Every hue in a ring's order. A picker shows colours that are nobody's theme. */
private val HUES = (0..360 step 60).map { Color.hsv(it.toFloat() % 360f, 1f, 1f) }

/** What the swatch for a colour of one's own wears until one is picked. */
internal val rainbow: Brush = Brush.sweepGradient(HUES)

/** A round swatch; the chosen one stands off its ring. */
@Composable
internal fun ColorSwatch(fill: Brush, name: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(if (selected) 3.dp else 1.dp, if (selected) scheme.onSurface else scheme.outlineVariant, CircleShape)
            .padding(if (selected) 6.dp else 0.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                this.selected = selected
            }
    )
}

/** "#1A2B3C", with or without the hash; null for anything else. */
internal fun parseHexColor(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6) return null
    return digits.toIntOrNull(16)?.let(BackgroundPaint::opaque)
}

private fun hexOf(color: Int) = "#%06X".format(java.util.Locale.ROOT, color and 0xFFFFFF)

/** Any colour: shade and strength in the square, hue on the bar, or typed as a code. */
@Composable
internal fun ColorPickerDialog(
    initial: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    /** Takes this colour out of a set of them; null when there is nothing to take it from. */
    onRemove: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var strength by remember { mutableFloatStateOf(start[1]) }
    var light by remember { mutableFloatStateOf(start[2]) }
    var typed by remember { mutableStateOf(hexOf(initial)) }
    fun picked(): Int = Color.hsv(hue.coerceIn(0f, 360f), strength, light).toArgb()
    fun take(color: Int) {
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
        // Greys have no hue of their own; keep the one that was set.
        if (hsv[1] > 0f) hue = hsv[0]
        strength = hsv[1]
        light = hsv[2]
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cpl_picker_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .dragFractions { x, y ->
                            strength = x
                            light = 1f - y
                            typed = hexOf(picked())
                        }
                        .drawBehind {
                            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))))
                            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            thumb(Offset(size.width * strength, size.height * (1f - light)), Color(picked()))
                        }
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .clip(CircleShape)
                        .dragFractions { x, _ ->
                            hue = x * 360f
                            typed = hexOf(picked())
                        }
                        .drawBehind {
                            drawRect(Brush.horizontalGradient(HUES))
                            thumb(Offset(size.width * hue / 360f, size.height / 2f), Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))
                        }
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(picked()))
                            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(16.dp))
                    )
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { text ->
                            typed = text.take(7)
                            parseHexColor(typed)?.let(::take)
                        },
                        label = { Text(stringResource(R.string.cpl_picker_code)) },
                        isError = parseHexColor(typed) == null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii,
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (onRemove != null) {
                    TextButton(onClick = onRemove) { Text(stringResource(R.string.cpl_picker_remove)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(picked()) }) { Text(stringResource(R.string.action_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

private fun DrawScope.thumb(at: Offset, fill: Color) {
    val radius = 11.dp.toPx()
    val held = Offset(
        at.x.coerceIn(radius, (size.width - radius).coerceAtLeast(radius)),
        at.y.coerceIn(radius, (size.height - radius).coerceAtLeast(radius)),
    )
    drawCircle(fill, radius, held)
    drawCircle(Color.Black.copy(alpha = 0.35f), radius + 1.dp.toPx(), held, style = Stroke(1.dp.toPx()))
    drawCircle(Color.White, radius, held, style = Stroke(3.dp.toPx()))
}

/** Where the finger is, as fractions of the box, from the touch until it lifts. */
@Composable
private fun Modifier.dragFractions(onMove: (Float, Float) -> Unit): Modifier {
    val move by rememberUpdatedState(onMove)
    return pointerInput(Unit) {
        fun report(at: Offset) = move(
            (at.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
            (at.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
        )
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            report(down.position)
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                // Taken, so the dialog does not scroll under the drag.
                change.consume()
                report(change.position)
            }
        }
    }
}

/** A gradient's colours, up to three, and which way they run. */
@Composable
internal fun GradientOptions(
    paint: BackgroundPaint,
    onPreview: (BackgroundPaint) -> Unit,
    onDone: (BackgroundPaint) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Picking one colour settles the rest where they are drawn now.
    val colors = paint.gradientColors(scheme).map { it.toArgb() }
    var picking by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            colors.forEachIndexed { index, color ->
                ColorSwatch(
                    fill = androidx.compose.ui.graphics.SolidColor(Color(color)),
                    name = stringResource(R.string.cpl_bg_color_number, index + 1),
                    selected = false,
                    onClick = { picking = index }
                )
            }
            if (colors.size < BackgroundPaint.MAX_COLORS) {
                FilledTonalIconButton(onClick = { picking = colors.size }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cpl_bg_add_color))
                }
            }
            if (paint.colors.isNotEmpty()) {
                TextButton(onClick = { onDone(paint.copy(colors = emptyList())) }) {
                    Text(stringResource(R.string.cpl_bg_theme_colors))
                }
            }
        }
        if (colors.size > 1) {
            ConfigSlider(
                title = stringResource(R.string.cpl_bg_direction),
                value = paint.angle,
                range = 0f..360f,
                text = stringResource(R.string.cpl_fx_degrees, paint.angle.toInt()),
                onChange = { onPreview(paint.copy(angle = easeToEighths(it))) },
                onDone = { onDone(paint) },
            )
        }
    }
    picking?.let { index ->
        ColorPickerDialog(
            initial = colors.getOrElse(index) { colors.last() },
            onPick = { color ->
                picking = null
                onDone(
                    paint.copy(
                        colors = if (index < colors.size) {
                            colors.toMutableList().also { it[index] = color }
                        } else {
                            colors + color
                        }
                    )
                )
            },
            onDismiss = { picking = null },
            onRemove = if (index < colors.size && colors.size > 1) {
                {
                    picking = null
                    onDone(paint.copy(colors = colors.filterIndexed { at, _ -> at != index }))
                }
            } else {
                null
            }
        )
    }
}

/** Another photo, and how dark it is drawn. */
@Composable
internal fun PhotoOptions(
    paint: BackgroundPaint,
    onChoose: () -> Unit,
    onPreview: (BackgroundPaint) -> Unit,
    onDone: (BackgroundPaint) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onChoose) { Text(stringResource(R.string.cpl_bg_change_photo)) }
        ConfigSlider(
            title = stringResource(R.string.cpl_bg_dim),
            value = paint.dim,
            range = 0f..BackgroundPaint.MAX_DIM,
            text = percent(paint.dim),
            onChange = { onPreview(paint.copy(dim = it)) },
            onDone = { onDone(paint) },
        )
    }
}
