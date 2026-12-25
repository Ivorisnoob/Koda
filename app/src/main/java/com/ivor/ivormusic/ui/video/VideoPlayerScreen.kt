package com.ivor.ivormusic.ui.video
import com.ivor.ivormusic.util.scaledFrameAtTimeCompat
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.ui.components.ConnectionAdviceCard
import com.ivor.ivormusic.data.ConnectionAdvice
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.theme.onMediaScrim
import com.ivor.ivormusic.ui.components.VideoThumbnailBadge
import com.ivor.ivormusic.ui.player.drawScrubReturnMarker

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.view.LayoutInflater
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.ivor.ivormusic.data.SponsorSegment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import com.ivor.ivormusic.data.LikeStatus
import com.ivor.ivormusic.data.CaptionBackground
import com.ivor.ivormusic.data.CaptionTextColor
import com.ivor.ivormusic.data.CAPTION_TEXT_SCALE_DEFAULT
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoChapter
import com.ivor.ivormusic.data.VideoEngagement
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoSeekPreview
import com.ivor.ivormusic.data.VttCue
import com.ivor.ivormusic.data.WebVttParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import coil3.request.allowRgb565
import coil3.request.crossfade

// VideoPlayerScreen function removed.
// Logic moved to VideoPlayerViewModel and VideoPlayerContent.
// Keeping helper composables for reuse.

// ---------------- Sub-Composables ----------------

/**
 * Draws the active caption cue over the video.
 *
 * Captions are rendered here rather than by PlayerView's built-in SubtitleView
 * because they are no longer part of the media source - sideloading them as a
 * text track meant every CC toggle rebuilt the source and dropped the whole
 * video buffer. Drawing them in Compose also sidesteps two problems the
 * SubtitleView had: cues no longer scale or slide off-screen with
 * RESIZE_MODE_ZOOM, and their distance from the bottom edge is a plain padding
 * value instead of a fight with per-cue positioning.
 *
 * Caption colors are intentionally video-safe rather than ColorScheme roles:
 * they sit directly on arbitrary frames. The user's size, foreground and plate
 * choices apply consistently in the watch page, fullscreen, vertical live and
 * PiP, while this layout continues to own collision-free positioning.
 */
