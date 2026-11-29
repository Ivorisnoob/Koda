package com.ivor.ivormusic.data.playerlayout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutPartsTest {

    private var next = 0
    private fun id() = "n${next++}"

    private fun block(
        id: String,
        kind: LayoutBlockKind,
        x: Float, y: Float, w: Float, h: Float,
        action: LayoutAction? = null,
        skin: LayoutSkin = LayoutSkin.KODA,
    ) = LayoutBlock(
        id = id, kind = kind, x = x, y = y, width = w, height = h,
        action = action ?: LayoutBlock.defaultAction(kind), skin = skin,
    )

    // A Classic-like screen, top down.
    private val classic = PlayerLayout(
        id = "c", name = "Classic", blocks = listOf(
            block("collapse", LayoutBlockKind.BUTTON, 0.02f, 0.0f, 0.12f, 0.06f, LayoutAction.COLLAPSE),
            block("options", LayoutBlockKind.BUTTON, 0.86f, 0.0f, 0.12f, 0.06f, LayoutAction.OPTIONS),
            block("cover", LayoutBlockKind.COVER, 0.08f, 0.10f, 0.84f, 0.42f),
            block("title", LayoutBlockKind.TITLE, 0.08f, 0.55f, 0.70f, 0.10f),
            block("like", LayoutBlockKind.BUTTON, 0.80f, 0.56f, 0.12f, 0.06f, LayoutAction.LIKE),
            block("seek", LayoutBlockKind.SCRUBBER, 0.06f, 0.68f, 0.88f, 0.07f),
            block("transport", LayoutBlockKind.TRANSPORT, 0.06f, 0.78f, 0.88f, 0.12f),
            block("queue", LayoutBlockKind.BUTTON, 0.44f, 0.93f, 0.12f, 0.06f, LayoutAction.QUEUE),
        )
    )

    @Test
    fun blocksAreSortedIntoTheirParts() {
        val parts = LayoutParts.partsOf(classic.blocks).mapValues { (_, b) -> b.map { it.id }.toSet() }
        assertEquals(setOf("collapse", "options"), parts[LayoutPart.TOP_BAR])
        assertEquals(setOf("cover"), parts[LayoutPart.ART])
        // Like sits in the title's row, so it goes with the title.
        assertEquals(setOf("title", "like"), parts[LayoutPart.INFO])
        assertEquals(setOf("seek"), parts[LayoutPart.SEEK])
        assertEquals(setOf("transport"), parts[LayoutPart.CONTROLS])
        // Queue is in nobody's row.
        assertEquals(setOf("queue"), parts[LayoutPart.EXTRAS])
    }

    @Test
    fun panelsAndLyricsBelongToNoPart() {
        val blocks = listOf(
            block("panel", LayoutBlockKind.PANEL, 0f, 0f, 1f, 0.5f),
            block("lyrics", LayoutBlockKind.LYRICS, 0f, 0.5f, 1f, 0.4f),
        )
        assertTrue(LayoutParts.partsOf(blocks).isEmpty())
    }

    @Test
    fun aSwappedPartStaysInsideItsOwnRoom() {
        // A tall control cluster (a big play disc and pills) from another player.
        val hero = listOf(
            block("disc", LayoutBlockKind.BUTTON, 0.05f, 0.60f, 0.45f, 0.23f, LayoutAction.PLAY_PAUSE, LayoutSkin.HERO),
            block("prev", LayoutBlockKind.BUTTON, 0.55f, 0.60f, 0.18f, 0.14f, LayoutAction.PREVIOUS, LayoutSkin.HERO),
            block("next", LayoutBlockKind.BUTTON, 0.77f, 0.60f, 0.18f, 0.14f, LayoutAction.NEXT, LayoutSkin.HERO),
        )
        val swapped = LayoutParts.withPartFrom(classic, LayoutPart.CONTROLS, hero, aspect = 0.5f, newId = ::id)!!
        val controls = LayoutParts.partsOf(swapped.blocks)[LayoutPart.CONTROLS]!!
        assertTrue(controls.all { it.skin == LayoutSkin.HERO })
        val bounds = LayoutParts.boundsOf(controls)
        val seek = swapped.blocks.first { it.id == "seek" }
        val queue = swapped.blocks.first { it.id == "queue" }
        // Grown into the free room, but clear of the seek bar above and the
        // queue button below.
        assertTrue("top ${bounds.top} under seek ${seek.bottom}", bounds.top >= seek.bottom - 1e-4f)
        assertTrue("bottom ${bounds.bottom} over queue ${queue.y}", bounds.bottom <= queue.y + 1e-4f)
        // Its own shape: the disc keeps its proportions.
        val disc = controls.first { it.action == LayoutAction.PLAY_PAUSE }
        assertEquals(0.45f / 0.23f, disc.width / disc.height, 0.01f)
    }

    @Test
    fun theOtherPartsAreLeftWhereTheyWereInTheSameStackOrder() {
        val cover = listOf(block("c2", LayoutBlockKind.COVER, 0.2f, 0.1f, 0.6f, 0.3f, skin = LayoutSkin.MORPH))
        val swapped = LayoutParts.withPartFrom(classic, LayoutPart.ART, cover, aspect = 0.5f, newId = ::id)!!
        val ids = swapped.blocks.map { it.id }
        assertEquals(classic.blocks.size, ids.size)
        assertEquals(2, ids.indexOfFirst { it.startsWith("n") })
        classic.blocks.filter { it.id != "cover" }.forEach { original ->
            assertEquals(original, swapped.blocks.first { it.id == original.id })
        }
    }

    @Test
    fun aPartOneSideDoesNotHaveIsNotSwapped() {
        val noSeek = listOf(block("t", LayoutBlockKind.TITLE, 0f, 0f, 1f, 0.1f))
        assertNull(LayoutParts.withPartFrom(classic, LayoutPart.SEEK, noSeek, aspect = 0.5f))
    }

    @Test
    fun aSmallerPartKeepsItsOwnSize() {
        val narrowSeek = listOf(block("s", LayoutBlockKind.SCRUBBER, 0.2f, 0.5f, 0.6f, 0.05f, skin = LayoutSkin.DIAL))
        val swapped = LayoutParts.withPartFrom(classic, LayoutPart.SEEK, narrowSeek, aspect = 0.5f, newId = ::id)!!
        val seek = LayoutParts.partsOf(swapped.blocks)[LayoutPart.SEEK]!!.single()
        assertEquals(0.6f, seek.width, 1e-4f)
        // Centred where the old one was.
        assertEquals(0.5f, seek.x + seek.width / 2f, 1e-4f)
    }
}
