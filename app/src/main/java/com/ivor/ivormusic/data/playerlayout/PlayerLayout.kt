package com.ivor.ivormusic.data.playerlayout

import com.ivor.ivormusic.data.PlayerStyle
import java.util.UUID

/**
 * A player screen someone made themselves: a background and a list of blocks,
 * each placed freely.
 *
 * Positions and sizes are fractions of the player's safe area - the window
 * between the status bar and the navigation bar - so a layout made on one phone
 * lands in the same place on another, at another display size or font scale.
 * Blocks draw in list order, so the last one is on top.
 *
 * Every `id` on the enums below is stored and frozen: renaming one resets that
 * choice in every saved layout.
 */
data class PlayerLayout(
    val id: String,
    val name: String,
    val background: LayoutBackground = LayoutBackground.AMBIENT,
    val blocks: List<LayoutBlock> = emptyList(),
    /** What a gradient or a photo background is made of; the others ignore it. */
    val paint: BackgroundPaint = BackgroundPaint(),
) {
    val ground: LayoutGround get() = LayoutGround(background, paint)

    /** True when something on this screen plays and pauses. */
    val canPlayPause: Boolean
        get() = blocks.any {
            it.kind == LayoutBlockKind.TRANSPORT ||
                (it.kind == LayoutBlockKind.BUTTON && it.action == LayoutAction.PLAY_PAUSE) ||
                (it.kind == LayoutBlockKind.COVER && it.action == LayoutAction.PLAY_PAUSE) ||
                (it.kind.isOwn && it.action == LayoutAction.PLAY_PAUSE)
        }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}

/** What fills the screen behind the blocks. */
enum class LayoutBackground(val id: String) {
    /** The soft colour field drawn from the cover that the built-in styles use. */
    AMBIENT("ambient"),
    /** The plain surface colour. */
    SOLID("solid"),
    /** The cover's own tone, as Hero's deck. */
    TONAL("tonal"),
    /** The cover itself, full screen, fading into the surface at its foot. */
    COVER("cover"),
    /** One flat tone of the cover's colour, as Editorial's page. */
    CONTAINER("container"),
    /** The lowest surface tone, as Bento's board and Dial's field. */
    BOARD("board"),
    /** Two flat tones meeting on a hard edge, as Sticker's board. */
    SPLIT("split"),
    /** Canvas's field: the colour of the cover's own foot, under the art. */
    CANVAS("canvas"),
    /** One to three colours, the theme's until the user picks their own. */
    GRADIENT("gradient"),
    /** A picture of the user's, dimmed under white text. */
    PHOTO("photo");

    companion object {
        fun fromId(id: String?): LayoutBackground = entries.firstOrNull { it.id == id } ?: AMBIENT
    }
}

/** A background with what it is painted with, for whoever draws on it. */
data class LayoutGround(val kind: LayoutBackground, val paint: BackgroundPaint = BackgroundPaint())

/**
 * The user's own part of a background. Kept whatever background is on, so
 * going back to a gradient finds it as it was left.
 */
data class BackgroundPaint(
    /** Opaque ARGB, first to last. Empty means the theme's own colours. */
    val colors: List<Int> = emptyList(),
    /** Which way the colours run, in degrees clockwise from straight up. */
    val angle: Float = 180f,
    /** The name of a file in [LayoutPhotos], never a path. */
    val photo: String? = null,
    /** How far the photo is darkened, 0 to [MAX_DIM]. */
    val dim: Float = 0.35f,
) {
    /** Every value pulled into its range, for one read from a file. */
    fun sane(): BackgroundPaint = BackgroundPaint(
        colors = colors.take(MAX_COLORS).map(::opaque),
        angle = ((angle % 360f) + 360f) % 360f,
        photo = photo?.takeIf(LayoutPhotos::isName),
        dim = dim.coerceIn(0f, MAX_DIM),
    )

    companion object {
        const val MAX_COLORS = 3
        const val MAX_DIM = 0.85f

        fun opaque(color: Int): Int = color or (0xFF shl 24)
    }
}

