package com.ivor.ivormusic.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.data.playerlayout.BlockEffects
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * A block's tilt and effects, round whatever the block draws.
 *
 * The outline, shadow and glow are made from the block's own drawing rather
 * than from a shape, so they follow the letters of a title and the disc of a
 * Hero button as well as a cover's corners, and a player's skin needs to know
 * nothing about them. The box is always there, so turning an effect on never
 * rebuilds the block inside it.
 */
@Composable
internal fun BlockEffectsBox(
    effects: BlockEffects,
    ink: LayoutInk,
    /** Tells this piece from the others, so they do not all move in step. */
    seed: Int,
    content: @Composable () -> Unit,
) {
    val clock = LocalBlockMotion.current
    val drawn = if (effects.needsLayers) Modifier.silhouetteEffects(effects, ink) else Modifier
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { placeEffects(effects, clock, seed) }
            .then(drawn)
    ) {
        content()
    }
}

/** How far past its block a piece and its effects may draw before being cut. */
private val BLEED = 72.dp

/** Copies of the silhouette set round a ring to make the outline; enough to read as a smooth edge. */
private const val OUTLINE_STEPS = 20

@Composable
private fun Modifier.silhouetteEffects(effects: BlockEffects, ink: LayoutInk): Modifier {
    val edge = effects.ownColor?.let { androidx.compose.ui.graphics.Color(it) } ?: roleColors(effects.color, ink).role
    val shade = MaterialTheme.colorScheme.scrim
    val piece = rememberGraphicsLayer()
    val flat = rememberGraphicsLayer()
    val cut = rememberGraphicsLayer()
    val shadow = rememberGraphicsLayer()
    val glow = rememberGraphicsLayer()
    val whole = rememberGraphicsLayer()
    return this.drawWithContent {
        // Every size in pixels is worked out here, never inside a record block:
        // there the scope's density is the scope itself, and asking it for one
        // calls itself until the stack is gone.
        val bleed = ceil(BLEED.toPx())
        val outline = effects.outline.dp.toPx()
        val shadowBlur = (4f + 16f * effects.shadow).dp.toPx()
        val shadowDrop = (3f + 11f * effects.shadow).dp.toPx()
        val glowBlur = (6f + 22f * effects.glow).dp.toPx()
        val glows = effects.glow > 0f && glowBlurs
        // Every layer is larger than the block: a layer drawn through a tint
        // or a blur is cut at its own bounds, and all of these spill over.
        val span = IntSize(ceil(size.width + bleed * 2).toInt(), ceil(size.height + bleed * 2).toInt())
        piece.record(size = span) {
            translate(bleed, bleed) { this@drawWithContent.drawContent() }
        }
        if (outline > 0f) {
            flat.colorFilter = ColorFilter.tint(edge, BlendMode.SrcIn)
            flat.record(size = span) { drawLayer(piece) }
        }
        cut.record(size = span) {
            if (outline > 0f) {
                for (step in 0 until OUTLINE_STEPS) {
                    val angle = step * 2f * PI.toFloat() / OUTLINE_STEPS
                    translate(cos(angle) * outline, sin(angle) * outline) { drawLayer(flat) }
                }
            }
            drawLayer(piece)
        }
        if (effects.shadow > 0f) {
            shadow.renderEffect = BlurEffect(shadowBlur, shadowBlur, TileMode.Decal)
            shadow.colorFilter = ColorFilter.tint(shade, BlendMode.SrcIn)
            shadow.alpha = 0.25f + 0.4f * effects.shadow
            shadow.record(size = span) { drawLayer(cut) }
        }
        if (glows) {
            glow.renderEffect = BlurEffect(glowBlur, glowBlur, TileMode.Decal)
            glow.colorFilter = ColorFilter.tint(edge, BlendMode.SrcIn)
            glow.alpha = 0.45f + 0.55f * effects.glow
            glow.record(size = span) { drawLayer(cut) }
        }
        whole.alpha = effects.opacity
        whole.record(size = span) {
            if (effects.shadow > 0f) translate(0f, shadowDrop) { drawLayer(shadow) }
            if (glows) {
                drawLayer(glow)
                // Blurring thins it out; a second pass gives it a bright heart.
                drawLayer(glow)
            }
            drawLayer(cut)
        }
        translate(-bleed, -bleed) { drawLayer(whole) }
    }
}

/**
 * Below Android 12 nothing blurs. A shadow still reads as a hard drop there; a
 * glow without its blur is only a second copy hidden behind the piece.
 */
internal val glowBlurs: Boolean
    get() = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
