package com.ivor.ivormusic.ui.home

import android.Manifest
import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Surface
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.carousel.CarouselState
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.IconToggleButton
import com.ivor.ivormusic.ui.components.ExpressivePullToRefresh
import androidx.activity.compose.BackHandler
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ivor.ivormusic.ui.settings.openExternal
import coil.compose.AsyncImage
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.ui.library.songRowClick
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.ui.components.MusicVideoToggle
import com.ivor.ivormusic.ui.components.navBarScrub
import com.ivor.ivormusic.ui.components.navBarScrubItem
import com.ivor.ivormusic.ui.components.MusicVideoToggleState
import com.ivor.ivormusic.ui.components.rememberMusicVideoToggleState
import com.ivor.ivormusic.ui.components.rememberPermissionState
import com.ivor.ivormusic.ui.components.scrollToTop
import com.ivor.ivormusic.ui.player.PlayerViewModel
import com.ivor.ivormusic.ui.player.ExpandablePlayer
import com.ivor.ivormusic.ui.player.PlayerSheetContent
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import androidx.compose.material3.MaterialShapes
import androidx.compose.animation.with
import kotlinx.coroutines.launch
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.ui.video.VideoHomeContent
import com.ivor.ivormusic.data.VideoHomeConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ivor.ivormusic.ui.components.hiddenFraction
import com.ivor.ivormusic.data.VideoHomeDestination
import com.ivor.ivormusic.ui.library.LibraryContent
import androidx.compose.animation.ExperimentalAnimationApi
import com.ivor.ivormusic.BuildConfig
import com.ivor.ivormusic.R
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.data.UpdateRepository
import com.ivor.ivormusic.data.UpdateResult
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle

/**
 * Height of the video top bar when the shell draws it: a 44dp control row with
 * 16dp above and below. Kept beside the padding that reserves room for it, so
 * the two cannot drift apart.
 */
private val VIDEO_SHELL_TOP_BAR_HEIGHT = 76.dp

/** Gap the mini player keeps above the system navigation bar once the floating toolbar is gone. */
private val MINI_PLAYER_RESTING_GAP = 16.dp

/** The bubble's width plus its margin and a gap: what a bar beside it leaves free. */
private val MINI_BUBBLE_END_RESERVE = 92.dp

/** Scrolling down this far closes the music pill into its bubble. */
private val MINI_BUBBLE_COLLAPSE_SCROLL = 56.dp

/**
 * Scrolling back up this far opens the bubble into the pill again: about one
 * deliberate swipe. Less than this is somebody re-reading the row they just
 * passed, and the pill opening and closing under that read as a twitch.
 */
private val MINI_BUBBLE_EXPAND_SCROLL = 200.dp

/**
 * What the Home shell is currently showing. The mode rides along with the tab
 * because switching mode replaces the content behind the same tab index, and
 * the transition between the two is not the one a tab move deserves.
 */
private data class HomeTabKey(val tab: Int, val videoMode: Boolean)

/**
 * The widest the collapsed music pill grows beside a rail. Past this it stops
 * reading as a pill and starts reading as a banner, so on a tablet it centres
 * over the page instead of spanning it.
 */
private val MINI_PLAYER_MAX_WIDE_WIDTH = 560.dp

/**
 * A tab a hand-off asked for, and the mode that tab belongs to.
 *
 * The mode is half the destination rather than a detail: tab 2 is the music
 * Library with the video toggle off and the Subscriptions feed with it on, so a
 * request that named only the index would be ambiguous - and is exactly how the
 * player's artist row ended up opening Subscriptions.
 */