/** The kinds of thing a layout can hold. */
enum class LayoutBlockKind(val id: String) {
    COVER("cover"),
    /** The song's title, with the artist under it. */
    TITLE("title"),
    /** The seek bar, with the times under it. */
    SCRUBBER("scrubber"),
    /** Previous, play and next as one group. */
    TRANSPORT("transport"),
    /** One button, doing whatever it was set to do. */
    BUTTON("button"),
    LYRICS("lyrics"),
    VISUALIZER("visualizer"),
    /** The song that plays next; a tap opens the queue. */
    UP_NEXT("up_next"),
    /** A plain coloured shape to group other blocks on. */
    PANEL("panel"),
    /** "Now playing" and where the song is from. */
    HEADER("header"),
    /** A floating toolbar of actions with Like as its button. */
    TOOLBAR("toolbar"),
    /** The time read out as text. */
    TIME("time"),
    /** The user's own words, which can name the song. */
    TEXT("text"),
    /** A picture of the user's, cut to a shape. */
    PHOTO("photo"),
    /** A shape in a colour. A [PANEL] is a card to put things on; this is a thing. */
    SHAPE("shape"),
    /** One of Koda's drawings. */
    STICKER("sticker"),
    /** A drawing of the user's, or two that swap as its job goes on and off. */
    SVG("svg");

    /**
     * Something the user brought rather than part of a player: it has no
     * player's version of itself, belongs to no part the simple editor swaps,
     * and does nothing when tapped until it is told to.
     */
    val isOwn: Boolean get() = this == TEXT || this == PHOTO || this == SHAPE || this == STICKER || this == SVG

    /**
     * Whether this kind runs to the screen's edge when it touches the edge of
     * the safe area. A cover or a panel can sit under the status bar; a button
     * under the navigation bar could not be pressed.
     */
    val bleeds: Boolean get() = this == COVER || this == PANEL || this == PHOTO || this == SHAPE

    companion object {
        fun fromId(id: String?): LayoutBlockKind? = entries.firstOrNull { it.id == id }
    }
}

/** What a button, or a tap on the cover, does. */
enum class LayoutAction(val id: String) {
    NONE("none"),
    PLAY_PAUSE("play_pause"),
    PREVIOUS("previous"),
    NEXT("next"),
    SEEK_BACK("seek_back"),
    SEEK_FORWARD("seek_forward"),
    LIKE("like"),
    SHUFFLE("shuffle"),
    REPEAT("repeat"),
    QUEUE("queue"),
    LYRICS("lyrics"),
    SLEEP_TIMER("sleep_timer"),
    RADIO("radio"),
    STANDBY("standby"),
    OPTIONS("options"),
    COLLAPSE("collapse"),
    DOWNLOAD("download");

    companion object {
        fun fromId(id: String?, fallback: LayoutAction): LayoutAction =
            entries.firstOrNull { it.id == id } ?: fallback

        /** The actions a button can be given, in the order the picker shows them. */
        val forButtons: List<LayoutAction> = listOf(
            PLAY_PAUSE, PREVIOUS, NEXT, SEEK_BACK, SEEK_FORWARD,
            LIKE, DOWNLOAD, SHUFFLE, REPEAT, QUEUE, LYRICS,
            SLEEP_TIMER, RADIO, STANDBY, OPTIONS, COLLAPSE
        )

        /** What a tap on the cover can do. Double tap stays the ten-second seek. */
        val forCover: List<LayoutAction> = listOf(NONE, PLAY_PAUSE, LYRICS, QUEUE, OPTIONS)

        /** What a tap on one of the user's own pieces can do. */
        val forOwn: List<LayoutAction> = listOf(NONE) + forButtons
    }
}

/** How a button is filled. */
enum class ButtonLook(val id: String) {
    FILLED("filled"),
    TONAL("tonal"),
    OUTLINED("outlined"),
    PLAIN("plain");

    companion object {
        fun fromId(id: String?): ButtonLook = entries.firstOrNull { it.id == id } ?: TONAL
    }
}

/** Which of the scheme's colour families a block takes. Never a literal colour. */
enum class LayoutColor(val id: String) {
    PRIMARY("primary"),
    SECONDARY("secondary"),
    TERTIARY("tertiary"),
    NEUTRAL("neutral");

    companion object {
        fun fromId(id: String?): LayoutColor = entries.firstOrNull { it.id == id } ?: PRIMARY
    }
}

/**
 * The outline of a cover, a button or a panel. The Material shapes are drawn
 * as squares centred in the block; the rest follow the block's own size.
 */