@Composable
internal fun CaptionOverlay(
    cues: List<VttCue>,
    player: ExoPlayer,
    bottomPadding: Dp,
    compact: Boolean,
    textSize: Float,
    textColor: CaptionTextColor,
    background: CaptionBackground,
    /**
     * The cue currently due from a subtitle track inside the media itself.
     *
     * A device file's subtitles have no document to step through - the
     * extractor emits each cue when it is due and withdraws it after - so they
     * arrive already timed and simply replace the polled path below. Everything
     * about how they are drawn, and every appearance setting, is shared.
     */
    embeddedCueText: String? = null,
    modifier: Modifier = Modifier
) {
    val hasEmbedded = embeddedCueText != null
    if (cues.isEmpty() && !hasEmbedded) return

    // Polled off the player rather than the surrounding 500ms progress ticker:
    // at that rate a cue visibly lands after the words it belongs to.
    // Not keyed on cues: a translated track grows while it plays, and starting
    // over with each addition blinked the line on screen.
    var polled by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cues, player, hasEmbedded) {
        if (hasEmbedded) return@LaunchedEffect
        while (isActive) {
            polled = WebVttParser.cueAt(cues, player.currentPosition)?.text
            delay(100)
        }
    }
    val text = embeddedCueText ?: polled

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Crossfade(
            targetState = text,
            animationSpec = tween(150),
            label = "captionCue",
            modifier = Modifier.padding(horizontal = 16.dp)
        ) { cue ->
            if (cue != null) {
                val baseStyle = if (compact) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.titleMedium
                }
                val foreground = when (textColor) {
                    CaptionTextColor.WHITE -> Color.White
                    CaptionTextColor.YELLOW -> Color.Yellow
                }
                val plateAlpha = when (background) {
                    CaptionBackground.NONE -> 0f
                    CaptionBackground.TRANSLUCENT -> 0.75f
                    CaptionBackground.SOLID -> 0.95f
                }
                Box(
                    modifier = Modifier.padding(bottom = bottomPadding),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Text(
                        text = cue,
                        color = foreground,
                        style = baseStyle.copy(
                            fontSize = baseStyle.fontSize * textSize,
                            lineHeight = baseStyle.lineHeight * textSize,
                            shadow = if (background == CaptionBackground.NONE) {
                                androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    offset = Offset(1f, 1f),
                                    blurRadius = 4f
                                )
                            } else {
                                null
                            }
                        ),
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(
                                color = Color.Black.copy(alpha = plateAlpha),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(UnstableApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullscreenPlayerContent(
    exoPlayer: ExoPlayer,
    videoId: String,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    /**
     * Every touch on the player is ignored: the chrome, the seek bar, the
     * double-tap seeks, the brightness and volume lanes, pinch-zoom and the
     * swipe out of fullscreen, with back among them. A tap fades in the
     * unlock badge in the corner, and holding that unlocks.
     *
     * The host owns the flag beside its controls state - see
     * [onScreenLockChange] - because locking has to take the chrome away
     * immediately rather than wait for it to auto-hide.
     */
    screenLocked: Boolean,
    onScreenLockChange: (Boolean) -> Unit,
    hasError: Boolean,
    errorMessage: String,
    connectionAdvice: ConnectionAdvice?,
    isLoading: Boolean,
    isBuffering: Boolean,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    progress: Float,
    bufferedProgress: Float = 0f,
    seekPreview: VideoSeekPreview? = null,
    videoTitle: String,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit = {},
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onBack: () -> Unit,
    onFullscreenToggle: () -> Unit,
    onSettings: () -> Unit,
    chapters: List<VideoChapter> = emptyList(),
    sponsorSegments: List<SponsorSegment> = emptyList(),
    onOpenChapters: () -> Unit = {},
    /** Jumps to a chapter, for a double or triple tap on the chapter chip. */
    onChapterJump: (VideoChapter) -> Unit,
    captionsActive: Boolean = false,
    onCaptionsClick: () -> Unit = {},
    captionCues: List<VttCue> = emptyList(),
    embeddedCueText: String? = null,
    captionTextSize: Float = CAPTION_TEXT_SCALE_DEFAULT,
    captionTextColor: CaptionTextColor = CaptionTextColor.WHITE,
    captionBackground: CaptionBackground = CaptionBackground.TRANSLUCENT,
    /**
     * Playlist transport and the way into the queue. Fullscreen is where a
     * playlist is most likely to be watched end to end, and leaving fullscreen
     * to reach the list would put the video back in a box to do it.
     */
    showQueueControls: Boolean = false,
    hasPreviousInQueue: Boolean = false,
    hasNextInQueue: Boolean = false,
    onPreviousInQueue: () -> Unit = {},
    onNextInQueue: () -> Unit = {},
    /**
     * What flanks play and pause. [showQueueControls] is the shipped Skip
     * behaviour: a running playlist replaces the skip buttons. Other modes
     * draw previous and next even when there is no playlist.
     */
    centreButtons: com.ivor.ivormusic.data.VideoCentreButtons =
        com.ivor.ivormusic.data.VideoCentreButtons.SKIP,
    /** Skip mode on fullscreen still shows the skip buttons when nothing is queued. */
    showSkipInSkipMode: Boolean = true,
    skipSeconds: Int = 10,
    timeDisplay: com.ivor.ivormusic.data.VideoTimeDisplay =
        com.ivor.ivormusic.data.VideoTimeDisplay.ELAPSED_TOTAL,
    /** The rate the video plays at, for when it ends. */
    playbackSpeed: Float = 1f,
    showCaptionsButton: Boolean = true,
    showFullscreenButton: Boolean = true,
    showLockButton: Boolean = true,
    showPipButton: Boolean = false,
    showSpeedButton: Boolean = false,
    speedLabel: String = "",
    onPipClick: () -> Unit = {},
    onSpeedClick: () -> Unit = {},
    isLive: Boolean = false,
    /**
     * Distance behind the newest media the player deliberately holds - the
     * live edge itself, not slack. See VideoPlayerViewModel.liveTargetOffsetMs.
     */
    liveTargetOffsetMs: Long = 0L,
    /** Jump to the live edge of the DVR window. */
    onSeekToLive: () -> Unit = {},
    /**
     * Width to keep clear on the trailing edge so the video sits beside the
     * docked chat column instead of centred underneath it. Only worth doing for
     * a portrait source: a 16:9 video already spans the screen, and shrinking
     * it to dodge an overlay that mostly covers letterbox bars would lose more
     * than it gains.
     */
    videoEndPadding: Dp = 0.dp,
    /**
     * True when fullscreen is being shown upright, for a vertical video.
     *
     * The top bar was laid out for a landscape window and does not fit a
     * portrait one: a back button, a title and up to five actions on a single
     * line need more width than a phone has on its short edge, so the title
     * collapses to nothing and the actions still run off the edge. Set, the
     * actions move to a row of their own underneath the title.
     */
    compactChrome: Boolean = false,
    /**
     * Pinch-to-zoom: fill the screen (crop) vs fit inside it.
     *
     * Hoisted to the caller and keyed on the video id there, so opening a new
     * video always starts fitted rather than inheriting the last video's crop.
     * The caller also owns [zoomToFillAvailable]; a request arriving while the
     * crop would exceed it is ignored rather than stored.
     */
    isZoomedToFill: Boolean = false,
    onZoomedToFillChange: (Boolean) -> Unit = {},
    /**
     * False when filling would crop past [MAX_ACCEPTABLE_CROP] - a portrait
     * source in a landscape window - so those keep their letterbox. True for
     * unknown shapes, where the common case is a landscape upload.
     */
    zoomToFillAvailable: Boolean = true,
    /**
     * The video's shape as the page knows it. Required, not defaulted: with
     * Smooth motion's graph installed the player reports no size, and without
     * this the frame has no shape to fit or zoom (keepKnownAspectRatio).
     */
    videoAspectRatio: Float?,
    onRetry: (() -> Unit)? = null
) {
    // Stable shapes to prevent "square flash"
    val stableShapes = IconButtonDefaults.shapes()

    // The top-bar actions, defined once and placed either beside the title or
    // on a line of their own. Only immediate viewing controls live over the
    // moving frame; everything secondary is in Playback settings.
    val topBarActions: @Composable RowScope.() -> Unit = {
        if (showCaptionsButton) {
            FilledTonalIconButton(
                onClick = onCaptionsClick,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (captionsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                    contentColor = if (captionsActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onMediaScrim
                ),
                shapes = stableShapes
            ) {
                Icon(
                    if (captionsActive) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                    contentDescription = stringResource(R.string.vp_captions)
                )
            }
        }

        if (showSpeedButton) {
            PlayerSpeedButton(label = speedLabel, onClick = onSpeedClick, shapes = stableShapes)
        }

        if (showLockButton) {
            FilledTonalIconButton(
                onClick = { onScreenLockChange(true) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                    contentColor = MaterialTheme.colorScheme.onMediaScrim
                ),
                shapes = stableShapes
            ) {
                Icon(Icons.Rounded.Lock, stringResource(R.string.vp_lock_screen))
            }
        }

        FilledIconButton(
            onClick = onSettings,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                contentColor = MaterialTheme.colorScheme.onMediaScrim
            ),
            shapes = stableShapes
        ) {
            Icon(Icons.Rounded.Settings, "Playback settings")
        }

        if (showPipButton) {
            PlayerPipButton(onClick = onPipClick, shapes = stableShapes)
        }

        if (showFullscreenButton) {
            FilledIconButton(
                onClick = onFullscreenToggle,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                    contentColor = MaterialTheme.colorScheme.onMediaScrim
                ),
                shapes = stableShapes
            ) {
                Icon(Icons.Rounded.FullscreenExit, "Exit Fullscreen")
            }
        }
    }

    // The requested mode only takes while the crop stays acceptable. A late
    // aspect arrival (or a docked chat column narrowing the window) can revoke
    // availability under a live request, and the picture must follow rather
    // than sit zoomed past the threshold.
    val zoomedToFillActive = isZoomedToFill && zoomToFillAvailable

    // Transient confirmation of the display mode ("Zoomed to fill" /
    // "Original"). Shown only on a flip inside one video: the effect below
    // runs on every composition source change, including entering fullscreen
    // and opening the next video, and neither of those is a flip.
    var zoomPillMode by remember { mutableStateOf<Boolean?>(null) }
    var lastZoomPillSource by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(videoId, zoomedToFillActive) {
        val last = lastZoomPillSource
        lastZoomPillSource = videoId to zoomedToFillActive
        if (last?.first == videoId && last.second != zoomedToFillActive) {
            zoomPillMode = zoomedToFillActive
            delay(ZOOM_PILL_VISIBLE_MS)
            zoomPillMode = null
        } else {
            // A new video must never inherit a pill still up for the old one.
            zoomPillMode = null
        }
    }

    // The gesture detector is keyed on stable flags rather than this lambda
    // (see PlayerGestureSurface), so it must only close over state holders -
    // never the availability boolean itself, which arrives after the first
    // frame decodes.
    val zoomAvailableNow by rememberUpdatedState(zoomToFillAvailable)
    val zoomChangeNow by rememberUpdatedState(onZoomedToFillChange)

    // The lock's own transient UI. The flag itself is the host's: it clears on
    // leaving fullscreen, and it takes the chrome with it, so it cannot live
    // here without the host knowing.
    var lockConfirmed by remember(videoId) { mutableStateOf(false) }
    var unlockBadgeVisible by remember(videoId) { mutableStateOf(false) }
    var unlockBadgePulse by remember(videoId) { mutableIntStateOf(0) }
    var unlockHolding by remember(videoId) { mutableStateOf(false) }
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val revealUnlockBadge = {
        unlockBadgeVisible = true
        unlockBadgePulse++
    }

    // Locking says so once, because the lock hides the very chrome it was
    // pressed on: without this the first thing that happens is nothing at all.
    // The pill is also where the gesture gets taught - a tap reveals it again.
    LaunchedEffect(screenLocked, videoId) {
        // Nothing the lock showed outlives it, reset first so an early reveal
        // cannot be cut short by the pill's own timer running out. It also
        // clears a hold the badge never reported as finished: a hold that
        // unlocks leaves the badge exiting with the finger still down, and the
        // badge is gone before it can say so.
        lockConfirmed = false
        unlockBadgeVisible = false
        unlockHolding = false
        if (screenLocked) {
            lockConfirmed = true
            delay(SCREEN_LOCK_CONFIRM_MS)
            lockConfirmed = false
        }
    }

    // The badge goes away on its own, and never while it is being held: the
    // three seconds start at the reveal and again if a hold is let go, so the
    // clock never runs out under a finger that is still working.
    LaunchedEffect(unlockBadgeVisible, unlockBadgePulse, unlockHolding) {
        if (unlockBadgeVisible && !unlockHolding) {
            delay(SCREEN_LOCK_HINT_MS)
            unlockBadgeVisible = false
        }
    }

    // Back is the lock's other way in. It must not leave fullscreen or dismiss
    // the player - that is half the point of locking - so it reveals the badge
    // instead. Registered after the overlay's minimize handler from here, which
    // is inside it, so while the lock is on this one wins.
    BackHandler(enabled = screenLocked) { revealUnlockBadge() }

    // Speed captured when a hold-to-2x begins, restored when the finger lifts
    var speedBeforeBoost by remember { mutableFloatStateOf(1f) }

    // Hold captions off the gesture bar / bottom bezel, and lift them over the
    // bottom bar while the controls are up.
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // While the lock is on the chrome is gone and stays gone. The controls
    // auto-hide on a timer, so a lock that left its own button tappable for the
    // three seconds that took would not be locked; the host clears the flag
    // when the lock is pressed, and this keeps the drawing honest either way.
    val chromeVisible = showControls && !screenLocked
    val captionLift = animateDpAsState(
        // Portrait's bottom bar is a line taller and sits further off the edge,
        // so the clearance the landscape band needs is not enough here.
        targetValue = if (chromeVisible) {
            maxOf(if (compactChrome) FULLSCREEN_COMPACT_BOTTOM_BAR else 112.dp, navBarInset + 24.dp)
        } else {
            navBarInset + 24.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "captionLift"
    )

    // Animated so the video slides aside as chat docks rather than jumping.
    val chatInsetAnimated by animateDpAsState(
        targetValue = videoEndPadding,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "videoEndPadding"
    )

    PlayerGestureSurface(
        onToggleControls = onToggleControls,
        onSeekBackward = onSeekBackward,
        onSeekForward = onSeekForward,
        onTogglePlayPause = onPlayPause,
        isPlaying = isPlaying,
        fullscreenGesturesEnabled = true,
        // Locked, every detector stands down and a tap is reported here instead
        // so it can reveal the unlock badge rather than do nothing at all.
        touchLocked = screenLocked,
        onLockedSurfaceTap = { revealUnlockBadge() },
        onZoomedToFillChange = { want ->
            // Pinching closed always lands: fit is available everywhere. A
            // pinch open past the crop threshold is ignored rather than
            // stored, so a later rotation cannot surface a stale request.
            if (!want || zoomAvailableNow) zoomChangeNow(want)
        },
        zoomPillMode = zoomPillMode,
        onSpeedBoostStart = {
            speedBeforeBoost = exoPlayer.playbackParameters.speed
            exoPlayer.setPlaybackSpeed(2f)
        },
        onSpeedBoostChange = { exoPlayer.setPlaybackSpeed(it) },
        onSpeedBoostEnd = { exoPlayer.setPlaybackSpeed(speedBeforeBoost) },
        // Swipe down the middle of the video to come back to portrait, the
        // mirror of the swipe up that got here. Same callback as the toolbar's
        // fullscreen button.
        onExitFullscreen = onFullscreenToggle
    ) {
        // Video View
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    disableBuiltInSubtitles()
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerView.player = exoPlayer
                playerView.resizeMode = if (zoomedToFillActive) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                // After the bind and the mode: setPlayer resets the frame's shape.
                playerView.keepKnownAspectRatio(videoAspectRatio)
            },
            // Hand the surface back before this view is destroyed - the same
            // ExoPlayer is also rendered by the mini and PiP PlayerViews.
            onRelease = { playerView ->
                playerView.player = null
                playerView.releaseKnownAspectRatio()
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(end = chatInsetAnimated)
        )

        CaptionOverlay(
            cues = captionCues,
            embeddedCueText = embeddedCueText,
            player = exoPlayer,
            bottomPadding = captionLift.value,
            compact = false,
            textSize = captionTextSize,
            textColor = captionTextColor,
            background = captionBackground
        )

        // Overlays
        if (hasError) {
            ErrorOverlay(errorMessage, connectionAdvice, onRetry)
        } else if (isLoading || (isBuffering && !showControls)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
        }
        
        // Controls
        AnimatedVisibility(
            visible = showControls && !screenLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            ) {
                // Top Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(colors = listOf(Color.Black.copy(0.7f), Color.Transparent)))
                        // The video runs into the camera cutout (the window
                        // draws there on every edge), so the scrim does too,
                        // but Back, the title and the actions stand clear of
                        // it: on a phone on its side the notch sits on the
                        // short edge right beside them. Zero where there is
                        // no cutout on that edge, so nothing moves there.
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                            )
                        )
                        .padding(
                            horizontal = if (compactChrome) 16.dp else 24.dp,
                            vertical = 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledIconButton(
                                onClick = onBack,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                                    contentColor = MaterialTheme.colorScheme.onMediaScrim
                                ),
                                shapes = stableShapes
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                            Text(
                                text = videoTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onMediaScrim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            )
                        }

                        // Landscape keeps the single row it always had. In
                        // portrait these move to the bottom bar - see below.
                        if (!compactChrome) topBarActions()
                    }
                    // Watching together: who with, and the reactions.
                    com.ivor.ivormusic.ui.friends.rememberRoomOf(video = true)?.let { room ->
                        com.ivor.ivormusic.ui.friends.RoomPill(room, Modifier.align(Alignment.CenterHorizontally))
                    }
                }
                
                // Familiar transport stays at the visual centre of the video.
                // Expressiveness belongs to the primary control's motion, not
                // to a large permanent container covering the frame.
                PlayerCentreTransport(
                    centre = centreButtons,
                    showSkipInSkipMode = showSkipInSkipMode,
                    queueActive = showQueueControls,
                    hasPrevious = hasPreviousInQueue,
                    hasNext = hasNextInQueue,
                    skipSeconds = skipSeconds,
                    onPrevious = onPreviousInQueue,
                    onNext = onNextInQueue,
                    onSeekBackward = onSeekBackward,
                    onSeekForward = onSeekForward,
                    endButtonSize = 54.dp,
                    spacing = if (centreButtons == com.ivor.ivormusic.data.VideoCentreButtons.BOTH) 12.dp else 28.dp,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    ExpressivePlayPauseButton(
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        onClick = onPlayPause,
                        size = 74.dp,
                    )
                }

                // Low-weight utilities and a full-width timeline hug the edge.
                // They remain discoverable without becoming the visual subject.
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                        // Seek bar and buttons clear of the cutout, scrim
                        // under it - see the top bar.
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                            )
                        )
                        .padding(
                            // A phone's short edge has no width to give away, so
                            // the gutter narrows with the chrome.
                            start = if (compactChrome) 16.dp else 24.dp,
                            end = if (compactChrome) 16.dp else 24.dp,
                            top = 18.dp,
                            // System bars are hidden here, so the navigationBars
                            // inset reads zero and the row would otherwise sit on
                            // the very bottom edge - underneath the gesture bar
                            // on the taller portrait window, where the thumb
                            // reaching for the seek bar swipes the app away.
                            bottom = if (compactChrome) 32.dp else 18.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (compactChrome) 4.dp else 8.dp)
                ) {
                    if (compactChrome) {
                        // Portrait puts the viewing controls down here rather
                        // than on a second line under the title.
                        //
                        // Landscape has width for them beside the title and is
                        // left alone. Portrait does not: they were pushed onto
                        // a row of their own, which left a stray right-aligned
                        // cluster hanging under the title and put every control
                        // on this screen at the far end of a tall window, out of
                        // reach of the hand holding it. The bottom band is where
                        // the thumb already is, and where the seek bar this
                        // shares a gutter with already sits.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(
                                space = 8.dp,
                                alignment = Alignment.End
                            ),
                            content = topBarActions
                        )

                        // Portrait: the readout takes a line of its own so the
                        // seek bar can have the full width. Flanking labels cost
                        // it roughly two fifths of a phone's short edge, which
                        // left the bar too short to scrub accurately and pushed
                        // the total hard against the end of the track.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!isLive) {
                                Text(
                                    text = videoElapsedReadout(
                                        currentPosition, duration,
                                        timeDisplay == com.ivor.ivormusic.data.VideoTimeDisplay.ELAPSED_REMAINING,
                                        combined = true
                                    ),
                                    color = MaterialTheme.colorScheme.onMediaScrim,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            if (chapters.isNotEmpty()) {
                                ChapterTitleChip(
                                    chapters = chapters,
                                    currentPositionMs = currentPosition,
                                    onClick = onOpenChapters,
                                    onJump = onChapterJump
                                )
                            }
                            if (isLive) {
                                LiveEdgeChip(
                                    behindLiveMs = liveWindowOffsetMs(
                                        duration, currentPosition, liveTargetOffsetMs
                                    ),
                                    onClick = onSeekToLive
                                )
                            }
                        }

                        PlayerSeekBar(
                            mediaId = videoId,
                            progress = progress,
                            bufferedProgress = bufferedProgress,
                            onSeek = onSeek,
                            modifier = Modifier.fillMaxWidth(),
                            chapters = chapters,
                            sponsorSegments = sponsorSegments,
                            durationMs = duration,
                            seekPreview = seekPreview,
                            showSeekPreview = !isLive,
                            onScrubbingChanged = onScrubbingChanged,
                        )
                    } else {
                        if (chapters.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChapterTitleChip(
                                    chapters = chapters,
                                    currentPositionMs = currentPosition,
                                    onClick = onOpenChapters,
                                    onJump = onChapterJump
                                )
                                Spacer(Modifier.weight(1f))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // A live stream's position is an offset into the DVR
                            // window, not a place in a video, so the elapsed
                            // readout means nothing to the viewer.
                            if (!isLive) {
                                Text(
                                    formatDuration(currentPosition),
                                    color = MaterialTheme.colorScheme.onMediaScrim,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            PlayerSeekBar(
                                mediaId = videoId,
                                progress = progress,
                                bufferedProgress = bufferedProgress,
                                onSeek = onSeek,
                                modifier = Modifier.weight(1f),
                                chapters = chapters,
                                sponsorSegments = sponsorSegments,
                                durationMs = duration,
                                seekPreview = seekPreview,
                                showSeekPreview = !isLive,
                                onScrubbingChanged = onScrubbingChanged,
                            )

                            if (isLive) {
                                LiveEdgeChip(
                                    // Unknown windows omit the offset until the timeline arrives.
                                    behindLiveMs = liveWindowOffsetMs(
                                        duration, currentPosition, liveTargetOffsetMs
                                    ),
                                    onClick = onSeekToLive
                                )
                            } else {
                                Text(
                                    videoEndText(currentPosition, duration, timeDisplay, playbackSpeed),
                                    color = MaterialTheme.colorScheme.onMediaScrim,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        // What the others in the room throw over the picture, controls or not.
        com.ivor.ivormusic.ui.friends.RoomReactions(Modifier.fillMaxSize())

        // The lock's own feedback, centred where nothing else on the frame is.
        // It is not interactive and not a way out: it exists because the lock
        // hides its own button, so without it the first thing that happens on
        // locking is nothing at all.
        AnimatedVisibility(
            visible = lockConfirmed,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                initialScale = 0.85f
            ),
            exit = fadeOut(tween(durationMillis = 140)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            ScreenLockedPill()
        }

        // While locked this is the one thing the screen still answers. A tap
        // (or a back press) fades it in, and holding the badge for
        // SCREEN_LOCK_HOLD_MS unlocks. Drawn outside the gesture surface, in a
        // subtree of its own, so it is the only hit under its own corner.
        AnimatedVisibility(
            visible = screenLocked && unlockBadgeVisible,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                initialScale = 0.8f
            ),
            exit = fadeOut(tween(durationMillis = 140)) + scaleOut(
                animationSpec = tween(durationMillis = 140),
                targetScale = 0.92f
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(
                    WindowInsets.displayCutout.only(
                        WindowInsetsSides.Start + WindowInsetsSides.Bottom
                    )
                )
                .padding(
                    start = if (compactChrome) 16.dp else 24.dp,
                    // The system bars are hidden here, so the inset reads zero:
                    // these stand off the gesture bar the way the chrome's own
                    // bottom row does (FULLSCREEN_COMPACT_BOTTOM_BAR).
                    bottom = if (compactChrome) 32.dp else 20.dp
                )
        ) {
            ScreenUnlockBadge(
                onHoldChange = { unlockHolding = it },
                onUnlock = {
                    haptics.confirm()
                    onScreenLockChange(false)
                }
            )
        }

        // A TalkBack user cannot reveal the badge: a single tap activates the
        // focused node rather than the surface, so a badge that is not on
        // screen is a badge they cannot reach, and a locked screen they cannot
        // leave. While it is hidden the unlock action is carried by a node
        // nothing can see or brush - one point of it - so the screen reader has
        // the way out the tap gives everyone else.
        if (screenLocked && !unlockBadgeVisible) {
            val unlockLabel = stringResource(R.string.vp_unlock_screen)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = if (compactChrome) 16.dp else 24.dp,
                        bottom = if (compactChrome) 32.dp else 20.dp
                    )
                    .size(1.dp)
                    .semantics {
                        contentDescription = unlockLabel
                        customActions = listOf(
                            CustomAccessibilityAction(unlockLabel) {
                                haptics.confirm()
                                onScreenLockChange(false)
                                true
                            }
                        )
                    }
            )
        }
    }
}

@kotlin.OptIn(UnstableApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PortraitPlayerContent(
    exoPlayer: ExoPlayer,
    videoId: String,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    hasError: Boolean,
    errorMessage: String,
    connectionAdvice: ConnectionAdvice?,
    isLoading: Boolean,
    isBuffering: Boolean,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    progress: Float,
    bufferedProgress: Float = 0f,
    seekPreview: VideoSeekPreview? = null,
    videoTitle: String,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit = {},
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onBack: () -> Unit,
    onFullscreenToggle: () -> Unit,
    onSettings: () -> Unit,
    chapters: List<VideoChapter> = emptyList(),
    sponsorSegments: List<SponsorSegment> = emptyList(),
    onOpenChapters: () -> Unit = {},
    /** Jumps to a chapter, for a double or triple tap on the chapter chip. */
    onChapterJump: (VideoChapter) -> Unit,
    captionsActive: Boolean = false,
    onCaptionsClick: () -> Unit = {},
    captionCues: List<VttCue> = emptyList(),
    embeddedCueText: String? = null,
    captionTextSize: Float = CAPTION_TEXT_SCALE_DEFAULT,
    captionTextColor: CaptionTextColor = CaptionTextColor.WHITE,
    captionBackground: CaptionBackground = CaptionBackground.TRANSLUCENT,
    isLive: Boolean = false,
    /**
     * Distance behind the newest media the player deliberately holds - the
     * live edge itself, not slack. See VideoPlayerViewModel.liveTargetOffsetMs.
     */
    liveTargetOffsetMs: Long = 0L,
    /** Jump to the live edge of the DVR window. */
    onSeekToLive: () -> Unit = {},
    /**
     * Shown only for a portrait live stream. Returns to the full-bleed vertical
     * layout the stream opened in.
     *
     * A portrait VOD gets no such button, deliberately: the watch page's box now
     * takes the shape of the video, so the page is a reasonable home for it, and
     * the full-bleed layout is built around live chat with nothing to say on a
     * finished video.
     */
    /**
     * Playlist transport. Composed only while a queue is running - see
     * [QueueSkipButton].
     */
    showQueueControls: Boolean = false,
    hasPreviousInQueue: Boolean = false,
    hasNextInQueue: Boolean = false,
    onPreviousInQueue: () -> Unit = {},
    onNextInQueue: () -> Unit = {},
    centreButtons: com.ivor.ivormusic.data.VideoCentreButtons =
        com.ivor.ivormusic.data.VideoCentreButtons.SKIP,
    /** Portrait's shipped Skip mode shows no skip buttons unless a playlist is running. */
    showSkipInSkipMode: Boolean = false,
    skipSeconds: Int = 10,
    timeDisplay: com.ivor.ivormusic.data.VideoTimeDisplay =
        com.ivor.ivormusic.data.VideoTimeDisplay.ELAPSED_TOTAL,
    /** The rate the video plays at, for when it ends. */
    playbackSpeed: Float = 1f,
    showCaptionsButton: Boolean = true,
    showFullscreenButton: Boolean = true,
    showPipButton: Boolean = false,
    showSpeedButton: Boolean = false,
    speedLabel: String = "",
    onPipClick: () -> Unit = {},
    onSpeedClick: () -> Unit = {},
    minimizeDragEnabled: Boolean = false,
    onMinimizeDragDelta: (Float) -> Unit = {},
    onMinimizeDragRelease: (Float) -> Unit = {},
    /**
     * Draw into a TextureView so the minimize transition can clip and fade
     * this box as the page grows out of and shrinks into the mini bar. False
     * for an HDR rendition, which needs the SurfaceView and takes the curtain
     * transition instead - see portrait_video_surface.xml.
     */
    useTextureSurface: Boolean = true,
    /**
     * Whether this view draws the picture right now. The minimize transition
     * hands the player's surface between this box and the mini bar's frame
     * mid-animation (see bindVideoSurface); anywhere else it is always this one.
     */
    holdsVideoSurface: () -> Boolean = { true },
    onRetry: (() -> Unit)? = null
) {
    // Stable shapes
    val stableShapes = IconButtonDefaults.shapes()

    // Speed captured when a hold-to-2x begins, restored when the finger lifts
    var speedBeforeBoost by remember { mutableFloatStateOf(1f) }

    // Same caption lift as fullscreen, scaled to the smaller inline video box
    val captionLift = animateDpAsState(
        targetValue = if (showControls) 64.dp else 12.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "captionLift"
    )

    PlayerGestureSurface(
        onToggleControls = onToggleControls,
        onSeekBackward = onSeekBackward,
        onSeekForward = onSeekForward,
        onTogglePlayPause = onPlayPause,
        isPlaying = isPlaying,
        onSpeedBoostStart = {
            speedBeforeBoost = exoPlayer.playbackParameters.speed
            exoPlayer.setPlaybackSpeed(2f)
        },
        onSpeedBoostChange = { exoPlayer.setPlaybackSpeed(it) },
        onSpeedBoostEnd = { exoPlayer.setPlaybackSpeed(speedBeforeBoost) },
        minimizeDragEnabled = minimizeDragEnabled,
        onMinimizeDragDelta = onMinimizeDragDelta,
        onMinimizeDragRelease = onMinimizeDragRelease,
        // Swipe up on the video to go fullscreen. Down already minimizes, so
        // the surface now answers both directions.
        onEnterFullscreen = onFullscreenToggle
    ) {
        // Keyed on the surface type: it is fixed in PlayerView's constructor,
        // so changing it has to build a new view rather than update this one.
        // Only an HDR rendition arriving or leaving flips it, and that already
        // re-prepares playback.
        key(useTextureSurface) {
            AndroidView(
                factory = { ctx ->
                    val view = if (useTextureSurface) {
                        LayoutInflater.from(ctx)
                            .inflate(R.layout.portrait_video_surface, null) as PlayerView
                    } else {
                        PlayerView(ctx).apply { useController = false }
                    }
                    // Bound in update, which runs straight after this and
                    // decides whether this box or the mini bar holds the surface.
                    view.apply {
                        disableBuiltInSubtitles()
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { playerView ->
                    // Reading holdsVideoSurface here re-runs this block, not the
                    // page, when the minimize transition moves the picture.
                    playerView.bindVideoSurface(exoPlayer, holdsVideoSurface())
                },
                // Hand the surface back before this view is destroyed - the same
                // ExoPlayer is also rendered by the mini and PiP PlayerViews.
                onRelease = { playerView -> playerView.player = null },
                modifier = Modifier.fillMaxSize()
            )
        }

        CaptionOverlay(
            cues = captionCues,
            embeddedCueText = embeddedCueText,
            player = exoPlayer,
            bottomPadding = captionLift.value,
            compact = true,
            textSize = captionTextSize,
            textColor = captionTextColor,
            background = captionBackground
        )

        com.ivor.ivormusic.ui.friends.RoomReactions(Modifier.fillMaxSize())
        if (hasError) ErrorOverlay(errorMessage, connectionAdvice, onRetry)
        if (isLoading || (isBuffering && !showControls)) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ContainedLoadingIndicator()
        }
        
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
            ) {
                // Top
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledIconButton(
                        onClick = onBack,
                         colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                            contentColor = MaterialTheme.colorScheme.onMediaScrim
                        ),
                        shapes = stableShapes
                    ) {
                         Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                    
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showCaptionsButton) {
                            FilledTonalIconButton(
                                onClick = onCaptionsClick,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (captionsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                                    contentColor = if (captionsActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onMediaScrim
                                ),
                                shapes = stableShapes
                            ) {
                                Icon(
                                    if (captionsActive) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                                    contentDescription = stringResource(R.string.vp_captions)
                                )
                            }
                        }
                        if (showSpeedButton) {
                            PlayerSpeedButton(label = speedLabel, onClick = onSpeedClick, shapes = stableShapes)
                        }
                        FilledIconButton(
                            onClick = onSettings,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                                contentColor = MaterialTheme.colorScheme.onMediaScrim
                            ),
                            shapes = stableShapes
                        ) {
                            Icon(Icons.Rounded.Settings, "Playback settings")
                        }
                        if (showPipButton) {
                            PlayerPipButton(onClick = onPipClick, shapes = stableShapes)
                        }
                        if (showFullscreenButton) {
                            FilledIconButton(
                                onClick = onFullscreenToggle,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
                                    contentColor = MaterialTheme.colorScheme.onMediaScrim
                                ),
                                shapes = stableShapes
                            ) {
                                Icon(Icons.Rounded.Fullscreen, "Fullscreen")
                            }
                        }
                    }
                }
                
                // The bottom scrim, under the transport: drawn over it, it
                // darkened the lower half of the play button.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(0.8f))))
                )

                // Center
                PlayerCentreTransport(
                    centre = centreButtons,
                    showSkipInSkipMode = showSkipInSkipMode,
                    queueActive = showQueueControls,
                    hasPrevious = hasPreviousInQueue,
                    hasNext = hasNextInQueue,
                    skipSeconds = skipSeconds,
                    onPrevious = onPreviousInQueue,
                    onNext = onNextInQueue,
                    onSeekBackward = onSeekBackward,
                    onSeekForward = onSeekForward,
                    endButtonSize = 48.dp,
                    spacing = if (centreButtons == com.ivor.ivormusic.data.VideoCentreButtons.BOTH) 12.dp else 24.dp,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    ExpressivePlayPauseButton(
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        onClick = onPlayPause
                    )
                }
                
                // Bottom
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        // The seek bar's own touch height is the room below it.
                        .padding(start = 16.dp, end = 16.dp, bottom = 2.dp)
                ) {
                    // The times and the chapter share a line, so the bar under
                    // them has the whole width - see portrait fullscreen.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!isLive) {
                            Text(
                                text = formatDuration(currentPosition) + " / " +
                                    videoEndText(currentPosition, duration, timeDisplay, playbackSpeed),
                                color = MaterialTheme.colorScheme.onMediaScrim,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (chapters.isNotEmpty()) {
                            ChapterTitleChip(
                                chapters = chapters,
                                currentPositionMs = currentPosition,
                                onClick = onOpenChapters,
                                onJump = onChapterJump
                            )
                        }
                        if (isLive) {
                            LiveEdgeChip(
                                // Unknown windows omit the offset until the timeline arrives.
                                behindLiveMs = liveWindowOffsetMs(
                                    duration, currentPosition, liveTargetOffsetMs
                                ),
                                onClick = onSeekToLive
                            )
                        }
                    }
                    PlayerSeekBar(
                        mediaId = videoId,
                        progress = progress,
                        bufferedProgress = bufferedProgress,
                        onSeek = onSeek,
                        modifier = Modifier.fillMaxWidth(),
                        chapters = chapters,
                        sponsorSegments = sponsorSegments,
                        durationMs = duration,
                        seekPreview = seekPreview,
                        showSeekPreview = !isLive,
                        onScrubbingChanged = onScrubbingChanged,
                    )
                }
            }
        }
    }
}

