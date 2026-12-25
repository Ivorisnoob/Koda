package com.ivor.ivormusic.ui.player

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import com.ivor.ivormusic.ui.components.DismissibleSnackbarHost
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import androidx.media3.common.Player
import com.ivor.ivormusic.data.LyricsResult
import com.ivor.ivormusic.data.MusicQueueItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.queuePlaylistDateText
import com.ivor.ivormusic.data.playerlayout.BlockShape
import com.ivor.ivormusic.data.playerlayout.ButtonLook
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutBlockKind
import com.ivor.ivormusic.data.playerlayout.LayoutSkin
import com.ivor.ivormusic.ui.components.LikeBurstIcon
import com.ivor.ivormusic.ui.components.QueueDragHandle
import com.ivor.ivormusic.ui.components.QueueRowContainer
import com.ivor.ivormusic.ui.components.queueDragLongPress
import com.ivor.ivormusic.ui.components.rememberQueueRemoval
import com.ivor.ivormusic.ui.components.rememberQueueReorderState
import com.ivor.ivormusic.ui.components.rememberFocusedQueueListState
import kotlin.math.abs

/**
 * Editorial Player - the two-tone magazine style.
 *
 * Modeled on Google's Material 3 Expressive announcement mock (the "Serafina"
 * player screen). Pure-flat contract: no gradients, no shadows, no scrims.
 * Exactly two colors plus the artwork - a flat field (primaryContainer) and
 * one accent (onPrimaryContainer) carry every element. Hierarchy comes from
 * size and shape only.
 *
 * Signature moves:
 * - Album art die-cut into a per-track MaterialShapes polygon that morphs to
 *   a new cut on every track change.
 * - Display serif italic headline, re-typeset per track like a new spread.
 * - PLAY/PAUSE word pill: the label is the icon.
 * - Wavy-played / flat-remaining progress line whose wave settles on pause.
 *
 * See docs/PLAYER_STYLES_PURE_EXPRESSIVE_CONCEPTS.md section 5.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorialPlayerSheetContent(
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
    var showOptions by rememberNowPlayingOptionsOpen()

    // The two-tone contract: field + accent, nothing else.
    val field = MaterialTheme.colorScheme.primaryContainer
    val accent = MaterialTheme.colorScheme.onPrimaryContainer

    // The picker follows the same two tones, so it reads as another page of
    // this player rather than a sheet borrowed from somewhere else.
    val sleepTimer = rememberSleepTimerControl(
        viewModel = viewModel,
        accent = accent,
        onAccent = field,
        container = field,
        onContainer = accent
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .stageGround(field)
    ) {
        Crossfade(targetState = showQueue, label = "EditorialQueueTransition") { queueVisible ->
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
                    field = field,
                    accent = accent
                )
            } else {
                EditorialNowPlayingView(
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    playWhenReady = playWhenReady,
                    progress = progress,
                    duration = duration,
                    shuffleModeEnabled = shuffleModeEnabled,
                    repeatMode = repeatMode,
                    isFavorite = isFavorite,
                    showLyrics = showLyrics,
                    lyricsResult = lyricsResult,
                    onToggleLyrics = { showLyrics = !showLyrics },
                    onPlayPause = {
                        playerHaptics.playPause(!viewModel.isPlaying.value)
                        viewModel.togglePlayPause()
                    },
                    onPrevious = { playerHaptics.skip(); viewModel.skipToPrevious() },
                    onNext = { playerHaptics.skip(); viewModel.skipToNext() },
                    onSeekTo = { viewModel.seekTo(it) },
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onToggleRepeat = { viewModel.toggleRepeat() },
                    onFavoriteToggle = { viewModel.toggleCurrentSongLike() },
                    onDownloadToggle = { currentSong?.let { viewModel.toggleDownload(it) } },
                    isDownloaded = currentSong?.let { viewModel.isDownloaded(it.id) } ?: false,
                    isDownloading = currentSong?.let { viewModel.isDownloading(it.id) } ?: false,
                    isLocalOriginal = currentSong?.let { viewModel.isLocalOriginal(it) } ?: false,
                    onCollapse = onCollapse,
                    onShowQueue = { showQueue = true },
                    onShowOptions = { showOptions = true },
                    onShowSleepTimer = sleepTimer.open,
                    sleepTimerActive = sleepTimer.active,
                    onArtistClick = onArtistClick,
                    field = field,
                    accent = accent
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorialNowPlayingView(
    currentSong: Song?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    playWhenReady: Boolean,
    progress: Long,
    duration: Long,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    isFavorite: Boolean,
    showLyrics: Boolean,
    lyricsResult: LyricsResult,
    onToggleLyrics: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onFavoriteToggle: (Boolean) -> Unit,
    onDownloadToggle: () -> Unit,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isLocalOriginal: Boolean,
    onCollapse: () -> Unit,
    onShowQueue: () -> Unit,
    onShowOptions: () -> Unit,
    onShowSleepTimer: () -> Unit,
    sleepTimerActive: Boolean,
    onArtistClick: (String) -> Unit,
    field: Color,
    accent: Color
) {
    val onStage = LocalStageBleed.current > 0.dp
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
                accent = accent,
                field = field,
                size = 44.dp,
                modifier = Modifier.captureAs("editorial.collapse", 20) { editorialButton(LayoutAction.COLLAPSE, ButtonLook.FILLED) }
            ) {
                Icon(Icons.Default.KeyboardArrowDown, "Collapse", modifier = Modifier.size(26.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Inverted while a timer runs - in a two-tone player, swapping
                // the fill is the only emphasis there is.
                EditorialCircleButton(
                    onClick = onShowSleepTimer,
                    accent = if (sleepTimerActive) accent else field,
                    field = if (sleepTimerActive) field else accent,
                    size = 44.dp,
                    modifier = Modifier.captureAs("editorial.sleep", 21) { editorialButton(LayoutAction.SLEEP_TIMER, ButtonLook.TONAL) }
                ) {
                    Icon(Icons.Rounded.Bedtime, "Sleep timer", modifier = Modifier.size(22.dp))
                }
                // On a stage the queue and the lyrics are already beside this.
                if (!onStage) {
                    EditorialCircleButton(
                        onClick = onShowQueue,
                        accent = accent,
                        field = field,
                        size = 44.dp,
                        modifier = Modifier.captureAs("editorial.queue", 22) { editorialButton(LayoutAction.QUEUE, ButtonLook.FILLED) }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, "Queue", modifier = Modifier.size(22.dp))
                    }
                }
                EditorialCircleButton(
                    onClick = onShowOptions,
                    accent = accent,
                    field = field,
                    size = 44.dp,
                    modifier = Modifier.captureAs("editorial.options", 23) { editorialButton(LayoutAction.OPTIONS, ButtonLook.FILLED) }
                ) {
                    Icon(Icons.Rounded.MoreVert, "More options", modifier = Modifier.size(22.dp))
                }
            }
        }

        // ========== DIE-CUT ART / LYRICS ==========
        // Swipe-to-skip: the die-cut art follows the finger and springs
        // back if the drag is abandoned; past the threshold it commits a
        // previous/next skip. Inactive while lyrics are shown. The headline
        // below shares this state, so both read as one gesture.
        val swipeToSkip = rememberSwipeToSkip(onNext = onNext, onPrevious = onPrevious)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .captureAs("editorial.art", 0) {
                    captureBlock(LayoutBlockKind.COVER, LayoutSkin.EDITORIAL) {
                        copy(action = LayoutAction.PLAY_PAUSE, shape = BlockShape.SQUARE)
                    }
                }
                .swipeToSkip(swipeToSkip, enabled = !showLyrics),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(targetState = showLyrics, label = "EditorialArtLyrics") { lyricsVisible ->
                if (lyricsVisible) {
                    SyncedLyricsView(
                        lyricsResult = lyricsResult,
                        currentPositionMs = progress,
                        isPlaying = isPlaying,
                        onSeekTo = onSeekTo,
                        primaryColor = accent,
                        onSurfaceColor = accent,
                        onSurfaceVariantColor = accent.copy(alpha = 0.6f),
                        backgroundColor = field
                    )
                } else {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            translationX = swipeToSkip.offset * SwipeToSkipDefaults.ArtFollow
                            rotationZ = swipeToSkip.offset / 80f
                        }
                    ) {
                        EditorialDieCutArt(
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            onTap = onPlayPause,
                            accent = accent,
                            field = field
                        )
                    }
                }
            }
        }

        // ========== HEADLINE ==========
        // Wrapped so the song information is one swipe target the full width
        // of the player, not two text-shaped ones.
        EditorialHeadline(
            song = currentSong,
            accent = accent,
            onArtistClick = onArtistClick,
            modifier = Modifier
                .fillMaxWidth()
                .captureAs("editorial.title", 10) {
                    captureBlock(LayoutBlockKind.TITLE, LayoutSkin.EDITORIAL)
                }
                .swipeToSkip(swipeToSkip)
                .swipeToSkipFollow(swipeToSkip)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ========== CONTROL CLUSTER (asymmetric bento) ==========
        val oneRowContext = LocalContext.current
        val oneRowSetting by remember(oneRowContext) {
            com.ivor.ivormusic.data.ThemePreferences(oneRowContext)
        }.editorialOneRow.collectAsState()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            // Two layouts. The original puts the word pill and Next on the top row
            // and Previous beside the progress line - the asymmetry is the design.
            // Some people read that as a button that wrapped (#380), so a setting
            // puts all three on one row; it is also the layout wherever the
            // cluster is wide enough for three buttons not to squeeze the pill (a
            // small display size, a large phone held upright), where the lone
            // Previous would otherwise float far from the rest.
            val oneRow = oneRowSetting || maxWidth >= EDITORIAL_ONE_ROW_MIN_WIDTH
            val previousButton: @Composable () -> Unit = {
                EditorialCircleButton(
                    onClick = onPrevious,
                    accent = accent,
                    field = field,
                    size = 80.dp,
                    modifier = Modifier.captureAs("editorial.previous", 42) {
                        editorialButton(LayoutAction.PREVIOUS, ButtonLook.FILLED)
                    }
                ) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        stringResource(R.string.widget_action_previous),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                // Row 1: the word pill and Next, with Previous ahead of them in
                // the one-row layout.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (oneRow) previousButton()
                    // The word IS the icon.
                    EditorialWordPill(
                        isPlaying = isPlaying,
                        buffering = isBuffering && playWhenReady && !isPlaying,
                        onClick = onPlayPause,
                        accent = accent,
                        field = field,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .captureAs("editorial.play", 40) {
                                editorialButton(LayoutAction.PLAY_PAUSE, ButtonLook.FILLED)
                            }
                    )
                    EditorialCircleButton(
                        onClick = onNext,
                        accent = accent,
                        field = field,
                        size = 80.dp,
                        modifier = Modifier.captureAs("editorial.next", 41) {
                            editorialButton(LayoutAction.NEXT, ButtonLook.FILLED)
                        }
                    ) {
                        Icon(
                            Icons.Default.SkipNext,
                            stringResource(R.string.widget_action_next),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Row 2: the progress line with its times - beside Previous in the
                // original layout, the full width in the one-row layout.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!oneRow) previousButton()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .captureAs("editorial.scrubber", 30) {
                                captureBlock(LayoutBlockKind.SCRUBBER, LayoutSkin.EDITORIAL) {
                                    copy(motion = true, showDetail = true)
                                }
                            }
                    ) {
                        // Scrub locally, seek once on release (streamed tracks
                        // rebuffer if seeked per drag frame).
                        var scrubPosition by remember { mutableStateOf<Float?>(null) }
                        val displayedProgress = scrubPosition?.toLong() ?: progress
                        val scrubReturnPoint = LocalScrubReturnPoint.current
                        // Advanced from the clock each frame rather than sprung
                        // toward a once-a-second sample - see rememberSmoothProgress.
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
                            // Wavy played portion, flat remainder - the wave
                            // settles flat when paused.
                            ExpressiveScrubber(
                                progress = { smoothProgress.value },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(scrubberTrackHeight(14.dp)),
                                color = accent,
                                trackColor = accent.copy(alpha = 0.35f),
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatEditorialTime(displayedProgress),
                                style = MaterialTheme.typography.labelMedium,
                                color = accent.copy(alpha = 0.8f)
                            )
                            Text(
                                text = formatEditorialTime(duration),
                                style = MaterialTheme.typography.labelMedium,
                                color = accent.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                PlayerVisualizerSlot(
                    modifier = Modifier
                        .fillMaxWidth()
                        .captureAs("editorial.visualizer", 31) {
                            captureBlock(LayoutBlockKind.VISUALIZER, LayoutSkin.KODA)
                        }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // ========== CHIPS ROW ==========
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    EditorialChip(
                        checked = isFavorite,
                        onClick = { onFavoriteToggle(!isFavorite) },
                        accent = accent,
                        field = field,
                        modifier = Modifier
                            .size(48.dp)
                            .captureAs("editorial.like", 50) { editorialButton(LayoutAction.LIKE, ButtonLook.OUTLINED) }
                    ) {
                        LikeBurstIcon(isFavorite = isFavorite, iconSize = 20.dp)
                    }
                    EditorialChip(
                        checked = isDownloaded || isDownloading,
                        onClick = { if (!isDownloading && !isLocalOriginal) onDownloadToggle() },
                        accent = accent,
                        field = field,
                        modifier = Modifier
                            .size(48.dp)
                            .captureAs("editorial.download", 51) { editorialButton(LayoutAction.DOWNLOAD, ButtonLook.OUTLINED) }
                    ) {
                        when {
                            isLocalOriginal -> Icon(
                                Icons.Rounded.Smartphone, "Local File",
                                modifier = Modifier.size(20.dp)
                            )
                            isDownloading -> CircularWavyProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = field
                            )
                            else -> Icon(
                                if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                if (isDownloaded) "Downloaded" else "Download",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    EditorialChip(
                        checked = shuffleModeEnabled,
                        onClick = onToggleShuffle,
                        accent = accent,
                        field = field,
                        modifier = Modifier
                            .size(48.dp)
                            .captureAs("editorial.shuffle", 52) { editorialButton(LayoutAction.SHUFFLE, ButtonLook.OUTLINED) }
                    ) {
                        Icon(Icons.Default.Shuffle, "Shuffle", modifier = Modifier.size(20.dp))
                    }
                    EditorialChip(
                        checked = repeatMode != Player.REPEAT_MODE_OFF,
                        onClick = onToggleRepeat,
                        accent = accent,
                        field = field,
                        modifier = Modifier
                            .size(48.dp)
                            .captureAs("editorial.repeat", 53) { editorialButton(LayoutAction.REPEAT, ButtonLook.OUTLINED) }
                    ) {
                        Icon(
                            if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne
                            else Icons.Default.Repeat,
                            "Repeat",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (!onStage) {
                        EditorialChip(
                            checked = showLyrics,
                            onClick = onToggleLyrics,
                            accent = accent,
                            field = field,
                            modifier = Modifier
                                .size(48.dp)
                                .captureAs("editorial.lyrics", 54) { editorialButton(LayoutAction.LYRICS, ButtonLook.OUTLINED) }
                        ) {
                            Icon(Icons.Rounded.Lyrics, "Lyrics", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        Spacer(
            modifier = Modifier
                .navigationBarsPadding()
                .height(8.dp)
        )
    }
}

/**
 * At this width the control cluster has room for Previous, the word pill and
 * Next on one row without squeezing the pill: about a 440dp-wide window, which
 * a normal phone at its default display size is not.
 */