enum class BlockShape(val id: String) {
    SQUARE("square"),
    ROUNDED("rounded"),
    ROUND("round"),
    COOKIE("cookie"),
    CLOVER("clover"),
    FLOWER("flower"),
    ARCH("arch"),
    SOFT_BURST("soft_burst"),
    GEM("gem"),
    SUNNY("sunny"),
    HEART("heart"),
    STAR("star"),
    DIAMOND("diamond"),
    TRIANGLE("triangle"),
    PUFFY("puffy"),
    BUN("bun"),
    GHOST("ghost"),
    PIXEL("pixel"),
    BOOM("boom");

    /** A Material shape that only reads as itself in a square. */
    val isPolygon: Boolean get() = this !in setOf(SQUARE, ROUNDED, ROUND)

    companion object {
        fun fromId(id: String?, fallback: BlockShape): BlockShape =
            entries.firstOrNull { it.id == id } ?: fallback
    }
}

/**
 * Whose look a block wears: Koda's own blocks, or one of the built-in
 * players' own pieces (Hero's play disc, its skip pills...). A block in a
 * player's skin is drawn by that player's code, so it cannot drift from it.
 */
enum class LayoutSkin(val id: String, val style: PlayerStyle?) {
    KODA("koda", null),
    CLASSIC("classic", PlayerStyle.CLASSIC),
    GESTURE("gesture", PlayerStyle.GESTURE),
    EDITORIAL("editorial", PlayerStyle.EDITORIAL),
    CANVAS("canvas", PlayerStyle.POSTER),
    BENTO("bento", PlayerStyle.BENTO),
    STICKER("sticker", PlayerStyle.STICKER),
    MORPH("morph", PlayerStyle.MORPH),
    DIAL("dial", PlayerStyle.DIAL),
    HERO("hero", PlayerStyle.HERO);

    companion object {
        fun fromId(id: String?): LayoutSkin = entries.firstOrNull { it.id == id } ?: KODA
    }
}

enum class LayoutTextAlign(val id: String) {
    START("start"),
    CENTER("center"),
    END("end");

    companion object {
        fun fromId(id: String?): LayoutTextAlign = entries.firstOrNull { it.id == id } ?: START
    }
}

/** How large the title is drawn; it still shrinks to fit its block. */
enum class LayoutTextSize(val id: String) {
    SMALL("small"),
    MEDIUM("medium"),
    LARGE("large"),
    HUGE("huge");