/** Time distance close enough to confirm that the position poll observed a seek. */
private const val SEEK_CONFIRM_TOLERANCE_MS = 1_000f

/** Clear space each side of the seek bar's thumb. */
private val SEEK_THUMB_GAP = 3.dp

/** Backstop for failed or heavily rounded seeks; prevents a stale optimistic thumb. */
private const val SEEK_COMMIT_TIMEOUT_MS = 1_500L

/**
 * Distance from the newest seekable media beside LIVE. The dot is active at
 * the edge; while behind, tapping the chip returns to the newest position.
 *
 * [contentTint] is what the chip resolves to when it is *not* at the edge, plus
 * the label color throughout. It defaults to white because the standard player
 * puts this straight on the video; the vertical live player sits it inside a
 * tonal container instead, where white is invisible in a light theme.
 */
@Composable
internal fun LiveEdgeChip(
    behindLiveMs: Long?,
    onClick: () -> Unit,
    contentTint: Color = Color.White
) {
    val atLiveEdge = behindLiveMs == null || behindLiveMs <= LIVE_EDGE_TOLERANCE_MS
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        onClick = onClick,
        enabled = !atLiveEdge
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (atLiveEdge) MaterialTheme.colorScheme.error
                        else contentTint.copy(alpha = 0.6f)
                    )
            )
            if (behindLiveMs != null) {
                Text(
                    text = "−${formatDuration(if (atLiveEdge) 0L else behindLiveMs)}",
                    color = contentTint,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
            Text(
                text = stringResource(R.string.badge_live),
                color = if (atLiveEdge) contentTint else contentTint.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Scrubbing seek bar. While the user drags, the thumb follows a local value and
 * the player is NOT touched, so we don't kick off a buffer/fetch on every pixel.
 * The actual seek fires once, on release (onValueChangeFinished). The 500ms
 * progress poll from the parent is ignored during the drag to avoid the thumb
 * fighting the finger.
 *
 * [onTonalSurface] switches the track and tick colors from the white-on-video
 * set to ColorScheme roles. The standard player draws this straight onto the
 * frame, where white is the only thing that reads on any video; the vertical
 * live player floats it inside a surfaceContainer, where white would disappear
 * in a light theme.
 */
@Composable
internal fun PlayerSeekBar(
    mediaId: String,
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bufferedProgress: Float = 0f,
    chapters: List<VideoChapter> = emptyList(),
    durationMs: Long = 0L,
    seekPreview: VideoSeekPreview? = null,
    showSeekPreview: Boolean = true,
    onScrubbingChanged: (Boolean) -> Unit = {},
    onTonalSurface: Boolean = false,
    sponsorSegments: List<SponsorSegment> = emptyList()
) {
    var isScrubbing by remember(mediaId) { mutableStateOf(false) }
    var scrubValue by remember(mediaId) { mutableFloatStateOf(0f) }
    var committedSeekValue by remember(mediaId) { mutableStateOf<Float?>(null) }
    val currentScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    val externalProgress = progress.coerceIn(0f, 1f)
    val displayedProgress = when {
        isScrubbing -> scrubValue
        committedSeekValue != null -> committedSeekValue ?: externalProgress
        else -> externalProgress
    }

    // A seek changes ExoPlayer immediately, but the StateFlow feeding this
    // composable is sampled twice a second. Hold the committed value until the
    // poll catches up so the thumb never flashes back to the pre-seek position.
    LaunchedEffect(externalProgress, mediaId) {
        val target = committedSeekValue ?: return@LaunchedEffect
        val distanceMs = abs(externalProgress - target) * durationMs.toFloat()
        if (distanceMs <= SEEK_CONFIRM_TOLERANCE_MS) {
            committedSeekValue = null
        }
    }
    LaunchedEffect(committedSeekValue, mediaId) {
        val target = committedSeekValue ?: return@LaunchedEffect
        delay(SEEK_COMMIT_TIMEOUT_MS)
        if (committedSeekValue == target) committedSeekValue = null
    }
    DisposableEffect(mediaId) {
        onDispose { currentScrubbingChanged(false) }
    }

    val bufferedColor = if (onTonalSurface) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    } else {
        Color.White.copy(alpha = 0.35f)
    }
    val inactiveTrackColor = if (onTonalSurface) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        Color.White.copy(0.3f)
    }
    val tickColor = if (onTonalSurface) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
    } else {
        Color.Black.copy(alpha = 0.85f)
    }
    // Over a video the played part takes the lighter of the accent's two tones:
    // a light theme's primary is a dark colour and sank into a dark frame.
    val scheme = MaterialTheme.colorScheme
    val playedColor = if (onTonalSurface || scheme.primary.luminance() >= scheme.inversePrimary.luminance()) {
        scheme.primary
    } else {
        scheme.inversePrimary
    }
    // Slim at rest, thick under a finger.
    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing) 12.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "seekTrackHeight"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isScrubbing) 32.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "seekThumbHeight"
    )
    val seekInteraction = remember(mediaId) { MutableInteractionSource() }
    val sliderColors = SliderDefaults.colors(
        thumbColor = playedColor,
        activeTrackColor = playedColor,
        inactiveTrackColor = inactiveTrackColor
    )

    // Keep the control's measured height identical before and during a drag.
    // The preview is an overlay: its negative offset changes where it draws,
    // not the space the bottom controls reserve for this seek bar.
    // Material 3 1.5.0-alpha29 removed the value-based Slider that takes a
    // custom track, so the thumb position now lives in a SliderState. With an
    // onValueChange passed, the state stops moving itself; it is mirrored from
    // displayedProgress after every composition and set directly while dragging.
    val sliderState = remember(mediaId) { SliderState(value = displayedProgress) }
    SideEffect { sliderState.value = displayedProgress }

    // The music scrubber's return point, on this bar too: a drag leaves a marker
    // where it started, snaps back onto it, and letting go there cancels the seek
    // - which on a stream is a rebuffer not spent. See ScrubReturnPoint.
    val returnPoint = remember(mediaId) { com.ivor.ivormusic.ui.player.ScrubReturnPoint() }
    val returnMarker = com.ivor.ivormusic.ui.player.rememberScrubReturnMarker(
        returnPoint = returnPoint,
        active = isScrubbing,
        haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    )
    val markerRing = playedColor
    val markerCenter = if (playedColor == scheme.primary) scheme.onPrimary else scheme.scrim
    val density = androidx.compose.ui.platform.LocalDensity.current

    BoxWithConstraints(modifier = modifier.height(48.dp)) {
        val trackWidthPx = constraints.maxWidth
        SideEffect {
            with(density) {
                returnPoint.updateGeometry(
                    trackWidthPx,
                    com.ivor.ivormusic.ui.player.RETURN_SNAP_ENTER.toPx(),
                    com.ivor.ivormusic.ui.player.RETURN_SNAP_EXIT.toPx()
                )
            }
        }
        Slider(
            state = sliderState,
            onValueChange = {
                // Read before isScrubbing flips: this is still the position
                // the drag is leaving from.
                val startedFrom = displayedProgress
                if (!isScrubbing) {
                    isScrubbing = true
                    committedSeekValue = null
                    onScrubbingChanged(true)
                }
                val resolved = returnPoint.follow(it, rangeEnd = 1f) { startedFrom }
                scrubValue = resolved
                sliderState.value = resolved
            },
            onValueChangeFinished = {
                val cancelled = returnPoint.release()
                if (isScrubbing && !cancelled) {
                    val target = scrubValue.coerceIn(0f, 1f)
                    committedSeekValue = target
                    onSeek(target)
                }
                isScrubbing = false
                onScrubbingChanged(false)
            },
            enabled = durationMs > 0L,
            colors = sliderColors,
            interactionSource = seekInteraction,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = seekInteraction,
                    colors = sliderColors,
                    enabled = durationMs > 0L,
                    thumbSize = DpSize(4.dp, thumbHeight)
                )
            },
            track = { sliderState ->
                // The track slot is measured to the slider's actual travel
                // width and placed half a thumb in from either edge. Drawing
                // buffer and chapter marks here keeps them on the same geometry
                // as the gesture, instead of using the wider 48dp touch target.
                Box {
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        modifier = Modifier.height(trackHeight),
                        enabled = durationMs > 0L,
                        colors = sliderColors,
                        // A dot at the end says nothing on a video's length.
                        drawStopIndicator = null,
                        thumbTrackGapSize = SEEK_THUMB_GAP,
                    )
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val centerY = size.height / 2f
                        val buffered = bufferedProgress.coerceIn(0f, 1f)
                        if (buffered > displayedProgress) {
                            // As tall as the track, from the far side of the
                            // thumb's gap. A round cap extends half the stroke
                            // past each endpoint, so both ends are inset by it
                            // and the buffer stays inside the track at 100%.
                            val strokeWidth = size.height
                            val capRadius = strokeWidth / 2f
                            val startX = displayedProgress * size.width +
                                (SEEK_THUMB_GAP + 2.dp).toPx() + capRadius
                            val endX = buffered * size.width - capRadius
                            if (endX > startX) drawLine(
                                color = bufferedColor,
                                start = Offset(startX, centerY),
                                end = Offset(endX, centerY),
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round,
                            )
                        }

                        // Drawn before the chapter ticks so a tick sitting on
                        // a segment boundary stays readable on top of it, and
                        // after the buffer so a segment is not hidden by the
                        // buffered line it overlaps.
                        if (sponsorSegments.isNotEmpty() && durationMs > 0L) {
                            val segmentHeight = size.height
                            sponsorSegments.forEach { segment ->
                                val startFraction =
                                    (segment.startMs.toFloat() / durationMs).coerceIn(0f, 1f)
                                val endFraction =
                                    (segment.endMs.toFloat() / durationMs).coerceIn(0f, 1f)
                                if (endFraction <= startFraction) return@forEach
                                val startX = startFraction * size.width
                                // A very short segment on a long video rounds
                                // to nothing; give it a floor so it stays
                                // visible as a mark rather than vanishing.
                                val width = ((endFraction - startFraction) * size.width)
                                    .coerceAtLeast(2.dp.toPx())
                                drawRect(
                                    color = segment.category.color,
                                    topLeft = Offset(startX, centerY - segmentHeight / 2f),
                                    size = Size(width, segmentHeight)
                                )
                            }
                        }

                        if (chapters.size > 1 && durationMs > 0L) {
                            val half = size.height / 2f
                            val stroke = 2.dp.toPx()
                            chapters.forEach { chapter ->
                                val fraction = chapter.startMs.toFloat() / durationMs.toFloat()
                                if (fraction > 0.001f && fraction < 0.999f) {
                                    val x = fraction * size.width
                                    drawLine(
                                        color = tickColor,
                                        start = Offset(x, centerY - half),
                                        end = Offset(x, centerY + half),
                                        strokeWidth = stroke,
                                    )
                                }
                            }
                        }

                        // Last, so the marker sits over buffer, segments and
                        // chapter ticks; the Slider's thumb still draws above it.
                        drawScrubReturnMarker(
                            returnPoint.markerOrigin, returnMarker, markerRing, markerCenter
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (showSeekPreview && isScrubbing && durationMs > 0L) {
            val previewWidth = if (seekPreview?.isUsable == true) 144.dp else 72.dp
            val previewX = (maxWidth * scrubValue - previewWidth / 2)
                .coerceIn(0.dp, (maxWidth - previewWidth).coerceAtLeast(0.dp))
            SeekPreviewCard(
                preview = seekPreview,
                positionMs = (scrubValue * durationMs).toLong(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = previewX, y = if (seekPreview?.isUsable == true) (-126).dp else (-46).dp)
                    // Measure the card at its natural size, but report only the
                    // seek bar's fixed bounds to the parent. Without this, the
                    // 108dp storyboard card makes the whole bottom row taller
                    // and visibly pushes the slider upward as dragging begins.
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
            )
        }

    }
}

