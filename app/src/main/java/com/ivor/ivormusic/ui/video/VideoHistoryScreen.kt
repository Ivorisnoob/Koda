package com.ivor.ivormusic.ui.video
import com.ivor.ivormusic.ui.components.DismissibleSnackbarHost
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.ivor.ivormusic.ui.components.ExpressivePullToRefresh
import com.ivor.ivormusic.ui.components.SkeletonList
import com.ivor.ivormusic.ui.components.VideoCardSkeleton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SegmentedListItem
import androidx.compose.runtime.produceState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import com.ivor.ivormusic.data.HistoryQuery
import com.ivor.ivormusic.data.HistoryWhen
import com.ivor.ivormusic.data.HistoryWhenGroup
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.foldFieldsForMatch
import com.ivor.ivormusic.data.groupHistoryByWhen
import com.ivor.ivormusic.data.localDayOf
import com.ivor.ivormusic.ui.components.HistoryNoMatches
import com.ivor.ivormusic.ui.components.HistorySearchSummary
import com.ivor.ivormusic.ui.components.HistoryWhenHeader
import com.ivor.ivormusic.ui.components.SEARCH_FIELD_MIN_ITEMS
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.components.historyResultTime
import com.ivor.ivormusic.ui.components.historyWhenLabel
import com.ivor.ivormusic.ui.components.rememberHistoryHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import com.ivor.ivormusic.ui.home.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VideoHistoryContent(
    viewModel: HomeViewModel,
    onVideoClick: (VideoItem) -> Unit,
    onLoginClick: () -> Unit,
    contentPadding: PaddingValues,
    showHero: Boolean = true,
    /** Queue a video from here. Null where there is no player to queue into. */
    onEnqueueVideo: ((VideoItem, Boolean) -> Unit)? = null,
    /** Open a creator's page, from the long-press sheet. */
    onOpenChannel: ((String) -> Unit)? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val historyVideos by viewModel.historyVideos.collectAsState()
    val historyListLayout = com.ivor.ivormusic.ui.video.LocalVideoListLayout.current
    val videoGridColumns = com.ivor.ivormusic.ui.video.rememberVideoGridColumns()
    val pageState by viewModel.historyPageState.collectAsState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.DisposableEffect(viewModel) {
        onDispose { viewModel.stopHistoryPagination() }
    }
    val isHistoryLoading by viewModel.isHistoryLoading.collectAsState()
    val isYouTubeConnected by viewModel.isYouTubeConnected.collectAsState()
    val backgroundColor = MaterialTheme.colorScheme.background

    // Search over the history on hand: everything Koda keeps when signed out,
    // and the pages fetched so far when signed in, with the way to reach
    // further back offered rather than fetched behind the person's back.
    var query by remember { mutableStateOf("") }
    val searchQuery = remember(query) { HistoryQuery(query) }
    val isSearching = !searchQuery.isEmpty && historyVideos.isNotEmpty()
    // Reaching the end of a results list must not page in more history by
    // itself: a page that adds no matches leaves the end in view, which would
    // load the next, and the next. "Search further back" asks instead.
    LoadVideoPageAtEnd(
        listState,
        historyVideos.size,
        if (isSearching) pageState.copy(hasMore = false) else pageState,
        viewModel::loadMoreYouTubeHistory
    )
    val searchIndex by produceState<VideoSearchIndex?>(null, historyVideos) {
        // Read once here: reading the State again on the worker could see a
        // shorter list mid-fold.
        val videos = historyVideos
        value = withContext(Dispatchers.Default) {
            VideoSearchIndex(
                videos = videos,
                folded = Array(videos.size) { i ->
                    foldFieldsForMatch(videos[i].title, videos[i].channelName)
                }
            )
        }
    }
    val searchResults by produceState<VideoSearchResults?>(null, searchIndex, searchQuery) {
        val index = searchIndex
        if (searchQuery.isEmpty || index == null) {
            value = null
            return@produceState
        }
        delay(VIDEO_SEARCH_SETTLE_MS)
        value = withContext(Dispatchers.Default) { searchVideoHistory(index, searchQuery) }
    }
    LaunchedEffect(searchQuery.terms) {
        if (!searchQuery.isEmpty) listState.scrollToItem(0)
    }
    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    // A long press means the same thing here as on every other video card.
    // History is the list people come back to precisely to re-watch or keep
    // something, so it is the last surface that should have been read-only.
    var optionsTarget by remember { mutableStateOf<VideoItem?>(null) }
    optionsTarget?.let { video ->
        VideoOptionsSheetHost(
            video = video,
            viewModel = viewModel,
            onDismiss = { optionsTarget = null },
            onEnqueue = onEnqueueVideo?.let { enqueue -> { next -> enqueue(video, next) } },
            // Offered here and nowhere else: this is the list the row acts on,
            // so it is the one place where removing an entry has a visible and
            // unambiguous meaning.
            onRemoveFromHistory = { viewModel.removeVideoFromHistory(video) },
            onOpenChannel = onOpenChannel
        )
    }

    // Removal undo. Local to this screen rather than the app-wide host the
    // dismissal snackbar uses, because unlike a dismissal this action exists on
    // exactly one surface and that surface is inside the NavHost, never behind
    // an overlay.
    val lastRemoval by viewModel.lastHistoryRemoval.collectAsState()
    val removalSnackbar = remember { androidx.compose.material3.SnackbarHostState() }
    LaunchedEffect(lastRemoval?.id) {
        val removal = lastRemoval ?: return@LaunchedEffect
        val result = removalSnackbar.showSnackbar(
            message = context.getString(R.string.vh_removed_from_history),
            actionLabel = context.getString(R.string.undo),
            withDismissAction = false,
            duration = androidx.compose.material3.SnackbarDuration.Short
        )
        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
            viewModel.undoHistoryRemoval()
        } else {
            viewModel.clearHistoryRemoval()
        }
    }

    // Initial fetch — works logged out too (locally persisted history)
    LaunchedEffect(Unit) {
        if (historyVideos.isEmpty()) {
            viewModel.loadYouTubeHistory()
        }
    }

    // Animation state
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { isVisible = true }

    // Login wall only when logged out AND nothing watched locally yet
    if (!isYouTubeConnected && historyVideos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.size(80.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.vl_watch_history),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.vhs_empty_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = onLoginClick,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Login, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.log_in_youtube))
                }
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
    ExpressivePullToRefresh(
        // The pull spinner only represents a refresh over existing history; the
        // empty first load is the skeleton's job below. Bound to the same flag
        // they both run at once.
        isRefreshing = isHistoryLoading && historyVideos.isNotEmpty(),
        onRefresh = { viewModel.loadYouTubeHistory() },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor),
            // Embedded in the Library tab a SubPageTopBar already sits in the
            // status bar area, so only the standalone screen takes the top
            // inset - and it takes it as content padding, so the hero scrolls
            // under the status bar instead of stopping at it.
            contentPadding = if (showHero) {
                contentPadding
            } else {
                PaddingValues(bottom = contentPadding.calculateBottomPadding())
            },
            // Results sit in segmented groups like the rest of the app's lists;
            // the feed keeps the room its cards need.
            verticalArrangement = Arrangement.spacedBy(
                if (isSearching) ListItemDefaults.SegmentedGap else 16.dp
            )
        ) {
            // Header
            if (showHero) {
                item {
                    AnimatedVisibility(
                        visible = isVisible,
                        enter = fadeIn() + slideInVertically(
                            initialOffsetY = { -40 },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                        )
                    ) {
                        HistoryHeroSection()
                    }
                }
            }
            
            // Shown once there is enough to search, and kept while a query is
            // in it, so a removal that shrinks the list never yanks the field.
            if (historyVideos.size >= SEARCH_FIELD_MIN_ITEMS || query.isNotEmpty()) {
                item(key = "history_search") {
                    SearchField(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.hs_video_search_placeholder),
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = if (showHero) 0.dp else 8.dp, bottom = if (isSearching) 8.dp else 0.dp)
                    )
                }
            }

            if (isSearching) {
                val results = searchResults
                // Signed in, only the pages fetched so far are on hand; older
                // history is one tap away rather than silently left out.
                val partial = isYouTubeConnected && pageState.hasMore
                if (results != null) {
                    videoSearchResults(
                        results = results,
                        partial = partial,
                        onVideoClick = onVideoClick,
                        onLongClick = { optionsTarget = it },
                        onClearSearch = { query = "" },
                        onSearchFurther = viewModel::loadMoreYouTubeHistory
                    )
                }
                if (partial && (results?.groups?.isNotEmpty() == true || pageState.isLoading)) {
                    item(key = "history_search_further") {
                        SearchFurtherBack(
                            isLoading = pageState.isLoading,
                            failed = pageState.failed,
                            onClick = viewModel::loadMoreYouTubeHistory,
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            } else if (isHistoryLoading && historyVideos.isEmpty()) {
                item {
                    SkeletonList(
                        count = 3,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) { alpha -> VideoCardSkeleton(alpha = alpha) }
                }
            } else if (historyVideos.isEmpty() && !pageState.failed) {
                 item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.vhs_none_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                videoListItems(historyVideos, historyListLayout, columns = videoGridColumns) { video, cell ->
                    VideoCard(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onLongClick = { optionsTarget = video },
                        onOpenChannel = onOpenChannel,
                        modifier = cell
                    )
                }
            }
            
            if (!isHistoryLoading && !isSearching) {
                item(key = "history_next_page") {
                    VideoPageFooter(pageState) {
                        if (pageState.hasMore) viewModel.loadMoreYouTubeHistory()
                        else viewModel.loadYouTubeHistory()
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

        DismissibleSnackbarHost(
            hostState = removalSnackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                // Above whatever the host puts at the bottom - the nav bar in
                // the Library tab, the mini player when one is up - so the
                // undo is reachable rather than tucked underneath them.
                .padding(bottom = contentPadding.calculateBottomPadding())
        )
    }
}

@Composable
private fun HistoryHeroSection() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp)
    ) {
        Text(
            text = stringResource(R.string.vl_watch_history),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.vhs_pick_up),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ------------------------------------------------------------------ */
/* Search                                                              */
/* ------------------------------------------------------------------ */

private const val VIDEO_SEARCH_SETTLE_MS = 90L

/** The history folded for matching once per change to it, off the main thread. */
private class VideoSearchIndex(val videos: List<VideoItem>, val folded: Array<String>)

private class VideoSearchResults(
    val query: HistoryQuery,
    val groups: List<HistoryWhenGroup<VideoItem>>
) {
    val count: Int = groups.sumOf { it.items.size }
}

/**
 * The videos matching [query], filed under when they were watched. Order
 * inside a step is the history's own, which is YouTube's when signed in.
 * Videos with no known watch time (account rows under a heading Koda could not
 * read) go under "Date unknown" at the end rather than a guessed day.
 */
private fun searchVideoHistory(index: VideoSearchIndex, query: HistoryQuery): VideoSearchResults {
    val matched = ArrayList<VideoItem>()
    index.videos.forEachIndexed { i, video ->
        if (query.matchesFolded(index.folded[i])) matched += video
    }
    val zone = ZoneId.systemDefault()
    val groups = groupHistoryByWhen(
        items = matched,
        today = LocalDate.now(zone),
        firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek,
        dayOf = { video -> video.watchedAtMs?.let { localDayOf(it, zone) } }
    )
    return VideoSearchResults(query, groups)
}

@OptIn(ExperimentalFoundationApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.videoSearchResults(
    results: VideoSearchResults,
    partial: Boolean,
    onVideoClick: (VideoItem) -> Unit,
    onLongClick: (VideoItem) -> Unit,
    onClearSearch: () -> Unit,
    onSearchFurther: () -> Unit
) {
    if (results.groups.isEmpty()) {
        item(key = "history_search_none") {
            HistoryNoMatches(
                query = results.query.raw,
                body = stringResource(
                    if (partial) R.string.hs_video_no_matches_partial_body
                    else R.string.hs_video_no_matches_body
                ),
                onClear = onClearSearch,
                extraAction = if (partial) {
                    {
                        FilledTonalButton(onClick = onSearchFurther) {
                            Text(stringResource(R.string.hs_search_further_back))
                        }
                    }
                } else null,
                modifier = Modifier.animateItem()
            )
        }
        return
    }
    item(key = "history_search_summary") {
        val count = pluralStringResource(R.plurals.hs_video_results, results.count, results.count)
        HistorySearchSummary(
            if (partial) "$count · ${stringResource(R.string.hs_video_partial)}" else count,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .animateItem()
        )
    }
    // A single group of undated rows needs no heading saying so; the heading
    // only earns its place beside dated ones.
    val onlyUnknown = results.groups.size == 1 && results.groups[0].whenAt == HistoryWhen.Unknown
    results.groups.forEach { group ->
        if (!onlyUnknown) {
            stickyHeader(key = "history_when_${group.whenAt.key}") {
                HistoryWhenHeader(
                    label = historyWhenLabel(group.whenAt),
                    count = group.items.size,
                    horizontalPadding = 16.dp
                )
            }
        }
        itemsIndexed(group.items, key = { _, video -> "history_match_${video.videoId}" }) { i, video ->
            VideoHistoryMatchRow(
                video = video,
                whenAt = group.whenAt,
                query = results.query,
                index = i,
                count = group.items.size,
                onClick = { onVideoClick(video) },
                onLongClick = { onLongClick(video) },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .animateItem()
            )
        }
    }
}

/**
 * One result: a compact row rather than the feed's full card, so a search
 * reads as a list of answers and several fit on screen at once.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoHistoryMatchRow(
    video: VideoItem,
    whenAt: HistoryWhen,
    query: HistoryQuery,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shapes = com.ivor.ivormusic.ui.components.animatedSegmentedShapes(index, count)
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val title = rememberHistoryHighlight(video.title, query)
    val channel = rememberHistoryHighlight(video.channelName, query)
    val time = historyResultTime(video.watchedAtMs, video.watchedAtDayOnly, whenAt)

    SegmentedListItem(
        onClick = onClick,
        onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClick()
        },
        shapes = shapes,
        colors = com.ivor.ivormusic.ui.components.segmentedColorsOver(MaterialTheme.colorScheme.background),
        modifier = modifier.fillMaxWidth(),
        leadingContent = {
            VideoThumbnail(
                video = video,
                indicatorSize = 20.dp,
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
            )
        },
        supportingContent = {
            Column {
                if (video.channelName.isNotBlank()) {
                    Text(
                        channel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (time != null) {
                    Text(
                        time,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) {
        Text(
            title,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Reach past the pages fetched so far, while searching. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchFurtherBack(
    isLoading: Boolean,
    failed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            LoadingIndicator()
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (failed) {
                    Text(
                        stringResource(R.string.video_page_load_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
                FilledTonalButton(onClick = onClick) {
                    Text(stringResource(if (failed) R.string.action_retry else R.string.hs_search_further_back))
                }
            }
        }
    }
}
