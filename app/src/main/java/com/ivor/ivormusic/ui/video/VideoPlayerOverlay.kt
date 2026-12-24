package com.ivor.ivormusic.ui.video

import com.ivor.ivormusic.util.KLog

import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.util.UnstableApi
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.components.PLAYER_CONTAINER_SPRING
import com.ivor.ivormusic.ui.components.containerFullAlpha
import com.ivor.ivormusic.ui.components.containerMiniAlpha
import com.ivor.ivormusic.ui.components.playerContainerFrame

/**
 * Aspect ratio for the PiP window, from the video's own dimensions.
 *
 * A hardcoded 16:9 letterboxed everything that was not 16:9 - vertical clips
 * worst of all. The system rejects anything outside roughly 1:2.39 to 2.39:1
 * with an IllegalArgumentException, so the video's ratio is clamped into that
 * range rather than passed through blind.
 */
internal fun pipAspectRatio(videoAspectRatio: Float?): Rational {
    val ratio = videoAspectRatio?.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
    val clamped = ratio.coerceIn(MIN_PIP_ASPECT, MAX_PIP_ASPECT)
    // Scaled to integers: Rational(width, height) with 1000ths is precise
    // enough for a window a few hundred pixels wide.
    return Rational((clamped * 1000).toInt(), 1000)
}

private const val MIN_PIP_ASPECT = 1f / 2.39f
private const val MAX_PIP_ASPECT = 2.39f

/**
 * Settle for the expand/minimize transition, shared by the state-driven
 * animation and the release of a drag so both come to rest the same way.
 *
 * The music player's own spring, because the portrait page opens with the
 * music player's container transform and the two should arrive alike.
 */
private val MINIMIZE_SETTLE_SPRING = PLAYER_CONTAINER_SPRING

/**
 * Curtain coverage at which the expanded surface is handed to the mini bar.
 *
 * The closing curtain is opaque, so the last few percent of a settling spring
 * is time spent animating something nobody can see - and it was time the mini
 * bar spent waiting, which is what made a minimize read as a long blank wipe.
 * Handing over at 96% coverage takes that dead tail out of the transition
 * while leaving the video covered for every frame it is still mounted.
 */
private const val EXPAND_HANDOFF_PROGRESS = 0.04f

/**
 * How far a back gesture shrinks the expanded video player before release.
 *
 * Shallower than the music player's peek, because this one is usually showing
 * moving video: the same amount of travel reads as much larger when the thing
 * being resized is playing.
 */
private const val VIDEO_BACK_PEEK = 0.82f

/**
 * Least travel for the settle to end in a haptic tick. A restored collapsed
 * player "animates" from 0 to 0 on its first frame, and must not buzz on launch.
 */
private const val SETTLE_HAPTIC_MIN_TRAVEL = 0.05f

/**
 * The card gliding to its seat once let go: it carries the finger's own speed
 * in, and eases home with the smallest give at the end.
 */
private val MINI_CARD_SEAT_SPRING: AnimationSpec<Offset> =
    spring(dampingRatio = 0.8f, stiffness = 260f, visibilityThreshold = Offset(0.5f, 0.5f))

/** The card closing: straight off the bottom, with no bounce back into view. */
private val MINI_CARD_CLOSE_SPRING: AnimationSpec<Offset> =
    spring(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = Offset(1f, 1f))

/** What is left showing of a card tucked behind a side: the tab with the arrow. */
private val MINI_CARD_TAB = 32.dp

/** How much the card grows while it is held, so it reads as picked up. */
private const val MINI_CARD_LIFT = 1.04f

/**
 * Least room the pull that minimizes the page is measured against, as a share
 * of the window. The page's top edge tracks the finger down to the card, which
 * for a card resting at the top would be over in a few pixels.
 */
private const val MIN_DRAG_RANGE = 0.5f

/**
 * Put the app into system Picture-in-Picture now.
 *
 * Needed as an explicit call because [PictureInPictureParams.Builder.setAutoEnterEnabled]
 * only exists from API 31, and minSdk here is 26 - without this, PiP was simply
 * unreachable on Android 8-11. It also backs the player's PiP button, which is
 * the only discoverable way in on any version.
 *
 * Returns false when the system refuses (PiP disabled for the app, or the
 * device does not support it), so callers can fall back to doing nothing
 * rather than assuming they are now in PiP.
 */
@Suppress("DEPRECATION")
fun enterPipMode(activity: androidx.activity.ComponentActivity): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    if (!activity.packageManager.hasSystemFeature(
            android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE
        )
    ) return false

    return try {
        // VideoPipController has already installed the current aspect ratio,
        // source rectangle and transport actions. Passing a freshly built
        // params object here used to erase those actions at the moment PiP was
        // entered, leaving only the system's basic control.
        activity.enterPictureInPictureMode()
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        KLog.w("VideoPlayerOverlay", "enterPictureInPictureMode refused", e)
        false
    }
}

/**
 * Explicit PiP entry from the player's visible PiP button.
 *
 * Some OxygenOS 12 builds do not carry parameters previously installed with
 * setPictureInPictureParams into the no-argument entry call. Pass the complete
 * snapshot here so the pinned task receives the aspect ratio, source rectangle
 * and all three RemoteActions atomically.
 */
