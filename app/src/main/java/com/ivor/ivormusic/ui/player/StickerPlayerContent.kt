package com.ivor.ivormusic.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.ui.components.LikeBurstIcon
import com.ivor.ivormusic.data.playerlayout.ButtonLook
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutBlockKind
import com.ivor.ivormusic.data.playerlayout.LayoutSkin
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Sticker Player - the die-cut playful style.
 *
 * The album art is die-cut into a per-track MaterialShapes sticker slapped
 * at a slight angle onto a flat color-block board. Pure-flat contract: the
 * sticker's "lift" is a thick flat outline ring plus its resting tilt, not
 * a shadow.
 *
 * Signature moves:
 * - The sticker is grabbable: small drags rubber-band back with an
 *   underdamped spring; a committed horizontal drag peels it off screen and
 *   the next track's sticker slaps on with an overshooting entrance.
 * - Tap squashes and stretches the sticker (and toggles playback); the
 *   action commits immediately, the animation follows.
 * - It sways almost imperceptibly while music plays and sits perfectly
 *   straight when paused.
 * - Each track gets its own die-cut shape - the cut is part of the song's
 *   identity.
 *
 * See docs/PLAYER_STYLES_PURE_EXPRESSIVE_CONCEPTS.md section 4.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StickerPlayerSheetContent(
    viewModel: PlayerViewModel,
    ambientBackground: Boolean = true,
    onCollapse: () -> Unit,
    onLoadMore: () -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    /** Hand this song to the video player; null where there is no video pipeline. */
    onWatchAsVideo: (() -> Unit)? = null,
    onAlbumClick: (String) -> Unit = {},
    onOpenAlbum: (com.ivor.ivormusic.data.PlaylistDisplayItem) -> Unit = {}
) {
    // Back is handled once by ExpandablePlayer, which previews the collapse
    // as a gesture instead of firing at the end of one. A BackHandler here
    // would be registered later and silently win.

    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val playerHaptics = rememberPlayerHaptics()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val duration by viewModel.duration.collectAsState()
    val shuffleModeEnabled by viewModel.shuffleModeEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val currentQueue by viewModel.currentQueue.collectAsState()
    val currentQueueItemId by viewModel.currentQueueItemId.collectAsState()
    val isFavorite by viewModel.isCurrentSongLiked.collectAsState()
    val lyricsResult by viewModel.lyricsResult.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()

    var showQueue by rememberPlayerQueueOpen()
    var showLyrics by rememberPlayerLyricsOpen()

    // Swipe-to-skip on the song information. The sticker itself keeps its own
    // peel: that gesture throws the art off the canvas and slaps the next one
    // on, which is this style's whole identity and is not a spring-back. Same
    // direction and the same commit, a different animation, on purpose.
    val swipeToSkip = rememberSwipeToSkip(
        onNext = { playerHaptics.skip(); viewModel.skipToNext() },
        onPrevious = { playerHaptics.skip(); viewModel.skipToPrevious() }
    )
    var showOptions by rememberNowPlayingOptionsOpen()

    // Color-block board: two flat tonal fields meeting on a hard edge.
    val boardTop = MaterialTheme.colorScheme.surfaceContainerLow
    val boardBottom = MaterialTheme.colorScheme.surfaceContainerLowest
    val ink = MaterialTheme.colorScheme.onSurface
    val inkVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val chipColor = MaterialTheme.colorScheme.secondaryContainer
    val onChip = MaterialTheme.colorScheme.onSecondaryContainer

    // Same chip pair the sticker's own controls use, so the picker looks cut
    // from the same sheet.
    val sleepTimer = rememberSleepTimerControl(
        viewModel = viewModel,
        accent = chipColor,
        onAccent = onChip
    )
    val accent = MaterialTheme.colorScheme.primary

    Box(modifier = Modifier.fillMaxSize()) {
        // Board background: hard two-block split, no gradient.
        Column(modifier = Modifier.stageBleed().fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.45f)
                    .background(boardTop)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.55f)
                    .background(boardBottom)
            )
        }

        Crossfade(targetState = showQueue, label = "StickerQueueTransition") { queueVisible ->
            if (queueVisible) {
                EditorialQueueView(
                    queue = currentQueue,
                    currentQueueItemId = currentQueueItemId,
                    onQueueItemClick = { item -> viewModel.skipToQueueItem(item.id) },
                    onRemoveItem = { item -> viewModel.removeQueueItem(item.id) },
                    onMoveSong = { from, to -> viewModel.moveQueueItem(from, to) },
                    onUndoRemove = { viewModel.undoQueueRemoval() },
                    onLoadMore = onLoadMore,
                    isLoadingMore = isLoadingMore,
                    onCollapse = onCollapse,
                    onBackToPlayer = { showQueue = false },
                    onSaveQueue = { name, description, onSaved ->
                        viewModel.saveQueueAsPlaylist(name, description, onSaved)
                    },
                    field = boardBottom,
                    accent = ink
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {

                    // ========== TOP BAR ==========
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialCircleButton(
                            onClick = onCollapse,
                            accent = chipColor,
                            field = onChip,
                            size = 44.dp,
                            modifier = Modifier.captureAs("sticker.collapse", 20) {
                                stickerButton(LayoutAction.COLLAPSE, ButtonLook.TONAL)
                            }
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowDown, "Collapse",
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EditorialCircleButton(
                                onClick = sleepTimer.open,
                                accent = if (sleepTimer.active) ink else chipColor,
                                field = if (sleepTimer.active) chipColor else onChip,
                                size = 44.dp,
                                modifier = Modifier.captureAs("sticker.sleep", 21) {
                                    stickerButton(LayoutAction.SLEEP_TIMER, ButtonLook.TONAL)
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Bedtime, "Sleep timer",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            EditorialCircleButton(
                                onClick = { showQueue = true },
                                accent = chipColor,
                                field = onChip,
                                size = 44.dp,
                                modifier = Modifier.captureAs("sticker.queue", 22) {
                                    stickerButton(LayoutAction.QUEUE, ButtonLook.TONAL)
                                }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.QueueMusic, "Queue",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            EditorialCircleButton(
                                onClick = { showOptions = true },
                                accent = chipColor,
                                field = onChip,
                                size = 44.dp,
                                modifier = Modifier.captureAs("sticker.options", 23) {
                                    stickerButton(LayoutAction.OPTIONS, ButtonLook.TONAL)
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.MoreVert, "More options",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // ========== THE STICKER ==========
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .captureAs("sticker.art", 0) {
                                captureBlock(LayoutBlockKind.COVER, LayoutSkin.STICKER) {
                                    copy(action = LayoutAction.PLAY_PAUSE)
                                }
                            }
                    ) {
                        Crossfade(targetState = showLyrics, label = "StickerLyrics") { lyricsVisible ->
                            if (lyricsVisible) {
                                SyncedLyricsView(
                                    lyricsResult = lyricsResult,
                                    currentPositionMs = progress,
                                    isPlaying = isPlaying,
                                    onSeekTo = { viewModel.seekTo(it) },
                                    primaryColor = accent,
                                    onSurfaceColor = ink,
                                    onSurfaceVariantColor = inkVariant
                                )
                            } else {
                                DraggableSticker(
                                    currentSong = currentSong,
                                    isPlaying = isPlaying,
                                    isBuffering = isBuffering && playWhenReady && !isPlaying,
                                    onPlayPause = {
                                        playerHaptics.playPause(!viewModel.isPlaying.value)
                                        viewModel.togglePlayPause()
                                    },
                                    onLike = { viewModel.toggleCurrentSongLike() },
                                    onNext = { playerHaptics.skip(); viewModel.skipToNext() },
                                    onPrevious = { playerHaptics.skip(); viewModel.skipToPrevious() },
                                    ringColor = chipColor,
                                    placeholderColor = chipColor,
                                    placeholderIconColor = onChip
                                )
                            }
                        }
                    }

                    // ========== TITLE / ARTIST ==========
                    // Wrapped so the song information is one swipe target the
                    // full width of the player, not two text-shaped ones.
                    StickerTitle(
                        song = currentSong,
                        onArtistClick = onArtistClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .captureAs("sticker.title", 10) {
                                captureBlock(LayoutBlockKind.TITLE, LayoutSkin.STICKER)
                            }
                            .swipeToSkip(swipeToSkip)
                            .swipeToSkipFollow(swipeToSkip)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // ========== PROGRESS ==========
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .captureAs("sticker.scrubber", 30) {
                                captureBlock(LayoutBlockKind.SCRUBBER, LayoutSkin.STICKER) {
                                    copy(showDetail = true, motion = true)
                                }
                            }
                    ) {
                        var scrubPosition by remember { mutableStateOf<Float?>(null) }
                        val displayedProgress = scrubPosition?.toLong() ?: progress
                        val scrubReturnPoint = LocalScrubReturnPoint.current
                        // Advanced from the clock each frame rather than sprung
                        // toward a once-a-second sample - see
                        // rememberSmoothProgress.
                        val smoothProgress = rememberSmoothProgress(
                            positionMs = progress,
                            durationMs = duration,
                            isPlaying = isPlaying,
                            scrubPositionMs = scrubPosition
                        )
                        val lineStroke = Stroke(
                            width = with(LocalDensity.current) { 4.dp.toPx() },
                            cap = StrokeCap.Round
                        )
                        Box(contentAlignment = Alignment.Center) {
                            ExpressiveScrubber(
                                progress = { smoothProgress.value },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(scrubberTrackHeight(14.dp)),
                                color = accent,
                                trackColor = inkVariant.copy(alpha = 0.25f),
                                stroke = lineStroke,
                                trackStroke = lineStroke,
                                amplitude = { if (isPlaying) 1f else 0f }
                            )
                            Slider(
                                interactionSource = LocalPlayerScrubInteraction.current,
                                value = scrubPosition ?: progress.toFloat(),
                                // Through the return point: the drag leaves a marker where it
                                // started and snaps back onto it, and letting go on the marker
                                // is "never mind" rather than a seek. See ScrubReturnPoint.
                                onValueChange = {
                                    scrubPosition = scrubReturnPoint.follow(
                                        value = it,
                                        rangeEnd = duration.toFloat().coerceAtLeast(1f)
                                    ) { smoothProgress.value }
                                },
                                onValueChangeFinished = {
                                    val cancelled = scrubReturnPoint.release()
                                    if (!cancelled) scrubPosition?.let { viewModel.seekTo(it.toLong()) }
                                    scrubPosition = null
                                },
                                valueRange = 0f..(duration.toFloat().coerceAtLeast(1f)),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.Transparent,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatEditorialTime(displayedProgress),
                                style = MaterialTheme.typography.labelMedium,
                                color = inkVariant
                            )
                            Text(
                                text = formatEditorialTime(duration),
                                style = MaterialTheme.typography.labelMedium,
                                color = inkVariant
                            )
                        }
                    }

                    PlayerVisualizerSlot(
                        modifier = Modifier
                            .fillMaxWidth()
                            .captureAs("sticker.visualizer", 31) {
                                captureBlock(LayoutBlockKind.VISUALIZER, LayoutSkin.KODA)
                            }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // ========== CHIPS ==========
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialCircleButton(
                            onClick = { playerHaptics.skip(); viewModel.skipToPrevious() },
                            accent = chipColor,
                            field = onChip,
                            size = 56.dp,
                            modifier = Modifier.captureAs("sticker.previous", 40) {
                                stickerButton(LayoutAction.PREVIOUS, ButtonLook.FILLED)
                            }
                        ) {
                            Icon(
                                Icons.Default.SkipPrevious, "Previous",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        EditorialCircleButton(
                            onClick = { playerHaptics.skip(); viewModel.skipToNext() },
                            accent = chipColor,
                            field = onChip,
                            size = 56.dp,
                            modifier = Modifier.captureAs("sticker.next", 41) {
                                stickerButton(LayoutAction.NEXT, ButtonLook.FILLED)
                            }
                        ) {
                            Icon(Icons.Default.SkipNext, "Next", modifier = Modifier.size(28.dp))
                        }
                        EditorialChip(
                            checked = isFavorite,
                            onClick = { viewModel.toggleCurrentSongLike() },
                            accent = chipColor,
                            field = onChip,
                            modifier = Modifier
                                .size(48.dp)
                                .captureAs("sticker.like", 42) {
                                    stickerButton(LayoutAction.LIKE, ButtonLook.OUTLINED)
                                }
                        ) {
                            LikeBurstIcon(isFavorite = isFavorite, iconSize = 20.dp)
                        }
                        EditorialChip(
                            checked = shuffleModeEnabled,
                            onClick = { viewModel.toggleShuffle() },
                            accent = chipColor,
                            field = onChip,
                            modifier = Modifier
                                .size(48.dp)
                                .captureAs("sticker.shuffle", 43) {
                                    stickerButton(LayoutAction.SHUFFLE, ButtonLook.OUTLINED)
                                }
                        ) {
                            Icon(Icons.Default.Shuffle, "Shuffle", modifier = Modifier.size(20.dp))
                        }
                        EditorialChip(
                            checked = repeatMode != Player.REPEAT_MODE_OFF,
                            onClick = { viewModel.toggleRepeat() },
                            accent = chipColor,
                            field = onChip,
                            modifier = Modifier
                                .size(48.dp)
                                .captureAs("sticker.repeat", 44) {
                                    stickerButton(LayoutAction.REPEAT, ButtonLook.OUTLINED)
                                }
                        ) {
                            Icon(
                                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne
                                else Icons.Default.Repeat,
                                "Repeat",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        EditorialChip(
                            checked = showLyrics,
                            onClick = { showLyrics = !showLyrics },
                            accent = chipColor,
                            field = onChip,
                            modifier = Modifier
                                .size(48.dp)
                                .captureAs("sticker.lyrics", 45) {
                                    stickerButton(LayoutAction.LYRICS, ButtonLook.OUTLINED)
                                }
                        ) {
                            Icon(Icons.Rounded.Lyrics, "Lyrics", modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .height(8.dp)
                    )
                }
            }
        }
    }

    // The overflow menu. Hosted here rather than above the style dispatch so
    // it sits inside this player's own composition, and gated on a song so the
    // sheet can never open against nothing.
    if (showOptions) {
        currentSong?.let { song ->
            NowPlayingOptionsSheet(
                song = song,
                viewModel = viewModel,
                onDismiss = { showOptions = false },
                onArtistClick = onArtistClick,
                onWatchAsVideo = onWatchAsVideo,
                onAlbumClick = onAlbumClick,
                onOpenAlbum = onOpenAlbum
            )
        }
    }
}

/**
 * The grabbable sticker. Tap = play/pause with squash-and-stretch,
 * double-tap = like with a pop, small drags rubber-band home, committed
 * horizontal drags peel the sticker away and skip.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DraggableSticker(
    currentSong: Song?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlayPause: () -> Unit,
    onLike: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    ringColor: Color,
    placeholderColor: Color,
    placeholderIconColor: Color,
    motionEligible: Boolean = true
) {
    val dieCuts = remember {
        listOf(
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Sunny,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Flower,
            MaterialShapes.Gem,
            MaterialShapes.Puffy
        )
    }
    val polygon = remember(currentSong?.id) {
        dieCuts[abs(currentSong?.id?.hashCode() ?: 0) % dieCuts.size]
    }
    val shape = remember(polygon) { EditorialPolygonShape(polygon) }

    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scaleX = remember { Animatable(1f) }
    val scaleY = remember { Animatable(1f) }
    var peeling by remember { mutableStateOf(false) }

    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnPlayPause by rememberUpdatedState(onPlayPause)
    val currentOnLike by rememberUpdatedState(onLike)
    val styleWheel = LocalPlayerStyleWheelController.current

    // New track: the fresh sticker slaps on with an overshooting entrance.
    LaunchedEffect(currentSong?.id) {
        // An AutoMix has already dissolved the cover into this song.
        if (com.ivor.ivormusic.service.arrivedByAutoMix(currentSong?.id)) {
            scaleX.snapTo(1f)
            scaleY.snapTo(1f)
            return@LaunchedEffect
        }
        scaleX.snapTo(0.7f)
        scaleY.snapTo(0.7f)
        launch {
            scaleX.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
        scaleY.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
        )
    }

    // Sway while playing, sit straight when paused. The spring chases a
    // moving target while playing so the pause settle is smooth.
    val infinite = rememberInfiniteTransition(label = "StickerSway")
    val sway by infinite.animateFloat(
        initialValue = -2f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "StickerSwayValue"
    )
    val tilt by animateFloatAsState(
        targetValue = if (isPlaying) sway else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "StickerTilt"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (maxWidth < 50.dp || maxHeight < 50.dp) return@BoxWithConstraints
        val stickerSize = minOf(maxWidth, maxHeight) * 0.78f
        val peelThresholdPx = with(LocalDensity.current) { 110.dp.toPx() }
        val peelDistancePx = with(LocalDensity.current) { maxWidth.toPx() * 1.2f }

        Box(
            modifier = Modifier
                .size(stickerSize)
                .graphicsLayer {
                    translationX = offset.value.x
                    translationY = offset.value.y
                    rotationZ = tilt + offset.value.x / 40f
                    this.scaleX = scaleX.value
                    this.scaleY = scaleY.value
                }
                .border(width = 7.dp, color = ringColor, shape = shape)
                .clip(shape)
                .background(placeholderColor)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            currentOnPlayPause()
                            scope.launch {
                                scaleX.snapTo(1.12f)
                                scaleY.snapTo(0.86f)
                                launch {
                                    scaleX.animateTo(
                                        1f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                                scaleY.animateTo(
                                    1f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        },
                        onDoubleTap = {
                            currentOnLike()
                            scope.launch {
                                scaleX.snapTo(1.18f)
                                scaleY.snapTo(1.18f)
                                launch {
                                    scaleX.animateTo(
                                        1f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                                scaleY.animateTo(
                                    1f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (peeling) return@detectDragGestures
                            scope.launch { offset.snapTo(offset.value + dragAmount) }
                        },
                        onDragEnd = {
                            if (peeling) return@detectDragGestures
                            val dx = offset.value.x
                            if (abs(dx) > peelThresholdPx) {
                                peeling = true
                                scope.launch {
                                    // Peel away in the drag direction, skip,
                                    // then let the new sticker slap on.
                                    val direction = if (dx > 0) 1f else -1f
                                    offset.animateTo(
                                        Offset(direction * peelDistancePx, offset.value.y),
                                        tween(durationMillis = 220)
                                    )
                                    if (direction > 0) currentOnPrevious() else currentOnNext()
                                    offset.snapTo(Offset.Zero)
                                    peeling = false
                                }
                            } else {
                                scope.launch {
                                    // Rubber-band home, underdamped on purpose.
                                    offset.animateTo(
                                        Offset.Zero,
                                        spring(
                                            dampingRatio = 0.35f,
                                            stiffness = Spring.StiffnessLow
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            if (!peeling) {
                                scope.launch { offset.animateTo(Offset.Zero, spring()) }
                            }
                        }
                    )
                }
                // Last in the chain: consumes the post-long-press hold
                // stream before the tap and drag detectors see it.
                .styleWheelHold(styleWheel),
            contentAlignment = Alignment.Center
        ) {
            val artSong = currentSong?.takeIf { it.thumbnailUrl != null || it.albumArtUri != null }
            if (artSong != null) {
                PlayerArtwork(
                    song = artSong,
                    contentDescription = "Album Art",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    motionEligible = motionEligible
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = placeholderIconColor,
                    modifier = Modifier.size(stickerSize * 0.3f)
                )
            }
            if (isBuffering) {
                LoadingIndicator(
                    modifier = Modifier.size(40.dp),
                    color = ringColor,
                    polygons = listOf(
                        MaterialShapes.SoftBurst,
                        MaterialShapes.Cookie9Sided,
                        MaterialShapes.Pill,
                        MaterialShapes.Sunny
                    )
                )
            }
        }
    }
}

private fun stickerButton(action: LayoutAction, look: ButtonLook) =
    captureBlock(LayoutBlockKind.BUTTON, LayoutSkin.STICKER) { copy(action = action, look = look) }

/* ------------------------------------------------------------------ */
/* Pieces, shared with blocks in Sticker's skin                        */
/* ------------------------------------------------------------------ */

/** The title set heavy and centred, over the artist in spaced capitals. */
@Composable
internal fun StickerTitle(
    song: Song?,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    artistEnabled: Boolean = true,
) {
    Column(modifier = modifier) {
        Text(
            text = song?.title?.takeIf { !isUnknownTitle(it) } ?: "Untitled",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .songTitleHold()
                .padding(horizontal = 24.dp)
        )
        val artistName = song?.artist?.takeIf { !isUnknownArtist(it) } ?: "Unknown Artist"
        Text(
            text = artistName.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = artistEnabled && artistName != "Unknown Artist") {
                    onArtistClick(artistName)
                }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
        PlayerAudioQualityBadge(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 2.dp)
        )
    }
}

/* ------------------------------------------------------------------ */
/* Sticker's skin for custom layouts                                   */
/* ------------------------------------------------------------------ */

/**
 * A block drawn by Sticker's own pieces. The cover is the grabbable sticker
 * (tap to play, double tap to like, peel it off to skip); filled and tonal are
 * the round chip-coloured buttons (inverted while on), outlined and plain the
 * bare chip that fills when on.
 */
@Composable
internal fun StickerSkinBlock(
    block: LayoutBlock,
    host: LayoutHost,
    motionArtwork: Boolean,
    fallback: @Composable (LayoutInk) -> Unit,
) {
    val viewModel = host.viewModel
    val song by viewModel.currentSong.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val chipColor = scheme.secondaryContainer
    val onChip = scheme.onSecondaryContainer
    when (block.kind) {
        LayoutBlockKind.COVER -> {
            val isPlaying by viewModel.isPlaying.collectAsState()
            val isBuffering by viewModel.isBuffering.collectAsState()
            val playWhenReady by viewModel.playWhenReady.collectAsState()
            val showLyrics = host.lyricsOpen && motionArtwork
            Box(Modifier.fillMaxSize()) {
                Crossfade(targetState = showLyrics, label = "StickerSkinArtLyrics") { lyrics ->
                    if (lyrics) {
                        CoverLyrics(
                            host = host,
                            primary = scheme.primary,
                            ink = scheme.onSurface,
                            inkVariant = scheme.onSurfaceVariant
                        )
                    } else {
                        DraggableSticker(
                            currentSong = song,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering && playWhenReady && !isPlaying,
                            onPlayPause = rememberBlockAction(block, host),
                            onLike = { host.onAction(LayoutAction.LIKE) },
                            onNext = rememberLayoutCallback(host, LayoutAction.NEXT, enabled = block.swipeToSkip),
                            onPrevious = rememberLayoutCallback(host, LayoutAction.PREVIOUS, enabled = block.swipeToSkip),
                            ringColor = chipColor,
                            placeholderColor = chipColor,
                            placeholderIconColor = onChip,
                            motionEligible = motionArtwork
                        )
                    }
                }
            }
        }
        LayoutBlockKind.TITLE -> SkinTitleFrame(block, host) { frame ->
            StickerTitle(
                song = song,
                onArtistClick = host.onArtistClick,
                artistEnabled = host.interactive,
                modifier = frame
            )
        }
        LayoutBlockKind.SCRUBBER -> LayoutScrubber(
            host = host,
            color = scheme.primary,
            trackColor = scheme.onSurfaceVariant.copy(alpha = 0.25f),
            timeColor = scheme.onSurfaceVariant,
            stroke = 4.dp,
            trackHeight = 14.dp,
            flat = !block.motion,
            showTimes = block.showDetail,
            verticalArrangement = Arrangement.Top
        )
        LayoutBlockKind.BUTTON -> StickerSkinButton(block, host, chipColor, onChip)
        else -> fallback(LayoutInk(scheme.surfaceContainerLowest, scheme.onSurface))
    }
}

@Composable
private fun StickerSkinButton(block: LayoutBlock, host: LayoutHost, chipColor: Color, onChip: Color) {
    val action = block.action
    val state = rememberLayoutActionState(action, host)
    val onClick = rememberBlockAction(block, host)
    val label = action.label()
    val ink = MaterialTheme.colorScheme.onSurface
    when (block.look) {
        ButtonLook.FILLED, ButtonLook.TONAL -> {
            // Inverted while on, as the sleep timer is.
            val lit = state.checked == true
            EditorialCircleButton(
                onClick = onClick,
                accent = if (lit) ink else chipColor,
                field = if (lit) chipColor else onChip,
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(contentAlignment = Alignment.Center) {
                    val big = minOf(maxWidth, maxHeight) >= 52.dp
                    LayoutActionIcon(
                        action, state, label,
                        Modifier.layoutIcon(
                            when {
                                big -> 28.dp
                                action == LayoutAction.COLLAPSE -> 26.dp
                                else -> 22.dp
                            }
                        ),
                        ActionGlyphs.FILLED
                    )
                }
            }
        }
        else -> EditorialChip(
            checked = state.checked == true,
            onClick = onClick,
            accent = chipColor,
            field = onChip,
            modifier = Modifier.fillMaxSize()
        ) {
            LayoutActionIcon(action, state, label, Modifier.layoutIcon(20.dp), ActionGlyphs.FILLED)
        }
    }
}