private val EDITORIAL_ONE_ROW_MIN_WIDTH = 400.dp

/**
 * The die-cut artwork: album art clipped by a per-track MaterialShapes
 * polygon. On track change the clip morphs from the previous cut to the new
 * one; the art settles slightly smaller while paused.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditorialDieCutArt(
    currentSong: Song?,
    isPlaying: Boolean,
    onTap: () -> Unit,
    accent: Color,
    field: Color
) {
    val styleWheel = LocalPlayerStyleWheelController.current
    val dieCuts = remember {
        listOf(
            MaterialShapes.Flower,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Puffy,
            MaterialShapes.Cookie12Sided,
            MaterialShapes.SoftBurst
        )
    }
    val targetPolygon = remember(currentSong?.id) {
        dieCuts[abs(currentSong?.id?.hashCode() ?: 0) % dieCuts.size]
    }

    var morphFrom by remember { mutableStateOf(targetPolygon) }
    var morphTo by remember { mutableStateOf(targetPolygon) }
    val morphProgress = remember { Animatable(1f) }
    LaunchedEffect(targetPolygon) {
        if (targetPolygon !== morphTo) {
            morphFrom = morphTo
            morphTo = targetPolygon
            morphProgress.snapTo(0f)
            morphProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
    }
    val morph = remember(morphFrom, morphTo) { Morph(morphFrom, morphTo) }
    val dieCutShape = remember(morph, morphProgress.value) {
        EditorialMorphShape(morph, morphProgress.value)
    }

    // Paused art settles slightly smaller; playing art sits at full size.
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.94f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "EditorialArtScale"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (maxWidth < 50.dp || maxHeight < 50.dp) return@BoxWithConstraints
        val artSize = minOf(maxWidth, maxHeight) * 0.95f

        Box(
            modifier = Modifier
                .size(artSize)
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
                .clip(dieCutShape)
                .background(accent)
                .coverTaps(LocalCoverSeek.current) { onTap() }
                .styleWheelHold(styleWheel),
            contentAlignment = Alignment.Center
        ) {
            val artSong = currentSong?.takeIf { it.thumbnailUrl != null || it.albumArtUri != null }
            if (artSong != null) {
                PlayerArtwork(
                    song = artSong,
                    contentDescription = "Album Art",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = field,
                    modifier = Modifier.size(artSize * 0.3f)
                )
            }
        }
    }
}

/** Flat accent circle button with field-colored content. */
@Composable
internal fun EditorialCircleButton(
    onClick: () -> Unit,
    accent: Color,
    field: Color,
    size: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = accent,
            contentColor = field,
            // A disabled button in the layout editor is a picture of the real
            // one, so it keeps its colours.
            disabledContainerColor = accent,
            disabledContentColor = field
        ),
        modifier = modifier.then(if (size != androidx.compose.ui.unit.Dp.Unspecified) Modifier.size(size) else Modifier)
    ) {
        content()
    }
}

