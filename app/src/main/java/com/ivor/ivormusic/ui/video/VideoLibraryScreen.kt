package com.ivor.ivormusic.ui.video
import com.ivor.ivormusic.ui.components.DismissibleSnackbarHost
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.ivor.ivormusic.data.LocalSearchMatcher
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.components.SEARCH_FIELD_MIN_ITEMS
import com.ivor.ivormusic.ui.components.SearchEmptyState
import com.ivor.ivormusic.ui.components.SearchField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.components.VideoThumbnailBadge
import com.ivor.ivormusic.data.LocalVideoPlaylistsRepository
import com.ivor.ivormusic.data.PlaylistMode
import com.ivor.ivormusic.ui.library.PlaylistModeAction
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoPlaylist
import com.ivor.ivormusic.ui.components.ExpressivePullToRefresh
import com.ivor.ivormusic.ui.components.PlaylistRowSkeleton
import com.ivor.ivormusic.ui.components.SkeletonList
import com.ivor.ivormusic.ui.components.PredictiveBackStack
import com.ivor.ivormusic.ui.home.HomeViewModel

/**
 * Feeds with no keepable playlist behind them. Watch Later and Liked videos are
 * the account's own built-ins, already in the library by definition, and the
 * music side's synthesized entries ("LM" likes, "RTM" Supermix) are assembled
 * rather than published. Same list as `LibraryScreen`'s, in the ids video mode
 * uses them under.
 */
internal val NON_SAVABLE_VIDEO_PLAYLIST_IDS =
    setOf("WL", "VLWL", "LL", "VLLL", "LM", "VLLM", "RTM")

/**
 * The account's feeds that take a removal but never appear in the playlist
 * list, since `getVideoPlaylists` filters both of them out of it.
 */
private val WRITABLE_PINNED_PLAYLIST_IDS = setOf("WL", "VLWL", "LL", "VLLL")

/** Internal navigation state of the Library tab. */
private sealed interface LibraryPage {
    data object Root : LibraryPage
    data object History : LibraryPage
    data class Playlist(val playlist: VideoPlaylist) : LibraryPage

    /**
     * The device's own videos. One page rather than two, because the step in
     * to a folder is owned by DeviceVideosScreen - which local-only mode hosts
     * directly, with no Library around it.
     */
    data object DeviceVideos : LibraryPage
}