/** Storyboard frame (when available) plus the exact target time while dragging. */
@Composable
private fun SeekPreviewCard(
    preview: VideoSeekPreview?,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    val frame = preview?.frameAt(positionMs)
    val localVideoUri = preview?.localVideoUri
    val context = LocalContext.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.9f),
        contentColor = Color.White,
        shadowElevation = 4.dp,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (localVideoUri != null) {
                LocalVideoSeekFrame(
                    uriString = localVideoUri,
                    positionMs = positionMs,
                )
            } else if (preview != null && frame != null) {
                val frameWidth = 144.dp
                val frameHeight = frameWidth *
                    (preview.frameHeightPx.toFloat() / preview.frameWidthPx.toFloat())
                val pageRequest = remember(
                    frame.pageUrl,
                    preview.frameWidthPx,
                    preview.frameHeightPx,
                    preview.framesPerPageX,
                    preview.framesPerPageY,
                ) {
                    ImageRequest.Builder(context)
                        .data(frame.pageUrl)
                        // Decode at the storyboard's real dimensions rather
                        // than the density-scaled size of the Compose grid.
                        .size(
                            preview.frameWidthPx * preview.framesPerPageX,
                            preview.frameHeightPx * preview.framesPerPageY,
                        )
                        // A long video can have many multi-megabyte pages. The
                        // visible painter already owns the current one; keeping
                        // every page in Coil's memory cache exhausts the 128MB
                        // heap after a scrub across the timeline. Compressed
                        // pages remain on disk, so revisiting one avoids network.
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .allowRgb565(true)
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .size(frameWidth, frameHeight)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                ) {
                    AsyncImage(
                        model = pageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        // `size` is capped by the one-frame parent constraints,
                        // which shrinks the whole storyboard into 144dp and
                        // makes every translated cell except the first blank.
                        // The sprite must retain its full grid dimensions; the
                        // clipped parent is the viewport onto the selected cell.
                        modifier = Modifier
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .requiredSize(
                                frameWidth * preview.framesPerPageX,
                                frameHeight * preview.framesPerPageY,
                            )
                            .offset(
                                x = -(frameWidth * frame.column),
                                y = -(frameHeight * frame.row),
                            )
                    )
                }
            }
            Text(
                text = formatDuration(positionMs),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/**
 * Decode downloaded-video previews locally, one request at a time.
 *
 * Positions are bucketed and briefly debounced because a slider can emit
 * hundreds of values in one drag. The mutex prevents cancelled native decoder
 * calls from piling up; the last good frame remains visible while the next one
 * is extracted. Frames are deliberately small and recycled when replaced.
 */
@Composable
private fun LocalVideoSeekFrame(
    uriString: String,
    positionMs: Long,
) {
    val context = LocalContext.current
    val extractionMutex = remember(uriString) { Mutex() }
    val frameTimeMs = (positionMs.coerceAtLeast(0L) / LOCAL_PREVIEW_BUCKET_MS) *
        LOCAL_PREVIEW_BUCKET_MS
    var bitmap by remember(uriString) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uriString, frameTimeMs) {
        delay(LOCAL_PREVIEW_DEBOUNCE_MS)
        val next = extractionMutex.withLock {
            extractLocalVideoFrame(context, uriString, frameTimeMs)
        }
        if (next != null) bitmap = next
    }

    val displayedBitmap = bitmap
    DisposableEffect(displayedBitmap) {
        onDispose { displayedBitmap?.recycle() }
    }

    Box(
        modifier = Modifier
            .size(LOCAL_PREVIEW_WIDTH, LOCAL_PREVIEW_HEIGHT)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (displayedBitmap != null) {
            Image(
                bitmap = displayedBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ContainedLoadingIndicator(modifier = Modifier.size(28.dp))
        }
    }
}

private suspend fun extractLocalVideoFrame(
    context: Context,
    uriString: String,
    positionMs: Long,
): Bitmap? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        val uri = Uri.parse(uriString)
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return@withContext null
            retriever.setDataSource(path)
        } else {
            retriever.setDataSource(context, uri)
        }
        val encodedWidth = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull()
            ?: LOCAL_PREVIEW_WIDTH_PX
        val encodedHeight = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull()
            ?: LOCAL_PREVIEW_HEIGHT_PX
        val rotation = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull()
            ?: 0
        val (targetWidth, targetHeight) = localPreviewPixelSize(
            encodedWidth = encodedWidth,
            encodedHeight = encodedHeight,
            rotationDegrees = rotation,
        )
        retriever.scaledFrameAtTimeCompat(
            positionMs * 1_000L,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            targetWidth,
            targetHeight,
        )
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        // release(), not close(): close() is API 29.
        runCatching { retriever.release() }
    }
}

private fun localPreviewPixelSize(
    encodedWidth: Int,
    encodedHeight: Int,
    rotationDegrees: Int,
): Pair<Int, Int> {
    if (encodedWidth <= 0 || encodedHeight <= 0) {
        return LOCAL_PREVIEW_WIDTH_PX to LOCAL_PREVIEW_HEIGHT_PX
    }
    val quarterTurn = rotationDegrees.mod(180) != 0
    val displayWidth = if (quarterTurn) encodedHeight else encodedWidth
    val displayHeight = if (quarterTurn) encodedWidth else encodedHeight
    val scale = min(
        LOCAL_PREVIEW_WIDTH_PX.toFloat() / displayWidth.toFloat(),
        LOCAL_PREVIEW_HEIGHT_PX.toFloat() / displayHeight.toFloat(),
    )
    return (displayWidth * scale).roundToInt().coerceAtLeast(1) to
        (displayHeight * scale).roundToInt().coerceAtLeast(1)
}

private const val LOCAL_PREVIEW_BUCKET_MS = 1_000L
private const val LOCAL_PREVIEW_DEBOUNCE_MS = 60L
private const val LOCAL_PREVIEW_WIDTH_PX = 288
private const val LOCAL_PREVIEW_HEIGHT_PX = 162
private val LOCAL_PREVIEW_WIDTH = 144.dp
private val LOCAL_PREVIEW_HEIGHT = 81.dp

/**
 * Pill above the seek bar showing the current chapter title. A tap opens the
 * full chapters list, two taps go to the next chapter and three to the
 * previous one, so chapters can be stepped through without the sheet.
 *
 * The taps are counted rather than detected as gestures: each one restarts a
 * wait of the platform's double-tap window, and what the count is when the
 * wait runs out is what happens. A single tap therefore opens the sheet that
 * window later than it used to. Three taps go back the way the previous
 * button does: to the start of this chapter, or to the one before when this
 * one began less than three seconds ago. TalkBack reaches both jumps through
 * custom actions, since counting taps is not something it can do.
 */
