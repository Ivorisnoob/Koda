package com.ivor.ivormusic.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.NavTabLabels
import com.ivor.ivormusic.ui.components.NavBarScrubState
import com.ivor.ivormusic.ui.components.navBarScrub
import com.ivor.ivormusic.ui.components.navBarScrubItem
import com.ivor.ivormusic.ui.festive.SnowLayer
import com.ivor.ivormusic.ui.festive.rememberSnowLedge
import com.ivor.ivormusic.ui.festive.snowLedge
import com.ivor.ivormusic.ui.festive.snowLedgePart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The dock's margin at the foot while it holds a song. */
private val DOCK_BOTTOM = 12.dp

/** The song's deck keeps this from the page's edges, as the separate pill does. */
internal val DOCK_SIDE = 16.dp

/** The tabs alone stand where the separate floating bar stands. */
private val TABS_BOTTOM = 20.dp
private val TABS_HEIGHT = 64.dp

/** The tabs hanging under a song: 4dp, the 48dp tabs, and 6dp below them. */
private val TABS_DECK = 58.dp
private val TAB_SIZE = 48.dp

/** The song's pill, which is the whole of the dock's upper deck. */
private val SONG_SIZE = 68.dp

/** The open tab's slot at the start of a folded dock. */
private val FOLDED_TAB = 62.dp

/** The song's pill in a folded dock: its cover, with one button or none. */
private val FOLDED_SONG = 120.dp
private val FOLDED_COVER = 68.dp

/** The room a folded dock makes to name a new song. */
private val PEEK_WIDTH = 150.dp

/** The curve where the tabs hang from the song. */
private val NECK = 16.dp

/** How far the hanging tabs can swing toward the one picked. */
private val LEAN = 20.dp

/** Above the system inset: the foot of the song's pill, and the dock's top edge. */
internal val DOCK_SONG_SPACING = DOCK_BOTTOM + TABS_DECK
internal val DOCK_TOP = DOCK_SONG_SPACING + SONG_SIZE

/** How deep in the tabs the drop starts. */
private val DROP_DEPTH = 40.dp
private const val DROP_SEED = 0.15f

/** The room the bar for picked songs needs under the song's pill. */
private val APART_LIFT = 30.dp

/**
 * The navigation bar and the music pill as one shape: every moving value of it.
 *
 * The dock (`HomeDock`), the song's pill (`ExpandablePlayer`) and the video
 * mini bar stacked above them (`MainActivity`) are drawn in three places, so
 * they all place themselves from this one object. Joining the two bars was
 * tried before and came apart, because each followed the scroll by a rule of
 * its own. Hoisted beside the toolbar's state, for the same reason.
 *
 * Every function here is for layout and draw blocks: the values move on every
 * frame of a transition.
 */
@Stable
class HomeDockState {
    /** 0 is the tabs alone, 1 is the tabs with the song on top. */
    val song = Animatable(0f)

    /** 0 is two decks, 1 is a small island: the open tab's icon beside the cover. */
    val fold = Animatable(0f)

    /** 1 while songs are picked: the dock steps out and leaves the pill standing. */
    val apart = Animatable(0f)

    /** 1 while a folded dock stretches to name a new song. */
    val peek = Animatable(0f)

    /** The player's expansion, 0 the pill and 1 the full screen. */
    var expand by mutableFloatStateOf(0f)

    /** The tabs' own width, in pixels, which a song on top does not change. */
    internal var tabsWidthPx by mutableFloatStateOf(0f)

    /** The song's deck at its full width, in pixels. */
    internal var openWidthPx by mutableFloatStateOf(0f)

    /** Whether the song's pill has a button to keep when the dock folds. */
    internal var foldedHasButton by mutableStateOf(true)

    // The widths stop at their ends while the fold's spring carries past them:
    // a row narrower than its cover would squash it.
    private fun folded(): Float = fold.value.coerceIn(0f, 1f)

    /** The folded dock's width. */
    internal fun Density.islandPx(): Float = min(
        openWidthPx,
        (FOLDED_TAB + if (foldedHasButton) FOLDED_SONG else FOLDED_COVER).toPx() + PEEK_WIDTH.toPx() * peek.value
    )

    /** What each side of the song's deck gives up to the fold. */
    private fun Density.foldSidePx(): Float = ((openWidthPx - islandPx()) / 2f).coerceAtLeast(0f) * folded()

