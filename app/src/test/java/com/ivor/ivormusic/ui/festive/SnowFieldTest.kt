package com.ivor.ivormusic.ui.festive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class SnowFieldTest {

    private val dp = 3f
    private val frame = 1f / 60f

    private fun field(): SnowField {
        val field = SnowField(Random(7))
        field.resize(400f * dp, 800f * dp, dp)
        return field
    }

    /** A flat surface [widthDp] wide whose top is at [topDp]. */
    private fun flat(
        field: SnowField,
        leftDp: Float = 40f,
        topDp: Float = 500f,
        widthDp: Float = 300f,
        layer: SnowLayer = SnowLayer.CONTENT,
        occludes: Boolean = false,
        catches: Boolean = true,
    ): SnowLedge {
        val ledge = SnowLedge(layer, occludes, catches)
        place(ledge, field, leftDp, topDp, widthDp)
        field.ledges += ledge
        return ledge
    }

    private fun place(ledge: SnowLedge, field: SnowField, leftDp: Float, topDp: Float, widthDp: Float, heightDp: Float = 60f) {
        val col = SnowField.COLUMN_DP * dp
        val n = (widthDp * dp / col).toInt()
        val left = leftDp * dp
        val top = topDp * dp
        ledge.place(
            left, top, n * col, heightDp * dp,
            left, top, left + n * col, top + heightDp * dp,
            FloatArray(n), col,
            lost = { x, y, area -> field.release(ledge, x, y, area) },
        )
    }

    private fun run(field: SnowField, seconds: Float, each: () -> Unit = {}) {
        var t = 0f
        while (t < seconds) {
            each()
            field.step(frame)
            t += frame
        }
    }

    @Test
    fun `the season runs from the first of December to Twelfth Night`() {
        assertFalse(FestiveSeason.isOn(LocalDate.of(2026, 11, 30)))
        assertTrue(FestiveSeason.isOn(LocalDate.of(2026, 12, 1)))
        assertTrue(FestiveSeason.isOn(LocalDate.of(2026, 12, 25)))
        assertTrue(FestiveSeason.isOn(LocalDate.of(2027, 1, 6)))
        assertFalse(FestiveSeason.isOn(LocalDate.of(2027, 1, 7)))
        assertFalse(FestiveSeason.isOn(LocalDate.of(2027, 7, 1)))
    }

    @Test
    fun `snow settles on a surface and never piles past the cap`() {
        val field = field()
        val ledge = flat(field)
        run(field, 40f)
        assertTrue("some snow should have landed", ledge.snowArea() > 0f)
        val cap = SnowField.MAX_DRIFT_DP * dp
        for (h in ledge.drift) assertTrue(h <= cap + 0.001f)
    }

    @Test
    fun `the sky never holds more than the field can`() {
        val field = field()
        flat(field)
        run(field, 20f) {
            assertTrue(field.particleCount() <= SnowField.MAX_PARTICLES)
        }
        assertTrue(field.particleCount() > 0)
    }

    @Test
    fun `when the snow stops the drifts melt and the field rests`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        assertTrue(ledge.hasSnow())
        field.snowing = false
        run(field, 240f)
        assertFalse(ledge.hasSnow())
        assertTrue(field.isIdle)
    }

    @Test
    fun `snow rides a surface that glides`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        field.snowing = false
        // Let anything still falling land or leave, so only the drift counts.
        run(field, 6f)
        val before = ledge.snowArea()
        var top = 500f
        run(field, 1f) {
            top -= 30f * frame
            place(ledge, field, 40f, top, 300f)
        }
        val after = ledge.snowArea()
        // Melting takes a little, the glide nothing.
        assertTrue("kept ${after / before}", after > before * 0.9f)
    }

    @Test
    fun `a jolt shakes the snow off as falling clumps`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        field.snowing = false
        run(field, 6f)
        val before = ledge.snowArea()
        val fallingBefore = field.particleCount()
        // A fling: still, then 2000 dp/s up the screen at once.
        var top = 500f
        run(field, 0.1f) {
            top -= 2000f * frame
            place(ledge, field, 40f, top, 300f)
        }
        assertTrue("most should come off", ledge.snowArea() < before * 0.5f)
        assertTrue(field.particleCount() > fallingBefore)
    }

    @Test
    fun `a jump no eye could follow drops the snow without throwing it`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        field.snowing = false
        run(field, 6f)
        val before = ledge.snowArea()
        val clumpsBefore = clumps(field)
        place(ledge, field, 40f, 100f, 300f)
        field.step(frame)
        // A flake or two may land in its new place; what lay on it is gone, not flung.
        assertTrue("kept ${ledge.snowArea() / before}", ledge.snowArea() < before * 0.1f)
        assertTrue("clumps ${clumps(field)} from $clumpsBefore", clumps(field) <= clumpsBefore)
    }

    @Test
    fun `a gentle lean slumps the drift downhill`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        field.snowing = false
        run(field, 6f)
        field.lean(0.5f, 0.87f)
        run(field, 4f)
        val n = ledge.columns
        var left = 0f
        var right = 0f
        for (i in 0 until n / 2) left += ledge.drift[i]
        for (i in n / 2 until n) right += ledge.drift[i]
        assertTrue("left $left right $right", right > left)
    }

    @Test
    fun `a steep tilt sends the snow off the low edge`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        field.snowing = false
        run(field, 6f)
        val before = ledge.snowArea()
        field.lean(1.2f, 0.6f)
        var offRight = 0
        run(field, 5f) {
            for (p in 0 until SnowField.MAX_PARTICLES) {
                if (field.kind[p] == SnowField.CLUMP && field.x[p] > ledge.right) offRight++
            }
        }
        assertTrue("kept ${ledge.snowArea() / before}", ledge.snowArea() < before * 0.2f)
        assertTrue("none went over", offRight > 0)
    }

    private fun clumps(field: SnowField): Int {
        var n = 0
        for (p in 0 until SnowField.MAX_PARTICLES) if (field.kind[p] == SnowField.CLUMP) n++
        return n
    }

    @Test
    fun `a surface that shrinks lets go of the snow beyond its new edge`() {
        val field = field()
        val ledge = flat(field)
        run(field, 30f)
        field.snowing = false
        run(field, 6f)
        val falling = field.particleCount()
        place(ledge, field, 40f, 500f, 100f)
        assertTrue(field.particleCount() > falling)
        assertEquals(ledge.columns, ledge.drift.size)
    }

    @Test
    fun `the page catches no snow under a bar that covers it`() {
        val field = field()
        val page = flat(field, topDp = 500f)
        // A bar across the whole page's width, lying over it.
        flat(field, leftDp = 0f, topDp = 480f, widthDp = 400f, layer = SnowLayer.CHROME, occludes = true, catches = false)
            .also { place(it, field, 0f, 480f, 400f, heightDp = 100f) }
        run(field, 30f)
        assertFalse(page.hasSnow())
    }

    @Test
    fun `columns with no top hold no snow`() {
        val field = field()
        val col = SnowField.COLUMN_DP * dp
        val ledge = SnowLedge(SnowLayer.CONTENT, occludes = false)
        val n = 100
        val base = FloatArray(n) { if (it < 50) Float.NaN else 0f }
        ledge.place(
            40f * dp, 500f * dp, n * col, 60f * dp,
            40f * dp, 500f * dp, 40f * dp + n * col, 560f * dp,
            base, col,
        )
        field.ledges += ledge
        run(field, 30f)
        for (i in 0 until 50) assertEquals(0f, ledge.drift[i], 0f)
        assertTrue(ledge.hasSnow())
    }
}
