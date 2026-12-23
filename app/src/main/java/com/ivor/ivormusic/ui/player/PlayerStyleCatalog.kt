package com.ivor.ivormusic.ui.player
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Canvas
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.ivor.ivormusic.data.PlayerStyle

/**
 * The one description of a player style.
 *
 * There used to be three hardcoded lists - the settings chips, the onboarding
 * pair and the style wheel - and adding a style meant remembering all of them.
 * They now all read this, so a new style is one entry here plus the branch in
 * [ExpandablePlayer] that renders it.
 *
 * [polygon] is the die-cut identity the wheel blooms into; shape signals which
 * style you are aiming at before the label is readable.
 */
internal data class PlayerStyleInfo(
    val style: PlayerStyle,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val polygon: RoundedPolygon
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal val playerStyleCatalog: List<PlayerStyleInfo> = listOf(
    PlayerStyleInfo(
        PlayerStyle.CLASSIC, "Classic", "Button controls for playback",
        Icons.Rounded.PlayCircle, MaterialShapes.Circle
    ),
    PlayerStyleInfo(
        PlayerStyle.GESTURE, "Gesture", "Swipe album art to navigate",
        Icons.Rounded.SwipeRight, MaterialShapes.Pill
    ),
    PlayerStyleInfo(
        PlayerStyle.EDITORIAL, "Editorial", "Two-tone magazine layout",
        Icons.Rounded.Newspaper, MaterialShapes.Flower
    ),
    // The enum key stays POSTER for SharedPreferences compatibility; every
    // user-facing string says Canvas.
    PlayerStyleInfo(
        PlayerStyle.POSTER, "Canvas", "Full-bleed album art",
        Icons.Rounded.Wallpaper, MaterialShapes.Gem
    ),
    PlayerStyleInfo(
        PlayerStyle.BENTO, "Bento", "Squishy grid of flat tiles",
        Icons.Rounded.GridView, MaterialShapes.Cookie4Sided
    ),
    PlayerStyleInfo(
        PlayerStyle.STICKER, "Sticker", "Die-cut art with toy physics",
        Icons.Rounded.Interests, MaterialShapes.Clover4Leaf
    ),
    PlayerStyleInfo(
        PlayerStyle.MORPH, "Morph", "Living shape that breathes",
        Icons.Rounded.Animation, MaterialShapes.SoftBurst
    ),
    PlayerStyleInfo(
        PlayerStyle.DIAL, "Dial", "Rotary ring, spin to scrub",
        Icons.Rounded.RadioButtonChecked, MaterialShapes.Sunny
    ),
    PlayerStyleInfo(
        PlayerStyle.HERO, "Hero", "Full-bleed art, big play button",
        Icons.Rounded.Landscape, MaterialShapes.Arch
    ),
    PlayerStyleInfo(
        PlayerStyle.CUSTOM, "Custom", "A player you lay out yourself",
        Icons.Rounded.DashboardCustomize, MaterialShapes.Puffy
    )
)

internal fun playerStyleInfo(style: PlayerStyle): PlayerStyleInfo =
    playerStyleCatalog.firstOrNull { it.style == style } ?: playerStyleCatalog.first()

/**
 * Picks a player style from a grid of tiles that each draw a miniature of the
 * layout they select: a name does not tell anyone what "Bento" looks like.
 *
 * As many columns as fit, three on a phone and five on a tablet, so the
 * miniatures stay miniatures. Small tiles carry the name alone and the chosen
 * style's line sits under the grid.
 *
 * Deliberately not lazy. It renders inside a scrolling settings page and inside
 * onboarding's `verticalScroll` column, and a lazy grid nested in a scrollable
 * parent has unbounded height.
 */
@Composable
internal fun PlayerStylePicker(
    currentStyle: PlayerStyle,
    onStyleSelected: (PlayerStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = ((maxWidth + 8.dp) / 98.dp).toInt().coerceIn(2, 5)
        val roomy = maxWidth / columns >= 132.dp
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            playerStyleCatalog.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { info ->
                        PlayerStyleTile(
                            info = info,
                            selected = info.style == currentStyle,
                            onClick = { onStyleSelected(info.style) },
                            modifier = Modifier.weight(1f),
                            showSubtitle = roomy
                        )
                    }
                    // Keeps the tiles of a short last row the size of the rest.
                    repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
            if (!roomy) Text(
                text = playerStyleSubtitle(currentStyle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
internal fun PlayerStyleTile(
    info: PlayerStyleInfo,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSubtitle: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "tileScale"
    )
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .then(
                if (selected) Modifier.background(scheme.primaryContainer).border(2.dp, scheme.primary, shape)
                else Modifier
            )
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            PlayerStylePreview(style = info.style, modifier = Modifier.fillMaxWidth().aspectRatio(0.7f))
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playerStyleLabel(info.style),
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showSubtitle) Text(
            text = playerStyleSubtitle(info.style),
            color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.75f) else scheme.onSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Each player style as a phone in miniature: its cover, title, progress and
 * buttons where the real one has them.
 *
 * Drawn on a sheet of 100 by 164 units and scaled as a whole, so it keeps its
 * proportions in a tile of any size. It used to be boxes laid out in dp, which
 * a wide tile stretched into slabs beside three specks of buttons.
 */
@Composable
internal fun PlayerStylePreview(style: PlayerStyle, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Canvas(modifier) {
        val unit = minOf(size.width / 100f, size.height / 164f)
        translate((size.width - 100f * unit) / 2f, (size.height - 164f * unit) / 2f) {
            scale(unit, unit, pivot = Offset.Zero) {
                val screen = Path().apply { addRoundRect(RoundRect(0f, 0f, 100f, 164f, CornerRadius(13f))) }
                drawPath(screen, scheme.surfaceContainerLowest)
                clipPath(screen) { StyleMiniature(this, scheme).draw(style) }
                drawPath(screen, scheme.outlineVariant, style = Stroke(1.5f))
            }
        }
    }
}

/** The pen for [PlayerStylePreview]. Every number is in its 100 by 164 sheet. */
private class StyleMiniature(private val scope: DrawScope, private val scheme: ColorScheme) {
    private val accent = scheme.primary
    private val quiet = scheme.secondaryContainer
    private val ink = scheme.onSurface.copy(alpha = 0.75f)
    private val faint = scheme.onSurface.copy(alpha = 0.28f)

    /** Whichever of the pair is the light one, for marks drawn over a cover. */
    private val light = if (scheme.surface.luminance() > 0.5f) scheme.surface else scheme.onSurface

    fun draw(style: PlayerStyle) = when (style) {
        PlayerStyle.CLASSIC -> {
            cover(box(12f, 16f, 76f, 76f, 9f), 12f, 16f, 76f)
            bar(12f, 102f, 50f, 5.5f, ink)
            bar(12f, 111f, 32f, 4f, faint)
            progress(12f, 124f, 76f)
            transport(144f)
        }
        // The neighbouring covers peek in from both sides.
        PlayerStyle.GESTURE -> {
            bar(-12f, 38f, 20f, 62f, quiet, 7f)
            bar(92f, 38f, 20f, 62f, quiet, 7f)
            cover(box(14f, 26f, 72f, 86f, 13f), 14f, 26f, 86f)
            bar(28f, 122f, 44f, 5.5f, ink)
            bar(36f, 131f, 28f, 4f, faint)
            progress(24f, 146f, 52f)
        }
        PlayerStyle.EDITORIAL -> {
            cover(box(0f, 0f, 100f, 80f, 0f), 0f, 0f, 100f)
            bar(10f, 89f, 72f, 9f, accent, 2f)
            bar(10f, 102f, 46f, 9f, accent, 2f)
            bar(10f, 117f, 28f, 3f, faint)
            progress(10f, 128f, 80f)
            play(81f, 147f, 9f)
            skip(17f, 147f, forward = false)
            skip(60f, 147f, forward = true)
        }
        PlayerStyle.POSTER -> {
            cover(box(0f, 0f, 100f, 164f, 0f), 0f, 0f, 164f)
            shade(70f, 164f)
            bar(10f, 108f, 58f, 6f, light)
            bar(10f, 118f, 34f, 4f, light.copy(alpha = 0.65f))
            bar(10f, 129f, 80f, 2.5f, light.copy(alpha = 0.4f))
            bar(10f, 129f, 34f, 2.5f, light)
            play(50f, 147f, 9f, light, scheme.scrim)
            skip(24f, 147f, forward = false, light)
            skip(76f, 147f, forward = true, light)
        }
        PlayerStyle.BENTO -> {
            cover(box(8f, 12f, 84f, 62f, 11f), 8f, 12f, 84f)
            bar(8f, 79f, 84f, 24f, quiet, 9f)
            bar(16f, 86f, 44f, 5f, ink)
            bar(16f, 94f, 26f, 3.5f, faint)
            bar(8f, 108f, 42f, 44f, accent, 13f)
            triangle(29f, 130f, 8f, scheme.onPrimary)
            bar(55f, 108f, 37f, 19.5f, scheme.tertiaryContainer, 9f)
            skip(73.5f, 117.7f, forward = true, scheme.onTertiaryContainer)
            bar(55f, 132.5f, 37f, 19.5f, quiet, 9f)
            skip(73.5f, 142.2f, forward = false, scheme.onSecondaryContainer)
        }
        // Tilted, with the white edge a die-cut sticker has.
        PlayerStyle.STICKER -> {
            scope.rotate(-12f, Offset(50f, 58f)) {
                drawPath(polygon(MaterialShapes.Clover4Leaf, 5f, 13f, 90f), scheme.surfaceContainerHighest)
            }
            scope.rotate(-12f, Offset(50f, 58f)) {
                cover(polygon(MaterialShapes.Clover4Leaf, 11f, 19f, 78f), 11f, 19f, 78f)
            }
            bar(26f, 112f, 48f, 5.5f, ink)
            bar(35f, 121f, 30f, 4f, faint)
            transport(143f)
        }
        PlayerStyle.MORPH -> {
            bar(0f, 0f, 100f, 164f, scheme.primaryContainer, 0f)
            cover(polygon(MaterialShapes.SoftBurst, 9f, 17f, 82f), 9f, 17f, 82f)
            bar(26f, 112f, 48f, 5.5f, ink)
            bar(35f, 121f, 30f, 4f, faint)
            bar(29f, 133f, 42f, 19f, accent, 9.5f)
            triangle(50f, 142.5f, 5.5f, scheme.onPrimary)
        }
        // The scrub ring around a round cover, a third of the way through.
        PlayerStyle.DIAL -> {
            scope.drawCircle(quiet, 39f, Offset(50f, 58f), style = Stroke(6f))
            scope.drawArc(
                accent, -90f, 125f, useCenter = false, topLeft = Offset(11f, 19f), size = Size(78f, 78f),
                style = Stroke(6f, cap = StrokeCap.Round)
            )
            scope.drawCircle(accent, 6f, Offset(82f, 80.4f))
            val round = Path().apply { addOval(Rect(22f, 30f, 78f, 86f)) }
            cover(round, 22f, 30f, 56f)
            bar(26f, 112f, 48f, 5.5f, ink)
            bar(35f, 121f, 30f, 4f, faint)
            transport(143f)
        }
        PlayerStyle.HERO -> {
            cover(box(0f, 0f, 100f, 100f, 0f), 0f, 0f, 100f)
            shade(48f, 100f)
            bar(10f, 78f, 56f, 6f, light)
            bar(10f, 88f, 32f, 4f, light.copy(alpha = 0.65f))
            play(30f, 131f, 21f)
            bar(57f, 110f, 15f, 42f, quiet, 7.5f)
            skip(64.5f, 131f, forward = false, scheme.onSecondaryContainer)
            bar(77f, 110f, 15f, 42f, quiet, 7.5f)
            skip(84.5f, 131f, forward = true, scheme.onSecondaryContainer)
        }
        // Pieces off the grid, one lifted out of the outline it came from.
        PlayerStyle.CUSTOM -> {
            cover(polygon(MaterialShapes.Puffy, 8f, 12f, 58f), 8f, 12f, 58f)
            val dashes = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)))
            scope.drawPath(box(66f, 66f, 26f, 26f, 6f), accent, style = dashes)
            scope.rotate(10f, Offset(80f, 38f)) { drawPath(box(68f, 26f, 24f, 24f, 6f), scheme.tertiaryContainer) }
            bar(12f, 80f, 44f, 5.5f, ink)
            bar(12f, 89f, 28f, 4f, faint)
            scope.drawPath(box(8f, 104f, 84f, 48f, 9f), faint, style = dashes)
            progress(16f, 114f, 68f)
            play(28f, 136f, 9f)
            bar(45f, 129f, 39f, 14f, quiet, 7f)
        }
    }

    private fun box(x: Float, y: Float, width: Float, height: Float, corner: Float) = Path().apply {
        addRoundRect(RoundRect(x, y, x + width, y + height, CornerRadius(corner)))
    }

    private fun polygon(shape: RoundedPolygon, x: Float, y: Float, side: Float): Path {
        val outline = EditorialPolygonShape(shape).createOutline(Size(side, side), LayoutDirection.Ltr, scope)
        return Path().apply { addPath((outline as Outline.Generic).path, Offset(x, y)) }
    }

    /** A cover with something on it: a sun over two hills, in the palette's own colours. */
    private fun cover(shape: Path, x: Float, y: Float, side: Float) = scope.clipPath(shape) {
        drawRect(
            Brush.linearGradient(
                listOf(scheme.tertiary, scheme.primary), Offset(x, y), Offset(x + side * 0.6f, y + side)
            ),
            topLeft = Offset(x, y), size = Size(maxOf(side, 100f), side)
        )
        val wide = maxOf(side * 0.62f, 50f)
        drawCircle(light.copy(alpha = 0.85f), side * 0.11f, Offset(x + wide, y + side * 0.32f))
        drawCircle(light.copy(alpha = 0.22f), side * 0.5f, Offset(x + side * 0.22f, y + side * 1.08f))
        drawCircle(light.copy(alpha = 0.3f), side * 0.42f, Offset(x + wide * 1.25f, y + side * 1.12f))
    }

    private fun shade(from: Float, to: Float) = scope.drawRect(
        Brush.verticalGradient(
            listOf(scheme.scrim.copy(alpha = 0f), scheme.scrim.copy(alpha = 0.6f)), startY = from, endY = to
        ),
        topLeft = Offset(0f, from), size = Size(100f, to - from)
    )

    private fun bar(
        x: Float, y: Float, width: Float, height: Float, color: Color, corner: Float = height / 2f
    ) = scope.drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(corner))

    private fun progress(x: Float, y: Float, width: Float) {
        bar(x, y, width, 3f, quiet)
        bar(x, y, width * 0.4f, 3f, accent)
        scope.drawCircle(accent, 3.4f, Offset(x + width * 0.4f, y + 1.5f))
    }

    private fun transport(y: Float) {
        skip(22f, y, forward = false)
        play(50f, y, 11f)
        skip(78f, y, forward = true)
    }

    private fun play(
        x: Float, y: Float, radius: Float, disc: Color = accent, mark: Color = scheme.onPrimary
    ) {
        scope.drawCircle(disc, radius, Offset(x, y))
        triangle(x + radius * 0.08f, y, radius * 0.48f, mark)
    }

    private fun triangle(x: Float, y: Float, reach: Float, color: Color, forward: Boolean = true) {
        val way = if (forward) 1f else -1f
        scope.drawPath(
            Path().apply {
                moveTo(x - way * reach * 0.7f, y - reach)
                lineTo(x + way * reach, y)
                lineTo(x - way * reach * 0.7f, y + reach)
                close()
            },
            color
        )
    }

    private fun skip(x: Float, y: Float, forward: Boolean, color: Color = ink) {
        triangle(x, y, 4.2f, color, forward)
        bar(if (forward) x + 4f else x - 5.6f, y - 4.2f, 1.6f, 8.4f, color)
    }
}

