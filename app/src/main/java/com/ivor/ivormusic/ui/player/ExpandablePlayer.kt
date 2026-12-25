package com.ivor.ivormusic.ui.player

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.ui.festive.snowLedgePart
import com.ivor.ivormusic.ui.components.MiniPlayerContent
import com.ivor.ivormusic.ui.components.miniSkipGesture
import com.ivor.ivormusic.ui.components.PLAYER_CONTAINER_SPRING
import com.ivor.ivormusic.ui.components.containerBackdropAlpha
import com.ivor.ivormusic.ui.components.containerFullAlpha
import com.ivor.ivormusic.ui.components.containerMiniAlpha
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * How far a back gesture shrinks the expanded player before it is released.
 *
 * Not all the way to the mini pill: a preview that arrives at the destination
 * has stopped being a preview, and there would be nothing left for releasing
 * to do.
 */
private const val PLAYER_BACK_PEEK = 0.72f

/**
 * A container that expands from a MiniPlayer (floating pill) to a Full Screen Player.
 * Uses a single animated progress value to drive all property interpolations for optimal performance.
 * Leverages Material Physics motion scheme for smooth, interruptible animations.
 * 
 * Swipe gestures:
 * - Swipe UP on mini player: Expand to full player
 * - Swipe DOWN on mini player: Dismiss/clear player
 * - Swipe LEFT/RIGHT on mini player: the pill stays put and the song inside it
 *   moves to the next or previous one in the play order (MiniSkipCarousel)
 * - Swipe DOWN on full player: Collapse to mini player
 */
/** The collapsed pill as a bubble: its 52dp artwork slot and the 8dp round it. */
private val MINI_BUBBLE_SIZE = 68.dp

/** The share of the expansion over which a bubble widens back into the pill. */
private const val MINI_BUBBLE_RELEASE = 0.2f

/** A rounded rectangle whose radius is never more than half its own smaller side. */
private class CappedRoundedShape(private val radius: androidx.compose.ui.unit.Dp) :
    androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val capped = minOf(with(density) { radius.toPx() }, size.minDimension / 2f)
        return androidx.compose.ui.graphics.Outline.Rounded(
            androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                androidx.compose.ui.geometry.CornerRadius(capped)
            )
        )
    }

    override fun equals(other: Any?): Boolean = other is CappedRoundedShape && other.radius == radius
    override fun hashCode(): Int = radius.hashCode()
}

/**
 * The collapsed pill's place inside the joined navigation bar (`HomeDock`),
 * which owns every value here. All of them are read in layout and draw.
 */
