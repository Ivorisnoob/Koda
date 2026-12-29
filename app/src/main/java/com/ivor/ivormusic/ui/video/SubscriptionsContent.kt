package com.ivor.ivormusic.ui.video
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.ivor.ivormusic.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import com.ivor.ivormusic.data.caughtUpWith
import com.ivor.ivormusic.data.personKey
import androidx.compose.runtime.mutableIntStateOf
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.settings.SettingsCard
import com.ivor.ivormusic.ui.settings.SettingsChipsRow
import com.ivor.ivormusic.ui.settings.SettingsToggleRow
import kotlinx.coroutines.flow.collectLatest
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.SubscribedChannel
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.ui.components.ChannelRowSkeleton
import com.ivor.ivormusic.ui.components.ExpressivePullToRefresh
import com.ivor.ivormusic.ui.components.PredictiveBackStack
import com.ivor.ivormusic.ui.components.SEARCH_FIELD_MIN_ITEMS
import com.ivor.ivormusic.ui.components.SearchEmptyState
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.ui.components.SkeletonList
import com.ivor.ivormusic.ui.components.VideoCardSkeleton
import com.ivor.ivormusic.data.SubscriptionPostsIssue
import com.ivor.ivormusic.ui.home.HomeViewModel
import com.ivor.ivormusic.util.MatchField
import com.ivor.ivormusic.util.fuzzyScore
import kotlinx.coroutines.launch

private enum class SubscriptionFeedPeriod(val label: String, val ageMs: Long?) {
    ALL("Any time", null),
    TODAY("Today", 24L * 60L * 60L * 1000L),
    THIS_WEEK("This week", 7L * 24L * 60L * 60L * 1000L)
}

private enum class SubscriptionFeedOrder(val label: String) {
    NEWEST("Newest first"),
    OLDEST("Oldest first")
}

/**
 * The feed in [order]. Each video's time is read once, against one clock
 * reading: a comparator that re-parsed "2 days ago" against a fresh clock on
 * every comparison gave equal phrases different times from one comparison to
 * the next, and the order came out different on every pass. Equal times keep
 * the order they arrived in (the source's own newest-first order), and Oldest
 * is exactly Newest reversed, so a tie is not newest first inside an
 * oldest-first list. Videos with no readable time stay at the bottom in both.
 */
private fun sortFeedByTime(
    videos: List<VideoItem>,
    order: SubscriptionFeedOrder,
    now: Long
): List<VideoItem> {
    val (dated, undated) = videos
        .mapIndexed { index, video ->
            Triple(video, index, video.publishedAtMs ?: VideoItem.parseRelativeTime(video.uploadedDate, now))
        }
        .partition { it.third != null }
    val newestFirst = dated
        .sortedWith(compareByDescending<Triple<VideoItem, Int, Long?>> { it.third }.thenBy { it.second })
        .map { it.first }
    val ordered = if (order == SubscriptionFeedOrder.NEWEST) newestFirst else newestFirst.asReversed()
    return ordered + undated.map { it.first }
}