@Composable
private fun ChapterTitleChip(
    chapters: List<VideoChapter>,
    currentPositionMs: Long,
    onClick: () -> Unit,
    onJump: (VideoChapter) -> Unit,
) {
    val index = currentChapterIndex(chapters, currentPositionMs)
    val title = chapters.getOrNull(index)?.title ?: return
    val scope = rememberCoroutineScope()
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val tapWindowMs = LocalViewConfiguration.current.doubleTapTimeoutMillis
    // Read when the wait ends, not when the first tap landed.
    val latestIndex by rememberUpdatedState(index)
    val latestPosition by rememberUpdatedState(currentPositionMs)
    val latestChapters by rememberUpdatedState(chapters)
    val open by rememberUpdatedState(onClick)
    val jump by rememberUpdatedState(onJump)
    var taps by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // What the last jump did, shown in the chip for a moment before the new
    // chapter's title: counted taps give no other sign they were understood,
    // and a chapter whose title is close to the last one's looks like nothing
    // happened.
    var notice by remember { mutableStateOf<ChapterNotice?>(null) }
    var noticeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun announce(what: ChapterNotice) {
        noticeJob?.cancel()
        notice = what
        noticeJob = scope.launch {
            delay(CHAPTER_NOTICE_MS)
            notice = null
        }
    }

    fun next() {
        latestChapters.getOrNull(latestIndex + 1)?.let {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            jump(it)
            announce(ChapterNotice.NEXT)
        }
    }

    fun previous() {
        val current = latestChapters.getOrNull(latestIndex) ?: return
        val intoChapter = latestPosition - current.startMs
        val target = if (intoChapter < com.ivor.ivormusic.data.VideoGestureCustomization.PREVIOUS_RESTART_WINDOW_MS) {
            latestChapters.getOrNull(latestIndex - 1) ?: current
        } else {
            current
        }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        jump(target)
        announce(if (target === current) ChapterNotice.RESTART else ChapterNotice.PREVIOUS)
    }

    val nextLabel = stringResource(R.string.vp_chapter_next)
    val previousLabel = stringResource(R.string.vp_chapter_previous)
    Surface(
        onClick = {
            taps += 1
            pending?.cancel()
            pending = scope.launch {
                delay(tapWindowMs)
                val count = taps
                taps = 0
                when {
                    count >= 3 -> previous()
                    count == 2 -> next()
                    else -> open()
                }
            }
        },
        modifier = Modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(nextLabel) { next(); true },
                CustomAccessibilityAction(previousLabel) { previous(); true },
            )
        },
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.5f),
        contentColor = Color.White
    ) {
        AnimatedContent(
            targetState = notice,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "chapterNotice",
        ) { shown ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(
                    start = if (shown != null) 8.dp else 12.dp,
                    end = if (shown != null) 12.dp else 8.dp,
                    top = 6.dp,
                    bottom = 6.dp,
                )
            ) {
                if (shown != null) {
                    Icon(
                        if (shown == ChapterNotice.NEXT) Icons.Rounded.SkipNext else Icons.Rounded.SkipPrevious,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            when (shown) {
                                ChapterNotice.NEXT -> R.string.vp_chapter_next
                                ChapterNotice.PREVIOUS -> R.string.vp_chapter_previous
                                ChapterNotice.RESTART -> R.string.vp_chapter_restart
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        // Spoken as it appears, so TalkBack users hear the jump.
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = stringResource(R.string.vp_chapters),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/** What a chapter double or triple tap just did, for the chip's brief notice. */
private enum class ChapterNotice { NEXT, PREVIOUS, RESTART }

/** How long the chip says what the tap did before showing the chapter again. */
private const val CHAPTER_NOTICE_MS = 1_600L

/**
 * Turns off PlayerView's own subtitle rendering, because Koda draws captions
 * itself.
 *
 * [scar] YouTube captions are fetched as timedtext and parsed into [VttCue]s
 * rather than merged into the Media3 source, so the view's SubtitleView had
 * nothing to draw and the duplication never showed. A device video's subtitles
 * are *inside the file*: selecting one puts real cues on the player, and both
 * renderers then drew the same line at once - PlayerView's in the platform's
 * caption style, Koda's in the user's chosen size, colour and background. Every
 * surface that composes [CaptionOverlay] over a PlayerView must call this.
 */
@kotlin.OptIn(UnstableApi::class)
internal fun PlayerView.disableBuiltInSubtitles() {
    subtitleView?.visibility = View.GONE
}

/**
 * Height to keep clear above the portrait fullscreen bottom bar.
 *
 * The bar is taller there than in landscape - it carries the viewing controls
 * that landscape fits beside the title, then the readout on a line of its own
 * so the seek bar can span the width - and it stands further off the bottom
 * edge to clear the gesture bar. Anything floating over the frame (captions, the
 * SponsorBlock chip, timed comments) measures its clearance from here rather
 * than repeating a literal, so the three cannot drift apart from the bar.
 *
 * Update this whenever a row is added to or taken out of that bar. It is one
 * icon-button row (48dp plus the 4dp gutter) taller than it was when the
 * controls still sat under the title.
 */
internal val FULLSCREEN_COMPACT_BOTTOM_BAR = 192.dp

/**
 * How long a press has to be held before playback boosts to 2x.
 *
 * Deliberately longer than the platform's long-press timeout (roughly 500ms).
 * A press meant as a tap to bring the controls up was crossing the system
 * threshold and jumping the video to double speed instead, which is startling
 * in a way a mis-tap should not be. The boost is a sustained gesture held for
 * seconds, so asking for a little more commitment up front costs nothing and
 * stops the accident.
 *
 * Applied by overriding [LocalViewConfiguration] around the gesture surface
 * rather than by delaying the boost off `onLongPress`. Delaying would leave a
 * dead zone: `detectTapGestures` still consumes the gesture as a long press at
 * the system timeout, so a press landing between the two thresholds would
 * neither toggle the controls nor boost, and the video would feel unresponsive.
 * Moving the view configuration's threshold moves the tap and long-press
 * boundaries together, so below it is cleanly a tap and above it cleanly a
 * boost.
 */
private const val SPEED_BOOST_HOLD_MS = 650L

/**
 * [ViewConfiguration] that reports a longer long-press timeout and delegates
 * everything else, so raising the boost threshold does not also move touch slop
 * or the double-tap window that the seek gesture depends on.
 */
private class SpeedBoostViewConfiguration(
    private val base: ViewConfiguration,
    private val longPressMs: Long
) : ViewConfiguration {
    override val longPressTimeoutMillis: Long get() = longPressMs
    override val doubleTapTimeoutMillis: Long get() = base.doubleTapTimeoutMillis
    override val doubleTapMinTimeMillis: Long get() = base.doubleTapMinTimeMillis
    override val touchSlop: Float get() = base.touchSlop
}

/**
 * Bounds on the level ladder's segment count.
 *
 * The count itself comes from the device's own media volume steps, so one slat
 * is one real notch of volume and the haptic tick lands on the slat lighting.
 * That number is not universal though - most phones expose 15, a few expose 7,
 * and some expose 100, which would be neither drawable nor tickable - so it is
 * clamped into a range that stays legible at the ladder's height. Brightness is
 * continuous and borrows the same count, which is what keeps the two lanes
 * feeling like one control.
 */
private const val LEVEL_SEGMENT_MIN = 8
private const val LEVEL_SEGMENT_MAX = 16

/** How long the level indicator stays up after the last movement. */
private const val LEVEL_HIDE_MS = 800L

/** Accumulated pinch ratios beyond these thresholds toggle zoom-to-fill. */
private const val PINCH_ZOOM_IN_THRESHOLD = 1.15f
private const val PINCH_ZOOM_OUT_THRESHOLD = 0.87f

/** How long the zoom-to-fill confirmation pill stays up after the mode flips. */
private const val ZOOM_PILL_VISIBLE_MS = 1_400L

/**
 * Fraction of the frame zoom-to-fill would crop away to fill a container.
 *
 * Filling scales by the larger factor, so the loss is what the two aspects
 * differ by - the same arithmetic the vertical live player uses to decide
 * between zoom and letterbox, extracted so the fullscreen gesture and the
 * playback-settings toggle share it. Both aspects are width over height and
 * must be positive; a 16:9 video in a 19.5:9 window loses about 0.18, a 9:16
 * one in the same window about 0.74.
 */
internal fun zoomFillCropFraction(videoAspect: Float, containerAspect: Float): Float {
    require(videoAspect > 0f && containerAspect > 0f) {
        "Aspects must be positive, got video=$videoAspect container=$containerAspect"
    }
    return 1f - (minOf(videoAspect, containerAspect) / maxOf(videoAspect, containerAspect))
}

/**
 * Whether zoom-to-fill may apply to a source of [videoAspect] in a window of
 * [containerAspect]: allowed while the crop stays within [MAX_ACCEPTABLE_CROP].
 *
 * A 16:9 upload on a tall phone loses a slim band top and bottom, which is the
 * feature; a 9:16, 4:5 or 1:1 source in a landscape window would lose most of
 * the picture, so those keep their letterbox and the zoom request is ignored.
 */
internal fun isZoomToFillAvailable(videoAspect: Float, containerAspect: Float): Boolean =
    zoomFillCropFraction(videoAspect, containerAspect) <= MAX_ACCEPTABLE_CROP

/**
 * Upward travel on the inline video that commits to fullscreen.
 *
 * Small, because the inline box is only a 16:9 slice of a portrait screen -
 * there is barely 100dp of room above a finger that started in the middle of
 * it. Comfortably past touch slop, and the gesture commits the moment it is
 * reached rather than waiting for the finger to lift, so the rotation starts
 * while the swipe still feels like it is happening.
 */
private val ENTER_FULLSCREEN_SWIPE_TRAVEL = 56.dp

/**
 * Downward travel in the centre column of a fullscreen video that exits it.
 *
 * Deliberately longer than the way in: leaving fullscreen throws away the
 * orientation the user is holding the phone in, so it should take a gesture
 * they meant.
 */
private val EXIT_FULLSCREEN_SWIPE_TRAVEL = 72.dp

/**
 * How far down the exit-fullscreen swipe has to start: clear of the strip the
 * notification shade is pulled from (a status bar is 24-52dp), and no more.
 */
private val EXIT_LANE_TOP_GUARD = 64.dp

/**
 * Half-width of the centre column reserved for the exit-fullscreen swipe, as a
 * fraction of the surface.
 *
 * Vertical drags in fullscreen are already spoken for - brightness on the left,
 * volume on the right - so the exit gesture needs a lane of its own rather than
 * a direction of its own. A third of the width each still leaves both levels
 * more than enough to grab, since their travel is vertical.
 */
private const val FULLSCREEN_CENTRE_COLUMN_HALF_WIDTH = 0.18f

/**
 * Bounds and granularity of the hold-to-boost scrub.
 *
 * A press held past [SPEED_BOOST_HOLD_MS] starts at [BOOST_SPEED_MIN]; sliding
 * the still-down finger right raises the rate by [BOOST_SPEED_STEP] per
 * [BOOST_SPEED_STEP_TRAVEL], left lowers it again, clamped to
 * [BOOST_SPEED_MIN]..[BOOST_SPEED_MAX]. The finger must stay down throughout -
 * lifting ends the boost and restores the prior speed.
 */
private const val BOOST_SPEED_MIN = 2f
private const val BOOST_SPEED_MAX = 4f
private const val BOOST_SPEED_STEP = 0.1f
private val BOOST_SPEED_STEP_TRAVEL = 20.dp

/**
 * The fullscreen screen lock: everything the player answers to is taken away
 * so a phone in a pocket cannot do any of it - the controls, the seek bar, the
 * double-tap seeks, the brightness and volume lanes, pinch-zoom and the swipe
 * out of fullscreen. Back is taken away too, because an accidental exit is
 * half the reason anyone locks the screen.
 *
 * What is left is one hold-to-confirm escape hatch. A tap (or a back press)
 * fades a badge in the corner, and holding that badge for
 * [SCREEN_LOCK_HOLD_MS] unlocks; letting go springs the ring back empty. A tap
 * alone is deliberately not enough: a pocket brushes the glass all the time,
 * and a hold that has to be kept for a second and a half is not something a
 * pocket does by accident.
 */

/** How long the "Screen locked" confirmation stays up after locking. */
private const val SCREEN_LOCK_CONFIRM_MS = 1_800L

/** How long a revealed unlock badge stays up with nothing happening. */
private const val SCREEN_LOCK_HINT_MS = 3_000L

/** Hold length that unlocks, and the ring's sweep time. */
private const val SCREEN_LOCK_HOLD_MS = 1_500L

/**
 * Wraps the video surface with tap gestures: single tap toggles the controls,
 * a double tap on the left rewinds and on the right fast-forwards (YouTube-style),
 * with an animated badge that accumulates when tapped repeatedly.
 *
 * With [fullscreenGesturesEnabled] it also recognizes, like most video players:
 * - vertical drag on the left half = screen brightness (window-level override,
 *   restored when the surface leaves composition);
 * - vertical drag on the right half = media volume;
 * - both only arm when the drag STARTS below the top 30% of the surface, so
 *   pulling down the notification shade never yanks brightness or volume;
 * - pinch open/closed = zoom the video to fill the screen / fit inside it,
 *   reported through [onZoomedToFillChange].
 *
 * With [minimizeDragEnabled] (portrait, non-fullscreen only) a vertical drag
 * on the surface is reported through [onMinimizeDragDelta] /
 * [onMinimizeDragRelease] so the overlay can drag the player down into the
 * mini player. Mutually exclusive with the fullscreen level drags.
 *
 * The two fullscreen swipes are the YouTube pair, and they are directional
 * rather than positional so each one lands where the hand already is:
 * - inline (portrait): swipe **up** anywhere on the video enters fullscreen,
 *   through [onEnterFullscreen]. Down is still the minimize drag, so the video
 *   surface answers both directions with the obvious thing.
 * - fullscreen (landscape): swipe **down** the centre column exits, through
 *   [onExitFullscreen]. Only the centre, because the sides are the brightness
 *   and volume lanes.
 *
 * Both commit mid-gesture on travel alone rather than on release. There is no
 * dragged preview to release into - the layout swap is an orientation change,
 * not something that can follow a finger - so waiting for the lift would just
 * make the gesture feel like it had not registered. Leaving either callback
 * null leaves that swipe out entirely.
 *
 * Press-and-hold boosts playback from [BOOST_SPEED_MIN], restoring the prior
 * speed on release; sliding the still-down finger right/left scrubs the boost
 * rate up/down by [BOOST_SPEED_STEP] within MIN..MAX, reported through
 * [onSpeedBoostChange]. Vertical lanes stay parked while the boost is held so
 * the scrub's wobble changes nothing else.
 *
 * [zoomPillMode] draws the zoom-to-fill confirmation pill under the speed
 * pill: null hides it, true reads "Zoomed to fill", false "Original". Owned
 * by the caller, which is the layer that knows the video (resetting per
 * video) and the crop threshold; this surface only renders it.
 */
@Composable
internal fun PlayerGestureSurface(
    onToggleControls: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    modifier: Modifier = Modifier,
    fullscreenGesturesEnabled: Boolean = false,
    /**
     * Touches are ignored, which is what the fullscreen screen lock asks for.
     * Every detector below stands down: no controls, no double-tap seek, no
     * hold-to-boost, no brightness or volume, no pinch, no fullscreen swipe.
     * The taps are still reported rather than swallowed, through
     * [onLockedSurfaceTap], so the lock has something to show.
     */
    touchLocked: Boolean = false,
    onLockedSurfaceTap: () -> Unit = {},
    /**
     * Plays or pauses, for a double tap in the middle third when that gesture
     * is on. Null where the surface has nothing to pause.
     */
    onTogglePlayPause: (() -> Unit)? = null,
    /** Whether the video plays now, for the badge a middle double tap leaves. */
    isPlaying: Boolean = false,
    onZoomedToFillChange: (Boolean) -> Unit = {},
    zoomPillMode: Boolean? = null,
    onSpeedBoostStart: () -> Unit = {},
    onSpeedBoostChange: (Float) -> Unit = {},
    onSpeedBoostEnd: () -> Unit = {},
    minimizeDragEnabled: Boolean = false,
    onMinimizeDragDelta: (Float) -> Unit = {},
    onMinimizeDragRelease: (Float) -> Unit = {},
    onEnterFullscreen: (() -> Unit)? = null,
    onExitFullscreen: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    // side: -1 rewind, +1 forward, 0 hidden. seconds accumulates on rapid taps.
    var side by remember { mutableIntStateOf(0) }
    var seconds by remember { mutableIntStateOf(0) }
    var pulse by remember { mutableIntStateOf(0) }
    // A middle double tap's badge: shown for a moment, restarted by each one.
    var playPausePulse by remember { mutableIntStateOf(0) }
    var showPlayPause by remember { mutableStateOf(false) }
    val togglePlayPause by rememberUpdatedState(onTogglePlayPause)

    // Press-and-hold anywhere temporarily boosts playback (YouTube-style).
    // Starts at BOOST_SPEED_MIN; a horizontal slide of the still-down finger
    // scrubs the rate up/down by BOOST_SPEED_STEP within MIN..MAX.
    var isBoosting by remember { mutableStateOf(false) }
    var boostSpeed by remember { mutableFloatStateOf(BOOST_SPEED_MIN) }

    // The player recomposes on every position tick, so these arrive as fresh
    // lambda instances several times a second. Read through a state holder and
    // key the pointerInputs on whether the gesture exists at all, or every tick
    // would restart the gesture detectors and cancel a drag in progress.
    val enterFullscreen by rememberUpdatedState(onEnterFullscreen)
    val exitFullscreen by rememberUpdatedState(onExitFullscreen)
    val enterFullscreenEnabled = onEnterFullscreen != null
    val exitFullscreenEnabled = onExitFullscreen != null
    // Read inside the detectors keyed on Unit, so flipping the lock neither
    // restarts a detector under a finger nor changes the gesture it is reading.
    val touchLockedNow by rememberUpdatedState(touchLocked)
    val lockedSurfaceTap by rememberUpdatedState(onLockedSurfaceTap)
    val speedBoostStart by rememberUpdatedState(onSpeedBoostStart)
    val speedBoostChange by rememberUpdatedState(onSpeedBoostChange)
    val speedBoostEnd by rememberUpdatedState(onSpeedBoostEnd)
    val seekBackward by rememberUpdatedState(onSeekBackward)
    val seekForward by rememberUpdatedState(onSeekForward)
    // Read inside pointerInput blocks keyed on Unit, so they see the boost
    // start/end without restarting the detectors mid-gesture.
    val boostingRef by rememberUpdatedState(isBoosting)
    val boostSpeedRef by rememberUpdatedState(boostSpeed)

    // Both fullscreen swipes commit while the finger is still down and have no
    // dragged preview behind them, so a tick is the only thing that tells the
    // user the gesture took before the screen turns.
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()

    // Hide the badge a short while after the last tap. Re-runs (and so resets
    // the timer) every double tap because it is keyed on `pulse`.
    LaunchedEffect(pulse) {
        if (side != 0) {
            delay(650)
            side = 0
            seconds = 0
        }
    }
    LaunchedEffect(playPausePulse) {
        if (showPlayPause) {
            delay(650)
            showPlayPause = false
        }
    }

    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    // Brightness/volume feedback overlay: which level is being adjusted and
    // its current 0..1 value. adjustPulse restarts the auto-hide timer.
    var adjustment by remember { mutableStateOf<LevelAdjustment?>(null) }
    var adjustmentLevel by remember { mutableFloatStateOf(0f) }
    var adjustPulse by remember { mutableIntStateOf(0) }

    // One slat per real volume notch, shared by both lanes. Read once: the
    // stream's step count does not change while a video is open.
    val levelSegments = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            .coerceIn(LEVEL_SEGMENT_MIN, LEVEL_SEGMENT_MAX)
    }

    // Re-keyed by every drag frame, so a continuous drag never gets past the
    // delay and the indicator stays up for as long as the finger moves.
    LaunchedEffect(adjustPulse) {
        if (adjustment != null) {
            delay(LEVEL_HIDE_MS)
            adjustment = null
        }
    }

    val themePreferences = remember(context) { ThemePreferences(context) }
    // Which gestures the user has left on. Read through a state holder for
    // the same reason as the callbacks above: the detectors must not
    // restart when a setting changes under a finger.
    val enabledGestures by rememberUpdatedState(
        themePreferences.videoGestures.collectAsState().value
    )

    // The brightness gesture overrides the window brightness: re-apply the
    // level the user last dialed in so every fullscreen video looks the same,
    // and hand control back to the system when the surface goes away (the rest
    // of the app must not stay stuck at the video's brightness). The
    // remember setting turns the carry-over off; a fresh pref read rather than
    // the flow, because this effect only runs on fullscreen entry anyway.
    if (fullscreenGesturesEnabled) {
        DisposableEffect(activity) {
            activity?.let { act ->
                val saved = themePreferences.getVideoBrightness()
                if (themePreferences.getRememberVideoBrightness() &&
                    saved != ThemePreferences.VIDEO_BRIGHTNESS_UNSET
                ) {
                    setWindowBrightness(act, saved.coerceIn(0f, 1f))
                }
            }
            onDispose {
                activity?.let { setWindowBrightness(it, WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
            }
        }
    }

    // Raise the long-press threshold for the whole surface so a tap meant for
    // the controls cannot trip the 2x boost. Scoped here rather than app-wide,
    // and nothing inside this surface uses its own long-press (the content is
    // the PlayerView and the caption overlay; the badges below are not
    // interactive), so the override has nothing to leak into.
    val baseViewConfiguration = LocalViewConfiguration.current
    val boostViewConfiguration = remember(baseViewConfiguration) {
        SpeedBoostViewConfiguration(baseViewConfiguration, SPEED_BOOST_HOLD_MS)
    }
    CompositionLocalProvider(LocalViewConfiguration provides boostViewConfiguration) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            // Locked, a tap is the lock's own: it reveals the
                            // unlock badge instead of bringing the chrome back.
                            if (touchLockedNow) lockedSurfaceTap()
                            else onToggleControls()
                        },
                        onLongPress = {
                            if (touchLockedNow) return@detectTapGestures
                            if (enabledGestures.holdToSpeedUp) {
                                // The rate the user asked a hold to start at.
                                // speedBoostStart is what remembers the speed
                                // to return to, so it still runs first.
                                val start = enabledGestures.holdSpeed
                                    .coerceIn(BOOST_SPEED_MIN, BOOST_SPEED_MAX)
                                isBoosting = true
                                boostSpeed = start
                                speedBoostStart()
                                if (start != BOOST_SPEED_MIN) speedBoostChange(start)
                            }
                        },
                        onPress = {
                            // Suspends until the finger lifts (or the gesture is
                            // cancelled); undo the boost if this press started one.
                            tryAwaitRelease()
                            if (isBoosting) {
                                isBoosting = false
                                speedBoostEnd()
                            }
                        },
                        onDoubleTap = { offset ->
                            if (touchLockedNow) return@detectTapGestures
                            // With the middle gesture on, the video is split in
                            // thirds: the middle plays or pauses, the outer two
                            // skip. Off, it is split in halves, as it shipped.
                            val toggle = togglePlayPause
                            if (enabledGestures.doubleTapMiddleToPause && toggle != null) {
                                val third = size.width / 3f
                                if (offset.x >= third && offset.x <= size.width - third) {
                                    side = 0
                                    seconds = 0
                                    toggle()
                                    showPlayPause = true
                                    playPausePulse++
                                    return@detectTapGestures
                                }
                            }
                            val step = enabledGestures.skipSeconds
                                .takeIf { it in com.ivor.ivormusic.data.VideoGestureCustomization.SKIP_SECONDS }
                                ?: 10
                            val tappedSide = if (offset.x < size.width / 2f) -1 else 1
                            seconds = if (tappedSide == side) seconds + step else step
                            side = tappedSide
                            pulse++
                            if (tappedSide < 0) seekBackward() else seekForward()
                        }
                    )
                }
                // While the boost hold is down, a horizontal slide scrubs the
                // rate from BOOST_SPEED_MIN up to BOOST_SPEED_MAX in
                // BOOST_SPEED_STEP increments (and back down). Runs as its own
                // detector keyed on Unit reading boostingRef, so starting the
                // boost mid-press does not restart it and lose the finger.
                // Consumes only while boosting, so taps, double-tap seeks and
                // the vertical lanes below are untouched otherwise.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val stepPx = BOOST_SPEED_STEP_TRAVEL.toPx()
                        var lastX = down.position.x
                        var residuePx = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            // A child claimed the gesture, or a second finger
                            // landed (pinch zoom): leave the boost rate alone
                            // and re-baseline so it does not jump.
                            if (pressed.size != 1 ||
                                event.changes.any { it.isConsumed }
                            ) {
                                pressed.firstOrNull()?.let { lastX = it.position.x }
                                residuePx = 0f
                                continue
                            }
                            val change = pressed.first()
                            val dx = change.position.x - lastX
                            lastX = change.position.x
                            if (!boostingRef) {
                                residuePx = 0f
                                continue
                            }
                            residuePx += dx
                            var steps = 0
                            while (residuePx >= stepPx) {
                                steps++
                                residuePx -= stepPx
                            }
                            while (residuePx <= -stepPx) {
                                steps--
                                residuePx += stepPx
                            }
                            if (steps != 0) {
                                val current = boostSpeedRef
                                val stepped =
                                    ((current / BOOST_SPEED_STEP).roundToInt() + steps) *
                                        BOOST_SPEED_STEP
                                val next = stepped.coerceIn(BOOST_SPEED_MIN, BOOST_SPEED_MAX)
                                // At either rail drop the leftover push outward
                                // so reversing answers instantly instead of first
                                // unwinding an invisible overflow.
                                if (next <= BOOST_SPEED_MIN || next >= BOOST_SPEED_MAX) {
                                    residuePx = 0f
                                }
                                if (next != current) {
                                    boostSpeed = next
                                    speedBoostChange(next)
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.SegmentFrequentTick
                                    )
                                }
                                change.consume()
                            } else if (abs(dx) > 0f) {
                                // Hold the gesture against the vertical lanes
                                // once the finger is clearly sliding sideways,
                                // even between two step boundaries.
                                if (abs(residuePx) > viewConfiguration.touchSlop) {
                                    change.consume()
                                }
                            }
                        }
                    }
                }
                .then(
                    if (touchLocked ||
                        fullscreenGesturesEnabled ||
                        (!minimizeDragEnabled && !enterFullscreenEnabled)
                    ) {
                        Modifier
                    } else Modifier.pointerInput(minimizeDragEnabled, enterFullscreenEnabled) {
                        val velocityTracker = VelocityTracker()
                        val enterTravelPx = ENTER_FULLSCREEN_SWIPE_TRAVEL.toPx()
                        var totalDy = 0f
                        var wentFullscreen = false
                        var minimizing = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                                totalDy = 0f
                                wentFullscreen = false
                                minimizing = false
                            },
                            onVerticalDrag = { change, dragAmount ->
                                // While the speed boost is held, vertical motion
                                // is the wobble of a horizontal scrub, not a
                                // minimize pull: swallow it so the player stays
                                // put until the finger lifts.
                                if (boostingRef) {
                                    change.consume()
                                    return@detectVerticalDragGestures
                                }
                                totalDy += dragAmount

                                // Velocity from the accumulated delta, NOT from
                                // change.position. This surface is inside the player
                                // being dragged, and the minimize drag moves it down
                                // one-for-one with the finger - so the pointer's
                                // position *within this node* barely changes, and a
                                // tracker fed those positions reported almost no
                                // velocity. That is why a calm downward swipe never
                                // tripped the velocity test and minimizing felt like
                                // it needed to be yanked. The deltas are measured
                                // against the node's current transform and are
                                // correct; only the absolute positions are not.
                                velocityTracker.addPosition(
                                    change.uptimeMillis,
                                    Offset(0f, totalDy)
                                )

                                // Direction is re-read from the accumulated travel
                                // every event rather than locked in from the first
                                // delta past touch slop. Locking meant a swipe that
                                // began with the smallest upward roll of the finger
                                // - which is most of them - spent the whole gesture
                                // in the fullscreen lane and minimized nothing.
                                if (!wentFullscreen &&
                                    enterFullscreenEnabled &&
                                    totalDy <= -enterTravelPx
                                ) {
                                    wentFullscreen = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    enterFullscreen?.invoke()
                                }

                                if (minimizeDragEnabled && !wentFullscreen) {
                                    // Upward deltas are safe to forward: the player
                                    // clamps at fully expanded, so an early wobble
                                    // costs nothing and the pull still counts.
                                    onMinimizeDragDelta(dragAmount)
                                    if (totalDy > 0f) minimizing = true
                                }
                                change.consume()
                            },
                            onDragEnd = {
                                if (minimizing) {
                                    onMinimizeDragRelease(velocityTracker.calculateVelocity().y)
                                }
                            },
                            onDragCancel = { if (minimizing) onMinimizeDragRelease(0f) }
                        )
                    }
                )
                .then(
                    if (!fullscreenGesturesEnabled) Modifier
                    else Modifier.pointerInput(activity, exitFullscreenEnabled) {
                        val exitTravelPx = EXIT_FULLSCREEN_SWIPE_TRAVEL.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // Locked: nothing on the surface moves. Return
                            // before consuming anything, so the badge drawn
                            // over this corner still gets the whole finger.
                            if (touchLockedNow) return@awaitEachGesture
                            val leftSide = down.position.x < size.width / 2f
                            // The level drags only arm in the bottom 70% of the
                            // surface: a swipe from the top area is almost always
                            // the user reaching for the notification shade, and
                            // grabbing it as a brightness/volume drag was a
                            // constant misfire. Pinch-to-zoom stays available
                            // everywhere.
                            val inDragZone = down.position.y >= size.height * 0.3f
                            // The exit-fullscreen lane, between the two level lanes.
                            val inCentreColumn = abs(down.position.x - size.width / 2f) <=
                                size.width * FULLSCREEN_CENTRE_COLUMN_HALF_WIDTH
                            // The exit lane keeps clear of the shade's own strip
                            // only. A swipe out starts wherever the hand already
                            // is, usually high: on the emulator (September 2026)
                            // every attempt began between 21% and 28% of the
                            // height, and the 30% line refused them all - which
                            // is what "swiping down no longer leaves fullscreen"
                            // was. A pull that does start on the shade's strip
                            // stays the system's.
                            val inExitZone = down.position.y >= EXIT_LANE_TOP_GUARD.toPx()
                            // 0 = undecided, 1 = vertical level drag, 2 = pinch,
                            // 3 = downward swipe out of fullscreen
                            var mode = 0
                            var accumulatedZoom = 1f
                            var level = 0f
                            var exitCommitted = false
                            // Whether the level is currently pinned to 0 or 1, so
                            // the rail tick fires once on arrival rather than on
                            // every frame the finger keeps pushing past the end.
                            var atRail = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                // A child (slider, button) claimed the gesture
                                if (mode == 0 && event.changes.any { it.isConsumed }) break

                                if (pressed.size > 1 && mode != 1) {
                                    mode = 2
                                    accumulatedZoom *= event.calculateZoom()
                                    if (accumulatedZoom > PINCH_ZOOM_IN_THRESHOLD) {
                                        onZoomedToFillChange(true)
                                    } else if (accumulatedZoom < PINCH_ZOOM_OUT_THRESHOLD) {
                                        onZoomedToFillChange(false)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (pressed.size == 1 && mode != 2) {
                                    val change = pressed.first()
                                    if (mode == 0) {
                                        val totalDx = change.position.x - down.position.x
                                        val totalDy = change.position.y - down.position.y
                                        if (!boostingRef &&
                                            abs(totalDy) > viewConfiguration.touchSlop &&
                                            abs(totalDy) > abs(totalDx)
                                        ) {
                                            // The centre is never a level lane,
                                            // even above the exit lane's guard.
                                            if (inCentreColumn && exitFullscreenEnabled) {
                                                if (inExitZone) mode = 3
                                            } else if (inDragZone && (
                                                    if (leftSide) enabledGestures.brightnessSwipe
                                                    else enabledGestures.volumeSwipe
                                                    )
                                            ) {
                                                mode = 1
                                                level = if (leftSide) {
                                                    activity?.let { currentWindowBrightness(it) } ?: 0.5f
                                                } else {
                                                    currentVolumeFraction(audioManager)
                                                }
                                            }
                                        }
                                    }
                                    if (mode == 1) {
                                        val dy = change.position.y - change.previousPosition.y
                                        // Dragging ~70% of the surface height sweeps the full range
                                        val previousLevel = level
                                        level = (level - dy / (size.height * 0.7f)).coerceIn(0f, 1f)
                                        if (leftSide) {
                                            // 0 is BRIGHTNESS_OVERRIDE_OFF, which the
                                            // platform defines as the panel's lowest
                                            // level, not a dark screen. The 0.01 floor
                                            // this used to apply stopped visibly short
                                            // of the system's own minimum.
                                            activity?.let { setWindowBrightness(it, level) }
                                            adjustment = LevelAdjustment.Brightness
                                        } else {
                                            setVolumeFraction(audioManager, level)
                                            adjustment = LevelAdjustment.Volume
                                        }
                                        // One tick per slat, on both lanes, because
                                        // the ladder is drawn at exactly this
                                        // granularity - the tick and the slat
                                        // lighting are meant to be one event, not
                                        // two that happen near each other.
                                        val crossed = (level * levelSegments).toInt() !=
                                            (previousLevel * levelSegments).toInt()
                                        if (crossed) {
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.SegmentFrequentTick
                                            )
                                        }
                                        val onRail = level <= 0f || level >= 1f
                                        if (onRail && !atRail) {
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.GestureThresholdActivate
                                            )
                                        }
                                        atRail = onRail
                                        adjustmentLevel = level
                                        adjustPulse++
                                        change.consume()
                                    } else if (mode == 3) {
                                        // Upward in this lane is deliberately
                                        // nothing: the centre is the way out of
                                        // fullscreen, not a third level slider.
                                        if (!exitCommitted &&
                                            change.position.y - down.position.y >= exitTravelPx
                                        ) {
                                            exitCommitted = true
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            exitFullscreen?.invoke()
                                        }
                                        change.consume()
                                    }
                                }
                            }
                            // Persist once the finger lifts, not on every frame of
                            // the drag. Volume is deliberately not stored: it is
                            // the system STREAM_MUSIC level, which already carries
                            // over on its own. The remember setting decides
                            // whether the level survives to the next video.
                            if (mode == 1 && leftSide &&
                                themePreferences.getRememberVideoBrightness()
                            ) {
                                themePreferences.setVideoBrightness(level)
                            }
                        }
                    }
                )
        ) {
            content()

            // Transient pills share one top-center column so a zoom flip landing
            // mid-boost stacks under the speed pill instead of over it. Single
            // child renders exactly where the speed pill used to sit alone.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
            ) {
                // Speed pill shown at the top while the hold-to-speed-up is active
                SpeedBoostBadge(
                    visible = isBoosting,
                    speed = boostSpeed
                )

                ZoomModePill(mode = zoomPillMode)
            }

            PlayPauseFeedbackBadge(
                visible = showPlayPause,
                playing = isPlaying,
                modifier = Modifier.align(Alignment.Center)
            )
            SeekFeedbackBadge(
                visible = side < 0,
                seconds = seconds,
                stepSeconds = enabledGestures.skipSeconds,
                forward = false,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            SeekFeedbackBadge(
                visible = side > 0,
                seconds = seconds,
                stepSeconds = enabledGestures.skipSeconds,
                forward = true,
                modifier = Modifier.align(Alignment.CenterEnd)
            )

            // One per lane rather than one that moves, so switching sides mid-video
            // fades the old pill out on its own edge instead of flying it across.
            PlayerLevelIndicator(
                kind = LevelAdjustment.Brightness,
                level = adjustmentLevel,
                segments = levelSegments,
                visible = adjustment == LevelAdjustment.Brightness,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 48.dp)
            )
            PlayerLevelIndicator(
                kind = LevelAdjustment.Volume,
                level = adjustmentLevel,
                segments = levelSegments,
                visible = adjustment == LevelAdjustment.Volume,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(horizontal = 48.dp)
            )
        }
    }
}

