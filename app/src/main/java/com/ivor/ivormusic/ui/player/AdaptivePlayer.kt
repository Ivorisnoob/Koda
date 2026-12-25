package com.ivor.ivormusic.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.LyricsResult
import com.ivor.ivormusic.data.MusicQueueItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.data.queuePlaylistDateText
import com.ivor.ivormusic.ui.components.DismissibleSnackbarHost
import com.ivor.ivormusic.ui.components.LikeBurstIcon
import com.ivor.ivormusic.ui.components.QueueDragHandle
import com.ivor.ivormusic.ui.components.QueueRowContainer
import com.ivor.ivormusic.ui.components.SongArtwork
import com.ivor.ivormusic.ui.components.queueDragLongPress
import com.ivor.ivormusic.ui.components.rememberFocusedQueueListState
import com.ivor.ivormusic.ui.components.rememberQueueRemoval
import com.ivor.ivormusic.ui.components.rememberQueueReorderState
import com.ivor.ivormusic.ui.theme.WindowLayout

/*
 * The expanded player beyond a phone held upright.
 *
 * Nine player styles are each a composition for a tall, narrow window, and
 * [playerFrameFor] decides what happens when the window is not one:
 *
 * - FULL: the style fills the window, as it always has. Phones upright, and
 *   tablets upright, where a style's weighted artwork box absorbs the extra
 *   width.
 * - STAGE: the style keeps a phone-shaped column at the start and a companion
 *   panel (Up next, Lyrics) takes the rest. A tablet sideways or an unfolded
 *   foldable. The style is untouched; the space it cannot use becomes the two
 *   things people otherwise open a second screen for.
 * - LANDSCAPE: a window too short for any portrait composition, which is a
 *   phone on its side or a split-screen half. No style survives 360dp of
 *   height, so one shared layout takes over: artwork beside controls, with
 *   the artwork square turning into lyrics or the queue on demand, and the
 *   controls always in reach.
 *
 * [judgement] The alternative for LANDSCAPE was a landscape variant of each of
 * the nine styles. Most of what makes a style itself (Editorial's display
 * headline, Canvas's full-bleed cover, Dial's dial) is the vertical stack, and
 * nine half-versions would be worse than one layout made for the shape.
 */

internal enum class PlayerFrameKind { FULL, STAGE, LANDSCAPE }

@Immutable
internal data class PlayerFrame(
    val kind: PlayerFrameKind,
    /** The style column's width in [PlayerFrameKind.STAGE]; unspecified otherwise. */
    val stageWidth: Dp = Dp.Unspecified,
)

/** The narrowest companion panel worth drawing: a queue row with art, title and a handle. */
internal val COMPANION_MIN_WIDTH = 320.dp

/**
 * Pure so the JVM suite can hold the breakpoints (`PlayerFrameTest`).
 *
 * The stage is sized from the height, not the width: a style is designed for a
 * phone's proportions, so the column is as wide as a phone would be at this
 * height (0.56, roughly 9:16), clamped to what a style has ever been drawn at.
 * The width is an accessibility decision of the owner's, keeping the controls
 * within reach of one hand; do not widen it toward half the window.
 */
internal fun playerFrameFor(layout: WindowLayout): PlayerFrame {
    if (layout.isShort && layout.isLandscape) return PlayerFrame(PlayerFrameKind.LANDSCAPE)
    if (layout.width >= WindowLayout.MEDIUM_WIDTH) {
        val stage = (layout.height * 0.56f).coerceIn(360.dp, 600.dp)
        if (layout.width - stage >= COMPANION_MIN_WIDTH) {
            return PlayerFrame(PlayerFrameKind.STAGE, stage)
        }
    }
    return PlayerFrame(PlayerFrameKind.FULL)
}

/* ------------------------------------------------------------------ */
/* Companion panel                                                     */
/* ------------------------------------------------------------------ */

internal enum class CompanionPane { UP_NEXT, LYRICS }

