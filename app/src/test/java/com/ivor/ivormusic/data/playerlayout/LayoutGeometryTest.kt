package com.ivor.ivormusic.data.playerlayout

import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutGeometryTest {

    private val insets = AreaInsets(0f, 0f, 0f, 0f)

    private fun block(id: String, kind: LayoutBlockKind, x: Float, y: Float, w: Float, h: Float) =
        LayoutBlock(id = id, kind = kind, x = x, y = y, width = w, height = h)

    private val cover = block("cover", LayoutBlockKind.COVER, 0f, 0f, 1f, 0.7f)

    private fun band(vararg blocks: LayoutBlock, minHeight: Float = 100f): Pair<Float, Float> {
        val rect = LayoutGeometry.clearBand(cover, blocks.toList(), 1000f, 1000f, insets, minHeight)
        return rect.top to rect.bottom
    }

    private fun assertBand(top: Float, bottom: Float, actual: Pair<Float, Float>) {
        assertEquals(top, actual.first, 0.5f)
        assertEquals(bottom, actual.second, 0.5f)
    }

    @Test
    fun `lyrics keep between the top bar and a title on the art`() {
        assertBand(
            80f, 500f,
            band(
                cover,
                block("close", LayoutBlockKind.BUTTON, 0f, 0.02f, 0.1f, 0.06f),
                block("title", LayoutBlockKind.TITLE, 0.05f, 0.5f, 0.9f, 0.1f),
                block("seek", LayoutBlockKind.SCRUBBER, 0.05f, 0.75f, 0.9f, 0.05f),
            )
        )
    }

    @Test
    fun `a block under the cover takes nothing from it`() {
        assertBand(0f, 700f, band(block("back", LayoutBlockKind.PANEL, 0f, 0f, 1f, 1f), cover))
    }

    @Test
    fun `a cover with no room left gives the whole of itself`() {
        assertBand(0f, 700f, band(cover, block("glass", LayoutBlockKind.PANEL, 0f, 0f, 1f, 1f)))
    }

    @Test
    fun `resizing a tilted block keeps its far corner where it was`() {
        val before = SnapRect(100f, 100f, 300f, 200f)
        val dragged = SnapRect(100f, 100f, 380f, 260f)
        val after = LayoutGeometry.anchored(before, dragged, 30f)
        val was = LayoutGeometry.turned(before.left, before.top, before.centerX, before.centerY, 30f)
        val now = LayoutGeometry.turned(after.left, after.top, after.centerX, after.centerY, 30f)
        assertEquals(was.first, now.first, 0.01f)
        assertEquals(was.second, now.second, 0.01f)
        assertEquals(dragged.width, after.width, 0.01f)
    }
}
