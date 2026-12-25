package com.ivor.ivormusic.ui.components

import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every frame between two shapes has to be as even as the shapes are. */
class MiniCoverShapesTest {
    private fun lobes(count: Int) = RoundedPolygon.star(
        count, radius = 0.48f, innerRadius = 0.36f, rounding = CornerRounding(0.1f), centerX = 0.5f, centerY = 0.5f
    )

    @Test
    fun everyFrameKeepsItsLobesEven() {
        val counts = listOf(9, 4, 6)
        val shapes = MiniCoverShapes(counts.map(::lobes))
        for (index in counts.indices) for (step in 0..20) {
            val progress = step / 20f
            val lobes = counts[if (progress < 0.5f) index else (index + 1) % counts.size]
            val distance = shapes.at(index, progress)
            val turn = MiniCoverShapes.ANGLES / lobes
            for (i in distance.indices) {
                assertTrue(distance[i] in 0.3f..0.49f)
                assertEquals("shape $index at $progress", distance[i], distance[(i + turn) % distance.size], 0.004f)
            }
        }
    }
}