/**
 * Up next and Lyrics, side by side with the player rather than instead of it.
 *
 * It draws no ground and no card: it sits on the style's own ground, which
 * runs under it (PlayerStage.kt), in the colours that ground is written in
 * ([ink]). Standby's button is here so every style has it on a large screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayerCompanionPanel(
    viewModel: PlayerViewModel,
    onLoadMore: () -> Unit,
    pane: androidx.compose.runtime.MutableState<CompanionPane>,
    ink: StageInk,
    modifier: Modifier = Modifier,
    /** Insets the panel must keep clear of; the full safe area by default. */
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    val lyricsResult by viewModel.lyricsResult.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.onStage(ink)) {
        val scheme = MaterialTheme.colorScheme
        androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            BoxWithConstraints(modifier = modifier.windowInsetsPadding(insets)) {
                val roomy = maxWidth >= 440.dp
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 20.dp, top = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                            val entries = CompanionPane.entries
                            entries.forEachIndexed { index, entry ->
                                val selected = entry == pane.value
                                ToggleButton(
                                    checked = selected,
                                    onCheckedChange = {
                                        if (!selected) {
                                            haptics.subtle()
                                            pane.value = entry
                                        }
                                    },
                                    shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    },
                                    colors = ToggleButtonDefaults.colors(
                                        containerColor = scheme.onSurface.copy(alpha = 0.1f),
                                        checkedContainerColor = scheme.primary,
                                        contentColor = scheme.onSurface,
                                        checkedContentColor = scheme.onPrimary
                                    ),
                                    contentPadding = PaddingValues(horizontal = if (roomy) 22.dp else 14.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = when (entry) {
                                            CompanionPane.UP_NEXT -> Icons.AutoMirrored.Filled.QueueMusic
                                            CompanionPane.LYRICS -> Icons.Rounded.Lyrics
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(
                                            when (entry) {
                                                CompanionPane.UP_NEXT -> R.string.ps_up_next
                                                CompanionPane.LYRICS -> R.string.ps_lyrics
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        StandbyButton(
                            labelled = roomy,
                            container = scheme.onSurface.copy(alpha = 0.1f),
                            content = scheme.onSurface
                        ) {
                            haptics.confirm()
                            viewModel.openStandby()
                        }
                    }

                    // Read here: motionScheme is composable and transitionSpec is not.
                    val paneFade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    val paneScale = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
                    AnimatedContent(
                        targetState = pane.value,
                        transitionSpec = {
                            (fadeIn(paneFade) + scaleIn(paneScale, initialScale = 0.96f)) togetherWith fadeOut(paneFade)
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp),
                        label = "CompanionPane"
                    ) { shown ->
                        when (shown) {
                            CompanionPane.UP_NEXT -> PlayerQueuePane(
                                viewModel = viewModel,
                                onLoadMore = onLoadMore,
                                sideInset = 0.dp,
                                modifier = Modifier.fillMaxSize().fadeEdges(12.dp)
                            )
                            CompanionPane.LYRICS -> SyncedLyricsView(
                                lyricsResult = lyricsResult,
                                currentPositionMs = progress,
                                isPlaying = isPlaying,
                                onSeekTo = { viewModel.seekTo(it) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The queue as a pane inside a larger player, rather than a screen of its own:
 * no collapse or back-to-player buttons, since the player is right there.
 *
 * It is the fourth drawing of a queue and shares all of the behaviour with the
 * other three (`QueueReorder.kt`, `QueueRowContainer.kt`): occurrence keys,
 * the drag handle first and long press as the accelerator, swipe to remove
 * with undo, focus on the current row once. Only the rows are its own, with
 * artwork, because a panel on a large screen has the room a phone queue did not.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayerQueuePane(
    viewModel: PlayerViewModel,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Room beside the rows: none where the pane has no card around it. */
    sideInset: Dp = 8.dp,
) {
    val queue by viewModel.currentQueue.collectAsState()
    val currentQueueItemId by viewModel.currentQueueItemId.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val currentIndex = remember(queue, currentQueueItemId) {
        queue.indexOfFirst { it.id == currentQueueItemId }
    }
    // One leading item: the header row.
    val listState = rememberFocusedQueueListState(currentIndex, leadingItemCount = 1)
    val rowKeys = remember(queue) { queue.map { it.id } }
    val reorder = rememberQueueReorderState(
        listState = listState,
        keys = rowKeys,
        onMove = { from, to -> viewModel.moveQueueItem(from, to) },
        onSettle = {}
    )
    val removal = rememberQueueRemoval(onUndo = { viewModel.undoQueueRemoval() })
    var showSaveDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Box(modifier = modifier) {
        if (queue.isEmpty()) {
            Text(
                text = stringResource(R.string.ps_queue_empty),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = sideInset, end = sideInset, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                item(key = "queue_pane_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (queue.size - 1 - currentIndex).let { left ->
                                androidx.compose.ui.res.pluralStringResource(R.plurals.ps_queue_left, left, left)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showSaveDialog = true }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = stringResource(R.string.queue_save_as_playlist)
                            )
                        }
                    }
                }
                itemsIndexed(
                    queue,
                    key = { index, _ -> rowKeys.getOrElse(index) { "queue_pane_$index" } }
                ) { index, item ->
                    val key = rowKeys.getOrElse(index) { "queue_pane_$index" }
                    val isDragging = reorder.draggingKey == key
                    QueueRowContainer(
                        isDragging = isDragging,
                        dragOffset = reorder.offsetFor(key),
                        removeEnabled = queue.size > 1,
                        onRemove = {
                            viewModel.removeQueueItem(item.id)
                            removal.onRemoved(item.song.title)
                        },
                        modifier = if (isDragging) Modifier else Modifier.animateItem()
                    ) {
                        QueuePaneRow(
                            item = item,
                            isCurrent = item.id == currentQueueItemId,
                            played = index < currentIndex,
                            first = index == 0,
                            last = index == queue.lastIndex,
                            removeEnabled = queue.size > 1,
                            onClick = { viewModel.skipToQueueItem(item.id) },
                            onRemove = {
                                viewModel.removeQueueItem(item.id)
                                removal.onRemoved(item.song.title)
                            },
                            dragHandle = {
                                QueueDragHandle(
                                    state = reorder,
                                    rowKey = key,
                                    tint = LocalContentColor.current.copy(alpha = 0.7f)
                                )
                            },
                            modifier = Modifier.queueDragLongPress(reorder, key)
                        )
                    }
                }
                item(key = "queue_pane_more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        FilledTonalButton(onClick = onLoadMore, enabled = !isLoadingMore) {
                            if (isLoadingMore) {
                                LoadingIndicator(modifier = Modifier.size(20.dp))
                            } else {
                                Text(stringResource(R.string.player_more_songs))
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
                .padding(12.dp)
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
                    viewModel.saveQueueAsPlaylist(name, description) { savedName, trackCount ->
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
 * One row of a segmented list: small corners between neighbours, large ones at
 * the ends. The playing song breaks out of the run as a filled pill with a
 * bigger, scalloped cover, and what has played steps back.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QueuePaneRow(
    item: MusicQueueItem,
    isCurrent: Boolean,
    played: Boolean,
    first: Boolean,
    last: Boolean,
    removeEnabled: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    dragHandle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = item.song
    val scheme = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val top by animateDpAsState(if (isCurrent) 32.dp else if (first) 24.dp else 8.dp, spec, label = "rowTop")
    val bottom by animateDpAsState(if (isCurrent) 32.dp else if (last) 24.dp else 8.dp, spec, label = "rowBottom")
    val cover by animateDpAsState(if (isCurrent) 64.dp else 48.dp, spec, label = "rowCover")
    val container by androidx.compose.animation.animateColorAsState(
        if (isCurrent) scheme.primaryContainer else scheme.onSurface.copy(alpha = if (played) 0.04f else 0.08f),
        label = "rowContainer"
    )
    val coverShape = if (isCurrent) androidx.compose.material3.MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(14.dp)
    Surface(
        onClick = onClick,
        // The spring overshoots; a corner cannot be negative.
        shape = RoundedCornerShape(
            topStart = top.coerceAtLeast(0.dp), topEnd = top.coerceAtLeast(0.dp),
            bottomStart = bottom.coerceAtLeast(0.dp), bottomEnd = bottom.coerceAtLeast(0.dp)
        ),
        color = container,
        contentColor = if (isCurrent) scheme.onPrimaryContainer else scheme.onSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer { alpha = if (played) 0.62f else 1f }
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                SongArtwork(
                    song = song,
                    contentDescription = null,
                    modifier = Modifier
                        .size(cover)
                        .clip(coverShape)
                )
                com.ivor.ivormusic.ui.components.NowPlayingMark(
                    song.id,
                    Modifier.size(cover).clip(coverShape),
                    currentOccurrence = isCurrent
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = if (isCurrent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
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
            dragHandle()
            IconButton(onClick = onRemove, enabled = removeEnabled, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_remove_from_queue),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Landscape                                                           */
/* ------------------------------------------------------------------ */

private enum class LandscapePane { ART, LYRICS, QUEUE }

/**
 * The expanded player in a window too short for a portrait style.
 *
 * Artwork on the start side, square to the height; everything the hand needs
 * on the other. Lyrics and the queue replace the artwork square rather than
 * the controls, so seeking inside a verse or skipping from the queue never
 * costs a trip back. When the window is also wide enough (a tablet in
 * split screen), the companion panel joins as a third column instead and the
 * square stays artwork.
 *
 * Gestures match the portrait styles: swipe the artwork or the title sideways
 * to skip (the shared `SwipeToSkip` contract), swipe down to collapse and up
 * for the options sheet (both on `ExpandablePlayer`'s container), and the
 * seek bar is the shared `ExpressiveScrubber` with its return point.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LandscapeNowPlaying(
    viewModel: PlayerViewModel,
    ambientBackground: Boolean,
    onCollapse: () -> Unit,
    onLoadMore: () -> Unit,
    onArtistClick: (String) -> Unit,
    onWatchAsVideo: (() -> Unit)?,
    onAlbumClick: (String) -> Unit,
    onOpenAlbum: (com.ivor.ivormusic.data.PlaylistDisplayItem) -> Unit,
) {
    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val duration by viewModel.duration.collectAsState()
    val shuffleModeEnabled by viewModel.shuffleModeEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val isFavorite by viewModel.isCurrentSongLiked.collectAsState()
    val lyricsResult by viewModel.lyricsResult.collectAsState()
    val playerHaptics = rememberPlayerHaptics()
    val sleepTimer = rememberSleepTimerControl(viewModel)
    var showOptions by rememberNowPlayingOptionsOpen()
    var pane by rememberSaveable { mutableStateOf(LandscapePane.ART) }
    val mix by com.ivor.ivormusic.service.liveAutoMix.collectAsState()

    val onPrevious = { playerHaptics.skip(); viewModel.skipToPrevious() }
    val onNext = { playerHaptics.skip(); viewModel.skipToNext() }
    val swipeToSkip = rememberSwipeToSkip(onNext = onNext, onPrevious = onPrevious)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        ChromaticMistBackground(
            albumArtUrl = currentSong?.let { it.thumbnailUrl ?: it.albumArtUri?.toString() },
            enabled = ambientBackground,
            fallbackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
        ) {
            val gap = 20.dp
            val artSize = maxHeight
            // A third column only when the controls keep a comfortable width
            // beside it; a phone on its side never qualifies.
            val withCompanion = maxWidth - artSize - LANDSCAPE_CONTROLS_MIN_WIDTH - gap * 2 >=
                COMPANION_MIN_WIDTH
            // A companion column shows lyrics and the queue itself, so the
            // square goes back to being the cover.
            val shownPane = if (withCompanion) LandscapePane.ART else pane
            val roomy = maxHeight >= 420.dp

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                // ---- Artwork / lyrics / queue square ----
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f, matchHeightConstraintsFirst = true)
                        .graphicsLayer {
                            if (shownPane == LandscapePane.ART) {
                                translationX = swipeToSkip.offset * SwipeToSkipDefaults.ArtFollow
                                rotationZ = swipeToSkip.offset / 80f
                            }
                        }
                ) {
                    val paneFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = shownPane,
                        transitionSpec = {
                            (fadeIn(paneFade) + scaleIn(initialScale = 0.96f)) togetherWith
                                fadeOut(paneFade)
                        },
                        label = "LandscapePane"
                    ) { shown ->
                        when (shown) {
                            LandscapePane.ART -> currentSong?.let { song ->
                                PlayerArtwork(
                                    song = song,
                                    landscape = true,
                                    contentDescription = song.title,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .coverSeekOnly(LocalCoverSeek.current)
                                        .swipeToSkip(swipeToSkip)
                                )
                            }
                            LandscapePane.LYRICS -> SyncedLyricsView(
                                lyricsResult = lyricsResult,
                                currentPositionMs = progress,
                                isPlaying = isPlaying,
                                onSeekTo = { viewModel.seekTo(it) },
                                modifier = Modifier.fillMaxSize()
                            )
                            LandscapePane.QUEUE -> PlayerQueuePane(
                                viewModel = viewModel,
                                onLoadMore = onLoadMore,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                // ---- Controls ----
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Too short for a row of its own (a split screen, a large
                    // display size), the tools move up beside collapse.
                    val short = maxHeight < 312.dp
                    val labelled = maxWidth >= 440.dp
                    val transport = when {
                        roomy -> 88.dp
                        maxHeight >= 345.dp -> 68.dp
                        else -> 58.dp
                    }
                    val tools: List<LandscapeTool> = buildList {
                        if (!withCompanion) {
                            add(
                                LandscapeTool(
                                    Icons.Rounded.Lyrics, stringResource(R.string.ps_lyrics),
                                    checked = pane == LandscapePane.LYRICS, named = true,
                                ) { pane = if (pane == LandscapePane.LYRICS) LandscapePane.ART else LandscapePane.LYRICS }
                            )
                            add(
                                LandscapeTool(
                                    Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.ps_up_next),
                                    checked = pane == LandscapePane.QUEUE, named = true,
                                ) { pane = if (pane == LandscapePane.QUEUE) LandscapePane.ART else LandscapePane.QUEUE }
                            )
                        }
                        add(
                            LandscapeTool(Icons.Default.Shuffle, stringResource(R.string.cd_shuffle), shuffleModeEnabled) {
                                viewModel.toggleShuffle()
                            }
                        )
                        add(
                            LandscapeTool(
                                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                stringResource(R.string.cd_repeat),
                                checked = repeatMode != Player.REPEAT_MODE_OFF,
                            ) { viewModel.toggleRepeat() }
                        )
                        // It is in the options sheet as well, so it is the one to go when there is no room.
                        if (!short) {
                            add(
                                LandscapeTool(Icons.Rounded.Bedtime, stringResource(R.string.sleep_timer_title), sleepTimer.active) {
                                    sleepTimer.open()
                                }
                            )
                        }
                    }
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (short) 0.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LandscapeChromeButton(
                                onClick = onCollapse,
                                contentDescription = stringResource(R.string.player_collapse)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(26.dp))
                            }
                            Spacer(Modifier.weight(1f))
                            if (short) {
                                tools.forEach { tool ->
                                    LandscapeToggle(
                                        checked = tool.checked,
                                        onCheckedChange = { tool.onClick() },
                                        contentDescription = tool.label
                                    ) { Icon(tool.icon, null, Modifier.size(22.dp)) }
                                }
                            }
                            StandbyButton(labelled = !short) {
                                playerHaptics.skip()
                                viewModel.openStandby()
                            }
                            LandscapeChromeButton(
                                onClick = { showOptions = true },
                                contentDescription = stringResource(R.string.cd_more_options)
                            ) {
                                Icon(Icons.Rounded.MoreVert, null, Modifier.size(22.dp))
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        // ---- Title block: one swipe target with the artwork ----
                        // The left square can be a queue or lyrics instead of
                        // art. Keep the handoff in the existing title slot in
                        // those panes, without moving the transport.
                        val destination = mix?.takeIf {
                            shownPane != LandscapePane.ART && it.fromId == currentSong?.id
                        }
                        val title = currentSong?.title?.takeIf { !isUnknownTitle(it) } ?: "Untitled"
                        val artist = currentSong?.artist?.takeIf { !isUnknownArtist(it) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .swipeToSkip(swipeToSkip)
                                    .swipeToSkipFollow(swipeToSkip)
                            ) {
                                Text(
                                    text = if (destination == null) title
                                        else stringResource(
                                            if (destination.repeating) R.string.automix_loop_destination
                                            else R.string.automix_destination,
                                            destination.target.title
                                        ),
                                    modifier = if (destination == null) Modifier.songTitleHold() else Modifier.semantics {
                                        liveRegion = LiveRegionMode.Polite
                                    },
                                    style = if (roomy) MaterialTheme.typography.headlineLarge
                                    else MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = if (roomy) 2 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (artist != null) {
                                    Text(
                                        text = artist,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onArtistClick(artist) }
                                            .padding(vertical = 2.dp)
                                    )
                                }
                                PlayerAudioQualityBadge(modifier = Modifier.padding(top = 4.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            LandscapeToggle(
                                checked = isFavorite,
                                onCheckedChange = { viewModel.toggleCurrentSongLike() },
                                contentDescription = stringResource(R.string.action_like)
                            ) { LikeBurstIcon(isFavorite = isFavorite, iconSize = 26.dp) }
                        }

                        Spacer(Modifier.weight(0.5f))

                        PlayerSeekRow(
                            progress = progress,
                            duration = duration,
                            isPlaying = isPlaying,
                            onSeekTo = { viewModel.seekTo(it) }
                        )

                        Spacer(Modifier.height(if (roomy) 16.dp else 6.dp))

                        com.ivor.ivormusic.ui.standby.BlockTransport(
                            paused = !isPlaying && !(isBuffering && playWhenReady),
                            height = transport,
                            buffering = isBuffering && playWhenReady && !isPlaying,
                            onPrevious = onPrevious,
                            onPlayPause = {
                                playerHaptics.playPause(!viewModel.isPlaying.value)
                                viewModel.togglePlayPause()
                            },
                            onNext = onNext
                        )

                        if (!short) {
                            Spacer(Modifier.height(if (roomy) 14.dp else 8.dp))
                            LandscapeToolbar(tools, labelled)
                        }
                    }
                }

                if (withCompanion) {
                    val scheme = MaterialTheme.colorScheme
                    PlayerCompanionPanel(
                        viewModel = viewModel,
                        onLoadMore = onLoadMore,
                        pane = rememberSaveable { mutableStateOf(CompanionPane.UP_NEXT) },
                        ink = StageInk(scheme.surfaceContainerLowest, scheme.onSurface, scheme.primary, scheme.onPrimary),
                        // The parent already keeps clear of the safe area.
                        insets = WindowInsets(0),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }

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

/** Below this the landscape controls column starts truncating the transport row. */
private val LANDSCAPE_CONTROLS_MIN_WIDTH = 380.dp

/**
 * The shared seek bar, in the arrangement every `ExpressiveScrubber` style
 * uses: the visual under a transparent Slider that owns the gesture, the
 * position interpolated from the clock, and a drag routed through the return
 * point so letting go on the marker is "never mind".
 */
@Composable
internal fun PlayerSeekRow(
    progress: Long,
    duration: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    var scrubPosition by remember { mutableStateOf<Float?>(null) }
    val displayedProgress = scrubPosition?.toLong() ?: progress
    val scrubReturnPoint = LocalScrubReturnPoint.current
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
    Column(modifier = modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center) {
            ExpressiveScrubber(
                progress = { smoothProgress.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(scrubberTrackHeight(14.dp)),
                color = color,
                trackColor = trackColor,
                stroke = lineStroke,
                trackStroke = lineStroke,
                amplitude = { if (isPlaying) 1f else 0f }
            )
            Slider(
                interactionSource = LocalPlayerScrubInteraction.current,
                value = scrubPosition ?: progress.toFloat(),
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
                color = labelColor
            )
            Text(
                text = formatEditorialTime(duration),
                style = MaterialTheme.typography.labelMedium,
                color = labelColor
            )
        }
    }
}

@Composable
private fun LandscapeChromeButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .size(48.dp)
            .semanticsLabel(contentDescription)
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** One of the player's side tools, as [LandscapeToolbar] or the top row draws it. */
private class LandscapeTool(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val checked: Boolean,
    /** Written out where there is room: the ones that open something. */
    val named: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The side tools as one connected bar the width of the transport above it.
 * One that is on fills with the accent and rounds into a pill, so what is on
 * can be read by its shape as well as its colour.
 */
@Composable
private fun LandscapeToolbar(tools: List<LandscapeTool>, labelled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        tools.forEachIndexed { index, tool ->
            val spec = spring<Dp>(stiffness = Spring.StiffnessMediumLow)
            val start by animateDpAsState(if (tool.checked || index == 0) 24.dp else 8.dp, spec, label = "toolStart")
            val end by animateDpAsState(if (tool.checked || index == tools.lastIndex) 24.dp else 8.dp, spec, label = "toolEnd")
            val container by androidx.compose.animation.animateColorAsState(
                if (tool.checked) scheme.primary else scheme.onSurface.copy(alpha = 0.1f), label = "toolContainer"
            )
            val content by androidx.compose.animation.animateColorAsState(
                if (tool.checked) scheme.onPrimary else scheme.onSurface, label = "toolContent"
            )
            val named = labelled && tool.named
            Surface(
                checked = tool.checked,
                onCheckedChange = {
                    haptics.subtle()
                    tool.onClick()
                },
                shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                color = container,
                contentColor = content,
                modifier = Modifier
                    .weight(if (named) 1.9f else 1f)
                    .fillMaxHeight()
                    .semanticsLabel(tool.label)
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(tool.icon, null, Modifier.size(22.dp))
                    if (named) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tool.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** The way into Standby, always in sight: a phone on its side is what Standby is for. */
@Composable
private fun StandbyButton(
    labelled: Boolean,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.standby_title)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier.height(48.dp).semanticsLabel(label)
    ) {
        Row(
            Modifier.padding(horizontal = if (labelled) 18.dp else 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Not the moon, which is the sleep timer's here.
            Icon(Icons.Rounded.StayCurrentLandscape, null, Modifier.size(22.dp))
            if (labelled) {
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/**
 * A two-state control: filled while on, bare while off, like Editorial's
 * chips but in the theme's own roles. A toggleable Surface, so TalkBack
 * announces the state rather than just the label.
 */
@Composable
private fun LandscapeToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit,
) {
    Surface(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shape = CircleShape,
        color = if (checked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        contentColor = if (checked) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(48.dp)
            .semanticsLabel(contentDescription)
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

private fun Modifier.semanticsLabel(label: String): Modifier =
    this.then(
        Modifier.semantics { this.contentDescription = label }
    )