class MiniPlayerDock(
    /** What the pill keeps from each side of the page. */
    val sideMargin: androidx.compose.ui.unit.Dp,
    /** What the folded bar's tab takes from the pill's start, in pixels. */
    val startCutPx: () -> Float,
    /** What the folded bar takes from the pill's end as it closes to the middle, in pixels. */
    val endCutPx: () -> Float,
    /** The title's opacity: gone in the folded bar, except to name a new song. */
    val titleAlpha: () -> Float,
    /** The opacity of what only the open bar shows: the progress fill. */
    val openAlpha: () -> Float,
    /** 0 is a round drop holding the cover, 1 the full pill. */
    val spread: () -> Float,
    /** The drop's size as it leaves the tabs, up to 1. */
    val scale: () -> Float,
    /** Told how far the player has opened, 0 to 1, on every frame it moves. */
    val onExpandFraction: (Float) -> Unit,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpandablePlayer(
    isExpanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playWhenReady: Boolean,
    progress: Float,
    duration: Long,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    viewModel: PlayerViewModel,
    ambientBackground: Boolean = true,
    artworkColors: Boolean = false,
    playerStyle: PlayerStyle = PlayerStyle.EDITORIAL,
    onPlayerStyleChange: (PlayerStyle) -> Unit = {},
    collapsedBottomSpacing: androidx.compose.ui.unit.Dp = 100.dp,
    /**
     * How far to slide the collapsed pill down, in pixels, so it follows the
     * navigation toolbar as that scrolls away. A lambda because it changes on
     * every scroll frame and is read during layout - taking a value here would
     * recompose the whole player instead.
     */
    collapsedFollowOffsetPx: () -> Float = { 0f },
    /**
     * How far the collapsed pill has shrunk into a bubble at its bottom end
     * corner: 0 is the full pill, 1 is a circle holding only the cover. It
     * follows the page's scroll, so like the offset above it is a lambda
     * read in the layout and draw phases, never in composition.
     */
    collapsedBubbleFraction: () -> Float = { 0f },
    /**
     * Where the page the pill floats over begins and ends: a navigation rail
     * on the start edge, and a phone on its side's cutout or system bar. The
     * pill centres between them, and the expanded player still fills the
     * whole window.
     */
    collapsedStartInset: androidx.compose.ui.unit.Dp = 0.dp,
    collapsedEndInset: androidx.compose.ui.unit.Dp = 0.dp,
    /** The widest the collapsed pill may grow; unspecified is the full page. */
    collapsedMaxWidth: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified,
    /** Set while the pill sits in the joined navigation bar, null on its own. */
    dock: MiniPlayerDock? = null,
    /** The joined bar is folded, so the pill keeps a single button. */
    dockFolded: Boolean = false,
    onArtistClick: (String) -> Unit = {},
    /** Hand the playing song to the video player; null where there is none. */
    onWatchAsVideo: (() -> Unit)? = null,
    onAlbumClick: (String) -> Unit = {},
    onOpenAlbum: (com.ivor.ivormusic.data.PlaylistDisplayItem) -> Unit = {},
    /** The song's name was held: open the menu a held song row opens. */
    onSongLongPress: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentSong == null) return

    // Long-pressing the artwork in any style summons the style wheel; it
    // lives here, above whichever style is active, so the player can morph
    // live underneath it. The controller streams the hold-drag-release
    // gesture from the artwork into the wheel.
    val styleWheel = rememberPlayerStyleWheelController()
    // The session outlives a pause so the artwork freezes on its last frame
    // instead of dropping back to the still cover; the loop's own play state
    // follows isPlaying through LocalMotionArtworkPlaying.
    val motionArtworkSession = rememberMotionArtworkSession(
        song = currentSong,
        active = isExpanded && !styleWheel.isOpen
    )
    // Provided here rather than per style, so every style's progress bar reaches the measured
    // waveform through one wiring instead of eight that can each be forgotten. The scrub
    // interaction travels the same way: each style's transparent Slider still owns the gesture
    // and publishes it here, which is what the visual under it reads to bloom its thumb.
    val playerWaveform = rememberPlayerWaveform(currentSong?.id)
    val scrubInteraction = remember { MutableInteractionSource() }
    // Where a scrub started, shared by the same route: each style's Slider snaps its drag
    // through it and the bar under it draws the marker.
    val scrubReturnPoint = remember { ScrubReturnPoint() }
    // The user's playback rate, for the same reason and by the same route: a bar
    // that interpolates between samples has to know how fast the clock is
    // running. It changes only when somebody moves the speed slider.
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    // The Audio quality sheet, opened from the pill in any style.
    var showAudioQuality by remember { mutableStateOf(false) }
    val openAudioQuality = remember { { showAudioQuality = true } }
    LaunchedEffect(isExpanded) {
        if (!isExpanded) styleWheel.dismiss()
    }

    // The player overlays the NavHost rather than navigating away from it, so
    // a search field underneath keeps input focus and its keyboard stays up.
    // The window is laid out around that keyboard, so the expanded player was
    // squeezed into the space above it: an oval cover, the title over the
    // controls. Drop the focus and the keyboard as the player opens, the way
    // VideoPlayerOverlay already does; clearing focus too keeps the field from
    // calling the keyboard back when the app returns from the background.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // Keep the screen awake while the expanded player is open and playing,
    // mirroring the video overlay's hold. Collapsed playback deliberately
    // holds nothing: audio in the mini pill is meant to survive screen-off.
    //
    // Only the hold this effect took is released: opening the paused player
    // over a playing video mini bar (or vice versa) must not clear the other
    // player's hold, and a cleared queue disposes this without touching it.
    val context = LocalContext.current
    DisposableEffect(isExpanded, isPlaying) {
        val holding = isExpanded && isPlaying
        val window = (context as? android.app.Activity)?.window
        if (holding) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (holding) {
                window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // Configuration.screenHeightDp/screenWidthDp exclude the status and
    // navigation bars on older Android releases even though enableEdgeToEdge
    // makes our Compose container cover them. A bottom-aligned surface with
    // that shorter height therefore leaves both inset heights exposed at the
    // top on Android 11/12. The window container is the space this overlay
    // actually has to fill.
    //
    // Both axes come from it, not just the height: the width is how far the
    // dismiss gesture throws the collapsed pill, and in landscape (or on a
    // device that keeps its bar on the side) it is short by the same inset.
    // VideoPlayerOverlay solves the same problem with BoxWithConstraints; here
    // the measurement is needed above the layout that would provide it.
    val windowSize = com.ivor.ivormusic.ui.theme.windowDpSize()
    val screenHeight = windowSize.height
    val screenWidth = windowSize.width
    // What the expanded player does with a window that is not a phone held
    // upright: the style as ever, the style beside a companion panel, or one
    // shared landscape layout. See AdaptivePlayer.kt.
    val playerFrame = playerFrameFor(com.ivor.ivormusic.ui.theme.currentWindowLayout())
    val density = LocalDensity.current
    val bottomWindowInsets = WindowInsets.navigationBars
    val bottomInset = with(density) { bottomWindowInsets.getBottom(this).toDp() }
    
    // Single animated progress (0f = collapsed, 1f = expanded), settling on
    // the spring the video player's container transform shares with this one
    // (PlayerContainerTransform.kt). Its overshoot is far below a pixel, so
    // the coerce below is a guard rather than something the eye ever sees
    // working.
    //
    // An Animatable rather than animateFloatAsState so a back gesture can
    // scrub it and an interrupted transition continues from its current value.
    val expandSpec = PLAYER_CONTAINER_SPRING
    val expand = remember { Animatable(if (isExpanded) 1f else 0f) }
    LaunchedEffect(isExpanded) {
        expand.animateTo(if (isExpanded) 1f else 0f, expandSpec)
    }
    val expandProgress = expand.value.coerceIn(0f, 1f)
    // After composition and before layout, so the bar round the pill is laid
    // out from the same frame's value.
    androidx.compose.runtime.SideEffect { dock?.onExpandFraction?.invoke(expandProgress) }
    androidx.compose.runtime.DisposableEffect(dock) {
        onDispose { dock?.onExpandFraction?.invoke(0f) }
    }

    /**
     * Back on the expanded player previews the collapse it is going to do.
     *
     * This surface is the easy case, and the reason is [expandProgress]: the
     * player is already one value from mini pill to full screen, with every
     * height, padding, corner and alpha derived from it, so a preview is that
     * value scrubbed rather than a new animation invented alongside it. What
     * the finger reveals is the real destination, because there is no
     * separate "leaving" state to draw.
     *
     * It also replaces eight identical `BackHandler(enabled = true) {
     * onCollapse() }` blocks, one per player style. Back handlers resolve most
     * recent first, so eight children each claiming the gesture made which one
     * answered a question about composition order. One handler on the
     * container is both fewer lines and better defined.
     */
    val playerScope = rememberCoroutineScope()
    // The queue is a place inside the player, so back from it returns to the
    // player rather than collapsing it. The queue's own BackHandler is
    // declared after the collapse handler, so it is registered later on first
    // composition and answers whenever it is enabled; the collapse handler
    // also stands down while the queue is open, so neither depends on that.
    val queueOpen = remember { mutableStateOf(false) }
    // The lyrics likewise: back from them returns to the cover. The queue
    // closes first when both are open, being the one drawn on top.
    val lyricsOpen = remember { mutableStateOf(false) }
    // On a stage both live in the panel beside the style, so nothing is left
    // open inside it for back to close: a window that becomes one with the
    // queue or lyrics up turns the panel to them instead.
    val stagePane = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(CompanionPane.UP_NEXT) }
    val stageQueueOpen = remember { StagePaneOpener { stagePane.value = CompanionPane.UP_NEXT } }
    val stageLyricsOpen = remember { StagePaneOpener { stagePane.value = CompanionPane.LYRICS } }
    val onStage = playerFrame.kind == PlayerFrameKind.STAGE
    LaunchedEffect(onStage) {
        if (onStage) {
            if (queueOpen.value) stagePane.value = CompanionPane.UP_NEXT
            else if (lyricsOpen.value) stagePane.value = CompanionPane.LYRICS
            queueOpen.value = false
            lyricsOpen.value = false
        }
    }
    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            queueOpen.value = false
            lyricsOpen.value = false
        }
    }
    PredictiveBackHandler(enabled = isExpanded && !queueOpen.value && !lyricsOpen.value) { events ->
        try {
            events.collect { event ->
                expand.snapTo(
                    androidx.compose.ui.util.lerp(1f, PLAYER_BACK_PEEK, event.progress.coerceIn(0f, 1f))
                )
            }
            // Committed. LaunchedEffect(isExpanded) carries it the rest of the
            // way down from wherever the finger left it.
            onExpandChange(false)
        } catch (cancelled: CancellationException) {
            // Launched from the player's own scope: the coroutine this runs in
            // is the one being cancelled, so a spring started here would never
            // move and the player would sit shrunken.
            playerScope.launch { expand.animateTo(1f, expandSpec) }
        }
    }
    androidx.activity.compose.BackHandler(enabled = isExpanded && (queueOpen.value || lyricsOpen.value)) {
        if (queueOpen.value) queueOpen.value = false else lyricsOpen.value = false
    }


    // Derive all properties from the single progress value
    // The bubble's own size, so closing into it only ever changes the width.
    val collapsedHeight = MINI_BUBBLE_SIZE
    val collapsedWidthPadding = dock?.sideMargin ?: 16.dp
    // The pill's resting width and where it starts, inside the page area. A
    // cap only ever narrows it, and the leftover is split either side so the
    // pill centres over the page rather than hugging the rail.
    val collapsedPageWidth = (screenWidth - collapsedStartInset - collapsedEndInset)
        .coerceAtLeast(0.dp)
    val collapsedPillWidth = (collapsedPageWidth - collapsedWidthPadding * 2)
        .let { if (collapsedMaxWidth.isSpecified) it.coerceAtMost(collapsedMaxWidth) else it }
        .coerceAtLeast(0.dp)
    val collapsedStartPadding = collapsedStartInset + (collapsedPageWidth - collapsedPillWidth) / 2
    val collapsedEndPadding = (screenWidth - collapsedStartPadding - collapsedPillWidth)
        .coerceAtLeast(0.dp)
    val collapsedBottomPadding = collapsedBottomSpacing + bottomInset
    // Exactly half the collapsed height: a radius larger than that (the old
    // 50.dp) is illegal for the shape and rendered visibly distorted corners.
    // It also now matches MiniPlayerContent's inner 50% pill, so the ripple
    // and the container clip along the same outline.
    val collapsedCornerRadius = collapsedHeight / 2
    // The bubble is the pill's own artwork slot and the 8dp round it, so the
    // cover the pill was showing is the cover the bubble shows: nothing is
    // swapped, the pill just closes round it.
    val bubbleSizePx = with(density) { MINI_BUBBLE_SIZE.toPx() }
    // Opening the player from the bubble widens it back to the pill over the
    // first part of the expansion, so the container transform starts from the
    // shape it has always started from.
    val bubbleFraction: () -> Float = {
        collapsedBubbleFraction().coerceIn(0f, 1f) *
            (1f - (expandProgress / MINI_BUBBLE_RELEASE).coerceIn(0f, 1f))
    }

    val expandedHeight = screenHeight
    val expandedWidthPadding = 0.dp
    val expandedBottomPadding = 0.dp
    val expandedCornerRadius = 0.dp

    // Interpolated values based on progress
    val height = lerp(collapsedHeight, expandedHeight, expandProgress)
    val startPadding = lerp(collapsedStartPadding, expandedWidthPadding, expandProgress)
    val endPadding = lerp(collapsedEndPadding, expandedWidthPadding, expandProgress)
    val bottomPadding = lerp(collapsedBottomPadding, expandedBottomPadding, expandProgress)
    val cornerRadius = lerp(collapsedCornerRadius, expandedCornerRadius, expandProgress)
        .coerceAtMost(height / 2)

    // The user's choices for the pill, read through its own preferences: the
    // flow follows the stored value, so a change in Settings reaches it at once.
    val miniCustomization by remember(context) {
        com.ivor.ivormusic.data.ThemePreferences(context)
    }.miniPlayerCustomization.collectAsState()

    // Collapsed shows surface, expanded shows transparent - but opaque until
    // the content inside is solid; see containerBackdropAlpha for why.
    // The pill is the accent container by default, not a grey: it carries the
    // palette (the album's, when album colours are on) and never competes with
    // the page tone it floats over. A neutral pill is the user's choice. It
    // hands over to the player's own surface over the first part of the
    // expansion.
    val containerColor = androidx.compose.ui.graphics.lerp(
        if (miniCustomization.color == com.ivor.ivormusic.data.MiniPlayerColor.NEUTRAL) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        MaterialTheme.colorScheme.surfaceContainerHigh,
        (expandProgress / 0.3f).coerceIn(0f, 1f)
    ).copy(alpha = containerBackdropAlpha(expandProgress))

    // Swipe Logic for expand/collapse (vertical)
    var verticalDragOffset by remember { mutableFloatStateOf(0f) }
    val verticalSwipeThreshold = -50f
    // Swipe up on the expanded player opens the options sheet. Longer than
    // the collapse swipe, so a slightly upward flick does not open it.
    val optionsSwipeThreshold = with(density) { 80.dp.toPx() }
    val nowPlayingOptionsOpen = remember { mutableStateOf(false) }
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    LaunchedEffect(isExpanded) { if (!isExpanded) nowPlayingOptionsOpen.value = false }
    
    // The collapsed pill's gestures, the same set the video bar answers to:
    // up expands, down dismisses, and sideways moves the song inside the pill
    // while the pill itself stays put. Sideways used to be the dismiss, and the
    // two bars disagreed about it; a sideways swipe on something showing a
    // song reads as "another song", the way it does on the artwork of every
    // expanded style.
    //
    // The downward drag is a plain state while the finger is on the pill and
    // an Animatable only for the release, as the video bar does: retargeting an
    // Animatable on every drag delta lags behind the finger on slower devices.
    var miniDragY by remember { mutableFloatStateOf(0f) }
    var isMiniDraggingY by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    val miniSettleY = remember { Animatable(0f) }
    val miniDismissThresholdPx = with(density) { 56.dp.toPx() }
    val miniFlingVelocityPx = with(density) { 700.dp.toPx() }
    val miniOffsetY: () -> Float = { if (isMiniDraggingY) miniDragY else miniSettleY.value }
    val miniOffsetSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    // The songs either side of this one in the order they will play - the
    // play order, not the queue as added, so a shuffled queue peeks at what
    // actually comes next. A swipe jumps to that exact occurrence rather than
    // sending "previous", which past three seconds restarts the song instead.
    val playOrder by viewModel.currentQueue.collectAsState()
    val currentQueueItemId by viewModel.currentQueueItemId.collectAsState()
    val queuePosition = playOrder.indexOfFirst { it.id == currentQueueItemId }
    val previousItem = if (queuePosition > 0) playOrder[queuePosition - 1] else null
    val nextItem = if (queuePosition >= 0) playOrder.getOrNull(queuePosition + 1) else null
    // Keyed on the song the pill draws, not the queue occurrence: the
    // occurrence id can move a moment before the song does, and snapping back
    // on it drew the outgoing song again for a frame after the swipe.
    val miniSkip = com.ivor.ivormusic.ui.components.rememberMiniSkipState(
        contentKey = currentSong.id,
        nextKey = nextItem?.song?.id,
        previousKey = previousItem?.song?.id,
        onNext = { nextItem?.let { viewModel.skipToQueueItem(it.id) } },
        onPrevious = { previousItem?.let { viewModel.skipToQueueItem(it.id) } },
    )

    // Festive snow settles along the pill's top and slides off its round
    // ends; the pill hides the page's snow behind it.
    val pillShape = CappedRoundedShape(cornerRadius.coerceAtLeast(0.dp))
    val pillSnow = com.ivor.ivormusic.ui.festive.rememberSnowLedge(
        shape = pillShape,
        layer = com.ivor.ivormusic.ui.festive.SnowLayer.CHROME,
        occludes = true,
    )

    // Container
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .padding(bottom = bottomPadding.coerceAtLeast(0.dp))
                .padding(
                    start = startPadding.coerceAtLeast(0.dp),
                    end = endPadding.coerceAtLeast(0.dp)
                )
                // The follow fades out as the player expands: a fullscreen
                // player has no navigation bar to sit above.
                .offset {
                    IntOffset(
                        0,
                        (collapsedFollowOffsetPx() * (1f - expandProgress) + miniOffsetY()).roundToInt()
                    )
                }
                .graphicsLayer {
                    // Fades with the downward pull, at most halfway until the
                    // release commits, then all the way as it leaves.
                    val fadeLimit = if (isDismissing) 1f else 0.5f
                    alpha = 1f - (miniOffsetY().coerceAtLeast(0f) / (miniDismissThresholdPx * 2f))
                        .coerceIn(0f, fadeLimit)
                    if (dock != null) {
                        // A drop on its way out of the tabs, or back in.
                        val drop = dock.scale()
                        scaleX = drop
                        scaleY = drop
                        alpha *= ((drop - 0.15f) * 5f).coerceIn(0f, 1f)
                    }
                }
                .fillMaxWidth()
                .height(height.coerceAtLeast(0.dp))
                // The pill closes toward its bottom end corner. Sized here,
                // in layout, because the fraction moves on every scroll
                // frame; everything below this line (the gestures, the
                // click, the surface itself) takes the smaller bounds.
                .layout { measurable, constraints ->
                    val fraction = bubbleFraction()
                    // In the joined bar the pill gives up its start to the
                    // folded tab, and is a drop in the middle as it arrives.
                    val endCut = (dock?.endCutPx?.invoke() ?: 0f) * (1f - expandProgress)
                    val cut = (dock?.startCutPx?.invoke() ?: 0f) * (1f - expandProgress) + endCut
                    val narrowing = if (dock == null) 0f else {
                        ((constraints.maxWidth - cut - bubbleSizePx) * (1f - dock.spread()))
                            .coerceAtLeast(0f)
                    }
                    val width = androidx.compose.ui.util.lerp(
                        constraints.maxWidth - cut - narrowing, bubbleSizePx, fraction
                    ).roundToInt().coerceIn(0, constraints.maxWidth)
                    val height = androidx.compose.ui.util.lerp(
                        constraints.maxHeight.toFloat(), bubbleSizePx, fraction
                    ).roundToInt().coerceAtMost(constraints.maxHeight)
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(
                            constraints.maxWidth - width - (endCut + narrowing / 2f).roundToInt(),
                            constraints.maxHeight - height
                        )
                    }
                }
                // The bar round it holds the snow for both.
                .snowLedgePart(if (dock == null) pillSnow else null)
                .pointerInput(isExpanded) {
                    if (isExpanded) {
                        // Expanded: Only handle vertical drag for collapse
                        detectVerticalDragGestures(
                            onDragStart = { verticalDragOffset = 0f },
                            onDragEnd = {
                                if (verticalDragOffset > -verticalSwipeThreshold) {
                                    onExpandChange(false)
                                } else if (verticalDragOffset < -optionsSwipeThreshold &&
                                    !nowPlayingOptionsOpen.value
                                ) {
                                    haptics.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureEnd
                                    )
                                    nowPlayingOptionsOpen.value = true
                                }
                                verticalDragOffset = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                verticalDragOffset += dragAmount
                            }
                        )
                    }
                }
                // Collapsed: sideways moves the song inside the pill.
                .miniSkipGesture(miniSkip, enabled = !isExpanded && miniCustomization.swipeToSkip)
                .pointerInput(
                    isExpanded, miniDismissThresholdPx, miniFlingVelocityPx,
                    miniCustomization.swipeToDismiss, dock
                ) {
                    if (!isExpanded) {
                        // With the dismiss turned off the pill does not follow
                        // the finger down either: a pull that can end nowhere
                        // should not start.
                        val canDismiss = miniCustomization.swipeToDismiss
                        // Collapsed: up expands, down dismisses. Only the
                        // downward pull moves the pill: an expansion is its own
                        // animation, so following the finger up would promise
                        // a movement that never continues.
                        val velocityTracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                        var thresholdFeedbackSent = false
                        val settleHome: () -> Unit = {
                            val released = miniDragY
                            playerScope.launch {
                                miniSettleY.snapTo(released)
                                isMiniDraggingY = false
                                miniSettleY.animateTo(0f, miniOffsetSpec)
                            }
                        }
                        detectVerticalDragGestures(
                            onDragStart = {
                                verticalDragOffset = 0f
                                thresholdFeedbackSent = false
                                velocityTracker.resetTracking()
                                miniDragY = 0f
                                isMiniDraggingY = true
                                playerScope.launch { miniSettleY.stop() }
                            },
                            onDragEnd = {
                                val velocityY = velocityTracker.calculateVelocity().y
                                val travel = verticalDragOffset
                                val dismiss = canDismiss && (
                                    travel > miniDismissThresholdPx ||
                                        (travel > 0f && velocityY > miniFlingVelocityPx)
                                    )
                                when {
                                    travel < verticalSwipeThreshold -> {
                                        settleHome()
                                        onExpandChange(true)
                                    }
                                    // In the joined bar the song goes back
                                    // into the tabs the way it came out.
                                    dismiss && dock != null -> {
                                        if (!thresholdFeedbackSent) haptics.confirm()
                                        settleHome()
                                        viewModel.clearPlayer()
                                    }
                                    dismiss -> {
                                        if (!thresholdFeedbackSent) haptics.confirm()
                                        isDismissing = true
                                        val released = miniDragY
                                        playerScope.launch {
                                            miniSettleY.snapTo(released)
                                            isMiniDraggingY = false
                                            // Below the screen's edge from wherever it is.
                                            miniSettleY.animateTo(
                                                with(density) { (collapsedHeight + collapsedBottomPadding).toPx() } +
                                                    miniDismissThresholdPx,
                                                miniOffsetSpec
                                            )
                                            viewModel.clearPlayer()
                                            isDismissing = false
                                            miniDragY = 0f
                                            miniSettleY.snapTo(0f)
                                        }
                                    }
                                    else -> settleHome()
                                }
                                verticalDragOffset = 0f
                            },
                            onDragCancel = {
                                verticalDragOffset = 0f
                                settleHome()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                verticalDragOffset += dragAmount
                                // Deltas, not pointer positions: the pill moves
                                // under the finger, so positions relative to it
                                // under-report the speed.
                                velocityTracker.addPosition(
                                    change.uptimeMillis,
                                    androidx.compose.ui.geometry.Offset(0f, verticalDragOffset)
                                )
                                // Held back in the joined bar, whose tabs are
                                // right under it.
                                val give = if (dock == null) 1f else 0.35f
                                miniDragY = if (canDismiss) verticalDragOffset.coerceAtLeast(0f) * give else 0f
                                // Only the dismiss edge ticks, and it re-arms if
                                // the finger comes back inside it.
                                val crossed = canDismiss && verticalDragOffset >= miniDismissThresholdPx
                                if (crossed && !thresholdFeedbackSent) {
                                    thresholdFeedbackSent = true
                                    haptics.threshold()
                                } else if (!crossed) {
                                    thresholdFeedbackSent = false
                                }
                            }
                        )
                    }
                }
                .clickable(enabled = !isExpanded) { onExpandChange(true) },
            // Capped to half the surface's own size, whatever that is this
            // frame: the same radius is a pill at full width and a circle
            // as a bubble, and is never larger than the shape allows.
            shape = pillShape,
            // No drop shadow: the pill stands off the page by its container
            // tone alone. A shadow under it read as cheap, and under the
            // bubble as a smudge. [judgement October 2026]
            color = containerColor
        ) {
            // Both layers are positioned in a Box sized to the current (animating)
            // Surface height, which the Surface shape clips. The expanded content
            // is given a FIXED full-screen height so it is measured exactly once —
            // the growing Surface merely reveals/clips it instead of forcing the
            // whole now-playing screen (and its ambient shader) to re-lay-out every
            // frame. A single expandProgress value drives the mini/full crossfade.
            Box(modifier = Modifier.fillMaxSize()) {

                // --- Mini layer: fades out over the first part of the expansion ---
                if (expandProgress < 0.999f) {
                    val miniAlpha = containerMiniAlpha(expandProgress)
                    // Collected here, inside the mini layer, so a like or a
                    // mode change recomposes the pill and not the player.
                    val miniIsLiked by viewModel.isCurrentSongLiked.collectAsState()
                    val miniShuffleOn by viewModel.shuffleModeEnabled.collectAsState()
                    val miniRepeatMode by viewModel.repeatMode.collectAsState()
                    val miniWidthPx = with(density) { collapsedPillWidth.roundToPx() }
                    val miniHeightPx = with(density) { collapsedHeight.roundToPx() }
                    Box(
                        modifier = Modifier
                            // Measured once at its collapsed size, like the
                            // full layer below: re-measuring the artwork and
                            // title against the surface's changing width on
                            // every frame is work for a layer that is fading
                            // or being closed over.
                            //
                            // Placed bottom-centre as a pill, and with its
                            // start on the surface's start as a bubble: the
                            // surface closes from the start side, so the cover
                            // at the row's start rides with that edge and ends
                            // up centred in the circle.
                            .layout { measurable, constraints ->
                                // Beside a folded tab the row is laid out again
                                // at its own width: its buttons stay in reach.
                                val cut = if (dock == null) 0f else dock.startCutPx() + dock.endCutPx()
                                val rowWidthPx = (miniWidthPx - cut * (1f - expandProgress))
                                    .roundToInt().coerceAtLeast(0)
                                val placeable = measurable.measure(
                                    Constraints.fixed(rowWidthPx, miniHeightPx)
                                )
                                val fraction = bubbleFraction()
                                val x = androidx.compose.ui.util.lerp(
                                    (constraints.maxWidth - rowWidthPx) / 2f, 0f, fraction
                                ).let { if (dock == null) it else it.coerceAtLeast(0f) }
                                val y = androidx.compose.ui.util.lerp(
                                    (constraints.maxHeight - miniHeightPx).toFloat(),
                                    (constraints.maxHeight - miniHeightPx) / 2f,
                                    fraction
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.placeRelative(x.roundToInt(), y.roundToInt())
                                }
                            }
                            .graphicsLayer { alpha = miniAlpha }
                    ) {
                        // Listening together, the pill's second line is who with.
                        val miniRoom = com.ivor.ivormusic.ui.friends.rememberRoomOf(video = false)
                        MiniPlayerContent(
                            currentSong = miniRoom?.let { room ->
                                currentSong.copy(artist = com.ivor.ivormusic.ui.friends.roomCompany(room))
                            } ?: currentSong,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            playWhenReady = playWhenReady,
                            progress = progress,
                            onPlayPauseClick = onPlayPauseClick,
                            onNextClick = onNextClick,
                            onClick = { onExpandChange(true) },
                            onLongClick = when (miniCustomization.longPress) {
                                com.ivor.ivormusic.data.MiniLongPress.NOTHING -> null
                                // The options sheet belongs to the open
                                // player, so the pill opens both.
                                com.ivor.ivormusic.data.MiniLongPress.OPTIONS -> {
                                    {
                                        onExpandChange(true)
                                        nowPlayingOptionsOpen.value = true
                                    }
                                }
                                com.ivor.ivormusic.data.MiniLongPress.LIKE -> {
                                    { viewModel.toggleCurrentSongLike() }
                                }
                            },
                            skipState = miniSkip,
                            previousSong = previousItem?.song,
                            nextSong = nextItem?.song,
                            detailAlpha = {
                                (1f - bubbleFraction()) * (if (dock == null) 1f else dock.spread() * dock.titleAlpha())
                            },
                            fillAlpha = {
                                (1f - bubbleFraction()) * (if (dock == null) 1f else dock.spread() * dock.openAlpha())
                            },
                            buttonsAlpha = { (1f - bubbleFraction()) * (dock?.spread?.invoke() ?: 1f) },
                            durationMs = duration,
                            customization = miniCustomization,
                            onButtonClick = { button ->
                                when (button) {
                                    com.ivor.ivormusic.data.MiniPlayerButton.PREVIOUS -> viewModel.skipToPrevious()
                                    com.ivor.ivormusic.data.MiniPlayerButton.LIKE -> {
                                        haptics.confirm()
                                        viewModel.toggleCurrentSongLike()
                                    }
                                    com.ivor.ivormusic.data.MiniPlayerButton.SHUFFLE -> viewModel.toggleShuffle()
                                    com.ivor.ivormusic.data.MiniPlayerButton.REPEAT -> viewModel.toggleRepeat()
                                    com.ivor.ivormusic.data.MiniPlayerButton.CLOSE -> viewModel.clearPlayer()
                                    // Play/pause and next have their own callbacks.
                                    com.ivor.ivormusic.data.MiniPlayerButton.PLAY_PAUSE,
                                    com.ivor.ivormusic.data.MiniPlayerButton.NEXT -> Unit
                                }
                            },
                            isLiked = miniIsLiked,
                            shuffleOn = miniShuffleOn,
                            repeatMode = miniRepeatMode,
                            oneButton = dockFolded
                        )
                    }
                }

                // --- Full layer: fixed height, fades in over the latter part ---
                if (isExpanded || expandProgress > 0.001f) {
                    // Solid by the halfway point rather than only at the very
                    // end, so the second half of the motion is one opaque
                    // screen growing instead of a washed-out one.
                    val fullAlpha = containerFullAlpha(expandProgress)
                    // Optionally re-theme the expanded player's accent roles
                    // from the album cover; every style's buttons read
                    // MaterialTheme.colorScheme, so one wrapper covers them
                    // all. The mini player stays on the app theme.
                    // Local songs carry albumArtUri, YouTube songs only a
                    // thumbnailUrl (Palette samples at 128px, so the normal
                    // -res thumbnail is plenty and never 404s like maxres)
                    val playerColorScheme = rememberArtworkColorScheme(
                        enabled = artworkColors,
                        albumArtUri = currentSong.albumArtUri?.toString()
                            ?: currentSong.thumbnailUrl,
                        base = MaterialTheme.colorScheme
                    )
                    MaterialTheme(colorScheme = playerColorScheme) {
                    // In the player's scheme, as its other sheets are. A window
                    // of its own, so where it sits in this tree draws nothing.
                    if (showAudioQuality) {
                        AudioQualitySheet(viewModel = viewModel, onDismiss = { showAudioQuality = false })
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            // Escape the animated parent's constraints in both axes.
                            // height() alone is still clamped to the pill every frame.
                            .wrapContentSize(Alignment.TopCenter, unbounded = true)
                            .requiredSize(screenWidth, expandedHeight)
                            // Alpha only. The content is already rising with
                            // the container's top edge, so a second 24dp lift
                            // of its own put two different speeds on one
                            // object and read as a slip.
                            .graphicsLayer { alpha = fullAlpha }
                    ) {
                        // The live player blurs beneath the style wheel.
                        val wheelBlur by animateDpAsState(
                            targetValue = if (styleWheel.isOpen) 24.dp else 0.dp,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "StyleWheelBlur"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (wheelBlur > 0.5.dp) Modifier.blur(wheelBlur) else Modifier)
                        ) {
                        // Any artwork can host the wheel's hold gesture
                        // through this local, without per-style plumbing.
                        // A long press on any lyric line, in any style or the
                        // companion panel, opens the share screen on that line.
                        val lyricLongPress = remember(viewModel) {
                            { index: Int -> viewModel.openLyricsShare(index) }
                        }
                        // The same for the song's name, in every style and on its side.
                        val heldSong by androidx.compose.runtime.rememberUpdatedState(currentSong)
                        val latestSongLongPress by androidx.compose.runtime.rememberUpdatedState(onSongLongPress)
                        val titleHold = remember { { latestSongLongPress(heldSong) } }
                        val coverSeekContext = LocalContext.current
                        val coverSeekEnabled by remember(coverSeekContext) {
                            com.ivor.ivormusic.data.ThemePreferences(coverSeekContext)
                        }.coverDoubleTapSeek.collectAsState()
                        val coverSeek = rememberCoverSeek { viewModel.seekBy(it) }
                        CompositionLocalProvider(
                            LocalMixStyle provides playerStyle,
                            LocalPlayerStyleWheelController provides styleWheel,
                            LocalLyricLongPress provides lyricLongPress,
                            LocalSongTitleHold provides titleHold,
                            LocalCoverSeek provides coverSeek.takeIf { coverSeekEnabled }
                        ) {
                        if (playerFrame.kind == PlayerFrameKind.LANDSCAPE) {
                            // Every style shares this one layout on its side,
                            // so there is no style swap to crossfade. The
                            // locals are the ones each style receives below.
                            CompositionLocalProvider(
                                LocalMotionArtwork provides motionArtworkSession,
                                LocalMotionArtworkPlaying provides isPlaying,
                                LocalPlayerWaveform provides playerWaveform,
                                LocalPlayerScrubInteraction provides scrubInteraction,
                                LocalScrubReturnPoint provides scrubReturnPoint,
                                LocalPlaybackSpeed provides playbackSpeed,
                                LocalPlaybackAudioQuality provides audioQuality,
                                LocalOpenAudioQuality provides openAudioQuality,
                                LocalNowPlayingOptionsOpen provides nowPlayingOptionsOpen,
                                LocalPlayerQueueOpen provides queueOpen,
                                LocalPlayerLyricsOpen provides lyricsOpen,
                            ) {
                                LandscapeNowPlaying(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = { viewModel.loadMoreRecommendations() },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                        } else
                        Box(modifier = Modifier.fillMaxSize()) {
                        // FULL: the style is the window. STAGE: the style keeps
                        // a column, its ground runs under the whole window
                        // (LocalStageBleed), and the companion panel is drawn
                        // on that same ground beside it.
                        val stageBleed = if (onStage) screenWidth - playerFrame.stageWidth else 0.dp
                        // Crossfade makes a live style swap (from the style
                        // wheel or Settings) a soft morph instead of a cut.
                        Crossfade(
                            targetState = playerStyle,
                            // The window's size, not the column's: a layer that is
                            // fading clips to its bounds, ground and all.
                            modifier = Modifier.fillMaxSize(),
                            animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                            label = "PlayerStyleSwap"
                        ) { activeStyle ->
                        CompositionLocalProvider(
                            LocalMotionArtwork provides motionArtworkSession.takeIf { activeStyle == playerStyle },
                            LocalMotionArtworkPlaying provides isPlaying,
                            LocalPlayerWaveform provides playerWaveform,
                            LocalPlayerScrubInteraction provides scrubInteraction,
                            LocalScrubReturnPoint provides scrubReturnPoint,
                            // The rate every style's bar extrapolates at between
                            // the service's once-a-second samples.
                            LocalPlaybackSpeed provides playbackSpeed,
                            LocalPlaybackAudioQuality provides audioQuality,
                            LocalOpenAudioQuality provides openAudioQuality,
                            LocalNowPlayingOptionsOpen provides nowPlayingOptionsOpen,
                            LocalPlayerQueueOpen provides if (onStage) stageQueueOpen else queueOpen,
                            LocalPlayerLyricsOpen provides if (onStage) stageLyricsOpen else lyricsOpen,
                            LocalStageBleed provides stageBleed,
                        ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .then(if (onStage) Modifier.width(playerFrame.stageWidth) else Modifier.fillMaxWidth())
                        ) {
                        when (activeStyle) {
                            PlayerStyle.CLASSIC -> {
                                PlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.GESTURE -> {
                                GesturePlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.EDITORIAL -> {
                                EditorialPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.POSTER -> {
                                PosterPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.BENTO -> {
                                BentoPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.STICKER -> {
                                StickerPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.MORPH -> {
                                MorphPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.DIAL -> {
                                DialPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.HERO -> {
                                HeroPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                            PlayerStyle.CUSTOM -> {
                                CustomPlayerSheetContent(
                                    viewModel = viewModel,
                                    ambientBackground = ambientBackground,
                                    onCollapse = { onExpandChange(false) },
                                    onLoadMore = {
                                        viewModel.loadMoreRecommendations()
                                    },
                                    onArtistClick = onArtistClick,
                                    onWatchAsVideo = onWatchAsVideo,
                                    onAlbumClick = onAlbumClick,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                        }
                        }
                        }
                        }
                        if (onStage) {
                            val layoutBackground = if (playerStyle == PlayerStyle.CUSTOM) currentLayoutBackground() else null
                            PlayerCompanionPanel(
                                viewModel = viewModel,
                                onLoadMore = { viewModel.loadMoreRecommendations() },
                                pane = stagePane,
                                ink = rememberStageInk(playerStyle, layoutBackground),
                                // The stage already keeps the start edge clear.
                                insets = WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Vertical + WindowInsetsSides.End
                                ),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(stageBleed)
                                    .fillMaxHeight()
                            )
                        }
                        }
                        }
                        }

                        // Listening together: who with, floating under whichever
                        // top bar this style has, and what they throw.
                        com.ivor.ivormusic.ui.friends.RoomReactions(Modifier.fillMaxSize())
                        com.ivor.ivormusic.ui.friends.rememberRoomOf(video = false)?.let { room ->
                            val sideways = com.ivor.ivormusic.ui.theme.currentWindowLayout().isLandscape
                            com.ivor.ivormusic.ui.friends.RoomPill(
                                room,
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                                    .padding(top = if (sideways) 8.dp else 64.dp)
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = styleWheel.isOpen,
                            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
                        ) {
                            PlayerStyleWheel(
                                currentStyle = playerStyle,
                                controller = styleWheel,
                                onStyleSelected = onPlayerStyleChange,
                                onDismiss = { styleWheel.dismiss() }
                            )
                        }
                    }
                    }
                }
            }
        }
    }

}