@Composable
internal fun playerStyleLabel(style: PlayerStyle): String = when (style) {
    PlayerStyle.CLASSIC -> stringResource(R.string.ps_style_classic)
    PlayerStyle.GESTURE -> stringResource(R.string.ps_style_gesture)
    PlayerStyle.EDITORIAL -> stringResource(R.string.ps_style_editorial)
    PlayerStyle.POSTER -> stringResource(R.string.ps_style_canvas)
    PlayerStyle.BENTO -> stringResource(R.string.ps_style_bento)
    PlayerStyle.STICKER -> stringResource(R.string.ps_style_sticker)
    PlayerStyle.MORPH -> stringResource(R.string.ps_style_morph)
    PlayerStyle.DIAL -> stringResource(R.string.ps_style_dial)
    PlayerStyle.HERO -> stringResource(R.string.ps_style_hero)
    PlayerStyle.CUSTOM -> stringResource(R.string.ps_style_custom)
}

@Composable
internal fun playerStyleSubtitle(style: PlayerStyle): String = when (style) {
    PlayerStyle.CLASSIC -> stringResource(R.string.ps_sub_classic)
    PlayerStyle.GESTURE -> stringResource(R.string.ps_sub_gesture)
    PlayerStyle.EDITORIAL -> stringResource(R.string.ps_sub_editorial)
    PlayerStyle.POSTER -> stringResource(R.string.ps_sub_canvas)
    PlayerStyle.BENTO -> stringResource(R.string.ps_sub_bento)
    PlayerStyle.STICKER -> stringResource(R.string.ps_sub_sticker)
    PlayerStyle.MORPH -> stringResource(R.string.ps_sub_morph)
    PlayerStyle.DIAL -> stringResource(R.string.ps_sub_dial)
    PlayerStyle.HERO -> stringResource(R.string.ps_sub_hero)
    PlayerStyle.CUSTOM -> stringResource(R.string.ps_sub_custom)
}
