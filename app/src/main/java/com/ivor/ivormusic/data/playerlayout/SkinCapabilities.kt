package com.ivor.ivormusic.data.playerlayout

/** A choice the block settings panel can offer. */
enum class BlockSetting { ACTION, LOOK, COLOR, /** The words' or the bars' colour: the theme's, or the user's own. */ INK, SHAPE, TEXT_SIZE, ALIGN, DETAIL, MOTION, FADE, SWIPE }

/** The actions whose buttons are toggles: on and off rather than a press. */
private val TOGGLE_ACTIONS = setOf(
    LayoutAction.LIKE, LayoutAction.SHUFFLE, LayoutAction.REPEAT,
    LayoutAction.LYRICS, LayoutAction.SLEEP_TIMER,
)

/** Whether this job is something that goes on and off, so a drawing of it can have two pictures. */
val LayoutAction.hasTwoStates: Boolean
    get() = this == LayoutAction.PLAY_PAUSE || this == LayoutAction.DOWNLOAD || this in TOGGLE_ACTIONS

/**
 * The settings that change this block as it is drawn now.
 *
 * Koda's own blocks read every setting the panel offers. A block in a
 * player's skin is drawn by that player's own pieces, which keep that
 * player's sizes, colours and shapes, so offering those settings there gave
 * taps that did nothing. This mirrors each player's `*SkinBlock`: a skin that
 * starts reading a setting adds it here, and a kind a skin has no piece for
 * falls back to Koda's block and reads what Koda's does.
 */
fun LayoutBlock.workingSettings(): Set<BlockSetting> {
    val own = skinSettings()
    return own ?: kodaSettings()
}

/** What Koda's own block of this kind reads. */
private fun LayoutBlock.kodaSettings(): Set<BlockSetting> = when (kind) {
    LayoutBlockKind.COVER -> buildSet {
        add(BlockSetting.ACTION)
        add(BlockSetting.SHAPE)
        add(BlockSetting.FADE)
        add(BlockSetting.SWIPE)
        // Only a round or shaped cover turns; a square one would not show it.
        if (shape == BlockShape.ROUND || shape.isPolygon) add(BlockSetting.MOTION)
    }
    LayoutBlockKind.TITLE -> setOf(BlockSetting.INK, BlockSetting.TEXT_SIZE, BlockSetting.ALIGN, BlockSetting.DETAIL, BlockSetting.SWIPE)
    LayoutBlockKind.SCRUBBER -> setOf(BlockSetting.COLOR, BlockSetting.DETAIL, BlockSetting.MOTION)
    LayoutBlockKind.TRANSPORT -> setOf(BlockSetting.LOOK, BlockSetting.COLOR, BlockSetting.SHAPE)
    LayoutBlockKind.BUTTON -> setOf(BlockSetting.ACTION, BlockSetting.LOOK, BlockSetting.COLOR, BlockSetting.SHAPE)
    LayoutBlockKind.UP_NEXT, LayoutBlockKind.PANEL -> setOf(BlockSetting.COLOR, BlockSetting.SHAPE)
    LayoutBlockKind.LYRICS, LayoutBlockKind.VISUALIZER, LayoutBlockKind.HEADER,
    LayoutBlockKind.TIME -> setOf(BlockSetting.INK)
    LayoutBlockKind.TOOLBAR -> emptySet()
    LayoutBlockKind.TEXT -> setOf(BlockSetting.ACTION, BlockSetting.COLOR, BlockSetting.ALIGN)
    LayoutBlockKind.PHOTO -> setOf(BlockSetting.ACTION, BlockSetting.SHAPE)
    LayoutBlockKind.SHAPE -> setOf(BlockSetting.ACTION, BlockSetting.LOOK, BlockSetting.COLOR, BlockSetting.SHAPE)
    LayoutBlockKind.STICKER ->
        if (sticker.isCat) setOf(BlockSetting.ACTION) else setOf(BlockSetting.ACTION, BlockSetting.COLOR)
    LayoutBlockKind.SVG ->
        if (tinted) setOf(BlockSetting.ACTION, BlockSetting.COLOR) else setOf(BlockSetting.ACTION)
}