fun enterPipMode(
    activity: androidx.activity.ComponentActivity,
    viewModel: VideoPlayerViewModel
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    if (!activity.packageManager.hasSystemFeature(
            android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE
        )
    ) return false

    val bounds = (
        if (viewModel.isExpanded.value) {
            viewModel.videoSurfaceBounds.value
        } else {
            viewModel.miniVideoSurfaceBounds.value
        }
    )?.takeIf { !it.isEmpty }

    return try {
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio(viewModel.videoAspectRatio.value))
            .setActions(
                pipActions(
                    activity = activity,
                    packageName = activity.packageName,
                    isPlaying = viewModel.isPlaying.value,
                    transport = viewModel.currentPipTransport(),
                    skipSeconds = (
                        com.ivor.ivormusic.data.ThemePreferences.videoSeekStepMs(activity) / 1000L
                    ).toInt()
                )
            )
            .apply { bounds?.let(::setSourceRectHint) }
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
        activity.enterPictureInPictureMode(params)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        KLog.w("VideoPlayerOverlay", "Explicit PiP entry refused", e)
        false
    }
}

/**
 * Overlay component for persistent video playback across the app.
 * Handles both In-App Mini Player and System Picture-in-Picture.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerOverlay(
    viewModel: VideoPlayerViewModel,
    timedCommentsEnabled: Boolean = false,
    /**
     * False hides the related-videos list under the player. The queue is
     * untouched: "what plays next from the playlist I opened" is not a
     * recommendation, and hiding it would break a list the user built.
     */
    showRelatedVideos: Boolean = true,
    /**
     * How much bottom chrome the host is drawing under this player right now -
     * the floating nav bar, and the music pill above it when both are alive.
     *
     * Passed in rather than assumed, because this overlay is drawn above the
     * NavHost and therefore renders on every route, while the nav bar and the
     * music pill are both inside `HomeScreen` and exist on one. Reserving a
     * fixed height for them left the bar hovering in empty space over Settings,
     * Downloads, a channel page and anywhere else, which is what "the mini
     * player floats in a weird place" was. The system navigation inset is not
     * included here; this player adds that itself.
     */
    hostBottomChrome: androidx.compose.ui.unit.Dp = 0.dp,
    /**
     * The navigation rail the host draws on the start edge, on the windows
     * that have one, so a card moved to that side rests beside it.
     */
    hostStartChrome: androidx.compose.ui.unit.Dp = 0.dp,
    /**
     * How far to slide the collapsed bar down, in pixels, so it follows the
     * host's navigation toolbar as that scrolls out of the way. A lambda
     * because it changes every scroll frame and is read inside the layer block
     * below, which is what keeps the embedded video view from remeasuring.
     */
    hostChromeFollowOffsetPx: () -> Float = { 0f },
    /**
     * Open the playing video's creator. Handled by the host rather than here,
     * because the channel page is a NavHost destination and this overlay is
     * drawn above the NavHost - the host is the only layer that can both
     * navigate and drop this player to its mini bar on the way.
     */
    onOpenChannel: (String) -> Unit = {},
    /**
     * Move the playing video into the music queue. Handled by the host: the
     * handoff spans the video ViewModel, the music ViewModel and the mode
     * toggle, none of which this overlay owns.
     */
    onListenAsMusic: () -> Unit = {},
    /**
     * Take the collapsed bar off screen because something owns the whole window
     * - today, the full-screen music player.
     *
     * This overlay is drawn above the NavHost so that a video survives
     * navigation, which also means nothing inside the NavHost can draw over it;
     * the music player is inside Home and was being covered by a bar for a
     * video the user had left behind in the other mode. The expanded video
     * player is not suppressed: it is the thing owning the window in that case.
     */
    miniBarHidden: Boolean = false
) {
    val isExpanded by viewModel.isExpanded.collectAsState()
    val currentVideo by viewModel.currentVideo.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()

    // Context and Activity
    val context = LocalContext.current
    val activity = context as? androidx.activity.ComponentActivity
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    if (currentVideo == null) return

    // The player overlays the NavHost instead of navigating away from it, so a
    // search field underneath can otherwise keep input focus. Clear it when a
    // video expands; without this, the IME can return over the player when the
    // activity comes back from PiP.
    LaunchedEffect(currentVideo?.videoId, isExpanded) {
        if (isExpanded) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // Suspend video decoding whenever the app stops being visible. ON_STOP is
    // the right signal: entering PiP only pauses the activity (the PiP window
    // is still visible), so PiP playback is untouched, while home / recents /
    // screen off / another app all stop it - exactly the cases where the
    // player's Surface is destroyed underneath a decoding MediaCodec.
    DisposableEffect(activity, viewModel) {
        val lifecycle = activity?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onEnterBackground()
                Lifecycle.Event.ON_START -> viewModel.onEnterForeground()
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    // Keep the screen awake while a video is actually playing (mini, full or
    // fullscreen). Cleared when paused and when the player closes. In system
    // PiP this whole overlay leaves the composition, so onDispose clears the
    // flag there too - a PiP window must not hold off the lock screen.
    DisposableEffect(isPlaying) {
        val window = activity?.window
        if (isPlaying) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Nothing here renders in system PiP: MainActivity swaps the whole app for
    // PipVideoSurface, so the PiP window contains the video and nothing else.
    // The PiP window's own shape and controls are driven by VideoPipController,
    // which MainActivity composes above that swap - see the note there.

    // ------------------------------------------------
    // Normal In-App Overlay UI
    // ------------------------------------------------

    val density = LocalDensity.current
    val bottomWindowInsets = WindowInsets.navigationBars
    val bottomInset = with(density) { bottomWindowInsets.getBottom(this).toDp() }

    // Container. BoxWithConstraints so the expanded height matches the real
    // window height — Configuration.screenHeightDp excludes system bar areas,
    // which left a background strip visible at the top in edge-to-edge
    // fullscreen landscape.
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        val fullHeight = this.maxHeight
        val fullWidth = this.maxWidth
        val fullHeightPx = with(density) { fullHeight.toPx() }
        val scope = rememberCoroutineScope()

        // 0 = mini player, 1 = expanded. A video opened just now begins at 0
        // and plays its entrance; one that was already open when this was
        // composed (back from PiP, the activity rebuilt) begins where it is.
        // Progress never changes layout: the Android video surface is swapped
        // once, then cheap layers animate.
        val entering = remember { viewModel.entrancePending }
        val expandProgress = remember {
            Animatable(if (viewModel.isExpanded.value && !entering) 1f else 0f)
        }
        // 1 while a video opened with no mini player on screen is arriving: it
        // rises from the foot of the window, at the window's width, instead of
        // growing out of a card that was never there. It only moves the
        // collapsed end of the transform, so it is over once the page is open,
        // and gives way to the card when the page is pulled down before that.
        val freshOpening = remember { Animatable(if (entering) 1f else 0f) }
        LaunchedEffect(Unit) { viewModel.entrancePending = false }
        // Keep the expanded surface mounted through the closing curtain. Swapping
        // it on the Boolean edge removed the entire exit animation.
        var retainExpanded by remember { mutableStateOf(isExpanded) }
        var hasExpanded by remember { mutableStateOf(isExpanded) }
        val showExpandedSurface = isExpanded || retainExpanded

        // Nothing to draw: the bar is hidden and there is no expanded player
        // behind it. Returning rather than drawing it transparent also hands
        // the video surface back, so a bar nobody can see is not decoding.
        if (miniBarHidden && !showExpandedSurface) return@BoxWithConstraints

        // Latched when a collapse begins, because the curtain's own clean-up
        // has to know which transition it is cleaning up after - and by the
        // time it runs, the page that answered that question is gone.
        var collapseWasTransform by remember { mutableStateOf(false) }


        // A restored collapsed player also deserves an entrance instead of
        // appearing abruptly on the first composed frame. This is read only by
        // the mini bar's graphics layer, keeping its AndroidView out of measure
        // and composition during the animation.
        val miniEntrance = remember { Animatable(0f) }
        val miniEntranceSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        LaunchedEffect(showExpandedSurface) {
            when {
                showExpandedSurface -> miniEntrance.snapTo(0f)
                // The container transform has already shrunk into the bar's
                // frame, to the pixel. Rising into it a second time would read
                // as the bar arriving twice.
                collapseWasTransform -> miniEntrance.snapTo(1f)
                else -> miniEntrance.animateTo(1f, miniEntranceSpec)
            }
        }

        // Which host draws this player, collapsed and expanded both: the
        // container transform rests as the bar itself, so a session it can
        // carry never uses the curtain's bar at all. It depends only on state
        // that cannot change without re-preparing playback - the rendition,
        // and live-and-portrait - because the host must not change
        // mid-animation: moving the page between parents disposes the video
        // view and re-creates it, a black frame in the middle of the animation
        // meant to hide exactly that.
        val playingQuality by viewModel.currentQuality.collectAsState()
        val isPortraitVideo by viewModel.isPortraitVideo.collectAsState()
        // The full-bleed vertical live layout is the other SurfaceView on this
        // route, and it minimizes too. Excluded by the same rule that selects
        // it in the first place - live and portrait - which holds for a whole
        // video and so cannot move the page between hosts mid-animation.
        val isLiveVideo by viewModel.isLive.collectAsState()
        val animatedHost = supportsAnimatedMinimize(playingQuality) &&
            !(isLiveVideo && isPortraitVideo)

        // Live value while a finger is down. The drag deliberately does not go
        // through the Animatable: Animatable.snapTo runs under a MutatorMutex,
        // so each call cancels the one before it, and dispatching one per
        // pointer event meant a fast drag had most of its deltas cancelled
        // before they applied. The player fell behind the finger, which is why
        // minimizing used to need a pull most of the way down the screen.
        // Accumulating in plain snapshot state applies every delta.
        var isDragging by remember { mutableStateOf(false) }
        var dragProgress by remember { mutableFloatStateOf(1f) }
        // Where the finger picked the player up, so the commit test can measure
        // real travel instead of an absolute position on the screen.
        var dragStartProgress by remember { mutableFloatStateOf(1f) }

        // The transition's progress, read only inside offset, layout, layer and
        // AndroidView update blocks, never in composition: it changes every
        // frame of the gesture, and recomposing on it would take the whole
        // watch page - and its Android video view - with it.
        val transformProgress = remember {
            { (if (isDragging) dragProgress else expandProgress.value).coerceIn(0f, 1f) }
        }

        // Which of the two video views under the container transform draws the
        // picture; only one may hold the player's surface. The bar's frame takes
        // it the moment its content starts fading in on the way down - under a
        // finger, or once a collapse has committed - so the bar never shows
        // anything but the live video. The page holds it the rest of the time,
        // from the first frame of an expansion, so it has pictures before it is
        // visible. The one letting go keeps its last frame (bindVideoSurface).
        val barHoldsSurface = remember {
            derivedStateOf {
                (!isExpanded || isDragging) && containerMiniAlpha(transformProgress()) > 0f
            }
        }
        val miniLayerAlpha = remember {
            { containerMiniAlpha(transformProgress()) * (1f - freshOpening.value).coerceIn(0f, 1f) }
        }
        val barHoldsSurfaceNow = remember { { barHoldsSurface.value } }
        val pageHoldsSurface: () -> Boolean = remember(animatedHost) {
            if (animatedHost) {
                { !barHoldsSurface.value }
            } else {
                { true }
            }
        }

        // Declared after isDragging so it can clear it. Once expanded/collapsed
        // has actually changed, any drag is over by definition, and this is the
        // backstop that guarantees the flag cannot survive into the next one -
        // a latched isDragging freezes the player at the last dragged progress
        // and leaves every later swipe measuring travel from a start point that
        // never moves, which is what made minimizing work once per app launch.
        LaunchedEffect(isExpanded) {
            isDragging = false
            if (isExpanded) {
                retainExpanded = true
                hasExpanded = true
            } else {
                collapseWasTransform = animatedHost
                if (!animatedHost) {
                    // Overlap the hand-off with the settle rather than
                    // sequencing them: cancelled with this effect if the player
                    // is reopened mid-close, which leaves the surface mounted
                    // where it is. The container transform runs to the end
                    // instead - its last frames are the bar arriving, not an
                    // opaque layer finishing a move nobody can see.
                    launch {
                        snapshotFlow { expandProgress.value }
                            .first { it <= EXPAND_HANDOFF_PROGRESS }
                        retainExpanded = false
                    }
                }
            }
            val target = if (isExpanded) 1f else 0f
            // One small tick once the player has arrived, open or put away,
            // rather than while the finger is still deciding. Only for a
            // transition that moved; an interrupted one throws out of
            // animateTo and never gets here.
            val travelled = abs(expandProgress.value - target) > SETTLE_HAPTIC_MIN_TRAVEL
            expandProgress.animateTo(target, MINIMIZE_SETTLE_SPRING)
            if (isExpanded && !isDragging) freshOpening.snapTo(0f)
            if (travelled) haptics.subtle()
            if (!isExpanded) retainExpanded = false
        }

        LaunchedEffect(isExpanded, isDragging) {
            if ((!isExpanded || isDragging) && freshOpening.value > 0f) {
                freshOpening.animateTo(0f, MINIMIZE_SETTLE_SPRING)
            }
        }

        // The collapsed card's resting rectangle, which the container transform
        // starts from and lands on: miniVideoCardSize, wherever it was last
        // left (MiniCardSeat). Its room ends at the status bar, the camera
        // cutout, a three-button navigation bar and whatever the host is
        // drawing at the bottom and the start edge.
        val miniCard = miniVideoCardSize()
        val miniHeight = miniCard.height
        val isLtr = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Ltr
        val sideInsets = com.ivor.ivormusic.ui.theme.safeHorizontalInsets().asPaddingValues()
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val barHeightPx = with(density) { miniHeight.roundToPx() }.toFloat()
        val cardWidthPx = with(density) { miniCard.width.roundToPx() }.toFloat()
        val cardBounds = with(density) {
            val left = MINI_VIDEO_MARGIN + sideInsets.calculateLeftPadding(LayoutDirection.Ltr) +
                (if (isLtr) hostStartChrome else 0.dp)
            val right = MINI_VIDEO_MARGIN + sideInsets.calculateRightPadding(LayoutDirection.Ltr) +
                (if (isLtr) 0.dp else hostStartChrome)
            MiniCardBounds(
                left = left.roundToPx().toFloat(),
                top = (MINI_VIDEO_MARGIN + topInset).roundToPx().toFloat(),
                right = constraints.maxWidth - right.roundToPx() - cardWidthPx,
                bottom = fullHeightPx - barHeightPx -
                    (MINI_VIDEO_MARGIN + bottomInset + hostBottomChrome).roundToPx(),
                // At the window's own edge, over a rail if there is one: a tab
                // beside it would leave the rest of the card lying across it.
                tuckedLeft = (sideInsets.calculateLeftPadding(LayoutDirection.Ltr) + MINI_CARD_TAB)
                    .roundToPx() - cardWidthPx,
                tuckedRight = (constraints.maxWidth -
                    (sideInsets.calculateRightPadding(LayoutDirection.Ltr) + MINI_CARD_TAB).roundToPx())
                    .toFloat(),
            )
        }
        val currentCardBounds by rememberUpdatedState(cardBounds)
        val currentFollow by rememberUpdatedState(hostChromeFollowOffsetPx)
        val cardSeat = viewModel.miniCardSeat ?: MiniCardSeat(onRight = isLtr)
        val currentDefaultSeat by rememberUpdatedState(MiniCardSeat(onRight = isLtr))
        // Read in placement and gesture blocks, so a card let go is re-seated
        // and re-offset in one step. Only a card resting on the bottom chrome
        // follows it as it hides; one left higher up has nothing under it.
        val cardRest = remember {
            {
                val seat = viewModel.miniCardSeat ?: currentDefaultSeat
                val rest = currentCardBounds.rest(seat)
                if (seat.atBottom) rest.copy(y = rest.y + currentFollow()) else rest
            }
        }

        // 1:1 with the finger. Under the container transform that is the
        // page's top edge, which travels from the top of the window down to the
        // card's; under the curtain, one screen height. No player content is
        // remeasured while dragging.
        val dragRangePx = if (animatedHost) {
            cardBounds.rest(cardSeat).y.coerceAtLeast(fullHeightPx * MIN_DRAG_RANGE).coerceAtLeast(1f)
        } else {
            fullHeightPx
        }

        // A short, unhurried pull is all it takes: ~40dp of travel commits the
        // minimize, which is a little more than the touch slop the gesture
        // spends arming itself. Expressed in dp so the feel is the same on
        // every screen density - as a fraction of screen height it silently
        // asked for a much longer pull on tall devices.
        val minimizeTravel = with(density) { 40.dp.toPx() } / dragRangePx

        /**
         * Back previews the minimize instead of performing it.
         *
         * It rides the same channel the swipe-down gesture uses rather than a
         * parallel one: plain snapshot state while the finger is down (the
         * Animatable's MutatorMutex cancels each snapTo with the next, which
         * is why the drag above avoids it too), and the same release path
         * afterwards, so the two ways of dismissing this player cannot drift
         * apart. Which also means back inherits the fix in that `finally` for
         * free - a latched isDragging leaves the player frozen at the last
         * dragged position, and it used to take a process restart to clear.
         */
        PredictiveBackHandler(enabled = isExpanded) { events ->
            try {
                events.collect { event ->
                    isDragging = true
                    dragProgress = androidx.compose.ui.util.lerp(
                        1f,
                        VIDEO_BACK_PEEK,
                        event.progress.coerceIn(0f, 1f)
                    )
                }
                val released = dragProgress
                scope.launch {
                    try {
                        expandProgress.snapTo(released)
                    } finally {
                        isDragging = false
                    }
                    viewModel.setExpanded(false)
                }
            } catch (cancelled: CancellationException) {
                // Launched from the overlay's scope, not this one: this
                // coroutine is the one being cancelled, and a spring started
                // inside it never runs - leaving the player parked at the
                // peeked size with no way back short of another gesture.
                val released = dragProgress
                scope.launch {
                    try {
                        expandProgress.snapTo(released)
                    } finally {
                        isDragging = false
                    }
                    expandProgress.animateTo(1f, MINIMIZE_SETTLE_SPRING)
                }
            }
        }

        // Collapsed-card gestures [judgement December 2026]: a drag moves the
        // card anywhere and it glides to the nearer side when let go, a tap
        // opens it, and pulling it off the bottom closes it. Swiping up used to
        // open it; that is now simply the card moving up. Sideways on the title
        // is still the next or previous video (MiniVideoPlayerContent). Pushed
        // off a side it tucks away there and plays on, leaving a tab the height
        // of the card; a tap or a pull on the tab brings it back.
        // The Close button stays (990db55) - a gesture is a shortcut, never the
        // only way to stop a persistent player.
        //
        // How far the card is from its seat, under a finger or gliding home.
        // Plain state, not an Animatable, for the reason isDragging gives.
        var cardOffset by remember { mutableStateOf(Offset.Zero) }
        var isMiniDragging by remember { mutableStateOf(false) }
        var isDismissingMini by remember { mutableStateOf(false) }
        var cardGlide by remember { mutableStateOf<Job?>(null) }
        fun glideCard(
            to: Offset,
            velocity: Offset,
            spec: AnimationSpec<Offset>,
            onArrived: () -> Unit = {}
        ) {
            cardGlide?.cancel()
            cardGlide = scope.launch {
                animate(
                    typeConverter = Offset.VectorConverter,
                    initialValue = cardOffset,
                    targetValue = to,
                    initialVelocity = velocity,
                    animationSpec = spec
                ) { value, _ -> cardOffset = value }
                onArrived()
            }
        }
        // Re-seats the card without moving it on screen, then glides it there.
        fun seatCard(seat: MiniCardSeat, velocity: Offset = Offset.Zero, onArrived: () -> Unit = {}) {
            val position = cardRest() + cardOffset
            viewModel.miniCardSeat = seat
            cardOffset = position - cardRest()
            glideCard(Offset.Zero, velocity, MINI_CARD_SEAT_SPRING, onArrived)
        }
        val bringBack = {
            haptics.subtle()
            seatCard((viewModel.miniCardSeat ?: currentDefaultSeat).copy(tucked = false))
        }
        // Opening takes the pointer input away without telling it, so a finger
        // still down would leave the card held.
        LaunchedEffect(showExpandedSurface) {
            if (showExpandedSurface) {
                isMiniDragging = false
                // A tap can catch the card on its way out.
                isDismissingMini = false
                // A video opened while the card is tucked away is one to watch,
                // so it is minimized to the card and not to the tab.
                val seat = viewModel.miniCardSeat
                if (seat?.tucked == true) seatCard(seat.copy(tucked = false))
                else if (cardOffset != Offset.Zero) glideCard(Offset.Zero, Offset.Zero, MINI_CARD_SEAT_SPRING)
            }
        }
        val cardLift by animateFloatAsState(
            targetValue = if (isMiniDragging) MINI_CARD_LIFT else 1f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
            label = "miniCardLift"
        )
        val miniSkip = com.ivor.ivormusic.ui.components.rememberMiniSkipState()
        val miniDismissThresholdPx = with(density) { 56.dp.toPx() }
        val miniFlingVelocityPx = with(density) { 700.dp.toPx() }
        val cardFeel = with(density) {
            MiniCardFeel(
                magnet = 32.dp.toPx(),
                tuck = cardWidthPx * 0.25f,
                untuck = 28.dp.toPx(),
                fling = miniFlingVelocityPx,
            )
        }
        val cardTuck = remember {
            { currentCardBounds.tuckProgress(cardRest().x + cardOffset.x) }
        }
        val cardResistPx = with(density) { 40.dp.toPx() }
        val miniEnterOffsetPx = with(density) { 12.dp.toPx() }
        // How far below its room the card has been pulled, toward being closed.
        val cardPastBottom = remember {
            {
                val bottom = currentCardBounds.rest(MiniCardSeat(true)).y + currentFollow()
                (cardRest().y + cardOffset.y - bottom).coerceAtLeast(0f)
            }
        }
        val cardFade = {
            1f - (cardPastBottom() / (miniDismissThresholdPx * 2f))
                .coerceIn(0f, if (isDismissingMini) 1f else 0.5f)
        }

        val height = if (showExpandedSurface) fullHeight else miniHeight
        val cornerRadius = when {
            showExpandedSurface -> 0.dp
            else -> MINI_VIDEO_FLOATING_CORNER
        }
        val miniMotionModifier = if (showExpandedSurface) {
            Modifier
        } else {
            Modifier.graphicsLayer {
                // Only the small mini bar gets a render layer. Promoting and
                // scaling the full-screen PlayerView can overwhelm Android's
                // emulator compositor and some lower-end device GPUs.
                val visibility = (
                    (1f - expandProgress.value).coerceIn(0f, 1f) * miniEntrance.value
                ).coerceIn(0f, 1f)
                // The collapsed bar rises a very short distance as it becomes
                // legible.
                translationY = (1f - visibility) * miniEnterOffsetPx
                scaleX = cardLift
                scaleY = cardLift
                alpha = visibility * cardFade()
            }
        }

        // After the video is fully covered, fade the same color off the host
        // while the mini bar rises above it. Otherwise the opaque closing
        // curtain would disappear in one frame when the AndroidView swaps.
        if (hasExpanded && !showExpandedSurface && !collapseWasTransform) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer { alpha = (1f - miniEntrance.value).coerceIn(0f, 1f) }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        }

        // The expanded watch page, hosted by whichever transition is running.
        // Extracted so the container transform and the curtain cannot drift
        // into two differently wired copies of the player.
        val expandedPage: @Composable () -> Unit = {
            VideoPlayerContent(
                viewModel = viewModel,
                onBackClick = {
                    viewModel.setExpanded(false)
                },
                timedCommentsFeatureEnabled = timedCommentsEnabled,
                showRelatedVideos = showRelatedVideos,
                onOpenChannel = onOpenChannel,
                onListenAsMusic = onListenAsMusic,
                holdsVideoSurface = pageHoldsSurface,
                onMinimizeDragDelta = { dy ->
                    if (!isDragging) {
                        isDragging = true
                        dragProgress = expandProgress.value
                        dragStartProgress = expandProgress.value
                    }
                    // The container transform follows the finger the whole
                    // way, because the page has somewhere to arrive: the bar
                    // it is shrinking into. The curtain path still stops
                    // short of the bar: nothing there moves, so the rest of
                    // the travel would only squash the expanded layout into
                    // an unreadable sliver.
                    val floor = if (animatedHost) 0f else 0.25f
                    dragProgress = (dragProgress - dy / dragRangePx)
                        .coerceIn(floor, 1f)
                },
                onMinimizeDragRelease = { velocityY ->
                    // Momentum first: any downward drift commits, an
                    // upward one always restores; travel only decides for
                    // drags that end almost still. Both thresholds are
                    // intentionally gentle - the gesture should answer a
                    // calm nudge, not ask to be pulled or flicked hard.
                    val released = dragProgress
                    val minimize = when {
                        velocityY > 120f -> true
                        velocityY < -120f -> false
                        else -> dragStartProgress - released > minimizeTravel
                    }
                    scope.launch {
                        try {
                            // Hand the dragged position to the Animatable
                            // before dropping out of drag mode, so the
                            // settle continues from where the finger let
                            // go instead of snapping back to fully
                            // expanded first.
                            expandProgress.snapTo(released)
                        } finally {
                            // In a finally because snapTo suspends on the
                            // Animatable's mutex: an expand/collapse
                            // animation that takes the mutex first
                            // cancels it, and the plain sequential version
                            // then never reached this line. The flag stuck
                            // on, and the gesture was dead until the
                            // process restarted.
                            isDragging = false
                        }
                        if (minimize) {
                            viewModel.setExpanded(false)
                        } else {
                            expandProgress.animateTo(1f, MINIMIZE_SETTLE_SPRING)
                        }
                    }
                }
            )
        }

        // The collapsed card's drag, one modifier for both hosts so the card
        // answers the same way whichever of them is drawing it.
        val miniBarGestures = Modifier
            .pointerInput(showExpandedSurface, miniDismissThresholdPx, cardFeel) {
                if (showExpandedSurface) return@pointerInput
                // Where the finger has the card, before the edges resist it.
                var held = Offset.Zero
                var travel = Offset.Zero
                var from = currentDefaultSeat
                var thresholdFeedbackSent = false
                val velocityTracker = VelocityTracker()

                fun letGo(velocity: Offset) {
                    isMiniDragging = false
                    val seat = currentCardBounds.release(cardRest() + cardOffset, velocity, from, cardFeel)
                    seatCard(seat, velocity) { haptics.subtle() }
                }

                detectDragGestures(
                    onDragStart = {
                        if (!isDismissingMini) {
                            cardGlide?.cancel()
                            held = cardRest() + cardOffset
                            travel = Offset.Zero
                            from = viewModel.miniCardSeat ?: currentDefaultSeat
                            thresholdFeedbackSent = false
                            velocityTracker.resetTracking()
                            isMiniDragging = true
                        }
                    },
                    onDragEnd = {
                        if (isMiniDragging) {
                            val velocity = velocityTracker.calculateVelocity().let { Offset(it.x, it.y) }
                            // A flick down closes only a card already resting at
                            // the bottom; from higher up it is a throw to there.
                            val flickedOff = from.atBottom && !from.tucked && travel.y > 0f &&
                                velocity.y > miniFlingVelocityPx && velocity.y > abs(velocity.x)
                            if (cardPastBottom() > miniDismissThresholdPx || flickedOff) {
                                if (!thresholdFeedbackSent) {
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                }
                                isMiniDragging = false
                                isDismissingMini = true
                                glideCard(
                                    to = Offset(cardOffset.x, fullHeightPx),
                                    velocity = Offset(0f, velocity.y.coerceAtLeast(0f)),
                                    spec = MINI_CARD_CLOSE_SPRING
                                ) {
                                    viewModel.closePlayer()
                                    isDismissingMini = false
                                    cardOffset = Offset.Zero
                                }
                            } else {
                                letGo(velocity)
                            }
                        }
                    },
                    onDragCancel = { if (isMiniDragging) letGo(Offset.Zero) },
                    onDrag = { change, amount ->
                        change.consume()
                        if (isMiniDragging) {
                            travel += amount
                            held += amount
                            // Track a synthetic position made from the deltas.
                            // The card follows the finger, so pointer
                            // coordinates relative to it under-report velocity.
                            velocityTracker.addPosition(change.uptimeMillis, travel)
                            cardOffset = currentCardBounds.follow(held, cardResistPx) - cardRest()

                            // The closing and the tucking edge tick, and re-arm
                            // when the card comes back inside them.
                            val crossedThreshold = cardPastBottom() >= miniDismissThresholdPx ||
                                (!from.tucked && currentCardBounds.pastSide(held.x) > cardFeel.tuck)
                            if (crossedThreshold && !thresholdFeedbackSent) {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                            }
                            thresholdFeedbackSent = crossedThreshold
                        }
                    }
                )
            }

        // Offset and fade live on a wrapper rather than on the Surface itself.
        // A graphicsLayer on an elevated Surface makes its shadow render
        // against the layer's rectangular bounds instead of the rounded
        // outline, which draws as a hard slab behind the bar - the thing this
        // player is not supposed to look like. The card's position is read in
        // the placement block, so a pointer event moves it without recomposing
        // or remeasuring the player and its Android video view, and the PiP
        // source rectangle follows it, which a layer's translation never told.
        // Single expression on purpose: a session the container transform can
        // carry never uses this host, collapsed or expanded, so this is only
        // the bar and the curtain for HDR and the vertical live player.
        if (!animatedHost)
        Box(
            modifier = Modifier
                .then(
                    if (!showExpandedSurface) {
                        Modifier
                            .align(AbsoluteAlignment.TopLeft)
                            .absoluteOffset {
                                val at = cardRest() + cardOffset
                                IntOffset(at.x.roundToInt(), at.y.roundToInt())
                            }
                            .then(miniMotionModifier)
                            .width(miniCard.width)
                    } else {
                        Modifier
                            .fillMaxWidth()
                    }
                )
                .height(height.coerceAtLeast(0.dp))
        ) {
        Surface(
            // Surface's own onClick rather than a .clickable in the chain
            // outside it: the ripple is clipped by the component's shape, so
            // it follows the 28dp rounding instead of spilling into the square
            // corners the modifier version rippled into.
            onClick = { viewModel.setExpanded(true) },
            enabled = !showExpandedSurface,
            modifier = Modifier
                .fillMaxSize()
                .then(miniBarGestures),
            shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = if (showExpandedSurface) 0.dp else 4.dp,
            shadowElevation = if (showExpandedSurface) 0.dp else MINI_VIDEO_BAR_SHADOW
        ) {
             if (showExpandedSurface) {
                 // Full Screen Content, under the curtain transition.
                 expandedPage()
             } else {
                 // Mini Player Content. The tap and the drag are handled by the
                 // Surface above, so the bar itself only draws and offers its
                 // two controls.
                 Box(Modifier.fillMaxSize()) {
                     MiniVideoPlayerContent(viewModel = viewModel, skipState = miniSkip)
                     MiniCardTab(seat = cardSeat, tuck = cardTuck, onBringBack = bringBack)
                 }
             }
        }
        if (showExpandedSurface) {
            // Reveal curtain: the full player itself is completely static.
            // A plain color layer lifts toward the top while fading, revealing
            // the destination from the mini player's bottom edge. This gives a
            // clear spatial hand-off without scaling, translating or repeatedly
            // laying out the live video surface.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val progress = if (isDragging) dragProgress else expandProgress.value
                        if (isDragging) {
                            translationY = 0f
                            alpha = (1f - progress) * 0.16f
                        } else {
                            val reveal = progress.coerceIn(0f, 1f)
                            translationY = -fullHeightPx * reveal
                            alpha = 1f - reveal
                        }
                    }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        }
        }

        if (animatedHost) {
            val barCornerPx = with(density) {
                MINI_VIDEO_FLOATING_CORNER.toPx()
            }
            val barShadowPx = with(density) { MINI_VIDEO_BAR_SHADOW.toPx() }
            val windowWidthPx = constraints.maxWidth.toFloat()
            // The watch page has no background of its own - it stands on this
            // surface, as it does under the curtain - so unlike the music
            // player's, this container never hands over to its content: it
            // stays opaque the whole way.
            val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            val frame = {
                val rest = cardRest()
                // A fresh opening's collapsed end is the window's bottom edge.
                val card = 1f - freshOpening.value
                playerContainerFrame(
                    progress = transformProgress(),
                    windowWidth = windowWidthPx,
                    windowHeight = fullHeightPx,
                    collapsedHeight = barHeightPx * card,
                    collapsedSideInset = 0f,
                    collapsedBottomInset = (fullHeightPx - barHeightPx - rest.y) * card,
                    collapsedCornerRadius = barCornerPx,
                    collapsedWidth = windowWidthPx + (cardWidthPx - windowWidthPx) * card,
                    collapsedLeft = rest.x * card,
                )
            }

            // The music player's container transform, and the collapsed bar
            // itself: one rounded container rests as the bar and grows out of
            // it into the window, the bar's content fading out early while the
            // watch page - measured once at window size - rides its top edge
            // and fades in. Resting as the bar, rather than handing over to a
            // separate one, is what keeps the bar's video view alive across the
            // landing: a fresh view at rest has no picture for its first frames.
            //
            // Position, size and the bar's own motion - a drag, a dismiss, a
            // restored player's entrance - live on this wrapper, and the depth
            // on the container inside it, for the reason the curtain's bar keeps
            // them apart: a layer over an elevated shape draws its shadow
            // against the layer's rectangle.
            Box(
                modifier = Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset {
                        val f = frame()
                        // A card still gliding home lets go of the rest of its
                        // way as the player opens.
                        val away = cardOffset * (1f - transformProgress())
                        IntOffset((f.left + away.x).roundToInt(), (f.top + away.y).roundToInt())
                    }
                    .layout { measurable, _ ->
                        val f = frame()
                        val width = f.width.roundToInt().coerceAtLeast(0)
                        val height = f.height.roundToInt().coerceAtLeast(0)
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(width, height) { placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        // A restored collapsed player rises into place once.
                        // After that the transform is the entrance, and the
                        // page flag dropping at the end of a collapse must not
                        // blink the bar out for the frame before the entrance
                        // effect catches up.
                        val entrance = if (hasExpanded || showExpandedSurface) 1f else miniEntrance.value
                        translationY = (1f - entrance) * miniEnterOffsetPx
                        val lift = 1f + (cardLift - 1f) * (1f - transformProgress())
                        scaleX = lift
                        scaleY = lift
                        alpha = entrance * cardFade()
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            shape = RoundedCornerShape(frame().cornerRadius)
                            clip = true
                            // The bar's depth at the collapsed end, gone once
                            // the player owns the window.
                            shadowElevation = barShadowPx * (1f - transformProgress())
                        }
                        .background(containerColor)
                        .then(miniBarGestures)
                        // Inside the clip, so the ripple follows the rounding.
                        .clickable(enabled = !showExpandedSurface) { viewModel.setExpanded(true) }
                ) {
                    ContainerMiniLayer(
                        viewModel = viewModel,
                        skipState = miniSkip,
                        width = miniCard.width,
                        height = miniHeight,
                        seat = cardSeat,
                        opacity = miniLayerAlpha,
                        holdsSurface = barHoldsSurfaceNow,
                    )
                    if (!showExpandedSurface) {
                        MiniCardTab(seat = cardSeat, tuck = cardTuck, onBringBack = bringBack)
                    }
                    if (showExpandedSurface) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                // Escape the animated container's constraints
                                // in both axes, so the page is measured once at
                                // window size and the container only reveals
                                // it: the clip's changing size never reaches the
                                // page or its video view.
                                .wrapContentSize(Alignment.TopCenter, unbounded = true)
                                .requiredSize(fullWidth, fullHeight)
                                // Alpha only. The page already rises with the
                                // container's top edge, and a lift of its own
                                // would put two speeds on one object.
                                // With no card to fade over, a fresh opening
                                // is solid from its first frame.
                                .graphicsLayer {
                                    alpha = maxOf(containerFullAlpha(transformProgress()), freshOpening.value)
                                }
                        ) {
                            expandedPage()
                        }
                    }
                }
            }
        }
    }
}

