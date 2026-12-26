package com.ivor.ivormusic.ui.home

import androidx.compose.ui.unit.Density
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The dock and the song's pill are drawn apart, so they have to agree at every step. */
class HomeDockStateTest {
    private val plain = Density(1f)

    /** Above the system inset: the dock's top edge, and the pill's. */
    private fun HomeDockState.edges(): Pair<Float, Float> = with(plain) {
        val dockTop = bottomPx() + topPx()
        val pillCentre = DOCK_SONG_SPACING.toPx() + 34f - songOffsetPx(plain)
        dockTop to pillCentre + 34f * dropScale()
    }

    @Test
    fun theDockAlwaysRoundsTheSong() = runBlocking {
        val state = HomeDockState()
        for (step in 0..100) {
            state.song.snapTo(step / 100f)
            val (dock, pill) = state.edges()
            assertTrue("step $step: dock $dock, pill $pill", dock >= pill - 0.01f)
        }
        for (step in 0..100) {
            state.fold.snapTo(step / 100f)
            val (dock, pill) = state.edges()
            assertEquals("fold $step", pill, dock, 0.01f)
        }
    }

    @Test
    fun theIslandKeepsRoomForItsCoverAndButton() = runBlocking {
        val state = HomeDockState()
        state.song.snapTo(1f)
        state.openWidthPx = 328f
        fun pill() = 328f - state.songStartCutPx(plain) - state.songEndCutPx(plain)
        // The spring carries past the end, and the row must not follow it.
        for (fold in listOf(1f, 1.08f)) {
            state.fold.snapTo(fold)
            assertEquals(120f, pill(), 0.01f)
        }
        state.peek.snapTo(1f)
        assertEquals(266f, pill(), 0.01f)
        state.peek.snapTo(0f)
        state.foldedHasButton = false
        assertEquals(68f, pill(), 0.01f)
    }

    /** A song can arrive in or leave a dock that is folded or folding. */
    @Test
    fun theSongsDeckIsNeverNarrowerThanItsDrop() = runBlocking {
        val state = HomeDockState()
        state.openWidthPx = 328f
        for (song in 0..20) for (fold in 0..20) {
            state.song.snapTo(song / 20f)
            state.fold.snapTo(fold / 20f)
            val half = with(state) { with(plain) { songHalfPx(328f) } }
            assertTrue("song $song, fold $fold: $half", half >= 34f * state.dropScale() - 0.01f)
        }
    }

    @Test
    fun restingSizes() = runBlocking {
        val state = HomeDockState()
        with(state) {
            with(plain) {
                assertEquals(64f, topPx(), 0.01f)
                assertEquals(20f, bottomPx(), 0.01f)
                song.snapTo(1f)
                assertEquals(DOCK_TOP.toPx(), topPx() + bottomPx(), 0.01f)
                assertEquals(0f, songOffsetPx(plain), 0.01f)
                assertEquals(180f, songHalfPx(360f), 0.01f)
                fold.snapTo(1f)
                assertEquals(68f, topPx(), 0.01f)
            }
        }
    }
}
