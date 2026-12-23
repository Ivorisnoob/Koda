package com.ivor.ivormusic.ui.player
import com.ivor.ivormusic.ui.components.DismissibleSnackbarHost
import com.ivor.ivormusic.R
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.MusicQueueItem
import com.ivor.ivormusic.ui.components.QueueDragHandle
import com.ivor.ivormusic.ui.components.QueueRowContainer
import com.ivor.ivormusic.ui.components.queueDragLongPress
import com.ivor.ivormusic.ui.components.rememberQueueRemoval
import com.ivor.ivormusic.ui.components.rememberQueueReorderState
import com.ivor.ivormusic.ui.components.rememberFocusedQueueListState
import com.ivor.ivormusic.ui.components.SongArtwork
import com.ivor.ivormusic.data.LyricsResult
import com.ivor.ivormusic.data.isUnknownAlbum
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.queuePlaylistDateText
import com.ivor.ivormusic.data.playerlayout.ButtonLook
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutBlockKind
import com.ivor.ivormusic.data.playerlayout.LayoutSkin
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * Material 3 Expressive Gesture-Based Music Player
 * 
 * Design based on reference UI:
 * - "Playing From" header with album name at top
 * - Large carousel album art (tap to play/pause, swipe to change tracks)
 * - Song title and artist centered below
 * - Slider progress bar
 * - HorizontalFloatingToolbar at the bottom for actions (shuffle, repeat, favorite, download)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GesturePlayerSheetContent(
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
    val progress by viewModel.progress.collectAsState()
    val duration by viewModel.duration.collectAsState()
    val shuffleModeEnabled by viewModel.shuffleModeEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val currentQueue by viewModel.currentQueue.collectAsState()
    val currentQueueItemId by viewModel.currentQueueItemId.collectAsState()
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val isFavorite by viewModel.isCurrentSongLiked.collectAsState()
    
    // Lyrics state
    val lyricsResult by viewModel.lyricsResult.collectAsState()
    
    // Load more state
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    
    var showQueue by rememberPlayerQueueOpen()
    var showLyrics by rememberPlayerLyricsOpen()
    var showOptions by rememberNowPlayingOptionsOpen()

    // Sleep timer
    val sleepTimer = rememberSleepTimerControl(viewModel = viewModel)

    val surfaceColor = MaterialTheme.colorScheme.background
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    
    // Root guard against invalid dimensions during collapse transitions
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .stageGround(surfaceColor)
    ) {
        // Don't render anything if dimensions are too small
        if (maxWidth < 200.dp || maxHeight < 200.dp) {
            return@BoxWithConstraints
        }
        
        Crossfade(targetState = showQueue, label = "GesturePlayerQueueTransition") { isQueueVisible ->
            if (isQueueVisible) {
                GestureQueueView(
                    queue = currentQueue,
                    currentQueueItemId = currentQueueItemId,
                    onQueueItemClick = { item -> viewModel.skipToQueueItem(item.id) },
                    onCollapse = onCollapse,
                    onBackToPlayer = { showQueue = false },
                    onLoadMore = onLoadMore,
                    isLoadingMore = isLoadingMore,
                    isDownloaded = { id -> viewModel.isDownloaded(id) },
                    isDownloading = { id -> viewModel.isDownloading(id) },
                    isLocalOriginal = { song -> viewModel.isLocalOriginal(song) },
                    onSaveQueue = { name, description, onSaved ->
                        viewModel.saveQueueAsPlaylist(name, description, onSaved)
                    },
                    primaryColor = primaryColor,
                    onSurfaceColor = onSurfaceColor,
                    onSurfaceVariantColor = onSurfaceVariantColor,
                    onRemoveItem = { item -> viewModel.removeQueueItem(item.id) },
                    onMoveSong = { from, to -> viewModel.moveQueueItem(from, to) },
                    onUndoRemove = { viewModel.undoQueueRemoval() }
                )
            } else {
                GestureNowPlayingView(
                    currentSong = currentSong,
                    queue = currentQueue,
                    currentQueueItemId = currentQueueItemId,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering && playWhenReady,
                    progress = progress,
                    duration = duration,
                    shuffleModeEnabled = shuffleModeEnabled,
                    repeatMode = repeatMode,
                    isFavorite = isFavorite,
                    lyricsResult = lyricsResult,
                    showLyrics = showLyrics,
                    onToggleLyrics = { showLyrics = !showLyrics },
                    onSeekTo = { viewModel.seekTo(it) },
                    ambientBackground = ambientBackground,
                    onCollapse = onCollapse,
                    onShowQueue = { showQueue = true },
                    onShowOptions = { showOptions = true },
                    onArtistClick = onArtistClick,
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onToggleRepeat = { viewModel.toggleRepeat() },
                    onToggleFavorite = { viewModel.toggleCurrentSongLike() },
                    onToggleDownload = { currentSong?.let { viewModel.toggleDownload(it) } },
                    sleepTimerActive = sleepTimer.active,
                    onSleepTimerClick = sleepTimer.open,
                    onPlayPauseToggle = {
                        playerHaptics.playPause(!viewModel.isPlaying.value)
                        viewModel.togglePlayPause()
                    },
                    onQueueItemChange = { item ->
                        playerHaptics.skip()
                        viewModel.skipToQueueItem(item.id)
                    },

                    isDownloaded = currentSong?.let { viewModel.isDownloaded(it.id) } ?: false,
                    isDownloading = currentSong?.let { viewModel.isDownloading(it.id) } ?: false,
                    isLocalOriginal = currentSong?.let { viewModel.isLocalOriginal(it) } ?: false,
                    primaryColor = primaryColor,
                    onSurfaceColor = onSurfaceColor,
                    onSurfaceVariantColor = onSurfaceVariantColor
                )
            }
        }
    }


    // The overflow menu, gated on a song so it can never open against nothing.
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
 * Gesture-based Now Playing View matching the reference design
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GestureNowPlayingView(
    currentSong: Song?,
    queue: List<MusicQueueItem>,
    currentQueueItemId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    progress: Long,
    duration: Long,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    isFavorite: Boolean,
    lyricsResult: LyricsResult,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onSeekTo: (Long) -> Unit,
    ambientBackground: Boolean,
    onCollapse: () -> Unit,
    onShowQueue: () -> Unit,
    onShowOptions: () -> Unit,
    onArtistClick: (String) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit,
    sleepTimerActive: Boolean,
    onSleepTimerClick: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onQueueItemChange: (MusicQueueItem) -> Unit,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isLocalOriginal: Boolean,
    primaryColor: Color,
    onSurfaceColor: Color,
    onSurfaceVariantColor: Color
) {
    // Simple current song index for the custom carousel
    val currentIndex = remember(currentQueueItemId, queue) {
        if (queue.isEmpty()) 0
        else queue.indexOfFirst { it.id == currentQueueItemId }
            .coerceIn(0, queue.lastIndex.coerceAtLeast(0))
    }

    // Swipe-to-skip on the song information. It steps the queue rather than
    // calling the ViewModel's skip, because that is what the carousel above
    // does — and the carousel follows currentIndex, so it slides across to
    // meet the new song instead of the two disagreeing. Both ends clamp: this
    // style has no prev/next buttons, so running off the queue must be a
    // no-op, not a wrap.
    val swipeToSkip = rememberSwipeToSkip(
        onNext = { queue.getOrNull(currentIndex + 1)?.let(onQueueItemChange) },
        onPrevious = { queue.getOrNull(currentIndex - 1)?.let(onQueueItemChange) }
    )
    
    val albumArtUrl = currentSong?.highResThumbnailUrl 
        ?: currentSong?.thumbnailUrl 
        ?: currentSong?.albumArtUri?.toString()
    
    // Use BoxWithConstraints to guard against invalid dimensions during transitions
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Don't render content if dimensions are too small (during collapse animation)
        if (maxWidth < 100.dp || maxHeight < 100.dp) {
            return@BoxWithConstraints
        }

        // Calculate width to match album art exactly (Pre-calculated for nested scopes)
        val progressBarWidth = if (queue.isNotEmpty()) maxWidth * 0.90f else maxWidth * 0.98f

        
        Box(modifier = Modifier.fillMaxSize()) {
            // Chromatic Mist ambient background
            ChromaticMistBackground(
                albumArtUrl = albumArtUrl,
                enabled = ambientBackground,
                modifier = Modifier.stageBleed().fillMaxSize()
            )
            
            Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ========== 1. TOP BAR ==========
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Collapse button
                GestureRoundButton(
                    onClick = onCollapse,
                    modifier = Modifier
                        .size(48.dp)
                        .captureAs("gesture.collapse", 20) { gestureButton(LayoutAction.COLLAPSE, ButtonLook.TONAL) }
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, "Collapse", modifier = Modifier.size(28.dp))
                }

                // Lyrics Toggle Button (center)
                GesturePill(
                    checked = showLyrics,
                    onClick = onToggleLyrics,
                    icon = Icons.Rounded.Lyrics,
                    label = gestureLyricsLabel(showLyrics),
                    modifier = Modifier.captureAs("gesture.lyrics", 21) {
                        gestureButton(LayoutAction.LYRICS, ButtonLook.OUTLINED)
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GestureRoundButton(
                        onClick = onShowQueue,
                        modifier = Modifier
                            .size(48.dp)
                            .captureAs("gesture.queue", 22) { gestureButton(LayoutAction.QUEUE, ButtonLook.TONAL) }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            "Queue",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            
            // ========== 2. "PLAYING FROM" HEADER (right below top bar) ==========
            Spacer(modifier = Modifier.height(12.dp))
            GestureHeader(
                song = currentSong,
                modifier = Modifier
                    .fillMaxWidth()
                    .captureAs("gesture.header", 23) {
                        captureBlock(LayoutBlockKind.HEADER, LayoutSkin.GESTURE)
                    }
            )
            
            // ========== CENTER CONTENT (vertically centered) ==========
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                // Push album down slightly
                Spacer(modifier = Modifier.height(16.dp))
                
                // ========== 3. ALBUM ART / LYRICS (Crossfade) ==========
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 0.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Guard against invalid dimensions during collapse transitions
                    // Use minimum usable size (not just zero) for high DPI compatibility
                    if (maxWidth < 50.dp || maxHeight < 50.dp) {
                        return@BoxWithConstraints
                    }
                    
                    // Use FULL available width for HUGE album art - ensure positive size
                    val albumSize = maxWidth.coerceAtLeast(1.dp)
                    
                    Box(
                        modifier = Modifier
                            .size(albumSize)
                            .captureAs("gesture.art", 0) {
                                captureBlock(LayoutBlockKind.COVER, LayoutSkin.GESTURE) {
                                    copy(action = LayoutAction.PLAY_PAUSE)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Crossfade(targetState = showLyrics, label = "AlbumLyricsCrossfade") { isLyricsVisible ->
                            if (isLyricsVisible) {
                                // Key on song ID to force complete reset when song changes
                                key(currentSong?.id) {
                                    // Synced Lyrics View
                                    SyncedLyricsView(
                                        lyricsResult = lyricsResult,
                                        currentPositionMs = progress,
                                        isPlaying = isPlaying,
                                        onSeekTo = onSeekTo,
                                        primaryColor = primaryColor,
                                        onSurfaceColor = onSurfaceColor,
                                        onSurfaceVariantColor = onSurfaceVariantColor
                                    )
                                }
                            } else {
                                // Album Art Carousel
                                if (queue.isNotEmpty()) {
                                    SwipeableAlbumCarousel(
                                        queue = queue,
                                        currentIndex = currentIndex,
                                        isPlaying = isPlaying,
                                        isBuffering = isBuffering,
                                        onPlayPauseToggle = onPlayPauseToggle,
                                        onQueueItemChange = onQueueItemChange
                                    )
                                } else if (currentSong != null) {
                                    // Single album art
                                    SingleAlbumArt(
                                        song = currentSong,
                                        isPlaying = isPlaying,
                                        isBuffering = isBuffering,
                                        onPlayPauseToggle = onPlayPauseToggle
                                    )
                                }
                            }
                        }
                    }
                }
                
                // Centered song info and progress area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // ========== 4. SONG INFO ==========
                        GestureTitle(
                            song = currentSong,
                            onArtistClick = onArtistClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .captureAs("gesture.title", 10) {
                                    captureBlock(LayoutBlockKind.TITLE, LayoutSkin.GESTURE)
                                }
                                .swipeToSkip(swipeToSkip)
                                .swipeToSkipFollow(swipeToSkip)
                        )
                        
                        Spacer(modifier = Modifier.height(30.dp))
                        // ========== 5. WAVY PROGRESS BAR (Expressive Style) ==========
                        
                        Column(
                            modifier = Modifier
                                .width(progressBarWidth)
                                .captureAs("gesture.scrubber", 30) {
                                    captureBlock(LayoutBlockKind.SCRUBBER, LayoutSkin.GESTURE) {
                                        copy(showDetail = true, motion = true)
                                    }
                                }
                        ) {
                            // Track the finger locally while scrubbing; seek once on
                            // release instead of on every drag frame (rebuffer storms).
                            var scrubPosition by remember { mutableStateOf<Float?>(null) }
                            val displayedProgress = scrubPosition?.toLong() ?: progress
                            val scrubReturnPoint = LocalScrubReturnPoint.current
                            // Advanced from the clock each frame rather than
                            // sprung toward a once-a-second sample - see
                            // rememberSmoothProgress.
                            val smoothProgress = rememberSmoothProgress(
                                positionMs = progress,
                                durationMs = duration,
                                isPlaying = isPlaying,
                                scrubPositionMs = scrubPosition
                            )

                            val thickStroke = Stroke(width = with(LocalDensity.current) { 6.dp.toPx() }, cap = StrokeCap.Round)

                            // Wavy progress with invisible slider overlay for touch
                            Box(contentAlignment = Alignment.Center) {
                                ExpressiveScrubber(
                                    progress = { smoothProgress.value },
                                    modifier = Modifier.fillMaxWidth().height(scrubberTrackHeight(14.dp)),
                                    stroke = thickStroke,
                                    trackStroke = thickStroke,
                                    color = primaryColor,
                                    trackColor = onSurfaceVariantColor.copy(alpha = 0.15f)
                                )

                                // Invisible slider for touch interaction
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
                                        if (!cancelled) scrubPosition?.let { onSeekTo(it.toLong()) }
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDuration(displayedProgress),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = onSurfaceVariantColor
                                )
                                Text(
                                    text = formatDuration(duration), 
                                    style = MaterialTheme.typography.labelMedium, 
                                    color = onSurfaceVariantColor
                                )
                            }
                        }
                    }
                }
            }
            
            PlayerVisualizerSlot(
                modifier = Modifier
                    .fillMaxWidth()
                    .captureAs("gesture.visualizer", 31) {
                        captureBlock(LayoutBlockKind.VISUALIZER, LayoutSkin.KODA)
                    }
            )

            // ========== 6. FLOATING TOOLBAR (Action Buttons) ==========
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GesturePlayerToolbar(
                    shuffleModeEnabled = shuffleModeEnabled,
                    repeatMode = repeatMode,
                    isFavorite = isFavorite,
                    isDownloaded = isDownloaded,
                    isDownloading = isDownloading,
                    isLocalOriginal = isLocalOriginal,
                    onShowOptions = onShowOptions,
                    onToggleShuffle = onToggleShuffle,
                    onToggleRepeat = onToggleRepeat,
                    onToggleFavorite = onToggleFavorite,
                    onToggleDownload = onToggleDownload,
                    sleepTimerActive = sleepTimerActive,
                    onSleepTimerClick = onSleepTimerClick,
                    primaryColor = primaryColor,
                    onSurfaceVariantColor = onSurfaceVariantColor,
                    modifier = Modifier.captureAs("gesture.toolbar", 40) {
                        captureBlock(LayoutBlockKind.TOOLBAR, LayoutSkin.GESTURE)
                    }
                )

                Spacer(modifier = Modifier.height(56.dp))
            }
        }
        }
    }
}