    /** What only the open dock shows, which leaves early in the fold. */
    fun openAlpha(): Float = (1f - folded() * 1.6f).coerceIn(0f, 1f)

    /** The title goes with it, and comes back to name a new song. */
    fun titleAlpha(): Float = max(openAlpha(), (peek.value - 0.3f) / 0.7f).coerceIn(0f, 1f)

    /** The tab the highlight is on or flowing to; it sets off a moment after the tap. */
    private var blobTab by mutableStateOf<Int?>(null)

    // The highlight's two edges, 0 where they set off and 1 on the new tab. The
    // front one is quick and the back one follows, so it stretches between two
    // tabs and gathers itself on the second.
    private val front = Animatable(1f)
    private val back = Animatable(1f)
    private var heading by mutableFloatStateOf(0f)
    private var fromLeft = 0f
    private var fromRight = 0f

    /** The highlight's edges from the middle of the tabs, in pixels, and the width it is going to. */
    internal var blobLeft by mutableFloatStateOf(0f)
        private set
    internal var blobRight by mutableFloatStateOf(0f)
        private set
    internal var blobRest by mutableFloatStateOf(0f)
        private set

    /** Which of [tabs] the highlight is making for, or [open] when it has gone from the bar. */
    internal fun blobIndex(tabs: List<HomeNavTab>, open: Int): Int =
        tabs.indexOfFirst { it.id == blobTab }.takeIf { it >= 0 } ?: open

    /** Sends the highlight to [tab], from wherever it is by now. */
    internal suspend fun flowTo(tab: Int, tabs: List<HomeNavTab>) {
        val previous = blobTab
        if (previous == null || previous == tab) {
            blobTab = tab
            return
        }
        heading = if (tabs.indexOfFirst { it.id == tab } >= tabs.indexOfFirst { it.id == previous }) 1f else -1f
        fromLeft = blobLeft
        fromRight = blobRight
        front.snapTo(0f)
        back.snapTo(0f)
        blobTab = tab
        coroutineScope {
            launch { front.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 620f)) }
            launch { back.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 210f)) }
        }
    }

    /** Called as the tabs are placed, with where the highlight's tab is this frame. */
    internal fun placeBlob(left: Float, right: Float) {
        val leading = front.value
        val trailing = back.value
        blobLeft = lerp(fromLeft, left, if (heading < 0f) leading else trailing)
        blobRight = lerp(fromRight, right, if (heading < 0f) trailing else leading)
        blobRest = right - left
    }

    /**
     * How far the hanging tabs have swung, in pixels: the gap between the
     * highlight's two edges is what pulls them, so they set off with it and
     * swing back as it gathers.
     */
    internal fun Density.leanPx(): Float =
        LEAN.toPx() * heading * (front.value - back.value) * (1f - folded())

    // Opening the player finishes the arrival early, so it grows from a pill
    // and not from a drop.
    private fun arrival(): Float = max(song.value, (expand * 5f).coerceAtMost(1f)).coerceIn(0f, 1f)

    /** The drop leaving the tabs, 0 to 1. */
    fun rise(): Float = ease(arrival() / 0.5f)

    /** The drop spreading into the full row, 0 to 1. */
    fun spread(): Float = ease((arrival() - 0.4f) / 0.6f)

    /** The drop's height carries a little past its rest, which stretches its neck. */
    private fun reach(): Float =
        rise() + 0.14f * sin(PI.toFloat() * ((arrival() - 0.35f) / 0.45f).coerceIn(0f, 1f))

    fun dropScale(): Float = lerp(DROP_SEED, 1f, rise())

    /** How far below its open place the song's pill is, in pixels. */
    fun songOffsetPx(density: Density): Float = with(density) {
        TABS_DECK.toPx() * fold.value + DROP_DEPTH.toPx() * (1f - reach()) - APART_LIFT.toPx() * apart.value
    }

    /** What the fold and its tab take from the start of the song's pill, in pixels. */
    fun songStartCutPx(density: Density): Float = with(density) { FOLDED_TAB.toPx() * folded() + foldSidePx() }

    /** What the fold takes from its end, in pixels. */
    fun songEndCutPx(density: Density): Float = with(density) { foldSidePx() }

    /** How far the dock's top edge has come down by folding, in pixels. */
    fun foldTravelPx(density: Density): Float = with(density) { TABS_DECK.toPx() * fold.value }

    private fun ease(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    internal fun Density.bottomPx(): Float = lerp(TABS_BOTTOM.toPx(), DOCK_BOTTOM.toPx(), spread())
    internal fun Density.tabsHeightPx(): Float = lerp(TABS_HEIGHT.toPx(), TABS_DECK.toPx(), spread())

    /** The dock's top edge above its own foot, wherever the song is. */
    internal fun Density.topPx(): Float {
        val centre = (DOCK_SONG_SPACING + SONG_SIZE / 2).toPx() - bottomPx() -
            TABS_DECK.toPx() * fold.value - DROP_DEPTH.toPx() * (1f - reach())
        return max(tabsHeightPx(), centre + SONG_SIZE.toPx() / 2f * dropScale())
    }

    /**
     * Half the width of the song's deck. The fold comes off the width the drop
     * spreads to, as it does in the pill: taken off the drop itself, a song
     * arriving in or leaving a folded dock had a width below zero, which crashed.
     */
    internal fun Density.songHalfPx(dockWidth: Float): Float =
        lerp(SONG_SIZE.toPx() / 2f * dropScale(), dockWidth / 2f - foldSidePx(), spread())

    /**
     * Half the width of the tabs' deck. Drawn in as it goes up, so the song's
     * round ends are free of it by the time it is gone.
     */
    internal fun Density.tabsHalfPx(): Float {
        val hanging = tabsWidthPx / 2f
        return lerp(hanging, min(hanging, (islandPx() - SONG_SIZE.toPx()) / 2f), folded())
    }
}