private data class TabRequest(val tab: Int, val videoMode: Boolean)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalAnimationApi::class)
@Composable
fun HomeScreen(
    onSongClick: (Song) -> Unit,
    playerViewModel: PlayerViewModel,
    viewModel: HomeViewModel = viewModel(),
    isDarkMode: Boolean = true,
    onThemeToggle: (Boolean) -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToDownloads: () -> Unit = {},
    onNavigateToStats: () -> Unit = {},
    onNavigateToSubscriptions: () -> Unit = {},
    onNavigateToUpdate: () -> Unit = {},
    onNavigateToVideoPlayer: (VideoItem) -> Unit = {},
    /** Play completed video downloads as a local queue, without URL resolution. */
    onPlayDownloadedVideos: (
        List<com.ivor.ivormusic.data.DownloadedVideo>,
        com.ivor.ivormusic.data.DownloadedVideo
    ) -> Unit = { _, _ -> },
    /** The same, for the device's own video files from the Library tab. */
    onPlayDeviceVideos: (
        List<com.ivor.ivormusic.data.LocalVideo>,
        com.ivor.ivormusic.data.LocalVideo
    ) -> Unit = { _, _ -> },
    /**
     * Open the video player on a whole playlist rather than one video, so the
     * rest of it plays after this one and is browsable from the player.
     *
     * Nullable rather than defaulting to `{}`: the playlist screens fall back to
     * [onNavigateToVideoPlayer] when this is absent, and a do-nothing default
     * would make a tap on a playlist row silently do nothing at all.
     */
    /**
     * Queue a video from a long press, either next or at the end. Routed to the
     * video player's ViewModel, which owns the queue.
     */
    onEnqueueVideo: ((com.ivor.ivormusic.data.VideoItem, Boolean) -> Unit)? = null,
    onPlayVideoQueue: ((com.ivor.ivormusic.data.VideoQueue) -> Unit)? = null,
    onOpenShorts: (List<com.ivor.ivormusic.data.ShortsItem>, Int) -> Unit = { _, _ -> },
    /**
     * Open a creator's channel page. Threaded down to every surface that shows
     * a channel name, so tapping one means the same thing everywhere.
     */
    onOpenChannel: (String) -> Unit = {},
    shortsEnabled: Boolean = false,
    compactVideoHome: Boolean = false,
    /** Cards on the video feed play a silent preview when rested on. */
    inlinePreviews: Boolean = false,
    /**
     * Hand the playing song to the video player, from the player's overflow.
     * Null where the host has no video pipeline, which is every caller but
     * MainActivity.
     */
    onWatchAsVideo: (() -> Unit)? = null,
    loadLocalSongs: Boolean = false,
    excludedFolders: Set<String> = emptySet(),
    ambientBackground: Boolean = true,
    playerArtworkColors: Boolean = true,
    videoMode: Boolean = false,
    onVideoModeToggle: (Boolean) -> Unit = {},
    showModeToggle: Boolean = true,
    playerStyle: PlayerStyle = PlayerStyle.EDITORIAL,
    onPlayerStyleChange: (PlayerStyle) -> Unit = {},
    manualScan: Boolean = false,
    localOnly: Boolean = false,
    hasVideoMiniPlayer: Boolean = false,
    /** Prevent a rebuilt Search tab from focusing behind the full video player. */
    hasExpandedVideoPlayer: Boolean = false,
    /** Spotlight: the alternative music Home. Off by default. */
    spotlightHome: Boolean = false,
    /** Use Material 3's compact bar instead of the default floating toolbar. */
    nonExpressiveNavigationBar: Boolean = false,
    /** Visibility, order and recommendation policy for Video mode. */
    videoHomeConfiguration: VideoHomeConfiguration = VideoHomeConfiguration(),
    /**
     * Hoisted so the video mini player - an overlay above the NavHost, outside
     * this composable - can follow the same toolbar this shell hides on scroll.
     */
    floatingToolbarState: androidx.compose.material3.FloatingToolbarState =
        androidx.compose.material3.rememberFloatingToolbarState(),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val homePreferences = remember(context) { com.ivor.ivormusic.data.ThemePreferences(context) }
    val localSongs by viewModel.songs.collectAsState()
    val youtubeSongs by viewModel.youtubeSongs.collectAsState()
    val isYouTubeConnected by viewModel.isYouTubeConnected.collectAsState()
    
    // Use local songs or YouTube songs (which includes fallback search results if not logged in)
    val songs = if (loadLocalSongs) localSongs else youtubeSongs

    // Local play history, for the "Jump back in" rail. Free (a file read, no
    // network), and refreshed whenever the Home tab comes back into view so a
    // song played since the last look shows up.
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()

    val currentSong by playerViewModel.currentSong.collectAsState()
    val isPlaying by playerViewModel.isPlaying.collectAsState()
    val isBuffering by playerViewModel.isBuffering.collectAsState()
    val playWhenReady by playerViewModel.playWhenReady.collectAsState()
    val progress by playerViewModel.progress.collectAsState()
    val duration by playerViewModel.duration.collectAsState()
    
    val progressFraction = if (duration > 0) progress.toFloat() / duration.toFloat() else 0f
    
    // Bottom sheet state for player - skip partial expand for direct full-screen
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPlayerSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    
    val permissionState = rememberPermissionState(
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    )

    // Load songs based on setting
    LaunchedEffect(Unit, loadLocalSongs, excludedFolders, manualScan) {
        viewModel.checkYouTubeConnection()
        if (loadLocalSongs) {
            if (!permissionState.isGranted) {
                permissionState.launchPermissionRequest()
            } else {
                viewModel.loadSongs(excludedFolders, manualScan)
            }
        } else {
            // Load YouTube recommendations when not using local songs
            viewModel.loadYouTubeRecommendations()
        }
    }

    LaunchedEffect(permissionState.isGranted, loadLocalSongs, excludedFolders, manualScan) {
        if (permissionState.isGranted && loadLocalSongs) {
            viewModel.loadSongs(excludedFolders, manualScan)
        }
    }
    
    // Video mode state
    val trendingVideos by viewModel.trendingVideos.collectAsState()
    val isVideoLoading by viewModel.isVideoLoading.collectAsState()
    val isVideoHomeOffline by viewModel.isVideoHomeOffline.collectAsState()
    val downloadedVideos by viewModel.downloadedVideos.collectAsState()
    val shortsFeed by viewModel.shortsFeed.collectAsState()
    val subscriptionMix by viewModel.subscriptionMix.collectAsState()
    val isSubscriptionMixLoading by viewModel.isSubscriptionMixLoading.collectAsState()
    val localSubscriptions by viewModel.localSubscriptions.collectAsState()
    
    // Load videos when video mode is enabled. Hiding the Home destination
    // takes the only surface these feeds are drawn on with it, so neither the
    // recommendations nor the Shorts shelf are worth a request in that state.
    val videoHomeVisible =
        VideoHomeDestination.HOME in videoHomeConfiguration.visibleDestinations
    // The account avatar, downloads and Settings live in video Home's top bar,
    // and Home can be hidden - which used to strand the viewer, since the
    // switch that brings Home back is itself inside Settings. Hiding Home
    // moves that bar onto the shell instead, where every destination has it.
    val videoShellTopBar = videoMode && !videoHomeVisible
    LaunchedEffect(
        videoMode,
        videoHomeVisible,
        videoHomeConfiguration.recommendationsEnabled,
    ) {
        if (videoMode && videoHomeVisible) {
            viewModel.applyVideoRecommendationsPreference(
                videoHomeConfiguration.recommendationsEnabled
            )
        }
    }

    // Fetch the Home-only Shorts shelf when the user opts in mid-session (the
    // load itself also gates on the preference).
    LaunchedEffect(
        videoMode,
        videoHomeVisible,
        videoHomeConfiguration.recommendationsEnabled,
        isYouTubeConnected,
        localSubscriptions.size,
    ) {
        if (videoMode && videoHomeVisible && !videoHomeConfiguration.recommendationsEnabled) {
            viewModel.loadSubscriptions()
            viewModel.loadSubscriptionMix()
        }
    }

    LaunchedEffect(videoMode, shortsEnabled) {
        if (videoMode && shortsEnabled) {
            viewModel.loadShortsFeed()
        }
    }

    // Saveable, not just remembered. Opening a channel page is a real
    // navigation, so this composable is disposed and restored on the way back,
    // and a plainly-remembered tab index would drop the user on Home every time
    // they looked at a creator from the Subscriptions feed. The scroll states
    // below already survive it, because rememberLazyListState is saveable.
    val videoRootTab = videoHomeConfiguration.orderedVisibleDestinations
        .firstOrNull()?.tabId ?: VideoHomeDestination.HOME.tabId

    // The remembered tab may name a destination that has since been hidden, so
    // it is clamped as the state is created rather than only corrected by the
    // effect below - otherwise a cold entry composes the hidden tab's content
    // once before the correction lands.
    var selectedTab by androidx.compose.runtime.saveable.rememberSaveable(videoMode) {
        // The user's start screen, or the last tab they were on.
        val stored = homePreferences.getStartHomeTab(videoMode)
        val reachable = !videoMode ||
            videoHomeConfiguration.orderedVisibleDestinations.any { it.tabId == stored }
        mutableIntStateOf(if (reachable) stored else videoRootTab)
    }

    val rootTab = if (videoMode) videoRootTab else 0
    val visualTabOrder = if (videoMode) {
        videoHomeConfiguration.destinationOrder.map(VideoHomeDestination::tabId)
    } else {
        listOf(0, 1, 2)
    }

    // A destination can be hidden while it is selected (including from the
    // Settings screen on top of Home). Land on the first configured page when
    // Home becomes visible again rather than rendering an unreachable tab.
    LaunchedEffect(videoMode, videoHomeConfiguration) {
        if (videoMode && videoHomeConfiguration.orderedVisibleDestinations.none {
                it.tabId == selectedTab
            }
        ) {
            selectedTab = videoRootTab
        }
    }

    LaunchedEffect(selectedTab, videoMode) {
        homePreferences.setLastHomeTab(videoMode, selectedTab)
    }

    // A tab asked for by something that also had to switch modes, held until the
    // mode it belongs to is actually the live one.
    //
    // [scar] This is load-bearing and the reason a hand-off across the video
    // toggle cannot simply assign `selectedTab`. The mode switch is a
    // preference write, so it lands a recomposition later - and `selectedTab`
    // is keyed on `videoMode`, deliberately, so that switching modes lands on
    // that mode's own last tab. The key therefore *re-creates* the state after
    // the write, discarding anything assigned before it: the player's artist
    // row set tab 2, the toggle flipped, and the fresh state read the stored
    // music tab instead, dropping the user on Home with the artist request
    // still pending. The request is matched against the mode it was made for,
    // so it can never apply to the mode it was trying to leave.
    var pendingTabRequest by remember { mutableStateOf<TabRequest?>(null) }
    LaunchedEffect(videoMode, pendingTabRequest) {
        val request = pendingTabRequest ?: return@LaunchedEffect
        if (request.videoMode == videoMode) {
            selectedTab = request.tab
            pendingTabRequest = null
        }
    }

    /**
     * Land on [tab] of [wantVideoMode], switching modes first if that is where
     * the tab lives. The only correct way to open a tab from a hand-off: a tab
     * index names a different screen in each mode (2 is the music Library or the
     * Subscriptions feed), so the mode is part of the destination.
     */
    fun goToTab(tab: Int, wantVideoMode: Boolean = false) {
        if (videoMode == wantVideoMode) {
            selectedTab = tab
        } else {
            onVideoModeToggle(wantVideoMode)
            pendingTabRequest = TabRequest(tab, wantVideoMode)
        }
    }

    // Ctrl+F: the Search tab of this mode, with the cursor in the box. Not while
    // a player covers Home, and not where video Home has Search switched off.
    var keyboardSearchFocus by remember { mutableStateOf(false) }
    val searchTab = VideoHomeDestination.SEARCH.tabId
    val searchReachable = !videoMode ||
        videoHomeConfiguration.orderedVisibleDestinations.any { it.tabId == searchTab }
    com.ivor.ivormusic.ui.keyboard.KeyboardShortcutHandler(
        enabled = searchReachable && !hasExpandedVideoPlayer && !showPlayerSheet,
    ) { press ->
        if (com.ivor.ivormusic.ui.keyboard.appShortcutFor(press) != com.ivor.ivormusic.ui.keyboard.Shortcut.Search) {
            return@KeyboardShortcutHandler false
        }
        if (!press.repeat) {
            goToTab(searchTab, videoMode)
            keyboardSearchFocus = true
        }
        true
    }

    // Every tab's scroll position, remembered HERE rather than inside the tab
    // content, for two reasons.
    //
    // Anything remembered inside the AnimatedContent below is scoped to that
    // target's own composition and disposed once the transition settles, so a
    // state living down there is discarded on every tab switch - leave Home
    // halfway down, glance at Search, come back, and you are at the top. Above
    // the AnimatedContent the position survives.
    //
    // It also has to be reachable from the nav bar, so re-tapping the current
    // tab can send its list back to the top.
    //
    // One per tab AND per mode where the mode swaps the content: video Home and
    // music Home are different lists, and sharing a state between them would
    // restore one list's index into the other.
    val videoHomeScrollState = rememberLazyListState()
    val musicHomeScrollState = rememberLazyListState()
    // Spotlight's chip choice lives here for the same reason as its scroll:
    // the tab content is disposed on a tab switch, so the Library hand-offs
    // (Liked songs, Show all, a playlist) used to return to the All chip.
    var spotlightFilter by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(SpotlightFilter.All)
    }
    // Search is one screen in both modes, but a mode switch on it has the
    // outgoing and the incoming copy composed together for the length of the
    // cross-fade, and a LazyListState can drive only one list (see the tab
    // AnimatedContent below).
    val musicSearchScrollState = rememberLazyListState()
    val videoSearchScrollState = rememberLazyListState()
    val subscriptionsScrollState = rememberLazyListState()
    val musicLibraryScrollState = rememberLazyListState()
    val videoLibraryScrollState = rememberLazyListState()

    // Which of the above the visible tab is currently driving.
    val currentTabScrollState = when (selectedTab) {
        0 -> if (videoMode) videoHomeScrollState else musicHomeScrollState
        1 -> if (videoMode) videoSearchScrollState else musicSearchScrollState
        2 -> if (videoMode) subscriptionsScrollState else musicLibraryScrollState
        else -> videoLibraryScrollState
    }

    // Lives outside the mode-swapped content so the thumb keeps animating
    // while the music/video home content cross-fades underneath it
    val modeToggleState = rememberMusicVideoToggleState(videoMode)

    // Material owns both the offset range and the settle/fling behavior. The
    // toolbar is bottom-centred, so its exit direction is down and the Home
    // shell only needs to forward nested scroll from whichever tab is active.
    // The user's choices for the bar: whether it hides, and when it names
    // its tabs.
    val homeNavigation by homePreferences.homeNavigation.collectAsState()
    val barHidesOnScroll = homeNavigation.barHidesOnScroll
    // A bar told to stay put is brought back if it was away, and everything
    // that follows it (the mini player, the bars floating above) with it.
    LaunchedEffect(barHidesOnScroll) {
        if (!barHidesOnScroll) {
            floatingToolbarState.offset = 0f
            floatingToolbarState.contentOffset = 0f
        }
    }
    val floatingToolbarScrollBehavior = FloatingToolbarDefaults.exitAlwaysScrollBehavior(
        exitDirection = FloatingToolbarExitDirection.Bottom,
        state = floatingToolbarState
    )

    // Handle back button to return to Home tab if on Search or Library
    BackHandler(enabled = selectedTab != rootTab) {
        selectedTab = rootTab
    }

    // The Subscriptions/History tabs (2/3) only exist in video mode
    LaunchedEffect(videoMode) {
        if (!videoMode && selectedTab > 2) selectedTab = 0
    }

    // Re-read the history when Home becomes the active tab. Playback writes an
    // entry only after 15s, so coming back from the player is exactly when the
    // rail has something new to show.
    LaunchedEffect(selectedTab, videoMode) {
        if (selectedTab == 0 && !videoMode) viewModel.refreshRecentlyPlayed()
    }

    // Auth Dialog State
    var showAuthDialog by remember { mutableStateOf(false) }
    var addAuthAsNewProfile by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    // The avatar always opens the profile switcher now, signed in or not: with
    // device-only profiles there is always something to switch between, and
    // sending a signed-out user straight to a Google login was the app assuming
    // an account is the only way to have an identity.
    // In music mode the profile picture opens the Koda profile; holding it,
    // there and everywhere, is the account switcher. Video mode keeps the
    // tap as the switcher: its profile is the account, and the screen is
    // about listening.
    var showProfileScreen by remember { mutableStateOf(false) }
    val onProfileClick: () -> Unit = {
        if (videoMode) showAccountSheet = true else showProfileScreen = true
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    
    // Loading state for playlist fetch
    var isPlaylistLoading by remember { mutableStateOf(false) }
    val isLoading by viewModel.isLoading.collectAsState()
    
    // Artist screen state (for navigation from player)
    var viewedArtistFromPlayer by remember { mutableStateOf<String?>(null) }
    // Its channel id when the song named one, so a collaborator opens their
    // own page rather than a search for the name (see resolveArtistTap).
    var viewedArtistIdFromPlayer by remember { mutableStateOf<String?>(null) }
    // A collaboration's artists, waiting for the listener to pick one.
    var artistChoice by remember {
        mutableStateOf<List<com.ivor.ivormusic.data.ArtistCredit>?>(null)
    }
    // Where a Library sub-screen handed over from another tab goes back to:
    // that tab, with the player left exactly as it was. Without it back
    // strands the user in a Library they never navigated through; the older
    // answer, reopening the player sheet, replayed its whole expand animation
    // over a screen the user was trying to leave. Null when the hand-off began
    // in the Library itself, or crossed a mode switch - the tab it began on
    // then belongs to the other mode.
    var libraryReturnTab by remember { mutableStateOf<Int?>(null) }
    fun noteLibraryReturn() {
        libraryReturnTab = if (videoMode) null else selectedTab.takeIf { it != 2 }
    }

    // The album counterpart, from the player's overflow menu. A name rather
    // than a PlaylistDisplayItem, because a device album is identified by its
    // name and the Library builds the rest from the songs it already has.
    var viewedAlbumFromPlayer by remember { mutableStateOf<String?>(null) }

    // The same hand-off, asked for from outside this screen entirely: the
    // "Open music artist page" cross-link on a creator's channel page pops back
    // to home and leaves the request on the ViewModel, because a NavHost
    // destination cannot reach the tab state that lives in here.
    val pendingArtistPage by viewModel.pendingArtistPage.collectAsState()
    LaunchedEffect(pendingArtistPage) {
        pendingArtistPage?.let { artist ->
            // The artist page is the music-mode view of this creator, and tab 2
            // belongs to the Subscriptions feed while the video toggle is on.
            // Asking for it is therefore asking to be in music mode.
            noteLibraryReturn()
            viewedArtistIdFromPlayer = null
            viewedArtistFromPlayer = artist
            goToTab(2)
            viewModel.consumeArtistPageRequest()
        }
    }
    // Set by Spotlight's shortcut grid and shelves; consumed by LibraryContent
    // as soon as the tab renders, so returning to Library later lands on the
    // list rather than re-opening the playlist.
    var viewedPlaylistFromHome by remember {
        mutableStateOf<com.ivor.ivormusic.data.PlaylistDisplayItem?>(null)
    }
    // The video-mode counterpart, handed to VideoLibraryContent the same way.
    var viewedVideoPlaylistFromHome by remember {
        mutableStateOf<com.ivor.ivormusic.data.VideoPlaylist?>(null)
    }

    // A playlist link shared or opened into the app, which lands at
    // MainActivity and cannot reach the tab state from there. Same hand-off as
    // pendingArtistPage, and it sets the mode for the same reason: the Library
    // that can show this playlist only exists on one side of the video toggle,
    // so leaving the toggle alone would land on the wrong tab and read as the
    // share having done nothing.
    val pendingPlaylistPage by viewModel.pendingPlaylistPage.collectAsState()
    LaunchedEffect(pendingPlaylistPage) {
        pendingPlaylistPage?.let { playlist ->
            noteLibraryReturn()
            viewedPlaylistFromHome = playlist
            goToTab(2)
            viewModel.consumePlaylistPageRequest()
        }
    }
    // A shared Spotify link: the Library opens its import screen on it and
    // consumes the request, so all this has to do is get to the music Library.
    val pendingSpotifyImport by viewModel.pendingSpotifyImport.collectAsState()
    LaunchedEffect(pendingSpotifyImport) {
        if (pendingSpotifyImport != null) goToTab(2)
    }
    val pendingVideoPlaylistPage by viewModel.pendingVideoPlaylistPage.collectAsState()
    LaunchedEffect(pendingVideoPlaylistPage) {
        pendingVideoPlaylistPage?.let { playlist ->
            viewedVideoPlaylistFromHome = playlist
            // Video mode's Library is tab 3; music's is tab 2.
            goToTab(3, wantVideoMode = true)
            viewModel.consumeVideoPlaylistPageRequest()
        }
    }
    // Long-pressed song, for the options sheet. Hosted here, once, rather than
    // per screen: the sheet acts on the PlayerViewModel, which lives at this
    // level, and the Library's sub-routes would each otherwise need their own.
    var songOptionsTarget by remember { mutableStateOf<Song?>(null) }

    // Songs picked to act on together. It belongs to the page it was started
    // on, so another tab, the other mode or the full player ends it; and while
    // it is on, the navigation bar is the deck of actions, so it is brought
    // back into view if a scroll had sent it away.
    val songSelection = com.ivor.ivormusic.ui.components.LocalSongSelection.current
    LaunchedEffect(selectedTab, videoMode) { songSelection.clear() }
    LaunchedEffect(showPlayerSheet) { if (showPlayerSheet) songSelection.clear() }
    LaunchedEffect(songSelection.isActive) {
        if (songSelection.isActive) {
            floatingToolbarState.offset = 0f
            floatingToolbarState.contentOffset = 0f
        }
    }

    // Update check state
    val updateRepository = remember { UpdateRepository() }
    var updateResult by remember { mutableStateOf<UpdateResult?>(null) }
    // Held separately so the pill's label survives its exit animation
    var latestVersion by remember { mutableStateOf("") }

    val updateContext = androidx.compose.ui.platform.LocalContext.current
    val updatePrompts = remember(updateContext) {
        com.ivor.ivormusic.data.UpdatePromptStore(updateContext)
    }

    // First launch after an update: this version's highlights, once, from
    // the file bundled in the APK. Decided before the update check so the
    // two never open over each other - the prompt waits for this to close.
    var whatsNew by remember {
        mutableStateOf(
            updatePrompts.whatsNewVersion(BuildConfig.VERSION_NAME)?.let { version ->
                val highlights = com.ivor.ivormusic.data.ReleaseHighlights.bundled(updateContext, version)
                if (highlights.isEmpty()) {
                    // A release that bundled no highlights has nothing to
                    // show; record it so the next one is not mistaken for it.
                    updatePrompts.markWhatsNewSeen(BuildConfig.VERSION_NAME)
                    null
                } else {
                    version to highlights
                }
            }
        )
    }
    var showUpdatePrompt by remember { mutableStateOf(false) }

    // Check for updates on launch and, for an app left open for days, when
    // it comes back to the foreground after UPDATE_RECHECK_MS. Release builds
    // only, and never in Local Only mode: a metadata request is a request.
    val updateLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val currentLocalOnly by rememberUpdatedState(localOnly)
    LaunchedEffect(updateLifecycleOwner) {
        if (BuildConfig.DEBUG) return@LaunchedEffect
        var lastCheckAtMs = 0L
        updateLifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (currentLocalOnly) return@repeatOnLifecycle
            if (lastCheckAtMs != 0L && now - lastCheckAtMs < UPDATE_RECHECK_MS) return@repeatOnLifecycle
            lastCheckAtMs = now
            val result = updateRepository.checkForUpdate(
                repoPath = BuildConfig.GITHUB_REPO,
                currentVersion = BuildConfig.VERSION_NAME
            )
            updateResult = result
            if (result is UpdateResult.UpdateAvailable) {
                latestVersion = result.latestVersion
                if (updatePrompts.shouldPromptFor(result.latestVersion)) showUpdatePrompt = true
            }
        }
    }

    whatsNew?.let { (version, highlights) ->
        com.ivor.ivormusic.ui.settings.WhatsNewSheet(
            version = version,
            highlights = highlights,
            onDismiss = {
                updatePrompts.markWhatsNewSeen(BuildConfig.VERSION_NAME)
                whatsNew = null
            }
        )
    }
    (updateResult as? UpdateResult.UpdateAvailable)?.takeIf { showUpdatePrompt && whatsNew == null }?.let { update ->
        val highlights = remember(update.releaseNotes) {
            com.ivor.ivormusic.data.ReleaseHighlights.fromReleaseBody(update.releaseNotes)
        }
        // Every way out of the dialog is recorded, so it comes back in two
        // days rather than on the next launch.
        val closePrompt = {
            updatePrompts.markPrompted(update.latestVersion)
            showUpdatePrompt = false
        }
        com.ivor.ivormusic.ui.settings.UpdatePromptDialog(
            installedVersion = com.ivor.ivormusic.data.ReleaseHighlights.releaseVersion(BuildConfig.VERSION_NAME),
            latestVersion = update.latestVersion,
            highlights = highlights,
            onUpdate = {
                closePrompt()
                // The same hand-off the update screen makes. When nothing can
                // take the link, that screen is where the reason is explained.
                val url = UpdateRepository.findBestApk(update.apkAssets)?.downloadUrl ?: update.htmlUrl
                if (!updateContext.openExternal(url)) onNavigateToUpdate()
            },
            onDetails = {
                closePrompt()
                onNavigateToUpdate()
            },
            onLater = closePrompt
        )
    }

    // How much clearance bottom-anchored UI needs above the nav bar inset to
    // stay clear of the floating overlays: the nav pill always, the music
    // pill (top edge at 180dp) and/or the video mini player (top edge at
    // 188dp, stacked to 284dp when the music pill is also alive). Animated so
    // FABs glide instead of jumping when a mini player appears.
    // In video mode the video bar alone is shown; see isMusicMiniParked.
    val musicMiniParked = com.ivor.ivormusic.ui.player.isMusicMiniParked(
        videoMode = videoMode,
        hasVideoMiniPlayer = hasVideoMiniPlayer,
        musicPlayWhenReady = playWhenReady,
    )
    // Koda Cloud: while another of the profile's devices plays and this one
    // doesn't, its pill ("Playing on <device>") stands where the music pill
    // would, as Koda for iPhone's mini player does.
    val liveState by com.ivor.ivormusic.cloud.CloudLive.state.collectAsState()
    val liveRemote = liveState.remote
    var liveRemoteSheet by remember { mutableStateOf<String?>(null) }

    // An album from Classic's Recent albums or Spotlight's rotation: a device
    // album has a page of its own in the Library, opened by name; a streaming
    // one opens its release page, else plays the songs heard from it.
    fun openRecentAlbum(album: RecentAlbum) {
        if (album.source == com.ivor.ivormusic.data.SongSource.LOCAL) {
            noteLibraryReturn()
            viewedAlbumFromPlayer = album.title
            selectedTab = 2
            return
        }
        scope.launch {
            val page = viewModel.resolveRecentAlbum(album)
            // The resolve can take a network round trip; if the user has
            // moved on, a late jump to Library would yank them away.
            if (selectedTab != 0 || videoMode) return@launch
            if (page != null) {
                noteLibraryReturn()
                viewedPlaylistFromHome = page
                selectedTab = 2
            } else {
                val queue = viewModel.recentAlbumQueue(album)
                if (queue.isNotEmpty()) {
                    playerViewModel.playQueue(queue)
                    showPlayerSheet = true
                }
            }
        }
    }
    val showsLiveRemote = liveRemote != null && !musicMiniParked && !showPlayerSheet
    val musicPillVisible = (currentSong != null || liveRemote != null) && !musicMiniParked
    // From 600dp across, navigation moves to a rail on the start edge and the
    // page starts where the rail ends. The horizontal safe-drawing inset is
    // taken here too: a phone on its side has its cutout and (with three-button
    // navigation) its system bar on the left or right, which a portrait-only
    // app never had to think about.
    val windowLayout = com.ivor.ivormusic.ui.theme.currentWindowLayout()
    val useRail = windowLayout.usesNavigationRail
    val shellLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val safeHorizontalInsets = com.ivor.ivormusic.ui.theme.safeHorizontalInsets().asPaddingValues()
    val safeStartInset = safeHorizontalInsets.calculateStartPadding(shellLayoutDirection)
    val safeEndInset = safeHorizontalInsets.calculateEndPadding(shellLayoutDirection)
    val contentStartInset = safeStartInset + when {
        !useRail -> 0.dp
        nonExpressiveNavigationBar -> HOME_STANDARD_RAIL_RESERVE
        else -> HOME_FLOATING_RAIL_RESERVE
    }
    val contentEndInset = safeEndInset
    // The pages themselves run past the camera cutout on the end edge: on a
    // phone on its side the notch is a small hole, and keeping the whole page
    // clear of it left an empty band down that side. A system bar there
    // (three-button navigation) is still kept clear. The start edge needs
    // nothing new, since the rail already stands between the cutout and the
    // page, and the floating chrome (rail, mini player, the shell top bar)
    // keeps the full safe area.
    val pageEndInset = WindowInsets.systemBars
        .only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)
        .asPaddingValues()
        .calculateEndPadding(shellLayoutDirection)
    // The standard non-expressive NavigationBar is 80dp tall. The expressive
    // toolbar occupies 84dp including its bottom breathing room. Keep the same
    // clearance above either variant so overlaid controls do not jump or
    // collide when this preference changes. With a rail there is no bar at the
    // bottom at all, and the pill rests just above the system inset.
    val navigationOverlayInset = when {
        useRail -> 0.dp
        nonExpressiveNavigationBar -> 84.dp
        else -> 88.dp
    }
    val miniPlayerCollapsedSpacing = when {
        useRail -> 12.dp
        nonExpressiveNavigationBar -> 96.dp
        else -> 100.dp
    }
    // Only the floating toolbar hides on scroll; the standard NavigationBar
    // stays pinned, so there is nothing for the pill to follow there, and a
    // rail never hides.
    val miniPlayerFollowDistancePx = with(androidx.compose.ui.platform.LocalDensity.current) {
        if (nonExpressiveNavigationBar || useRail) 0f
        else (miniPlayerCollapsedSpacing - MINI_PLAYER_RESTING_GAP).toPx()
    }
    val miniPlayerFollowOffsetPx: () -> Float = {
        miniPlayerFollowDistancePx * floatingToolbarState.hiddenFraction()
    }
    // Whether the music pill is closed into its bubble. A latch with two
    // different distances rather than the toolbar's own hidden fraction: the
    // toolbar comes back on the first pixel of an upward scroll, which is
    // right for navigation and made the pill open and close on every small
    // correction. [scar October 2026] It closes after a short scroll down and
    // opens after a deliberate scroll up, or as soon as the list is back
    // where the downward scroll began - which is what opens it at the top of
    // a list, where there is no further up to scroll.
    val bubbleDensity = androidx.compose.ui.platform.LocalDensity.current
    val miniBubbleCollapsePx = with(bubbleDensity) { MINI_BUBBLE_COLLAPSE_SCROLL.toPx() }
    val miniBubbleExpandPx = with(bubbleDensity) { MINI_BUBBLE_EXPAND_SCROLL.toPx() }
    var miniBubble by remember { mutableStateOf(false) }
    // Keyed on the tab: the scroll total is shared by every tab's list, so a
    // new tab starts as a pill, measured from wherever the total stands.
    LaunchedEffect(floatingToolbarState, selectedTab, videoMode) {
        miniBubble = false
        // The content offset falls as the list scrolls down and rises as it
        // scrolls up. `turn` is the furthest point of the current run.
        var turn = floatingToolbarState.contentOffset
        var downRunStart = turn
        androidx.compose.runtime.snapshotFlow { floatingToolbarState.contentOffset }.collect { offset ->
            if (!miniBubble) {
                if (offset > turn) turn = offset
                if (turn - offset >= miniBubbleCollapsePx) {
                    downRunStart = turn
                    turn = offset
                    miniBubble = true
                }
            } else {
                if (offset < turn) turn = offset
                if (offset - turn >= miniBubbleExpandPx || offset >= downRunStart) {
                    turn = offset
                    miniBubble = false
                }
            }
        }
    }
    // Only the floating toolbar feeds that scroll total; a pinned navigation
    // bar or a rail leaves the pill a pill.
    //
    // The user can also pin it either way: never a bubble, or always one.
    // Always still needs the floating toolbar, for the same reason.
    val miniShrinkContext = androidx.compose.ui.platform.LocalContext.current
    val miniShrink = remember(miniShrinkContext) {
        com.ivor.ivormusic.data.ThemePreferences(miniShrinkContext)
    }.miniPlayerCustomization.collectAsState().value.shrink
    val miniBubbleWanted = when (miniShrink) {
        com.ivor.ivormusic.data.MiniPlayerShrink.NEVER -> false
        com.ivor.ivormusic.data.MiniPlayerShrink.ALWAYS -> true
        com.ivor.ivormusic.data.MiniPlayerShrink.ON_SCROLL -> miniBubble
    }
    val miniBubbleFraction = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (miniBubbleWanted && !nonExpressiveNavigationBar && !useRail) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "miniBubbleFraction"
    )
    val bottomOverlayInset by androidx.compose.animation.core.animateDpAsState(
        targetValue = when {
            musicPillVisible && hasVideoMiniPlayer -> navigationOverlayInset + 196.dp
            hasVideoMiniPlayer -> navigationOverlayInset + 108.dp
            musicPillVisible -> navigationOverlayInset + 100.dp
            else -> navigationOverlayInset
        },
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "bottomOverlayInset"
    )
    // The same clearance as it moves, for a bar that floats above the content
    // and should follow the overlays rather than stand over the gap they
    // leave: down to the screen edge as the toolbar hides, and beside the
    // music bubble once the pill has closed into it. With the video mini bar
    // up, or a pinned bar or rail, nothing moves and it is the resting inset.
    val overlaysMove by rememberUpdatedState(
        !nonExpressiveNavigationBar && !useRail && !hasVideoMiniPlayer
    )
    val overlayNavInset by rememberUpdatedState(navigationOverlayInset)
    val overlayHasMusicPill by rememberUpdatedState(musicPillVisible)
    val overlayRestingInset = rememberUpdatedState(bottomOverlayInset)
    val bottomOverlayMotion = remember(floatingToolbarState, bubbleDensity) {
        com.ivor.ivormusic.ui.components.BottomOverlayMotion(
            bottomPx = {
                with(bubbleDensity) {
                    val resting = overlayRestingInset.value
                    if (!overlaysMove) {
                        resting.toPx()
                    } else {
                        val hidden = floatingToolbarState.hiddenFraction()
                        val bubble = miniBubbleFraction.value.coerceIn(0f, 1f)
                        val nav = overlayNavInset.toPx()
                        val base = nav + (MINI_PLAYER_RESTING_GAP.toPx() - nav) * hidden
                        // The pill rides down with the toolbar and closes the
                        // gap between them as it goes.
                        val pill = (resting.toPx() - nav) * (1f - 0.12f * hidden) * (1f - bubble)
                        base + pill
                    }
                }
            },
            endInsetPx = {
                if (!overlaysMove || !overlayHasMusicPill) 0f
                else with(bubbleDensity) {
                    MINI_BUBBLE_END_RESERVE.toPx() * miniBubbleFraction.value.coerceIn(0f, 1f)
                }
            }
        )
    }
    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // The one inset every tab list scrolls inside, top and bottom. It belongs
    // in each list's contentPadding and never on a parent modifier: padding a
    // scroll container shrinks its viewport, so content is clipped at the
    // status bar instead of passing under it, and the top of the screen reads
    // as a system title bar. The bottom already worked this way.
    val listContentPadding = PaddingValues(
        top = statusBarInset + if (videoShellTopBar) VIDEO_SHELL_TOP_BAR_HEIGHT else 0.dp,
        bottom = bottomOverlayInset + navBarInset + 16.dp
    )

    // Use Box overlay instead of Scaffold for truly floating navbar
    androidx.compose.runtime.CompositionLocalProvider(
        com.ivor.ivormusic.ui.components.LocalBottomOverlayInset provides bottomOverlayInset,
        com.ivor.ivormusic.ui.components.LocalBottomOverlayMotion provides bottomOverlayMotion,
        com.ivor.ivormusic.ui.profile.LocalOpenAccountSwitcher provides { showAccountSheet = true }
    ) {
    // Experiment: flick between the main tabs with a swipe, same contract as
    // the channel page - a fast horizontal flick moves to the next/previous
    // visible destination and the existing AnimatedContent slide carries it,
    // so there is deliberately no follow-the-finger pager here. Observe-only:
    // nothing is consumed, taps and vertical scrolling are untouched. The flick
    // gates (fast, far, horizontal) alone did not keep shelf browsing or the
    // mini player's swipes from tripping it, so a gesture any child consumed
    // is never a tab flick. Uses the nav bar's own destination order, so hidden
    // destinations are never landed on.
    //
    // That alone made the gesture close to dead on music Home, which is mostly
    // shelves: nearly every swipe starts on one. So a shelf hands the flick on
    // the way a carousel inside a pager does - it scrolls first, and only a
    // flick it had nowhere to go with (already at its end in that direction)
    // reaches the tabs. That arrives through nested scroll as delta the shelf
    // left unconsumed; the mini player's swipes are not scrollables and never
    // dispatch it, so they stay excluded.
    val gestureHaptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val gestureDensity = LocalDensity.current
    val gestureTabIds = if (videoMode) {
        videoHomeConfiguration.orderedVisibleDestinations.map { it.tabId }
    } else {
        listOf(0, 1, 2)
    }
    val flickToTab: (towardNext: Boolean) -> Unit = { towardNext ->
        val index = gestureTabIds.indexOf(selectedTab)
        val target = if (towardNext) gestureTabIds.getOrNull(index + 1)
        else gestureTabIds.getOrNull(index - 1)
        if (target != null && target != selectedTab) {
            gestureHaptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            selectedTab = target
        }
    }
    val currentFlickToTab by rememberUpdatedState(flickToTab)
    val shelfEdgeFlick = remember(gestureDensity) {
        object : NestedScrollConnection {
            val minDistancePx = with(gestureDensity) { 72.dp.toPx() }
            val minVelocityPx = with(gestureDensity) { 600.dp.toPx() }
            // Any real movement of the shelf means the swipe was browsing it.
            val slackPx = with(gestureDensity) { 2.dp.toPx() }
            var shelfMovedX = 0f
            var leftoverX = 0f

            fun reset() {
                shelfMovedX = 0f
                leftoverX = 0f
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput) {
                    shelfMovedX += kotlin.math.abs(consumed.x)
                    leftoverX += available.x
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val edgeFlick = shelfMovedX <= slackPx &&
                    kotlin.math.abs(leftoverX) >= minDistancePx &&
                    kotlin.math.abs(available.x) >= minVelocityPx &&
                    (available.x < 0f) == (leftoverX < 0f)
                val towardNext = leftoverX < 0f
                reset()
                if (edgeFlick) currentFlickToTab(towardNext)
                return Velocity.Zero
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .then(
                if (nonExpressiveNavigationBar || useRail || !barHidesOnScroll) Modifier
                else Modifier.nestedScroll(floatingToolbarScrollBehavior)
            )
            .nestedScroll(shelfEdgeFlick)
            .pointerInput(selectedTab, videoMode, gestureTabIds) {
                val minDistancePx = with(gestureDensity) { 96.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // A drag that ended without a fling never reaches
                    // onPostFling, so each gesture starts from a clean slate.
                    shelfEdgeFlick.reset()
                    var totalX = 0f
                    var totalY = 0f
                    val startTime = down.uptimeMillis
                    var endTime = startTime
                    var aborted = false
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1) {
                            aborted = true
                            break
                        }
                        // A child claimed this gesture: a shelf or carousel
                        // scrolling, the mini player's swipe-to-skip or its
                        // drag to dismiss. Their drag detectors consume every
                        // move once past touch slop (even at a list's end),
                        // and children see the Main pass before this parent,
                        // so a consumed change means the swipe was theirs.
                        if (event.changes.any { it.isConsumed }) {
                            aborted = true
                            break
                        }
                        for (change in event.changes) {
                            totalX += change.position.x - change.previousPosition.x
                            totalY += change.position.y - change.previousPosition.y
                        }
                        endTime = event.changes.firstOrNull()?.uptimeMillis ?: endTime
                        if (event.changes.all { !it.pressed }) break
                    }
                    if (aborted) return@awaitEachGesture
                    val duration = endTime - startTime
                    if (duration in 1..400 &&
                        kotlin.math.abs(totalX) >= minDistancePx &&
                        kotlin.math.abs(totalX) >= 1.5f * kotlin.math.abs(totalY)
                    ) {
                        flickToTab(totalX < 0f)
                    }
                }
            }
    ) {
        // Main content
        if (!loadLocalSongs || permissionState.isGranted) {
            androidx.compose.animation.AnimatedContent(
                modifier = Modifier.padding(start = contentStartInset, end = pageEndInset),
                // Keyed on the mode as well as the tab so the spec below can
                // tell a tab move from a mode switch. They deserve different
                // motion and used to share one.
                targetState = HomeTabKey(selectedTab, videoMode),
                label = "TabTransition",
                transitionSpec = {
                    // A mode switch cross-fades. Both Homes draw their header
                    // in the same place, so sliding the page sideways drags
                    // that header off with it and reads as the whole chrome
                    // leaving - when nothing about it was supposed to move.
                    // A fade leaves it apparently stationary.
                    // The page being left also grows a touch as it goes, the
                    // morph the mode swap has always had.
                    if (initialState.videoMode != targetState.videoMode) {
                        return@AnimatedContent androidx.compose.animation.fadeIn(
                            androidx.compose.animation.core.tween(220)
                        ) togetherWith (androidx.compose.animation.fadeOut(
                            androidx.compose.animation.core.tween(180)
                        ) + androidx.compose.animation.scaleOut(
                            targetScale = 1.05f,
                            animationSpec = androidx.compose.animation.core.tween(durationMillis = 220)
                        ))
                    }
                    val initialRank = visualTabOrder.indexOf(initialState.tab).takeIf { it >= 0 }
                        ?: initialState.tab
                    val targetRank = visualTabOrder.indexOf(targetState.tab).takeIf { it >= 0 }
                        ?: targetState.tab
                    val direction = if (targetRank > initialRank) 1 else -1
                    if (direction > 0) {
                        // Moving forward (Right): New enters from Right, Old leaves to Left
                        (androidx.compose.animation.slideInHorizontally { width -> width } + 
                                androidx.compose.animation.fadeIn()) togetherWith
                                (androidx.compose.animation.slideOutHorizontally { width -> -width / 3 } + 
                                        androidx.compose.animation.fadeOut())
                    } else {
                        // Moving backward (Left): New enters from Left, Old leaves to Right
                        (androidx.compose.animation.slideInHorizontally { width -> -width / 3 } + 
                                androidx.compose.animation.fadeIn()) togetherWith
                                (androidx.compose.animation.slideOutHorizontally { width -> width } + 
                                        androidx.compose.animation.fadeOut())
                    }
                }
            ) { tabKey ->
                val targetTab = tabKey.tab
                // Each page draws the mode it was keyed on, never the live one.
                // A mode switch keeps the page being left composed until its
                // fade ends; reading the live mode there made it rebuild itself
                // as the mode being entered, so two lists shared one
                // LazyListState for the length of the transition. The state
                // binds to whichever list attached last and is not handed back
                // when that list is disposed, so if the survivor was the other
                // one it stopped scrolling until the tab was rebuilt: every
                // drag reached it and remeasured a list no longer on screen.
                // [scar October 2026, read out of a heap dump of a stuck Home]
                @Suppress("NAME_SHADOWING")
                val videoMode = tabKey.videoMode
                when (targetTab) {
                    0 -> {
                        videoMode.let { videoModeContent ->
                            // Video Mode: Show video content
                            if (videoModeContent && localOnly) {
                                com.ivor.ivormusic.ui.components.LocalOnlyNotice(
                                    subtitle = stringResource(R.string.local_only_video_mode_subtitle),
                                    onOpenSettings = onNavigateToSettings
                                )
                            } else if (videoModeContent) {
                                VideoHomeContent(
                                    compact = compactVideoHome,
                                    inlinePreviews = inlinePreviews,
                                    // Recommendations off: a shuffle across the
                                    // followed channels' histories rather than a
                                    // second copy of the Subscriptions tab.
                                    videos = if (videoHomeConfiguration.recommendationsEnabled) {
                                        trendingVideos
                                    } else {
                                        subscriptionMix
                                    },
                                    isLoading = if (videoHomeConfiguration.recommendationsEnabled) {
                                        isVideoLoading
                                    } else {
                                        isSubscriptionMixLoading
                                    },
                                    isOffline = isVideoHomeOffline,
                                    downloadedVideos = downloadedVideos,
                                    onVideoClick = { video ->
                                        // Navigate to video player screen
                                        onNavigateToVideoPlayer(video)
                                    },
                                    onDownloadedVideoClick = { video ->
                                        onPlayDownloadedVideos(downloadedVideos, video)
                                    },
                                    shortsEnabled = shortsEnabled,
                                    shorts = if (shortsEnabled) shortsFeed else emptyList(),
                                    onShortClick = { index -> onOpenShorts(shortsFeed, index) },
                                    onOpenShorts = onOpenShorts,
                                    // Without this the long-press sheet loses
                                    // its whole queue section, on the one feed
                                    // people spend the most time in.
                                    onEnqueueVideo = onEnqueueVideo,
                                    onOpenChannel = onOpenChannel,
                                    onProfileClick = onProfileClick,
                                    onSettingsClick = onNavigateToSettings,
                                    onDownloadsClick = onNavigateToDownloads,
                                    onRefresh = { viewModel.refreshVideos() },
                                    recommendationsEnabled =
                                        videoHomeConfiguration.recommendationsEnabled,
                                    isDarkMode = isDarkMode,
                                    contentPadding = listContentPadding,
                                    viewModel = viewModel,
                                    videoMode = videoMode,
                                    onVideoModeToggle = onVideoModeToggle,
                                    showModeToggle = showModeToggle,
                                    modeToggleState = modeToggleState,
                                    listState = videoHomeScrollState
                                )
                            }
                            else {
                                // Spin, the wheel, rides over whichever music
                                // Home is showing as a child page: back peels it
                                // away to the Home underneath. Declared here so
                                // leaving the tab closes it, as it closes a
                                // Library sub-screen.
                                var spinOpen by remember { mutableStateOf(false) }
                                var spinSource by remember { mutableStateOf(SpinSource.Mix) }
                                com.ivor.ivormusic.ui.components.PredictiveBackStack(
                                    childOpen = spinOpen,
                                    onBack = { spinOpen = false },
                                    background = {
                                        // Music Mode, Spotlight: the shortcut-grid and
                                        // shelves alternative. Same flows, same overlays,
                                        // same tab system - only the composition of this one
                                        // tab differs, which is the move the video toggle
                                        // already established.
                                        // Offline, both Homes lead with what will
                                        // play: downloads, then fully cached songs.
                                        val homeOnline by viewModel.isOnline.collectAsState()
                                        val homeReadyOffline by viewModel.readyOffline.collectAsState()
                                        val homeDownloads by viewModel.downloadedSongs.collectAsState()
                                        // The cache changes as a side effect of
                                        // listening, so it is re-read each time the
                                        // connection goes, not held from earlier.
                                        LaunchedEffect(homeOnline) {
                                            if (!homeOnline) viewModel.refreshReadyOffline()
                                        }
                                        val homeOfflineSongs = remember(homeDownloads, homeReadyOffline) {
                                            (homeDownloads + homeReadyOffline.songs).distinctBy { it.id }
                                        }
                                        if (spotlightHome) {
                                            val spotlightPlaylists by viewModel.musicModePlaylists.collectAsState()
                                            val spotlightLiked by viewModel.likedSongs.collectAsState()
                                            SpotlightHomeContent(
                                                hiddenSections = homeNavigation.hiddenHomeSections,
                                                songs = songs,
                                                recentlyPlayed = recentlyPlayed,
                                                likedSongs = spotlightLiked,
                                                playlists = spotlightPlaylists,
                                                isInitialLoading = isLoading && songs.isEmpty(),
                                                onSongLongPress = { song -> songOptionsTarget = song },
                                                onSongClick = { song ->
                                                    playerViewModel.playQueue(songs, song)
                                                    showPlayerSheet = true
                                                },
                                                onPlaySongs = { queue, start ->
                                                    playerViewModel.playQueue(queue, start)
                                                    showPlayerSheet = true
                                                },
                                                onRecentClick = { song ->
                                                    playerViewModel.playQueue(recentlyPlayed, song)
                                                    showPlayerSheet = true
                                                },
                                                // Playlist detail lives in LibraryContent, so
                                                // Spotlight hands the playlist over and
                                                // switches tab: the Library opens straight
                                                // onto it, the same deep-link shape the
                                                // player already uses for artists.
                                                onPlaylistClick = { playlist ->
                                                    noteLibraryReturn()
                                                    viewedPlaylistFromHome = playlist
                                                    selectedTab = 2
                                                },
                                                onOpenLiked = {
                                                    noteLibraryReturn()
                                                    viewedPlaylistFromHome = com.ivor.ivormusic.data.PlaylistDisplayItem(
                                                        context.getString(R.string.liked_songs), "LM", "You", spotlightLiked.size, null
                                                    )
                                                    selectedTab = 2
                                                },
                                                onShowAllInLibrary = {
                                                    noteLibraryReturn()
                                                    selectedTab = 2
                                                },
                                                onSpinClick = { source ->
                                                    spinSource = source
                                                    spinOpen = true
                                                },
                                                onProfileClick = onProfileClick,
                                                onSettingsClick = onNavigateToSettings,
                                                onDownloadsClick = onNavigateToDownloads,
                                                isDarkMode = isDarkMode,
                                                contentPadding = listContentPadding,
                                                viewModel = viewModel,
                                                excludedFolders = excludedFolders,
                                                manualScan = manualScan,
                                                videoMode = videoMode,
                                                onVideoModeToggle = onVideoModeToggle,
                                                showModeToggle = showModeToggle,
                                                modeToggleState = modeToggleState,
                                                listState = musicHomeScrollState,
                                                filter = spotlightFilter,
                                                onFilterChange = { spotlightFilter = it },
                                                isOffline = !homeOnline,
                                                offlineSongs = homeOfflineSongs,
                                                onRecentAlbumClick = { album -> openRecentAlbum(album) },
                                                onOpenLiveDevice = { id -> liveRemoteSheet = id },
                                            )
                                        } else {
                                            // Music Mode: Show original content. The first load
                                            // renders the real screen with placeholders in the
                                            // data-backed sections rather than a full-screen
                                            // spinner - the top bar, titles and nav have
                                            // nothing to wait for.
                                            val classicPlaylists by viewModel.musicModePlaylists.collectAsState()
                                            val classicRecentAlbums by viewModel.recentAlbums.collectAsState()
                                            val classicLiked by viewModel.likedSongs.collectAsState()
                                            val classicTopArtists by viewModel.topArtists.collectAsState()
                                            val classicArtistPhotos by viewModel.artistPhotos.collectAsState()
                                            val classicSpeedDial by viewModel.speedDial.collectAsState()
                                            val classicWeek by viewModel.weekListening.collectAsState()
                                            YourMixContent(
                                                weekListening = classicWeek,
                                                likedCount = classicLiked.size,
                                                // Straight onto the likes, as the Library's
                                                // own Liked row opens them.
                                                onLikedClick = {
                                                    noteLibraryReturn()
                                                    viewedPlaylistFromHome = com.ivor.ivormusic.data.PlaylistDisplayItem(
                                                        context.getString(R.string.liked_songs), "LM", "You", classicLiked.size, null
                                                    )
                                                    selectedTab = 2
                                                },
                                                topArtists = classicTopArtists,
                                                artistPhotos = classicArtistPhotos,
                                                onArtistClick = { artist -> viewModel.requestArtistPage(artist.name) },
                                                isOffline = !homeOnline,
                                                offlineSongs = homeOfflineSongs,
                                                onOfflineSongClick = { song ->
                                                    playerViewModel.playQueue(homeOfflineSongs, song)
                                                    showPlayerSheet = true
                                                },
                                                recentAlbums = classicRecentAlbums,
                                                onRecentAlbumClick = { album -> openRecentAlbum(album) },
                                                songs = songs,
                                                isInitialLoading = isLoading && songs.isEmpty(),
                                                recentlyPlayed = recentlyPlayed,
                                                playlists = classicPlaylists,
                                                // The same Library hand-off Spotlight uses.
                                                onPlaylistClick = { playlist ->
                                                    noteLibraryReturn()
                                                    viewedPlaylistFromHome = playlist
                                                    selectedTab = 2
                                                },
                                                onRecentClick = { song ->
                                                    // Resume from the history rail: the
                                                    // recents are the queue, not the mix.
                                                    playerViewModel.playQueue(recentlyPlayed, song)
                                                    showPlayerSheet = true
                                                },
                                                speedDial = classicSpeedDial,
                                                onSpeedDialClick = { song ->
                                                    playerViewModel.playQueue(classicSpeedDial, song)
                                                    showPlayerSheet = true
                                                },
                                                hiddenSections = homeNavigation.hiddenHomeSections,
                                                onShowAllInLibrary = { selectedTab = 2 },
                                                onSpinClick = {
                                                    spinSource = SpinSource.Mix
                                                    spinOpen = true
                                                },
                                                onSongLongPress = { song -> songOptionsTarget = song },
                                                onSongClick = { song ->
                                                    playerViewModel.playQueue(songs, song)
                                                    showPlayerSheet = true
                                                },
                                                onPlayClick = {
                                                    if (songs.isNotEmpty()) {
                                                        playerViewModel.playQueue(songs)
                                                        showPlayerSheet = true
                                                    }
                                                },
                                                onProfileClick = onProfileClick,
                                                onSettingsClick = onNavigateToSettings,
                                                onDownloadsClick = onNavigateToDownloads,
                                                isDarkMode = isDarkMode,
                                                contentPadding = listContentPadding,
                                                viewModel = viewModel,
                                                excludedFolders = excludedFolders,
                                                manualScan = manualScan,
                                                videoMode = videoMode,
                                                onVideoModeToggle = onVideoModeToggle,
                                                showModeToggle = showModeToggle,
                                                modeToggleState = modeToggleState,
                                                listState = musicHomeScrollState
                                            )
                                        }
                                    }
                                ) { committedByGesture ->
                                    SpinOverlay(
                                        open = spinOpen,
                                        committedByGesture = committedByGesture,
                                        initialSource = spinSource,
                                        mix = songs,
                                        recent = recentlyPlayed,
                                        viewModel = viewModel,
                                        contentPadding = listContentPadding,
                                        onPlay = { queue, start ->
                                            playerViewModel.playQueue(queue, start)
                                            showPlayerSheet = true
                                        },
                                        onSongLongPress = { song -> songOptionsTarget = song },
                                        onBack = { spinOpen = false }
                                    )
                                }
                            }
                        }
                    }
                    1 -> if (videoMode && localOnly) {
                        com.ivor.ivormusic.ui.components.LocalOnlyNotice(
                            subtitle = stringResource(R.string.local_only_video_search_subtitle),
                            onOpenSettings = onNavigateToSettings
                        )
                    } else SearchContent(
                        songs = songs,
                        onSongClick = { song ->
                            // Fallback: Pass all songs to enable Next/Previous navigation
                            playerViewModel.playQueue(songs, song)
                            showPlayerSheet = true
                        },
                        onPlayQueue = { songList, song ->
                            // Use the visible song list (YouTube results or filtered local songs)
                            playerViewModel.playQueue(songList, song)
                            showPlayerSheet = true
                        },
                        // Wired explicitly even though the parameter has a
                        // default: the default plays in order, and search
                        // opens artists and playlists whose Shuffle buttons
                        // would otherwise have quietly stopped shuffling here
                        // while working everywhere else.
                        onShuffleQueue = { songList ->
                            playerViewModel.playQueueShuffled(songList)
                            showPlayerSheet = true
                        },
                        onPlayRadio = { song ->
                            playerViewModel.playSongRadio(song)
                            showPlayerSheet = true
                        },
                        onVideoClick = { video ->
                            // Navigate to video player screen
                            onNavigateToVideoPlayer(video)
                        },
                        onPlayVideoQueue = onPlayVideoQueue,
                        onEnqueueVideo = onEnqueueVideo,
                        onProfileClick = onProfileClick,
                        onOpenChannel = onOpenChannel,
                        onSongLongPress = { song -> songOptionsTarget = song },
                        onEnqueueSong = { song, playNext ->
                            if (playNext) playerViewModel.playNext(song)
                            else playerViewModel.addToQueue(song)
                        },
                        contentPadding = listContentPadding,
                        viewModel = viewModel,
                        isDarkMode = isDarkMode,
                        videoMode = videoMode,
                        localOnly = localOnly,
                        requestInitialFocus = homeNavigation.searchOpensKeyboard &&
                            !hasExpandedVideoPlayer && !showPlayerSheet,
                        requestKeyboardFocus = keyboardSearchFocus,
                        onKeyboardFocusConsumed = { keyboardSearchFocus = false },
                        listState = if (videoMode) videoSearchScrollState else musicSearchScrollState
                    )
                    2 -> {
                        if (videoMode && localOnly) {
                            com.ivor.ivormusic.ui.components.LocalOnlyNotice(
                                subtitle = stringResource(R.string.local_only_subscriptions_subtitle),
                                onOpenSettings = onNavigateToSettings
                            )
                        } else if (videoMode) {
                            com.ivor.ivormusic.ui.video.SubscriptionsContent(
                                viewModel = viewModel,
                                onEnqueueVideo = onEnqueueVideo,
                                onVideoClick = { video ->
                                    onNavigateToVideoPlayer(video)
                                },
                                onLoginClick = { showAuthDialog = true },
                                onOpenChannel = onOpenChannel,
                                onManageSubscriptions = onNavigateToSubscriptions,
                                contentPadding = listContentPadding,
                                feedListState = subscriptionsScrollState
                            )
                        } else {
                            LibraryContent(
                                songs = songs,
                                isLocalLibrary = loadLocalSongs,
                                onDownloadsClick = onNavigateToDownloads,
                                onSongClick = { song: Song ->
                                    // Pass all songs to enable Next/Previous navigation
                                    playerViewModel.playQueue(songs, song)
                                    showPlayerSheet = true
                                },
                                onPlaylistClick = { playlist: com.ivor.ivormusic.data.PlaylistDisplayItem ->
                                    // Optional: navigate to playlist detail or handled by parent
                                },
                                onPlayQueue = { songs: List<Song>, selectedSong: Song? ->
                                    playerViewModel.playQueue(songs, selectedSong)
                                    showPlayerSheet = true
                                },
                                onShuffleQueue = { songs: List<Song> ->
                                    playerViewModel.playQueueShuffled(songs)
                                    showPlayerSheet = true
                                },
                                contentPadding = listContentPadding,
                                viewModel = viewModel,
                                isDarkMode = isDarkMode,
                                initialArtist = viewedArtistFromPlayer,
                                initialArtistId = viewedArtistIdFromPlayer,
                                onInitialArtistConsumed = {
                                    viewedArtistFromPlayer = null
                                    viewedArtistIdFromPlayer = null
                                },
                                initialReturnToCaller = libraryReturnTab != null,
                                onReturnToCaller = {
                                    // The tab slide reads as going back; the
                                    // player keeps whatever state it was in.
                                    libraryReturnTab?.let { selectedTab = it }
                                    libraryReturnTab = null
                                },
                                initialPlaylist = viewedPlaylistFromHome,
                                onInitialPlaylistConsumed = { viewedPlaylistFromHome = null },
                                initialAlbum = viewedAlbumFromPlayer,
                                onInitialAlbumConsumed = { viewedAlbumFromPlayer = null },
                                onStatsClick = onNavigateToStats,
                                onOpenChannel = onOpenChannel,
                                onSongLongPress = { song -> songOptionsTarget = song },
                                onEnqueueSong = { song, playNext ->
                                    if (playNext) playerViewModel.playNext(song)
                                    else playerViewModel.addToQueue(song)
                                },
                                allSongsListState = musicLibraryScrollState
                            )
                        }
                    }
                    3 -> {
                        // Video mode only: Library (playlists, Watch Later,
                        // liked videos, watch history)
                        if (videoMode && localOnly) {
                            // With YouTube switched off the video Library is
                            // the device's own videos: playlists, history and
                            // the pinned account feeds all need a network the
                            // user has turned off, and the notice that used to
                            // stand here explained that while offering nothing.
                            val deviceVideos by viewModel.deviceVideos.collectAsState()
                            val deviceFolders by viewModel.deviceVideoFolders.collectAsState()
                            val isDeviceLoading by viewModel.isDeviceVideosLoading.collectAsState()
                            val hasScanned by viewModel.hasScannedDeviceVideos.collectAsState()
                            val videoAccess =
                                com.ivor.ivormusic.ui.components.rememberVideoMediaAccessState()
                            var deviceSort by remember {
                                mutableStateOf(com.ivor.ivormusic.data.LocalVideoSort.RECENT)
                            }
                            LaunchedEffect(videoAccess.access) {
                                if (videoAccess.isReadable) viewModel.loadDeviceVideos()
                            }
                            com.ivor.ivormusic.ui.video.DeviceVideosScreen(
                                videos = deviceVideos,
                                folders = deviceFolders,
                                access = videoAccess.access,
                                isLoading = isDeviceLoading,
                                hasScanned = hasScanned,
                                sort = deviceSort,
                                onSortChange = { deviceSort = it },
                                onRequestAccess = { videoAccess.launchRequest() },
                                onRefresh = { viewModel.loadDeviceVideos() },
                                onPlay = onPlayDeviceVideos,
                                // The top inset is spent by the header below,
                                // so the list must not pay it a second time.
                                contentPadding = PaddingValues(
                                    bottom = listContentPadding.calculateBottomPadding()
                                ),
                                topBar = {
                                    Column {
                                    com.ivor.ivormusic.ui.video.DownloadedContentLibraryCard(
                                        onClick = onNavigateToDownloads,
                                        modifier = Modifier.padding(
                                            start = 16.dp, end = 16.dp,
                                            top = listContentPadding.calculateTopPadding()
                                        )
                                    )
                                    Text(
                                        text = stringResource(R.string.dv_on_this_device),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(
                                            start = 20.dp,
                                            end = 20.dp,
                                            top = 12.dp,
                                            bottom = 8.dp
                                        )
                                    )
                                    }
                                },
                                folderTopBar = { title, onBack ->
                                    com.ivor.ivormusic.ui.video.DeviceFolderTopBar(
                                        title = title,
                                        onBack = onBack,
                                        modifier = Modifier.padding(
                                            top = listContentPadding.calculateTopPadding()
                                        )
                                    )
                                }
                            )
                        } else if (videoMode) {
                            com.ivor.ivormusic.ui.video.VideoLibraryContent(
                                onOpenDownloads = onNavigateToDownloads,
                                viewModel = viewModel,
                                onOpenChannel = onOpenChannel,
                                onVideoClick = { video ->
                                    onNavigateToVideoPlayer(video)
                                },
                                onPlayQueue = onPlayVideoQueue,
                                onPlayDeviceVideos = onPlayDeviceVideos,
                                onLoginClick = { showAuthDialog = true },
                                contentPadding = listContentPadding,
                                onEnqueueVideo = onEnqueueVideo,
                                initialPlaylist = viewedVideoPlaylistFromHome,
                                onInitialPlaylistConsumed = { viewedVideoPlaylistFromHome = null },
                                rootListState = videoLibraryScrollState
                            )
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.permission_required_title), color = MaterialTheme.colorScheme.onBackground)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { permissionState.launchPermissionRequest() }) {
                        Text(stringResource(R.string.action_grant_permission))
                    }
                }
            }
        }
        
        // Playlist Loading Overlay
        if (isPlaylistLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(enabled = false) {}, // Block clicks
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(48.dp),
                    color = Color.White
                )
            }
        }
        
        // Video Home carries the account avatar, downloads and Settings, so
        // hiding that destination took the only route to them - including the
        // switch that puts Home back. The bar becomes part of the shell in
        // that configuration, above every destination rather than inside one.
        // Opaque, because the lists underneath scroll beneath it.
        // Fades rather than popping, on the same curve the mode cross-fade
        // uses, so leaving video mode does not blink the chrome out a frame
        // before the content underneath it changes.
        androidx.compose.animation.AnimatedVisibility(
            visible = videoShellTopBar,
            enter = androidx.compose.animation.fadeIn(
                androidx.compose.animation.core.tween(220)
            ),
            exit = androidx.compose.animation.fadeOut(
                androidx.compose.animation.core.tween(180)
            ),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(backgroundColor)
                    .padding(top = statusBarInset)
                    .padding(start = contentStartInset, end = contentEndInset)
            ) {
                com.ivor.ivormusic.ui.video.VideoTopBarSection(
                    onProfileClick = onProfileClick,
                    onSettingsClick = onNavigateToSettings,
                    onDownloadsClick = onNavigateToDownloads,
                    // The bell reports on the Home feed and its sheet belongs
                    // to that screen, so the shell copy leaves it out.
                    onNotificationsClick = onProfileClick,
                    viewModel = viewModel,
                    videoMode = videoMode,
                    onVideoModeToggle = onVideoModeToggle,
                    showModeToggle = showModeToggle,
                    modeToggleState = modeToggleState,
                    showNotifications = false
                )
            }
        }

        // Both navigation variants use the same destinations and interaction
        // contract. Only their Material container and item presentation differ.
        val navBarHaptics = com.ivor.ivormusic.util.rememberKodaHaptics()
        val navTabs = if (videoMode) {
            videoHomeConfiguration.orderedVisibleDestinations.map { destination ->
                when (destination) {
                    VideoHomeDestination.HOME -> Triple(
                        destination.tabId,
                        stringResource(R.string.tab_home),
                        Pair(Icons.Rounded.Home, Icons.Outlined.Home)
                    )
                    VideoHomeDestination.SEARCH -> Triple(
                        destination.tabId,
                        stringResource(R.string.tab_search),
                        Pair(Icons.Filled.Search, Icons.Outlined.Search)
                    )
                    VideoHomeDestination.SUBSCRIPTIONS -> Triple(
                        destination.tabId,
                        stringResource(R.string.tab_subs),
                        Pair(Icons.Filled.Subscriptions, Icons.Outlined.Subscriptions)
                    )
                    VideoHomeDestination.LIBRARY -> Triple(
                        destination.tabId,
                        stringResource(R.string.tab_library),
                        Pair(Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary)
                    )
                }
            }
        } else listOf(
            Triple(0, stringResource(R.string.tab_home), Pair(Icons.Rounded.Home, Icons.Outlined.Home)),
            Triple(1, stringResource(R.string.tab_search), Pair(Icons.Filled.Search, Icons.Outlined.Search)),
            Triple(2, stringResource(R.string.tab_library), Pair(Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic))
        )
        val selectNavTab: (Int) -> Unit = { index ->
            if (selectedTab == index) {
                if (currentTabScrollState.canScrollBackward) {
                    navBarHaptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    scope.launch { currentTabScrollState.scrollToTop() }
                }
            } else {
                navBarHaptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                selectedTab = index
            }
        }
        // Slide a thumb along the bar to pick a tab; the highlight follows the
        // finger and the tab opens on release. A release on the tab already
        // open does nothing - unlike a tap, it is not a scroll-to-top request.
        val navScrub = com.ivor.ivormusic.ui.components.rememberNavBarScrubState(
            tabIds = navTabs.map { it.first },
            onHoverChange = { navBarHaptics.performHapticFeedback(HapticFeedbackType.SegmentTick) },
            onCommit = { target ->
                if (target != selectedTab) {
                    navBarHaptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    selectedTab = target
                }
            }
        )

        if (useRail) {
            val railTabs = navTabs.map { (index, label, icons) ->
                HomeNavTab(index, label, icons.first, icons.second)
            }
            if (nonExpressiveNavigationBar) {
                HomeStandardRail(
                    tabs = railTabs,
                    selectedTab = selectedTab,
                    scrub = navScrub,
                    onSelect = selectNavTab,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            } else {
                HomeFloatingRail(
                    tabs = railTabs,
                    selectedTab = selectedTab,
                    scrub = navScrub,
                    onSelect = selectNavTab,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = safeStartInset + 12.dp)
                )
            }
        } else if (nonExpressiveNavigationBar) {
            NavigationBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navBarScrub(navScrub)
            ) {
                navTabs.forEach { (index, label, icons) ->
                    val selected = (navScrub.hoveredTab ?: selectedTab) == index
                    val (filledIcon, outlinedIcon) = icons
                    NavigationBarItem(
                        modifier = Modifier
                            .weight(1f)
                            .navBarScrubItem(navScrub, index),
                        selected = selected,
                        onClick = { selectNavTab(index) },
                        icon = {
                            Icon(
                                imageVector = if (selected) filledIcon else outlinedIcon,
                                contentDescription = label
                            )
                        },
                        // The standard bar names every tab unless the
                        // user asked otherwise.
                        label = if (homeNavigation.tabLabels == com.ivor.ivormusic.data.NavTabLabels.NEVER) {
                            null
                        } else {
                            { Text(label) }
                        },
                        alwaysShowLabel =
                            homeNavigation.tabLabels != com.ivor.ivormusic.data.NavTabLabels.SELECTED
                    )
                }
            }
        } else {
            // Gives way to the selection deck in the same place, so the bar
            // reads as changing what it holds rather than being replaced.
            androidx.compose.animation.AnimatedVisibility(
                visible = !songSelection.isActive,
                enter = androidx.compose.animation.fadeIn() +
                    androidx.compose.animation.scaleIn(initialScale = 0.9f),
                exit = androidx.compose.animation.fadeOut() +
                    androidx.compose.animation.scaleOut(targetScale = 0.9f),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
            HorizontalFloatingToolbar(
                expanded = true,
                scrollBehavior = if (barHidesOnScroll) floatingToolbarScrollBehavior else null,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .navBarScrub(navScrub),
                content = {
                    navTabs.forEach { (index, label, icons) ->
                        val selected = (navScrub.hoveredTab ?: selectedTab) == index
                        val (filledIcon, outlinedIcon) = icons

                        // fastSpatialSpec: snappy expressive motion — StiffnessLow
                        // springs took ~1s to settle and felt sluggish here.
                        val animatedPadding by androidx.compose.animation.core.animateDpAsState(
                            targetValue = if (selected) 20.dp else 12.dp,
                            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                            label = "padding"
                        )

                        val animatedContainerColor by androidx.compose.animation.animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            animationSpec = androidx.compose.animation.core.tween(durationMillis = 200),
                            label = "containerColor"
                        )

                        val animatedContentColor by androidx.compose.animation.animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = androidx.compose.animation.core.tween(durationMillis = 200),
                            label = "contentColor"
                        )

                        Surface(
                            selected = selected,
                            onClick = { selectNavTab(index) },
                            shape = CircleShape,
                            color = animatedContainerColor,
                            contentColor = animatedContentColor,
                            modifier = Modifier
                                .height(48.dp)
                                .navBarScrubItem(navScrub, index)
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = animatedPadding)
                                    .animateContentSize(
                                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                                    ),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) filledIcon else outlinedIcon,
                                    contentDescription = label,
                                    modifier = Modifier.size(24.dp)
                                )
                                androidx.compose.animation.AnimatedVisibility(
                                    // The floating bar names only the open
                                    // tab unless the user asked otherwise.
                                    visible = when (homeNavigation.tabLabels) {
                                        com.ivor.ivormusic.data.NavTabLabels.ALWAYS -> true
                                        com.ivor.ivormusic.data.NavTabLabels.NEVER -> false
                                        else -> selected
                                    },
                                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandHorizontally(
                                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                                    ),
                                    exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkHorizontally(
                                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
                                    )
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            )
            }
        }

        // Where the bar for picked songs stands: in the floating bar's own
        // place, and above a standard bar or the mini player beside a rail,
        // which stay where they are.
        if (!videoMode) {
            SongSelectionDeck(
                homeViewModel = viewModel,
                playerViewModel = playerViewModel,
                bottomPadding = when {
                    useRail -> 96.dp
                    nonExpressiveNavigationBar -> 92.dp
                    else -> 20.dp
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Published for the video overlay, which is drawn above the NavHost and
        // therefore above this player. Cleared on dispose as well as on
        // collapse: leaving Home while the player is open drops the remembered
        // flag here, and a stale true would keep the video bar hidden for the
        // rest of the session.
        DisposableEffect(showPlayerSheet) {
            playerViewModel.setPlayerExpanded(showPlayerSheet)
            onDispose { playerViewModel.setPlayerExpanded(false) }
        }

        // A handover from an overlay above the NavHost ("Listen as music")
        // cannot open this sheet itself, because the state that owns it lives
        // here. It asks instead, and the ask is only honoured while Home is
        // composed - the flow has no replay, so a request made from another
        // route is dropped rather than springing the player open on return.
        LaunchedEffect(playerViewModel) {
            playerViewModel.playerExpandRequests.collect {
                if (playerViewModel.currentSong.value != null) showPlayerSheet = true
            }
        }

        // Another device's pill, in the music pill's place and shape. Kept on
        // its last device while it leaves, so it fades out showing it.
        androidx.compose.animation.AnimatedVisibility(
            visible = showsLiveRemote,
            enter = androidx.compose.animation.fadeIn() +
                androidx.compose.animation.scaleIn(initialScale = 0.85f),
            exit = androidx.compose.animation.fadeOut() +
                androidx.compose.animation.scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val shownRemote = remember { mutableStateOf(liveRemote) }
            if (liveRemote != null) shownRemote.value = liveRemote
            shownRemote.value?.let { peer ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = contentStartInset, end = contentEndInset)
                        .navigationBarsPadding()
                        .padding(bottom = miniPlayerCollapsedSpacing)
                        .offset { androidx.compose.ui.unit.IntOffset(0, miniPlayerFollowOffsetPx().toInt()) },
                    contentAlignment = Alignment.Center,
                ) {
                    com.ivor.ivormusic.ui.cloud.LiveRemoteMiniPlayer(
                        peer = peer,
                        onOpen = { liveRemoteSheet = peer.id },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .let { if (useRail) it.widthIn(max = MINI_PLAYER_MAX_WIDE_WIDTH) else it }
                            .fillMaxWidth()
                            .height(68.dp),
                    )
                }
            }
        }
        liveRemoteSheet?.let { id ->
            com.ivor.ivormusic.ui.cloud.LiveRemoteSheet(id, onDismiss = { liveRemoteSheet = null })
        }
        // Play here from Spotlight's device row has no sheet open to say why
        // it failed; the sheet hosts its own while it is up.
        if (liveRemoteSheet == null) com.ivor.ivormusic.ui.cloud.LiveHandoffFailureDialog()

        // Expandable Player (Mini <-> Full Screen). Parked rather than drawn
        // while the video bar has Home to itself, unless it is open: a
        // handover can ask for it expanded, and that always wins. Another
        // device's pill (above) stands in for it while that device plays.
        androidx.compose.animation.AnimatedVisibility(
            visible = (!musicMiniParked && !showsLiveRemote) || showPlayerSheet,
            enter = androidx.compose.animation.fadeIn() +
                androidx.compose.animation.scaleIn(initialScale = 0.85f),
            exit = androidx.compose.animation.fadeOut() +
                androidx.compose.animation.scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ExpandablePlayer(
                isExpanded = showPlayerSheet,
                onExpandChange = { showPlayerSheet = it },
                currentSong = currentSong,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                playWhenReady = playWhenReady,
                progress = progressFraction,
                duration = playerViewModel.duration.collectAsState().value,
                onPlayPauseClick = { playerViewModel.togglePlayPause() },
                onNextClick = { playerViewModel.skipToNext() },
                viewModel = playerViewModel,
                ambientBackground = ambientBackground,
                artworkColors = playerArtworkColors,
                playerStyle = playerStyle,
                onPlayerStyleChange = onPlayerStyleChange,
                collapsedBottomSpacing = miniPlayerCollapsedSpacing,
                collapsedFollowOffsetPx = miniPlayerFollowOffsetPx,
                // Read in the lambda, so the bubble animating does not recompose
                // this screen.
                collapsedBubbleFraction = { miniBubbleFraction.value.coerceIn(0f, 1f) },
                collapsedStartInset = contentStartInset,
                collapsedEndInset = contentEndInset,
                collapsedMaxWidth = if (useRail) MINI_PLAYER_MAX_WIDE_WIDTH else androidx.compose.ui.unit.Dp.Unspecified,
                onWatchAsVideo = onWatchAsVideo,
                onArtistClick = { artistName ->
                    // Collapse the player and open the artist inside the music
                    // Library tab. The origin tab is remembered so back returns to
                    // it rather than stranding the user in the Library, and
                    // noteLibraryReturn() runs before goToTab because it reads
                    // videoMode to decide whether back has a tab to go to.
                    //
                    // goToTab rather than an assignment is load-bearing: the music
                    // player outlives a switch to video mode - its mini bar stays,
                    // and expanding it from there is an ordinary thing to do - and
                    // in that mode tab 2 is the Subscriptions feed, so this has to
                    // switch modes and then land, in that order. See goToTab.
                    when (val tap = com.ivor.ivormusic.ui.artist.resolveArtistTap(
                        artistName, currentSong?.artistCredits.orEmpty()
                    )) {
                        is com.ivor.ivormusic.ui.artist.ArtistTap.Open -> {
                            noteLibraryReturn()
                            showPlayerSheet = false
                            viewedArtistIdFromPlayer = tap.id
                            viewedArtistFromPlayer = tap.name
                            goToTab(2) // Music Library tab
                        }
                        // The player stays open under the question; the choice
                        // then leaves it the same way a direct tap does.
                        is com.ivor.ivormusic.ui.artist.ArtistTap.Choose -> artistChoice = tap.credits
                    }
                },
                onAlbumClick = { albumName ->
                    noteLibraryReturn()
                    showPlayerSheet = false
                    viewedAlbumFromPlayer = albumName
                    goToTab(2)
                },
                onOpenAlbum = { albumItem ->
                    // A stream's album opens the playlist detail the same way a
                    // Spotlight shelf does: hand it over and switch tab.
                    noteLibraryReturn()
                    showPlayerSheet = false
                    viewedPlaylistFromHome = albumItem
                    goToTab(2)
                },
            )
        }
        
        // Update available indicator. Anchored bottom-start above the floating
        // overlays (shared bottomOverlayInset) rather than the top bar, where it
        // used to sit on top of the settings/profile icons.
        androidx.compose.animation.AnimatedVisibility(
            visible = updateResult is UpdateResult.UpdateAvailable,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(
                initialScale = 0.8f,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
            ),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(
                targetScale = 0.8f
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 20.dp + contentStartInset, bottom = bottomOverlayInset + 8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    // The pill is the way back to the dialog it replaced as
                    // the first thing an update shows.
                    .clickable { showUpdatePrompt = true },
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.update_badge_version, latestVersion),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // The Koda profile, over everything on Home including the mini
        // player and the navigation bar: it is a full screen, hosted here
        // rather than on a route because the switcher sheet it hands to
        // lives in this composable.
        androidx.compose.animation.AnimatedVisibility(
            visible = showProfileScreen,
            enter = androidx.compose.animation.fadeIn() +
                androidx.compose.animation.slideInVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                ) { it / 10 },
            exit = androidx.compose.animation.fadeOut() +
                androidx.compose.animation.slideOutVertically { it / 10 }
        ) {
            com.ivor.ivormusic.ui.profile.KodaProfileScreen(
                onBack = { showProfileScreen = false },
                onSwitchProfile = {
                    showProfileScreen = false
                    showAccountSheet = true
                },
                onOpenStats = {
                    showProfileScreen = false
                    onNavigateToStats()
                }
            )
        }
    }
    }

    // Auth Dialog
    // Long-press a song anywhere in music mode: play next, add to queue, add to
    // a playlist, like, download. The only route to addToQueue in the app.
    songOptionsTarget?.let { song ->
        com.ivor.ivormusic.ui.player.SongOptionsSheet(
            song = song,
            viewModel = playerViewModel,
            onDismiss = { songOptionsTarget = null },
            onRemovedFromCache = { viewModel.refreshReadyOffline() },
            // The same hand-off the player already uses for an artist: the
            // artist page lives inside the Library tab rather than on a route,
            // so it is opened by handing the name over and switching tab.
            // Nothing else passed this, which left the sheet's own artist row
            // unreachable from every surface in the app.
            onArtistClick = { artist ->
                when (val tap = com.ivor.ivormusic.ui.artist.resolveArtistTap(artist, song.artistCredits)) {
                    is com.ivor.ivormusic.ui.artist.ArtistTap.Open -> {
                        noteLibraryReturn()
                        viewedArtistIdFromPlayer = tap.id
                        viewedArtistFromPlayer = tap.name
                        goToTab(2)
                    }
                    is com.ivor.ivormusic.ui.artist.ArtistTap.Choose -> artistChoice = tap.credits
                }
            },
            onOpenAlbum = { albumItem ->
                noteLibraryReturn()
                viewedPlaylistFromHome = albumItem
                goToTab(2)
            },
            // Only for songs a feed could have recommended. A file on this
            // device was not recommended by anything, so "stop recommending
            // it" would be a control with nothing to act on - and the local
            // library is deliberately never filtered by this store.
            onNotInterested = if (song.source == com.ivor.ivormusic.data.SongSource.YOUTUBE) {
                { viewModel.hideSong(song) }
            } else null,
            onBlockArtist = if (song.source == com.ivor.ivormusic.data.SongSource.YOUTUBE) {
                { viewModel.blockArtist(song) }
            } else null,
            onSelect = { songSelection.start(song) }
        )
    }

    artistChoice?.let { credits ->
        com.ivor.ivormusic.ui.artist.ArtistChooserSheet(
            credits = credits,
            onChoose = { credit ->
                artistChoice = null
                noteLibraryReturn()
                showPlayerSheet = false
                viewedArtistIdFromPlayer = credit.id
                viewedArtistFromPlayer = credit.name
                goToTab(2)
            },
            onDismiss = { artistChoice = null },
        )
    }

    if (showAuthDialog) {
        com.ivor.ivormusic.ui.auth.YouTubeAuthDialog(
            onDismiss = {
                showAuthDialog = false
                addAuthAsNewProfile = false
            },
            onAuthSuccess = {
                showAuthDialog = false
                addAuthAsNewProfile = false
                // Refresh login state, account info and the feeds so the UI
                // reflects the account immediately instead of after a restart
                viewModel.checkYouTubeConnection(force = true)
                if (videoMode) {
                    if (videoHomeConfiguration.recommendationsEnabled) {
                        viewModel.loadTrendingVideos()
                    } else {
                        viewModel.loadSubscriptions(force = true)
                        viewModel.loadSubscriptionMix(force = true)
                    }
                    viewModel.loadYouTubeHistory()
                } else {
                    viewModel.loadYouTubeRecommendations(force = true)
                }
            },
            addAsNewProfile = addAuthAsNewProfile
        )
    }

    // The profile switcher. Replaces the old account sheet, whose "Switch
    // account" logged you out and made you sign in again - with a roster of
    // stored sessions, switching is instant and needs no network at all.
    if (showAccountSheet) {
        com.ivor.ivormusic.ui.account.AccountSwitcherSheet(
            onDismiss = { showAccountSheet = false },
            onAddYouTubeAccount = {
                // Google's login page auto-continues as whoever the WebView jar
                // already holds, so adding a second account without clearing it
                // silently hands back the first one. Stored sessions live in
                // EncryptedSharedPreferences and are untouched by this.
                val cookieManager = android.webkit.CookieManager.getInstance()
                cookieManager.removeAllCookies {
                    // removeAllCookies is asynchronous. Opening the login page
                    // before its callback can immediately recapture the old
                    // account and make "Add account" appear to sign it out.
                    cookieManager.flush()
                    addAuthAsNewProfile = true
                    showAuthDialog = true
                }
            },
            onReconnectProfile = {
                // Same jar wipe as adding an account, for the same reason: the
                // login page auto-continues as whoever WebView still holds, so
                // without this a reconnect can silently store the *other*
                // account's session against this profile.
                val cookieManager = android.webkit.CookieManager.getInstance()
                cookieManager.removeAllCookies {
                    cookieManager.flush()
                    // False, unlike the add path: the profile already exists
                    // and is now active, so the session has to land on it
                    // rather than in a new row. addYouTubeProfileAndSwitch
                    // cannot match it either - the datasyncId is only known
                    // after an authenticated call, so it would mint a fresh id
                    // and orphan this profile's subscriptions and blocklist.
                    addAuthAsNewProfile = false
                    showAuthDialog = true
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun YourMixContent(
    songs: List<Song>,
    /**
     * First load with nothing to show yet. The screen still renders in full;
     * only the sections that are actually waiting on data are replaced by
     * placeholders of the same size.
     */
    isInitialLoading: Boolean = false,
    /** Local play history for the "Jump back in" rail. Empty for a new user. */
    recentlyPlayed: List<Song> = emptyList(),
    onRecentClick: (Song) -> Unit = {},
    /** The most played songs, for the speed dial; see [speedDialFrom]. */
    speedDial: List<Song> = emptyList(),
    onSpeedDialClick: (Song) -> Unit = {},
    /**
     * The last seven days of listening, for the week badge beside Your Mix.
     * Required, null only when nothing was heard: a default would let a call
     * site ship without the badge and nothing would say so.
     */
    weekListening: WeekListening?,
    /** Sections switched off under Home and navigation. */
    hiddenSections: Set<com.ivor.ivormusic.data.HomeSection> = emptySet(),
    /** Albums behind the play history, newest first. */
    recentAlbums: List<RecentAlbum>,
    /** Required: a shelf card left unwired is a dead card. */
    onRecentAlbumClick: (RecentAlbum) -> Unit,
    /** The merged local, saved and account playlists, as Spotlight shows them. */
    playlists: List<com.ivor.ivormusic.data.PlaylistDisplayItem>,
    /** Required: a shelf card left unwired is a dead card. */
    onPlaylistClick: (com.ivor.ivormusic.data.PlaylistDisplayItem) -> Unit,
    /** Liked songs, for the tile leading Your playlists; 0 hides it. */
    likedCount: Int,
    onLikedClick: () -> Unit,
    topArtists: List<TopArtist>,
    artistPhotos: Map<String, String>,
    onArtistClick: (TopArtist) -> Unit,
    /** Whether to lead with [offlineSongs]; the shelf exists only offline. */
    isOffline: Boolean,
    /** Downloads, then songs cached in full, newest first. */
    offlineSongs: List<Song>,
    onOfflineSongClick: (Song) -> Unit,
    /**
     * Carousels on a vertically-scrolling page need a way to reach every item
     * without scrolling sideways; this backs the arrow button in each header.
     * The Library tab is that page - it renders the same [songs] list
     * vertically, plus its own recently-played rail.
     */
    onShowAllInLibrary: () -> Unit = {},
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)? = null,
    onPlayClick: () -> Unit,
    /** Opens Spin, the wheel over this Home. Required: an entry left unwired is a dead card. */
    onSpinClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDownloadsClick: () -> Unit = {},
    isDarkMode: Boolean,
    contentPadding: PaddingValues,
    viewModel: HomeViewModel,
    excludedFolders: Set<String> = emptySet(),
    manualScan: Boolean = false,
    videoMode: Boolean = false,
    onVideoModeToggle: (Boolean) -> Unit = {},
    showModeToggle: Boolean = true,
    modeToggleState: MusicVideoToggleState = rememberMusicVideoToggleState(videoMode),
    /** Hoisted by HomeScreen: survives tab switches, reachable by the nav bar. */
    listState: LazyListState = rememberLazyListState()
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    val textColor = MaterialTheme.colorScheme.onBackground

    val isRefreshing by viewModel.isLoading.collectAsState()

    // One pass over the merged list: what the user made or saved, and the
    // mixes YouTube Music generated for them, each to its own rail.
    val (mixes, ownPlaylists) = remember(playlists) { playlists.partition { isAutoMix(it.name) } }
    // The collage springs in once per visit to Home, not every time it scrolls
    // back into view (ShapesCollage).
    var shapesIntroPlayed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    // Do not leave an infinite transition running behind the loaded Home.
    // Reading its value here invalidates this whole composition on every
    // animation frame, which made ordinary vertical scrolling compete with an
    // invisible skeleton pulse. One pulse is still shared while placeholders
    // are actually on screen.
    val skeletonAlpha = if (isInitialLoading) {
        com.ivor.ivormusic.ui.components.rememberSkeletonAlpha()
    } else {
        1f
    }

    ExpressivePullToRefresh(
        // The refresh spinner is for a refresh the user asked for. On first
        // load the placeholders already say "loading", and showing both reads
        // as two competing indicators.
        isRefreshing = isRefreshing && !isInitialLoading,
        onRefresh = { viewModel.refresh(excludedFolders, manualScan) },
        modifier = Modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wideHero = maxWidth >= CLASSIC_WIDE_HERO_MIN_WIDTH
        // Centred past the page cap. Padding on the list rather than a width
        // on it, so the whole window still scrolls and flings.
        val pageSidePadding = ((maxWidth - CLASSIC_PAGE_MAX_WIDTH) / 2).coerceAtLeast(0.dp)
        // What is left of the window under the top bar, for the collage to
        // shrink into on a short (landscape) window.
        val collageRoom = maxHeight - contentPadding.calculateTopPadding() - 140.dp
        val listPadding = PaddingValues(
            start = pageSidePadding,
            end = pageSidePadding,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding()
        )
        // The top bar floats over the page and slides away while it scrolls
        // down; the list keeps a spacer where the bar used to be.
        val scrolledPastTop by remember(listState) {
            androidx.compose.runtime.derivedStateOf { listState.canScrollBackward }
        }
        com.ivor.ivormusic.ui.components.FloatingTopBarHost(
            scrolledPastTop = scrolledPastTop,
            contentPadding = listPadding,
            modifier = Modifier.fillMaxSize(),
            bar = {
                TopBarSection(onProfileClick = onProfileClick, onSettingsClick = onSettingsClick, onDownloadsClick = onDownloadsClick, isDarkMode = isDarkMode, viewModel = viewModel, videoMode = videoMode, onVideoModeToggle = onVideoModeToggle, showModeToggle = showModeToggle, modeToggleState = modeToggleState)
            }
        ) { barHeight ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor),
            contentPadding = listPadding
        ) {
            // Room for the floating top bar (FloatingTopBarHost).
            item(key = "topbar_space") { Spacer(modifier = Modifier.height(barHeight)) }
            
            item { 
                var visible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { kotlinx.coroutines.delay(100); visible = true }
                Box(Modifier.graphicsLayer {
                    alpha = if (visible) 1f else 0f
                    translationY = if (visible) 0f else 40f
                }) {
                    if (wideHero) {
                        // Title, actions and the next songs beside the
                        // collage, rather than stacked above it.
                        ShapesWideMixHero(
                            songs = songs,
                            isLoading = isInitialLoading,
                            skeletonAlpha = skeletonAlpha,
                            onPlayClick = onPlayClick,
                            onSpinClick = onSpinClick,
                            onSongClick = onSongClick,
                            onSongLongPress = onSongLongPress,
                            maxCollageHeight = collageRoom,
                            animateIntro = !shapesIntroPlayed,
                            onIntroPlayed = { shapesIntroPlayed = true },
                            weekListening = weekListening
                        )
                    } else ShapesMixHero(
                        songs = songs,
                        isLoading = isInitialLoading,
                        skeletonAlpha = skeletonAlpha,
                        onPlayClick = onPlayClick,
                        onSpinClick = onSpinClick,
                        weekListening = weekListening
                    )
                }
            }

            // Offline, the mix below is mostly songs that need a connection.
            // What will actually play goes first, and only while it is true.
            if (isOffline && offlineSongs.isNotEmpty()) {
                item(key = "ready-offline") {
                    Column {
                        Spacer(modifier = Modifier.height(24.dp))
                        ShapesSongPills(
                            songs = offlineSongs,
                            onSongClick = onOfflineSongClick,
                            onSongLongPress = onSongLongPress,
                            onShowAll = onShowAllInLibrary,
                            title = stringResource(R.string.ready_offline),
                            subtitle = stringResource(R.string.home_offline_subtitle)
                        )
                    }
                }
            }

            // The wide hero already carries the collage.
            if (!wideHero) item(key = "collage") {
                ShapesCollage(
                    songs = songs,
                    isLoading = isInitialLoading,
                    skeletonAlpha = skeletonAlpha,
                    onSongClick = onSongClick,
                    onSongLongPress = onSongLongPress,
                    maxHeight = Dp.Infinity,
                    animateIntro = !shapesIntroPlayed,
                    onIntroPlayed = { shapesIntroPlayed = true },
                    modifier = Modifier.padding(top = 20.dp)
                )
            }

            // What is played most, one tap away (#373).
            if (com.ivor.ivormusic.data.HomeSection.SPEED_DIAL !in hiddenSections &&
                !isInitialLoading && speedDial.size >= SPEED_DIAL_MIN
            ) item(key = "speed-dial") {
                Column {
                    Spacer(modifier = Modifier.height(28.dp))
                    ShapesSpeedDial(
                        songs = speedDial,
                        onSongClick = onSpeedDialClick,
                        onSongLongPress = onSongLongPress,
                    )
                }
            }

            if (com.ivor.ivormusic.data.HomeSection.RECENT_ALBUMS !in hiddenSections) item {
                var visible by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { kotlinx.coroutines.delay(300); visible = true }
                Column(Modifier.graphicsLayer {
                    alpha = if (visible) 1f else 0f
                    translationY = if (visible) 0f else 30f
                }) {
                    if (isInitialLoading) {
                        Spacer(modifier = Modifier.height(32.dp))
                        HomeCarouselSkeleton(
                            title = stringResource(R.string.home_section_recent_albums),
                            itemWidth = 200.dp,
                            itemHeight = 240.dp,
                            skeletonAlpha = skeletonAlpha
                        )
                    } else if (recentAlbums.isNotEmpty()) {
                        // Absent for someone who has not played an album yet,
                        // rather than a shelf of the recommendations above it
                        // under an "albums" title - what it used to show.
                        Spacer(modifier = Modifier.height(24.dp))
                        ShapesRecentAlbums(
                            albums = recentAlbums,
                            onAlbumClick = onRecentAlbumClick,
                            onShowAll = onShowAllInLibrary
                        )
                    }
                }
            }

            // Arrives from its own fetch, independently of the mix above, so
            // it has no skeleton: it appears when it has something and is
            // absent for someone with no playlists, rather than an empty title.
            item {
                if (!isInitialLoading) {
                    Column {
                        if (ownPlaylists.isNotEmpty() || likedCount > 0) Spacer(Modifier.height(24.dp))
                        ShapesPlaylistShelf(
                            title = stringResource(R.string.spotlight_your_playlists),
                            playlists = ownPlaylists,
                            onPlaylistClick = onPlaylistClick,
                            onShowAll = onShowAllInLibrary,
                            likedCount = likedCount,
                            onLikedClick = onLikedClick
                        )
                    }
                }
            }

            if (com.ivor.ivormusic.data.HomeSection.ARTISTS !in hiddenSections) item {
                if (!isInitialLoading && topArtists.isNotEmpty()) {
                    Column {
                        Spacer(Modifier.height(24.dp))
                        ShapesArtists(
                            artists = topArtists,
                            photos = artistPhotos,
                            onArtistClick = onArtistClick
                        )
                    }
                }
            }

            // YouTube Music's own generated mixes: kept out of Your playlists
            // (they churn on their own and would crowd out what was chosen)
            // and given their own rail rather than dropped, since they are
            // still some of the best things to put on.
            if (com.ivor.ivormusic.data.HomeSection.MIXES !in hiddenSections) item {
                if (!isInitialLoading && mixes.isNotEmpty()) {
                    Column {
                        Spacer(Modifier.height(24.dp))
                        ShapesPlaylistShelf(
                            title = stringResource(R.string.home_section_mixes),
                            playlists = mixes,
                            onPlaylistClick = onPlaylistClick,
                            onShowAll = null,
                            mixes = true
                        )
                    }
                }
            }

            if (com.ivor.ivormusic.data.HomeSection.JUMP_BACK_IN !in hiddenSections) item {
                // No entrance animation on this last section: the staggered
                // fade/slide above only starts its timer when the item scrolls
                // into composition, so this row sat at alpha 0 until scrolled
                // to and popped in late (worse on high DPI). It renders static.
                Column {
                    if (isInitialLoading) {
                        Spacer(modifier = Modifier.height(24.dp))
                        HomeCarouselSkeleton(
                            title = stringResource(R.string.home_section_jump_back_in),
                            itemWidth = 140.dp,
                            itemHeight = 140.dp,
                            captionLines = true,
                            skeletonAlpha = skeletonAlpha
                        )
                    } else if (recentlyPlayed.isNotEmpty()) {
                        // Nothing to resume for a brand new user, and an empty
                        // "Jump back in" is worse than no section at all.
                        Spacer(modifier = Modifier.height(24.dp))
                        ShapesSongPills(
                            songs = recentlyPlayed,
                            onSongClick = onRecentClick,
                            onSongLongPress = onSongLongPress,
                            onShowAll = onShowAllInLibrary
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TopBarSection(
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDownloadsClick: () -> Unit = {},
    isDarkMode: Boolean,
    viewModel: HomeViewModel,
    videoMode: Boolean = false,
    onVideoModeToggle: (Boolean) -> Unit = {},
    showModeToggle: Boolean = true,
    modeToggleState: MusicVideoToggleState = rememberMusicVideoToggleState(videoMode)
) {
    // The bar's buttons wear the secondary container, not a grey surface
    // tone: on the tinted page a grey button read as part of the background.
    val iconColor = MaterialTheme.colorScheme.onSecondaryContainer
    val containerColor = MaterialTheme.colorScheme.secondaryContainer
    val context = androidx.compose.ui.platform.LocalContext.current

    val userAvatar by viewModel.userAvatar.collectAsState()
    val profileLabel = stringResource(R.string.cd_profile)
    val downloadingIds by viewModel.downloadingIds.collectAsState()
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
        // Profile avatar. Tap opens the switcher; long-press flips straight
        // back to the last profile, which is the whole point of a switcher for
        // someone bouncing between two accounts. Incognito shows as a badge on
        // the avatar itself rather than a chip beside it, so the bar keeps its
        // shape whether history is paused or not.
        val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
        val accountSwitcher = remember(context) {
            com.ivor.ivormusic.data.AccountSwitcher(context)
        }
        val isSwitching by accountSwitcher.switching.collectAsState()
        val openAccountSwitcher = com.ivor.ivormusic.ui.profile.LocalOpenAccountSwitcher.current
        Box(modifier = Modifier.align(Alignment.CenterStart)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    // No circle clip and no disc behind it: a Koda avatar has
                    // an outline of its own (a flower, a clover, a cookie),
                    // and a round frame cut its points off. The picture is
                    // drawn to its own shape; only the press ripple is round.
                    .combinedClickable(
                        interactionSource = remember {
                            androidx.compose.foundation.interaction.MutableInteractionSource()
                        },
                        indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                        onClick = onProfileClick,
                        onLongClick = {
                            // Holding the picture is the account switcher, now
                            // that a tap opens the profile. Where no shell
                            // provides it, the old flip to the last profile
                            // stands, and only when there is one to flip to: a
                            // long-press that does nothing reads as broken.
                            if (openAccountSwitcher != null) {
                                haptics.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                                )
                                openAccountSwitcher()
                            } else if (accountSwitcher.quickSwitchTarget() != null) {
                                haptics.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                                )
                                accountSwitcher.quickSwitch()
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                // The active profile's own picture: its photo, its Koda
                // avatar, or the account's. A device-only profile used to
                // be a grey person icon here.
                com.ivor.ivormusic.ui.profile.ActiveProfileAvatar(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = profileLabel },
                    accountAvatarUrl = userAvatar
                )
                // Progress rides on the avatar rather than blocking the screen: the
                // switch itself is instant, but the feeds behind it are refetching,
                // and the status belongs where the user just tapped.
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSwitching,
                    enter = androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut()
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            // The history-paused mark. Tonal fill so it reads as "a mode is on"
            // without taking over the bar; the badge itself carries the label,
            // so a screen reader announces it alongside the profile button.
            androidx.compose.animation.AnimatedVisibility(
                visible = incognito,
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(),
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
        
        // Right side icons with shape morphing.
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
                        (if (showDownloads) 1 else 0))
                )
        )
    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HeroSection(
    songs: List<Song>,
    onPlayClick: () -> Unit,
    /** Opens Spin on the mix: the other way to start it, by the wheel. */
    onSpinClick: () -> Unit,
    isDarkMode: Boolean = true,
    /** First load: the artist line has no data yet, the rest of this is static. */
    isLoading: Boolean = false,
    skeletonAlpha: Float = com.ivor.ivormusic.ui.components.rememberSkeletonAlpha()
) {
    val firstSong = songs.firstOrNull()
    val secondSong = songs.getOrNull(1)
    val textColor = MaterialTheme.colorScheme.onBackground
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        // Left side - Title and subtitle. Weighted, so it takes what Play
        // leaves rather than the other way round: unweighted, a long pair of
        // artist names was measured first at its full width and Play was
        // squeezed into the remainder, narrower on some mixes than others.
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.your_mix_line1),
                style = MaterialTheme.typography.displayLarge,
                color = textColor
            )
            Text(
                text = stringResource(R.string.your_mix_line2),
                style = MaterialTheme.typography.displayLarge,
                color = textColor
            )
            
            Spacer(modifier = Modifier.height(8.dp))

            if (isLoading) {
                // Same 20dp band the artist line occupies, so the title above
                // and the layout below do not shift when the names arrive.
                com.ivor.ivormusic.ui.components.SkeletonTextLine(
                    width = 168.dp,
                    height = 14.dp,
                    modifier = Modifier.padding(vertical = 3.dp),
                    alpha = skeletonAlpha
                )
            } else {
                Text(
                    text = (firstSong?.artist.takeIf { !isUnknownArtist(it) } ?: stringResource(R.string.unknown_artist)).let { artist ->
                        (secondSong?.artist.takeIf { !isUnknownArtist(it) })?.let { second -> stringResource(R.string.artists_joined, artist, second) } ?: artist
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = secondaryTextColor,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
        
        // Right side - Play, with Spin as a badge on its lower-right edge: the
        // two ways to start the mix, in order or by the wheel, as one control.
        // It sits the way the incognito badge sits on the profile avatar, and
        // keeps the hero at its own height with Play where it always was.
        Box(modifier = Modifier.padding(top = 32.dp)) {
            FilledIconButton(
                onClick = onPlayClick,
                modifier = Modifier.size(IconButtonDefaults.largeContainerSize()),
                shapes = IconButtonDefaults.shapes(), // Enables shape morphing on press
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play),
                    modifier = Modifier.size(IconButtonDefaults.largeIconSize)
                )
            }
            SpinBadge(
                onClick = onSpinClick,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 4.dp, y = 4.dp)
            )
        }
    }
}

/**
 * [OrganicSongLayout] with the artwork not yet loaded: the same rotated pill
 * and two circles, at the same sizes and offsets, so the collage does not
 * rearrange itself when the songs arrive.
 */
@Composable
internal fun OrganicSongLayoutSkeleton(
    skeletonAlpha: Float
) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    BoxWithConstraints(
        modifier = Modifier
            .widthIn(max = ORGANIC_LAYOUT_MAX_WIDTH)
            .fillMaxWidth()
            .height(480.dp)
    ) {
        if (maxWidth <= 0.dp || maxHeight <= 0.dp) return@BoxWithConstraints

        val boxWidth = maxWidth
        val boxHeight = maxHeight

        com.ivor.ivormusic.ui.components.SkeletonBox(
            modifier = Modifier
                .width(260.dp)
                .height(500.dp)
                .align(Alignment.Center)
                .offset(x = 0.dp, y = 30.dp)
                .graphicsLayer { rotationZ = 30f },
            shape = RoundedCornerShape(50),
            alpha = skeletonAlpha
        )

        com.ivor.ivormusic.ui.components.SkeletonBox(
            modifier = Modifier
                .size(boxWidth * 0.29f)
                .align(Alignment.TopStart)
                .offset(x = boxWidth * 0.04f, y = boxHeight * 0.05f)
                .graphicsLayer { rotationZ = -10f },
            shape = CircleShape,
            alpha = skeletonAlpha
        )

        com.ivor.ivormusic.ui.components.SkeletonBox(
            modifier = Modifier
                .size(boxWidth * 0.26f)
                .align(Alignment.BottomEnd)
                .offset(x = boxWidth * (-0.05f), y = 0.dp)
                .graphicsLayer { rotationZ = 5f },
            shape = CircleShape,
            alpha = skeletonAlpha
        )
    }
    }
}

/**
 * Stand-in for one of the home carousels. The section title is real - it never
 * depended on the data - and only the cards are placeholders.
 *
 * A plain Row rather than a carousel: the M3 carousels are driven by an item
 * count and a scroll state that would be thrown away a moment later, and the
 * user cannot meaningfully scroll placeholders anyway.
 */
@Composable
private fun HomeCarouselSkeleton(
    title: String,
    itemWidth: Dp,
    itemHeight: Dp,
    skeletonAlpha: Float,
    /** Quick Picks puts a title/artist under each card; Recent Albums does not. */
    captionLines: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState(), enabled = false)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(if (captionLines) 12.dp else 8.dp)
        ) {
            repeat(4) {
                Column(modifier = Modifier.width(itemWidth)) {
                    com.ivor.ivormusic.ui.components.SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight),
                        // Matches the M3 carousel item radius the real cards use
                        shape = RoundedCornerShape(28.dp),
                        alpha = skeletonAlpha
                    )
                    if (captionLines) {
                        Spacer(modifier = Modifier.height(10.dp))
                        com.ivor.ivormusic.ui.components.SkeletonTextLine(
                            width = itemWidth * 0.85f,
                            height = 12.dp,
                            alpha = skeletonAlpha
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        com.ivor.ivormusic.ui.components.SkeletonTextLine(
                            width = itemWidth * 0.55f,
                            height = 10.dp,
                            alpha = skeletonAlpha
                        )
                    }
                }
            }
        }
    }
}

