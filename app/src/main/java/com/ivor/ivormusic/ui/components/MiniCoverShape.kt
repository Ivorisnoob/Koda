package com.ivor.ivormusic.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The shapes the mini player's cover walks through, each as its distance from
 * the middle at every angle.
 *
 * [scar December 2026] They used to be a `Morph` from each shape to the next.
 * That pairs one shape's lobes with the other's, and four lobes cannot be
 * shared out evenly between six or nine, so half way the cover was a lopsided
 * lump. Here a shape sinks into a circle and the next one grows out of it:
 * every frame is one of the shapes with shallower lobes, so all of them are
 * even.
 *
 * [polygons] sit in the unit square, centred, and every ray from the middle
 * crosses each of them once.
 */
internal class MiniCoverShapes(polygons: List<RoundedPolygon>) {
    private val shapes: List<FloatArray> = polygons.map(::distances)
    val count: Int get() = shapes.size

    /**
     * The distance from the middle at each of [ANGLES] steps, [progress] of the
     * way from shape [index] to the one after it, the last back to the first.
     */
    fun at(index: Int, progress: Float): FloatArray {
        val leaving = progress < 0.5f
        val shape = shapes[if (leaving) index else (index + 1) % shapes.size]
        val depth = abs(1f - 2f * progress.coerceIn(0f, 1f))
        return FloatArray(ANGLES) { CIRCLE + (shape[it] - CIRCLE) * depth }
    }

    /** [at] as a closed curve filling a square of [side], moved in by [inset]. */
    fun path(index: Int, progress: Float, side: Float, inset: Float = 0f): Path {
        val distance = at(index, progress)
        fun x(i: Int) = inset + side * (0.5f + distance[i % ANGLES] * COS[i % ANGLES])
        fun y(i: Int) = inset + side * (0.5f + distance[i % ANGLES] * SIN[i % ANGLES])
        return Path().apply {
            moveTo((x(0) + x(1)) / 2f, (y(0) + y(1)) / 2f)
            for (i in 1..ANGLES) {
                quadraticTo(x(i), y(i), (x(i) + x(i + 1)) / 2f, (y(i) + y(i + 1)) / 2f)
            }
            close()
        }
    }

    /** The same curve as a clip, for the cover itself. */
    fun shape(index: Int, progress: Float): Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            Outline.Generic(path(index, progress, size.minDimension))
    }

    companion object {
        /** Two degrees apart: under a pixel and a half on the cover's edge. */
        const val ANGLES = 180

        /** The circle between two shapes, about as large to the eye as they are. */
        const val CIRCLE = 0.45f

        private const val STEP = (2.0 * PI / ANGLES).toFloat()
        private val COS = FloatArray(ANGLES) { cos(it * STEP) }
        private val SIN = FloatArray(ANGLES) { sin(it * STEP) }

        private fun distances(polygon: RoundedPolygon): FloatArray {
            val result = FloatArray(ANGLES)
            polygon.cubics.forEach { c ->
                var lastX = c.anchor0X - 0.5f
                var lastY = c.anchor0Y - 0.5f
                for (i in 1..SAMPLES) {
                    val t = i / SAMPLES.toFloat()
                    val u = 1f - t
                    val a = u * u * u
                    val b = 3f * u * u * t
                    val d = 3f * u * t * t
                    val e = t * t * t
                    val x = a * c.anchor0X + b * c.control0X + d * c.control1X + e * c.anchor1X - 0.5f
                    val y = a * c.anchor0Y + b * c.control0Y + d * c.control1Y + e * c.anchor1Y - 0.5f
                    fill(result, lastX, lastY, x, y)
                    lastX = x
                    lastY = y
                }
            }
            return result
        }

        /** Every step of the circle that the short line between two points passes over. */
        private fun fill(result: FloatArray, x0: Float, y0: Float, x1: Float, y1: Float) {
            val from = atan2(y0, x0)
            var turn = atan2(y1, x1) - from
            if (turn > PI) turn -= (2 * PI).toFloat() else if (turn < -PI) turn += (2 * PI).toFloat()
            if (turn == 0f) return
            val r0 = hypot(x0, y0)
            val r1 = hypot(x1, y1)
            val low = ceil(minOf(from, from + turn) / STEP).toInt()
            val high = floor(maxOf(from, from + turn) / STEP).toInt()
            for (step in low..high) {
                val along = ((step * STEP - from) / turn).coerceIn(0f, 1f)
                val index = step.mod(ANGLES)
                result[index] = maxOf(result[index], r0 + (r1 - r0) * along)
            }
        }

        private const val SAMPLES = 16
    }
}