/**
 * The one-shot confirmation that the screen is locked.
 *
 * Centred, brief and not a way out: the lock hides its own button, so this is
 * the only thing that says the tap did anything. It is announced politely
 * rather than assertively - the user just asked for it, nobody is being
 * interrupted.
 */
@Composable
private fun ScreenLockedPill(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(R.string.vp_screen_locked),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

/**
 * The unlock badge the lock leaves behind: a hold-to-confirm control rather
 * than a button, because a tap is what a pocket does.
 *
 * The ring sweeps as it is held and springs back if it is let go, so the
 * gesture reads as a commitment being made rather than a delayed click, and the
 * lock opens as the ring closes to preview what the hold is about to do.
 * TalkBack is offered an explicit unlock action instead, since a
 * press-and-hold is not a gesture a screen reader performs.
 */
@Composable
private fun ScreenUnlockBadge(
    onHoldChange: (Boolean) -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var holding by remember { mutableStateOf(false) }
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()

    val ring by animateFloatAsState(
        targetValue = if (holding) 1f else 0f,
        animationSpec = if (holding) {
            tween(durationMillis = SCREEN_LOCK_HOLD_MS.toInt(), easing = LinearEasing)
        } else {
            // Let go early and the ring empties with the same spring a touch
            // gesture would settle on, rather than snapping to nothing.
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "unlockHold"
    )

    LaunchedEffect(holding) { onHoldChange(holding) }
    // Keyed on the hold alone: releasing re-runs the effect and cancels the
    // delay, so a hold let go a frame early unlocks nothing.
    LaunchedEffect(holding) {
        if (holding) {
            delay(SCREEN_LOCK_HOLD_MS)
            haptics.confirm()
            onUnlock()
        }
    }

    val unlockLabel = stringResource(R.string.vp_unlock_screen)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            // Before the padding, so the whole pill is the touch target rather
            // than the strip inside its gutters.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    holding = true
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        // Also runs when the gesture is cancelled rather than
                        // released, which is the only way a cancelled hold
                        // could leave the badge stuck mid-fill.
                        holding = false
                    }
                }
            }
            .semantics {
                contentDescription = unlockLabel
                customActions = listOf(
                    CustomAccessibilityAction(unlockLabel) {
                        onUnlock()
                        true
                    }
                )
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 3.dp.toPx()
                val diameter = size.minDimension - stroke
                val topLeft = Offset(
                    (size.width - diameter) / 2f,
                    (size.height - diameter) / 2f
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.24f),
                    radius = diameter / 2f,
                    style = Stroke(stroke)
                )
                if (ring > 0.01f) {
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * ring,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Crossfade(
                targetState = ring > 0.8f,
                animationSpec = tween(durationMillis = 120),
                label = "unlockIcon"
            ) { open ->
                Icon(
                    imageVector = if (open) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            // Presses in a little as the hold deepens, the way
                            // the pill's own container would under a finger.
                            val scale = 1f - 0.12f * ring
                            scaleX = scale
                            scaleY = scale
                        }
                )
            }
        }
        Text(
            text = stringResource(R.string.vp_hold_to_unlock),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}

/** Current window brightness, falling back to the system setting when unset. */
private fun currentWindowBrightness(activity: Activity): Float {
    val fromWindow = activity.window.attributes.screenBrightness
    if (fromWindow >= 0f) return fromWindow
    return try {
        // Clamped because some OEMs (Xiaomi's 0-2047, for one) store this on a
        // wider scale than the documented 0-255, which read as over 100% and
        // made the first drag jump to full brightness.
        (android.provider.Settings.System.getInt(
            activity.contentResolver,
            android.provider.Settings.System.SCREEN_BRIGHTNESS
        ) / 255f).coerceIn(0f, 1f)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        0.5f
    }
}

private fun setWindowBrightness(activity: Activity, value: Float) {
    val window = activity.window
    val attributes = window.attributes
    attributes.screenBrightness = value
    window.attributes = attributes
}

private fun currentVolumeFraction(audioManager: AudioManager): Float {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return 0f
    return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
}

private fun setVolumeFraction(audioManager: AudioManager, fraction: Float) {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val target = (fraction * max).roundToInt().coerceIn(0, max)
    if (target != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }
}