    companion object {
        fun fromId(id: String?): LayoutTextSize = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/** How a block moves while a song plays. Ids are saved. */
enum class BlockMove(val id: String) {
    NONE("none"),
    /** Swells on the beat. */
    PULSE("pulse"),
    FLOAT("float"),
    SWAY("sway"),
    SPIN("spin"),
}

/**
 * What can be done to any block whatever it is, drawn round it rather than by
 * it, so it works the same on Koda's own blocks and on every player's pieces.
 */
data class BlockEffects(
    /** Degrees clockwise about the block's middle, -180 to 180. */
    val rotation: Float = 0f,
    /** 1 is solid. Never fully clear: a block nobody can see is one nobody can find. */
    val opacity: Float = 1f,
    /** An edge round the piece's own silhouette, in dp. */
    val outline: Float = 0f,
    /** 0 to 1. */
    val shadow: Float = 0f,
    /** 0 to 1. */
    val glow: Float = 0f,
    /** The outline's and the glow's colour. */
    val color: LayoutColor = LayoutColor.NEUTRAL,
    /** A colour the user picked, used instead of [color]; opaque ARGB. */
    val ownColor: Int? = null,
    val move: BlockMove = BlockMove.NONE,
    /** How far, or how fast, it moves: 0 to 1. */
    val moveAmount: Float = 0.5f,
) {
    /** Whether the piece has to be drawn aside first, which costs layers. */
    val needsLayers: Boolean get() = opacity < 1f || outline > 0f || shadow > 0f || glow > 0f

    fun turnedTo(degrees: Float): BlockEffects = copy(rotation = wrapDegrees(degrees))

    /** Every value pulled into its range, for one read from a file. */
    fun sane(): BlockEffects = BlockEffects(
        rotation = wrapDegrees(rotation),
        opacity = opacity.coerceIn(MIN_OPACITY, 1f),
        outline = outline.coerceIn(0f, MAX_OUTLINE),
        shadow = shadow.coerceIn(0f, 1f),
        glow = glow.coerceIn(0f, 1f),
        color = color,
        ownColor = ownColor?.let(BackgroundPaint::opaque),
        move = move,
        moveAmount = moveAmount.coerceIn(0f, 1f),
    )

    companion object {
        const val MIN_OPACITY = 0.1f
        const val MAX_OUTLINE = 10f

        fun wrapDegrees(degrees: Float): Float {
            val turned = ((degrees % 360f) + 540f) % 360f - 180f
            return if (turned == -180f) 180f else turned
        }
    }
}

/**
 * One thing on a custom player, and where it is.
 *
 * Flat rather than one class per kind: each kind reads the fields that mean
 * something to it and ignores the rest, the editor offers only those, and a
 * saved layout keeps reading after a field is added because every field has a
 * default.
 */
data class LayoutBlock(
    val id: String,
    val kind: LayoutBlockKind,
    /** Left edge, as a fraction of the safe area's width. */
    val x: Float,
    /** Top edge, as a fraction of the safe area's height. */
    val y: Float,
    /** Width, as a fraction of the safe area's width. */
    val width: Float,
    /** Height, as a fraction of the safe area's height. */
    val height: Float,
    /** A button's job, or what a tap on the cover does. */
    val action: LayoutAction = defaultAction(kind),
    val look: ButtonLook = ButtonLook.TONAL,
    val color: LayoutColor = LayoutColor.PRIMARY,
    /**
     * A colour the user picked, used instead of [color]; opaque ARGB. It stays
     * put when the song changes, which is the point of picking one.
     */
    val ownColor: Int? = null,
    val shape: BlockShape = defaultShape(kind),
    val align: LayoutTextAlign = LayoutTextAlign.START,
    val textSize: LayoutTextSize = LayoutTextSize.MEDIUM,
    /** The artist under a title; the times under a seek bar. */
    val showDetail: Boolean = true,
    /** A cover that turns while playing; a seek bar that waves. */
    val motion: Boolean = kind == LayoutBlockKind.SCRUBBER,
    /** A cover that fades into the background at its foot. */
    val fade: Boolean = false,
    /** Swiping the cover or the title sideways changes the song. */
    val swipeToSkip: Boolean = true,
    /** Whose look the block wears. */
    val skin: LayoutSkin = LayoutSkin.KODA,
    /** Tilt, see-through and what is drawn round the piece, in any skin. */
    val effects: BlockEffects = BlockEffects(),
    /** What a text piece says; see [LayoutText]. */
    val text: String = "",
    val font: LayoutFont = LayoutFont.BOLD,
    /** A photo piece's picture: the name of a file in [LayoutPhotos], never a path. */
    val photo: String? = null,
    val sticker: LayoutSticker = LayoutSticker.HEART,
    /** An SVG piece's drawing: the name of a file in [LayoutDrawings], never a path. */
    val svg: String? = null,
    /** What it shows instead while its job is on: playing, liked, shuffling. */
    val svgOn: String? = null,
    /** Whether the drawing is painted in the block's colour rather than its own. */
    val tinted: Boolean = false,
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height

    companion object {
        /** The smallest a block may be made, as a fraction of either side. */
        const val MIN_FRACTION = 0.04f

        fun defaultAction(kind: LayoutBlockKind): LayoutAction = when (kind) {
            LayoutBlockKind.BUTTON -> LayoutAction.PLAY_PAUSE
            LayoutBlockKind.COVER -> LayoutAction.PLAY_PAUSE
            LayoutBlockKind.UP_NEXT -> LayoutAction.QUEUE
            else -> LayoutAction.NONE
        }

        fun defaultShape(kind: LayoutBlockKind): BlockShape = when (kind) {
            LayoutBlockKind.COVER -> BlockShape.ROUNDED
            LayoutBlockKind.PANEL, LayoutBlockKind.PHOTO -> BlockShape.ROUNDED
            LayoutBlockKind.SHAPE -> BlockShape.HEART
            else -> BlockShape.ROUND
        }
    }
}

/** Keeps a block inside the safe area and no smaller than [LayoutBlock.MIN_FRACTION]. */
fun LayoutBlock.clampedToArea(): LayoutBlock {
    val w = width.coerceIn(LayoutBlock.MIN_FRACTION, 1f)
    val h = height.coerceIn(LayoutBlock.MIN_FRACTION, 1f)
    return copy(
        width = w,
        height = h,
        x = x.coerceIn(0f, 1f - w),
        y = y.coerceIn(0f, 1f - h),
    )
}
