package com.ivor.ivormusic.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.data.playerlayout.LayoutBackground
import com.ivor.ivormusic.data.playerlayout.LayoutGround
import com.ivor.ivormusic.data.playerlayout.LayoutPreset
import com.ivor.ivormusic.data.playerlayout.PlayerLayoutPresets
import com.ivor.ivormusic.data.playerlayout.PlayerLayoutStore

/*
 * One ground under a style and the companion panel beside it.
 *
 * On a stage (see PlayerFrameKind.STAGE) a style is laid out in a column, but
 * its ground - a flat field, the ambient mist, Sticker's board, Canvas's
 * field - is drawn under the whole window, and the panel is drawn straight on
 * it with no ground of its own. Two grounds chosen to match never did: every
 * style has a different one, so the player read as two apps side by side.
 */

/** How far a style's ground runs past its own column; zero anywhere but on a stage. */
internal val LocalStageBleed = compositionLocalOf { 0.dp }

/** Lays a ground out over the style's column and the panel beside it. */
@Composable
internal fun Modifier.stageBleed(): Modifier {
    val extra = LocalStageBleed.current
    if (extra <= 0.dp) return this
    return this.layout { measurable, constraints ->
        val width = constraints.maxWidth + extra.roundToPx()
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
    }
}

/** `background(color)` for a style's root, reaching under the panel as well. */
@Composable
internal fun Modifier.stageGround(color: Color): Modifier {
    val extra = LocalStageBleed.current
    return this.drawBehind {
        val reach = extra.toPx()
        drawRect(
            color = color,
            topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) -reach else 0f, 0f),
            size = Size(size.width + reach, size.height),
        )
    }
}

/** On a stage, lets a full-bleed cover melt into the ground at the panel's side instead of stopping at a line. */
@Composable
internal fun Modifier.stageFade(): Modifier {
    if (LocalStageBleed.current <= 0.dp) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val solid = 0.68f
            val brush = if (layoutDirection == LayoutDirection.Rtl) {
                Brush.horizontalGradient(0f to Color.Transparent, (1f - solid) to Color.Black)
            } else {
                Brush.horizontalGradient(solid to Color.Black, 1f to Color.Transparent)
            }
            drawRect(brush, blendMode = BlendMode.DstIn)
        }
}

/** On a stage, stops a row of covers at its column's sides, so the next ones do not lie under the panel. */
@Composable
internal fun Modifier.stageClipSides(): Modifier {
    if (LocalStageBleed.current <= 0.dp) return this
    return this.drawWithContent {
        // The sides only: covers tilt and drop past the row's own height.
        clipRect(top = -size.height, bottom = size.height * 2) { this@drawWithContent.drawContent() }
    }
}

/** Softens the top and bottom of a list that has no card around it. */
internal fun Modifier.fadeEdges(edge: Dp = 20.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val stop = (edge.toPx() / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.5f)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                stop to Color.Black,
                1f - stop to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** The colours a style's ground takes on top of it, for the panel that shares the ground. */
@Immutable
internal class StageInk(val field: Color, val ink: Color, val accent: Color, val onAccent: Color)

/** [layoutBackground] is the custom layout's, when [style] is a custom one. */
@Composable
internal fun rememberStageInk(style: PlayerStyle, layoutBackground: LayoutGround?): StageInk {
    val scheme = MaterialTheme.colorScheme
    val target = when (style) {
        PlayerStyle.EDITORIAL -> StageInk(
            scheme.primaryContainer, scheme.onPrimaryContainer, scheme.onPrimaryContainer, scheme.primaryContainer
        )
        PlayerStyle.HERO -> rememberHeroColors().let { StageInk(it.field, it.ink, it.accent, it.onAccent) }
        PlayerStyle.POSTER -> StageInk(CanvasScrim, CanvasGlyph, CanvasGlyph, CanvasScrim)
        PlayerStyle.CUSTOM -> {
            val ground = layoutBackground ?: LayoutGround(LayoutBackground.SOLID)
            val ink = rememberLayoutInk(ground)
            when (ground.kind) {
                LayoutBackground.CONTAINER, LayoutBackground.CANVAS,
                LayoutBackground.GRADIENT, LayoutBackground.PHOTO -> StageInk(ink.field, ink.ink, ink.ink, ink.field)
                else -> StageInk(ink.field, ink.ink, scheme.primary, scheme.onPrimary)
            }
        }
        PlayerStyle.CLASSIC, PlayerStyle.GESTURE, PlayerStyle.MORPH ->
            StageInk(scheme.background, scheme.onSurface, scheme.primary, scheme.onPrimary)
        PlayerStyle.BENTO, PlayerStyle.STICKER, PlayerStyle.DIAL ->
            StageInk(scheme.surfaceContainerLowest, scheme.onSurface, scheme.primary, scheme.onPrimary)
    }
    // Moves with the style's own crossfade rather than cutting ahead of it.
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val field by animateColorAsState(target.field, spec, label = "stageField")
    val ink by animateColorAsState(target.ink, spec, label = "stageInk")
    val accent by animateColorAsState(target.accent, spec, label = "stageAccent")
    val onAccent by animateColorAsState(target.onAccent, spec, label = "stageOnAccent")
    return StageInk(field, ink, accent, onAccent)
}

/** The player's scheme restated in the ground's own colours, so everything in the panel belongs to it. */
internal fun ColorScheme.onStage(stage: StageInk): ColorScheme {
    fun tone(amount: Float) = lerp(stage.field, stage.ink, amount)
    return copy(
        primary = stage.accent,
        onPrimary = stage.onAccent,
        primaryContainer = stage.accent,
        onPrimaryContainer = stage.onAccent,
        secondaryContainer = tone(0.18f),
        onSecondaryContainer = stage.ink,
        background = stage.field,
        onBackground = stage.ink,
        surface = stage.field,
        onSurface = stage.ink,
        surfaceVariant = tone(0.16f),
        onSurfaceVariant = tone(0.78f),
        surfaceContainerLowest = stage.field,
        surfaceContainerLow = tone(0.05f),
        surfaceContainer = tone(0.08f),
        surfaceContainerHigh = tone(0.12f),
        surfaceContainerHighest = tone(0.16f),
        outline = tone(0.5f),
        outlineVariant = tone(0.25f),
    )
}

/**
 * What a style's own queue and lyrics buttons do on a stage: both are already
 * beside it, so opening one turns the panel to it and nothing opens over the
 * player.
 */
internal class StagePaneOpener(private val open: () -> Unit) : MutableState<Boolean> {
    override var value: Boolean
        get() = false
        set(requested) { if (requested) open() }
    override fun component1(): Boolean = false
    override fun component2(): (Boolean) -> Unit = { value = it }
}

/** The ground of the custom layout in use; Classic's preset while none is saved, as the player draws it. */
@Composable
internal fun currentLayoutBackground(): LayoutGround {
    val context = LocalContext.current
    val store = remember(context) { PlayerLayoutStore(context) }
    val layouts by store.layouts.collectAsState()
    val activeId by store.activeId.collectAsState()
    return PlayerLayoutStore.active(layouts, activeId)?.ground
        ?: LayoutGround(PlayerLayoutPresets.backgroundFor(LayoutPreset.CLASSIC))
}
