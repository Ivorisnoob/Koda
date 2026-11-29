package com.ivor.ivormusic.data.playerlayout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinCapabilitiesTest {

    private fun block(kind: LayoutBlockKind, skin: LayoutSkin = LayoutSkin.KODA, configure: LayoutBlock.() -> LayoutBlock = { this }) =
        LayoutBlock(id = "b", kind = kind, x = 0f, y = 0f, width = 0.5f, height = 0.2f, skin = skin).configure()

    @Test
    fun kodaTitleTakesEverySetting() {
        val works = block(LayoutBlockKind.TITLE).workingSettings()
        assertTrue(BlockSetting.TEXT_SIZE in works && BlockSetting.ALIGN in works && BlockSetting.DETAIL in works)
    }

    @Test
    fun aPlayersTitleKeepsItsOwnTypeAndOnlySwipes() {
        assertEquals(setOf(BlockSetting.SWIPE), block(LayoutBlockKind.TITLE, LayoutSkin.HERO).workingSettings())
    }

    @Test
    fun onlyHerosCoverTakesAShape() {
        assertTrue(BlockSetting.SHAPE in block(LayoutBlockKind.COVER, LayoutSkin.HERO).workingSettings())
        assertFalse(BlockSetting.SHAPE in block(LayoutBlockKind.COVER, LayoutSkin.CLASSIC).workingSettings())
    }

    @Test
    fun aSquareKodaCoverDoesNotOfferToSpin() {
        val square = block(LayoutBlockKind.COVER) { copy(shape = BlockShape.SQUARE) }
        val round = block(LayoutBlockKind.COVER) { copy(shape = BlockShape.ROUND) }
        assertFalse(BlockSetting.MOTION in square.workingSettings())
        assertTrue(BlockSetting.MOTION in round.workingSettings())
    }

    @Test
    fun aKindASkinHasNoPieceForReadsWhatKodasDoes() {
        val heroBar = block(LayoutBlockKind.SCRUBBER, LayoutSkin.HERO)
        assertEquals(block(LayoutBlockKind.SCRUBBER).workingSettings(), heroBar.workingSettings())
    }

    @Test
    fun looksThatDrawTheSameAreOneChoice() {
        val classic = block(LayoutBlockKind.BUTTON, LayoutSkin.CLASSIC).lookGroups()
        assertEquals(2, classic.size)
        assertEquals(4, block(LayoutBlockKind.BUTTON).lookGroups().size)
        assertTrue(block(LayoutBlockKind.TRANSPORT, LayoutSkin.BENTO).lookGroups().isEmpty())
    }
}