/** Speed indicator shown at the top of the video while hold-to-speed-up is active. */
@Composable
private fun SpeedBoostBadge(
    visible: Boolean,
    modifier: Modifier = Modifier,
    speed: Float = BOOST_SPEED_MIN
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)) + scaleIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            initialScale = 0.7f
        ) + slideInVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            initialOffsetY = { -it / 2 }
        ),
        // Leaving is not a moment: the finger is already up and the user has
        // moved on, so it goes out on a short tween rather than a spring that
        // would still be settling.
        exit = fadeOut(tween(durationMillis = 180)) +
            scaleOut(animationSpec = tween(durationMillis = 180), targetScale = 0.9f),
        modifier = modifier
    ) {
        // One pop per scrub step. Skipped on arrival - the enter transition
        // above owns that - so the badge does not double-bounce into view.
        val pop = remember { Animatable(1f) }
        var isArrival by remember { mutableStateOf(true) }
        LaunchedEffect(speed) {
            if (isArrival) {
                isArrival = false
                return@LaunchedEffect
            }
            pop.snapTo(1.14f)
            pop.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }

        // Glides between the discrete 0.1x steps so the icon and the track
        // below sweep rather than tick.
        val fraction by animateFloatAsState(
            targetValue = ((speed - BOOST_SPEED_MIN) / (BOOST_SPEED_MAX - BOOST_SPEED_MIN))
                .coerceIn(0f, 1f),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "boostFraction"
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // Past the midpoint the single skip glyph hands over to a real
                // fast-forward mark: the boost is no longer near 2x.
                AnimatedContent(
                    targetState = speed >= (BOOST_SPEED_MIN + BOOST_SPEED_MAX) / 2f,
                    transitionSpec = {
                        (fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.6f)) togetherWith
                            (fadeOut(tween(140)) + scaleOut(tween(180), targetScale = 0.6f))
                    },
                    label = "boostIcon"
                ) { fast ->
                    Icon(
                        if (fast) Icons.Rounded.FastForward else Icons.Rounded.Forward10,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                val grow = 1f + fraction * 0.25f
                                scaleX = grow
                                scaleY = grow
                            }
                    )
                }
                // Rolls up when the rate climbs, down when it falls.
                AnimatedContent(
                    targetState = speed,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInVertically(tween(160)) { it / 2 } + fadeIn(tween(160))) togetherWith
                                (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(160)))
                        } else {
                            (slideInVertically(tween(160)) { -it / 2 } + fadeIn(tween(160))) togetherWith
                                (slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(160)))
                        }
                    },
                    label = "boostSpeed"
                ) { current ->
                    Text(
                        text = String.format(Locale.US, "%.1fx", current),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .width(72.dp)
                    .height(3.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.25f),
                strokeCap = StrokeCap.Round
            )
        }
    }
}

/**
 * Transient confirmation of the fullscreen display mode after a pinch or a
 * settings toggle flips it. Tonal rather than a black scrim: it confirms a
 * viewing choice, not a level being dragged, so it reads as chrome.
 *
 * Null [mode] hides it; true is "Zoomed to fill", false is "Original".
 */
@Composable
private fun ZoomModePill(
    mode: Boolean?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = mode != null,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut(tween(durationMillis = 180)),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = CircleShape
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    if (mode == true) Icons.Rounded.ZoomIn else Icons.Rounded.ZoomOut,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (mode == true) {
                        stringResource(R.string.vpc_zoomed_to_fill)
                    } else {
                        stringResource(R.string.vpc_zoom_original)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * What a double tap in the middle did, in the middle: the play or pause glyph
 * of the state the video is now in, on the same scrim as the seek badges.
 */
@Composable
private fun PlayPauseFeedbackBadge(
    visible: Boolean,
    playing: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.8f),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.3f))
                .padding(20.dp)
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }
    }
}

@Composable
private fun SeekFeedbackBadge(
    visible: Boolean,
    seconds: Int,
    stepSeconds: Int,
    forward: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.5f)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.3f))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                SkipStepIcon(
                    seconds = stepSeconds,
                    forward = forward,
                    modifier = Modifier.size(40.dp),
                    announce = false,
                )
                Text(
                    text = stringResource(R.string.vp_seek_seconds, seconds),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

/** The halves [VideoInfoSection] can draw; see its `part`. */
enum class VideoInfoPart {
    /** The whole list, as the upright watch page shows it. */
    ALL,

    /** Title, actions, channel, description and the comments entry. */
    DETAILS,

    /** Only what to watch next. */
    RELATED,
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoInfoSection(
    video: VideoItem,
    relatedVideos: List<VideoItem>,
    onVideoSelect: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
    engagement: VideoEngagement? = null,
    /**
     * Followed by the account *or* on this device. Separate from
     * [engagement], which only ever reports the signed-in account's state.
     */
    isSubscribed: Boolean = false,
    onLikeClick: () -> Unit = {},
    onDislikeClick: () -> Unit = {},
    dislikeCount: String?,
    onSubscribeClick: () -> Unit = {},
    /**
     * The account bell beside Subscribe: a level picked for a channel id, and
     * the channels whose write is still in flight. Required, so a call site
     * cannot draw the bell and forget to wire it.
     */
    onBellChosen: (channelId: String, level: com.ivor.ivormusic.data.BellLevel) -> Unit,
    bellWrites: Set<String>,
    onCommentsClick: () -> Unit = {},
    /** The first comment, once the thread has been read; null before that. */
    topComment: com.ivor.ivormusic.data.CommentItem?,
    onSaveClick: () -> Unit = {},
    onDownloadClick: () -> Unit = {},
    onChannelClick: () -> Unit = {},
    /**
     * Listen-as-music entry in the action dock, beside Save. Gated by the
     * caller (live, device and external items have no audio path in
     * MusicService), defaulting to absent.
     */
    showListenAsMusic: Boolean = false,
    onListenAsMusic: () -> Unit = {},
    /**
     * Open a named channel, for the collaborators sheet. Distinct from
     * [onChannelClick], which opens *the* channel: a collab video has no single
     * one, so the row leads to a list and each entry navigates itself. Null
     * leaves the row on its ordinary behaviour.
     */
    onOpenChannelId: ((String) -> Unit)? = null,
    onRelatedLongPress: ((VideoItem) -> Unit)? = null,
    /**
     * The playlist this video is being watched through, when there is one. Null
     * for a one-off video, which is most of them.
     */
    queue: com.ivor.ivormusic.data.VideoQueue? = null,
    onOpenQueue: () -> Unit = {},
    /** Seek the player, in seconds. Enables timestamp links in the description. */
    onSeekTo: ((seconds: Long) -> Unit)? = null,
    isOffline: Boolean = false,
    isLive: Boolean = false,
    /** Concurrent viewers, refreshed while the stream is open. */
    liveViewerCount: String? = null,
    onLiveChatClick: () -> Unit = {},
    /**
     * Which half of the list to draw. A tablet's watch page puts the video's
     * own details under the frame and what to watch next in a column beside
     * it, and both are this list, so each asks for its half.
     */
    part: VideoInfoPart = VideoInfoPart.ALL
) {
    // Hoisted above the LazyColumn below: its content lambda is a DSL scope,
    // not a composition scope, so remember and dialogs cannot live inside it.
    val room = com.ivor.ivormusic.ui.friends.rememberRoomOf(video = true)
    val collaborators = engagement?.collaborators.orEmpty()
    val isCollab = collaborators.size > 1 && onOpenChannelId != null
    var showCollaborators by remember(video.videoId) { mutableStateOf(false) }
    if (showCollaborators && isCollab) {
        CollaboratorsSheet(
            collaborators = collaborators,
            onOpenChannel = { channelId -> onOpenChannelId?.invoke(channelId) },
            onDismiss = { showCollaborators = false }
        )
    }
        // Channel row, in the title's card (tap navigates to the channel)
        //
        // A collab video is the exception: it credits several channels and
        // names none of them as the owner, so there is no channel to navigate
        // to and nothing for Subscribe to act on - the row becomes the way into
        // the list instead. Only ever entered when the response actually
        // carried collaborators, so an ordinary video is untouched.
        val channelRow: @Composable () -> Unit = { Surface(
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth(),
            onClick = if (isCollab) {
                { showCollaborators = true }
            } else {
                onChannelClick
            }
        ) {
            ListItem(
                headlineContent = {
                    Text(
                        text = video.channelName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = {
                    Text(
                         text = if (isCollab) {
                             pluralStringResource(
                                 R.plurals.vp_collaborators_count,
                                 collaborators.size,
                                 collaborators.size
                             )
                         } else {
                             engagement?.subscriberCountText ?: video.subscriberCount ?: ""
                         },
                         style = MaterialTheme.typography.bodySmall
                    )
                },
                leadingContent = {
                    if (isCollab) {
                        CollaboratorAvatarStack(collaborators = collaborators)
                    } else if (!video.channelIconUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.channelIconUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = video.channelName.take(1).uppercase(),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                trailingContent = {
                    if (isCollab) {
                        // No Subscribe here on purpose: subscribing to "KSI and
                        // 2 more" is ambiguous, and a button permanently
                        // disabled because the response carried no channel id
                        // is worse than one that is not offered. Each row in
                        // the sheet opens a channel page, which has a working
                        // one that routes through SubscriptionActions.
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // The account bell, only while the account itself
                            // subscribes: a device-only follow has no bell to
                            // set, and the Subscribe state it sits beside is
                            // the account's or the device's alike.
                            val channelId = engagement?.channelId
                            val bell = channelId?.let { engagement.bells[it] }
                            if (bell != null && engagement.isSubscribed) {
                                com.ivor.ivormusic.ui.channel.ChannelBellButton(
                                    bell = bell,
                                    channelName = video.channelName,
                                    onLevelChosen = { onBellChosen(channelId, it) },
                                    busy = channelId in bellWrites,
                                    size = 40.dp
                                )
                            }
                            Button(
                                onClick = onSubscribeClick,
                                enabled = engagement?.channelId != null,
                                colors = if (isSubscribed) {
                                    ButtonDefaults.filledTonalButtonColors()
                                } else {
                                    ButtonDefaults.buttonColors()
                                }
                            ) {
                                Text(if (isSubscribed) stringResource(R.string.subscribed) else stringResource(R.string.subscribe))
                            }
                        }
                    }
                },
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent
                )
            )
        }
        }

    // The caller paints this list's surface as a plain background, so no
    // Surface sets a content color and uncolored text fell back to black.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                // Scrolling clearance rather than a viewport inset: the list
                // passes under the navigation bar and only its last item has to
                // clear it. The parent no longer takes the bottom inset for the
                // same reason.
                bottom = 80.dp +
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ),
            // No spacing of its own: the title's card and the action dock are
            // two items drawn as one card, and the rest bring their own gap.
        ) {
            if (part != VideoInfoPart.RELATED) {
            // Title & Stats Group
            item(key = "title") {
                VideoTitleCard(
                    video = video,
                    showStats = !isLive && !isOffline,
                    showDescription = !isLive && !isOffline,
                    onSeekTo = onSeekTo,
                    status = {
                        // A live stream's "view count" is a concurrent-viewer number that
                        // moves, and its upload date is meaningless, so the badge replaces
                        // the static line rather than sitting next to it.
                        if (isLive) {
                            LiveBadge(
                                viewerCount = liveViewerCount ?: video.viewCount.takeIf { it.isNotEmpty() }
                            )
                        } else if (isOffline) {
                            Text(
                                text = stringResource(R.string.vh_available_offline),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = buildString {
                                    if (video.viewCount.isNotEmpty()) append(video.viewCount)
                                    if (!video.uploadedDate.isNullOrEmpty()) append(" • ${video.uploadedDate}")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    // The dock under it is the same card carrying on.
                    shape = if (isOffline) RoundedCornerShape(24.dp)
                        else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    footer = { if (!isOffline) channelRow() else Spacer(Modifier.height(6.dp)) }
                )
            }

            // The action dock: the foot of the title's card, a separate item only so
            // it can be sticky: the actions survive the first swipe instead of scrolling
            // away. Order is Like, Save, Listen as music, Share, Download. Its
            // row still scrolls internally so the buttons never squash on narrow
            // screens.
            if (!isOffline) stickyHeader(key = "action_dock") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    ActionDock(
                        engagement = engagement,
                        video = video,
                        onLikeClick = onLikeClick,
                        onDislikeClick = onDislikeClick,
                        dislikeCount = dislikeCount,
                        onSaveClick = onSaveClick,
                        onDownloadClick = onDownloadClick,
                        showListenAsMusic = showListenAsMusic,
                        onListenAsMusic = onListenAsMusic
                    )
                }
            }

            // Watching together: who with, and the reactions under the thumb.
            if (room != null) {
                item(key = "room") {
                    com.ivor.ivormusic.ui.friends.RoomStrip(
                        room, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).animateItem()
                    )
                }
            }

            // The playlist this is being watched through. Directly under the video's
            // own card because it is context for what is on screen rather than a section of
            // its own, and it is the only thing on the page that says where the
            // next video is coming from.
            if (queue != null) {
                item(key = "queue") {
                    Box(Modifier.padding(top = 12.dp)) {
                        PlayingFromPlaylistCard(queue = queue, onClick = onOpenQueue)
                    }
                }
            }

            // Live chat entry. On a live stream this replaces comments outright
            // rather than sitting above them: chat is where the conversation
            // actually is, and the comment section on a running broadcast is
            // usually empty or disabled, so offering both sent people to the dead
            // one.
            if (isLive) {
                item(key = "live_chat") { Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                    onClick = onLiveChatClick
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.vp_live_chat),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        LiveDot()
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = stringResource(R.string.vp_open_live_chat),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            }

            // Comments stay a door: the list itself is never rendered inline, it
            // slides up on tap. The description lives in VideoTitleCard.
            if (!isLive && !isOffline) {
                item(key = "about_${video.videoId}") {
                    CommentsDoor(
                        available = engagement?.commentsToken != null,
                        count = engagement?.commentCountText,
                        topComment = topComment,
                        onClick = onCommentsClick,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            } // if (!isLive && !isOffline)
            } // if (part != VideoInfoPart.RELATED)
            // Related Videos Section
            if (relatedVideos.isNotEmpty() && part != VideoInfoPart.DETAILS) {
                item(key = "related_header") {
                    Text(
                        // "Up Next" is a promise about what plays when this ends,
                        // and inside a playlist that promise belongs to the queue.
                        // These are then just recommendations, and saying so is the
                        // difference between the header being true and being wrong.
                        text = if (queue != null) stringResource(R.string.vp_related_videos) else stringResource(R.string.ps_up_next),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 4.dp)
                    )
                }
                items(relatedVideos, key = { it.videoId }) { relatedVideo ->
                    // Home's own card in its compact dress, so what to watch
                    // next looks and behaves like every other list of videos.
                    VideoCard(
                        video = relatedVideo,
                        onClick = { onVideoSelect(relatedVideo) },
                        onLongClick = onRelatedLongPress?.let { longPress -> { longPress(relatedVideo) } },
                        compact = true,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * The way into the comments: how many there are and, once the thread has been
 * read, the first of them. It never loads the thread itself, since that would
 * be a request for every video opened.
 */
@Composable
private fun CommentsDoor(
    available: Boolean,
    count: String?,
    topComment: com.ivor.ivormusic.data.CommentItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = available,
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Comment,
                    contentDescription = null,
                    tint = if (available) scheme.primary else scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.cd_comments),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (available) scheme.onSurface else scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )
                if (count != null) Text(
                    text = count,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant
                )
            }
            if (topComment != null) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AsyncImage(
                    model = topComment.authorAvatarUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHighest),
                    contentScale = ContentScale.Crop
                )
                Text(
                    text = topComment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Play and pause, with whatever the centre-button setting asks to put beside it.
 *
 * Skip with no playlist keeps the old split: fullscreen shows the skip buttons,
 * the watch page and a vertical live stream show play and pause alone. A
 * playlist in that mode still replaces the skips with previous and next.
 * Previous/next, and both, draw on every layout. A button with nowhere to go
 * stays put and dims, so the row does not shuffle under a finger.
 */
@Composable
internal fun PlayerCentreTransport(
    centre: com.ivor.ivormusic.data.VideoCentreButtons,
    showSkipInSkipMode: Boolean,
    queueActive: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    skipSeconds: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    endButtonSize: Dp,
    spacing: Dp,
    modifier: Modifier = Modifier,
    playPause: @Composable () -> Unit,
) {
    val showEnds = centre != com.ivor.ivormusic.data.VideoCentreButtons.SKIP || queueActive
    val showSkip = centre == com.ivor.ivormusic.data.VideoCentreButtons.BOTH ||
        (centre == com.ivor.ivormusic.data.VideoCentreButtons.SKIP && showSkipInSkipMode && !queueActive)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Make room for all five controls before making the row scroll.
        val compact = showEnds && showSkip && maxWidth < 344.dp
        val sideSize = if (compact) 48.dp else endButtonSize
        val gap = if (compact) 4.dp else spacing
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        ) {
            if (showEnds) {
                QueueSkipButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    enabled = hasPrevious,
                    onClick = onPrevious,
                    size = sideSize,
                )
            }
            if (showSkip) {
                SkipStepButton(
                    seconds = skipSeconds,
                    forward = false,
                    onClick = onSeekBackward,
                    size = if (showEnds) sideSize else null,
                )
            }
            playPause()
            if (showSkip) {
                SkipStepButton(
                    seconds = skipSeconds,
                    forward = true,
                    onClick = onSeekForward,
                    size = if (showEnds) sideSize else null,
                )
            }
            if (showEnds) {
                QueueSkipButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    enabled = hasNext,
                    onClick = onNext,
                    size = sideSize,
                )
            }
        }
    }
}

@Composable
private fun SkipStepButton(
    seconds: Int,
    forward: Boolean,
    onClick: () -> Unit,
    size: Dp?,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = if (size != null) Modifier.size(size) else Modifier,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
            contentColor = MaterialTheme.colorScheme.onMediaScrim
        )
    ) {
        SkipStepIcon(seconds = seconds, forward = forward)
    }
}

@Composable
internal fun SkipStepIcon(
    seconds: Int,
    forward: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onMediaScrim,
    /** False for the double-tap badge, which already writes the number beside the icon. */
    announce: Boolean = true,
) {
    val vector = when (seconds) {
        5 -> if (forward) Icons.Rounded.Forward5 else Icons.Rounded.Replay5
        30 -> if (forward) Icons.Rounded.Forward30 else Icons.Rounded.Replay30
        10 -> if (forward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10
        else -> null
    }
    val description = if (!announce) {
        null
    } else when {
        seconds == 10 && forward -> stringResource(R.string.vp_forward)
        seconds == 10 -> stringResource(R.string.vp_rewind)
        forward -> stringResource(R.string.vp_seek_forward, seconds)
        else -> stringResource(R.string.vp_seek_back, seconds)
    }
    if (vector != null) {
        Icon(vector, contentDescription = description, modifier = modifier, tint = tint)
    } else {
        Icon(
            painter = painterResource(
                if (forward) R.drawable.ic_media_forward_15 else R.drawable.ic_media_replay_15
            ),
            contentDescription = description,
            modifier = modifier,
            tint = tint,
        )
    }
}

@Composable
private fun PlayerSpeedButton(
    label: String,
    onClick: () -> Unit,
    shapes: androidx.compose.material3.IconButtonShapes,
) {
    val description = stringResource(
        R.string.vp_playback_speed,
        stringResource(R.string.vp_speed_short, label)
    )
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = description },
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
            contentColor = MaterialTheme.colorScheme.onMediaScrim
        ),
        shapes = shapes,
    ) {
        Text(
            text = stringResource(R.string.vp_speed_short, label),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PlayerPipButton(
    onClick: () -> Unit,
    shapes: androidx.compose.material3.IconButtonShapes,
) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
            contentColor = MaterialTheme.colorScheme.onMediaScrim
        ),
        shapes = shapes,
    ) {
        Icon(Icons.Rounded.PictureInPictureAlt, stringResource(R.string.vp_pip))
    }
}