/**
 * The collapsed bar's content inside the container transform: the whole bar at
 * rest, gone over the first stretch of an expansion.
 *
 * Its own composable so the one composition read it needs - whether it is
 * visible at all - recomposes this and nothing else. The watch page beside it
 * must never recompose on transition progress.
 */
@Composable
private fun BoxScope.ContainerMiniLayer(
    viewModel: VideoPlayerViewModel,
    skipState: com.ivor.ivormusic.ui.components.MiniSkipState,
    width: Dp,
    height: Dp,
    seat: MiniCardSeat,
    opacity: () -> Float,
    holdsSurface: () -> Boolean,
) {
    val visible by remember(opacity) {
        derivedStateOf { opacity() > 0f }
    }
    if (!visible) return
    Box(
        modifier = Modifier
            // Held to the side the card rests on, so it stays roughly where it
            // was as the container grows out of it.
            .align(BiasAbsoluteAlignment(if (seat.onRight) 1f else -1f, seat.height * 2f - 1f))
            // Measured once at the bar's width rather than re-laid-out against
            // the container on every frame.
            .requiredWidth(width)
            .height(height)
            .graphicsLayer { alpha = opacity() }
    ) {
        MiniVideoPlayerContent(
            viewModel = viewModel,
            holdsSurface = holdsSurface,
            skipState = skipState
        )
    }
}