/**
 * The collage is composed for a phone's width: its circles are fractions of
 * the box, and the pill a fixed 260 by 500. On a tablet the fractions made
 * circles a third of the screen that overran the pill and the 480dp box, so
 * the box is capped at [ORGANIC_LAYOUT_MAX_WIDTH] and centred - the
 * composition keeps its proportions rather than stretching.
 */
private val ORGANIC_LAYOUT_MAX_WIDTH = 460.dp

@Composable
fun OrganicSongLayout(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)? = null
) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    BoxWithConstraints(
        modifier = Modifier
            .widthIn(max = ORGANIC_LAYOUT_MAX_WIDTH)
            .fillMaxWidth()
            .height(480.dp)
    ) {
        // Guard against invalid dimensions during transitions
        if (maxWidth <= 0.dp || maxHeight <= 0.dp) {
            return@BoxWithConstraints
        }
        
        val boxWidth = maxWidth
        val boxHeight = maxHeight
        val context = androidx.compose.ui.platform.LocalContext.current
        
        // Circle sizes - percentage of screen width
        val circle1Size = boxWidth * 0.29f  // Top-left circle
        val circle2Size = boxWidth * 0.26f  // Bottom-right circle
        
        // Main: Large Pill shape - rotated diagonally right-to-left
        if (songs.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .width(260.dp)
                    .height(500.dp)
                    .align(Alignment.Center)
                    .offset(x = 0.dp, y = 30.dp)
                    .graphicsLayer { rotationZ = 30f }
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .songRowClick(
                        onClick = { onSongClick(songs[0]) },
                        onLongClick = onSongLongPress?.let { press -> { press(songs[0]) } }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val imageUrl = songs[0].highResThumbnailUrl ?: songs[0].thumbnailUrl
                val localUri = songs[0].albumArtUri
                
                if (imageUrl != null || localUri != null) {
                    val request = remember(context, localUri, imageUrl) {
                        coil.request.ImageRequest.Builder(context)
                            .data(localUri ?: imageUrl)
                            .crossfade(true)
                            .build()
                    }
                    coil.compose.SubcomposeAsyncImage(
                        model = request,
                        contentDescription = songs[0].title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.5f)
                                )
                            }
                        },
                        error = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                com.ivor.ivormusic.ui.components.NowPlayingMark(
                    songs[0].id,
                    Modifier.fillMaxSize(),
                    barSize = 48.dp,
                )
            }
        }
        
        // Circle 1 - Top Left (responsive size)
        if (songs.size > 1) {
            Box(
                modifier = Modifier
                    .size(circle1Size)
                    .align(Alignment.TopStart)
                    .offset(x = boxWidth * 0.04f, y = boxHeight * 0.05f)
                    .graphicsLayer { rotationZ = -10f }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .songRowClick(
                        onClick = { onSongClick(songs[1]) },
                        onLongClick = onSongLongPress?.let { press -> { press(songs[1]) } }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val imageUrl = songs[1].highResThumbnailUrl ?: songs[1].thumbnailUrl
                val localUri = songs[1].albumArtUri
                
                if (imageUrl != null || localUri != null) {
                    val request = remember(context, localUri, imageUrl) {
                        coil.request.ImageRequest.Builder(context)
                            .data(localUri ?: imageUrl)
                            .crossfade(true)
                            .build()
                    }
                    coil.compose.SubcomposeAsyncImage(
                        model = request,
                        contentDescription = songs[1].title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        },
                        error = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                com.ivor.ivormusic.ui.components.NowPlayingMark(
                    songs[1].id,
                    Modifier.fillMaxSize(),
                    barSize = 28.dp,
                )
            }
        }
        
        // Circle 2 - Bottom Right (responsive size)
        if (songs.size > 2) {
            Box(
                modifier = Modifier
                    .size(circle2Size)
                    .align(Alignment.BottomEnd)
                    .offset(x = boxWidth * (-0.05f), y = boxHeight * (0.0f))
                    .graphicsLayer { rotationZ = 5f }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .songRowClick(
                        onClick = { onSongClick(songs[2]) },
                        onLongClick = onSongLongPress?.let { press -> { press(songs[2]) } }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val imageUrl = songs[2].highResThumbnailUrl ?: songs[2].thumbnailUrl
                val localUri = songs[2].albumArtUri
                
                if (imageUrl != null || localUri != null) {
                    val request = remember(context, localUri, imageUrl) {
                        coil.request.ImageRequest.Builder(context)
                            .data(localUri ?: imageUrl)
                            .crossfade(true)
                            .build()
                    }
                    coil.compose.SubcomposeAsyncImage(
                        model = request,
                        contentDescription = songs[2].title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        loading = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        },
                        error = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                com.ivor.ivormusic.ui.components.NowPlayingMark(
                    songs[2].id,
                    Modifier.fillMaxSize(),
                    barSize = 28.dp,
                )
            }
        }
    }
    }
}

@Composable
fun SongStripCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .songRowClick(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        val imageUrl = song.highResThumbnailUrl ?: song.thumbnailUrl
        val localUri = song.albumArtUri
        
        if (imageUrl != null || localUri != null) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val request = remember(context, localUri, imageUrl) {
                coil.request.ImageRequest.Builder(context)
                    .data(localUri ?: imageUrl)
                    .crossfade(true)
                    .build()
            }
            coil.compose.SubcomposeAsyncImage(
                model = request,
                contentDescription = song.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    }
                },
                error = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
        com.ivor.ivormusic.ui.components.NowPlayingMark(
            song.id,
            Modifier.fillMaxSize(),
            barSize = 28.dp,
        )
    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchContent(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onPlayQueue: (List<Song>, Song?) -> Unit = { _, song -> song?.let { onSongClick(it) } },
    /**
     * Play a collection with shuffle mode on. Defaults to playing it in
     * order rather than to a one-time shuffled copy: a host that has not
     * wired a player cannot turn shuffle on, and silently playing a
     * shuffled copy would leave the player's own toggle disagreeing with
     * the queue - the disagreement this parameter exists to end.
     */
    onShuffleQueue: (List<Song>) -> Unit = { songs -> onPlayQueue(songs, null) },
    onPlayRadio: (Song) -> Unit = { song -> onPlayQueue(listOf(song), song) },
    onVideoClick: (VideoItem) -> Unit = {},
    /**
     * Play a playlist found through search as a queue. Null falls back to
     * [onVideoClick], which plays the tapped video alone.
     */
    onPlayVideoQueue: ((com.ivor.ivormusic.data.VideoQueue) -> Unit)? = null,
    onEnqueueVideo: ((com.ivor.ivormusic.data.VideoItem, Boolean) -> Unit)? = null,
    /**
     * Queue a song from a playlist opened through search. Hoisted like
     * [onSongLongPress]: the queue lives in HomeScreen's PlayerViewModel.
     * Null disarms the queue swipe action. The boolean is play-next.
     */
    onEnqueueSong: ((Song, Boolean) -> Unit)? = null,
    onProfileClick: () -> Unit = {},
    /** Open a creator's page, from a Channels result or the long-press sheet. */
    onOpenChannel: (String) -> Unit = {},
    contentPadding: PaddingValues,
    viewModel: HomeViewModel,
    isDarkMode: Boolean,
    videoMode: Boolean = false,
    localOnly: Boolean = false,
    onSongLongPress: ((Song) -> Unit)? = null,
    requestInitialFocus: Boolean = true,
    /** Ctrl+F: back to the search box with the cursor in it; see [SearchScreen]. */
    requestKeyboardFocus: Boolean = false,
    onKeyboardFocusConsumed: () -> Unit = {},
    /** Hoisted by HomeScreen: survives tab switches, reachable by the nav bar. */
    listState: LazyListState = rememberLazyListState()
) {
    var viewedPlaylist by remember { mutableStateOf<com.ivor.ivormusic.data.PlaylistDisplayItem?>(null) }
    var viewedArtist by remember { mutableStateOf<com.ivor.ivormusic.data.ArtistItem?>(null) }
    var viewedVideoPlaylist by remember { mutableStateOf<com.ivor.ivormusic.data.VideoPlaylist?>(null) }
    // The box is on the search page itself, so a page opened from a result
    // closes first, then the list goes back up to where the box is.
    LaunchedEffect(requestKeyboardFocus) {
        if (!requestKeyboardFocus) return@LaunchedEffect
        viewedVideoPlaylist = null
        viewedPlaylist = null
        viewedArtist = null
        listState.scrollToItem(0)
    }

    val currentScreen = when {
        viewedVideoPlaylist != null -> "videoPlaylist"
        viewedPlaylist != null -> "playlist"
        viewedArtist != null -> "artist"
        else -> "search"
    }

    // Expressive motion physics for screen pushes/pops
    val searchNavSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val searchNavEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    // Playlist/album is the deepest layer (search -> artist -> album), so it
    // pops first; backing out of an album returns to the artist page. Only the
    // last step out is previewed: popping an album back to the artist reveals
    // another child, not the search screen underneath.
    com.ivor.ivormusic.ui.components.PredictiveBackStack(
        childOpen = currentScreen != "search",
        onBack = {
            when {
                viewedVideoPlaylist != null -> viewedVideoPlaylist = null
                viewedPlaylist != null -> viewedPlaylist = null
                viewedArtist != null -> viewedArtist = null
            }
        },
        previewable = listOfNotNull(viewedVideoPlaylist, viewedPlaylist, viewedArtist).size == 1,
        background = {
            com.ivor.ivormusic.ui.search.SearchScreen(
                songs = songs,
                onSongClick = onSongClick,
                onPlayQueue = onPlayQueue,
                onPlayRadio = onPlayRadio,
                onVideoClick = onVideoClick,
                onArtistClick = { artistItem -> viewedArtist = artistItem },
                onAlbumClick = { albumItem -> viewedPlaylist = albumItem },
                onPlaylistClick = { playlistItem -> viewedPlaylist = playlistItem },
                onVideoPlaylistClick = { videoPlaylist ->
                    viewModel.loadPlaylistVideos(videoPlaylist.playlistId)
                    viewedVideoPlaylist = videoPlaylist
                },
                onProfileClick = onProfileClick,
                onEnqueueVideo = onEnqueueVideo,
                onOpenChannel = onOpenChannel,
                onSongLongPress = onSongLongPress,
                contentPadding = contentPadding,
                viewModel = viewModel,
                isDarkMode = isDarkMode,
                videoMode = videoMode,
                localOnly = localOnly,
                requestInitialFocus = requestInitialFocus,
                requestKeyboardFocus = requestKeyboardFocus,
                onKeyboardFocusConsumed = onKeyboardFocusConsumed,
                listState = listState
            )
        }
    ) { committedByGesture ->
    androidx.compose.animation.AnimatedContent(
        targetState = currentScreen,
        label = "SearchNav",
        transitionSpec = {
            val content = when {
                // The finger already performed this exit.
                committedByGesture ->
                    androidx.compose.animation.EnterTransition.None togetherWith
                        androidx.compose.animation.ExitTransition.None
                targetState != "search" ->
                    // Push (Going deeper)
                    (androidx.compose.animation.slideInHorizontally(animationSpec = searchNavSpatialSpec) { width -> width } +
                            androidx.compose.animation.fadeIn(animationSpec = searchNavEffectsSpec)) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(animationSpec = searchNavSpatialSpec) { width -> -width / 3 } +
                                    androidx.compose.animation.fadeOut(animationSpec = searchNavEffectsSpec))
                else ->
                    // Pop (Going back). The search screen is underneath and
                    // staying put, so the child carries the whole movement.
                    androidx.compose.animation.fadeIn(animationSpec = searchNavEffectsSpec) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(animationSpec = searchNavSpatialSpec) { width -> width } +
                                    androidx.compose.animation.fadeOut(animationSpec = searchNavEffectsSpec))
            }
            // The search state of this layer is empty, so the default
            // SizeTransform would animate the container between nothing and
            // full screen and clip the child to it on the way.
            content using androidx.compose.animation.SizeTransform(clip = false) { _, _ ->
                androidx.compose.animation.core.snap()
            }
        }
    ) { screen ->
        when (screen) {
            "artist" -> {
                 viewedArtist?.let { artistItem ->
                    com.ivor.ivormusic.ui.artist.ArtistScreen(
                        artistName = artistItem.name,
                        artistId = artistItem.id,
                        songs = emptyList(), // We let the screen fetch songs via viewModel
                        onBack = { viewedArtist = null },
                        onPlayQueue = onPlayQueue,
                        onShuffleQueue = onShuffleQueue,
                        onSongClick = onSongClick,
                        onAlbumClick = { album, albumSongs ->
                             // Optional: Handle playing album from artist screen
                             onPlayQueue(albumSongs, null)
                        },
                        onOpenAlbum = { albumItem -> viewedPlaylist = albumItem },
                        viewModel = viewModel,
                        onSongLongPress = onSongLongPress,
                        onOpenChannel = onOpenChannel,
                        // Another artist replaces this one in place, as in the
                        // Library; a playlist stacks over it and pops back here.
                        onOpenArtist = { name, id ->
                            viewedArtist = com.ivor.ivormusic.data.ArtistItem(id = id, name = name)
                        },
                        onOpenPlaylist = { playlistItem -> viewedPlaylist = playlistItem }
                    )
                }
            }

            "playlist" -> {
                 viewedPlaylist?.let { playlist ->
                     com.ivor.ivormusic.ui.library.PlaylistDetailScreen(
                        playlist = playlist,
                        onBack = { viewedPlaylist = null },
                        onPlayQueue = onPlayQueue,
                        onShuffleQueue = onShuffleQueue,
                        viewModel = viewModel,
                        onSongLongPress = onSongLongPress,
                        onEnqueueSong = onEnqueueSong,
                        // Search opens other people's playlists; the import
                        // flow belongs to the Library's local ones.
                        onAddSongsRequest = null,
                        onSearchSongsRequest = null
                    )
                }
            }

            "videoPlaylist" -> {
                viewedVideoPlaylist?.let { playlist ->
                    com.ivor.ivormusic.ui.video.VideoPlaylistDetail(
                        playlist = playlist,
                        viewModel = viewModel,
                        onVideoClick = onVideoClick,
                        onBack = { viewedVideoPlaylist = null },
                        contentPadding = contentPadding,
                        // Search results aren't the user's own playlists
                        allowRemove = false,
                        onPlayQueue = onPlayVideoQueue,
                        onEnqueueVideo = onEnqueueVideo
                    )
                }
            }
            // Search lives underneath now; this layer is empty over it, and
            // full size so both states measure the same.
            else -> Spacer(Modifier.fillMaxSize())
        }
    }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RecentAlbumsSection(
    albums: List<RecentAlbum>,
    onAlbumClick: (RecentAlbum) -> Unit,
    onShowAll: (() -> Unit)? = null
) {
    if (albums.isEmpty()) return

    val cardBgColor = MaterialTheme.colorScheme.surfaceContainerHigh

    // We need at least one large, one medium, one small for full effect,
    // but the component handles fewer items gracefully.
    val state = rememberCarouselState { albums.size }

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeSectionHeader(title = stringResource(R.string.home_section_recent_albums), onShowAll = onShowAll)

        HorizontalMultiBrowseCarousel(
            state = state,
            preferredItemWidth = 200.dp,
            itemSpacing = 8.dp,
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
        ) { index ->
            val album = albums[index]
            Box(
                modifier = Modifier
                    // 28dp is the M3 carousel item radius; shapes.medium (12dp)
                    // made these read as generic cards.
                    .maskClip(RoundedCornerShape(28.dp))
                    .background(cardBgColor)
                    .songRowClick(onClick = { onAlbumClick(album) }, onLongClick = null),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
                if (album.artwork != null) {
                    val label = if (album.artist.isNotBlank()) "${album.title}, ${album.artist}" else album.title
                    AsyncImage(
                        model = album.artwork,
                        contentDescription = label,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    val sized = com.ivor.ivormusic.data.googleImageAtSize(album.artwork, 600)
                    if (sized != null && sized != album.artwork) {
                        AsyncImage(
                            model = sized,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
    }
}

/**
 * Section header for a horizontal shelf: the title, plus the arrow button
 * Material requires so every item is reachable without scrolling sideways.
 *
 * [onShowAll] is nullable because the arrow is only honest when there is
 * somewhere fuller to go.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeSectionHeader(
    title: String,
    onShowAll: (() -> Unit)? = null,
    /** One line under the title, for a shelf whose reason for being there is not obvious. */
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (onShowAll != null) {
            // Default size on purpose: M3's own 40dp container carries a 48dp
            // touch target, and pinning it smaller would break that.
            FilledTonalIconButton(
                onClick = onShowAll,
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.cd_show_all, title),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * A rail of playlist covers - the user's own playlists, or YouTube Music's
 * mixes for them - so Classic reaches them without a detour through Library.
 * Same card shape as [JumpBackInSection], for the same reason: captions under
 * the art rule out a masking carousel. The caller decides which playlists
 * belong ([isAutoMix] splits the two shelves).
 *
 * [likedCount] above zero leads the rail with the Liked songs tile, the one
 * entry to the user's likes on this Home.
 */
@Composable
fun PlaylistsShelfSection(
    title: String,
    playlists: List<com.ivor.ivormusic.data.PlaylistDisplayItem>,
    onPlaylistClick: (com.ivor.ivormusic.data.PlaylistDisplayItem) -> Unit,
    onShowAll: (() -> Unit)?,
    likedCount: Int = 0,
    onLikedClick: () -> Unit = {}
) {
    // distinctBy: a LazyRow key seen twice throws, and three sources merge here.
    val shown = remember(playlists) {
        playlists.distinctBy { it.id }.take(PLAYLIST_SHELF_ITEMS)
    }
    if (shown.isEmpty() && likedCount <= 0) return

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(24.dp))
        HomeSectionHeader(title = title, onShowAll = onShowAll)

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (likedCount > 0) {
                item(key = "liked_tile") {
                    LikedSongsTile(count = likedCount, onClick = onLikedClick)
                }
            }
            items(shown, key = { "playlist_${it.id}" }) { playlist ->
                Column(
                    modifier = Modifier
                        .width(ARTWORK_SIZE)
                        .homeCardClickable(HOME_CARD_SHAPE, onClick = { onPlaylistClick(playlist) })
                        .padding(bottom = CAPTION_BOTTOM_INSET)
                ) {
                    Box(
                        modifier = Modifier
                            .size(ARTWORK_SIZE)
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        if (playlist.thumbnailUrl != null) {
                            // Layered over the icon, so a cover that fails to
                            // load leaves the playlist glyph rather than a hole;
                            // the drawn-size cover then over the original, so a
                            // resize miss costs sharpness, not the picture.
                            AsyncImage(
                                model = playlist.thumbnailUrl,
                                contentDescription = playlist.name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            val sized = com.ivor.ivormusic.data.googleImageAtSize(playlist.thumbnailUrl, 512)
                            if (sized != null && sized != playlist.thumbnailUrl) {
                                AsyncImage(
                                    model = sized,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(CAPTION_GAP))

                    Text(
                        text = playlist.name,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET)
                    )
                    val subtitle = when {
                        playlist.itemCount >= 0 -> androidx.compose.ui.res.pluralStringResource(
                            R.plurals.n_songs, playlist.itemCount, playlist.itemCount
                        )
                        else -> playlist.uploaderName
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET)
                        )
                    }
                }
            }
        }
    }
}

/** Covers on the Classic playlists rail; the header arrow reaches the rest. */
private const val PLAYLIST_SHELF_ITEMS = 20

/** How long an app left running goes before a return to it checks for an update again. */
private const val UPDATE_RECHECK_MS = 6L * 60L * 60L * 1000L

/** Square artwork edge, and the rail's item width. */
internal val ARTWORK_SIZE = 140.dp

/**
 * A rail card's shape: the artwork's own 28dp, so the press ripple and the
 * cover share one outline and the ripple is never a square around a rounded
 * picture.
 */
internal val HOME_CARD_SHAPE = RoundedCornerShape(28.dp)

/**
 * How far captions sit in from a clipped card's edges. At 10dp up from the
 * bottom a 28dp corner has curved in by about 6.6dp, so 8dp at the sides keeps
 * every glyph clear of it.
 */
internal val CAPTION_SIDE_INSET = 8.dp
internal val CAPTION_BOTTOM_INSET = 10.dp

/** Space between artwork and the first caption line. */
internal val CAPTION_GAP = 8.dp

/**
 * The user's own play history, newest first - the "resume what you were doing"
 * rail. Distinct from the mix above it on purpose: this is the one section on
 * the screen that is not a recommendation.
 *
 * A LazyRow of cards, not a carousel. Both M3 carousel layouts mask their items
 * to a shrinking rect at the container edges, and that mask covers the whole
 * item - so captions under the artwork get sliced mid-word ("Let Down" renders
 * as "et Down"). Material's own guidance points here: if carousel items need
 * real text, use a series of cards instead. Recent Albums above keeps the
 * carousel because its items are pure artwork with nothing to clip.
 */
@Composable
fun JumpBackInSection(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)? = null,
    onShowAll: (() -> Unit)? = null,
    /** Another rail of songs in the same cards (Ready offline); null is Jump back in. */
    title: String? = null,
    subtitle: String? = null
) {
    if (songs.isEmpty()) return

    val textColor = MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val cardBgColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeSectionHeader(
            title = title ?: stringResource(R.string.home_section_jump_back_in),
            onShowAll = onShowAll,
            subtitle = subtitle
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(songs, key = { "recent_${it.id}" }) { song ->
                // Clipped to the artwork's shape so the press ripple is a
                // rounded card rather than a square. The captions are inset
                // (CAPTION_*_INSET) so that curve never reaches their glyphs -
                // the reason this column once had no clip at all.
                Column(
                    modifier = Modifier
                        .width(ARTWORK_SIZE)
                        .homeCardClickable(
                            HOME_CARD_SHAPE,
                            onClick = { onSongClick(song) },
                            onLongClick = onSongLongPress?.let { press -> { press(song) } }
                        )
                        .padding(bottom = CAPTION_BOTTOM_INSET)
                ) {
                    Box(
                        modifier = Modifier
                            .size(ARTWORK_SIZE)
                            .clip(RoundedCornerShape(28.dp))
                            .background(cardBgColor)
                    ) {
                        if (song.albumArtUri != null || song.thumbnailUrl != null) {
                            AsyncImage(
                                model = song.highResThumbnailUrl ?: song.albumArtUri ?: song.thumbnailUrl,
                                contentDescription = song.title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        com.ivor.ivormusic.ui.components.NowPlayingMark(
                            song.id,
                            Modifier.fillMaxSize(),
                            barSize = 36.dp,
                        )
                    }

                    Spacer(modifier = Modifier.height(CAPTION_GAP))

                    // No fixed row height: the column wraps its content, so the
                    // captions grow with the user's font scale instead of being
                    // cut off by a hardcoded carousel height.
                    Text(
                        text = song.title.takeIf { !isUnknownTitle(it) } ?: stringResource(R.string.untitled_song),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                        color = com.ivor.ivormusic.ui.components.nowPlayingTitleColor(song.id, textColor),
                        modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET)
                    )
                    Text(
                        text = song.artist.takeIf { !isUnknownArtist(it) } ?: stringResource(R.string.unknown_artist),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                        color = secondaryTextColor,
                        modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET)
                    )
                }
            }
        }
    }
}