/** What the skin's own piece for this kind reads, or null when the skin draws Koda's block. */
private fun LayoutBlock.skinSettings(): Set<BlockSetting>? {
    val coverTapAndSwipe = setOf(BlockSetting.ACTION, BlockSetting.SWIPE)
    val swipeOnly = setOf(BlockSetting.SWIPE)
    val button = setOf(BlockSetting.ACTION, BlockSetting.LOOK)
    val waveAndTimes = setOf(BlockSetting.DETAIL, BlockSetting.MOTION)
    val timesOnly = setOf(BlockSetting.DETAIL)
    val none = emptySet<BlockSetting>()
    return when (skin) {
        LayoutSkin.KODA -> null
        LayoutSkin.HERO -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe + BlockSetting.SHAPE
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.CLASSIC -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.HEADER, LayoutBlockKind.UP_NEXT -> none
            LayoutBlockKind.SCRUBBER -> waveAndTimes
            // Shuffle and repeat at the ends of the group.
            LayoutBlockKind.TRANSPORT -> setOf(BlockSetting.DETAIL)
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.GESTURE -> when (kind) {
            // The carousel is swiped by itself, so the setting has no say.
            LayoutBlockKind.COVER -> setOf(BlockSetting.ACTION)
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.HEADER, LayoutBlockKind.TOOLBAR -> none
            LayoutBlockKind.SCRUBBER -> waveAndTimes
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.EDITORIAL -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.SCRUBBER -> waveAndTimes
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.CANVAS -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.SCRUBBER -> timesOnly
            LayoutBlockKind.BUTTON -> button
            LayoutBlockKind.PANEL -> setOf(BlockSetting.SHAPE)
            else -> null
        }
        LayoutSkin.BENTO -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.HEADER, LayoutBlockKind.TRANSPORT, LayoutBlockKind.UP_NEXT -> none
            LayoutBlockKind.SCRUBBER -> timesOnly
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.STICKER -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.SCRUBBER -> waveAndTimes
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.MORPH -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.SCRUBBER -> waveAndTimes
            LayoutBlockKind.TOOLBAR -> none
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
        LayoutSkin.DIAL -> when (kind) {
            LayoutBlockKind.COVER -> coverTapAndSwipe
            LayoutBlockKind.TITLE -> swipeOnly
            LayoutBlockKind.BUTTON -> button
            else -> null
        }
    }
}

/**
 * The looks that draw differently for this block, as groups of looks that
 * draw the same; the first of each group stands for it. Empty when the look
 * changes nothing.
 */
fun LayoutBlock.lookGroups(): List<List<ButtonLook>> {
    if (BlockSetting.LOOK !in workingSettings()) return emptyList()
    val f = ButtonLook.FILLED
    val t = ButtonLook.TONAL
    val o = ButtonLook.OUTLINED
    val p = ButtonLook.PLAIN
    val all = listOf(listOf(f), listOf(t), listOf(o), listOf(p))
    // A shape with nothing drawn would be nothing at all.
    if (kind == LayoutBlockKind.SHAPE) return listOf(listOf(f, p), listOf(t), listOf(o))
    if (kind != LayoutBlockKind.BUTTON) return all
    return when (skin) {
        LayoutSkin.KODA, LayoutSkin.GESTURE, LayoutSkin.CANVAS -> all
        // Hero fills a toggle by its state, so filled and tonal match there;
        // filled play is the disc.
        LayoutSkin.HERO -> if (action in TOGGLE_ACTIONS) listOf(listOf(f, t), listOf(o), listOf(p)) else all
        LayoutSkin.CLASSIC, LayoutSkin.MORPH -> listOf(listOf(f), listOf(t, o, p))
        LayoutSkin.EDITORIAL, LayoutSkin.BENTO -> listOf(listOf(f), listOf(t), listOf(o, p))
        LayoutSkin.STICKER, LayoutSkin.DIAL -> listOf(listOf(f, t), listOf(o, p))
    }
}
