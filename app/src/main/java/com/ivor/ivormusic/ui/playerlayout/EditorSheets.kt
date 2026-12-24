package com.ivor.ivormusic.ui.playerlayout

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Slider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.ivor.ivormusic.data.playerlayout.LayoutPhotos
import com.ivor.ivormusic.data.playerlayout.PlayerLayout
import com.ivor.ivormusic.ui.player.gradientBrush
import com.ivor.ivormusic.ui.player.gradientColors
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.stateDescription
import com.ivor.ivormusic.data.playerlayout.BlockEffects
import com.ivor.ivormusic.data.playerlayout.BlockMove
import com.ivor.ivormusic.ui.player.glowBlurs
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.playerlayout.BlockShape
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBackground
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutBlockKind
import com.ivor.ivormusic.data.playerlayout.LayoutColor
import com.ivor.ivormusic.data.playerlayout.LayoutSkin
import com.ivor.ivormusic.data.playerlayout.LayoutTextAlign
import com.ivor.ivormusic.data.playerlayout.LayoutPreset
import com.ivor.ivormusic.data.playerlayout.LayoutTextSize
import com.ivor.ivormusic.data.playerlayout.PlayerLayoutPresets
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.player.composeShape
import com.ivor.ivormusic.ui.player.icon
import com.ivor.ivormusic.ui.player.label
import com.ivor.ivormusic.ui.player.playerStyleLabel
import com.ivor.ivormusic.ui.player.playerStyleSubtitle

/* ------------------------------------------------------------------ */
/* Names and icons                                                     */
/* ------------------------------------------------------------------ */

@Composable
internal fun LayoutBlockKind.label(): String = stringResource(
    when (this) {
        LayoutBlockKind.COVER -> R.string.cpl_block_cover
        LayoutBlockKind.HEADER -> R.string.cpl_block_header
        LayoutBlockKind.TOOLBAR -> R.string.cpl_block_toolbar
        LayoutBlockKind.TIME -> R.string.cpl_block_time
        LayoutBlockKind.TITLE -> R.string.cpl_block_title
        LayoutBlockKind.SCRUBBER -> R.string.cpl_block_scrubber
        LayoutBlockKind.TRANSPORT -> R.string.cpl_block_transport
        LayoutBlockKind.BUTTON -> R.string.cpl_block_button
        LayoutBlockKind.LYRICS -> R.string.cpl_block_lyrics
        LayoutBlockKind.VISUALIZER -> R.string.cpl_block_visualizer
        LayoutBlockKind.UP_NEXT -> R.string.cpl_block_up_next
        LayoutBlockKind.PANEL -> R.string.cpl_block_panel
        LayoutBlockKind.TEXT -> R.string.cpl_block_text
        LayoutBlockKind.PHOTO -> R.string.cpl_bg_photo
        LayoutBlockKind.SHAPE -> R.string.cpl_cfg_shape
        LayoutBlockKind.STICKER -> R.string.cpl_block_sticker
        LayoutBlockKind.SVG -> R.string.cpl_block_svg
    }
)

internal fun LayoutBlockKind.icon(): ImageVector = when (this) {
    LayoutBlockKind.COVER -> Icons.Rounded.Album
    LayoutBlockKind.HEADER -> Icons.Rounded.Title
    LayoutBlockKind.TOOLBAR -> Icons.Rounded.MoreHoriz
    LayoutBlockKind.TIME -> Icons.Rounded.Schedule
    LayoutBlockKind.TITLE -> Icons.Rounded.TextFields
    LayoutBlockKind.SCRUBBER -> Icons.Rounded.LinearScale
    LayoutBlockKind.TRANSPORT -> Icons.Rounded.PlayCircle
    LayoutBlockKind.BUTTON -> Icons.Rounded.SmartButton
    LayoutBlockKind.LYRICS -> Icons.Rounded.Lyrics
    LayoutBlockKind.VISUALIZER -> Icons.Rounded.GraphicEq
    LayoutBlockKind.UP_NEXT -> Icons.AutoMirrored.Rounded.QueueMusic
    LayoutBlockKind.PANEL -> Icons.Rounded.CropSquare
    LayoutBlockKind.TEXT -> Icons.Rounded.TextFields
    LayoutBlockKind.PHOTO -> Icons.Rounded.Image
    LayoutBlockKind.SHAPE -> Icons.Rounded.Category
    LayoutBlockKind.STICKER -> Icons.Rounded.EmojiEmotions
    LayoutBlockKind.SVG -> Icons.Rounded.Draw
}