/**
 * The navigation bar that takes the playing song in. It draws the tabs and the
 * shape round both; the song itself is `ExpandablePlayer`'s pill, drawn above
 * and placed from the same [state].
 *
 * With no song it is the floating navigation pill. A song leaves it as a drop
 * and spreads into the wide pill it always was, and the tabs hang from the
 * middle of it at their own width, joined by a curve each side. One outline
 * and one colour. [judgement December 2026, from the user's drawing: a dock of
 * one width, wide or narrow, was wrong for one half of it or the other.]
 *
 * Scrolling draws the tabs up into the song's deck and closes that to a small
 * island in the middle: the open tab's icon, the cover and one button. It
 * stretches for a moment to name each new song. Picking a tab swings the
 * hanging deck that way, and its curves stretch and squash as it settles.
 * Opening the player grows it from the song's deck.
 *
 * @param songColor the song's pill's own colour, which the dock takes on.
 * @param accented whether that is the accent container, so the open tab needs
 *   the stronger accent to stand out on it.
 * @param folded where the fold is heading, for what cannot be drawn half way.
 * @param interactive false while the bar for picked songs stands in its place.
 * @param slidePx how far the tabs alone have hidden below the screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeDock(
    state: HomeDockState,
    tabs: List<HomeNavTab>,
    selectedTab: Int,
    labels: NavTabLabels,
    hasSong: Boolean,
    songColor: Color,
    accented: Boolean,
    folded: Boolean,
    interactive: Boolean,
    scrub: NavBarScrubState,
    startInset: Dp,
    endInset: Dp,
    bottomInset: Dp,
    slidePx: () -> Float,
    onSelect: (Int) -> Unit,
    onUnfold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The floating toolbar's own tone while it is only that.
    val tabsColor = FloatingToolbarDefaults.standardFloatingToolbarColors().toolbarContainerColor
    val path = remember { Path() }

    Layout(
        modifier = modifier.fillMaxSize(),
        content = {
            Box(
                Modifier.drawBehind {
                    // The player grows over it from the song's deck, and is
                    // solid well before this has gone.
                    val alpha = (1f - (state.expand / 0.3f).coerceIn(0f, 1f)) *
                        (1f - state.apart.value.coerceIn(0f, 1f))
                    if (alpha <= 0f) return@drawBehind
                    with(state) {
                        dockPath(
                            path = path,
                            size = size,
                            songHalf = songHalfPx(openWidthPx),
                            songHeight = SONG_SIZE.toPx() * dropScale(),
                            tabsHalf = tabsHalfPx(),
                            tabsHeight = tabsHeightPx(),
                            neck = NECK.toPx(),
                            lean = leanPx(),
                        )
                    }
                    drawPath(path, lerp(tabsColor, songColor, state.rise()), alpha)
                }
            )
            // Snow lies on whichever deck is on top.
            Box(if (hasSong) Modifier.snowLedge(CircleShape, SnowLayer.CHROME, occludes = true) else Modifier)
            DockTabs(
                state = state,
                tabs = tabs,
                selectedTab = selectedTab,
                labels = labels,
                onAccent = hasSong && accented,
                folded = folded,
                interactive = interactive,
                scrub = scrub,
                onSelect = onSelect,
                onUnfold = onUnfold,
                modifier = Modifier.snowLedgePart(
                    rememberSnowLedge(CircleShape, SnowLayer.CHROME, occludes = true, catches = !hasSong)
                ),
            )
        }
    ) { measurables, constraints ->
        val start = startInset.toPx()
        val area = constraints.maxWidth - start - endInset.toPx()
        val dockWidth = (area - DOCK_SIDE.toPx() * 2).coerceAtLeast(0f)
        state.openWidthPx = dockWidth
        val tabsPlaceable = measurables[2].measure(Constraints(maxWidth = dockWidth.roundToInt()))

        with(state) {
            val foot = constraints.maxHeight - bottomInset.toPx() - bottomPx() + slidePx()
            val top = topPx()
            val songWidth = songHalfPx(dockWidth) * 2f
            val body = measurables[0].measure(
                Constraints.fixed(max(tabsWidthPx, songWidth).roundToInt(), top.roundToInt())
            )
            val snow = measurables[1].measure(
                Constraints.fixed(songWidth.roundToInt(), min(top, SONG_SIZE.toPx()).roundToInt())
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                val middle = start + area / 2f
                body.placeRelative((middle - body.width / 2f).roundToInt(), (foot - top).roundToInt())
                snow.placeRelative((middle - snow.width / 2f).roundToInt(), (foot - top).roundToInt())
                tabsPlaceable.placeRelativeWithLayer(
                    (middle - tabsPlaceable.width / 2f).roundToInt(),
                    (foot - tabsPlaceable.height).roundToInt(),
                ) {
                    alpha = (1f - expand * 4f).coerceIn(0f, 1f) * (1f - apart.value.coerceIn(0f, 1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DockTabs(
    state: HomeDockState,
    tabs: List<HomeNavTab>,
    selectedTab: Int,
    labels: NavTabLabels,
    onAccent: Boolean,
    folded: Boolean,
    interactive: Boolean,
    scrub: NavBarScrubState,
    onSelect: (Int) -> Unit,
    onUnfold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unfoldLabel = stringResource(R.string.cd_dock_show_tabs)
    val openTab = scrub.hoveredTab ?: selectedTab
    val openIndex = tabs.indexOfFirst { it.id == openTab }
    val currentTabs by rememberUpdatedState(tabs)
    LaunchedEffect(state, openTab) { state.flowTo(openTab, currentTabs) }
    val blobIndex = state.blobIndex(tabs, openIndex)
    val blobColor by animateColorAsState(
        targetValue = if (onAccent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        animationSpec = tween(durationMillis = 200),
        label = "dockBlob"
    )
    val islandShape = MaterialShapes.Cookie9Sided.toShape()
    Layout(
        modifier = modifier
            .drawBehind {
                val shown = (1f - state.fold.value / 0.4f).coerceIn(0f, 1f)
                if (shown <= 0f || state.blobRest <= 0f) return@drawBehind
                // Longer means thinner, as if there were only so much of it.
                val stretch = ((state.blobRight - state.blobLeft) / state.blobRest - 1f).coerceIn(0f, 1.5f)
                val blobHeight = TAB_SIZE.toPx() * (1f - 0.22f * stretch) * lerp(0.6f, 1f, shown)
                val blobWidth = (state.blobRight - state.blobLeft).coerceAtLeast(blobHeight * 0.7f)
                val middle = size.width / 2f + (state.blobLeft + state.blobRight) / 2f + with(state) { leanPx() }
                val centre = lerp(8.dp.toPx(), 4.dp.toPx(), state.spread()) + TAB_SIZE.toPx() / 2f
                drawRoundRect(
                    color = blobColor,
                    topLeft = Offset(middle - blobWidth / 2f, centre - blobHeight / 2f),
                    size = Size(blobWidth, blobHeight),
                    cornerRadius = CornerRadius(min(blobWidth, blobHeight) / 2f),
                    alpha = shown,
                )
            }
            // Taps between the tabs stop here instead of reaching the page.
            .then(if (interactive) Modifier.pointerInput(Unit) {} else Modifier)
            .then(if (interactive && !folded) Modifier.navBarScrub(scrub) else Modifier),
        content = {
            tabs.forEach { tab ->
                val selected = openTab == tab.id
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val padding by animateDpAsState(
                    // A held tab swells and nudges its neighbours along, as
                    // the buttons of a Material group do.
                    targetValue = (if (selected && !folded) 20.dp else 12.dp) + (if (pressed && !folded) 6.dp else 0.dp),
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "dockTabPadding"
                )
                val container by animateColorAsState(
                    // Out in the bar the highlight is drawn behind them all. In
                    // the island it is a tint: play is the one filled control.
                    targetValue = when {
                        !selected || !folded -> Color.Transparent
                        onAccent -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    },
                    animationSpec = tween(durationMillis = 200),
                    label = "dockTabContainer"
                )
                val content by animateColorAsState(
                    targetValue = when {
                        selected && onAccent && !folded -> MaterialTheme.colorScheme.onPrimary
                        (selected && !folded) || onAccent -> MaterialTheme.colorScheme.onPrimaryContainer
                        selected -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(durationMillis = 200),
                    label = "dockTabContent"
                )
                Surface(
                    selected = selected,
                    onClick = { if (folded) onUnfold() else onSelect(tab.id) },
                    enabled = interactive && (selected || !folded),
                    shape = if (folded && selected) islandShape else CircleShape,
                    color = container,
                    contentColor = content,
                    interactionSource = interaction,
                    modifier = Modifier
                        .height(TAB_SIZE)
                        .navBarScrubItem(scrub, tab.id)
                        // Melted into the open one: nothing left to announce.
                        .then(if (folded && !selected) Modifier.clearAndSetSemantics {} else Modifier)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = padding)
                            .animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = if (folded && selected) unfoldLabel else tab.label,
                            modifier = Modifier.size(24.dp)
                        )
                        AnimatedVisibility(
                            visible = !folded && when (labels) {
                                NavTabLabels.ALWAYS -> true
                                NavTabLabels.NEVER -> false
                                else -> selected
                            },
                            enter = fadeIn() + expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()),
                            exit = fadeOut() + shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec())
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val items = measurables.map { it.measure(Constraints(maxHeight = TAB_SIZE.roundToPx())) }
        val alone = min(items.sumOf { it.width } + 16.dp.roundToPx(), constraints.maxWidth)
        state.tabsWidthPx = alone.toFloat()
        val spread = state.spread()
        val height = with(state) { tabsHeightPx() }.roundToInt()
        val fold = state.fold.value
        // Out where they hang, then in again at the start of the song's row: a
        // tab sliding there would cross open page on the way.
        val inRow = fold > 0.5f
        val width = if (inRow) {
            with(state) { songHalfPx(constraints.maxWidth.toFloat()) * 2f }.roundToInt()
        } else {
            alone
        }

        layout(width, height) {
            var x = (width - alone) / 2f + 8.dp.toPx()
            val y = lerp(8.dp.toPx(), 4.dp.toPx(), spread)
            // Rides down with the song's pill, centred in its round end.
            val rowY = height - TABS_DECK.toPx() * (1f - fold) - (SONG_SIZE.toPx() + TAB_SIZE.toPx()) / 2f
            val lean = with(state) { leanPx() }
            items.forEachIndexed { index, item ->
                if (index == blobIndex && !inRow) {
                    state.placeBlob(x - width / 2f, x + item.width - width / 2f)
                }
                val open = index == openIndex
                val itemX = if (inRow && open) (SONG_SIZE.toPx() - item.width) / 2f else x + lean
                item.placeRelativeWithLayer(itemX.roundToInt(), (if (inRow && open) rowY else y).roundToInt()) {
                    val shown = when {
                        !inRow -> 1f - fold / 0.4f
                        open -> (fold - 0.5f) / 0.4f
                        else -> 0f
                    }.coerceIn(0f, 1f)
                    alpha = shown
                    scaleX = lerp(0.6f, 1f, shown)
                    scaleY = scaleX
                    // Rolls into the island.
                    rotationZ = if (inRow && open) lerp(-120f, 0f, shown) else 0f
                }
                x += item.width
            }
        }
    }
}

/** A quarter circle as a cubic. */
private const val ARC = 0.5523f