/**
 * Floating toolbar using official Material 3 Expressive HorizontalFloatingToolbar
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun GesturePlayerToolbar(
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isLocalOriginal: Boolean,
    onShowOptions: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit,
    sleepTimerActive: Boolean,
    onSleepTimerClick: () -> Unit,
    primaryColor: Color,
    onSurfaceVariantColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp),
        contentAlignment = Alignment.Center
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            modifier = Modifier.scale(1.15f),
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
            floatingActionButton = {
                // Use FAB for the favorite button (highlighted action)
                FloatingToolbarDefaults.StandardFloatingActionButton(
                    onClick = onToggleFavorite,
                    containerColor = if (isFavorite) 
                        MaterialTheme.colorScheme.primaryContainer 
                    else 
                        FloatingActionButtonDefaults.containerColor,
                    contentColor = if (isFavorite) 
                        MaterialTheme.colorScheme.primary 
                    else 
                        MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    com.ivor.ivormusic.ui.components.LikeBurstIcon(
                        isFavorite = isFavorite,
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else onSurfaceVariantColor
                    )
                }
            },
            content = {
                // Shuffle toggle
                IconToggleButton(
                    checked = shuffleModeEnabled,
                    onCheckedChange = { onToggleShuffle() }
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle"
                    )
                }
                
                // Repeat toggle
                IconToggleButton(
                    checked = repeatMode != Player.REPEAT_MODE_OFF,
                    onCheckedChange = { onToggleRepeat() }
                ) {
                    Icon(
                        imageVector = when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> Icons.Default.RepeatOne
                            else -> Icons.Default.Repeat
                        },
                        contentDescription = "Repeat"
                    )
                }
                
                // Download button (or local indicator)
                if (isLocalOriginal) {
                    IconButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Rounded.Smartphone,
                            contentDescription = "Local File"
                        )
                    }
                } else {
                    IconToggleButton(
                        checked = isDownloaded,
                        onCheckedChange = { onToggleDownload() }
                    ) {
                        if (isDownloading) {
                            CircularWavyProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = primaryColor
                            )
                        } else {
                            Icon(
                                imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                contentDescription = if (isDownloaded) "Downloaded" else "Download"
                            )
                        }
                    }
                }
                
                // Sleep timer
                IconButton(onClick = onSleepTimerClick) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = "Sleep timer",
                        tint = if (sleepTimerActive) primaryColor else LocalContentColor.current
                    )
                }

                // Overflow menu, last in the row as the convention has it
                IconButton(onClick = onShowOptions) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options"
                    )
                }
            }
        )
    }
}

/**
 * Custom Swipeable Album Carousel with smooth sliding animations
 * 
 * Architecture:
 * - Uses a continuous float position for the carousel
 * - Pre-renders 5 albums (-2 to +2) so transitions are instant
 * - External changes animate smoothly via spring physics
 * - No flickering, no delayed loading
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwipeableAlbumCarousel(
    queue: List<MusicQueueItem>,
    currentIndex: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlayPauseToggle: () -> Unit,
    onQueueItemChange: (MusicQueueItem) -> Unit
) {
    val styleWheel = LocalPlayerStyleWheelController.current
    // The carousel position as a continuous float
    // Position 0 = first song centered, Position 1 = second song centered, etc.
    var targetPosition by remember { mutableFloatStateOf(currentIndex.toFloat()) }
    // An AutoMix has already dissolved the centre cover into the next song,
    // so the carousel steps there at once rather than scrolling a copy in.
    val mixedIn = com.ivor.ivormusic.service.arrivedByAutoMix(queue.getOrNull(currentIndex)?.song?.id)
    val animatedPosition by animateFloatAsState(
        targetValue = targetPosition,
        animationSpec = if (mixedIn) androidx.compose.animation.core.snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "CarouselPosition"
    )
    
    // Track if user is dragging (to pause external sync during drag)
    var isDragging by remember { mutableStateOf(false) }
    
    // Sync with external index changes (e.g., from queue click, skip buttons)
    LaunchedEffect(currentIndex) {
        if (!isDragging && targetPosition.roundToInt() != currentIndex) {
            // Smoothly animate to the new position
            targetPosition = currentIndex.toFloat()
        }
    }
    
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Guard against invalid dimensions during transitions
        // Use minimum usable size (not just zero) for high DPI compatibility
        if (maxWidth < 50.dp || maxHeight < 50.dp) {
            return@BoxWithConstraints
        }
        
        // Sizing calculations - BIGGER for better visibility
        val albumSize = (minOf(maxWidth * 0.90f, maxHeight * 0.95f)).coerceAtLeast(1.dp)
        val cornerRadius = albumSize * 0.08f
        
        // Spacing between album centers
        val spacing = albumSize * 0.75f
        val spacingPx = with(LocalDensity.current) { spacing.toPx() }
        
        // Track starting position when drag begins
        var dragStartPosition by remember { mutableFloatStateOf(0f) }
        
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(albumSize)
                .stageClipSides()
                .pointerInput(queue.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { 
                            isDragging = true
                            dragStartPosition = targetPosition
                        },
                        onDragEnd = {
                            isDragging = false
                            // Snap to nearest integer position
                            val nearestIndex = targetPosition.roundToInt().coerceIn(0, queue.lastIndex)
                            val startIndex = dragStartPosition.roundToInt()
                            
                            // Always trigger song change if we moved to different index
                            if (nearestIndex != startIndex && nearestIndex in 0..queue.lastIndex) {
                                onQueueItemChange(queue[nearestIndex])
                            }
                            targetPosition = nearestIndex.toFloat()
                        },
                        onDragCancel = {
                            isDragging = false
                            // Return to start position on cancel
                            targetPosition = dragStartPosition.roundToInt().toFloat().coerceIn(0f, queue.lastIndex.toFloat())
                        },
                        onHorizontalDrag = { _, amount ->
                            val delta = -amount / spacingPx // Negative: drag right = go to lower index
                            val newPosition = (targetPosition + delta).coerceIn(0f, queue.lastIndex.toFloat())
                            targetPosition = newPosition
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Render albums in range: visible ones around the current position
            // Pre-render 2 extra on each side for smooth transitions
            val centerIndex = animatedPosition.roundToInt()
            val visibleRange = (centerIndex - 2).coerceAtLeast(0)..(centerIndex + 2).coerceAtMost(queue.lastIndex)
            
            visibleRange.forEach { songIndex ->
                val queueItem = queue[songIndex]
                val song = queueItem.song
                
                // Position relative to center (0 = centered)
                val relativePosition = songIndex.toFloat() - animatedPosition
                val distanceFromCenter = relativePosition.absoluteValue
                
                // Skip rendering if too far off (optimization)
                if (distanceFromCenter > 2.5f) return@forEach
                
                // Size: full at center, smaller at sides
                val sizeMultiplier = (1f - distanceFromCenter * 0.30f).coerceIn(0.55f, 1f)
                val currentSize = albumSize * sizeMultiplier
                val currentCornerRadius = cornerRadius * sizeMultiplier
                
                // Alpha: full at center, faded at sides
                val alpha = (1f - distanceFromCenter * 0.45f).coerceIn(0.35f, 1f)
                
                // Rotation: tilted based on position
                val rotation = relativePosition * 8f
                
                // Z-index: center album on top
                val zIndex = (10f - distanceFromCenter * 3f).coerceAtLeast(0f)
                
                // X position from center
                val xOffset = spacing * relativePosition
                
                // Y offset for depth (side albums drop down)
                val yOffset = 10.dp * distanceFromCenter
                
                // Is this the "current" centered album?
                val isCentered = distanceFromCenter < 0.5f
                
                val imgUrl = song.highResThumbnailUrl 
                    ?: song.thumbnailUrl 
                    ?: song.albumArtUri?.toString()
                
                // Use key for stable identity
                key(queueItem.id) {
                    Surface(
                        modifier = Modifier
                            .size(currentSize)
                            .offset(x = xOffset, y = yOffset)
                            .zIndex(zIndex)
                            .alpha(alpha)
                            .graphicsLayer { rotationZ = rotation }
                            .then(
                                if (isCentered) {
                                    Modifier
                                        .coverTaps(LocalCoverSeek.current) { onPlayPauseToggle() }
                                        .styleWheelHold(styleWheel)
                                } else Modifier
                            ),
                        shape = RoundedCornerShape(currentCornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = if (isCentered) 16.dp else 4.dp
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Album art with stable loading
                            if (imgUrl != null) {
                                PlayerArtwork(
                                    song = song,
                                    motionEligible = isCentered,
                                    contentDescription = song.title,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(currentCornerRadius)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            
                            // Fallback gradient if no image
                            if (imgUrl == null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(currentSize * 0.35f),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                    )
                                }
                            }
                            
                            // Play/Pause overlay only for centered album when paused/buffering
                            if (isCentered && songIndex == currentIndex && (isBuffering || !isPlaying)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(currentCornerRadius))
                                        .background(Color.Black.copy(alpha = 0.35f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isBuffering) {
                                        LoadingIndicator(
                                            modifier = Modifier.size(60.dp),
                                            color = Color.White,
                                            polygons = listOf(
                                                MaterialShapes.SoftBurst,
                                                MaterialShapes.Cookie9Sided,
                                                MaterialShapes.Pill,
                                                MaterialShapes.Sunny
                                            )
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play",
                                            modifier = Modifier.size(68.dp),
                                            tint = Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}



/**
 * Single Album Art (fallback when no queue)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SingleAlbumArt(
    song: Song?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlayPauseToggle: () -> Unit
) {
    val styleWheel = LocalPlayerStyleWheelController.current
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Guard against invalid dimensions during transitions
        // Use minimum usable size (not just zero) for high DPI compatibility
        if (maxWidth < 50.dp || maxHeight < 50.dp) {
            return@BoxWithConstraints
        }
        
        // Use 98% of available space for HUGE album art - ensure positive size
        val albumSize = (minOf(maxWidth, maxHeight) * 0.98f).coerceAtLeast(1.dp)
        val cornerRadius = (albumSize * 0.10f).coerceAtLeast(0.dp)
        
        Surface(
            modifier = Modifier
                .size(albumSize)
                .coverTaps(LocalCoverSeek.current) { onPlayPauseToggle() }
                .styleWheelHold(styleWheel),
            shape = RoundedCornerShape(cornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 16.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val artSong = song?.takeIf { it.thumbnailUrl != null || it.albumArtUri != null }

                if (artSong != null) {
                    PlayerArtwork(
                        song = artSong,
                        contentDescription = artSong.title,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(cornerRadius)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(albumSize * 0.35f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        )
                    }
                }
                
                // Play/Pause overlay
                if (isBuffering || !isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(cornerRadius))
                            .background(Color.Black.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isBuffering) {
                            LoadingIndicator(
                                modifier = Modifier.size(64.dp),
                                color = Color.White,
                                polygons = listOf(
                                    MaterialShapes.SoftBurst,
                                    MaterialShapes.Cookie9Sided,
                                    MaterialShapes.Pill,
                                    MaterialShapes.Sunny
                                )
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play",
                                modifier = Modifier.size(72.dp),
                                tint = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Gesture Queue View
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GestureQueueView(
    queue: List<MusicQueueItem>,
    currentQueueItemId: String?,
    onQueueItemClick: (MusicQueueItem) -> Unit,
    onCollapse: () -> Unit,
    onBackToPlayer: () -> Unit,
    onLoadMore: () -> Unit,
    isLoadingMore: Boolean,
    isDownloaded: (String) -> Boolean,
    isDownloading: (String) -> Boolean,
    isLocalOriginal: (Song) -> Boolean,
    primaryColor: Color,
    onSurfaceColor: Color,
    onSurfaceVariantColor: Color,
    onRemoveItem: (MusicQueueItem) -> Unit = {},
    onMoveSong: (from: Int, to: Int) -> Unit = { _, _ -> },
    onUndoRemove: () -> Unit = {},
    onSaveQueue: (name: String, description: String?, onSaved: (String, Int) -> Unit) -> Unit,
) {
    val currentSong = queue.find { it.id == currentQueueItemId }?.song
    val currentQueueIndex = remember(queue, currentQueueItemId) {
        queue.indexOfFirst { it.id == currentQueueItemId }
    }
    val listState = rememberFocusedQueueListState(
        currentQueueIndex = currentQueueIndex,
        leadingItemCount = 1,
    )
    val rowKeys = remember(queue) { queue.map { it.id } }
    val reorder = rememberQueueReorderState(
        listState = listState,
        keys = rowKeys,
        onMove = onMoveSong,
        onSettle = {}
    )
    val removal = rememberQueueRemoval(onUndo = onUndoRemove)
    var showSaveDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // Guard against invalid dimensions during transitions
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (maxWidth < 100.dp || maxHeight < 100.dp) {
            return@BoxWithConstraints
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .statusBarsPadding()
                    .padding(top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = onCollapse,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, "Collapse", modifier = Modifier.size(28.dp))
                }
                
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic, 
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ps_up_next),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = { showSaveDialog = true },
                        enabled = queue.isNotEmpty(),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistAdd,
                            stringResource(R.string.queue_save_as_playlist),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = onBackToPlayer,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.MusicNote, "Now Playing", modifier = Modifier.size(24.dp))
                    }
                }
            }
            
            // Queue Content
            if (queue.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp), 
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(80.dp),
                            tint = onSurfaceVariantColor.copy(alpha = 0.3f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Queue is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = onSurfaceVariantColor
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Current song header
                    currentSong?.let { song ->
                        item(key = "now_playing_gesture_header") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Featured album art
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val hasArt = song.thumbnailUrl != null || song.albumArtUri != null

                                    Surface(
                                        modifier = Modifier
                                            .size(140.dp)
                                            .clickable { onBackToPlayer() },
                                        shape = RoundedCornerShape(28.dp),
                                        shadowElevation = 8.dp,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        if (hasArt) {
                                            SongArtwork(
                                                song = song,
                                                contentDescription = "Now Playing",
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(28.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(48.dp),
                                                    tint = onSurfaceVariantColor.copy(alpha = 0.3f)
                                                )
                                            }
                                        }
                                    }
                                }
                                
                                Text(
                                    text = song.title.takeIf { !isUnknownTitle(it) } ?: "Untitled",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = onSurfaceColor
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = song.artist.takeIf { !isUnknownArtist(it) } ?: "Unknown Artist",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = onSurfaceVariantColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                
                                Spacer(modifier = Modifier.height(20.dp))
                                
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = onSurfaceVariantColor.copy(alpha = 0.1f)
                                    )
                                    Text(
                                        text = "QUEUE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = onSurfaceVariantColor,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = onSurfaceVariantColor.copy(alpha = 0.1f)
                                    )
                                }
                                
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }
                    
                    // Queue items. Occurrence-qualified keys, so a reorder moves
                    // one row rather than re-keying every row it passed.
                    itemsIndexed(
                        queue,
                        key = { index, _ -> rowKeys.getOrElse(index) { "gesture_queue_$index" } }
                    ) { index, queueItem ->
                        val song = queueItem.song
                        val isCurrent = queueItem.id == currentQueueItemId
                        val key = rowKeys.getOrElse(index) { "gesture_queue_$index" }
                        val isDragging = reorder.draggingKey == key

                        QueueRowContainer(
                            isDragging = isDragging,
                            dragOffset = reorder.offsetFor(key),
                            removeEnabled = queue.size > 1,
                            onRemove = {
                                onRemoveItem(queueItem)
                                removal.onRemoved(song.title)
                            },
                            modifier = if (isDragging) Modifier else Modifier.animateItem()
                        ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .queueDragLongPress(reorder, key),
                            shape = RoundedCornerShape(20.dp),
                            color = if (isCurrent) primaryColor.copy(alpha = 0.12f) 
                                   else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = if (isCurrent) androidx.compose.foundation.BorderStroke(
                                1.5.dp, 
                                primaryColor.copy(alpha = 0.3f)
                            ) else null,
                            onClick = { onQueueItemClick(queueItem) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.width(28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCurrent) {
                                        com.ivor.ivormusic.ui.components.NowPlayingInlineBars(
                                            modifier = Modifier.size(20.dp),
                                            color = primaryColor,
                                        )
                                    } else {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = onSurfaceVariantColor
                                        )
                                    }
                                }
                                
                                Spacer(modifier = Modifier.width(12.dp))
                                
                                val songImgUrl = song.thumbnailUrl ?: song.albumArtUri?.toString()
                                
                                Surface(
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shadowElevation = if (isCurrent) 4.dp else 2.dp
                                ) {
                                    if (songImgUrl != null) {
                                        AsyncImage(
                                            model = songImgUrl,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(16.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = onSurfaceVariantColor.copy(alpha = 0.3f)
                                            )
                                        }
                                    }
                                }
                                
                                Spacer(modifier = Modifier.width(16.dp))
                                
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) {
                                            primaryColor
                                        } else {
                                            com.ivor.ivormusic.ui.components.nowPlayingTitleColor(song.id, onSurfaceColor)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isCurrent) primaryColor.copy(alpha = 0.7f) else onSurfaceVariantColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                
                                Spacer(modifier = Modifier.width(8.dp))

                                // Download Status Icon
                                if (isDownloading(song.id)) {
                                    CircularWavyProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = if (isCurrent) primaryColor else onSurfaceVariantColor
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else if (isDownloaded(song.id)) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Downloaded",
                                        tint = if (isCurrent) primaryColor else onSurfaceVariantColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else if (isLocalOriginal(song)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Smartphone,
                                        contentDescription = "Local",
                                        tint = if (isCurrent) primaryColor.copy(alpha = 0.7f) else onSurfaceVariantColor.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }

                                QueueDragHandle(
                                    state = reorder,
                                    rowKey = key,
                                    tint = onSurfaceVariantColor.copy(alpha = 0.7f)
                                )

                                IconButton(
                                    onClick = {
                                        onRemoveItem(queueItem)
                                        removal.onRemoved(song.title)
                                    },
                                    enabled = queue.size > 1,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove from queue",
                                        tint = onSurfaceVariantColor
                                    )
                                }
                            }
                        }
                        }
                    }

                    // Load More Button with expressive shape morphing
                    item(key = "gesture_queue_load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Button(
                                onClick = onLoadMore,
                                enabled = !isLoadingMore,
                                shapes = ButtonDefaults.shapes(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 16.dp)
                            ) {
                                if (isLoadingMore) {
                                    LoadingIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        polygons = listOf(
                                            MaterialShapes.Cookie9Sided,
                                            MaterialShapes.Pill,
                                            MaterialShapes.Sunny
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(stringResource(R.string.loading), style = MaterialTheme.typography.titleSmall)
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Filled.QueueMusic, 
                                        contentDescription = null, 
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(stringResource(R.string.load_more), style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        DismissibleSnackbarHost(
            hostState = removal.hostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        )

        if (showSaveDialog) {
            CreatePlaylistDialog(
                initialName = stringResource(
                    R.string.queue_save_default_name,
                    remember { queuePlaylistDateText() }
                ),
                onDismiss = { showSaveDialog = false },
                onCreate = { name, description ->
                    showSaveDialog = false
                    onSaveQueue(name, description) { savedName, trackCount ->
                        removal.announce(
                            context.resources.getQuantityString(
                                R.plurals.queue_saved_to_playlist,
                                trackCount,
                                trackCount,
                                savedName
                            )
                        )
                    }
                }
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun gestureButton(action: LayoutAction, look: ButtonLook) =
    captureBlock(LayoutBlockKind.BUTTON, LayoutSkin.GESTURE) { copy(action = action, look = look) }

/** The lyrics pill's word: what a tap goes to. */
internal fun gestureLyricsLabel(showLyrics: Boolean): String = if (showLyrics) "Now Playing" else "Lyrics"

