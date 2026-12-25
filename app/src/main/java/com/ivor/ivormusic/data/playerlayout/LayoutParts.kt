package com.ivor.ivormusic.data.playerlayout

/**
 * The parts the simple editor swaps whole: what a listener would call one
 * thing on the player, whatever number of blocks it takes to draw it.
 *
 * The order is the order the editor lists them in, top of the screen down.
 */
enum class LayoutPart {
    /** Collapse, the "Now playing" header, and the buttons that share their row. */
    TOP_BAR,
    /** The cover. */
    ART,
    /** Title and artist, with the buttons that sit beside them (Like, Download). */
    INFO,
    /** The seek bar, its time read-out and the visualizer drawn with it. */
    SEEK,
    /** Play, previous and next, and the toggles that share their rows. */
    CONTROLS,
    /** Everything else that is not in the way of the rest: toolbars, tabs, loose buttons. */
    EXTRAS,
}

/**
 * Which part each block belongs to, and how one player's version of a part is
 * fitted into another layout. Pure, so the editor and the tests agree.
 *
 * A block is put in a part by what it is first ([coreOf]); a button that is
 * none of those joins the part whose row it sits in (its middle inside that
 * part's vertical span), so Hero's Like beside the title goes with the title
 * and its shuffle under the play disc goes with the controls. Panels, lyrics
 * and the user's own pieces belong to no part: a panel is something others sit
 * on, lyrics fill what is left, and no player has the user's own, so none of
 * them is swapped.
 */
object LayoutParts {

    private val TRANSPORT_ACTIONS = setOf(
        LayoutAction.PLAY_PAUSE, LayoutAction.PREVIOUS, LayoutAction.NEXT,
        LayoutAction.SEEK_BACK, LayoutAction.SEEK_FORWARD,
    )

    /** Parts a loose button can join, in the order they are tried. */
    private val JOINABLE = listOf(LayoutPart.TOP_BAR, LayoutPart.CONTROLS, LayoutPart.INFO, LayoutPart.SEEK)

    /** A part a piece is by its nature, or null for a button that goes by where it sits. */
    private fun coreOf(block: LayoutBlock): LayoutPart? = when (block.kind) {
        LayoutBlockKind.COVER -> LayoutPart.ART
        LayoutBlockKind.TITLE -> LayoutPart.INFO
        LayoutBlockKind.SCRUBBER, LayoutBlockKind.TIME, LayoutBlockKind.VISUALIZER -> LayoutPart.SEEK
        LayoutBlockKind.TRANSPORT -> LayoutPart.CONTROLS
        LayoutBlockKind.HEADER -> LayoutPart.TOP_BAR
        LayoutBlockKind.TOOLBAR, LayoutBlockKind.UP_NEXT -> LayoutPart.EXTRAS
        LayoutBlockKind.BUTTON -> when (block.action) {
            in TRANSPORT_ACTIONS -> LayoutPart.CONTROLS
            LayoutAction.COLLAPSE -> LayoutPart.TOP_BAR
            else -> null
        }
        LayoutBlockKind.PANEL, LayoutBlockKind.LYRICS,
        LayoutBlockKind.TEXT, LayoutBlockKind.PHOTO, LayoutBlockKind.SHAPE, LayoutBlockKind.STICKER,
        LayoutBlockKind.SVG -> null
    }

    /** Every block that is in a part, by part. Parts with no blocks are left out. */
    fun partsOf(blocks: List<LayoutBlock>): Map<LayoutPart, List<LayoutBlock>> {
        val result = LinkedHashMap<LayoutPart, MutableList<LayoutBlock>>()
        val loose = mutableListOf<LayoutBlock>()
        blocks.forEach { block ->
            val core = coreOf(block)
            when {
                core != null -> result.getOrPut(core) { mutableListOf() } += block
                block.kind == LayoutBlockKind.BUTTON -> loose += block
            }
        }
        // Spans from the core pieces only, so one loose button cannot widen a
        // part enough to pull in another.
        val spans = JOINABLE.mapNotNull { part ->
            result[part]?.let { members -> part to (members.minOf { it.y } to members.maxOf { it.bottom }) }
        }
        loose.forEach { button ->
            val middle = button.y + button.height / 2f
            val home = spans
                .filter { (_, span) -> middle >= span.first && middle <= span.second }
                .minByOrNull { (_, span) -> kotlin.math.abs((span.first + span.second) / 2f - middle) }
                ?.first
                ?: LayoutPart.EXTRAS
            result.getOrPut(home) { mutableListOf() } += button
        }
        return LayoutPart.entries.mapNotNull { part -> result[part]?.let { part to it.toList() } }.toMap()
    }

