package com.ivor.ivormusic.data.playerlayout

import com.ivor.ivormusic.data.PlayerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLayoutCodecTest {

    @Test
    fun everyPresetSurvivesARoundTrip() {
        LayoutPreset.entries.forEach { preset ->
            val layout = PlayerLayoutPresets.build(preset, preset.id)
            val decoded = PlayerLayoutCodec.decodeOne(PlayerLayoutCodec.encodeOne(layout))
            assertEquals(preset.id, layout, decoded)
        }
    }

    @Test
    fun pickedColoursAndBackgroundsSurviveARoundTrip() {
        val red = 0xFFFF0000.toInt()
        val base = PlayerLayoutPresets.build(LayoutPreset.CLASSIC, "Mine")
        val layout = base.copy(
            background = LayoutBackground.PHOTO,
            paint = BackgroundPaint(listOf(red, 0xFF00FF00.toInt()), 45f, "abc-123.jpg", 0.5f),
            blocks = base.blocks.map { it.copy(ownColor = red, effects = BlockEffects(outline = 2f, ownColor = red)) },
        )
        assertEquals(layout, PlayerLayoutCodec.decodeOne(PlayerLayoutCodec.encodeOne(layout)))
    }

    @Test
    fun aPhotoCanNeverNameAPath() {
        listOf("../secret.jpg", "a/b.jpg", "c:\\x.jpg", ".jpg", "../x.png", "photo.gif").forEach {
            assertNull(it, BackgroundPaint(photo = it).sane().photo)
        }
    }

    @Test
    fun ownPiecesSurviveARoundTrip() {
        fun piece(kind: LayoutBlockKind) = LayoutBlock(kind.id, kind, 0.1f, 0.1f, 0.5f, 0.25f)
        val layout = PlayerLayout(
            id = "a",
            name = "Mine",
            blocks = listOf(
                piece(LayoutBlockKind.TEXT).copy(text = "On repeat\n{title}", font = LayoutFont.HANDWRITTEN),
                piece(LayoutBlockKind.PHOTO).copy(photo = "abc-1.png", shape = BlockShape.STAR, action = LayoutAction.LIKE),
                piece(LayoutBlockKind.SHAPE).copy(shape = BlockShape.GHOST, look = ButtonLook.OUTLINED),
                piece(LayoutBlockKind.STICKER).copy(sticker = LayoutSticker.CAT_SLEEPING),
                piece(LayoutBlockKind.SVG).copy(svg = "a-1.svg", svgOn = "b-2.svg", tinted = true),
            ),
        )
        assertEquals(layout, PlayerLayoutCodec.decodeOne(PlayerLayoutCodec.encodeOne(layout)))
        val sneaky = layout.copy(blocks = listOf(piece(LayoutBlockKind.PHOTO).copy(photo = "../a.png")))
        assertNull(PlayerLayoutCodec.decodeOne(PlayerLayoutCodec.encodeOne(sneaky))?.blocks?.single()?.photo)
        listOf("../a.svg", "a/b.svg", ".svg", "a.jpg").forEach {
            assertEquals(it, false, LayoutDrawings.isName(it))
        }
    }

    /** What this misses is deleted from the phone. */
    @Test
    fun everyPictureOnALayoutCountsAsUsed() {
        val photo = LayoutBlock("p", LayoutBlockKind.PHOTO, 0f, 0f, 0.5f, 0.5f, photo = "on.jpg")
        val layouts = listOf(
            PlayerLayout("a", "A", blocks = listOf(photo, photo.copy(photo = null, svg = "off.svg", svgOn = "on.svg"))),
            PlayerLayout("b", "B", paint = BackgroundPaint(photo = "behind.jpg")),
        )
        assertEquals(setOf("on.jpg", "behind.jpg", "off.svg", "on.svg"), LayoutPhotos.usedBy(layouts))
    }

    @Test
    fun aPlainIconIsToldFromAColourfulDrawing() {
        val clear = 0
        val black = 0xFF000000.toInt()
        val softEdge = 0x60000000
        assertTrue(LayoutDrawings.isOneColor(intArrayOf(clear, black, softEdge, 0xFF0A0A0A.toInt())))
        assertEquals(false, LayoutDrawings.isOneColor(intArrayOf(clear, black, 0xFFFF0000.toInt())))
    }

    @Test
    fun onlyEntitiesMadeOfEntitiesAreRefused() {
        assertTrue(LayoutDrawings.hasNestedEntities("<!ENTITY a \"x\"><!ENTITY b \"&a;&a;\">"))
        assertEquals(
            false,
            LayoutDrawings.hasNestedEntities("<!ENTITY ns_svg \"http://www.w3.org/2000/svg\"><svg xmlns=\"&ns_svg;\"/>")
        )
    }

    @Test
    fun textNamesTheSongOnce() {
        val filled = LayoutText.fill("{Title} by {artist} {nope}") { if (it == SongWord.TITLE) "{artist}" else "Ann" }
        assertEquals("{artist} by Ann {nope}", filled)
    }

    @Test
    fun severalLayoutsKeepTheirOrder() {
        val layouts = listOf(
            PlayerLayoutPresets.build(LayoutPreset.HERO, "One"),
            PlayerLayoutPresets.build(LayoutPreset.LYRICS, "Two"),
        )
        assertEquals(layouts, PlayerLayoutCodec.decodeAll(PlayerLayoutCodec.encodeAll(layouts)))
    }

    @Test
    fun everyPresetFitsInsideTheSafeArea() {
        LayoutPreset.entries.forEach { preset ->
            PlayerLayoutPresets.build(preset, preset.id).blocks.forEach { block ->
                assertTrue("${preset.id} ${block.kind}", block.x >= 0f && block.right <= 1.0001f)
                assertTrue("${preset.id} ${block.kind}", block.y >= 0f && block.bottom <= 1.0001f)
            }
        }
    }

    @Test
    fun everyPresetCanPlayAndPause() {
        LayoutPreset.entries.forEach { preset ->
            assertTrue(preset.id, PlayerLayoutPresets.build(preset, preset.id).canPlayPause)
        }
    }

    @Test
    fun everyBuiltInStyleHasAPresetOfItsOwnToStartFrom() {
        val builtIn = PlayerStyle.entries.filter { it != PlayerStyle.CUSTOM }
        val presets = builtIn.map { PlayerLayoutPresets.forStyle(it) }
        assertEquals(builtIn, presets.map { it.style })
        assertEquals(builtIn.size, presets.distinct().size)
    }

    @Test
    fun anUnknownBlockKindIsDroppedAndTheRestKept() {
        val json = """
            [{"v":1,"id":"a","name":"Mine","bg":"solid","blocks":[
              {"id":"1","kind":"hologram","x":0.1,"y":0.1,"w":0.2,"h":0.2},
              {"id":"2","kind":"cover","x":0.1,"y":0.1,"w":0.5,"h":0.3}
            ]}]
        """.trimIndent()
        val layout = PlayerLayoutCodec.decodeAll(json).single()
        assertEquals(LayoutBackground.SOLID, layout.background)
        assertEquals(listOf(LayoutBlockKind.COVER), layout.blocks.map { it.kind })
    }

    @Test
    fun missingFieldsTakeTheirDefaultsAndUnknownIdsFallBack() {
        val json = """
            {"id":"a","name":"Mine","bg":"plasma","blocks":[
              {"id":"1","kind":"button","x":0.1,"y":0.1,"w":0.2,"h":0.2,"look":"neon"}
            ]}
        """.trimIndent()
        val layout = PlayerLayoutCodec.decodeOne(json)!!
        val button = layout.blocks.single()
        assertEquals(LayoutBackground.AMBIENT, layout.background)
        assertEquals(LayoutAction.PLAY_PAUSE, button.action)
        assertEquals(ButtonLook.TONAL, button.look)
        assertEquals(BlockShape.ROUND, button.shape)
        assertTrue(button.swipeToSkip)
    }

    @Test
    fun aBlockOutsideTheScreenIsPulledBackIn() {
        val json = """
            {"id":"a","name":"Mine","blocks":[
              {"id":"1","kind":"title","x":0.9,"y":-0.5,"w":0.5,"h":2.0}
            ]}
        """.trimIndent()
        val block = PlayerLayoutCodec.decodeOne(json)!!.blocks.single()
        assertEquals(0.5f, block.x, 0.0001f)
        assertEquals(0f, block.y, 0.0001f)
        assertEquals(1f, block.height, 0.0001f)
    }

    @Test
    fun aBlocksSkinIsKeptAndAnUnknownOneFallsBackToKoda() {
        val block = LayoutBlock(
            id = "1", kind = LayoutBlockKind.BUTTON, x = 0.1f, y = 0.1f, width = 0.2f, height = 0.1f,
            skin = LayoutSkin.HERO
        )
        val layout = PlayerLayout(id = "a", name = "Mine", blocks = listOf(block))
        assertEquals(layout, PlayerLayoutCodec.decodeOne(PlayerLayoutCodec.encodeOne(layout)))
        val unknown = """{"id":"a","name":"M","blocks":[{"id":"1","kind":"cover","x":0,"y":0,"w":0.5,"h":0.5,"skin":"vaporwave"}]}"""
        assertEquals(LayoutSkin.KODA, PlayerLayoutCodec.decodeOne(unknown)!!.blocks.single().skin)
    }

    @Test
    fun aPieceMeasuredUnderTheStatusBarIsStoredTouchingTheTopEdge() {
        val insets = AreaInsets(left = 0f, top = 100f, right = 0f, bottom = 50f)
        val cover = LayoutBlock(id = "c", kind = LayoutBlockKind.COVER, x = 0f, y = 0f, width = 0f, height = 0f)
        // drawn from the very top of a 1000 x 2150 screen down to 1100
        val stored = LayoutGeometry.fromScreenRect(cover, SnapRect(0f, 0f, 1000f, 1100f), 1000f, 2150f, insets)
        assertEquals(0f, stored.y, 0.0001f)
        assertEquals(1000f / 2000f, stored.bottom, 0.0001f)
        // and it is drawn back out to the top of the screen
        val drawn = LayoutGeometry.bounds(stored, 1000f, 2150f, insets)
        assertEquals(0f, drawn.top, 0.01f)
        assertEquals(1100f, drawn.bottom, 0.01f)
    }

    @Test
    fun unreadableTextIsNothingRatherThanACrash() {
        assertTrue(PlayerLayoutCodec.decodeAll("not json").isEmpty())
        assertTrue(PlayerLayoutCodec.decodeAll(null).isEmpty())
        assertNull(PlayerLayoutCodec.decodeOne("{\"name\":\"no id\"}"))
    }

    @Test
    fun effectsSurviveARoundTripAndBadOnesArePulledIntoRange() {
        val effects = BlockEffects(rotation = -30f, opacity = 0.5f, outline = 4f, shadow = 0.25f, glow = 0.75f, color = LayoutColor.TERTIARY, move = BlockMove.SWAY, moveAmount = 0.25f)
        val layout = PlayerLayoutPresets.build(LayoutPreset.CLASSIC, "Tilted").let { made ->
            made.copy(blocks = made.blocks.map { it.copy(effects = effects) })
        }
        assertEquals(layout, PlayerLayoutCodec.decodeOne(PlayerLayoutCodec.encodeOne(layout)))

        val wild = """
            {"id":"a","name":"Mine","blocks":[
              {"id":"1","kind":"title","x":0.1,"y":0.1,"w":0.5,"h":0.1,
               "fx":{"rot":450,"opacity":0,"outline":999,"shadow":-4,"color":"plaid"}}
            ]}
        """.trimIndent()
        assertEquals(
            BlockEffects(rotation = 90f, opacity = BlockEffects.MIN_OPACITY, outline = BlockEffects.MAX_OUTLINE),
            PlayerLayoutCodec.decodeOne(wild)!!.blocks.single().effects
        )
    }
}
