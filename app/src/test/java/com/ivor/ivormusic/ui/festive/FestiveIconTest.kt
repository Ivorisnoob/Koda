package com.ivor.ivormusic.ui.festive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class FestiveIconTest {

    private fun step(
        date: LocalDate = LocalDate.of(2026, 12, 20),
        settledSeason: Int = 0,
        freshInstall: Boolean = false,
        snowOn: Boolean = true,
        look: LauncherLook = LauncherLook.CLASSIC,
        dressedByKoda: Boolean = false,
        audioPlaying: Boolean = false,
    ) = festiveIconStep(date, settledSeason, freshInstall, snowOn, look, dressedByKoda, audioPlaying)

    @Test
    fun `an update in season over the Classic icon dresses it`() {
        assertEquals(FestiveIconStep.DRESS, step())
    }

    @Test
    fun `a settled season is never asked again, so switching back sticks`() {
        assertEquals(FestiveIconStep.NOTHING, step(settledSeason = 2026))
        // The sixth of January is still December's season.
        assertEquals(FestiveIconStep.NOTHING, step(date = LocalDate.of(2027, 1, 6), settledSeason = 2026))
    }

    @Test
    fun `next December asks again`() {
        assertEquals(FestiveIconStep.DRESS, step(date = LocalDate.of(2027, 12, 3), settledSeason = 2026))
    }

    @Test
    fun `a chosen icon, snow off or a fresh install settle without dressing`() {
        assertEquals(FestiveIconStep.SETTLE, step(look = LauncherLook.OTHER))
        assertEquals(FestiveIconStep.SETTLE, step(look = LauncherLook.CHRISTMAS))
        assertEquals(FestiveIconStep.SETTLE, step(snowOn = false))
        assertEquals(FestiveIconStep.SETTLE, step(freshInstall = true))
    }

    @Test
    fun `playing audio waits rather than settles`() {
        assertEquals(FestiveIconStep.WAIT, step(audioPlaying = true))
    }

    @Test
    fun `after the season only an icon Koda put on comes off`() {
        val after = LocalDate.of(2027, 1, 7)
        assertEquals(
            FestiveIconStep.UNDRESS,
            step(date = after, settledSeason = 2026, look = LauncherLook.CHRISTMAS, dressedByKoda = true)
        )
        assertEquals(
            FestiveIconStep.NOTHING,
            step(date = after, settledSeason = 2026, look = LauncherLook.CHRISTMAS, dressedByKoda = false)
        )
        assertEquals(
            FestiveIconStep.NOTHING,
            step(date = after, settledSeason = 2026, look = LauncherLook.CLASSIC, dressedByKoda = true)
        )
        assertEquals(
            FestiveIconStep.WAIT,
            step(date = after, look = LauncherLook.CHRISTMAS, dressedByKoda = true, audioPlaying = true)
        )
    }

    @Test
    fun `season years`() {
        assertEquals(2026, festiveSeasonOf(LocalDate.of(2026, 12, 1)))
        assertEquals(2026, festiveSeasonOf(LocalDate.of(2027, 1, 6)))
        assertNull(festiveSeasonOf(LocalDate.of(2027, 1, 7)))
        assertNull(festiveSeasonOf(LocalDate.of(2026, 11, 30)))
    }
}