/**
 * What the card turns into as it goes behind a side: a plain tab the height of
 * the card with an arrow pointing back in. Drawn over the card's own content
 * and coming up as the card goes out, so the picture is gone by the time only a
 * strip of it would show, and a button under that strip cannot be hit.
 */
@Composable
private fun BoxScope.MiniCardTab(seat: MiniCardSeat, tuck: () -> Float, onBringBack: () -> Unit) {
    val visible by remember(tuck) { derivedStateOf { tuck() > MINI_CARD_TAB_FADE_START } }
    if (!visible && !seat.tucked) return
    val label = stringResource(R.string.mv_show_mini_player)
    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                alpha = ((tuck() - MINI_CARD_TAB_FADE_START) / (0.9f - MINI_CARD_TAB_FADE_START))
                    .coerceIn(0f, 1f)
            }
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .then(
                if (seat.tucked) {
                    Modifier
                        // The tab sits where the system's back swipe starts, and
                        // pulling it out is the same movement.
                        .systemGestureExclusion()
                        .clickable(onClickLabel = label, onClick = onBringBack)
                } else {
                    Modifier
                }
            )
    ) {
        // One arrow on each inner edge; only the one on the strip still inside
        // the window is ever on screen once the card has gone.
        Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = if (seat.tucked && seat.onRight) label else null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .align(AbsoluteAlignment.CenterLeft)
                .width(MINI_CARD_TAB)
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = if (seat.tucked && !seat.onRight) label else null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .align(AbsoluteAlignment.CenterRight)
                .width(MINI_CARD_TAB)
        )
    }
}

/** How far out the card is before the tab starts to cover it. */
private const val MINI_CARD_TAB_FADE_START = 0.35f