/**
 * Subscriptions tab for Video Mode. Default view is the subscriptions feed
 * (latest uploads across all subscribed channels) topped by a horizontal
 * rail of channel avatars. The rail is a feed filter: tapping a creator shows
 * only their uploads, while the leading All item clears the selection.
 *
 * The feed no longer implies a Google account. Channels followed on this
 * device sit in the same list as the account's, so the sign-in wall only
 * appears when there is genuinely nothing to show - and even then it offers
 * importing a list as an equal alternative to signing in, because for
 * somebody arriving from NewPipe or PipePipe it is the better one.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun SubscriptionsContent(
    viewModel: HomeViewModel,
    onVideoClick: (VideoItem) -> Unit,
    onEnqueueVideo: ((VideoItem, Boolean) -> Unit)? = null,
    onLoginClick: () -> Unit,
    /** Open a creator's page: from a channel row, or from the long-press sheet. */
    onOpenChannel: ((String) -> Unit)? = null,
    contentPadding: PaddingValues,
    onManageSubscriptions: () -> Unit = {},
    /**
     * Hoisted by HomeScreen for the tab's root feed only. The channel list
     * keeps its own state: it is reached deliberately and popped with Back, so
     * the tab button scrolling the feed underneath it would act on a list the
     * user cannot see.
     */
    feedListState: LazyListState = rememberLazyListState(),
    /** Offered while there is no internet: what is on the phone still plays. */
    onDownloadsClick: (() -> Unit)? = null
) {
    val isOnline by viewModel.isOnline.collectAsState()
    val feed by viewModel.subscriptionFeed.collectAsState()
    val isFeedLoading by viewModel.isSubscriptionFeedLoading.collectAsState()
    val feedProgress by viewModel.subscriptionFeedProgress.collectAsState()
    val feedError by viewModel.subscriptionFeedError.collectAsState()
    val feedUpdatedAt by viewModel.subscriptionFeedUpdatedAt.collectAsState()
    val listLayout = com.ivor.ivormusic.ui.video.LocalVideoListLayout.current
    val videoGridColumns = com.ivor.ivormusic.ui.video.rememberVideoGridColumns()
    val selectedChannelFeed by viewModel.selectedChannelFeed.collectAsState()
    val isSelectedChannelFeedLoading by viewModel.isSelectedChannelFeedLoading.collectAsState()
    val selectedChannelFeedError by viewModel.selectedChannelFeedError.collectAsState()
    val channels by viewModel.subscribedChannels.collectAsState()
    val bellWrites by viewModel.bellWrites.collectAsState()
    val isChannelsLoading by viewModel.isSubscriptionsLoading.collectAsState()
    val isYouTubeConnected by viewModel.isYouTubeConnected.collectAsState()
    val localSubscriptions by viewModel.localSubscriptions.collectAsState()
    val groups by viewModel.subscriptionGroups.collectAsState()
    val selectedGroupId by viewModel.selectedGroupId.collectAsState()
    val backgroundColor = MaterialTheme.colorScheme.background

    val context = androidx.compose.ui.platform.LocalContext.current

    var selectedChannelId by rememberSaveable { mutableStateOf<String?>(null) }
    // Persisted rather than remembered. rememberSaveable survives rotation and
    // process death, but this tab lives inside Home's AnimatedContent: leaving
    // the tab disposes it and takes the saved state with it, so the feed came
    // back on "Any time" every single time. Matched by name rather than
    // ordinal, so a period removed in a later version falls back to the
    // default instead of throwing.
    val themePreferences = remember(context) {
        com.ivor.ivormusic.data.ThemePreferences(context)
    }
    val feedPeriodName by themePreferences.subscriptionFeedPeriod.collectAsState()
    val feedOrderName by themePreferences.subscriptionFeedOrder.collectAsState()
    val hideWatched by themePreferences.hideWatchedInFeed.collectAsState()
    val feedOptions by themePreferences.videoFeed.collectAsState()
    val watchHistoryRepository = remember(context) {
        com.ivor.ivormusic.data.VideoHistoryRepository(context)
    }
    val watchHistory by watchHistoryRepository.history.collectAsState()
    val watchedIds = remember(watchHistory) { watchHistory.map { it.videoId }.toSet() }
    val feedPeriod = remember(feedPeriodName) {
        SubscriptionFeedPeriod.entries.firstOrNull { it.name == feedPeriodName } ?: SubscriptionFeedPeriod.ALL
    }
    val feedOrder = remember(feedOrderName) {
        SubscriptionFeedOrder.entries.firstOrNull { it.name == feedOrderName } ?: SubscriptionFeedOrder.NEWEST
    }
    var showOptions by remember { mutableStateOf(false) }
    val personColours by themePreferences.playerArtworkColors.collectAsState()

    val visibleFeed = remember(
        feed,
        selectedChannelFeed,
        channels,
        selectedChannelId,
        feedPeriod,
        feedOrder,
        hideWatched,
        watchedIds,
        feedOptions.showLive,
        feedOptions.hideRestricted
    ) {
        val selectedChannel = channels.firstOrNull { it.channelId == selectedChannelId }
        val sourceFeed = if (selectedChannel == null) feed else selectedChannelFeed
        val now = System.currentTimeMillis()
        sourceFeed.asSequence()
            .filter { video ->
                feedPeriod.ageMs == null ||
                    (video.publishedAtMs ?: VideoItem.parseRelativeTime(video.uploadedDate, now))
                        ?.let { now - it <= feedPeriod.ageMs } == true
            }
            // A filter over the fetched list rather than a write into it, the
            // same shape the dismissal store uses: marking something unwatched
            // has to put it back on the next frame, not on the next refresh.
            .filter { video -> !hideWatched || video.videoId !in watchedIds }
            // The Video feed setting. Not while one creator is selected: that
            // view is everything from one channel, live included.
            .filter { video -> feedOptions.showLive || selectedChannel != null || !video.isLive }
            .filter { video -> !feedOptions.hideRestricted || video.access == null }
            .toList()
            .let { sortFeedByTime(it, feedOrder, now) }
    }

    // What is new since this person last got to the end. The mark is held for as
    // long as the page is up, so the cards do not vanish the moment they are
    // counted as seen; a pull to refresh, or the next visit, starts from the new one.
    val catchUpStore = remember(context) { com.ivor.ivormusic.data.SubscriptionCatchUpStore(context) }
    var catchUpMark by rememberSaveable(stateSaver = CatchUpMarkSaver) { mutableStateOf(catchUpStore.load()) }
    // As it was on arrival: a video watched just now keeps its place on the page.
    val watchedOnArrival = remember { watchedIds }
    val showsNew = selectedChannelId == null && feedOrder == SubscriptionFeedOrder.NEWEST
    val catchUp = remember(visibleFeed, catchUpMark, showsNew) {
        if (!showsNew) null
        else com.ivor.ivormusic.data.splitAtCatchUp(
            visibleFeed, catchUpMark, watchedOnArrival, System.currentTimeMillis()
        )
    }
    // Kept while one person is open, so the counts on the faces do not blink
    // off and the row does not move under the finger.
    val lastNewByPerson = remember { arrayOf(emptyMap<String, Int>()) }
    val newByPerson = remember(catchUp) {
        if (catchUp != null) lastNewByPerson[0] = buildMap {
            catchUp.people.forEach { person ->
                put(person.key, person.videos.size)
                put(person.videos.first().channelName.trim().lowercase(), person.videos.size)
            }
        }
        lastNewByPerson[0]
    }
    // A card each only for the people watched most. Somebody following hundreds
    // has a hundred with something new, and an end that far down is no end; the
    // rest are short rows. Counted once on arrival, so watching one video does
    // not reshuffle the page. No history yet: whoever is newest.
    val watchesOnArrival = remember {
        val here = watchHistory.groupingBy { it.personKey() }.eachCount()
        val account = viewModel.channelWatchCounts.value
        (here.keys + account.keys).associateWith { maxOf(here[it] ?: 0, account[it] ?: 0) }
    }
    val cardPeople = remember(catchUp) {
        val people = catchUp?.people.orEmpty()
        if (people.size <= PEOPLE_CARDS + 2) people
        else {
            val most = people.sortedByDescending { watchesOnArrival[it.key] ?: 0 }.take(PEOPLE_CARDS)
                .mapTo(HashSet()) { it.key }
            people.filter { it.key in most }
        }
    }
    val everyoneElse = remember(catchUp, cardPeople) {
        val carded = cardPeople.mapTo(HashSet()) { it.key }
        val ids = catchUp?.people.orEmpty().filter { it.key !in carded }
            .flatMapTo(HashSet()) { person -> person.videos.map { it.videoId } }
        // From the feed rather than from the people, so they stay newest first.
        visibleFeed.filter { it.videoId in ids }
    }
    val olderGroups = remember(catchUp) { groupByDay(catchUp?.older.orEmpty(), System.currentTimeMillis()) }
    val peopleColumns = com.ivor.ivormusic.ui.theme.currentWindowLayout().let { window ->
        if (window.usesNavigationRail) window.columns(window.width - 80.dp, minCell = 380.dp, max = 3) else 1
    }
    val currentFeed by rememberUpdatedState(feed)
    // Only the whole list counts: getting through one group or one day of it
    // says nothing about the rest.
    val countsAsAll = selectedGroupId == null && feedPeriod == SubscriptionFeedPeriod.ALL
    fun markCaughtUp() {
        val now = System.currentTimeMillis()
        catchUpStore.save(
            catchUpStore.load(now).caughtUpWith(sortFeedByTime(currentFeed, SubscriptionFeedOrder.NEWEST, now), now)
        )
    }
    LaunchedEffect(feedListState, countsAsAll) {
        if (!countsAsAll) return@LaunchedEffect
        snapshotFlow { feedListState.layoutInfo.visibleItemsInfo.any { it.key == CAUGHT_UP_KEY } }
            .collectLatest { atEnd ->
                if (atEnd) {
                    // Long enough to have been looked at, not flung past.
                    kotlinx.coroutines.delay(1_500)
                    markCaughtUp()
                }
            }
    }

    // Back online with nothing new on the page: it fills in by itself.
    var wasOffline by remember { mutableStateOf(!isOnline) }
    LaunchedEffect(isOnline) {
        if (isOnline && wasOffline) {
            viewModel.loadSubscriptionFeed(force = true)
            viewModel.loadSubscriptions(force = true)
            channels.firstOrNull { it.channelId == selectedChannelId }?.let(viewModel::loadSelectedChannelFeed)
        }
        wasOffline = !isOnline
    }

    // Endless feed: ask for the account feed's next page when the last
    // visible row is within five of the end, as Home does. Not while one
    // creator is selected (that list is theirs, not the feed), not in
    // oldest-first order (the end of the list is then the newest video, and
    // older pages would land above it), and not once everything loaded is
    // already older than the period filter: every further page would be
    // filtered away, leaving the trigger standing and the paging running
    // to the end of the account's history for nothing.
    val isFeedLoadingMore by viewModel.isSubscriptionFeedLoadingMore.collectAsState()
    val canPageFeed = remember(feed, selectedChannelId, feedPeriod, feedOrder) {
        val now = System.currentTimeMillis()
        val periodMs = feedPeriod.ageMs
        selectedChannelId == null && feed.isNotEmpty() &&
            feedOrder == SubscriptionFeedOrder.NEWEST &&
            (periodMs == null || feed.all { video ->
                (video.publishedAtMs ?: VideoItem.parseRelativeTime(video.uploadedDate, now))
                    ?.let { now - it <= periodMs } == true
            })
    }
    val currentCanPageFeed by rememberUpdatedState(canPageFeed)
    LaunchedEffect(feedListState) {
        snapshotFlow {
            val info = feedListState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.collect { (lastVisible, totalCount) ->
            if (currentCanPageFeed && totalCount > 0 && lastVisible >= totalCount - 5) {
                viewModel.loadMoreSubscriptionFeed()
            }
        }
    }

    // The account feed comes in pages, and a count of the first one is not the
    // count: "92 new" turned into 189 on the way down. So pages are asked for
    // until the list goes back past the last visit, up to a sane number.
    val countUnfinished = catchUp?.reachedOlder == false && canPageFeed && isOnline && !isFeedLoading
    var countPages by remember(feedUpdatedAt, selectedGroupId) { mutableIntStateOf(0) }
    LaunchedEffect(countUnfinished, feed.size) {
        if (countUnfinished && countPages < COUNT_PAGES) {
            countPages++
            viewModel.loadMoreSubscriptionFeed()
        }
    }

    // Community posts from followed channels live in their own Posts view
    // rather than between the uploads: scattered in a shuffled order they had
    // no sense of time, and a dedicated list can be newest first. With one
    // creator selected the view is that creator's own Posts tab.
    val showPostsTab by viewModel.subscriptionPostsTab.collectAsState()
    val subscriptionPosts by viewModel.subscriptionPosts.collectAsState()
    val isFeedPostsLoading by viewModel.isFeedPostsLoading.collectAsState()
    val feedPostsExhausted by viewModel.feedPostsExhausted.collectAsState()
    val feedPostsPaused by viewModel.feedPostsPaused.collectAsState()
    val subscriptionPostsIssue by viewModel.subscriptionPostsIssue.collectAsState()
    val selectedChannelPostsFailed by viewModel.selectedChannelPostsFailed.collectAsState()
    val selectedChannelPosts by viewModel.selectedChannelPosts.collectAsState()
    val isSelectedChannelPostsLoading by viewModel.isSelectedChannelPostsLoading.collectAsState()
    val postPhotoViewer = remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    FeedPostOverlays(viewModel, postPhotoViewer, onOpenChannel)
    val shownPosts = if (selectedChannelId != null) selectedChannelPosts else subscriptionPosts
    val shownPostsLoading = if (selectedChannelId != null) {
        isSelectedChannelPostsLoading
    } else {
        isFeedPostsLoading
    }
    // Set once this view has asked for its posts, so the first frame shows the
    // skeleton rather than flashing the empty state before the request starts.
    var postsAsked by remember(showPostsTab, selectedChannelId) { mutableStateOf(false) }
    val nearListEnd by remember(feedListState) {
        derivedStateOf {
            val info = feedListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - SUBS_POSTS_LOOKAHEAD
        }
    }
    LaunchedEffect(
        showPostsTab,
        selectedChannelId,
        nearListEnd,
        subscriptionPosts.size,
        isFeedPostsLoading,
        feedPostsExhausted,
        feedPostsPaused,
        subscriptionPostsIssue
    ) {
        if (!showPostsTab) return@LaunchedEffect
        val channelId = selectedChannelId
        if (channelId != null) {
            viewModel.loadSelectedChannelPosts(channelId)
        } else if (!isFeedPostsLoading && !feedPostsExhausted && !feedPostsPaused &&
            (nearListEnd || subscriptionPosts.isEmpty())
        ) {
            // Asked a page at a time as the list nears its end. Posts from
            // channels asked later slot in by date, so the list is newest
            // first across every channel asked so far.
            viewModel.ensureSubscriptionPosts(subscriptionPosts.size + SUBS_POSTS_PAGE)
        }
        postsAsked = true
    }
    val postsScope = rememberCoroutineScope()
    val onSeenEverything: (() -> Unit)? = if (countsAsAll && (catchUp?.newCount ?: 0) > 0) {
        {
            markCaughtUp()
            catchUpMark = catchUpStore.load()
            showOptions = false
            postsScope.launch { feedListState.scrollToItem(0) }
        }
    } else null
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()

    LaunchedEffect(channels, selectedChannelId) {
        if (selectedChannelId != null && channels.none { it.channelId == selectedChannelId }) {
            selectedChannelId = null
        }
    }

    val locallyFollowedIds = remember(localSubscriptions) {
        localSubscriptions.map { it.channelId }.toSet()
    }

    // Persist the rail preference independently of this tab's composition.
    val railPreferences = remember(context) { context.getSharedPreferences("subscription_channel_rail", 0) }
    var channelSort by remember(railPreferences) {
        mutableStateOf(railPreferences.getString("sort_mode", "RECENT") ?: "RECENT")
    }
    val channelWatchCounts by viewModel.channelWatchCounts.collectAsState()
    val pinnedChannelPositions = remember(context) {
        androidx.compose.runtime.mutableStateMapOf<String, Int>().apply {
            runCatching {
                val json = org.json.JSONObject(railPreferences.getString("pinned_positions", "{}") ?: "{}")
                val keys = json.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val position = json.optInt(key, 0)
                    if (position > 0) put(key, position)
                }
            }
        }
    }
    var channelToPosition by remember { mutableStateOf<SubscribedChannel?>(null) }
    var channelPositionInput by rememberSaveable { mutableStateOf("1") }
    val recentlyUploadingChannels = remember(channels, feed, channelSort, channelWatchCounts, pinnedChannelPositions.toMap()) {
        val newestUploadById = mutableMapOf<String, Long>()
        val newestUploadByName = mutableMapOf<String, Long>()
        val now = System.currentTimeMillis()
        feed.forEachIndexed { index, video ->
            val uploadedAt = video.publishedAtMs
                ?: VideoItem.parseRelativeTime(video.uploadedDate, now)
                ?: (now - index)
            video.channelId?.takeIf { it.isNotBlank() }?.let { id ->
                newestUploadById[id] = maxOf(newestUploadById[id] ?: Long.MIN_VALUE, uploadedAt)
            }
            val normalizedName = video.channelName.trim().lowercase()
            if (normalizedName.isNotEmpty()) {
                newestUploadByName[normalizedName] = maxOf(
                    newestUploadByName[normalizedName] ?: Long.MIN_VALUE, uploadedAt
                )
            }
        }
        val byRecent = compareByDescending<SubscribedChannel> { channel ->
            newestUploadById[channel.channelId]
                ?: newestUploadByName[channel.name.trim().lowercase()]
                ?: Long.MIN_VALUE
        }.thenBy { it.name.lowercase() }
        val sortedAll = when (channelSort) {
            "MOST_WATCHED" -> channels.sortedWith(
                compareByDescending<SubscribedChannel> {
                    channelWatchCounts[it.channelId] ?: channelWatchCounts["name:" + it.name.trim().lowercase()] ?: 0
                }.thenBy { it.name.lowercase() }
            )
            "NAME" -> channels.sortedBy { it.name.lowercase() }
            "OLDEST" -> channels.sortedWith(
                compareBy<SubscribedChannel> { channel ->
                    newestUploadById[channel.channelId]
                        ?: newestUploadByName[channel.name.trim().lowercase()]
                        ?: Long.MIN_VALUE
                }.thenBy { it.name.lowercase() }
            )
            // Official keeps YouTube's source subscription order. Recent is
            // explicitly ranked by the newest upload found in the loaded feed.
            "OFFICIAL" -> channels
            "RECENT" -> channels.sortedWith(byRecent)
            else -> channels.sortedWith(byRecent)
        }
        // Fixed channels occupy absolute 1-based positions; the selected sort
        // fills all remaining slots.
        val ordered = MutableList<SubscribedChannel?>(channels.size) { null }
        val channelById = channels.associateBy { it.channelId }
        pinnedChannelPositions.entries
            .mapNotNull { (id, position) -> channelById[id]?.let { it to position } }
            .sortedWith(compareBy<Pair<SubscribedChannel, Int>> { it.second }.thenBy { it.first.name.lowercase() })
            .forEach { (channel, requestedPosition) ->
                if (ordered.isNotEmpty()) {
                    val target = (requestedPosition - 1).coerceIn(0, ordered.lastIndex)
                    var slot = target
                    while (slot < ordered.size && ordered[slot] != null) slot++
                    if (slot >= ordered.size) {
                        slot = target
                        while (slot >= 0 && ordered[slot] != null) slot--
                    }
                    if (slot >= 0) ordered[slot] = channel
                }
            }
        val fixedIds = pinnedChannelPositions.keys
        val remaining = sortedAll.filter { it.channelId !in fixedIds }.iterator()
        ordered.indices.forEach { index -> if (ordered[index] == null && remaining.hasNext()) ordered[index] = remaining.next() }
        ordered.filterNotNull()
    }

    // Confirmation before dropping a channel, because the gesture that opens
    // it (a long-press on an avatar) is easy to trigger by accident while
    // scrolling the rail.
    var channelToUnfollow by remember { mutableStateOf<SubscribedChannel?>(null) }

    // Options sheet (long-press on a video card), mirroring the video home feed
    // so a long-press means the same thing wherever a video card appears.
    var saveTargetVideo by remember { mutableStateOf<VideoItem?>(null) }

    fun onVideoLongPress(video: VideoItem) {
        saveTargetVideo = video
    }

    // Internal navigation: feed -> channel list. A channel itself is no longer
    // a drill-in here: it is the full channel screen, on its own route, which
    // is what makes tapping an avatar in this rail land in the same place as
    // tapping a creator's name in the player or in search.
    // Saveable for the same reason the tab index is: opening a channel from
    // this list navigates away, and coming back to the feed instead of to the
    // list you were reading is a step the user did not ask for.
    var showChannelList by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(false)
    }

    /**
     * Filter over the channel list. Held out here rather than inside the branch,
     * and saveable, so it survives opening a channel: coming back to a list that
     * had silently reset itself is the worse of the two behaviours, and
     * comparing two channels is exactly what the filter was opened for.
     */
    var channelQuery by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf("")
    }
    val focusManager = LocalFocusManager.current

    // Name first, @handle second - both sources carry a handle, so typing one
    // finds account and device-local channels alike. Ranked by score while a
    // query is running; the underlying list is already alphabetical without one.
    val matchedChannels = remember(channels, channelQuery) {
        if (channelQuery.isBlank()) {
            channels
        } else {
            channels
                .mapNotNull { channel ->
                    fuzzyScore(
                        channelQuery,
                        MatchField(channel.name, weight = 3),
                        MatchField(channel.handle.orEmpty(), weight = 2)
                    )?.let { channel to it }
                }
                .sortedByDescending { it.second }
                .map { it.first }
        }
    }

    // Until the first request is out, an empty list means "not asked yet" and
    // the page must not flash that there is nothing here.
    var feedAsked by remember { mutableStateOf(false) }

    // Re-runs when the account connects or the local list changes size, so
    // subscribing to a first channel while signed out fills the tab straight
    // away instead of leaving the empty state up until a manual refresh. The
    // ViewModel also warms this before the tab is composed; this non-forced
    // call simply covers account connection without duplicating an in-flight
    // local refresh.
    LaunchedEffect(isYouTubeConnected, localSubscriptions.size) {
        viewModel.loadSubscriptionFeed()
        viewModel.loadSubscriptions()
        feedAsked = true
    }

    // Back unwinds: a running query, then the channel list. The query step is
    // deliberately not previewed - nothing leaves the screen for it, the list
    // simply widens again.
    val subscriptionsBack = {
        when {
            channelQuery.isNotBlank() -> channelQuery = ""
            else -> showChannelList = false
        }
    }
    // With one person open, Back goes to everyone rather than out of the tab.
    androidx.activity.compose.BackHandler(enabled = selectedChannelId != null && !showChannelList) {
        selectedChannelId = null
        viewModel.clearSelectedChannelFeed()
    }
    val subscriptionsChildOpen = showChannelList
    val subscriptionsPreviewable = showChannelList && channelQuery.isBlank()

    var facesArrive by rememberSaveable { mutableStateOf(true) }
    val channelsByKey = remember(channels) {
        channels.associateBy { it.name.trim().lowercase() } + channels.associateBy { it.channelId }
    }

    // Nothing followed anywhere is the only case that still blocks the tab -
    // and it offers importing as well as signing in.
    if (!isYouTubeConnected && localSubscriptions.isEmpty()) {
        SubscriptionsEmptyWall(
            onLoginClick = onLoginClick,
            onImportClick = onManageSubscriptions,
            contentPadding = contentPadding,
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .windowInsetsPadding(WindowInsets.statusBars)
        )
        return
    }

    // Declared outside the `when` below so the sheets survive a drill-in or
    // back-out while one is open.
    saveTargetVideo?.let { video ->
        VideoOptionsSheetHost(
            video = video,
            viewModel = viewModel,
            onDismiss = { saveTargetVideo = null },
            onEnqueue = onEnqueueVideo?.let { enqueue -> { next -> enqueue(video, next) } },
            // No channel block offered here: hiding a channel the user
            // deliberately follows, from the feed that exists to show it, is a
            // contradiction. Unfollowing is the tool for that, and it is one
            // tap away in the same tab.
            allowBlockChannel = false,
            onOpenChannel = onOpenChannel
        )
    }

    if (showOptions) {
        SubscriptionsOptionsSheet(
            period = feedPeriod,
            onPeriod = { themePreferences.setSubscriptionFeedPeriod(it.name) },
            order = feedOrder,
            onOrder = { themePreferences.setSubscriptionFeedOrder(it.name) },
            hideWatched = hideWatched,
            onHideWatched = themePreferences::setHideWatchedInFeed,
            peopleOrder = channelSort,
            onPeopleOrder = { key ->
                channelSort = key
                railPreferences.edit().putString("sort_mode", key).apply()
                if (key == "MOST_WATCHED") viewModel.loadChannelWatchCounts()
            },
            onMarkSeen = onSeenEverything,
            onManage = {
                showOptions = false
                onManageSubscriptions()
            },
            onDismiss = { showOptions = false }
        )
    }

    channelToPosition?.let { channel ->
        AlertDialog(
            onDismissRequest = { channelToPosition = null },
            title = { Text(stringResource(R.string.sm_pin_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.sm_pin_body, channel.name))
                    OutlinedTextField(
                        value = channelPositionInput,
                        onValueChange = { value -> channelPositionInput = value.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.sm_pin_position_label, channels.size.coerceAtLeast(1))) },
                        singleLine = true
                    )
                    Text(stringResource(R.string.sm_pin_unpin_hint), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val position = channelPositionInput.toIntOrNull()
                    if (position != null && position in 1..channels.size.coerceAtLeast(1)) {
                        pinnedChannelPositions[channel.channelId] = position
                        val json = org.json.JSONObject()
                        pinnedChannelPositions.forEach { (id, value) -> json.put(id, value) }
                        railPreferences.edit().putString("pinned_positions", json.toString()).apply()
                    }
                    channelToPosition = null
                }) { Text(stringResource(R.string.sm_pin_confirm)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        pinnedChannelPositions.remove(channel.channelId)
                        val json = org.json.JSONObject()
                        pinnedChannelPositions.forEach { (id, value) -> json.put(id, value) }
                        railPreferences.edit().putString("pinned_positions", json.toString()).apply()
                        channelToPosition = null
                    }) { Text(stringResource(R.string.sm_unpin)) }
                    TextButton(onClick = { channelToPosition = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            }
        )
    }

    channelToUnfollow?.let { channel ->
        AlertDialog(
            onDismissRequest = { channelToUnfollow = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            title = { Text("Unfollow ${channel.name}?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.sc_unfollow_body)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.unsubscribeLocally(channel.channelId)
                    channelToUnfollow = null
                }) { Text(stringResource(R.string.unfollow)) }
            },
            dismissButton = {
                TextButton(onClick = { channelToUnfollow = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    PredictiveBackStack(
        childOpen = subscriptionsChildOpen,
        onBack = subscriptionsBack,
        previewable = subscriptionsPreviewable,
        background = {
            ExpressivePullToRefresh(
                // As above: the pull spinner covers refreshes over existing
                // videos, the skeleton covers the empty first load.
                isRefreshing = if (showPostsTab) {
                    // A refresh empties the posts, so the skeleton covers it.
                    false
                } else if (selectedChannelId != null) {
                    isSelectedChannelFeedLoading && selectedChannelFeed.isNotEmpty()
                } else {
                    isFeedLoading && feed.isNotEmpty()
                },
                onRefresh = {
                    val selected = channels.firstOrNull { it.channelId == selectedChannelId }
                    if (showPostsTab) {
                        if (selected != null) {
                            viewModel.loadSelectedChannelPosts(selected.channelId, force = true)
                        } else {
                            viewModel.refreshFeedPosts()
                        }
                    } else if (selected != null) {
                        viewModel.loadSelectedChannelFeed(selected)
                    } else {
                        catchUpMark = catchUpStore.load()
                        viewModel.refreshFeedPosts()
                        viewModel.loadSubscriptionFeed(force = true)
                        viewModel.loadSubscriptions(force = true)
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = feedListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val selectedChannel = channels.firstOrNull { it.channelId == selectedChannelId }
                    val firstLoad = feed.isEmpty() && isOnline &&
                        (isFeedLoading || (!feedAsked && feedError == null))
                    val newCount = catchUp?.newCount ?: 0

                    // Something went wrong, but there are still videos here: a
                    // line about it, never an error in their place.
                    val notice = when {
                        showPostsTab || feed.isEmpty() -> null
                        !isOnline -> R.string.subs_notice_offline
                        feedError == null -> null
                        com.ivor.ivormusic.data.YouTubeRateLimit.isHeld() -> R.string.subs_notice_busy
                        else -> R.string.subs_notice_failed
                    }

                    item(key = "headline") {
                        val takingLong = rememberTakingLong(firstLoad)
                        when {
                            showPostsTab -> SubscriptionsHeadline(
                                title = stringResource(R.string.sc_tab_posts),
                                subtitle = stringResource(R.string.subs_posts_sub)
                            )
                            firstLoad -> SubscriptionsHeadline(
                                title = stringResource(R.string.subs_checking),
                                subtitle = feedProgress?.takeIf { it.second > 0 && !takingLong }?.let { (done, total) ->
                                    stringResource(R.string.subs_checking_progress, done, total)
                                } ?: stringResource(if (takingLong) R.string.subs_checking_long else R.string.subs_checking_sub),
                                checking = true,
                                progress = feedProgress
                            )
                            selectedChannel != null -> SubscriptionsHeadline(
                                title = stringResource(R.string.settings_subscriptions),
                                subtitle = stringResource(
                                    if (isSelectedChannelFeedLoading) R.string.subs_getting_person
                                    else R.string.subs_only_person,
                                    selectedChannel.name
                                )
                            )
                            // Refreshing over videos already here: they stay,
                            // and the line under the title says what is going on.
                            isFeedLoading && feed.isNotEmpty() -> SubscriptionsHeadline(
                                title = if (newCount > 0) {
                                    pluralStringResource(R.plurals.subs_new_videos, newCount, newCount)
                                } else stringResource(R.string.settings_subscriptions),
                                subtitle = feedProgress?.takeIf { it.second > 0 }?.let { (done, total) ->
                                    stringResource(R.string.subs_checking_progress, done, total)
                                } ?: stringResource(R.string.subs_checking_more)
                            )
                            catchUp != null && newCount > 0 -> SubscriptionsHeadline(
                                title = pluralStringResource(R.plurals.subs_new_videos, newCount, newCount),
                                subtitle = if (countUnfinished && isFeedLoadingMore) {
                                    stringResource(R.string.subs_still_counting)
                                } else newFromText(catchUp.people.map { it.videos.first().channelName })
                            )
                            // Never claimed when the check did not go through.
                            notice == null && catchUp != null && visibleFeed.isNotEmpty() -> SubscriptionsHeadline(
                                title = stringResource(R.string.subs_caught_up),
                                subtitle = feedUpdatedAt?.let { at ->
                                    stringResource(R.string.subs_last_checked, relativeTime(at))
                                } ?: stringResource(R.string.subs_caught_up_sub)
                            )
                            else -> SubscriptionsHeadline(
                                title = stringResource(R.string.settings_subscriptions),
                                subtitle = subscriptionsSubtitle(
                                    channelCount = channels.size,
                                    localCount = localSubscriptions.size,
                                    isConnected = isYouTubeConnected
                                )
                            )
                        }
                    }

                    if (notice != null) item(key = "notice") {
                        SubscriptionsNotice(
                            text = feedUpdatedAt?.takeIf { notice != R.string.subs_notice_busy }?.let { at ->
                                stringResource(notice) + " " + stringResource(R.string.subs_notice_from, relativeTime(at))
                            } ?: stringResource(notice),
                            offline = !isOnline,
                            // Offline it comes back by itself, and while YouTube
                            // is refusing, asking again would only be refused.
                            onRetry = if (notice == R.string.subs_notice_failed) {
                                { viewModel.loadSubscriptionFeed(force = true) }
                            } else null
                        )
                    }

                    if (channels.isNotEmpty()) {
                        item(key = "people") {
                            PeopleRow(
                                channels = recentlyUploadingChannels,
                                newCount = {
                                    newByPerson[it.channelId] ?: newByPerson[it.name.trim().lowercase()] ?: 0
                                },
                                selectedId = selectedChannelId,
                                onSelect = { channel ->
                                    haptics.subtle()
                                    if (selectedChannelId == channel.channelId) {
                                        selectedChannelId = null
                                        viewModel.clearSelectedChannelFeed()
                                    } else {
                                        selectedChannelId = channel.channelId
                                        viewModel.loadSelectedChannelFeed(channel)
                                    }
                                },
                                onLongPress = { channel ->
                                    channelPositionInput = (pinnedChannelPositions[channel.channelId]
                                        ?: (recentlyUploadingChannels.indexOfFirst { it.channelId == channel.channelId } + 1).coerceAtLeast(1)).toString()
                                    channelToPosition = channel
                                },
                                onSeeAll = { showChannelList = true },
                                arrive = facesArrive
                            )
                            LaunchedEffect(Unit) { facesArrive = false }
                        }
                        if (selectedChannel != null) item(key = "person") {
                            PersonColours(selectedChannel.avatarUrl, personColours) {
                                PersonStage(
                                    channel = selectedChannel,
                                    onOpenChannel = onOpenChannel?.let { open -> { open(selectedChannel.channelId) } },
                                    onEveryone = {
                                        selectedChannelId = null
                                        viewModel.clearSelectedChannelFeed()
                                    }
                                )
                            }
                        }
                    }

                    // Videos or Posts, and the one button for everything else
                    // that used to stand here as chips.
                    item(key = "feed-kind") {
                        SubscriptionsKindSwitch(
                            showPosts = showPostsTab,
                            onSelect = { posts ->
                                if (posts != showPostsTab) {
                                    haptics.subtle()
                                    viewModel.setSubscriptionPostsTab(posts)
                                    // A switch made with the row scrolled off
                                    // starts the other list at its top.
                                    if (feedListState.layoutInfo.visibleItemsInfo.none { it.key == "feed-kind" }) {
                                        postsScope.launch { feedListState.scrollToItem(0) }
                                    }
                                }
                            },
                            trailing = {
                                val changed = feedPeriod != SubscriptionFeedPeriod.ALL || hideWatched ||
                                    feedOrder != SubscriptionFeedOrder.NEWEST
                                val scheme = MaterialTheme.colorScheme
                                Button(
                                    onClick = { showOptions = true },
                                    modifier = Modifier.height(40.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (changed) scheme.primary else scheme.secondaryContainer,
                                        contentColor = if (changed) scheme.onPrimary else scheme.onSecondaryContainer
                                    )
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.subs_options_button), maxLines = 1)
                                }
                            }
                        )
                    }

                    // Only shown once groups exist, so somebody who has never
                    // made one never sees a row that does nothing.
                    if (groups.isNotEmpty()) {
                        item(key = "group-filter") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "group-all") {
                                    FilterChip(
                                        selected = selectedGroupId == null,
                                        onClick = { viewModel.selectSubscriptionGroup(null) },
                                        label = { Text(stringResource(R.string.filter_all)) },
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                                items(groups, key = { it.id }) { group ->
                                    FilterChip(
                                        selected = selectedGroupId == group.id,
                                        onClick = {
                                            viewModel.selectSubscriptionGroup(
                                                if (selectedGroupId == group.id) null else group.id
                                            )
                                        },
                                        label = { Text(group.name) },
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (showPostsTab) {
                        val selectedName = channels.firstOrNull { it.channelId == selectedChannelId }?.name
                        if (shownPosts.isEmpty() && (shownPostsLoading || !postsAsked)) {
                            item(key = "posts-loading") {
                                SkeletonList(
                                    count = 3,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) { alpha -> VideoCardSkeleton(alpha = alpha) }
                            }
                        } else if (shownPosts.isEmpty() && !isOnline) {
                            item(key = "posts-offline") { OfflineMessage(onDownloadsClick) }
                        } else if (shownPosts.isEmpty()) {
                            item(key = "posts-empty") {
                                PostsEmptyState(
                                    channelName = selectedName,
                                    hasChannels = channels.isNotEmpty(),
                                    issue = when {
                                        selectedChannelId == null -> subscriptionPostsIssue
                                        selectedChannelPostsFailed -> SubscriptionPostsIssue.FAILED
                                        else -> SubscriptionPostsIssue.NONE
                                    },
                                    moreToCheck = selectedChannelId == null && !feedPostsExhausted,
                                    onRetry = {
                                        val channelId = selectedChannelId
                                        when {
                                            channelId != null ->
                                                viewModel.loadSelectedChannelPosts(channelId, force = true)
                                            feedPostsExhausted -> viewModel.refreshFeedPosts()
                                            else -> viewModel.resumeSubscriptionPosts()
                                        }
                                    }
                                )
                            }
                        } else {
                            items(
                                shownPosts,
                                key = { "subs_post_" + it.postId },
                                contentType = { "feed_post" }
                            ) { post ->
                                // Capped and centred: on a wide window a
                                // full-width card would make every photo a
                                // poster.
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Box(modifier = Modifier.widthIn(max = SUBS_POST_MAX_WIDTH)) {
                                        FeedPostCard(post, viewModel, onVideoClick, onOpenChannel, postPhotoViewer)
                                    }
                                }
                            }
                            if (shownPostsLoading) {
                                item(key = "posts-loading-more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.material3.LoadingIndicator(
                                            modifier = Modifier.size(36.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else if (selectedChannelId == null && feedPostsPaused && !feedPostsExhausted) {
                                item(key = "posts-check-more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        OutlinedButton(onClick = viewModel::resumeSubscriptionPosts) {
                                            Text(stringResource(R.string.sc_posts_check_more))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isSelectedChannelFeedLoading && selectedChannelId != null) {
                        item(key = "selected-channel-loading") {
                            SkeletonList(
                                count = 3,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) { alpha -> VideoCardSkeleton(alpha = alpha) }
                        }
                    } else if (selectedChannelId != null && selectedChannelFeed.isEmpty()) {
                        item(key = "person-empty") {
                            val name = selectedChannel?.name.orEmpty()
                            when {
                                !isOnline -> OfflineMessage(onDownloadsClick)
                                else -> SubscriptionsMessage(
                                    mood = CatMood.Puzzled,
                                    title = stringResource(R.string.subs_person_failed, name),
                                    body = stringResource(R.string.subs_failed_body),
                                    action = stringResource(R.string.action_try_again) to {
                                        selectedChannel?.let(viewModel::loadSelectedChannelFeed)
                                        Unit
                                    }
                                )
                            }
                        }
                    } else if (selectedChannelId == null && firstLoad) {
                        item(key = "first-load") {
                            SkeletonList(
                                count = 3,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) { alpha -> VideoCardSkeleton(alpha = alpha) }
                        }
                    } else if (selectedChannelId == null && feed.isEmpty()) {
                        item(key = "nothing") {
                            val quiet = feedError == null || feedError == stringResource(R.string.hvm_subs_feed_empty)
                            when {
                                !isOnline -> OfflineMessage(onDownloadsClick)
                                com.ivor.ivormusic.data.YouTubeRateLimit.isHeld() -> SubscriptionsMessage(
                                    mood = CatMood.Sleeping,
                                    title = stringResource(R.string.subs_busy),
                                    body = stringResource(R.string.subs_busy_body),
                                    action = onDownloadsClick?.let { stringResource(R.string.subs_see_downloads) to it }
                                )
                                !quiet -> SubscriptionsMessage(
                                    mood = CatMood.Puzzled,
                                    title = stringResource(R.string.subs_failed),
                                    body = stringResource(R.string.subs_failed_body),
                                    action = stringResource(R.string.action_try_again) to {
                                        viewModel.loadSubscriptionFeed(force = true)
                                    }
                                )
                                selectedGroupId != null -> SubscriptionsMessage(
                                    mood = CatMood.Sleeping,
                                    title = stringResource(R.string.subs_quiet),
                                    body = stringResource(R.string.sc_group_empty),
                                    action = stringResource(R.string.subs_show_everyone) to {
                                        viewModel.selectSubscriptionGroup(null)
                                    }
                                )
                                channels.isEmpty() && !isChannelsLoading -> SubscriptionsMessage(
                                    mood = CatMood.Sleeping,
                                    title = stringResource(R.string.subs_nobody),
                                    body = stringResource(R.string.subs_nobody_body),
                                    action = stringResource(R.string.import_subscriptions) to onManageSubscriptions
                                )
                                else -> SubscriptionsMessage(
                                    mood = CatMood.Sleeping,
                                    title = stringResource(R.string.subs_quiet),
                                    body = stringResource(R.string.subs_quiet_body),
                                    action = stringResource(R.string.subs_check_again) to {
                                        viewModel.loadSubscriptionFeed(force = true)
                                    }
                                )
                            }
                        }
                    } else if (visibleFeed.isEmpty()) {
                        item(key = "filtered-feed-empty") {
                            SubscriptionsMessage(
                                mood = CatMood.Puzzled,
                                title = stringResource(R.string.subs_filtered),
                                body = stringResource(R.string.subs_filtered_body),
                                action = stringResource(R.string.subs_show_everything) to {
                                    themePreferences.setSubscriptionFeedPeriod(SubscriptionFeedPeriod.ALL.name)
                                    themePreferences.setHideWatchedInFeed(false)
                                }
                            )
                        }
                    } else {
                        if (catchUp == null) {
                            videoListItems(
                                videos = visibleFeed,
                                layout = listLayout,
                                columns = videoGridColumns
                            ) { video, cell ->
                                VideoCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    onLongClick = { onVideoLongPress(video) },
                                    onOpenChannel = onOpenChannel,
                                    modifier = cell
                                )
                            }
                        } else {
                            items(
                                cardPeople.chunked(peopleColumns),
                                key = { row -> "new_" + row.first().key },
                                contentType = { "person" }
                            ) { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .then(if (peopleColumns > 1) Modifier.height(IntrinsicSize.Max) else Modifier),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEach { person ->
                                        val first = person.videos.first()
                                        val avatar = channelsByKey[person.key]?.avatarUrl
                                            ?: channelsByKey[first.channelName.trim().lowercase()]?.avatarUrl
                                            ?: first.channelIconUrl
                                        Box(Modifier.weight(1f)) {
                                            PersonColours(avatar, personColours) {
                                                PersonCard(
                                                    uploads = person,
                                                    avatarUrl = avatar,
                                                    onVideoClick = onVideoClick,
                                                    onVideoLongPress = ::onVideoLongPress,
                                                    onOpenChannel = first.channelId?.let { id ->
                                                        onOpenChannel?.let { open -> { open(id) } }
                                                    },
                                                    modifier = if (peopleColumns > 1) Modifier.fillMaxHeight() else Modifier
                                                )
                                            }
                                        }
                                    }
                                    repeat(peopleColumns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            if (everyoneElse.isNotEmpty()) {
                                item(key = "everyone-else") {
                                    EveryoneElseHeading(everyoneElse.size, onSeenEverything)
                                }
                                videoListItems(
                                    videos = everyoneElse,
                                    layout = com.ivor.ivormusic.data.ThemePreferences.VIDEO_LAYOUT_COMPACT,
                                    keyPrefix = "else_",
                                    columns = peopleColumns
                                ) { video, cell ->
                                    VideoCard(
                                        video = video,
                                        onClick = { onVideoClick(video) },
                                        onLongClick = { onVideoLongPress(video) },
                                        onOpenChannel = onOpenChannel,
                                        compact = true,
                                        modifier = cell
                                    )
                                }
                            }
                            // The end is only the end once the list goes back
                            // past the last visit, or there is no more of it.
                            if (newCount > 0 && (catchUp.reachedOlder || !isFeedLoadingMore)) {
                                item(key = CAUGHT_UP_KEY) { CaughtUpCard(hasOlder = olderGroups.isNotEmpty()) }
                            }
                            olderGroups.forEach { (heading, videos) ->
                                item(key = "heading_$heading") { OlderHeading(stringResource(heading)) }
                                videoListItems(
                                    videos = videos,
                                    layout = listLayout,
                                    keyPrefix = "older_",
                                    columns = videoGridColumns
                                ) { video, cell ->
                                    VideoCard(
                                        video = video,
                                        onClick = { onVideoClick(video) },
                                        onLongClick = { onVideoLongPress(video) },
                                        onOpenChannel = onOpenChannel,
                                        modifier = cell
                                    )
                                }
                            }
                        }
                        if (isFeedLoadingMore) {
                            item(key = "feed-loading-more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.material3.LoadingIndicator(
                                        modifier = Modifier.size(36.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(32.dp)) }
                }
            }
        }
    ) { _ ->
    when {
        // Full channel list
        showChannelList -> {
            ExpressivePullToRefresh(
                // The pull spinner only ever means "refreshing what is already
                // on screen". First load is the skeleton's job below, and
                // driving both off the same flag runs two indicators at once.
                isRefreshing = isChannelsLoading && channels.isNotEmpty(),
                onRefresh = { viewModel.loadSubscriptions(force = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .padding(top = 8.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                showChannelList = false
                                channelQuery = ""
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.cd_all_channels),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    // While filtering, the subtitle answers the
                                    // question the filter asked instead of
                                    // repeating a total the list no longer shows.
                                    text = if (channelQuery.isBlank()) {
                                        subscriptionsSubtitle(
                                            channelCount = channels.size,
                                            localCount = localSubscriptions.size,
                                            isConnected = isYouTubeConnected
                                        )
                                    } else {
                                        "${matchedChannels.size} of ${channels.size} channels"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Only once the list is long enough to be worth searching,
                    // and never while it is still loading: a field over a
                    // skeleton is a control that cannot do anything yet.
                    if (channels.size >= SEARCH_FIELD_MIN_ITEMS) {
                        item(key = "channel-search") {
                            SearchField(
                                query = channelQuery,
                                onQueryChange = { channelQuery = it },
                                placeholder = stringResource(R.string.search_channels),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    if (isChannelsLoading && channels.isEmpty()) {
                        item {
                            // A list of rows is a known shape, so it gets
                            // placeholders rather than a spinner: nothing jumps
                            // when the channels land.
                            SkeletonList(
                                count = 7,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                spacing = 8.dp
                            ) { alpha -> ChannelRowSkeleton(alpha = alpha) }
                        }
                    } else if (channels.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    stringResource(R.string.sc_none_found),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (matchedChannels.isEmpty()) {
                        item(key = "no-channel-matches") {
                            SearchEmptyState(
                                title = "No channels match \"$channelQuery\"",
                                hint = stringResource(R.string.sc_search_hint)
                            )
                        }
                    } else {
                        items(matchedChannels, key = { it.channelId }) { channel ->
                            ChannelRow(
                                channel = channel,
                                isLocal = channel.channelId in locallyFollowedIds,
                                onClick = {
                                    // The keyboard outlives the field it was
                                    // opened from, and it would sit over the
                                    // channel page this is about to open.
                                    focusManager.clearFocus()
                                    onOpenChannel?.invoke(channel.channelId)
                                },
                                onUnfollow = { channelToUnfollow = channel },
                                onBellChosen = { level -> viewModel.setChannelBell(channel, level) },
                                bellBusy = channel.channelId in bellWrites,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    item { Spacer(modifier = Modifier.height(32.dp)) }
                }
            }
        }

        // Default: subscriptions feed with the channel avatar rail
        // The feed lives underneath now; this layer is empty over it,
        // and full size so every state measures the same.
        else -> Spacer(Modifier.fillMaxSize())
    }
    }
}

/**
 * Shown only when nothing is followed anywhere.
 *
 * Signing in and importing a list are offered as peers rather than one being
 * the fallback: for someone coming from NewPipe or PipePipe with a
 * subscriptions.json in Downloads, importing is the shorter path to a working
 * feed and does not involve a Google account at all.
 */
@Composable
private fun SubscriptionsEmptyWall(
    onLoginClick: () -> Unit,
    onImportClick: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            KodaCat(CatMood.Sleeping)
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.subs_nobody),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.subs_nobody_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onImportClick,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.FileUpload, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.import_subscriptions))
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onLoginClick,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.Login, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.log_in_youtube))
            }
        }
    }
}

/** Posts asked for beyond those in hand each time the Posts view nears its end. */
private const val SUBS_POSTS_PAGE = 10

/** Rows from the end of the Posts view at which the next page is asked for. */
private const val SUBS_POSTS_LOOKAHEAD = 4

/** Widest a post card is drawn in the Posts view. */
private val SUBS_POST_MAX_WIDTH = 640.dp

/**
 * Videos | Posts: the two things the Subscriptions feed shows, as a connected
 * button group like the channel page's tab strip.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SubscriptionsKindSwitch(
    showPosts: Boolean,
    onSelect: (posts: Boolean) -> Unit,
    trailing: @Composable () -> Unit
) {
    val options = listOf(
        false to stringResource(R.string.sc_tab_videos),
        true to stringResource(R.string.sc_tab_posts)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
        options.forEachIndexed { index, (posts, label) ->
            val selected = posts == showPosts
            ToggleButton(
                checked = selected,
                onCheckedChange = { onSelect(posts) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                colors = com.ivor.ivormusic.ui.settings.settingsChoiceButtonColors(),
                shapes = if (index == 0) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                }
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
        }
        trailing()
    }
}

/** The Posts view with nothing to show: nobody followed has posted, or one creator has not. */
@Composable
private fun PostsEmptyState(
    channelName: String?,
    hasChannels: Boolean,
    issue: SubscriptionPostsIssue,
    moreToCheck: Boolean,
    onRetry: () -> Unit
) {
    val again = stringResource(R.string.action_try_again) to onRetry
    when {
        issue == SubscriptionPostsIssue.LOCAL_ONLY -> SubscriptionsMessage(
            mood = CatMood.Sleeping,
            title = stringResource(R.string.sc_posts_local_only),
            body = null
        )
        issue == SubscriptionPostsIssue.RATE_LIMITED -> SubscriptionsMessage(
            mood = CatMood.Sleeping,
            title = stringResource(R.string.subs_busy),
            body = stringResource(R.string.subs_busy_body),
            action = again
        )
        issue == SubscriptionPostsIssue.FAILED -> SubscriptionsMessage(
            mood = CatMood.Puzzled,
            title = stringResource(R.string.subs_failed),
            body = stringResource(R.string.subs_failed_body),
            action = again
        )
        else -> SubscriptionsMessage(
            mood = CatMood.Sleeping,
            title = when {
                channelName != null -> stringResource(R.string.sc_posts_empty_channel, channelName)
                !hasChannels -> stringResource(R.string.subs_nobody)
                moreToCheck -> stringResource(R.string.sc_posts_none_yet)
                else -> stringResource(R.string.sc_posts_empty)
            },
            body = null,
            action = when {
                !hasChannels -> null
                moreToCheck -> stringResource(R.string.sc_posts_check_more) to onRetry
                else -> again
            }
        )
    }
}

/** No internet and nothing saved to show. It says what to check, and that nobody has to come back and press anything. */
@Composable
private fun OfflineMessage(onDownloadsClick: (() -> Unit)?) = SubscriptionsMessage(
    mood = CatMood.Unplugged,
    title = stringResource(R.string.subs_offline),
    body = stringResource(R.string.subs_offline_body),
    action = onDownloadsClick?.let { stringResource(R.string.subs_see_downloads) to it }
)

@Composable
private fun relativeTime(at: Long): String = android.text.format.DateUtils.getRelativeTimeSpanString(
    at, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
).toString()

private const val CAUGHT_UP_KEY = "caught-up"

/** How many people get a card of their own when a lot of them have something new. */
private const val PEOPLE_CARDS = 8

/** The most pages read just to count what is new, for somebody who was away a long time. */
private const val COUNT_PAGES = 8

private val CatchUpMarkSaver = androidx.compose.runtime.saveable.listSaver<com.ivor.ivormusic.data.CatchUpMark, Any>(
    save = { listOf<Any>(it.at) + it.ids },
    restore = { saved ->
        com.ivor.ivormusic.data.CatchUpMark(saved[0] as Long, saved.drop(1).mapTo(LinkedHashSet()) { it as String })
    }
)

/** Newest-first videos under the heading each belongs to; a heading with none is left out. */
private fun groupByDay(videos: List<VideoItem>, now: Long): List<Pair<Int, List<VideoItem>>> {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return videos.groupBy { video ->
        val time = video.publishedAtMs ?: VideoItem.parseRelativeTime(video.uploadedDate, now)
        val days = time?.let {
            java.time.temporal.ChronoUnit.DAYS.between(java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate(), today)
        }
        when {
            days == null || days >= 7 -> R.string.subs_older
            days <= 0 -> R.string.sc_today
            days == 1L -> R.string.subs_yesterday
            else -> R.string.sc_this_week
        }
    }.toList()
}

/** Everything that changes what the page shows, in one place and in words. */
@Composable
private fun SubscriptionsOptionsSheet(
    period: SubscriptionFeedPeriod,
    onPeriod: (SubscriptionFeedPeriod) -> Unit,
    order: SubscriptionFeedOrder,
    onOrder: (SubscriptionFeedOrder) -> Unit,
    hideWatched: Boolean,
    onHideWatched: (Boolean) -> Unit,
    peopleOrder: String,
    onPeopleOrder: (String) -> Unit,
    onMarkSeen: (() -> Unit)?,
    onManage: () -> Unit,
    onDismiss: () -> Unit
) {
    com.ivor.ivormusic.ui.components.AdaptiveModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.subs_options),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            SettingsCard {
                val periods = SubscriptionFeedPeriod.entries
                SettingsChipsRow(
                    icon = Icons.Rounded.CalendarToday,
                    title = stringResource(R.string.subs_opt_period),
                    subtitle = stringResource(R.string.subs_opt_period_sub),
                    labels = periods.map { feedPeriodLabel(it) },
                    isSelected = { periods[it] == period },
                    onClick = { onPeriod(periods[it]) }
                )
                val orders = SubscriptionFeedOrder.entries
                SettingsChipsRow(
                    icon = Icons.AutoMirrored.Rounded.Sort,
                    title = stringResource(R.string.subs_opt_order),
                    subtitle = stringResource(R.string.subs_opt_order_sub),
                    labels = orders.map { feedOrderLabel(it) },
                    isSelected = { orders[it] == order },
                    onClick = { onOrder(orders[it]) }
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = stringResource(R.string.sc_hide_watched),
                    subtitle = stringResource(R.string.subs_opt_hide_watched_sub),
                    enabled = hideWatched,
                    onToggle = onHideWatched
                )
                val sorts = listOf(
                    "RECENT" to R.string.subs_people_recent,
                    "MOST_WATCHED" to R.string.subs_people_watched,
                    "NAME" to R.string.subs_people_name,
                    "OFFICIAL" to R.string.subs_people_youtube,
                    "OLDEST" to R.string.subs_people_oldest
                )
                SettingsChipsRow(
                    icon = Icons.Rounded.Person,
                    title = stringResource(R.string.subs_opt_people),
                    subtitle = stringResource(R.string.subs_opt_people_sub),
                    labels = sorts.map { stringResource(it.second) },
                    isSelected = { sorts[it].first == peopleOrder },
                    onClick = { onPeopleOrder(sorts[it].first) }
                )
            }
            if (onMarkSeen != null) {
                Button(onClick = onMarkSeen, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(stringResource(R.string.subs_mark_seen))
                }
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onManage,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(stringResource(R.string.sp_manage_subscriptions)) }
        }
    }
}

/** "128 channels - 40 on this device", or just the count when there is one source. */
@Composable
private fun subscriptionsSubtitle(
    channelCount: Int,
    localCount: Int,
    isConnected: Boolean
): String = when {
    channelCount == 0 -> stringResource(R.string.sc_latest_from_channels)
    localCount == 0 -> pluralStringResource(R.plurals.n_channels, channelCount, channelCount)
    !isConnected || localCount == channelCount -> stringResource(R.string.sc_on_device, channelCount)
    else -> stringResource(R.string.sc_channels_on_device, channelCount, localCount)
}

@Composable
private fun ChannelRow(
    channel: SubscribedChannel,
    onClick: () -> Unit,
    /** The account bell; drawn only when [channel] carries one. */
    onBellChosen: (com.ivor.ivormusic.data.BellLevel) -> Unit,
    bellBusy: Boolean,
    modifier: Modifier = Modifier,
    isLocal: Boolean = false,
    onUnfollow: (() -> Unit)? = null
) {
    Surface(
        // Clip before the click handler so the ripple follows the card's corners
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ChannelAvatar(channel = channel, size = 48.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.subscriberCountText != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = channel.subscriberCountText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            // The account bell is the one account write a row offers: it is
            // cheap to undo and this list is where many are set at once.
            channel.bell?.let { bell ->
                com.ivor.ivormusic.ui.channel.ChannelBellButton(
                    bell = bell,
                    channelName = channel.name,
                    onLevelChosen = onBellChosen,
                    busy = bellBusy,
                    size = 40.dp
                )
            }
            // Unfollow only appears for device-followed channels: dropping an
            // account subscription is a write to the user's Google account,
            // which belongs behind the channel page, not a list row.
            if (isLocal && onUnfollow != null) {
                IconButton(onClick = onUnfollow) {
                    Icon(
                        imageVector = Icons.Rounded.PersonRemove,
                        contentDescription = "Unfollow ${channel.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelAvatar(channel: SubscribedChannel, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (channel.avatarUrl != null) {
            AsyncImage(
                model = channel.avatarUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = channel.name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun feedPeriodLabel(period: SubscriptionFeedPeriod): String = when (period) {
    SubscriptionFeedPeriod.ALL -> stringResource(R.string.sc_any_time)
    SubscriptionFeedPeriod.TODAY -> stringResource(R.string.sc_today)
    SubscriptionFeedPeriod.THIS_WEEK -> stringResource(R.string.sc_this_week)
}

@Composable
private fun feedOrderLabel(order: SubscriptionFeedOrder): String = when (order) {
    SubscriptionFeedOrder.NEWEST -> stringResource(R.string.sc_newest_first)
    SubscriptionFeedOrder.OLDEST -> stringResource(R.string.sc_oldest_first)
}