/** A block's name in the editor: a button is called by what it does. */
@Composable
internal fun LayoutBlock.editorLabel(): String = when (kind) {
    LayoutBlockKind.BUTTON -> action.label()
    LayoutBlockKind.STICKER -> sticker.label()
    else -> kind.label()
}

@Composable
private fun BlockShape.label(): String = stringResource(
    when (this) {
        BlockShape.SQUARE -> R.string.cpl_shape_square
        BlockShape.ROUNDED -> R.string.cpl_shape_rounded
        BlockShape.ROUND -> R.string.cpl_shape_round
        BlockShape.COOKIE -> R.string.cpl_shape_cookie
        BlockShape.CLOVER -> R.string.cpl_shape_clover
        BlockShape.FLOWER -> R.string.cpl_shape_flower
        BlockShape.ARCH -> R.string.cpl_shape_arch
        BlockShape.SOFT_BURST -> R.string.cpl_shape_burst
        BlockShape.GEM -> R.string.cpl_shape_gem
        BlockShape.SUNNY -> R.string.cpl_shape_sunny
        BlockShape.HEART -> R.string.cpl_shape_heart
        BlockShape.STAR -> R.string.cpl_shape_star
        BlockShape.DIAMOND -> R.string.cpl_shape_diamond
        BlockShape.TRIANGLE -> R.string.cpl_shape_triangle
        BlockShape.PUFFY -> R.string.cpl_shape_puffy
        BlockShape.BUN -> R.string.cpl_shape_bun
        BlockShape.GHOST -> R.string.cpl_shape_ghost
        BlockShape.PIXEL -> R.string.cpl_shape_pixel
        BlockShape.BOOM -> R.string.cpl_shape_boom
    }
)

@Composable
internal fun LayoutBackground.label(): String = stringResource(
    when (this) {
        LayoutBackground.AMBIENT -> R.string.cpl_bg_ambient
        LayoutBackground.CONTAINER -> R.string.cpl_bg_container
        LayoutBackground.BOARD -> R.string.cpl_bg_board
        LayoutBackground.SPLIT -> R.string.cpl_bg_split
        LayoutBackground.CANVAS -> R.string.cpl_bg_canvas
        LayoutBackground.SOLID -> R.string.cpl_bg_solid
        LayoutBackground.TONAL -> R.string.cpl_bg_tonal
        LayoutBackground.COVER -> R.string.cpl_bg_cover
        LayoutBackground.GRADIENT -> R.string.cpl_bg_gradient
        LayoutBackground.PHOTO -> R.string.cpl_bg_photo
    }
)

/* ------------------------------------------------------------------ */
/* Block settings                                                      */
/* ------------------------------------------------------------------ */

@Composable
internal fun ConfigSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        content()
    }
}