/** The rate painted on the speed shortcut, without a trailing zero. */
internal fun playbackSpeedButtonLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) {
        speed.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')
    }

/**
 * Previous / next within the playlist, flanking play/pause.
 *
 * Only composed while a queue is running: on a one-off video both buttons would
 * be permanently dead, which is the same reason the media session withdraws the
 * transport commands (see VideoPlaybackService). Disabled rather than hidden at
 * the ends of the playlist, so the pair does not shuffle sideways under a finger
 * that is already reaching for it.
 */
@Composable
private fun QueueSkipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    onTonalSurface: Boolean = false
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (onTonalSurface) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.scrim.copy(alpha = 0.64f),
            contentColor = if (onTonalSurface) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onMediaScrim,
            disabledContainerColor = if (onTonalSurface) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            } else MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
            disabledContentColor = if (onTonalSurface) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            } else MaterialTheme.colorScheme.onMediaScrim.copy(0.35f)
        ),
        // Same "square flash" guard the rest of the control chrome uses.
        shapes = IconButtonDefaults.shapes()
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

/**
 * "Playing from <playlist>", with what comes next and the way into the queue.
 *
 * The one thing on the watch page that admits a playlist is running. Tapping it
 * opens [VideoQueueSheet]; the next title is spelled out rather than left to the
 * sheet because the question this card answers most often is "what am I about to
 * get", and answering it costs a line rather than a tap.
 */
@Composable
private fun PlayingFromPlaylistCard(
    queue: com.ivor.ivormusic.data.VideoQueue,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.PlaylistPlay,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Playing from ${queue.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = queue.videos.getOrNull(queue.index + 1)
                        ?.let { "${queue.positionLabel} • Next: ${it.title}" }
                        ?: "${queue.positionLabel} • Last video",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = stringResource(R.string.vp_open_queue),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Labeled tonal button for the action dock. Labels stay on every control -
 * an icon-only dock reads cleaner until the first time someone has to guess
 * what the third glyph does.
 */
@Composable
private fun DockActionButton(
    icon: ImageVector,
    label: String,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = 18.dp)
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Save entry in the dock: opens the save-to-playlist sheet with Watch Later
 * pinned on top. Behavior unchanged, only the container changed.
 */
@Composable
private fun DockSaveButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    DockActionButton(
        icon = Icons.Rounded.WatchLater,
        label = stringResource(R.string.action_save),
        contentDescription = stringResource(R.string.video_options_watch_later),
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * Listen-as-music entry in the dock, beside Save: the same migration the
 * playback settings offer, for the thumb that never opens settings.
 */
@Composable
private fun DockListenAsMusicButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    DockActionButton(
        icon = Icons.Rounded.MusicNote,
        label = stringResource(R.string.action_listen_as_music),
        contentDescription = stringResource(R.string.vpc_listen_as_music),
        onClick = onClick,
        modifier = modifier
    )
}
/** Watch together and Send to a friend; absent where there are no friends to have. */
@Composable
private fun DockFriendsButtons(video: VideoItem) {
    val send = com.ivor.ivormusic.ui.friends.rememberSendToFriend() ?: return
    val host = com.ivor.ivormusic.ui.friends.LocalFriendsHost.current ?: return
    // In a room already, its strip above says so and opens it.
    if (com.ivor.ivormusic.ui.friends.rememberRoomOf(video = true) == null) DockActionButton(
        icon = Icons.Rounded.Groups,
        label = stringResource(R.string.friends_room_row_video),
        contentDescription = null,
        onClick = { host.startRoom(null) }
    )
    DockActionButton(
        icon = Icons.Rounded.Group,
        label = stringResource(R.string.friends_send_row),
        contentDescription = null,
        onClick = { send(video.toSendItem()) }
    )
}

/**
 * Share entry in the dock. Fires the system share sheet with the video's
 * watch URL, same as before - only the container changed.
 */
@Composable
private fun DockShareButton(video: VideoItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    DockActionButton(
        icon = Icons.Rounded.Share,
        label = stringResource(R.string.video_options_share),
        contentDescription = stringResource(R.string.video_options_share),
        onClick = {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "https://youtube.com/watch?v=${video.videoId}")
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.video_options_share_chooser)))
        },
        modifier = modifier
    )
}

/**
 * Download entry in the dock, last in the action order. A new download opens
 * the quality-and-size sheet; an active or completed one retains its
 * cancel/delete behavior. This keeps the convenient status control without
 * bypassing the user's quality choice.
 */
@Composable
private fun DockDownloadButton(
    video: VideoItem,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember(context) {
        com.ivor.ivormusic.data.DownloadRepository.getInstance(context)
    }
    val downloadedVideos by repository.downloadedVideos.collectAsState()
    val progressMap by repository.downloadProgress.collectAsState()

    val downloaded = downloadedVideos.any { it.id == video.videoId }
    val progress = progressMap[video.videoId]
    val inFlight = progress != null &&
        (progress.status == com.ivor.ivormusic.data.DownloadStatus.DOWNLOADING ||
            progress.status == com.ivor.ivormusic.data.DownloadStatus.QUEUED)

    FilledTonalButton(
        onClick = {
            when {
                downloaded -> repository.deleteVideoDownload(video.videoId)
                inFlight -> repository.cancelDownload(video.videoId)
                else -> onDownloadClick()
            }
        },
        modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = 18.dp)
    ) {
        Icon(
            imageVector = when {
                downloaded -> Icons.Rounded.CheckCircle
                inFlight -> Icons.Rounded.Close
                else -> Icons.Rounded.Download
            },
            contentDescription = stringResource(R.string.song_options_download),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = when {
                downloaded -> stringResource(R.string.song_options_downloaded)
                inFlight -> "${((progress?.progress ?: 0f) * 100).toInt()}%"
                else -> stringResource(R.string.song_options_download)
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Like/dislike as an M3E connected button group: the active side fills with
 * primary and shape-morphs on select. Disabled until engagement loads. First
 * in the dock order, ahead of Save.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveLikeDislikeGroup(
    engagement: VideoEngagement?,
    onLikeClick: () -> Unit,
    onDislikeClick: () -> Unit,
    dislikeCount: String?,
    modifier: Modifier = Modifier
) {
    val likeStatus = engagement?.likeStatus ?: LikeStatus.INDIFFERENT
    val enabled = engagement != null
    val groupColors = ToggleButtonDefaults.colors(
        // The tone the dock's other buttons wear: grey here read as disabled.
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        checkedContainerColor = MaterialTheme.colorScheme.primary,
        checkedContentColor = MaterialTheme.colorScheme.onPrimary
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = modifier
    ) {
        // Like segment
        ToggleButton(
            checked = likeStatus == LikeStatus.LIKE,
            onCheckedChange = { onLikeClick() },
            enabled = enabled,
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            colors = groupColors,
            modifier = Modifier.height(48.dp)
        ) {
            Icon(
                imageVector = if (likeStatus == LikeStatus.LIKE) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                contentDescription = if (likeStatus == LikeStatus.LIKE) stringResource(R.string.vp_remove_like) else stringResource(R.string.like),
                modifier = Modifier.size(18.dp)
            )
            val likeCount = engagement?.likeCount
            if (!likeCount.isNullOrBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = likeCount,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Dislike segment
        ToggleButton(
            checked = likeStatus == LikeStatus.DISLIKE,
            onCheckedChange = { onDislikeClick() },
            enabled = enabled,
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = groupColors,
            modifier = Modifier.height(48.dp)
        ) {
            Icon(
                imageVector = if (likeStatus == LikeStatus.DISLIKE) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                contentDescription = if (likeStatus == LikeStatus.DISLIKE) stringResource(R.string.vp_remove_dislike) else stringResource(R.string.cd_dislike),
                modifier = Modifier.size(18.dp)
            )
            if (!dislikeCount.isNullOrBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = dislikeCount,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * The watch page's single action bar, in the user's order: Like, Save,
 * Listen as music, Share, Download. It is the foot of the title's card: the
 * same tone, rounded only below, so the two items read as one. The row fades
 * at an end it can still scroll towards instead of cutting a button in half.
 */
@Composable
private fun ActionDock(
    engagement: VideoEngagement?,
    video: VideoItem,
    onLikeClick: () -> Unit,
    onDislikeClick: () -> Unit,
    dislikeCount: String?,
    onSaveClick: () -> Unit,
    onDownloadClick: () -> Unit,
    /**
     * Show the Listen-as-music entry beside Save. False where the migration
     * has no audio path (live, device and external items) - the row is
     * absent rather than disabled.
     */
    showListenAsMusic: Boolean = false,
    onListenAsMusic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    Surface(
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fade = 32.dp.toPx()
                    // Both ends work in a right-to-left layout too: the scroll
                    // value counts from the start edge, wherever that is.
                    val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val left = if (rtl) scroll.canScrollForward else scroll.canScrollBackward
                    val right = if (rtl) scroll.canScrollBackward else scroll.canScrollForward
                    if (left) drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = fade),
                        blendMode = BlendMode.DstIn
                    )
                    if (right) drawRect(
                        Brush.horizontalGradient(
                            listOf(Color.Black, Color.Transparent),
                            startX = size.width - fade, endX = size.width
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
                .horizontalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
        ) {
            ExpressiveLikeDislikeGroup(
                engagement = engagement,
                onLikeClick = onLikeClick,
                onDislikeClick = onDislikeClick,
                dislikeCount = dislikeCount
            )
            DockSaveButton(onClick = onSaveClick)
            if (showListenAsMusic) {
                DockListenAsMusicButton(onClick = onListenAsMusic)
            }
            if (video.canTravel) DockFriendsButtons(video)
            DockShareButton(video = video)
            DockDownloadButton(video = video, onDownloadClick = onDownloadClick)
        }
    }
}

// ---------------- Helpers ----------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 72.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    
    // Expressive Spring Animation for Scale
    val scale by animateDpAsState(
        targetValue = if (isPressed) size * 0.95f else size,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 600f
        ),
        label = "ButtonScale"
    )
    
    // Shape Morphing
    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed) size / 3 else size / 2, // Morph from circle to squircle
        animationSpec = spring(
            dampingRatio = 0.5f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ButtonShape"
    )

    Surface(
        onClick = onClick,
        modifier = Modifier.size(scale),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.primaryContainer,
        interactionSource = interactionSource,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isBuffering && !isPlaying) {
                // Expressive Loading Indicator
                 LoadingIndicator(
                    modifier = Modifier.size(size * 0.5f),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    polygons = listOf(
                        MaterialShapes.SoftBurst,
                        MaterialShapes.Cookie9Sided,
                        MaterialShapes.Pill,
                        MaterialShapes.Sunny
                    )
                )
            } else {
                // Animated Icon with Scale/Rotate transition potential (kept simple for now)
                val iconSize = size * 0.45f
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

@Composable
fun ErrorOverlay(
    message: String,
    connectionAdvice: ConnectionAdvice?,
    onRetry: (() -> Unit)? = null,
) {
    // A connection refusal gets advice instead of a message: the Retry
    // below would fail the same way until the network changes.
    if (connectionAdvice != null) {
        ConnectionAdviceCard(connectionAdvice, onRetry)
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 420.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp)
            ) {
                Icon(
                    Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
                if (onRetry != null) {
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

/** Elapsed, or "elapsed / total" (or remaining) when [combined] is set. */
private fun videoElapsedReadout(
    positionMs: Long,
    durationMs: Long,
    remaining: Boolean,
    combined: Boolean,
): String {
    if (!combined || durationMs <= 0L) return formatDuration(positionMs)
    return "${formatDuration(positionMs)} / ${videoEndReadout(positionMs, durationMs, remaining)}"
}

/**
 * The figure on the far side of the seek bar, as [display] asks: the length,
 * the time left, or the clock time the video ends at.
 *
 * The end time is now plus what is left at [speed], in the phone's own 12 or
 * 24 hour clock. It is worked out again whenever the position moves, and once
 * every 20 seconds besides, so a paused video's end time keeps moving on with
 * the clock rather than standing still.
 */
@Composable
private fun videoEndText(
    positionMs: Long,
    durationMs: Long,
    display: com.ivor.ivormusic.data.VideoTimeDisplay,
    speed: Float,
): String {
    if (display != com.ivor.ivormusic.data.VideoTimeDisplay.ENDS_AT || durationMs <= 0L) {
        return videoEndReadout(
            positionMs, durationMs,
            display == com.ivor.ivormusic.data.VideoTimeDisplay.ELAPSED_REMAINING
        )
    }
    val context = LocalContext.current
    val tick by produceState(0) {
        while (true) {
            delay(20_000L)
            value += 1
        }
    }
    val clock = remember(context) { android.text.format.DateFormat.getTimeFormat(context) }
    val endsAt = remember(tick, positionMs, durationMs, speed) {
        val leftMs = (durationMs - positionMs).coerceAtLeast(0L) / speed.coerceAtLeast(0.1f)
        clock.format(java.util.Date(System.currentTimeMillis() + leftMs.toLong()))
    }
    return stringResource(R.string.video_ends_at, endsAt)
}

/** The figure on the far side of the seek bar: the length, or the time left. */
private fun videoEndReadout(positionMs: Long, durationMs: Long, remaining: Boolean): String {
    if (!remaining) return formatDuration(durationMs)
    return "−${formatDuration((durationMs - positionMs).coerceAtLeast(0L))}"
}

private fun formatDuration(millis: Long): String {
    if (millis <= 0) return "0:00"
    val seconds = millis / 1000
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

