package com.ivor.ivormusic.ui.standby

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyPaintedFacesTest {

    @Test
    fun `the month grid starts on the locale's first day and covers six weeks`() {
        val grid = monthGrid(LocalDate.of(2026, 12, 17), DayOfWeek.SUNDAY)
        assertEquals(42, grid.size)
        assertEquals(LocalDate.of(2026, 11, 29), grid.first())
        assertEquals(LocalDate.of(2027, 1, 9), grid.last())
        assertEquals(LocalDate.of(2026, 11, 30), monthGrid(LocalDate.of(2026, 12, 17), DayOfWeek.MONDAY).first())
    }

    @Test
    fun `the moon matches known phases`() {
        fun phase(at: String) = moonPhase(Instant.parse(at).toEpochMilli())
        // Full on 3 January 2026, 10:03 UTC; new on 12 August 2026, 17:37 UTC (a solar eclipse).
        assertEquals(0.5f, phase("2026-01-03T10:03:00Z"), 0.03f)
        val new = phase("2026-08-12T17:37:00Z")
        assertTrue(min(new, 1f - new) < 0.03f)
    }

    @Test
    fun `a dial's marks reach the edges of a wide screen`() {
        assertEquals(0f, dialEdge(0f, 400f, 180f).x, 0.01f)
        assertEquals(-180f, dialEdge(0f, 400f, 180f).y, 0.01f)
        assertEquals(400f, dialEdge(15f, 400f, 180f).x, 0.01f)
        (0 until 60).forEach {
            val e = dialEdge(it.toFloat(), 400f, 180f)
            assertTrue(abs(abs(e.x) - 400f) < 0.1f || abs(abs(e.y) - 180f) < 0.1f)
        }
    }

    @Test
    fun `dots land on both ends and a closed figure repeats none`() {
        val line = dotsAlong(listOf(Offset(0f, 0f), Offset(10f, 0f)), closed = false, gap = 5f)
        assertEquals(listOf(Offset(0f, 0f), Offset(5f, 0f), Offset(10f, 0f)), line)
        val square = listOf(Offset(0f, 0f), Offset(4f, 0f), Offset(4f, 4f), Offset(0f, 4f))
        assertEquals(4, dotsAlong(square, closed = true, gap = 4f).distinct().size)
        assertEquals(4, dotsAlong(square, closed = true, gap = 4f).size)
    }

    @Test
    fun `world clocks leave out the listener's own time`() {
        val now = Instant.parse("2026-12-23T12:00:00Z")
        assertEquals(4, worldZones(ZoneId.of("Asia/Kolkata"), now).size)
        assertFalse(ZoneId.of("Asia/Tokyo") in worldZones(ZoneId.of("Asia/Tokyo"), now))
    }

    @Test
    fun `every colour and finish stays readable`() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance()
            val y = b.luminance()
            return (max(x, y) + 0.05f) / (min(x, y) + 0.05f)
        }
        val album = Color(red = 120, green = 80, blue = 200)
        for (colour in StandbyColour.entries) for (finish in StandbyFinish.entries) {
            val paint = standbyPaint(colour, finish, album)
            assertTrue("$colour $finish ink ${contrast(paint.ink, paint.page)}", contrast(paint.ink, paint.page) >= 4.5f)
            assertTrue("$colour $finish headline", contrast(paint.headline, paint.page) >= 3f)
            assertTrue("$colour $finish onInk", contrast(paint.onInk, paint.ink) >= 4.5f)
        }
    }

    @Test
    fun `a swipe up is next, down is previous, and a change of mind is neither`() {
        assertEquals(1, skipFor(pull = -120f, velocity = 0f, threshold = 84f))
        assertEquals(-1, skipFor(pull = 120f, velocity = 0f, threshold = 84f))
        assertEquals(0, skipFor(pull = -40f, velocity = 0f, threshold = 84f))
        assertEquals(1, skipFor(pull = -40f, velocity = -900f, threshold = 84f))
        assertEquals(0, skipFor(pull = -120f, velocity = 900f, threshold = 84f))
    }

    @Test
    fun `stored ids are unique and presets are complete`() {
        assertEquals(StandbyFace.entries.size, StandbyFace.entries.map { it.id }.distinct().size)
        assertEquals(StandbyWidget.entries.size, StandbyWidget.entries.map { it.id }.distinct().size)
        STANDBY_PRESETS.flatMap { it.presets }.forEach {
            assertTrue(it.look.colour != null)
            assertEquals(it.face == StandbyFace.WIDGETS, it.tiles != null)
        }
    }
}
