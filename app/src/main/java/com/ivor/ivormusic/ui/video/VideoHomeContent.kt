package com.ivor.ivormusic.ui.video
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.ivor.ivormusic.ui.components.ExpressivePullToRefresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import coil3.compose.AsyncImage
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.components.VideoThumbnailBadge
import com.ivor.ivormusic.data.DownloadedVideo
import com.ivor.ivormusic.data.ShortsItem
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.ui.components.MusicVideoToggleState
import com.ivor.ivormusic.ui.components.rememberMusicVideoToggleState
import com.ivor.ivormusic.ui.home.HomeViewModel
import kotlinx.coroutines.launch

/**
 * Video Home Screen Content for Video Mode.
 * Displays trending/recommended videos with thumbnails, channel names, views, etc.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoHomeContent(
    videos: List<VideoItem>,
    isLoading: Boolean,
    isOffline: Boolean = false,
    downloadedVideos: List<DownloadedVideo> = emptyList(),
    onVideoClick: (VideoItem) -> Unit,
    onDownloadedVideoClick: (DownloadedVideo) -> Unit = {},
    onEnqueueVideo: ((VideoItem, Boolean) -> Unit)? = null,
    /** Open a video's creator, from the long-press sheet. */
    onOpenChannel: ((String) -> Unit)? = null,
    shortsEnabled: Boolean = false,
    shorts: List<ShortsItem> = emptyList(),
    onShortClick: (Int) -> Unit = {},
    /**
     * Open Shorts that are not the Home shelf's - a Short from the
     * notification inbox. Required, so the inbox cannot ship with Shorts
     * that do nothing on a tap.
     */
    onOpenShorts: (List<ShortsItem>, Int) -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDownloadsClick: () -> Unit = {},
    onRefresh: () -> Unit,
    recommendationsEnabled: Boolean = true,
    compact: Boolean = false,
    isDarkMode: Boolean,
    contentPadding: PaddingValues,
    viewModel: HomeViewModel,
    videoMode: Boolean = true,
    onVideoModeToggle: (Boolean) -> Unit = {},
    showModeToggle: Boolean = true,
    modeToggleState: MusicVideoToggleState = rememberMusicVideoToggleState(videoMode),
    // Hoisted by HomeScreen so the position survives a tab switch and the nav
    // bar can send it back to the top on a re-tap. Defaulted for previews and
    // any caller that does not care.
    listState: LazyListState = rememberLazyListState(),
    /**
     * Whether a card plays a silent preview when the feed is rested on it.
     * Off by default here as well as in preferences: a caller that has not
     * thought about it gets the feed that does not move on its own.
     */
    inlinePreviews: Boolean = false,
    /** Everybody followed, from "See all" over the faces. */
    onSeeAllPeople: () -> Unit = {},
    /** Open a video at a place in it, in milliseconds. */
    onVideoClickAt: (VideoItem, Long) -> Unit = { video, _ -> onVideoClick(video) },
) {
    // Null when the setting is off, and then the cards read a null local and
    // draw exactly what they drew before this existed.
    val previewController = rememberInlinePreviewController(enabled = inlinePreviews)
    if (previewController != null) {
        // The dwell timer only runs while the list is still. Written here
        // rather than read per card, so one state read feeds every card.
        previewController.isListSettled = !listState.isScrollInProgress
    }

    // Anything that opens over the feed stops the preview under it. The video
    // player and the Shorts overlay are drawn above the NavHost, so this screen
    // is never paused and the card's own visibility still reads as on screen -
    // nothing else here would notice that a full-screen player is covering it.
    val openVideo: (VideoItem) -> Unit = { video ->
        previewController?.release()
        onVideoClick(video)
    }
    val openShort: (Int) -> Unit = { index ->
        previewController?.release()
        onShortClick(index)
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground
    val isYouTubeConnected by viewModel.isYouTubeConnected.collectAsState()
    val localSubscriptions by viewModel.localSubscriptions.collectAsState()
    val subscribedChannels by viewModel.subscribedChannels.collectAsState()
    val showOfflineDownloads = isOffline && downloadedVideos.isNotEmpty()
    val isShortsLoading by viewModel.isShortsLoading.collectAsState()
    val listLayout = LocalVideoListLayout.current
    val videoGridColumns = com.ivor.ivormusic.ui.video.rememberVideoGridColumns()
    val shortsFeedFailed by viewModel.shortsFeedFailed.collectAsState()

    // Notifications sheet state
    var showNotificationsSheet by remember { mutableStateOf(false) }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val notifications by viewModel.notifications.collectAsState()
    val isNotificationsLoading by viewModel.isNotificationsLoading.collectAsState()
    val hiddenNotificationCount by viewModel.hiddenNotificationCount.collectAsState()
    val hasMoreNotifications by viewModel.hasMoreNotifications.collectAsState()
    val isNotificationsLoadingMore by viewModel.isNotificationsLoadingMore.collectAsState()
    val notificationsLoadMoreFailed by viewModel.notificationsLoadMoreFailed.collectAsState()

    // Options sheet (long-press on a video card)
    var saveTargetVideo by remember { mutableStateOf<VideoItem?>(null) }

    fun onVideoLongPress(video: VideoItem) {
        saveTargetVideo = video
    }

    // Animation state for staggered entry
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        isVisible = true
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            notifications = notifications,
            isLoading = isNotificationsLoading,
            hiddenCount = hiddenNotificationCount,
            hasMore = hasMoreNotifications,
            isLoadingMore = isNotificationsLoadingMore,
            loadMoreFailed = notificationsLoadMoreFailed,
            onLoadMore = viewModel::loadMoreNotifications,
            onHide = viewModel::hideNotification,
            onRestoreHidden = viewModel::restoreHiddenNotifications,
            onRefresh = { viewModel.loadNotifications(force = true) },
            onNotificationClick = { notification ->
                when (val target = notification.target) {
                    is com.ivor.ivormusic.data.NotificationTarget.Video -> {
                        showNotificationsSheet = false
                        openVideo(
                            VideoItem(
                                videoId = target.videoId,
                                title = notification.message,
                                channelName = "",
                                channelIconUrl = notification.channelAvatarUrl,
                                thumbnailUrl = notification.videoThumbnailUrl,
                                duration = 0L,
                                viewCount = ""
                            )
                        )
                    }
                    // A Short opens in the Shorts player on its own, the way a
                    // Short does everywhere else in the app.
                    is com.ivor.ivormusic.data.NotificationTarget.Short -> {
                        showNotificationsSheet = false
                        previewController?.release()
                        onOpenShorts(listOf(com.ivor.ivormusic.data.ShortsItem(videoId = target.videoId)), 0)
                    }
                    // A community post opens here, pinned above its comments.
                    // The inbox stays up for the moment the post takes to
                    // arrive, so the tap is never followed by an empty screen;
                    // only a post that cannot be read leaves for its web page.
                    is com.ivor.ivormusic.data.NotificationTarget.Post -> {
                        viewModel.openNotificationPost(target.detailParams) { opened ->
                            showNotificationsSheet = false
                            if (!opened) target.url?.let(uriHandler::openUri)
                        }
                    }
                    // Through the in-app link handler, which keeps anything Koda
                    // can open (a channel) and hands the rest to the YouTube
                    // app or the browser.
                    is com.ivor.ivormusic.data.NotificationTarget.Link -> {
                        showNotificationsSheet = false
                        uriHandler.openUri(target.url)
                    }
                    null -> Unit
                }
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    saveTargetVideo?.let { video ->
        VideoOptionsSheetHost(
            video = video,
            viewModel = viewModel,
            onDismiss = { saveTargetVideo = null },
            onEnqueue = onEnqueueVideo?.let { enqueue -> { next -> enqueue(video, next) } },
            onOpenChannel = onOpenChannel
        )
    }

    // Community posts from followed channels, scattered between the videos.
    // What the Video feed settings let through. Posts that are switched off
    // are not asked for either, since each batch costs channel browses.
    val feedFilter = rememberHomeFeedFilter()
    val allFeedPosts by viewModel.feedPosts.collectAsState()
    val feedPosts = if (feedFilter.showPosts) allFeedPosts else emptyList()
    val postPhotoViewer = remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    FeedPostOverlays(viewModel, postPhotoViewer, onOpenChannel)
    FeedPostDemand(
        viewModel = viewModel,
        listState = listState,
        videoCount = videos.size,
        postCount = allFeedPosts.size,
        enabled = !showOfflineDownloads && feedFilter.showPosts
    )
    val feedPostCard: @Composable (com.ivor.ivormusic.data.ChannelPost) -> Unit = { post ->
        FeedPostCard(post, viewModel, openVideo, onOpenChannel, postPhotoViewer)
    }

    // The Explore topic showing in place of the feed; null for the feed. Off
    // in settings or offline, the row and any picked topic step aside.
    val exploreState by viewModel.explore.collectAsState()
    val showExploreRow = feedFilter.showExplore && !showOfflineDownloads && !isOffline
    val exploreFeed = exploreState.takeIf { showExploreRow }

    // What stands above the feed: the people followed and how much time there
    // is, shown at once while the feed is still on its way.
    val context = LocalContext.current
    val isOnline by viewModel.isOnline.collectAsState()
    val historyRepository = remember(context) { com.ivor.ivormusic.data.VideoHistoryRepository(context) }
    val watchHistory by historyRepository.history.collectAsState()
    // Each part of the top can be hidden: Settings, Video feed.
    val homeOptions by remember(context) { com.ivor.ivormusic.data.ThemePreferences(context) }.videoFeed.collectAsState()
    val incognito by com.ivor.ivormusic.data.IncognitoMode.enabled(context).collectAsState()
    // Left part way on YouTube itself: a computer, the TV, another phone.
    // Never what was played here. Looked for on every way back to the app.
    val elsewhere by viewModel.watchedElsewhere.collectAsState()
    androidx.lifecycle.compose.LifecycleResumeEffect(isYouTubeConnected, isOnline, homeOptions.showWatchedElsewhere) {
        if (homeOptions.showWatchedElsewhere && isYouTubeConnected && isOnline) viewModel.checkWatchedElsewhere()
        onPauseOrDispose { }
    }
    val playingVideoId = com.ivor.ivormusic.ui.components.LocalNowPlaying.current.videoId
    val pickUp = elsewhere?.takeIf { homeOptions.showWatchedElsewhere && !incognito && isOnline && it.video.videoId != playingVideoId }

    // The account's channels were only read by the Subscriptions tab. Free when
    // they are already here.
    LaunchedEffect(isYouTubeConnected, isOnline, homeOptions.showPeople) {
        if (isOnline && homeOptions.showPeople) viewModel.loadSubscriptions()
    }
    val isPeopleLoading by viewModel.isSubscriptionsLoading.collectAsState()
    val subscriptionFeed by viewModel.subscriptionFeed.collectAsState()
    val watchCounts by viewModel.channelWatchCounts.collectAsState()
    val people = remember(subscribedChannels, subscriptionFeed, watchCounts) {
        val rail = context.getSharedPreferences(PEOPLE_ROW_PREFS, 0)
        orderPeople(
            subscribedChannels, subscriptionFeed, rail.getString("sort_mode", "RECENT") ?: "RECENT",
            watchCounts, readPinnedPeople(rail)
        ).take(HOME_PEOPLE)
    }
    val newByPerson = remember(subscriptionFeed, watchHistory) {
        newCounts(
            com.ivor.ivormusic.data.splitAtCatchUp(
                subscriptionFeed,
                com.ivor.ivormusic.data.SubscriptionCatchUpStore(context).load(),
                watchHistory.mapTo(HashSet()) { it.videoId },
                System.currentTimeMillis()
            )
        )
    }
    var facesArrive by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }

    var pickedTime by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(com.ivor.ivormusic.data.VideoTimeSlot.ANY)
    }
    // Hidden in settings, a length picked before that must not go on filtering.
    val timeSlot = if (homeOptions.showTimePicker) pickedTime else com.ivor.ivormusic.data.VideoTimeSlot.ANY
    val picksTime = timeSlot != com.ivor.ivormusic.data.VideoTimeSlot.ANY
    val feedVideos = remember(videos, feedFilter, timeSlot, pickUp?.video?.videoId) {
        feedFilter.apply(videos).filter { it.videoId != pickUp?.video?.videoId && timeSlot.fits(it) }
    }
    // A length throws most of a page away, so a few more pages are read to
    // have something to show. Not without end: some lengths are simply rare.
    val recommendationsLoadingMore by viewModel.isVideoLoadingMore.collectAsState()
    val mixLoadingMore by viewModel.isSubscriptionMixLoadingMore.collectAsState()
    val feedLoadingMore = if (recommendationsEnabled) recommendationsLoadingMore else mixLoadingMore
    var timePages by remember(timeSlot) { androidx.compose.runtime.mutableIntStateOf(0) }
    val wantsMoreForTime = picksTime && exploreFeed == null && isOnline && videos.isNotEmpty() &&
        feedVideos.size < TIME_ENOUGH && timePages < TIME_PAGES && !isLoading && !feedLoadingMore
    LaunchedEffect(wantsMoreForTime, videos.size) {
        if (wantsMoreForTime) {
            timePages++
            if (recommendationsEnabled) viewModel.loadMoreTrendingVideos() else viewModel.loadMoreSubscriptionMix()
        }
    }

    // An empty feed says nothing until the first request has had its chance,
    // or the page would open on "didn't load" for a blink.
    var feedSettled by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (!isLoading) {
            kotlinx.coroutines.delay(800)
            feedSettled = true
        }
    }
    val feedOnItsWay = videos.isEmpty() && isOnline && (isLoading || !feedSettled)
    val feedSlow = rememberTakingLong(feedOnItsWay)

    // Back online with nothing here: it fills in by itself.
    var wasOffline by remember { mutableStateOf(!isOnline) }
    LaunchedEffect(isOnline) {
        if (isOnline && wasOffline) onRefresh()
        wasOffline = !isOnline
    }

    ExpressivePullToRefresh(
        // Only let the pull-to-refresh spinner represent a refresh over existing
        // content. The empty-feed case shows its own centered indicator below, and
        // driving both off the same flag renders two spinners at once.
        isRefreshing = if (exploreFeed != null) {
            exploreFeed.isLoading && exploreFeed.videos.isNotEmpty()
        } else {
            isLoading && (videos.isNotEmpty() || showOfflineDownloads)
        },
        onRefresh = {
            if (exploreFeed != null) {
                viewModel.selectExploreTopic(exploreFeed.topic, force = true)
            } else {
                viewModel.refreshFeedPosts()
                onRefresh()
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        run {
            val isLoadingMore = feedLoadingMore
            // Read through updated state: the effect below is keyed on the list
            // alone and outlives a change of this setting.
            val currentRecommendationsEnabled by rememberUpdatedState(recommendationsEnabled)
            val currentExploring by rememberUpdatedState(exploreFeed != null)

            // Endless feed: ask for the next page whenever the last visible
            // item is within 5 of the end. The ViewModel guards against
            // duplicate/exhausted loads, so firing on every scroll frame is fine.
            LaunchedEffect(listState) {
                snapshotFlow {
                    val info = listState.layoutInfo
                    (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
                }.collect { (lastVisible, totalCount) ->
                    // A topic is one page; the feed underneath does not grow meanwhile.
                    if (!currentExploring && totalCount > 0 && lastVisible >= totalCount - 5) {
                        if (currentRecommendationsEnabled) {
                            viewModel.loadMoreTrendingVideos()
                        } else {
                            viewModel.loadMoreSubscriptionMix()
                        }
                    }
                }
            }

            androidx.compose.runtime.CompositionLocalProvider(
                LocalInlinePreview provides previewController
            ) {
            val scrollScope = androidx.compose.runtime.rememberCoroutineScope()
            val topBar: @Composable () -> Unit = {
                Column {
                VideoTopBarSection(
                    onProfileClick = onProfileClick,
                    onSettingsClick = onSettingsClick,
                    onDownloadsClick = onDownloadsClick,
                    onNotificationsClick = {
                        if (isYouTubeConnected) {
                            viewModel.loadNotifications(force = true)
                            showNotificationsSheet = true
                        } else {
                            onProfileClick()
                        }
                    },
                    viewModel = viewModel,
                    videoMode = videoMode,
                    onVideoModeToggle = onVideoModeToggle,
                    showModeToggle = showModeToggle,
                    modeToggleState = modeToggleState
                )
                // In the bar rather than the list, so one scroll up brings the
                // tabs back from anywhere in the feed.
                if (showExploreRow) ExploreTopicRow(
                    selected = exploreFeed?.topic,
                    onSelect = { topic ->
                        viewModel.selectExploreTopic(topic)
                        // Another list takes this one's place: start at its top.
                        scrollScope.launch { listState.scrollToItem(0) }
                    },
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                }
            }
            val hasFriendsNews = com.ivor.ivormusic.ui.friends.rememberHasFriendsNews()
            // The top bar floats over the feed; see FloatingTopBarHost.
            val scrolledPastTop by remember(listState) {
                androidx.compose.runtime.derivedStateOf { listState.canScrollBackward }
            }
            com.ivor.ivormusic.ui.components.FloatingTopBarHost(
                scrolledPastTop = scrolledPastTop,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxSize(),
                bar = topBar
            ) { barHeight ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundColor),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
            ) {
                // Room for the floating top bar.
                item(key = "topbar_space") {
                    // The tabs bring their own room underneath, and the list adds its own.
                    Spacer(Modifier.height(if (showExploreRow) barHeight - 8.dp else barHeight))
                }

                // Friends listening now, invitations and what was sent; nothing otherwise.
                if (hasFriendsNews) item(key = "friends") { com.ivor.ivormusic.ui.friends.HomeFriendsStrip() }

                if (exploreFeed == null) {
                    if (pickUp != null && !showOfflineDownloads) item(key = "elsewhere") {
                        WatchedElsewhereRow(
                            left = pickUp,
                            onClick = {
                                previewController?.release()
                                onVideoClickAt(pickUp.video, pickUp.positionSeconds * 1000L)
                            },
                            onLongClick = { onVideoLongPress(pickUp.video) },
                            onDismiss = { viewModel.dismissWatchedElsewhere(pickUp.video.videoId) },
                            modifier = Modifier.animateItem()
                        )
                    }
                    if (homeOptions.showPeople && people.isNotEmpty() && isOnline) item(key = "people") {
                        PeopleRow(
                            channels = people,
                            newCount = { newByPerson.countFor(it) },
                            selectedId = null,
                            onSelect = { person -> onOpenChannel?.invoke(person.channelId) },
                            onLongPress = null,
                            onSeeAll = onSeeAllPeople,
                            arrive = facesArrive
                        )
                        LaunchedEffect(Unit) { facesArrive = false }
                    }
                    // Their place is kept, so the page does not move under a finger.
                    if (homeOptions.showPeople && people.isEmpty() && isPeopleLoading && isOnline) item(key = "people") { PeopleRowLoading() }
                    if (homeOptions.showTimePicker && videos.isNotEmpty() && !showOfflineDownloads) item(key = "time") {
                        TimePicker(selected = timeSlot, onSelect = { pickedTime = it })
                    }
                    if (!isOnline && (showOfflineDownloads || videos.isNotEmpty())) item(key = "offline_note") {
                        SubscriptionsNotice(
                            text = stringResource(R.string.subs_notice_offline) + " " + stringResource(
                                if (showOfflineDownloads) R.string.home_offline_saved else R.string.home_offline_feed
                            ),
                            offline = true,
                            onRetry = null
                        )
                    }
                    if (showOfflineDownloads || feedOnItsWay || videos.isNotEmpty()) item(key = "feed_title") {
                        Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp)) {
                            Text(
                                text = when {
                                    showOfflineDownloads -> stringResource(R.string.vh_available_offline)
                                    feedOnItsWay -> stringResource(R.string.home_finding)
                                    picksTime -> stringResource(R.string.home_fits)
                                    !recommendationsEnabled -> stringResource(R.string.vh_subscription_mix)
                                    isYouTubeConnected -> stringResource(R.string.vh_recommended_for_you)
                                    else -> stringResource(R.string.vh_trending_videos)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = textColor
                            )
                            if (feedSlow) Text(
                                text = stringResource(R.string.subs_checking_long),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (showOfflineDownloads) {
                    // The same window-derived column count the online feed
                    // uses, so offline downloads are not a single stretched
                    // card per row on a tablet.
                    val offlinePerRow = videoGridColumns.coerceAtLeast(1)
                    items(
                        downloadedVideos.chunked(offlinePerRow),
                        key = { row -> "download_" + row.first().id }
                    ) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { downloaded ->
                                VideoCard(
                                    video = downloaded.asOfflineVideoItem(),
                                    onClick = { onDownloadedVideoClick(downloaded) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(offlinePerRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                } else if (exploreFeed != null) {
                    val topicVideos = feedFilter.apply(exploreFeed.videos)
                    if (topicVideos.isEmpty()) {
                        item(key = "explore_status") {
                            ExploreTopicStatus(
                                isLoading = exploreFeed.isLoading,
                                onRetry = { viewModel.selectExploreTopic(exploreFeed.topic, force = true) },
                            )
                        }
                    } else {
                        videoListItemsWithPosts(
                            videos = topicVideos,
                            posts = emptyList(),
                            layout = listLayout,
                            keyPrefix = "explore_${exploreFeed.topic.name}_",
                            columns = videoGridColumns,
                            post = feedPostCard
                        ) { video, cell ->
                            VideoCard(
                                video = video,
                                onClick = { openVideo(video) },
                                onLongClick = { onVideoLongPress(video) },
                                onOpenChannel = onOpenChannel,
                                modifier = cell
                            )
                        }
                    }
                } else {
                    // Video cards, with the Shorts shelf slotted in after the
                    // first two like the YouTube home feed.
                    // With a length picked it is only videos of that length.
                    val showShorts = shortsEnabled && !picksTime
                    val posts = if (picksTime) emptyList() else feedPosts
                    // Two on a phone; one whole row where more sit across,
                    // so the shelf is not under a row with holes in it.
                    val aboveShorts = maxOf(2, videoGridColumns)
                    val leadingVideos = if (!showShorts) {
                        feedVideos
                    } else {
                        feedVideos.take(aboveShorts)
                    }
                    val trailingVideos = if (!showShorts) {
                        emptyList()
                    } else {
                        feedVideos.drop(aboveShorts)
                    }

                    // Posts go in whichever run is the feed proper: after
                    // the Shorts shelf when there is one, never between the
                    // two videos above it.
                    videoListItemsWithPosts(
                        videos = leadingVideos,
                        posts = if (showShorts) emptyList() else posts,
                        layout = listLayout,
                        keyPrefix = "lead_",
                        columns = videoGridColumns,
                        post = feedPostCard
                    ) { video, cell ->
                        VideoCard(
                            video = video,
                            onClick = { openVideo(video) },
                            onLongClick = { onVideoLongPress(video) },
                            onOpenChannel = onOpenChannel,
                            modifier = cell
                        )
                    }

                    if (showShorts) {
                        item(key = "shorts_shelf") {
                            ShortsShelf(
                                shorts = shorts,
                                onShortClick = openShort,
                                isLoading = isShortsLoading,
                                failed = shortsFeedFailed,
                                onRefresh = { viewModel.loadShortsFeed(force = true) }
                            )
                        }
                    }

                    videoListItemsWithPosts(
                        videos = trailingVideos,
                        posts = posts,
                        layout = listLayout,
                        keyPrefix = "trail_",
                        columns = videoGridColumns,
                        post = feedPostCard
                    ) { video, cell ->
                        VideoCard(
                            video = video,
                            onClick = { openVideo(video) },
                            onLongClick = { onVideoLongPress(video) },
                            onOpenChannel = onOpenChannel,
                            modifier = cell
                        )
                    }
                }
                
                if (exploreFeed == null && feedOnItsWay) item(key = "feed_loading") {
                    com.ivor.ivormusic.ui.components.SkeletonList(
                        count = 3,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) { alpha -> com.ivor.ivormusic.ui.components.VideoCardSkeleton(alpha = alpha) }
                }

                // A length was picked and nothing here is that long.
                if (exploreFeed == null && picksTime && videos.isNotEmpty() &&
                    feedVideos.isEmpty() && !showOfflineDownloads
                ) item(key = "time_empty") {
                    if (isLoadingMore || wantsMoreForTime) {
                        com.ivor.ivormusic.ui.components.SkeletonList(
                            count = 2,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) { alpha -> com.ivor.ivormusic.ui.components.VideoCardSkeleton(alpha = alpha) }
                    } else SubscriptionsMessage(
                        mood = com.ivor.ivormusic.ui.components.CatMood.Puzzled,
                        title = stringResource(R.string.home_time_none),
                        body = stringResource(R.string.home_time_none_body),
                        action = stringResource(R.string.home_any_length) to {
                            pickedTime = com.ivor.ivormusic.data.VideoTimeSlot.ANY
                        }
                    )
                }

                // Nothing to show, and why.
                if (exploreFeed == null && videos.isEmpty() && !feedOnItsWay && !showOfflineDownloads) {
                    val hasSubscriptions = isYouTubeConnected || subscribedChannels.isNotEmpty() || localSubscriptions.isNotEmpty()
                    item(key = "feed_nothing") {
                        val again = stringResource(R.string.action_try_again) to onRefresh
                        when {
                            !isOnline -> SubscriptionsMessage(
                                mood = com.ivor.ivormusic.ui.components.CatMood.Unplugged,
                                title = stringResource(R.string.subs_offline),
                                body = stringResource(R.string.subs_offline_body),
                                action = stringResource(R.string.subs_see_downloads) to onDownloadsClick
                            )
                            com.ivor.ivormusic.data.YouTubeRateLimit.isHeld() -> SubscriptionsMessage(
                                mood = com.ivor.ivormusic.ui.components.CatMood.Sleeping,
                                title = stringResource(R.string.subs_busy),
                                body = stringResource(R.string.subs_busy_body),
                                action = stringResource(R.string.subs_see_downloads) to onDownloadsClick
                            )
                            !recommendationsEnabled && !hasSubscriptions -> SubscriptionsMessage(
                                mood = com.ivor.ivormusic.ui.components.CatMood.Sleeping,
                                title = stringResource(R.string.vh_no_subscriptions),
                                body = stringResource(R.string.vh_no_subscriptions_sub)
                            )
                            else -> SubscriptionsMessage(
                                mood = com.ivor.ivormusic.ui.components.CatMood.Puzzled,
                                title = stringResource(R.string.subs_failed),
                                body = stringResource(R.string.subs_failed_body),
                                action = again
                            )
                        }
                    }
                }

                // Load-more footer
                if (isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator(
                                modifier = Modifier.size(36.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(32.dp)) }
            }
            }
            }
        }
    }
}

/** Faces on Home; "See all" has the rest. */
private const val HOME_PEOPLE = 20

/** With a length picked: how many videos are enough, and the most pages read to get there. */
private const val TIME_ENOUGH = 10
private const val TIME_PAGES = 6

private fun DownloadedVideo.asOfflineVideoItem() = VideoItem(
    videoId = id,
    title = title,
    channelName = channelName,
    thumbnailUrl = thumbnailUrl,
    duration = durationMs / 1000L,
    viewCount = quality.orEmpty()
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun VideoTopBarSection(
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    viewModel: HomeViewModel,
    videoMode: Boolean = true,
    onVideoModeToggle: (Boolean) -> Unit = {},
    showModeToggle: Boolean = true,
    modeToggleState: MusicVideoToggleState = rememberMusicVideoToggleState(videoMode),
    /**
     * The bell belongs to the Home feed it reports on, and its sheet is owned
     * by [VideoHomeContent]. The shell copy of this bar - the one that appears
     * when Home is hidden - leaves it out rather than drawing a button with
     * nowhere to go.
     */
    showNotifications: Boolean = true
) {
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
    // The bar's buttons wear the secondary container, not a grey surface
    // tone: on the tinted page a grey button read as part of the background.
    val iconColor = MaterialTheme.colorScheme.onSecondaryContainer
    val containerColor = MaterialTheme.colorScheme.secondaryContainer
    
    val userAvatar by viewModel.userAvatar.collectAsState()
    val downloadingIds by viewModel.downloadingIds.collectAsState()
    val context = LocalContext.current
    val incognito by com.ivor.ivormusic.data.IncognitoMode.enabled(context).collectAsState()
    val topBarOptions = com.ivor.ivormusic.ui.components.rememberHomeTopBarOptions()
    val showDownloads = topBarOptions.alwaysShowDownloads || downloadingIds.isNotEmpty()

    // A Box, not a spaced Row: the mode switch sits in the true centre of
    // the bar whatever is either side of it, so it does not shift when the
    // buttons on the right change between music and video.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Profile avatar. Incognito shows as a badge on the avatar itself
        // rather than a chip beside it, so the bar keeps its shape whether
        // history is paused or not.
        // Above the buttons, which the name shown during a swipe can reach.
        Box(modifier = Modifier.align(Alignment.CenterStart).zIndex(1f)) {
            // The active profile's own picture, drawn the way music mode's bar
            // draws it: no circle clip and no disc behind it. A disc showed
            // round a Koda avatar's outline, and on the Black and White
            // palettes it was all that showed.
            val profileLabel = stringResource(R.string.cd_profile)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable(
                        interactionSource = remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        },
                        indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                        onClick = onProfileClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                com.ivor.ivormusic.ui.profile.SwipeProfileAvatar(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = profileLabel },
                    accountAvatarUrl = userAvatar
                )
            }
            // What waits from friends, counted on the way to them.
            com.ivor.ivormusic.ui.friends.FriendsAvatarBadge(
                Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp)
            )
            // The history-paused mark. Tonal fill so it reads as "a mode is on"
            // without taking over the bar; the badge itself carries the label,
            // so a screen reader announces it alongside the profile button.
            androidx.compose.animation.AnimatedVisibility(
                visible = incognito,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.surface,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = stringResource(R.string.incognito_active),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        // Right side icons.
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Music/Video mode switch: one button the size of its neighbours
            // that changes shape, colour and icon with the mode, instead of
            // a two-part switch twice their width. [trial October 2026] Can
            // be hidden from Settings (Home Screen Mode Toggle).
            if (showModeToggle) {
                com.ivor.ivormusic.ui.components.ModeMorphButton(
                    videoMode = videoMode,
                    onVideoModeChange = onVideoModeToggle
                )
            }

            // Notifications Button
            if (showNotifications) IconButton(
                onClick = onNotificationsClick,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = containerColor,
                    contentColor = iconColor
                ),
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = stringResource(R.string.settings_notifications),
                    modifier = Modifier.size(22.dp)
                )
            }

            // Downloads appear here only while something is downloading: the
            // button is a status, and the downloads themselves live in the
            // Library. A permanent button for a place visited now and then
            // was one more grey circle in the row.
            // Customization can keep it there for good. It shares an unspaced
            // row with Settings because it brings its own gap (see
            // TopBarDownloadsButton).
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.ivor.ivormusic.ui.components.TopBarDownloadsButton(
                    visible = showDownloads,
                    downloading = downloadingIds.isNotEmpty(),
                    onClick = onDownloadsClick,
                    containerColor = containerColor,
                    contentColor = iconColor
                )
                IconButton(
                    onClick = onSettingsClick,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = containerColor,
                        contentColor = iconColor
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // A greeting beside the profile picture, so the bar has something to
        // say whether or not the mode switch is on it. It gives way to the
        // buttons: the end padding is their width, with or without the switch.
        if (topBarOptions.showGreeting) com.ivor.ivormusic.ui.components.HomeGreeting(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(
                    start = 56.dp,
                    // One 44dp button and its gap for each button drawn.
                    end = 56.dp * (1 + (if (showModeToggle) 1 else 0) +
                        (if (showNotifications) 1 else 0) +
                        (if (showDownloads) 1 else 0))
                )
        )
    }
}

/**
 * Shorts shelf: an expressive bolt badge header plus the same
 * MultiBrowseCarousel treatment the music home uses for albums — masked
 * items that morph between sizes as they scroll. Tapping a card opens the
 * fullscreen Shorts player.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShortsShelf(
    shorts: List<ShortsItem>,
    onShortClick: (Int) -> Unit,
    isLoading: Boolean,
    failed: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val refreshLabel = stringResource(R.string.shorts_refresh)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.sp_shorts),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(
                onClick = onRefresh,
                enabled = !isLoading,
                modifier = Modifier.semantics { contentDescription = refreshLabel }
            ) {
                if (isLoading) {
                    LoadingIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (failed || (shorts.isEmpty() && !isLoading)) {
            Text(
                text = stringResource(if (failed) R.string.shorts_refresh_failed else R.string.shorts_feed_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }
        if (shorts.isEmpty()) return@Column

        val carouselState = rememberCarouselState { shorts.size }
        HorizontalMultiBrowseCarousel(
            state = carouselState,
            preferredItemWidth = 160.dp,
            itemSpacing = 8.dp,
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
        ) { index ->
            val item = shorts[index]
            Box(
                modifier = Modifier
                    .maskClip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onShortClick(index) }
            ) {
                AsyncImage(
                    model = item.portraitThumbnailUrl,
                    contentDescription = item.title.ifBlank { stringResource(R.string.sp_shorts) },
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                ) {
                    if (item.title.isNotBlank()) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.viewCount.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.viewCount,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** The full video card's corner, and the gap round its picture; its skeleton shares them. */
internal val VideoCardCorner = 28.dp
internal val VideoCardFrameGap = 8.dp

/**
 * Video Card component - displays a single video with thumbnail, title, channel, views.
 * [onLongClick] is optional; the home feed uses it for the save-to-playlist sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** Opens the creator when the avatar is tapped, without invoking [onClick]. */
    onOpenChannel: ((String) -> Unit)? = null,
    /** Null follows the app-wide [LocalVideoListLayout]. */
    compact: Boolean? = null
) {
    val layout = when (compact) {
        true -> com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_COMPACT
        false -> com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_CARDS
        null -> LocalVideoListLayout.current
    }
    val textColor = MaterialTheme.colorScheme.onBackground
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    // The picture sits inside the card, its corner the card's less the gap, so
    // the two curves run parallel. Grid's narrow cells take a smaller pair.
    val (cardCorner, frameGap) = when (layout) {
        com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_COMPACT -> 20.dp to 8.dp
        com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_GRID -> 20.dp to 6.dp
        else -> VideoCardCorner to VideoCardFrameGap
    }
    val cardShape = RoundedCornerShape(cardCorner)
    val frameShape = RoundedCornerShape(cardCorner - frameGap)
    // A collab card opens the list of credited channels rather than guessing
    // one; an ordinary card navigates as before. See videoChannelTap.
    val openChannel = videoChannelTap(video, onOpenChannel)

    Surface(
        // Clip before the click handler - Surface applies its own clip downstream of
        // the caller's modifier, so a ripple registered above it spills into square
        // corners on tap and long-press
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        if (layout == com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_COMPACT) {
            CompactVideoCardContent(video, openChannel, onLongClick)
        } else if (layout == com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_GRID) {
            Column {
                Box(
                    modifier = Modifier
                        .padding(start = frameGap, top = frameGap, end = frameGap)
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(frameShape)
                ) {
                    VideoThumbnail(video = video, modifier = Modifier.fillMaxSize())
                    com.ivor.ivormusic.ui.components.NowPlayingMark(
                        video.videoId,
                        Modifier.fillMaxSize(),
                        barSize = 28.dp,
                        video = true,
                    )
                    VideoThumbnailBadge(
                        video = video,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    )
                }
                Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = com.ivor.ivormusic.ui.components.nowPlayingTitleColor(
                            video.videoId,
                            textColor,
                            video = true,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(video.channelName, video.viewCount).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .then(if (openChannel != null) Modifier.clickable(onClick = openChannel) else Modifier)
                    )
                }
            }
        } else {
            Column {
                // Rested on with previews turned on, this card plays where it
                // sits. The fraction is written into a float state nothing
                // reads during composition - only the claim's polling lambda -
                // so scrolling moves the number without recomposing every card
                // on screen every frame.
                val preview = LocalInlinePreview.current
                val visibleFraction = remember(video.videoId) { mutableFloatStateOf(0f) }
                // Non-null only while this card is the one previewing. Keeping
                // the claim in one nullable val means every gate below is a
                // plain null check the compiler can smart-cast, instead of a
                // boolean that leaves `preview` nullable inside the branch.
                val activePreview = preview?.takeIf { it.previewingId == video.videoId }

                // Thumbnail with duration overlay
                Box(
                    modifier = Modifier
                        .padding(start = frameGap, top = frameGap, end = frameGap)
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(frameShape)
                        .then(
                            if (preview == null) Modifier
                            else Modifier.onGloballyPositioned {
                                visibleFraction.floatValue = it.visibleVerticalFraction()
                            }
                        )
                ) {
                    if (preview != null) {
                        InlinePreviewClaim(video = video) { visibleFraction.floatValue }
                    }

                    VideoThumbnail(
                        video = video,
                        modifier = Modifier.fillMaxSize()
                    )
                    com.ivor.ivormusic.ui.components.NowPlayingMark(
                        video.videoId,
                        Modifier.fillMaxSize(),
                        barSize = 36.dp,
                        video = true,
                    )

                    // Drawn over the thumbnail rather than in place of it, and
                    // faded in only once a frame has actually arrived, so the
                    // card never shows a black hole where the picture was while
                    // the stream starts.
                    //
                    // **Faded, not conditionally composed.** [scar] Wrapping
                    // this in an AnimatedVisibility keyed on isRendering was a
                    // deadlock and the reason previews did nothing at all: the
                    // surface only existed once a frame had rendered, and a
                    // frame can only render into a surface. The player had
                    // nowhere to draw, onRenderedFirstFrame never fired, and
                    // the condition guarding the surface stayed false forever.
                    if (activePreview != null) {
                        val previewAlpha by animateFloatAsState(
                            targetValue = if (activePreview.isRendering) 1f else 0f,
                            label = "previewAlpha"
                        )
                        InlinePreviewSurface(
                            controller = activePreview,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = previewAlpha }
                        )
                    }

                    // Skipped entirely when the duration is unknown, rather
                    // than drawn as "0:00".
                    VideoThumbnailBadge(
                        video = video,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    )

                    // How far the preview has got, on the card itself. Drawn
                    // only while previewing, so a card at rest is exactly the
                    // card it was before this feature existed.
                    if (activePreview != null && activePreview.isRendering) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { activePreview.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.BottomCenter),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }

                    // Previews start silent so they never fight music playing
                    // underneath; one tap here makes this card audible, another
                    // silences it again. Fixed black scrim like the duration
                    // badge, so it reads in either theme. The button consumes
                    // the tap, so the card itself does not open.
                    if (activePreview != null && activePreview.isRendering) {
                        androidx.compose.material3.IconButton(
                            onClick = { activePreview.setPreviewMuted(!activePreview.isMuted) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(36.dp),
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = if (activePreview.isMuted) {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = stringResource(
                                    if (activePreview.isMuted) R.string.cd_volume_unmute
                                    else R.string.cd_volume_mute
                                ),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            
                // Video info
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 10.dp, end = 4.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Channel avatar
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .then(
                                if (openChannel != null) {
                                    Modifier.clickable(
                                        onClickLabel = "Open ${video.channelName} channel",
                                        onClick = openChannel
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!video.channelIconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = video.channelIconUrl,
                                    contentDescription = "${video.channelName} channel",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = video.channelName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                
                    Column(modifier = Modifier.weight(1f).padding(top = 2.dp)) {
                        // Video title
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = com.ivor.ivormusic.ui.components.nowPlayingTitleColor(
                                video.videoId,
                                textColor,
                                video = true,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    
                        Spacer(modifier = Modifier.height(4.dp))
                    
                        // The channel on its own line, so a long name never
                        // pushes the views and date off the end.
                        if (video.channelName.isNotBlank()) Text(
                            text = video.channelName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metadata = listOfNotNull(video.viewCount, video.uploadedDate)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                        if (metadata.isNotEmpty()) Text(
                            text = metadata,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // What a long press opens, where it can be seen.
                    if (onLongClick != null) IconButton(onClick = onLongClick) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = secondaryTextColor
                        )
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }
                }
            }
        }
    }
}
