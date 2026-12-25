package com.ivor.ivormusic.ui.video

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.AutoFixOff
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraRoll
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HdrStrong
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.SavedShaderLook
import com.ivor.ivormusic.data.ShaderLayer
import com.ivor.ivormusic.data.VideoShaderCustomization
import com.ivor.ivormusic.data.VideoShaderPreset
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sharpen, brightness, highlights, contrast and saturation: the sliders that tune every
 * built-in look, shared by the playback panel and the Video shaders page.
 *
 * A value follows the thumb through [onPreview] and is stored once, through
 * [onChange], when the finger lifts - the rule the speed slider follows, and
 * for the same reason: a picture is judged by watching, and a preference write
 * per frame of a drag is forty writes for one decision.
 *
 * A custom shader is the whole picture and reads none of these, so under
 * custom shaders alone they are disabled and say why. Sharpen is the same under the looks that
 * rebuild the picture ([VideoShaderPreset.sharpens]).
 */
@Composable
internal fun ShaderPictureSliders(
    settings: VideoShaderCustomization,
    onPreview: (VideoShaderCustomization) -> Unit,
    onChange: (VideoShaderCustomization) -> Unit,
    modifier: Modifier = Modifier
) {
    // What the thumb is on while a drag is in flight; the stored value otherwise.
    var dragged by remember { mutableStateOf<VideoShaderCustomization?>(null) }
    val shown = dragged ?: settings
    fun preview(next: VideoShaderCustomization) {
        dragged = next
        onPreview(next)
    }
    val finish = {
        dragged?.let(onChange)
        dragged = null
    }

    val custom = !shown.pictureUsed
    val unused = stringResource(R.string.vs_not_used)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PictureSlider(
            label = stringResource(R.string.vs_sharpen),
            valueText = when {
                !shown.sharpenUsed -> unused
                shown.sharpness == VideoShaderCustomization.SHARPNESS_OFF -> stringResource(R.string.vs_off)
                else -> percent(shown.sharpness)
            },
            value = shown.sharpness,
            range = VideoShaderCustomization.SHARPNESS_RANGE,
            neutral = VideoShaderCustomization.SHARPNESS_OFF,
            enabled = shown.sharpenUsed,
            onValue = { preview(shown.copy(sharpness = it)) },
            onFinished = finish
        )
        PictureSlider(
            label = stringResource(R.string.vs_brightness),
            valueText = if (custom) unused else signedPercent(shown.brightness),
            value = shown.brightness,
            range = VideoShaderCustomization.BRIGHTNESS_RANGE,
            neutral = VideoShaderCustomization.NEUTRAL_BRIGHTNESS,
            enabled = !custom,
            onValue = { preview(shown.copy(brightness = it)) },
            onFinished = finish
        )
        PictureSlider(
            label = stringResource(R.string.vs_highlights),
            valueText = if (custom) unused else signedPercent(shown.highlights),
            value = shown.highlights,
            range = VideoShaderCustomization.HIGHLIGHTS_RANGE,
            neutral = VideoShaderCustomization.NEUTRAL_HIGHLIGHTS,
            enabled = !custom,
            onValue = { preview(shown.copy(highlights = it)) },
            onFinished = finish
        )
        PictureSlider(
            label = stringResource(R.string.vs_contrast),
            valueText = if (custom) unused else percent(shown.contrast),
            value = shown.contrast,
            range = VideoShaderCustomization.CONTRAST_RANGE,
            neutral = VideoShaderCustomization.NEUTRAL_CONTRAST,
            enabled = !custom,
            onValue = { preview(shown.copy(contrast = it)) },
            onFinished = finish
        )
        PictureSlider(
            label = stringResource(R.string.vs_saturation),
            valueText = if (custom) unused else percent(shown.saturation),
            value = shown.saturation,
            range = VideoShaderCustomization.SATURATION_RANGE,
            neutral = VideoShaderCustomization.NEUTRAL_SATURATION,
            enabled = !custom,
            onValue = { preview(shown.copy(saturation = it)) },
            onFinished = finish
        )
    }
}

/**
 * One picture value: its name and reading over a slider that detents, with a
 * tick, on [neutral] - the one value people want to land on exactly.
 */
