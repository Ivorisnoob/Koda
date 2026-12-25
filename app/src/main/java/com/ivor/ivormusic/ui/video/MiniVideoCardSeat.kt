package com.ivor.ivormusic.ui.video

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/*
 * Where the collapsed video card rests, free of composition so the JVM suite
 * can hold it. The card is dragged anywhere and settles against the nearer
 * side at the height it was left at, or, pushed off that side, tucks away
 * behind it with only a tab left showing.
 */

/**
 * A resting place, kept as a side and a share of the height rather than
 * pixels, so it still means the same thing after a rotation or when the
 * navigation bar under the card comes and goes.
 *
 * @param height 0 at the top of the room the card has, 1 at the bottom.
 * @param tucked off the side of the window, playing on, with its tab showing.
 */
internal data class MiniCardSeat(
    val onRight: Boolean,
    val height: Float = 1f,
    val tucked: Boolean = false,
) {
    /** Resting on the bottom chrome, and so following it as it hides. */
    val atBottom: Boolean get() = height >= 1f
}

/** How far a throw carries the card, as seconds of its release velocity. */
private const val THROW_SECONDS = 0.14f

/**
 * What a release is measured against, in pixels.
 *
 * @param magnet how near the top or bottom takes that edge exactly.
 * @param tuck how far past its side the card is pushed before it tucks away.
 * @param untuck how far a tucked card is pulled back in before it comes out.
 * @param fling the speed that does either without the distance.
 */
internal data class MiniCardFeel(
    val magnet: Float,
    val tuck: Float,
    val untuck: Float,
    val fling: Float,
)

/**
 * The room the card's top left corner may rest in, in window pixels, and where
 * that corner is when the card is tucked behind either side.
 */
internal data class MiniCardBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val tuckedLeft: Float = left,
    val tuckedRight: Float = right,
) {
    // A window too small for the card leaves no room at all; it rests at the
    // near end rather than turning a range inside out.
    private val farRight get() = right.coerceAtLeast(left)
    private val farBottom get() = bottom.coerceAtLeast(top)

    fun rest(seat: MiniCardSeat): Offset = Offset(
        x = when {
            seat.tucked -> if (seat.onRight) tuckedRight else tuckedLeft
            seat.onRight -> farRight
            else -> left
        },
        y = top + (farBottom - top) * seat.height.coerceIn(0f, 1f),
    )

    /**
     * Where a card let go at [position] settles. It is carried on by its
     * [velocity] first, so a flick across the screen needs no long drag, and
     * within [magnet] of the top or bottom it takes that edge exactly.
     */
    fun seatFor(position: Offset, velocity: Offset, magnet: Float): MiniCardSeat {
        val x = position.x + velocity.x * THROW_SECONDS
        val y = position.y + velocity.y * THROW_SECONDS
        val height = when {
            y >= farBottom - magnet -> 1f
            y <= top + magnet -> 0f
            else -> (y - top) / (farBottom - top)
        }
        return MiniCardSeat(onRight = x > (left + farRight) / 2f, height = height)
    }

    /** How far past its side a card at [x] has been pushed; 0 inside its room. */
    fun pastSide(x: Float): Float = maxOf(left - x, x - farRight, 0f)

    /** 0 with the card in its room, 1 with it tucked behind the side it is past. */
    fun tuckProgress(x: Float): Float {
        val travel = if (x > farRight) tuckedRight - farRight else left - tuckedLeft
        return if (travel <= 0f) 0f else (pastSide(x) / travel).coerceIn(0f, 1f)
    }

    /**
     * [seatFor], and whether the card tucks away or comes back out. A flick
     * outward tucks only a card that was already resting on that side: thrown
     * from the other one, it lands there first.
     */
    fun release(position: Offset, velocity: Offset, from: MiniCardSeat, feel: MiniCardFeel): MiniCardSeat {
        val seat = seatFor(position, velocity, feel.magnet)
        val outward = if (from.onRight) velocity.x else -velocity.x
        if (from.tucked) {
            val pulled = if (from.onRight) tuckedRight - position.x else position.x - tuckedLeft
            if (pulled < feel.untuck && -outward < feel.fling) return from.copy(height = seat.height)
            // Out on the side it was behind, unless it was carried across: the
            // speed of a short pull alone would throw it to the far side.
            return seat.copy(onRight = position.x > (left + farRight) / 2f)
        }
        val past = pastSide(position.x)
        if (past <= 0f) return seat
        val onRight = position.x > farRight
        val speed = if (onRight) velocity.x else -velocity.x
        val flicked = onRight == from.onRight && speed > feel.fling && abs(velocity.x) > abs(velocity.y)
        val pushed = past > feel.tuck && speed > -feel.fling
        return if (flicked || pushed) seat.copy(onRight = onRight, tucked = true) else seat
    }

    /**
     * Where the card draws for a finger that has it at [raw]: under the finger,
     * and giving less and less past the top. Past the sides and the bottom it
     * goes on following, because that is how it is tucked away and closed.
     */
    fun follow(raw: Offset, resist: Float): Offset =
        if (raw.y < top) raw.copy(y = top - stiffen(top - raw.y, resist)) else raw

    private fun stiffen(past: Float, resist: Float): Float =
        resist * abs(past) / (abs(past) + resist)
}