@Composable
internal fun ConfigNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Every action as a tile with its icon, three to a row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActionGrid(
    actions: List<LayoutAction>,
    selected: LayoutAction,
    onSelect: (LayoutAction) -> Unit,
) {
    FlowRow(
        maxItemsInEachRow = 3,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        actions.forEach { action ->
            val isSelected = action == selected
            Surface(
                onClick = { onSelect(action) },
                shape = RoundedCornerShape(if (isSelected) 22.dp else 16.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                ) {
                    Icon(action.icon(), contentDescription = null, modifier = Modifier.size(24.dp))
                    Text(
                        text = action.label(),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // Keep a short last row at the grid's column width.
        repeat((3 - actions.size % 3) % 3) { Spacer(Modifier.weight(1f)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceChips(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                leadingIcon = if (option == selected) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                }
            )
        }
    }
}

/**
 * The scheme's own colours, neutral being the ink on the ground, then one of
 * the user's. Words and bars take the theme's ink or a picked colour only, so
 * they show the one swatch ([themed] false).
 */
@Composable
internal fun ColorSection(block: LayoutBlock, themed: Boolean, onChange: (LayoutBlock) -> Unit) = ColorRow(
    title = stringResource(R.string.cpl_cfg_color),
    colors = if (themed) LayoutColor.entries else listOf(LayoutColor.NEUTRAL),
    selected = if (themed) block.color else LayoutColor.NEUTRAL,
    own = block.ownColor,
    onPick = { onChange(block.copy(color = if (themed) it else block.color, ownColor = null)) },
    onOwn = { onChange(block.copy(ownColor = it)) }
)

@Composable
private fun ColorRow(
    title: String,
    colors: List<LayoutColor>,
    selected: LayoutColor,
    own: Int?,
    onPick: (LayoutColor) -> Unit,
    onOwn: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    ConfigSection(title) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            colors.forEach { color ->
                val (fill, name) = when (color) {
                    LayoutColor.PRIMARY -> scheme.primary to stringResource(R.string.cpl_color_primary)
                    LayoutColor.SECONDARY -> scheme.secondary to stringResource(R.string.cpl_color_secondary)
                    LayoutColor.TERTIARY -> scheme.tertiary to stringResource(R.string.cpl_color_tertiary)
                    LayoutColor.NEUTRAL -> scheme.inverseSurface to stringResource(R.string.cpl_color_neutral)
                }
                ColorSwatch(
                    fill = SolidColor(fill),
                    name = name,
                    selected = own == null && color == selected,
                    onClick = { onPick(color) }
                )
            }
            ColorSwatch(
                fill = own?.let { SolidColor(Color(it)) } ?: rainbow,
                name = stringResource(R.string.cpl_color_own),
                selected = own != null,
                onClick = { picking = true }
            )
        }
    }
    if (picking) {
        ColorPickerDialog(
            initial = own ?: scheme.primary.toArgb(),
            onPick = {
                picking = false
                onOwn(it)
            },
            onDismiss = { picking = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShapeSection(block: LayoutBlock, onChange: (LayoutBlock) -> Unit, shapes: List<BlockShape>) {
    val scheme = MaterialTheme.colorScheme
    ConfigSection(stringResource(R.string.cpl_cfg_shape)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            shapes.forEach { shape ->
                val isSelected = shape == block.shape
                val name = shape.label()
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) scheme.secondaryContainer else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onChange(block.copy(shape = shape)) }
                        .semantics { contentDescription = name }
                        .padding(9.dp)
                        .clip(shape.composeShape())
                        .background(if (isSelected) scheme.primary else scheme.surfaceContainerHighest)
                )
            }
        }
    }
}

/**
 * Tilt and effects, which every block takes in any style. The sliders draw as
 * they move through [onPreview] and are one undo step a drag.
 */
@Composable
internal fun EffectsSection(
    block: LayoutBlock,
    onChange: (LayoutBlock) -> Unit,
    onPreview: (LayoutBlock) -> Unit,
    onPreviewDone: () -> Unit,
) {
    val effects = block.effects
    fun preview(next: BlockEffects) = onPreview(block.copy(effects = next))
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.cpl_fx_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            if (effects != BlockEffects()) {
                TextButton(onClick = { onChange(block.copy(effects = BlockEffects())) }) {
                    Text(stringResource(R.string.cpl_fx_reset))
                }
            }
        }
        ConfigSlider(
            title = stringResource(R.string.cpl_fx_tilt),
            value = effects.rotation,
            range = -180f..180f,
            text = stringResource(R.string.cpl_fx_degrees, effects.rotation.roundToInt()),
            onChange = { preview(effects.copy(rotation = easeToEighths(it))) },
            onDone = onPreviewDone,
        )
        ConfigSlider(
            title = stringResource(R.string.cpl_fx_opacity),
            value = effects.opacity,
            range = BlockEffects.MIN_OPACITY..1f,
            text = percent(effects.opacity),
            onChange = { preview(effects.copy(opacity = if (it > 0.985f) 1f else it)) },
            onDone = onPreviewDone,
        )
        ConfigSlider(
            title = stringResource(R.string.cpl_fx_outline),
            value = effects.outline,
            range = 0f..BlockEffects.MAX_OUTLINE,
            text = percent(effects.outline / BlockEffects.MAX_OUTLINE),
            onChange = { preview(effects.copy(outline = if (it < 0.2f) 0f else it)) },
            onDone = onPreviewDone,
        )
        ConfigSlider(
            title = stringResource(R.string.cpl_fx_shadow),
            value = effects.shadow,
            range = 0f..1f,
            text = percent(effects.shadow),
            onChange = { preview(effects.copy(shadow = if (it < 0.02f) 0f else it)) },
            onDone = onPreviewDone,
        )
        if (glowBlurs) {
            ConfigSlider(
                title = stringResource(R.string.cpl_fx_glow),
                value = effects.glow,
                range = 0f..1f,
                text = percent(effects.glow),
                onChange = { preview(effects.copy(glow = if (it < 0.02f) 0f else it)) },
                onDone = onPreviewDone,
            )
        }
        // Only once there is an edge or a glow to colour.
        if (effects.outline > 0f || effects.glow > 0f) {
            ColorRow(
                title = stringResource(R.string.cpl_fx_color),
                colors = LayoutColor.entries,
                selected = effects.color,
                own = effects.ownColor,
                onPick = { onChange(block.copy(effects = effects.copy(color = it, ownColor = null))) },
                onOwn = { onChange(block.copy(effects = effects.copy(ownColor = it))) }
            )
        }
        ConfigSection(stringResource(R.string.cpl_move_title)) {
            ChoiceChips(
                options = BlockMove.entries,
                selected = effects.move,
                label = {
                    stringResource(
                        when (it) {
                            BlockMove.NONE -> R.string.cpl_move_none
                            BlockMove.PULSE -> R.string.cpl_move_pulse
                            BlockMove.FLOAT -> R.string.cpl_move_float
                            BlockMove.SWAY -> R.string.cpl_move_sway
                            BlockMove.SPIN -> R.string.cpl_move_spin
                        }
                    )
                },
                onSelect = { onChange(block.copy(effects = effects.copy(move = it))) }
            )
        }
        if (effects.move != BlockMove.NONE) {
            ConfigSlider(
                title = stringResource(
                    if (effects.move == BlockMove.SPIN) R.string.cpl_move_speed else R.string.cpl_move_amount
                ),
                value = effects.moveAmount,
                range = 0f..1f,
                text = percent(effects.moveAmount),
                onChange = { preview(effects.copy(moveAmount = it)) },
                onDone = onPreviewDone,
            )
            ConfigNote(stringResource(R.string.cpl_move_note))
        }
    }
}