@Composable
private fun PictureSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    neutral: Float,
    enabled: Boolean,
    onValue: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberKodaHaptics()
    val detent = (range.endInclusive - range.start) * NEUTRAL_DETENT
    val changed = enabled && value != neutral
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (changed) FontWeight.SemiBold else FontWeight.Normal,
                // The accent marks a value that has been moved off neutral.
                color = if (changed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
        Slider(
            value = value,
            onValueChange = { raw ->
                // Whole percents, so the reading is the value, and neutral is
                // exactly neutral rather than a hair off it.
                val next = if (abs(raw - neutral) <= detent) neutral else (raw * 100f).roundToInt() / 100f
                if (next != value) {
                    if (next == neutral) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onValue(next)
                }
            },
            onValueChangeFinished = onFinished,
            valueRange = range,
            enabled = enabled
        )
    }
}

/**
 * What the picture is wearing, in a few words: a saved look's name when it is
 * one, the looks joined ("Vintage + VHS"), the one look, Adjusted when only the
 * sliders moved, or Original.
 */
@Composable
internal fun shaderLookName(settings: VideoShaderCustomization): String {
    settings.matchingLook?.name?.takeIf { it.isNotBlank() }?.let { return it }
    val layers = settings.layers
    if (layers.isEmpty()) {
        return stringResource(
            if (settings.isPictureNeutral) R.string.vsp_preset_none else R.string.vpc_shaders_adjusted
        )
    }
    var name = settings.layerName(layers[0])
    for (index in 1 until layers.size) {
        name = stringResource(R.string.vs_layer_join, name, settings.layerName(layers[index]))
    }
    return name
}

/**
 * The line over the looks saying how to stack them, and the limit once three
 * are. Always shown, so it never appears under a finger and moves the grid.
 */
@Composable
internal fun ShaderCombineHint(settings: VideoShaderCustomization, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(
            if (settings.layers.size >= VideoShaderCustomization.MAX_LAYERS) {
                R.string.vs_combine_full
            } else {
                R.string.vs_combine_hint
            }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 4.dp)
    )
}

/**
 * One strength slider per chosen look, drawn as it moves and stored on
 * release like the picture sliders. With more than one look each row can take
 * its look off; a single look is changed from the grid instead. A custom shader
 * that does not read its strength keeps its row in a stack, to be taken off by.
 */
