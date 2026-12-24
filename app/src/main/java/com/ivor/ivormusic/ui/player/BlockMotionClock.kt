package com.ivor.ivormusic.ui.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.data.playerlayout.BlockEffects
import com.ivor.ivormusic.data.playerlayout.BlockMove
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.service.VisualizerBus
import com.ivor.ivormusic.util.BeatFollower
import kotlin.math.sin

/**
 * The one clock every moving piece of a layout reads, so a layout full of them
 * costs one frame loop. Read only inside `graphicsLayer { }`: a frame then
 * moves layers and recomposes nothing.
 */
@Stable
internal class BlockMotionClock {
    /** Seconds of music moved to. It stands still while paused, so a spun piece stops where it is. */
    var phase by mutableFloatStateOf(0f)

    /** 0 at rest, 1 in full swing; eased, so pausing settles pieces instead of dropping them. */
    var strength by mutableFloatStateOf(0f)

    /** The current beat, 0 to 1. */
    var kick by mutableFloatStateOf(0f)
}

internal val LocalBlockMotion = staticCompositionLocalOf<BlockMotionClock?> { null }

private const val EASE_SECONDS = 0.6f

/** The clock for [blocks], or null when nothing in them moves or motion is not wanted. */
@Composable
internal fun rememberBlockMotion(blocks: List<LayoutBlock>, playing: Boolean, enabled: Boolean): BlockMotionClock? {
    val still = rememberStillPreferred()
    val moves = blocks.any { it.effects.move != BlockMove.NONE }
    val pulses = blocks.any { it.effects.move == BlockMove.PULSE }
    val clock = remember { BlockMotionClock() }
    val runs = enabled && moves && !still
    LaunchedEffect(runs, pulses, playing) {
        if (!runs || (!playing && clock.strength == 0f)) return@LaunchedEffect
        val listening = pulses && playing
        // The band count already in use: the last caller's wins, and a
        // visualizer beside this piece must keep the one its user chose.
        if (listening) VisualizerBus.acquire(VisualizerBus.bandCount)
        try {
            val beat = BeatFollower()
            var last = withFrameNanos { it }
            while (playing || clock.strength > 0f) {
                val now = withFrameNanos { it }
                val seconds = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                last = now
                val step = seconds / EASE_SECONDS
                clock.strength = (clock.strength + if (playing) step else -step).coerceIn(0f, 1f)
                clock.phase += seconds * clock.strength
                clock.kick = if (listening) {
                    val heard = if (VisualizerBus.isStale(SystemClock.uptimeMillis())) NoBands else VisualizerBus.levels.value
                    beat.next(heard, seconds)
                } else {
                    (clock.kick - step).coerceAtLeast(0f)
                }
            }
        } finally {
            if (listening) VisualizerBus.release()
        }
    }
    return clock.takeIf { runs }
}

private val NoBands = FloatArray(0)

/** Sets a piece's tilt, and where the music has it this frame. */
internal fun GraphicsLayerScope.placeEffects(effects: BlockEffects, clock: BlockMotionClock?, seed: Int) {
    rotationZ = effects.rotation
    if (clock == null || effects.move == BlockMove.NONE) return
    val amount = effects.moveAmount
    // Each piece keeps its own time, so several never bob in step like a chorus line.
    val offset = (seed and 0xFF) / 255f * 6.28f
    when (effects.move) {
        BlockMove.NONE -> Unit
        BlockMove.PULSE -> {
            val scale = 1f + clock.kick * clock.strength * (0.03f + 0.17f * amount)
            scaleX = scale
            scaleY = scale
        }
        BlockMove.FLOAT -> {
            val reach = (3f + 15f * amount).dp.toPx() * clock.strength
            translationY = sin(clock.phase * 1.2f + offset) * reach
            translationX = sin(clock.phase * 0.7f + offset * 2f) * reach * 0.4f
        }
        BlockMove.SWAY ->
            rotationZ += sin(clock.phase * 1.5f + offset) * (1.5f + 12f * amount) * clock.strength
        BlockMove.SPIN -> rotationZ += (clock.phase * (8f + 62f * amount)) % 360f
    }
}