/**
 * Two-tone toggle chip: checked = accent fill with field glyph, unchecked =
 * bare accent glyph on the field. No third color, no outline.
 */
@Composable
internal fun EditorialChip(
    checked: Boolean,
    onClick: () -> Unit,
    accent: Color,
    field: Color,
    modifier: Modifier = Modifier.size(48.dp),
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (checked) accent else Color.Transparent,
        contentColor = if (checked) field else accent,
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Editorial queue: the same two-tone spread. The current track is the only
 * inverted row (accent fill, field text) - print-style emphasis. Shared with
 * the Poster style, which passes its own field/accent pair.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditorialQueueView(
    queue: List<MusicQueueItem>,
    currentQueueItemId: String?,
    onQueueItemClick: (MusicQueueItem) -> Unit,
    onRemoveItem: (MusicQueueItem) -> Unit,
    onLoadMore: () -> Unit,
    isLoadingMore: Boolean,
    onCollapse: () -> Unit,
    onBackToPlayer: () -> Unit,
    field: Color,
    accent: Color,
    onSaveQueue: (name: String, description: String?, onSaved: (String, Int) -> Unit) -> Unit,
    onMoveSong: (from: Int, to: Int) -> Unit = { _, _ -> },
    onUndoRemove: () -> Unit = {}
) {
    val currentQueueIndex = remember(queue, currentQueueItemId) {
        queue.indexOfFirst { it.id == currentQueueItemId }
    }
    val listState = rememberFocusedQueueListState(currentQueueIndex)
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

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(field)
    ) {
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
                accent = accent,
                field = field,
                size = 44.dp
            ) {
                Icon(Icons.Default.KeyboardArrowDown, "Collapse", modifier = Modifier.size(26.dp))
            }
            Text(
                text = stringResource(R.string.ps_up_next),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorialCircleButton(
                    onClick = { showSaveDialog = true },
                    accent = accent,
                    field = field,
                    size = 44.dp,
                    enabled = queue.isNotEmpty()
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        stringResource(R.string.queue_save_as_playlist),
                        modifier = Modifier.size(22.dp)
                    )
                }
                EditorialCircleButton(
                    onClick = onBackToPlayer,
                    accent = accent,
                    field = field,
                    size = 44.dp
                ) {
                    Icon(Icons.Rounded.MusicNote, "Now Playing", modifier = Modifier.size(22.dp))
                }
            }
        }

        if (queue.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Queue is empty",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent.copy(alpha = 0.7f)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(
                    queue,
                    key = { index, _ -> rowKeys.getOrElse(index) { "editorial_queue_$index" } }
                ) { index, queueItem ->
                    val song = queueItem.song
                    val isCurrent = queueItem.id == currentQueueItemId
                    val key = rowKeys.getOrElse(index) { "editorial_queue_$index" }
                    val isDragging = reorder.draggingKey == key

                    QueueRowContainer(
                        isDragging = isDragging,
                        dragOffset = reorder.offsetFor(key),
                        removeEnabled = queue.size > 1,
                        onRemove = {
                            onRemoveItem(queueItem)
                            removal.onRemoved(song.title)
                        },
                        // animateItem sits on the container rather than the row,
                        // so the slide-out-of-the-way applies to the whole
                        // swipeable cell. It is disabled for the row under the
                        // finger, which is positioned by the drag instead.
                        modifier = if (isDragging) Modifier else Modifier.animateItem()
                    ) {
                        Surface(
                            onClick = { onQueueItemClick(queueItem) },
                            shape = RoundedCornerShape(24.dp),
                            color = if (isCurrent) accent else field,
                            contentColor = if (isCurrent) field else accent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .queueDragLongPress(reorder, key)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // The cover rather than the row's number: in a
                                // long queue a number says nothing about what is
                                // coming (#373). The thumbnail only, asked for at
                                // the size drawn - a queue can hold thousands.
                                val coverPx = with(LocalDensity.current) { 44.dp.roundToPx() }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    coil3.compose.AsyncImage(
                                        model = com.ivor.ivormusic.data.googleImageAtSize(song.thumbnailUrl, coverPx)
                                            ?: song.albumArtUri,
                                        contentDescription = null,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    if (isCurrent) {
                                        // A scrim in the row's own colour keeps the
                                        // bars legible over any cover.
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .background(accent.copy(alpha = 0.55f))
                                        )
                                        com.ivor.ivormusic.ui.components.NowPlayingInlineBars(
                                            Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val titleResting = LocalContentColor.current
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) {
                                            titleResting
                                        } else {
                                            com.ivor.ivormusic.ui.components.nowPlayingTitleColor(song.id, titleResting)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.graphicsLayer { alpha = 0.75f }
                                    )
                                }
                                QueueDragHandle(
                                    state = reorder,
                                    rowKey = key,
                                    tint = LocalContentColor.current.copy(alpha = 0.7f)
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
                                        Icons.Filled.Close, "Remove from queue",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "editorial_load_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp)
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            onClick = onLoadMore,
                            enabled = !isLoadingMore,
                            shape = RoundedCornerShape(50),
                            color = accent,
                            contentColor = field
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 32.dp, vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingMore) {
                                    LoadingIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = field,
                                        polygons = listOf(
                                            MaterialShapes.Cookie9Sided,
                                            MaterialShapes.Pill,
                                            MaterialShapes.Sunny
                                        )
                                    )
                                } else {
                                    Text(
                                        text = "MORE",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            letterSpacing = 3.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                }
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

/**
 * Shape backed by a graphics-shapes Morph at a given progress, scaled to
 * fill the composable bounds (same idiom as OnboardingScreen's MorphShape).
 */
internal class EditorialMorphShape(
    private val morph: Morph,
    private val progress: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = morph.toPath(progress).asComposePath()
        val matrix = Matrix()
        val bounds = morph.calculateBounds()
        val boundsWidth = bounds[2] - bounds[0]
        val boundsHeight = bounds[3] - bounds[1]

        matrix.scale(size.width / boundsWidth, size.height / boundsHeight)
        matrix.translate(-bounds[0], -bounds[1])
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/**
 * Shape backed by a single RoundedPolygon scaled to fill the composable
 * bounds. Static sibling of EditorialMorphShape.
 */
internal class EditorialPolygonShape(
    private val polygon: RoundedPolygon
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = polygon.toPath().asComposePath()
        val matrix = Matrix()
        val bounds = polygon.calculateBounds()
        val boundsWidth = bounds[2] - bounds[0]
        val boundsHeight = bounds[3] - bounds[1]

        matrix.scale(size.width / boundsWidth, size.height / boundsHeight)
        matrix.translate(-bounds[0], -bounds[1])
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

internal fun formatEditorialTime(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}


private fun editorialButton(action: LayoutAction, look: ButtonLook) =
    captureBlock(LayoutBlockKind.BUTTON, LayoutSkin.EDITORIAL) { copy(action = action, look = look) }

/**
 * The largest size, from [largest] down to half of it, at which no line ends
 * inside a word. A long word at display size does not fit a phone's width and
 * would otherwise be cut in two ("Manch / ild").
 */
private data class WholeWords(private val largest: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var scale = 1f
        while (scale > 0.5f) {
            val layout = performLayout(constraints, text, largest * scale)
            val cut = (0 until layout.lineCount - 1).any { line ->
                val end = layout.getLineEnd(line)
                end in 1 until text.length && isInsideWord(text[end - 1], text[end])
            }
            if (!cut) break
            scale -= 0.05f
        }
        return largest * scale
    }

    private fun isInsideWord(before: Char, after: Char) =
        before.isLetterOrDigit() && after.isLetterOrDigit() &&
            !breaksAnywhere(before) && !breaksAnywhere(after)

    /** Scripts written without spaces, where a line may end after any character. */
    private fun breaksAnywhere(char: Char) = when (Character.UnicodeScript.of(char.code)) {
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL, Character.UnicodeScript.THAI, Character.UnicodeScript.LAO,
        Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR -> true
        else -> false
    }
}

/** The display serif italic headline, re-typeset per track, over the artist in spaced capitals. */
@Composable
internal fun EditorialHeadline(
    song: Song?,
    accent: Color,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    artistEnabled: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
) {
    // Wrapped so the song information is one swipe target the full width
    // of the player, not two text-shaped ones.
    val title = song?.title?.takeIf { !isUnknownTitle(it) } ?: "Untitled"
    val headlineBase = when {
        title.length <= 12 -> MaterialTheme.typography.displayLarge
        title.length <= 24 -> MaterialTheme.typography.displayMedium
        else -> MaterialTheme.typography.displaySmall
    }
    Column(modifier = modifier, verticalArrangement = verticalArrangement) {
        Text(
            text = title,
            style = headlineBase.copy(
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold
            ),
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            autoSize = WholeWords(headlineBase.fontSize),
            modifier = Modifier
                .fillMaxWidth()
                .songTitleHold()
                .padding(horizontal = 24.dp)
        )

        val artistName = song?.artist?.takeIf { !isUnknownArtist(it) } ?: "Unknown Artist"
        Text(
            text = artistName.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
            color = accent.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = artistEnabled && artistName != "Unknown Artist") { onArtistClick(artistName) }
                .padding(horizontal = 4.dp, vertical = 4.dp)
        )
        PlayerAudioQualityBadge(modifier = Modifier.padding(start = 24.dp, top = 4.dp))
    }
}

/** PLAY / PAUSE as a word in a pill: the label is the icon. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditorialWordPill(
    isPlaying: Boolean,
    buffering: Boolean,
    onClick: () -> Unit,
    accent: Color,
    field: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent,
        contentColor = field
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (buffering) {
                LoadingIndicator(
                    modifier = Modifier.size(36.dp),
                    color = field,
                    polygons = listOf(
                        MaterialShapes.SoftBurst,
                        MaterialShapes.Cookie9Sided,
                        MaterialShapes.Pill,
                        MaterialShapes.Sunny
                    )
                )
            } else {
                AnimatedContent(
                    targetState = isPlaying,
                    label = "EditorialPlayWord"
                ) { playing ->
                    // The pill can be narrow on a small screen, a large display
                    // size, in the one-row layout or with a long translation, so
                    // the word shrinks to fit rather than wrapping.
                    val wordStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 3.sp
                    )
                    Text(
                        text = stringResource(
                            if (playing) R.string.cd_pause else R.string.cd_play
                        ).uppercase(),
                        style = wordStyle,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 12.sp,
                            maxFontSize = wordStyle.fontSize,
                            stepSize = 1.sp
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Editorial's skin for custom layouts                                 */
/* ------------------------------------------------------------------ */

/**
 * A block drawn by Editorial's own pieces, in its two tones. Filled is the
 * accent circle (the word pill for play), tonal the circle that inverts while
 * on (the sleep timer), outlined and plain the bare chip that fills when on.
 */
@Composable
internal fun EditorialSkinBlock(
    block: LayoutBlock,
    host: LayoutHost,
    motionArtwork: Boolean,
    fallback: @Composable (LayoutInk) -> Unit,
) {
    val field = MaterialTheme.colorScheme.primaryContainer
    val accent = MaterialTheme.colorScheme.onPrimaryContainer
    val song by host.viewModel.currentSong.collectAsState()
    when (block.kind) {
        LayoutBlockKind.COVER -> {
            val isPlaying by host.viewModel.isPlaying.collectAsState()
            val swipe = host.swipeToSkip
            // Editorial shows the lyrics where the die-cut was.
            val showLyrics = host.lyricsOpen && motionArtwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (host.interactive && block.swipeToSkip && swipe != null && !showLyrics) {
                            Modifier.swipeToSkip(swipe)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(targetState = showLyrics, label = "EditorialSkinArtLyrics") { lyrics ->
                    if (lyrics) {
                        CoverLyrics(
                            host = host,
                            primary = accent,
                            ink = accent,
                            inkVariant = accent.copy(alpha = 0.6f),
                            background = field
                        )
                    } else {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                val dx = swipe?.offset ?: 0f
                                translationX = dx * SwipeToSkipDefaults.ArtFollow
                                rotationZ = dx / 80f
                            }
                        ) {
                            EditorialDieCutArt(
                                currentSong = song,
                                isPlaying = isPlaying,
                                onTap = rememberBlockAction(block, host),
                                accent = accent,
                                field = field
                            )
                        }
                    }
                }
            }
        }
        LayoutBlockKind.TITLE -> SkinTitleFrame(block, host) { frame ->
            EditorialHeadline(
                song = song,
                accent = accent,
                onArtistClick = host.onArtistClick,
                artistEnabled = host.interactive,
                modifier = frame
            )
        }
        LayoutBlockKind.SCRUBBER -> LayoutScrubber(
            host = host,
            color = accent,
            trackColor = accent.copy(alpha = 0.35f),
            timeColor = accent.copy(alpha = 0.8f),
            showTimes = block.showDetail,
            flat = !block.motion,
        )
        LayoutBlockKind.BUTTON -> EditorialSkinButton(block, host, accent, field)
        else -> fallback(LayoutInk(field, accent))
    }
}

@Composable
private fun EditorialSkinButton(block: LayoutBlock, host: LayoutHost, accent: Color, field: Color) {
    val action = block.action
    val state = rememberLayoutActionState(action, host)
    val onClick = rememberBlockAction(block, host)
    val label = action.label()
    when {
        block.look == ButtonLook.FILLED && action == LayoutAction.PLAY_PAUSE -> EditorialWordPill(
            isPlaying = state.isPlaying,
            buffering = state.buffering,
            onClick = onClick,
            accent = accent,
            field = field,
            enabled = host.interactive,
            modifier = Modifier.fillMaxSize()
        )
        block.look == ButtonLook.FILLED || block.look == ButtonLook.TONAL -> {
            // Tonal inverts while on, as the sleep timer does.
            val lit = block.look == ButtonLook.FILLED || state.checked == true
            EditorialCircleButton(
                onClick = onClick,
                accent = if (lit) accent else field,
                field = if (lit) field else accent,
                enabled = host.interactive,
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(contentAlignment = Alignment.Center) {
                    val big = minOf(maxWidth, maxHeight) >= 64.dp
                    LayoutActionIcon(
                        action, state, label,
                        Modifier.layoutIcon(
                            when {
                                big -> 34.dp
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
            accent = accent,
            field = field,
            enabled = host.interactive,
            modifier = Modifier.fillMaxSize()
        ) {
            LayoutActionIcon(action, state, label, Modifier.layoutIcon(20.dp), ActionGlyphs.FILLED)
        }
    }
}