    /** The rectangle around [blocks], in fractions of the safe area. */
    fun boundsOf(blocks: List<LayoutBlock>): SnapRect = SnapRect(
        blocks.minOf { it.x },
        blocks.minOf { it.y },
        blocks.maxOf { it.right },
        blocks.maxOf { it.bottom },
    )

    /** The skin most of a part wears: whose version of it this is. */
    fun skinOf(blocks: List<LayoutBlock>): LayoutSkin? =
        blocks.groupingBy { it.skin }.eachCount().maxByOrNull { it.value }?.key

    /**
     * [layout] with its [part] replaced by [source]'s, or null when either has
     * none of it.
     *
     * The new part keeps [source]'s own arrangement and proportions, drawn at
     * its own size where it fits and smaller where it does not. It is centred
     * on where the old part was, and may grow into empty room above and below
     * it, but never past the nearest piece of another part, so nothing ends up
     * on top of something else or off the screen. The work is done in pixels of
     * the safe area ([aspect] is its width over its height), because a fraction
     * of the width and a fraction of the height are not the same length. New
     * ids, so the result can be undone and swapped again freely; the pieces
     * take the place in the stack of the ones they replace.
     */
    fun withPartFrom(
        layout: PlayerLayout,
        part: LayoutPart,
        source: List<LayoutBlock>,
        aspect: Float,
        newId: () -> String = PlayerLayout::newId,
    ): PlayerLayout? {
        val mine = partsOf(layout.blocks)[part] ?: return null
        val theirs = partsOf(source)[part] ?: return null
        if (aspect <= 0f) return null
        val mineIds = mine.mapTo(HashSet()) { it.id }

        // In pixels of an area one unit tall and [aspect] units wide.
        val region = boundsOf(mine).let { SnapRect(it.left * aspect, it.top, it.right * aspect, it.bottom) }
        val from = boundsOf(theirs).let { SnapRect(it.left * aspect, it.top, it.right * aspect, it.bottom) }
        if (from.width <= 0f || from.height <= 0f) return null

        // The free band the part may use: up to the nearest piece above and
        // below it that shares its columns, panels and decorations aside.
        var ceiling = 0f
        var floor = 1f
        layout.blocks.forEach { other ->
            if (other.id in mineIds || other.kind == LayoutBlockKind.PANEL || other.kind.isOwn) return@forEach
            val left = other.x * aspect
            val right = other.right * aspect
            if (right <= region.left || left >= region.right) return@forEach
            if (other.bottom <= region.top + EPSILON) ceiling = maxOf(ceiling, other.bottom)
            else if (other.y >= region.bottom - EPSILON) floor = minOf(floor, other.y)
        }
        ceiling = minOf(ceiling, region.top)
        floor = maxOf(floor, region.bottom)
        val band = floor - ceiling

        // Its own size, shrunk to the width the part had and the band it may use.
        var scale = minOf(1f, region.width / from.width)
        if (from.height * scale > band) scale = band / from.height
        val width = from.width * scale
        val height = from.height * scale
        val left = (region.centerX - width / 2f).coerceIn(0f, (aspect - width).coerceAtLeast(0f))
        val top = (region.centerY - height / 2f).coerceIn(ceiling, (floor - height).coerceAtLeast(ceiling))

        val placed = theirs.map { block ->
            block.copy(
                id = newId(),
                x = (left + (block.x * aspect - from.left) * scale) / aspect,
                y = top + (block.y - from.top) * scale,
                width = block.width * scale,
                height = block.height * scale,
            ).clampedToArea()
        }

        val at = layout.blocks.indexOfFirst { it.id in mineIds }
        val kept = layout.blocks.filterNot { it.id in mineIds }
        val insertAt = layout.blocks.take(at.coerceAtLeast(0)).count { it.id !in mineIds }
        return layout.copy(blocks = kept.take(insertAt) + placed + kept.drop(insertAt))
    }

    private const val EPSILON = 0.004f
}