/**
 * The song's deck on the tabs' deck as one outline, centred in [size], with a
 * curve in the corner where the narrower one meets the wider. Either can be
 * the narrower: the song is while it is a drop, the tabs are once it has
 * spread. The curve is [neck] each way at rest. [lean] moves the tabs' deck
 * sideways, and the curve it leaves stretches while the one it meets is
 * squashed. At equal widths, or with one of them gone, it is a rounded rectangle.
 */
private fun dockPath(
    path: Path,
    size: Size,
    songHalf: Float,
    songHeight: Float,
    tabsHalf: Float,
    tabsHeight: Float,
    neck: Float,
    lean: Float,
) {
    path.rewind()
    val height = size.height
    val hanging = songHalf > tabsHalf
    val wideHalf = max(songHalf, tabsHalf)
    val narrowHalf = min(songHalf, tabsHalf).coerceAtLeast(0f)
    // The wide deck's height, and how far the narrow one stands out of it.
    val wide = min(if (hanging) songHeight else tabsHeight, height)
    val out = height - wide
    val step = wideHalf - narrowHalf
    val middle = size.width / 2f
    // Whichever deck is the tabs' is the one that swings.
    val narrowMiddle = if (hanging) middle + lean else middle
    val wideMiddle = if (hanging) middle else middle + lean
    if (out < 0.5f || step < 0.5f) {
        val radius = min(min(songHeight, tabsHeight) / 2f, height / 2f).let { if (out < 0.5f) height / 2f else it }
        path.addRoundRect(
            RoundRect(wideMiddle - wideHalf, 0f, wideMiddle + wideHalf, height, CornerRadius(min(radius, wideHalf)))
        )
        return
    }
    val foot = min(wide / 2f, wideHalf)
    val capX = min((if (hanging) tabsHeight else songHeight) / 2f, narrowHalf)

    // Worked out with the narrow deck on top, and turned over when it hangs.
    fun y(value: Float) = if (hanging) height - value else value
    fun arc(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        path.cubicTo(x1, y(y1), x2, y(y2), x3, y(y3))
    fun line(x: Float, to: Float) = path.lineTo(x, y(to))
    val k = 1f - ARC

    path.moveTo(narrowMiddle - narrowHalf + capX, y(0f))
    for (side in intArrayOf(1, -1)) {
        fun narrow(inset: Float) = narrowMiddle + side * (narrowHalf - inset)
        fun wideAt(inset: Float) = wideMiddle + side * (wideHalf - inset)
        val ledge = (step + side * (wideMiddle - narrowMiddle)).coerceAtLeast(0f)
        val shoulder = min(foot, max(ledge - neck, ledge / 2f))
        val curve = (neck + side * (wideMiddle - narrowMiddle) * 1.3f).coerceAtLeast(neck * 0.3f)
        val filletX = min(curve, ledge - shoulder)
        val filletY = min(curve, out * 0.6f)
        val capY = min(capX, out - filletY)
        if (side == 1) {
            line(narrow(capX), 0f)
            arc(narrow(capX * k), 0f, narrow(0f), capY * k, narrow(0f), capY)
            line(narrow(0f), out - filletY)
            arc(narrow(0f), out - filletY * k, narrow(-filletX * k), out, narrow(-filletX), out)
            line(wideAt(shoulder), out)
            arc(wideAt(shoulder * k), out, wideAt(0f), out + shoulder * k, wideAt(0f), out + shoulder)
            line(wideAt(0f), height - foot)
            arc(wideAt(0f), height - foot * k, wideAt(foot * k), height, wideAt(foot), height)
        } else {
            line(wideAt(foot), height)
            arc(wideAt(foot * k), height, wideAt(0f), height - foot * k, wideAt(0f), height - foot)
            line(wideAt(0f), out + shoulder)
            arc(wideAt(0f), out + shoulder * k, wideAt(shoulder * k), out, wideAt(shoulder), out)
            line(narrow(-filletX), out)
            arc(narrow(-filletX * k), out, narrow(0f), out - filletY * k, narrow(0f), out - filletY)
            line(narrow(0f), capY)
            arc(narrow(0f), capY * k, narrow(capX * k), 0f, narrow(capX), 0f)
        }
    }
    path.close()
}