/**
 * Video-mode Library tab: pinned Watch Later / Liked videos entries, a watch
 * history preview and the user's YouTube playlists, with playlist drill-in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLibraryContent(
    viewModel: HomeViewModel,
    onOpenDownloads: () -> Unit,
    /** Open a creator's page, from the long-press sheet on any video row. */
    onOpenChannel: ((String) -> Unit)? = null,
    onVideoClick: (VideoItem) -> Unit,
    /**
     * Play a video *as part of* the playlist it was tapped in, so the rest of it
     * becomes the queue. Separate from [onVideoClick] because the two mean
     * different things: everywhere else here (history, the pinned feeds) a tap
     * really is a one-off video.
     */
    onPlayQueue: ((com.ivor.ivormusic.data.VideoQueue) -> Unit)? = null,
    /**
     * Play a file from the device, with the list it was tapped in as the queue.
     *
     * Separate from [onPlayQueue] because a device video is not a [VideoItem]
     * the rest of the app can act on - there is no id to resolve, no channel
     * and nothing to fetch - so the player is handed the files themselves and
     * builds its own queue over local sources.
     */
    onPlayDeviceVideos: ((List<com.ivor.ivormusic.data.LocalVideo>, com.ivor.ivormusic.data.LocalVideo) -> Unit)? = null,
    onLoginClick: () -> Unit,
    contentPadding: PaddingValues,
    /** Queue a video from the history or playlist pages. */
    onEnqueueVideo: ((VideoItem, Boolean) -> Unit)? = null,
    /**
     * Open straight onto a playlist, for callers outside the Library that have
     * one in hand - a playlist link shared into the app. Same hand-off shape as
     * the music Library's `initialPlaylist`: the caller clears it through the
     * consumed callback, so coming back to the tab later lands on the list
     * rather than re-opening the playlist.
     */
    initialPlaylist: VideoPlaylist? = null,
    onInitialPlaylistConsumed: () -> Unit = {},
    /**
     * Hoisted by HomeScreen for the tab's root page only. History and playlist
     * pages are drill-ins popped with Back, so scrolling the root beneath them
     * would act on a list the user cannot see.
     */
    rootListState: LazyListState = rememberLazyListState()
) {
    val isYouTubeConnected by viewModel.isYouTubeConnected.collectAsState()
    val historyVideos by viewModel.historyVideos.collectAsState()
    // Less the ones kept to music mode (#357); the save sheets still see them all.
    val playlists by viewModel.videoModePlaylists.collectAsState()
    // Every playlist the user owns, kept to music mode or not, for write checks.
    val writablePlaylists by viewModel.videoPlaylists.collectAsState()
    val isPlaylistsLoading by viewModel.isVideoPlaylistsLoading.collectAsState()
    // Playlists kept as references, from either mode. Device-local, so unlike
    // the account's own they are there signed out.
    val savedPlaylists by viewModel.videoModeSavedPlaylists.collectAsState()
    val playlistModes by viewModel.playlistModes.collectAsState()

    val deviceVideos by viewModel.deviceVideos.collectAsState()
    val deviceFolders by viewModel.deviceVideoFolders.collectAsState()
    val isDeviceVideosLoading by viewModel.isDeviceVideosLoading.collectAsState()
    val hasScannedDeviceVideos by viewModel.hasScannedDeviceVideos.collectAsState()
    val videoAccess = com.ivor.ivormusic.ui.components.rememberVideoMediaAccessState()
    // Sort belongs to the session rather than to a page, so walking between
    // folders keeps the order the user chose instead of resetting each time.
    var deviceSort by remember { mutableStateOf(com.ivor.ivormusic.data.LocalVideoSort.RECENT) }

    var page by remember { mutableStateOf<LibraryPage>(LibraryPage.Root) }

    // Long press on the root's history row. Hosted at this level rather than
    // inside LibraryRoot because the sheet acts on the ViewModel, which the
    // root composable deliberately does not take.
    val context = LocalContext.current
    var rootOptionsTarget by remember { mutableStateOf<VideoItem?>(null) }
    val rootRemoval by viewModel.lastHistoryRemoval.collectAsState()
    val rootRemovalSnackbar = remember { SnackbarHostState() }
    rootOptionsTarget?.let { video ->
        VideoOptionsSheetHost(
            video = video,
            viewModel = viewModel,
            onDismiss = { rootOptionsTarget = null },
            onEnqueue = onEnqueueVideo?.let { enqueue -> { next -> enqueue(video, next) } },
            // The preview row is history, so removing an entry has the same
            // visible meaning here as on the history page itself.
            onRemoveFromHistory = { viewModel.removeVideoFromHistory(video) },
            onOpenChannel = onOpenChannel
        )
    }

    LaunchedEffect(isYouTubeConnected) {
        if (historyVideos.isEmpty()) viewModel.loadYouTubeHistory()
        if (isYouTubeConnected) viewModel.loadVideoPlaylists()
    }

    // Scanned only once the section is actually open, and re-scanned whenever
    // access widens - a partial grant extended through the picker returns more
    // files, and nothing else would tell the list to look again.
    LaunchedEffect(page, videoAccess.access) {
        if (page == LibraryPage.DeviceVideos && videoAccess.isReadable) viewModel.loadDeviceVideos()
    }

    // Handed a playlist from outside the tab. Loads its videos the same way
    // opening one from the root does, since the page reads them off the
    // ViewModel rather than fetching its own.
    LaunchedEffect(initialPlaylist) {
        val playlist = initialPlaylist ?: return@LaunchedEffect
        viewModel.loadPlaylistVideos(playlist.playlistId)
        page = LibraryPage.Playlist(playlist)
        onInitialPlaylistConsumed()
    }

    PredictiveBackStack(
        childOpen = page != LibraryPage.Root,
        onBack = { page = LibraryPage.Root },
        background = {
            Box(modifier = Modifier.fillMaxSize()) {
            LibraryRoot(
                isLoggedIn = isYouTubeConnected,
                historyVideos = historyVideos,
                playlists = playlists,
                savedPlaylists = savedPlaylists,
                isPlaylistsLoading = isPlaylistsLoading,
                onVideoClick = onVideoClick,
                onVideoLongPress = { rootOptionsTarget = it },
                onLoginClick = onLoginClick,
                onOpenHistory = { page = LibraryPage.History },
                onOpenDeviceVideos = { page = LibraryPage.DeviceVideos },
                onOpenDownloads = onOpenDownloads,
                onOpenPlaylist = { playlist ->
                    viewModel.loadPlaylistVideos(playlist.playlistId)
                    page = LibraryPage.Playlist(playlist)
                },
                onCreatePlaylist = { name, onDevice ->
                    viewModel.createVideoPlaylist(name, onDevice)
                },
                onDeletePlaylist = { playlist -> viewModel.deleteVideoPlaylist(playlist.playlistId) },
                onRenamePlaylist = { playlist, name ->
                    viewModel.renameLocalVideoPlaylist(playlist.playlistId, name)
                },
                onRemoveSavedPlaylist = { playlist ->
                    viewModel.removeSavedPlaylist(playlist.playlistId)
                },
                listState = rootListState,
                onRefresh = {
                    viewModel.loadYouTubeHistory()
                    if (isYouTubeConnected) viewModel.loadVideoPlaylists(force = true)
                },
                contentPadding = contentPadding,
                importAction = {
                    com.ivor.ivormusic.ui.library.PlaylistImportButton(viewModel, videos = true)
                },
                fromMusicMode = viewModel.musicPlaylistsForVideo.collectAsState().value,
                playlistModes = playlistModes,
                onPlaylistModeChange = viewModel::setPlaylistMode
            )

            // Undo for a removal taken from the root's history row. Hosted here
            // rather than app-wide because the action exists on exactly one
            // page, and gated on that page because the history page composes its
            // own host over the same flow - both alive would show it twice.
            LaunchedEffect(rootRemoval?.id, page) {
                val removal = rootRemoval?.takeIf { page == LibraryPage.Root }
                    ?: return@LaunchedEffect
                val result = rootRemovalSnackbar.showSnackbar(
                    message = context.getString(R.string.vh_removed_from_history),
                    actionLabel = context.getString(R.string.undo),
                    withDismissAction = false,
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoHistoryRemoval()
                } else {
                    viewModel.clearHistoryRemoval()
                }
            }
            DismissibleSnackbarHost(
                hostState = rootRemovalSnackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Clear of whatever the host puts at the bottom - the nav
                    // bar, the mini player when one is up.
                    .padding(bottom = contentPadding.calculateBottomPadding())
            )
            }
        }
    ) { committedByGesture ->
    AnimatedContent(
        targetState = page,
        label = "LibraryPage",
        transitionSpec = {
            val content = when {
                // The finger already performed this exit.
                committedByGesture -> EnterTransition.None togetherWith ExitTransition.None
                targetState == LibraryPage.Root ->
                    fadeIn() togetherWith (slideOutHorizontally { it } + fadeOut())
                else ->
                    (slideInHorizontally { it } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
            }
            // The Root state of this layer is empty, so the default
            // SizeTransform would animate the container between nothing and
            // full screen and clip the page to it on the way.
            content using SizeTransform(clip = false) { _, _ -> snap() }
        }
    ) { target ->
        when (target) {
            // The root lives underneath now; this layer is empty over it, and
            // full size so both states measure the same.
            is LibraryPage.Root -> Spacer(Modifier.fillMaxSize())

            is LibraryPage.History -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                var confirmClearHistory by remember { mutableStateOf(false) }
                if (confirmClearHistory) {
                    ClearHistoryDialog(
                        onDismiss = { confirmClearHistory = false },
                        onConfirm = {
                            viewModel.clearVideoHistory()
                            confirmClearHistory = false
                        }
                    )
                }
                SubPageTopBar(
                    title = stringResource(R.string.vl_watch_history),
                    onBack = { page = LibraryPage.Root },
                    actions = {
                        // Only offered when there is something to clear, so the
                        // control never promises an action that would do nothing.
                        if (historyVideos.isNotEmpty()) {
                            IconButton(onClick = { confirmClearHistory = true }) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = stringResource(R.string.vh_clear_history),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                )
                VideoHistoryContent(
                    viewModel = viewModel,
                    onVideoClick = onVideoClick,
                    onLoginClick = onLoginClick,
                    contentPadding = contentPadding,
                    showHero = false,
                    onEnqueueVideo = onEnqueueVideo,
                    onOpenChannel = onOpenChannel
                )
            }

            is LibraryPage.DeviceVideos -> DeviceVideosScreen(
                videos = deviceVideos,
                folders = deviceFolders,
                access = videoAccess.access,
                isLoading = isDeviceVideosLoading,
                hasScanned = hasScannedDeviceVideos,
                sort = deviceSort,
                onSortChange = { deviceSort = it },
                onRequestAccess = { videoAccess.launchRequest() },
                onRefresh = { viewModel.loadDeviceVideos() },
                onPlay = { ordered, video -> onPlayDeviceVideos?.invoke(ordered, video) },
                // SubPageTopBar above already sits in the status bar area, so
                // the grid must not take the top inset a second time - the same
                // split VideoHistoryContent makes between its embedded and
                // standalone forms.
                contentPadding = PaddingValues(
                    bottom = contentPadding.calculateBottomPadding()
                ),
                topBar = {
                    SubPageTopBar(
                        title = stringResource(R.string.dv_on_this_device),
                        onBack = { page = LibraryPage.Root }
                    )
                },
                folderTopBar = { title, onBack -> SubPageTopBar(title = title, onBack = onBack) },
                modifier = Modifier.background(MaterialTheme.colorScheme.background)
            )

            is LibraryPage.Playlist -> VideoPlaylistDetail(
                playlist = target.playlist,
                viewModel = viewModel,
                onVideoClick = onVideoClick,
                onPlayQueue = onPlayQueue,
                onBack = { page = LibraryPage.Root },
                contentPadding = contentPadding,
                // Removing a row is a write, so it is offered only on the
                // playlists the user can actually write to: the pinned feeds,
                // the account's own and the device's. Derived rather than
                // passed in, because this tab opens playlists that are not the
                // user's - saved ones from the root, shared ones handed in
                // through initialPlaylist - and on those the write fails, which
                // showed as the row disappearing and coming back.
                allowRemove = target.playlist.playlistId in WRITABLE_PINNED_PLAYLIST_IDS ||
                    writablePlaylists.any { it.playlistId == target.playlist.playlistId },
                onEnqueueVideo = onEnqueueVideo,
                onOpenChannel = onOpenChannel
            )
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryRoot(
    isLoggedIn: Boolean,
    historyVideos: List<VideoItem>,
    playlists: List<VideoPlaylist>,
    savedPlaylists: List<VideoPlaylist>,
    isPlaylistsLoading: Boolean,
    onVideoClick: (VideoItem) -> Unit,
    /**
     * Long press on a history card. Same sheet as every other video card in the
     * app - the preview row is a history list, not a decoration, so a card here
     * has exactly as much to act on as one on the history page itself.
     */
    onVideoLongPress: (VideoItem) -> Unit,
    onLoginClick: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDeviceVideos: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenPlaylist: (VideoPlaylist) -> Unit,
    /** Name, and whether it goes on the device rather than to the account. */
    onCreatePlaylist: (String, Boolean) -> Unit,
    onDeletePlaylist: (VideoPlaylist) -> Unit,
    onRenamePlaylist: (VideoPlaylist, String) -> Unit,
    onRemoveSavedPlaylist: (VideoPlaylist) -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
    listState: LazyListState = rememberLazyListState(),
    /** The playlist import button; supplied by the caller, which holds the ViewModel. */
    importAction: @Composable () -> Unit = {},
    /** Music mode's device playlists, as videos. */
    fromMusicMode: List<VideoPlaylist> = emptyList(),
    /** Playlists kept to one mode, and the way to change that (#357). One call site, wired. */
    playlistModes: Map<String, PlaylistMode>,
    onPlaylistModeChange: (String, PlaylistMode?) -> Unit
) {
    fun modeAction(playlist: VideoPlaylist) =
        PlaylistModeAction(playlistModes[playlist.playlistId], PlaylistMode.VIDEO) { mode ->
            onPlaylistModeChange(playlist.playlistId, mode)
        }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreateVideoPlaylistDialog(
            canUseAccount = isLoggedIn,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, onDevice ->
                onCreatePlaylist(name, onDevice)
                showCreateDialog = false
            }
        )
    }

    var finding by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    // Saved ones lead: not the user's own, but deliberately kept, and the half
    // that is still there signed out.
    val savedIds = remember(savedPlaylists) { savedPlaylists.mapTo(HashSet()) { it.playlistId } }
    val everyPlaylist = remember(savedPlaylists, playlists) { (savedPlaylists + playlists).distinctBy { it.playlistId } }
    val canFind = everyPlaylist.size + fromMusicMode.size >= SEARCH_FIELD_MIN_ITEMS
    val terms = remember(finding, canFind) { LocalSearchMatcher.terms(if (canFind) finding else "") }
    val shown = remember(everyPlaylist, terms) {
        everyPlaylist.filter { LocalSearchMatcher.matches(terms, it.title, it.subtitle) }
    }
    val shownFromMusic = remember(fromMusicMode, terms) {
        fromMusicMode.filter { LocalSearchMatcher.matches(terms, it.title, it.subtitle) }
    }

    ExpressivePullToRefresh(
        // The pull spinner only represents a refresh over existing playlists;
        // the empty first load is the skeleton's job below.
        isRefreshing = isPlaylistsLoading && playlists.isNotEmpty(),
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        // No spacing of its own: the playlists are segmented groups, and a
        // list's spacing would pull them apart.
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = contentPadding
        ) {
            item(key = "title") {
                SubscriptionsHeadline(title = stringResource(R.string.tab_library), subtitle = null)
            }

            // What was being watched comes first: going back to it is what
            // this page is opened for most.
            if (historyVideos.isNotEmpty()) {
                item(key = "history") {
                    Column(Modifier.padding(top = 12.dp)) {
                        SectionHeading(stringResource(R.string.history)) {
                            TextButton(onClick = onOpenHistory) { Text(stringResource(R.string.action_see_all)) }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(historyVideos.take(12).distinctBy { it.videoId }, key = { it.videoId }) { video ->
                                HistoryPreviewCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    onLongClick = { onVideoLongPress(video) }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "places") {
                val watchLater = stringResource(R.string.video_options_watch_later)
                val liked = stringResource(R.string.liked_videos)
                LibraryPlaces(
                    buildList {
                        if (isLoggedIn) {
                            add(LibraryPlace(Icons.Rounded.WatchLater, watchLater) {
                                onOpenPlaylist(VideoPlaylist("WL", watchLater))
                            })
                            add(LibraryPlace(Icons.Rounded.ThumbUp, liked) {
                                onOpenPlaylist(VideoPlaylist("LL", liked))
                            })
                        }
                        add(LibraryPlace(Icons.Rounded.DownloadDone, stringResource(R.string.vl_downloads), onOpenDownloads))
                        add(LibraryPlace(Icons.Rounded.PhoneAndroid, stringResource(R.string.dv_on_this_device), onOpenDeviceVideos))
                        // Its shelf is the way in once there is something on it.
                        if (historyVideos.isEmpty()) {
                            add(LibraryPlace(Icons.Rounded.History, stringResource(R.string.history), onOpenHistory))
                        }
                    }
                )
            }

            // Creating one needs no session: signed out it goes on the device.
            item(key = "playlists") {
                SectionHeading(stringResource(R.string.your_playlists), Modifier.padding(top = 20.dp, bottom = 4.dp)) {
                    // m3u/m3u8 and NewPipe or PipePipe backups in, as local
                    // video playlists; the same button music's Library has.
                    importAction()
                    FilledTonalButton(
                        onClick = { showCreateDialog = true },
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_new))
                    }
                }
            }
            if (canFind) item(key = "find") {
                SearchField(
                    query = finding,
                    onQueryChange = { finding = it },
                    placeholder = stringResource(R.string.search_playlists_placeholder),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                )
            }

            itemsIndexed(shown, key = { _, it -> "playlist_${it.playlistId}" }) { index, playlist ->
                val isSaved = playlist.playlistId in savedIds
                val isLocal = LocalVideoPlaylistsRepository.isLocal(playlist.playlistId)
                PlaylistRow(
                    playlist = playlist,
                    index = index,
                    count = shown.size,
                    onClick = { onOpenPlaylist(playlist) },
                    isSaved = isSaved,
                    onRemoveSaved = if (isSaved) ({ onRemoveSavedPlaylist(playlist) }) else null,
                    onDelete = if (isSaved) null else ({ onDeletePlaylist(playlist) }),
                    isLocal = isLocal,
                    onRename = if (isLocal && !isSaved) ({ name -> onRenamePlaylist(playlist, name) }) else null,
                    modeAction = modeAction(playlist),
                    modifier = Modifier.segmentedLine(index)
                )
            }

            // The skeleton stands in for the account fetch only. Signed out
            // there is nothing in flight, so an empty list is the answer.
            if (isLoggedIn && isPlaylistsLoading && playlists.isEmpty()) item(key = "loading") {
                SkeletonList(
                    count = 4,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    spacing = 2.dp
                ) { alpha -> PlaylistRowSkeleton(alpha = alpha) }
            } else if (everyPlaylist.isEmpty()) item(key = "none") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    KodaCat(CatMood.Sleeping, height = 112.dp)
                    Text(
                        text = stringResource(R.string.vl_no_playlists_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else if (shown.isEmpty() && shownFromMusic.isEmpty()) item(key = "not_found") {
                SearchEmptyState(
                    title = stringResource(R.string.vl_no_playlist_called, finding.trim()),
                    hint = stringResource(R.string.vl_no_playlist_called_hint)
                )
            }

            // Music mode's device playlists, playable here as videos. Read-only
            // in this mode (no delete or rename): they are edited where they
            // live. See HomeViewModel.musicPlaylistsForVideo.
            if (shownFromMusic.isNotEmpty()) {
                item(key = "from_music_header") {
                    SectionHeading(stringResource(R.string.vl_from_music_mode), Modifier.padding(top = 20.dp))
                }
                itemsIndexed(shownFromMusic, key = { _, it -> "from_music_${it.playlistId}" }) { index, playlist ->
                    PlaylistRow(
                        playlist = playlist,
                        index = index,
                        count = shownFromMusic.size,
                        onClick = { onOpenPlaylist(playlist) },
                        modeAction = modeAction(playlist),
                        modifier = Modifier.segmentedLine(index)
                    )
                }
            }

            // Signed out only the account half is unreachable, so the
            // invitation goes under what is already here.
            if (!isLoggedIn) item(key = "sign_in") { LibraryLoginCard(onLoginClick = onLoginClick) }

            item(key = "end") { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }
}

/**
 * Confirmation for emptying the watch history.
 *
 * The body names the limit rather than leaving it to be discovered: this clears
 * Koda's own history, and someone signed in would otherwise reasonably read the
 * control as deleting their YouTube history too.
 */
@Composable
private fun ClearHistoryDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        },
        title = { Text(stringResource(R.string.vh_clear_history)) },
        text = { Text(stringResource(R.string.vh_clear_history_body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(stringResource(R.string.vh_clear_history_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/**
 * Name a new playlist and choose where it lives.
 *
 * The selector only appears when there is an account to choose, because with
 * one option a segmented control is a label pretending to be a control. Signed
 * in the default stays YouTube, which is what this button has always made and
 * what syncs everywhere; signed out the device is the only answer and the
 * dialog says so in a line of helper text rather than a disabled toggle.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CreateVideoPlaylistDialog(
    canUseAccount: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, onDevice: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var onDevice by remember { mutableStateOf(!canUseAccount) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.action_new_playlist)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (canUseAccount) {
                    val storageOptions = listOf(false, true)
                    val targetHaptics = com.ivor.ivormusic.util.rememberKodaHaptics()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(
                            ButtonGroupDefaults.ConnectedSpaceBetween
                        )
                    ) {
                        storageOptions.forEachIndexed { index, deviceOnly ->
                            val selected = onDevice == deviceOnly
                            ToggleButton(
                                checked = selected,
                                onCheckedChange = {
                                    if (!selected) {
                                        targetHaptics.subtle()
                                        onDevice = deviceOnly
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    storageOptions.lastIndex ->
                                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = if (deviceOnly) {
                                        stringResource(R.string.vl_target_device)
                                    } else {
                                        stringResource(R.string.vl_target_youtube)
                                    },
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = if (onDevice) {
                        stringResource(R.string.vl_local_playlist_note)
                    } else {
                        stringResource(R.string.vl_account_playlist_note)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, onDevice) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.action_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/** Rename a device playlist. Pre-filled and selected, so it is one keystroke. */
@Composable
private fun RenamePlaylistDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.rename_playlist)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.name_label)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(name) },
                enabled = name.isNotBlank() && name.trim() != currentName
            ) {
                Text(stringResource(R.string.action_rename))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

private class LibraryPlace(val icon: ImageVector, val name: String, val onClick: () -> Unit)

/** The fixed places, all one size: two to a row on a phone, all in one where there is room. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LibraryPlaces(places: List<LibraryPlace>) {
    val wide = com.ivor.ivormusic.ui.theme.windowDpSize().width >= 600.dp
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        places.chunked(if (wide) places.size else 2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { place ->
                    FilledTonalButton(
                        onClick = place.onClick,
                        shapes = ButtonDefaults.shapes(RoundedCornerShape(20.dp), RoundedCornerShape(12.dp)),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.weight(1f).height(64.dp)
                    ) {
                        Icon(place.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = place.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryPreviewCard(
    video: VideoItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .width(216.dp)
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(20.dp))
        ) {
            // The item overload rather than the URL one: it draws how far the
            // video was watched, and a device video's frame off its file.
            VideoThumbnail(
                video = video,
                modifier = Modifier.fillMaxSize(),
                indicatorSize = 26.dp
            )
            VideoThumbnailBadge(
                video = video,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            )
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.channelName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: VideoPlaylist,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
    /**
     * Kept, not owned. The row looks the same either way, and the actions
     * behind it are not: deleting somebody else's playlist is a write the
     * account has no rights to, so a saved row offers removing the reference
     * instead.
     */
    isSaved: Boolean = false,
    onRemoveSaved: (() -> Unit)? = null,
    /**
     * Held on this device. Changes what the delete confirmation claims, and
     * adds Rename: the account's own playlists are renamed through YouTube and
     * this app has never offered that, but a device playlist has nowhere else
     * to be renamed from.
     */
    isLocal: Boolean = false,
    onRename: ((String) -> Unit)? = null,
    /** Keep this playlist to one mode (#357); null where the row offers no such choice. */
    modeAction: com.ivor.ivormusic.ui.library.PlaylistModeAction? = null
) {
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    if (showRenameDialog && onRename != null) {
        RenamePlaylistDialog(
            currentName = playlist.title,
            onDismiss = { showRenameDialog = false },
            onRename = {
                showRenameDialog = false
                onRename(it)
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_playlist_q)) },
            text = {
                Text(
                    if (isLocal) {
                        "This will permanently delete \"${playlist.title}\" from this device."
                    } else {
                        "This will permanently remove \"${playlist.title}\" from your YouTube account."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete?.invoke()
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    val hasMenu = (isSaved && onRemoveSaved != null) || onDelete != null || modeAction != null
    VideoPlaylistLine(
        playlist = playlist,
        index = index,
        count = count,
        onClick = onClick,
        onLongClick = if (hasMenu) ({ showMenu = true }) else null,
        modifier = modifier,
        supporting = if (!isSaved && playlist.subtitle.isNullOrBlank()) null else ({
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // A fact about the row, not a status worth shouting: the
                // author beside it is what tells it from one of your own.
                if (isSaved) Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = listOfNotNull(
                        if (isSaved) stringResource(R.string.cd_saved) else null,
                        playlist.subtitle?.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }),
        trailing = if (!hasMenu) null else ({
            val removesSaved = isSaved && onRemoveSaved != null
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_playlist_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        modeAction?.let { action ->
                            com.ivor.ivormusic.ui.library.PlaylistModeMenuItem(
                                action,
                                onDone = { showMenu = false }
                            )
                        }
                        if (removesSaved) {
                            // Removing the reference, not the playlist: no
                            // confirmation, because nothing is destroyed and saving
                            // it again is one tap on its page.
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cd_remove_from_library)) },
                                onClick = {
                                    showMenu = false
                                    onRemoveSaved?.invoke()
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.BookmarkRemove, contentDescription = null)
                                }
                            )
                        } else if (onDelete != null) {
                            if (onRename != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_rename)) },
                                    onClick = {
                                        showMenu = false
                                        showRenameDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Edit, contentDescription = null)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.delete_playlist)) },
                                onClick = {
                                    showMenu = false
                                    showDeleteConfirm = true
                                },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) }
                            )
                        }
                    }
                }
        })
    )
}

@Composable
private fun LibraryLoginCard(onLoginClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 24.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.vl_login_wall),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(onClick = onLoginClick) {
                Icon(Icons.Rounded.Login, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.log_in_youtube))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SubPageTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
        },
        actions = actions,
        windowInsets = WindowInsets.statusBars,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}