internal fun percent(fraction: Float) = "${(fraction * 100).roundToInt()}%"

/** Upright and the eighths of a turn pull a little, so straight is easy to find again. */
internal fun easeToEighths(degrees: Float, within: Float = 3f): Float {
    val nearest = (degrees / 45f).roundToInt() * 45f
    return if (abs(degrees - nearest) <= within) nearest else degrees
}

@Composable
internal fun ConfigSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    text: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = title
                    stateDescription = text
                }
        )
    }
}

@Composable
internal fun ConfigToggles(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(vertical = 4.dp)
    ) { content() }
}

@Composable
internal fun ConfigToggle(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/* ------------------------------------------------------------------ */
/* Background                                                          */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackgroundSheet(
    layout: PlayerLayout,
    onChange: (PlayerLayout) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = layout.background
    val latest by rememberUpdatedState(layout)
    val change by rememberUpdatedState(onChange)
    // What a slider is doing before it is let go, which is when it is one undo step.
    var paint by remember(layout.paint) { mutableStateOf(layout.paint) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            LayoutPhotos.add(context, uri)?.let { name ->
                change(latest.copy(background = LayoutBackground.PHOTO, paint = latest.paint.copy(photo = name)))
            }
        }
    }
    fun choosePhoto() = photoPicker.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    )
    AdaptiveModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.cpl_background),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (selected == LayoutBackground.GRADIENT) {
                GradientOptions(
                    paint = paint,
                    onPreview = { paint = it },
                    onDone = { onChange(layout.copy(paint = it)) }
                )
            }
            if (selected == LayoutBackground.PHOTO) {
                PhotoOptions(
                    paint = paint,
                    onChoose = ::choosePhoto,
                    onPreview = { paint = it },
                    onDone = { onChange(layout.copy(paint = it)) }
                )
            }
            FlowRow(
                maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LayoutBackground.entries.forEach { background ->
                    val isSelected = background == selected
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (isSelected) scheme.secondaryContainer else scheme.surfaceContainerHigh
                            )
                            .clickable(role = Role.RadioButton) {
                                if (background == LayoutBackground.PHOTO && layout.paint.photo == null) {
                                    choosePhoto()
                                } else {
                                    onChange(layout.copy(background = background))
                                }
                            }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.4f)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    when (background) {
                                        LayoutBackground.AMBIENT -> Modifier.background(
                                            Brush.linearGradient(
                                                listOf(scheme.primaryContainer, scheme.tertiaryContainer)
                                            )
                                        )
                                        LayoutBackground.SOLID -> Modifier
                                            .background(scheme.surface)
                                            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                                        LayoutBackground.TONAL -> Modifier.background(scheme.primaryContainer)
                                        LayoutBackground.CONTAINER -> Modifier.background(scheme.primaryContainer)
                                        LayoutBackground.BOARD, LayoutBackground.CANVAS -> Modifier.background(scheme.surfaceContainerLowest)
                                        LayoutBackground.SPLIT -> Modifier.background(
                                            Brush.verticalGradient(
                                                0f to scheme.surfaceContainerLow, 0.45f to scheme.surfaceContainerLow,
                                                0.45f to scheme.surfaceContainerLowest, 1f to scheme.surfaceContainerLowest
                                            )
                                        )
                                        LayoutBackground.GRADIENT -> Modifier.background(
                                            gradientBrush(paint.gradientColors(scheme), paint.angle)
                                        )
                                        LayoutBackground.PHOTO -> Modifier.background(scheme.surfaceContainerHighest)
                                        LayoutBackground.COVER -> Modifier.background(
                                            Brush.verticalGradient(
                                                listOf(scheme.primary, scheme.surface)
                                            )
                                        )
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (background == LayoutBackground.PHOTO) {
                                val photo = paint.photo
                                if (photo != null) {
                                    coil3.compose.AsyncImage(
                                        model = LayoutPhotos.file(context, photo),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = paint.dim)))
                                } else {
                                    Icon(
                                        Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            if (background == LayoutBackground.COVER) {
                                Icon(
                                    Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Text(
                            text = background.label(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) scheme.onSecondaryContainer else scheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Start from                                                          */
/* ------------------------------------------------------------------ */

/**
 * Every built-in player as a layout to start from, then the two that are not
 * a player. Each tile is drawn from the preset's own blocks, so the picture is
 * what lands on the screen. Picking one replaces what is on the screen, as one
 * undo step.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StartFromSheet(
    current: LayoutPreset?,
    /** Each player as read off the real thing, as it arrives; the rest draw their hand-built layout. */
    captured: Map<LayoutPreset, List<LayoutBlock>>,
    onPick: (LayoutPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val built = remember { LayoutPreset.entries.associateWith { PlayerLayoutPresets.build(it, "") } }
    val previews = LayoutPreset.entries.associateWith { preset ->
        captured[preset]?.let { blocks ->
            com.ivor.ivormusic.data.playerlayout.PlayerLayout(
                id = "",
                name = "",
                background = PlayerLayoutPresets.backgroundFor(preset),
                blocks = blocks
            )
        } ?: built.getValue(preset)
    }
    AdaptiveModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.cpl_start_from_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.cpl_start_from_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val styled = LayoutPreset.entries.filter { it.style != null }
            val other = LayoutPreset.entries.filter { it.style == null }
            Text(
                text = stringResource(R.string.cpl_start_from_styles),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
            PresetGrid(styled, previews, current, onPick)
            Text(
                text = stringResource(R.string.cpl_start_from_other),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
            PresetGrid(other, previews, current, onPick)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetGrid(
    presets: List<LayoutPreset>,
    previews: Map<LayoutPreset, com.ivor.ivormusic.data.playerlayout.PlayerLayout>,
    current: LayoutPreset?,
    onPick: (LayoutPreset) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        maxItemsInEachRow = 3,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        presets.forEach { preset ->
            val isCurrent = preset == current
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isCurrent) scheme.secondaryContainer else scheme.surfaceContainerHigh)
                    .clickable(role = Role.Button) { onPick(preset) }
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LayoutWireframe(
                    layout = previews.getValue(preset),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.47f)
                        .clip(RoundedCornerShape(12.dp))
                        .then(
                            if (isCurrent) Modifier.border(2.dp, scheme.primary, RoundedCornerShape(12.dp))
                            else Modifier
                        )
                )
                Text(
                    text = preset.label(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isCurrent) scheme.onSecondaryContainer else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isCurrent) {
                        stringResource(R.string.cpl_start_from_current)
                    } else {
                        preset.subtitle()
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) scheme.primary else scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        repeat((3 - presets.size % 3) % 3) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun LayoutPreset.subtitle(): String = style?.let { playerStyleSubtitle(it) } ?: stringResource(
    if (this == LayoutPreset.LYRICS) R.string.cpl_preset_lyrics_sub else R.string.cpl_preset_blank_sub
)

/* ------------------------------------------------------------------ */
/* Dialogs                                                             */
/* ------------------------------------------------------------------ */

@Composable
internal fun RenameLayoutDialog(
    name: String,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.cpl_rename)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(40) },
                label = { Text(stringResource(R.string.cpl_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRename(text.trim()) },
                enabled = text.isNotBlank()
            ) { Text(stringResource(R.string.cpl_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
internal fun DiscardLayoutDialog(onDiscard: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.cpl_discard_title)) },
        text = { Text(stringResource(R.string.cpl_discard_body)) },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.cpl_discard)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cpl_keep_editing)) }
        }
    )
}