@Composable
internal fun ShaderLayerStrengths(
    settings: VideoShaderCustomization,
    onPreview: (VideoShaderCustomization) -> Unit,
    onChange: (VideoShaderCustomization) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragged by remember { mutableStateOf<VideoShaderCustomization?>(null) }
    val shown = dragged ?: settings
    if (!shown.showsStrengths) return
    val haptics = rememberKodaHaptics()
    val finish = {
        dragged?.let(onChange)
        dragged = null
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(R.string.vs_strength),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        shown.layers.forEach { layer ->
            key(layer.key) {
                val name = shown.layerName(layer)
                val adjustable = shown.hasStrength(layer)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PictureSlider(
                        label = name,
                        valueText = if (adjustable) percent(layer.strength) else stringResource(R.string.vs_not_used),
                        value = layer.strength,
                        range = ShaderLayer.STRENGTH_RANGE,
                        neutral = ShaderLayer.FULL_STRENGTH,
                        enabled = adjustable,
                        onValue = { value ->
                            val next = shown.withStrength(layer, value)
                            dragged = next
                            onPreview(next)
                        },
                        onFinished = finish,
                        modifier = Modifier.weight(1f)
                    )
                    if (shown.isCombined) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onChange(settings.withToggled(layer))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.vs_layer_remove_cd, name),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The looks the listener saved, as a row of chips, and the chip that saves
 * the current one. A tap puts a saved look back, looks and sliders together;
 * touch and hold asks to delete it. Saving is offered only for something not
 * already saved, and never for a custom shader on its own, which has a name and
 * a place already.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SavedShaderLooks(
    settings: VideoShaderCustomization,
    onChange: (VideoShaderCustomization) -> Unit,
    /** Apart from [onChange]: a look can hold custom shaders, which are compiled first. */
    onApply: (SavedShaderLook) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberKodaHaptics()
    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SavedShaderLook?>(null) }
    val current = settings.matchingLook
    val canSave = settings.isEffectActive &&
        (settings.isCombined || settings.activePreset != VideoShaderPreset.CUSTOM) &&
        current == null
    if (settings.savedLooks.isEmpty() && !canSave) return

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.vs_saved_looks),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(settings.savedLooks, key = { it.id }) { look ->
                LookChip(
                    label = look.name,
                    icon = null,
                    selected = look.id == current?.id,
                    onClick = {
                        if (look.id != current?.id) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onApply(look)
                        }
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        deleting = look
                    },
                    onLongClickLabel = stringResource(R.string.action_delete)
                )
            }
            if (canSave) {
                item(key = "save") {
                    LookChip(
                        label = stringResource(R.string.vs_save_look),
                        icon = Icons.Rounded.Add,
                        selected = false,
                        onClick = { saving = true },
                        onLongClick = null,
                        onLongClickLabel = null
                    )
                }
            }
        }
    }

    if (saving) {
        val suggested = shaderLookName(settings)
        var name by remember { mutableStateOf(suggested) }
        val full = settings.savedLooks.size >= VideoShaderCustomization.MAX_SAVED_LOOKS
        AlertDialog(
            onDismissRequest = { saving = false },
            title = { Text(stringResource(R.string.vs_save_look_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(
                            if (full) R.string.vs_saved_looks_full else R.string.vs_save_look_body
                        )
                    )
                    if (!full) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(SavedShaderLook.MAX_NAME_LENGTH) },
                            label = { Text(stringResource(R.string.vs_save_look_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (!full) {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            onChange(settings.savingAs(name))
                            saving = false
                        },
                        enabled = name.isNotBlank()
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { saving = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deleting?.let { look ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.vs_delete_look_title, look.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChange(settings.withoutLook(look.id))
                        deleting = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

/** A saved look, or the Save chip: the chosen one fills and squares off, as the preset cells do. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LookChip(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onLongClickLabel: String?
) {
    val corner by animateDpAsState(
        targetValue = if (selected) 12.dp else 20.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "lookChipCorner"
    )
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "lookChipContainer"
    )
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(corner)
    Surface(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .semantics { this.selected = selected }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel
            ),
        shape = shape,
        color = container,
        contentColor = content
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp)
            )
        }
    }
}

/** The icon a preset is found by, in the playback panel's grid and on the Video shaders page. */
internal val VideoShaderPreset.icon: ImageVector
    get() = when (this) {
        VideoShaderPreset.NONE -> Icons.Rounded.AutoFixOff
        VideoShaderPreset.VIVID -> Icons.Rounded.Palette
        VideoShaderPreset.CLARITY -> Icons.Rounded.HdrStrong
        VideoShaderPreset.FILM -> Icons.Rounded.Movie
        VideoShaderPreset.NOIR -> Icons.Rounded.FilterBAndW
        VideoShaderPreset.ANIME -> Icons.Rounded.Brush
        VideoShaderPreset.NEON -> Icons.Rounded.Bolt
        VideoShaderPreset.DREAM -> Icons.Rounded.AutoAwesome
        VideoShaderPreset.VINTAGE -> Icons.Rounded.CameraRoll
        VideoShaderPreset.VHS -> Icons.Rounded.Videocam
        VideoShaderPreset.CRT -> Icons.Rounded.Tv
        VideoShaderPreset.PIXEL -> Icons.Rounded.GridOn
        VideoShaderPreset.COMIC -> Icons.Rounded.ChatBubble
        VideoShaderPreset.SKETCH -> Icons.Rounded.Draw
        VideoShaderPreset.NIGHT_VISION -> Icons.Rounded.Visibility
        VideoShaderPreset.CUSTOM -> Icons.Rounded.Code
    }

private fun percent(value: Float): String = "${(value * 100f).roundToInt()}%"

private fun signedPercent(value: Float): String {
    val whole = (value * 100f).roundToInt()
    return if (whole > 0) "+$whole%" else "$whole%"
}

/** How close to neutral, as a share of the slider's travel, the thumb snaps onto it. */
private const val NEUTRAL_DETENT = 0.03f