/* ------------------------------------------------------------------ */
/* Pieces, shared with blocks in Gesture's skin                        */
/* ------------------------------------------------------------------ */

/** A round top-bar button on the high container, lit in the accent while on. */
@Composable
internal fun GestureRoundButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    content: @Composable () -> Unit
) {
    FilledIconButton(
        onClick = onClick,
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (checked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (checked) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
    ) {
        content()
    }
}

/** A labelled pill, filled in the accent while on: the lyrics toggle at the top. */
@Composable
internal fun GesturePill(
    checked: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (checked) MaterialTheme.colorScheme.primary
               else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (checked) MaterialTheme.colorScheme.onPrimary
                       else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (checked) MaterialTheme.colorScheme.onPrimary
                       else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/** "Playing From" over the album name, centred under the top bar. */
@Composable
internal fun GestureHeader(song: Song?, modifier: Modifier = Modifier) {
    val albumName = song?.album?.takeIf { !isUnknownAlbum(it) } ?: "Unknown Album"
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Playing From",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = albumName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

/** The title centred under the carousel, with the artist under it. */
@Composable
internal fun GestureTitle(
    song: Song?,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    artistEnabled: Boolean = true,
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = song?.title?.takeIf { !isUnknownTitle(it) } ?: "Untitled",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.songTitleHold()
        )
        Spacer(modifier = Modifier.height(4.dp))
        val artistName = song?.artist?.takeIf { !isUnknownArtist(it) } ?: "Unknown Artist"
        Text(
            text = artistName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clickable(enabled = artistEnabled && artistName != "Unknown Artist") { onArtistClick(artistName) },
            textAlign = TextAlign.Center
        )
        PlayerAudioQualityBadge(modifier = Modifier.padding(top = 8.dp))
    }
}

/* ------------------------------------------------------------------ */
/* Gesture's skin for custom layouts                                   */
/* ------------------------------------------------------------------ */

/**
 * Gesture's floating toolbar as a block: Like as its button, then shuffle,
 * repeat, download, the sleep timer and the menu. It is also what a toolbar in
 * Koda's own look draws, since it reads in any layout.
 */
@Composable
internal fun GestureToolbarBlock(host: LayoutHost) {
    val viewModel = host.viewModel
    val song by viewModel.currentSong.collectAsState()
    val shuffle by viewModel.shuffleModeEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val liked by viewModel.isCurrentSongLiked.collectAsState()
    val downloadingIds by viewModel.downloadingIds.collectAsState()
    val downloadedSongs by viewModel.downloadedSongs.collectAsState()
    val current = song
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GesturePlayerToolbar(
            shuffleModeEnabled = shuffle,
            repeatMode = repeatMode,
            isFavorite = liked,
            isDownloaded = current != null && downloadedSongs.any { it.id == current.id },
            isDownloading = current != null && current.id in downloadingIds,
            isLocalOriginal = current != null && viewModel.isLocalOriginal(current),
            onShowOptions = { host.onAction(LayoutAction.OPTIONS) },
            onToggleShuffle = { host.onAction(LayoutAction.SHUFFLE) },
            onToggleRepeat = { host.onAction(LayoutAction.REPEAT) },
            onToggleFavorite = { host.onAction(LayoutAction.LIKE) },
            onToggleDownload = { host.onAction(LayoutAction.DOWNLOAD) },
            sleepTimerActive = host.sleepTimerActive,
            onSleepTimerClick = { host.onAction(LayoutAction.SLEEP_TIMER) },
            primaryColor = MaterialTheme.colorScheme.primary,
            onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * A block drawn by Gesture's own pieces. The cover is the carousel of the
 * queue, swiped through song by song; tonal and filled are the round top-bar
 * button, outlined the labelled pill, plain a bare icon as on the toolbar.
 */
@Composable
internal fun GestureSkinBlock(
    block: LayoutBlock,
    host: LayoutHost,
    motionArtwork: Boolean,
    fallback: @Composable (LayoutInk) -> Unit,
) {
    val song by host.viewModel.currentSong.collectAsState()
    val scheme = MaterialTheme.colorScheme
    when (block.kind) {
        LayoutBlockKind.COVER -> GestureSkinCover(block, host, song, motionArtwork)
        LayoutBlockKind.TITLE -> SkinTitleFrame(block, host) { frame ->
            GestureTitle(
                song = song,
                onArtistClick = host.onArtistClick,
                artistEnabled = host.interactive,
                modifier = frame
            )
        }
        LayoutBlockKind.HEADER -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GestureHeader(song = song, modifier = Modifier.fillMaxWidth())
        }
        LayoutBlockKind.SCRUBBER -> LayoutScrubber(
            host = host,
            color = scheme.primary,
            trackColor = scheme.onSurfaceVariant.copy(alpha = 0.15f),
            timeColor = scheme.onSurfaceVariant,
            stroke = 6.dp,
            trackHeight = 14.dp,
            // Gesture's line waves whether or not the music is playing.
            wavesOnlyWhilePlaying = false,
            flat = !block.motion,
            showTimes = block.showDetail,
            timesPadding = 4.dp,
            verticalArrangement = Arrangement.Top
        )
        LayoutBlockKind.TOOLBAR -> GestureToolbarBlock(host)
        LayoutBlockKind.BUTTON -> GestureSkinButton(block, host)
        else -> fallback(LayoutInk(scheme.background, scheme.onSurface))
    }
}

/** The carousel, or the one cover when nothing is queued; the lyrics take its square in place. */
@Composable
private fun GestureSkinCover(block: LayoutBlock, host: LayoutHost, song: Song?, primary: Boolean) {
    val viewModel = host.viewModel
    val queue by viewModel.currentQueue.collectAsState()
    val currentQueueItemId by viewModel.currentQueueItemId.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val haptics = rememberPlayerHaptics()
    val currentIndex = remember(currentQueueItemId, queue) {
        if (queue.isEmpty()) 0
        else queue.indexOfFirst { it.id == currentQueueItemId }.coerceIn(0, queue.lastIndex.coerceAtLeast(0))
    }
    val showLyrics = host.lyricsOpen && primary
    val onTap: () -> Unit = rememberBlockAction(block, host)
    val scheme = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Crossfade(targetState = showLyrics, label = "GestureSkinArtLyrics") { lyrics ->
            when {
                lyrics -> key(song?.id) {
                    CoverLyrics(
                        host = host,
                        primary = scheme.primary,
                        ink = scheme.onSurface,
                        inkVariant = scheme.onSurfaceVariant
                    )
                }
                queue.isNotEmpty() -> SwipeableAlbumCarousel(
                    queue = queue,
                    currentIndex = currentIndex,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering && playWhenReady,
                    onPlayPauseToggle = onTap,
                    onQueueItemChange = { item ->
                        if (host.interactive) {
                            haptics.skip()
                            viewModel.skipToQueueItem(item.id)
                        }
                    }
                )
                song != null -> SingleAlbumArt(
                    song = song,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering && playWhenReady,
                    onPlayPauseToggle = onTap
                )
            }
        }
    }
}

@Composable
private fun GestureSkinButton(block: LayoutBlock, host: LayoutHost) {
    val action = block.action
    val state = rememberLayoutActionState(action, host)
    val onClick = rememberBlockAction(block, host)
    val label = action.label()
    val checked = state.checked == true
    when (block.look) {
        ButtonLook.OUTLINED -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GesturePill(
                checked = checked,
                onClick = onClick,
                icon = state.iconFor(action, ActionGlyphs.FILLED),
                label = if (action == LayoutAction.LYRICS) gestureLyricsLabel(checked) else label,
            )
        }
        ButtonLook.PLAIN -> IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalContentColor provides if (checked) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                LayoutActionIcon(action, state, label, Modifier.layoutIcon(24.dp), ActionGlyphs.FILLED)
            }
        }
        else -> GestureRoundButton(
            onClick = onClick,
            checked = checked || block.look == ButtonLook.FILLED,
            modifier = Modifier.fillMaxSize()
        ) {
            LayoutActionIcon(
                action, state, label,
                Modifier.layoutIcon(if (action == LayoutAction.COLLAPSE) 28.dp else 24.dp),
                ActionGlyphs.FILLED
            )
        }
    }
}
