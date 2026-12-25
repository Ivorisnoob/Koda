package com.ivor.ivormusic.ui.home
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.ui.library.songRowClick
import com.ivor.ivormusic.ui.components.ExpressivePullToRefresh
import com.ivor.ivormusic.ui.components.MusicVideoToggleState
import com.ivor.ivormusic.ui.components.rememberMusicVideoToggleState
import com.ivor.ivormusic.ui.festive.snowLedge

/**
 * Spotlight: an alternative music Home built the way music apps are actually
 * built, off by default and chosen in onboarding or from Settings.
 *
 * Under All it reads top to bottom in the order people reach for music:
 *
 * **Your rotation.** The things already in hand - Liked, playlists, songs,
 * albums and artists from the play history - as one row of shaped covers. Each
 * kind keeps one shape (a playlist is always the rounded square, an artist the
 * circle every person is drawn as in this app), so the row is learned rather
 * than read. It replaced a two-column tile grid (December 2026) that looked
 * like another app's and fitted six things where the row fits a dozen.
 *
 * **Your Mix**, with Play and Spin as equals, then **Quick picks**: a *paged*
 * block of four song rows that snaps, so it never competes with vertical
 * scrolling, with a straight "play a random one" beside Spin.
 *
 * **On repeat** and **the last seven days**, from the device's own history,
 * the second of them the way into Recap. Then artwork shelves, which is what
 * the rest of every music home is, and what the previous attempt at an
 * alternative Home wrongly threw away.
 *
 * **Same data, different composition.** Every value comes from a flow
 * [HomeViewModel] already exposes. No new ViewModel; the one fetch All makes
 * that Classic does not is the For you tab's discovery, and only once its
 * shelves scroll into view. The moment
 * Spotlight owns data the classic Home does not, there are two Homes to keep
 * working and one quietly falls behind.
 *
 * **No filter row** (December 2026). Nine sideways chips read as another app's
 * and mixed two kinds of thing. The views of the listener's own music are the
 * page itself - Liked in the rotation, Recent as Jump back in, For you as the
 * discovery shelves - and YouTube Music's own pages (Home, Explore, Charts,
 * New) are Browse tiles further down, each opening as a page of its own with
 * a back header. [filter] still names the page shown; All is the page.
 */
@Composable
fun SpotlightHomeContent(
    songs: List<Song>,
    recentlyPlayed: List<Song>,
    likedSongs: List<Song>,
    playlists: List<PlaylistDisplayItem>,
    isInitialLoading: Boolean = false,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)? = null,
    onPlaySongs: (List<Song>, Song?) -> Unit,
    onRecentClick: (Song) -> Unit,
    onPlaylistClick: (PlaylistDisplayItem) -> Unit = {},
    onOpenLiked: () -> Unit = {},
    /** The arrow in each shelf's header. Required: left unwired it is a dead button. */
    onOpenShelf: (HomeShelf) -> Unit,
    /** Hold a playlist, an album or an artist. Required: a card without it ignores the hold. */
    onHoldCollection: (HeldCollection) -> Unit,
    /** False while a page is open over this one: back is then that page's. */
    handlesBack: Boolean,
    /** Opens Spin on the pool the quick picks are showing. */
    onSpinClick: (SpinSource) -> Unit,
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
    listState: LazyListState = rememberLazyListState(),
    /**
     * The chip row's choice, held by the caller beside [listState]. A Home tab
     * switch takes this screen out of composition, so state kept in here -
     * even saveable state - came back as All every time the Library was
     * visited and left. No default, so a new call site cannot forget it.
     */
    filter: SpotlightFilter,
    onFilterChange: (SpotlightFilter) -> Unit,
    /**
     * Sections switched off under Home and navigation. Speed dial is this
     * Home's shortcut grid; Recent albums and Mixes are Classic's alone.
     */
    hiddenSections: Set<com.ivor.ivormusic.data.HomeSection> = emptySet(),
    /**
     * Offline, [offlineSongs] (downloads, then fully cached songs) lead the
     * page, as they do on Classic: the quick picks and YouTube's tabs are
     * mostly songs that need a connection. No defaults, so the one call site
     * cannot leave the shelf unwired.
     */
    isOffline: Boolean,
    offlineSongs: List<Song>,
    /**
     * An album from Your rotation. Required: Classic's Recent albums opens
     * the same way (a release page, else the songs heard from it), and a
     * rotation cover that does nothing is a dead card.
     */
    onRecentAlbumClick: (RecentAlbum) -> Unit,
    /** Opens another Koda Cloud device's remote, by id. Required for the same reason. */
    onOpenLiveDevice: (String) -> Unit,
) {
    val isRefreshing by viewModel.isLoading.collectAsState()

    val discoverySongs by viewModel.discoverySongs.collectAsState()
    val discoveryCollections by viewModel.discoveryCollections.collectAsState()
    val isDiscoveryLoading by viewModel.isDiscoveryLoading.collectAsState()
    val musicBrowse by viewModel.musicBrowse.collectAsState()
    val speedDial by viewModel.speedDial.collectAsState()
    val playCounts by viewModel.playCounts.collectAsState()
    val recentAlbums by viewModel.recentAlbums.collectAsState()
    val topArtists by viewModel.topArtists.collectAsState()
    val artistPhotos by viewModel.artistPhotos.collectAsState()
    val weekListening by viewModel.weekListening.collectAsState()
    val live by com.ivor.ivormusic.cloud.CloudLive.state.collectAsState()
    // Another device playing while this one also plays: the mini player's
    // remote pill only stands in for one that plays while this one does not,
    // so this is the only place Play here is a tap away from Home for it.
    val otherDevicesPlaying = remember(live) {
        val shown = live.remote?.id
        live.peers.filter { it.isPlaying && it.id != shown }
    }
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()

    // Fetched when its tab is opened rather than with the rest of Home: it is
    // several searches plus a radio call, and most sessions never look at it.
    LaunchedEffect(filter) {
        if (filter == SpotlightFilter.Recommended) viewModel.loadDiscovery()
        filter.browseKey()?.let { viewModel.loadMusicBrowse(it) }
    }

    // Everything the quick picks are drawn from, of which they show the first
    // twelve. A random song comes from the whole of it, not only the twelve
    // on screen, or "random" would keep landing on the same few.
    val quickPickPool = remember(filter, songs, likedSongs, recentlyPlayed, discoverySongs) {
        when (filter) {
            SpotlightFilter.Liked -> likedSongs
            SpotlightFilter.Recent -> recentlyPlayed
            SpotlightFilter.Recommended -> discoverySongs
            SpotlightFilter.MusicHome, SpotlightFilter.Explore, SpotlightFilter.Charts, SpotlightFilter.NewReleases -> emptyList()
            else -> songs
        }
    }
    val quickPicks = remember(quickPickPool) { quickPickPool.take(QUICK_PICK_PAGES * QUICK_PICK_ROWS) }

    // YouTube Music mints a handful of auto-generated mixes per account and
    // they arrive alongside real playlists. They are not something the user
    // made or saved, they churn on their own, and giving them a slot in a grid
    // of six pushes out things that were actually chosen. Dropped everywhere on
    // this screen rather than only from the grid, so they cannot come back in
    // through a shelf.
    val ownPlaylists = remember(playlists) { playlists.filterNot { isAutoMix(it.name) } }

    val rotation = remember(likedSongs, ownPlaylists, recentlyPlayed, recentAlbums, topArtists, artistPhotos) {
        buildRotation(likedSongs.size, ownPlaylists, recentlyPlayed, recentAlbums, topArtists, artistPhotos)
    }
    val showsRotation = filter == SpotlightFilter.All && rotation.isNotEmpty() &&
        com.ivor.ivormusic.data.HomeSection.SPEED_DIAL !in hiddenSections

    // An opened view (a Browse page, or a filter kept from before the row went)
    // closes with back: a mood inside Explore first, then the view itself.
    val moodOpen = filter == SpotlightFilter.Explore && musicBrowse[BROWSE_MOOD] != null
    val closeView: () -> Unit = {
        if (moodOpen) viewModel.closeMood() else onFilterChange(SpotlightFilter.All)
    }
    androidx.activity.compose.BackHandler(enabled = handlesBack && filter != SpotlightFilter.All, onBack = closeView)
    // A view opens at its top, and the page comes back at its top. Only on a
    // change made while shown: coming back to Home keeps where it was.
    var shownFilter by remember { mutableStateOf(filter) }
    LaunchedEffect(filter) {
        if (filter != shownFilter) {
            shownFilter = filter
            listState.scrollToItem(0)
        }
    }

    ExpressivePullToRefresh(
        // The discovery tab has its own fetch, so its own spinner: pulling on
        // it and watching the library reload would be the gesture doing
        // something other than what the screen is showing.
        isRefreshing = (isRefreshing || isDiscoveryLoading) && !isInitialLoading,
        onRefresh = {
            val browseKey = filter.browseKey()
            if (browseKey != null) {
                viewModel.loadMusicBrowse(browseKey, force = true)
            } else if (filter == SpotlightFilter.Recommended) {
                viewModel.loadDiscovery(force = true)
            } else {
                viewModel.refresh(excludedFolders, manualScan)
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        // The top bar floats over the page; see FloatingTopBarHost.
        val scrolledPastTop by remember(listState) {
            androidx.compose.runtime.derivedStateOf { listState.canScrollBackward }
        }
        com.ivor.ivormusic.ui.components.FloatingTopBarHost(
            scrolledPastTop = scrolledPastTop,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            bar = {
                TopBarSection(
                    onProfileClick = onProfileClick,
                    onSettingsClick = onSettingsClick,
                    onDownloadsClick = onDownloadsClick,
                    isDarkMode = isDarkMode,
                    viewModel = viewModel,
                    videoMode = videoMode,
                    onVideoModeToggle = onVideoModeToggle,
                    showModeToggle = showModeToggle,
                    modeToggleState = modeToggleState,
                )
            }
        ) { barHeight ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = contentPadding,
        ) {
            item(key = "topbar") { Spacer(Modifier.height(barHeight)) }

            if (filter != SpotlightFilter.All) {
                item(key = "view-header") {
                    SpotlightViewHeader(filter = filter, onBack = closeView)
                }
            }

            // Another of the profile's devices playing too: its row, with
            // Play here, above everything else under All.
            if (filter == SpotlightFilter.All) {
                otherDevicesPlaying.forEach { peer ->
                    item(key = "live-${peer.id}") {
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).widthIn(max = SPOTLIGHT_CARD_MAX_WIDTH)) {
                            com.ivor.ivormusic.ui.cloud.LiveDeviceRow(
                                peer = peer,
                                isMoving = live.takingFrom == peer.id,
                                onOpen = { onOpenLiveDevice(peer.id) },
                            )
                        }
                    }
                }
            }

            // Friends listening now, invitations and what was sent; nothing otherwise.
            if (filter == SpotlightFilter.All) {
                item(key = "friends") { com.ivor.ivormusic.ui.friends.HomeFriendsStrip(sidePadding = 16.dp) }
            }

            // Your rotation only makes sense unfiltered: "the things you
            // reach for" is not a thing you scope.
            if (showsRotation) {
                item(key = "rotation-header") {
                    SpotlightSectionHeader(title = stringResource(R.string.spotlight_rotation))
                }
                item(key = "rotation") {
                    val likedName = stringResource(R.string.liked_songs)
                    SpotlightRotation(
                        onHold = { item ->
                            when (item) {
                                is RotationItem.Liked -> onHoldCollection(likedCollection(likedName, item.count))
                                is RotationItem.Playlist -> onHoldCollection(HeldCollection.Playlist(item.playlist))
                                is RotationItem.Track -> onSongLongPress?.invoke(item.song)
                                is RotationItem.Album -> onHoldCollection(HeldCollection.Album(item.album))
                                is RotationItem.Artist ->
                                    onHoldCollection(HeldCollection.Artist(item.artist.name, null, item.photo))
                            }
                        },
                        items = rotation,
                        onClick = { item ->
                            when (item) {
                                is RotationItem.Liked -> onOpenLiked()
                                is RotationItem.Playlist -> onPlaylistClick(item.playlist)
                                is RotationItem.Track -> onRecentClick(item.song)
                                is RotationItem.Album -> onRecentAlbumClick(item.album)
                                is RotationItem.Artist -> viewModel.requestArtistPage(item.artist.name)
                            }
                        },
                    )
                }
            }

            // What will play without a connection, first and only while
            // offline. Under All alone: a filter is a choice of what to look
            // at, and this answers a different question.
            if (filter == SpotlightFilter.All && isOffline && offlineSongs.isNotEmpty()) {
                val readyOffline = offlineSongs.take(QUICK_PICK_PAGES * QUICK_PICK_ROWS)
                item(key = "offline-header") {
                    SpotlightSectionHeader(
                        title = stringResource(R.string.ready_offline),
                        subtitle = stringResource(R.string.home_offline_subtitle),
                        actionLabel = stringResource(R.string.action_play_all),
                        onAction = { onPlaySongs(offlineSongs, offlineSongs.firstOrNull()) },
                        onShowAll = { onOpenShelf(HomeShelf.Offline) },
                    )
                }
                item(key = "offline-songs") {
                    SpotlightQuickPicks(
                        songs = readyOffline,
                        onSongClick = { onPlaySongs(offlineSongs, it) },
                        onSongLongPress = onSongLongPress,
                    )
                }
            }

            // First load of the discovery tab: the grid below is empty and
            // will be for a second or two of network, and an empty page reads
            // as "nothing to suggest" rather than "still asking".
            if (filter == SpotlightFilter.Recommended && isDiscoveryLoading && quickPicks.isEmpty()) {
                item(key = "discovery-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }
                }
            }

            // The mix as one thing to put on, ahead of the songs it is made
            // of. Not in your rotation as well: it would sit right above itself.
            if (filter == SpotlightFilter.All && songs.isNotEmpty()) {
                item(key = "mix-card") {
                    SpotlightMixCard(
                        songs = songs,
                        onPlay = { onPlaySongs(songs, songs.firstOrNull()) },
                        onSpin = { onSpinClick(SpinSource.Mix) },
                    )
                }
            }

            if (quickPicks.isNotEmpty()) {
                item(key = "quick-header") {
                    SpotlightSectionHeader(
                        title = if (filter == SpotlightFilter.Recommended) {
                            stringResource(R.string.spotlight_new_for_you)
                        } else {
                            stringResource(R.string.spotlight_quick_picks)
                        },
                        subtitle = spotlightQuickPickCaption(filter),
                        actionLabel = stringResource(R.string.action_play_all),
                        onAction = { onPlaySongs(quickPicks, quickPicks.firstOrNull()) },
                        // Spin these: the wheel opens on the pool this header
                        // is showing, beside the other way to start it.
                        onSpin = { onSpinClick(filter.spinSource()) },
                        // And the way without the wheel: one song, picked at
                        // random, starts at once, with the rest of the pool
                        // after it as the queue.
                        onRandom = {
                            haptics.tick()
                            onPlaySongs(quickPickPool, quickPickPool.random())
                        },
                        onShowAll = {
                            when (filter) {
                                SpotlightFilter.Recommended -> onOpenShelf(HomeShelf.NewForYou)
                                SpotlightFilter.Liked -> onOpenLiked()
                                SpotlightFilter.Recent -> onOpenShelf(HomeShelf.Recent)
                                else -> onOpenShelf(HomeShelf.QuickPicks)
                            }
                        },
                        prominent = true,
                    )
                }
                item(key = "quick-picks") {
                    SpotlightQuickPicks(
                        songs = quickPicks,
                        onSongClick = { onPlaySongs(quickPicks, it) },
                        onSongLongPress = onSongLongPress,
                    )
                }
            }

            // YouTube Music's own pages, where the filter row used to send
            // people. Hidden offline: every one of them is a fetch.
            if (filter == SpotlightFilter.All && !isOffline) {
                item(key = "browse-header") {
                    SpotlightSectionHeader(
                        title = stringResource(R.string.spotlight_browse_title),
                        subtitle = stringResource(R.string.spotlight_browse_sub),
                    )
                }
                item(key = "browse-tiles") {
                    SpotlightBrowseTiles(onOpen = { haptics.subtle(); onFilterChange(it) })
                }
            }

            if (filter == SpotlightFilter.All &&
                speedDial.size >= SPEED_DIAL_MIN &&
                com.ivor.ivormusic.data.HomeSection.SPEED_DIAL !in hiddenSections
            ) {
                item(key = "repeat-header") {
                    SpotlightSectionHeader(
                        title = stringResource(R.string.spotlight_on_repeat),
                        subtitle = stringResource(R.string.spotlight_on_repeat_sub),
                        onShowAll = { onOpenShelf(HomeShelf.OnRepeat) },
                    )
                }
                item(key = "repeat-shelf") {
                    val res = androidx.compose.ui.platform.LocalContext.current.resources
                    SpotlightShelf(
                        items = speedDial.map { song ->
                            ShelfItem(
                                song.id,
                                song.title,
                                playCounts[song.id]?.let {
                                    res.getQuantityString(R.plurals.spotlight_plays, it, it)
                                } ?: song.artist,
                                song.albumArtUri?.toString() ?: song.thumbnailUrl,
                                song.albumArtUri?.toString() ?: song.highResThumbnailUrl,
                                mediaId = song.id,
                            )
                        },
                        onClick = { id ->
                            speedDial.find { it.id == id }?.let { onPlaySongs(speedDial, it) }
                        },
                        onHold = { id -> speedDial.find { it.id == id }?.let { onSongLongPress?.invoke(it) } },
                    )
                }
            }

            if (filter == SpotlightFilter.All) {
                weekListening?.let { week ->
                    item(key = "week") { SpotlightWeekCard(week) }
                }
            }

            // Under All the discovery shelves are asked for when they scroll
            // into view, not with Home: they are several searches and a radio
            // call, and most visits never scroll this far. Offline they would
            // only fail.
            if (filter == SpotlightFilter.All && !isOffline) {
                item(key = "discovery-trigger") {
                    LaunchedEffect(Unit) { viewModel.loadDiscovery() }
                    Spacer(Modifier.height(1.dp))
                }
            }

            // The discovery tab's shelves. A grid of songs answers "what do I
            // play next" and nothing else; a record, an hour somebody curated
            // and a whole catalogue are the other three ways people find music,
            // and none of them was reachable from this tab. Albums and artists
            // are under All too.
            if (filter == SpotlightFilter.Recommended || filter == SpotlightFilter.All) {
                // The For you view's songs, as a shelf: under All they are one
                // more way in, not the page.
                if (filter == SpotlightFilter.All && discoverySongs.isNotEmpty()) {
                    item(key = "discovery-songs-header") {
                        SpotlightSectionHeader(
                            title = stringResource(R.string.spotlight_new_for_you),
                            subtitle = stringResource(R.string.spotlight_new_for_you_caption),
                            actionLabel = stringResource(R.string.action_play_all),
                            onAction = { onPlaySongs(discoverySongs, discoverySongs.firstOrNull()) },
                            onShowAll = { onOpenShelf(HomeShelf.NewForYou) },
                        )
                    }
                    item(key = "discovery-songs") {
                        SpotlightShelf(
                            items = discoverySongs.take(SHELF_ITEMS).map {
                                ShelfItem(
                                    it.id,
                                    it.title,
                                    it.artist,
                                    it.albumArtUri?.toString() ?: it.thumbnailUrl,
                                    it.albumArtUri?.toString() ?: it.highResThumbnailUrl,
                                    mediaId = it.id,
                                )
                            },
                            onClick = { id ->
                                discoverySongs.find { it.id == id }?.let { onPlaySongs(discoverySongs, it) }
                            },
                            onHold = { id -> discoverySongs.find { it.id == id }?.let { onSongLongPress?.invoke(it) } },
                        )
                    }
                }
                if (discoveryCollections.albums.isNotEmpty()) {
                    item(key = "discovery-albums-header") {
                        SpotlightSectionHeader(
                            title = stringResource(R.string.spotlight_albums_to_explore),
                            subtitle = stringResource(R.string.spotlight_albums_to_explore_sub),
                            onShowAll = { onOpenShelf(HomeShelf.AlbumsToExplore) },
                        )
                    }
                    item(key = "discovery-albums") {
                        SpotlightShelf(
                            items = discoveryCollections.albums.map { it.toShelfItem() },
                            onClick = { id ->
                                discoveryCollections.albums.find { it.id == id }
                                    ?.let(onPlaylistClick)
                            },
                            onHold = { id ->
                                discoveryCollections.albums.find { it.id == id }
                                    ?.let { onHoldCollection(HeldCollection.Playlist(it)) }
                            },
                        )
                    }
                }

                if (discoveryCollections.artists.isNotEmpty() &&
                    com.ivor.ivormusic.data.HomeSection.ARTISTS !in hiddenSections
                ) {
                    item(key = "discovery-artists-header") {
                        SpotlightSectionHeader(
                            title = stringResource(R.string.spotlight_artists_for_you),
                            subtitle = stringResource(R.string.spotlight_artists_for_you_sub),
                            onShowAll = { onOpenShelf(HomeShelf.ArtistsForYou) },
                        )
                    }
                    item(key = "discovery-artists") {
                        SpotlightArtistRail(
                            artists = discoveryCollections.artists,
                            // The artist page lives in the Library tab, so this
                            // is the hand-off the player and the channel page
                            // already use rather than a route of its own.
                            onClick = { viewModel.requestArtistPage(it.name) },
                            onHold = { onHoldCollection(HeldCollection.Artist(it.name, it.id, it.thumbnailUrl)) },
                        )
                    }
                }

                if (filter == SpotlightFilter.Recommended && discoveryCollections.playlists.isNotEmpty()) {
                    item(key = "discovery-playlists-header") {
                        SpotlightSectionHeader(
                            title = stringResource(R.string.spotlight_playlists_to_try),
                            subtitle = stringResource(R.string.spotlight_playlists_to_try_sub),
                            onShowAll = { onOpenShelf(HomeShelf.PlaylistsToTry) },
                        )
                    }
                    item(key = "discovery-playlists") {
                        SpotlightShelf(
                            items = discoveryCollections.playlists.map { it.toShelfItem() },
                            onClick = { id ->
                                discoveryCollections.playlists.find { it.id == id }
                                    ?.let(onPlaylistClick)
                            },
                            onHold = { id ->
                                discoveryCollections.playlists.find { it.id == id }
                                    ?.let { onHoldCollection(HeldCollection.Playlist(it)) }
                            },
                        )
                    }
                }
            }

            if (filter != SpotlightFilter.Playlists &&
                filter != SpotlightFilter.Recommended &&
                filter.browseKey() == null &&
                recentlyPlayed.isNotEmpty() &&
                com.ivor.ivormusic.data.HomeSection.JUMP_BACK_IN !in hiddenSections
            ) {
                item(key = "recent-header") {
                    SpotlightSectionHeader(
                        title = stringResource(R.string.home_section_jump_back_in),
                        onShowAll = { onOpenShelf(HomeShelf.Recent) },
                    )
                }
                item(key = "recent-shelf") {
                    SpotlightShelf(
                        items = recentlyPlayed.take(SHELF_ITEMS).map {
                            ShelfItem(
                                it.id,
                                it.title,
                                it.artist,
                                it.albumArtUri?.toString() ?: it.thumbnailUrl,
                                it.albumArtUri?.toString() ?: it.highResThumbnailUrl,
                                mediaId = it.id,
                            )
                        },
                        onClick = { id ->
                            recentlyPlayed.find { it.id == id }?.let(onRecentClick)
                        },
                        onHold = { id -> recentlyPlayed.find { it.id == id }?.let { onSongLongPress?.invoke(it) } },
                    )
                }
            }

            if (filter == SpotlightFilter.All || filter == SpotlightFilter.Playlists) {
                if (ownPlaylists.isNotEmpty()) {
                    item(key = "playlists-header") {
                        SpotlightSectionHeader(
                            title = stringResource(R.string.spotlight_your_playlists),
                            onShowAll = { onOpenShelf(HomeShelf.Playlists) },
                        )
                    }
                    item(key = "playlists-shelf") {
                        SpotlightShelf(
                            items = ownPlaylists.take(SHELF_ITEMS).map {
                                ShelfItem(
                                    it.id,
                                    it.name,
                                    if (it.itemCount >= 0) "${it.itemCount} songs" else it.uploaderName,
                                    it.thumbnailUrl,
                                    com.ivor.ivormusic.data.googleImageAtSize(it.thumbnailUrl, 512),
                                )
                            },
                            onClick = { id ->
                                ownPlaylists.find { it.id == id }?.let(onPlaylistClick)
                            },
                            onHold = { id ->
                                ownPlaylists.find { it.id == id }?.let { onHoldCollection(HeldCollection.Playlist(it)) }
                            },
                        )
                    }
                }
            }

            // A filter that turned up nothing is a real state, and a blank page
            // reads as a bug rather than as an answer.
            filter.browseKey()?.let { key ->
                val mood = musicBrowse[BROWSE_MOOD]
                val showingMood = filter == SpotlightFilter.Explore && mood != null
                musicBrowseItems(
                    state = if (showingMood) mood!! else musicBrowse[key],
                    moodTitle = if (showingMood) mood!!.title else null,
                    onCloseMood = { viewModel.closeMood() },
                    onRetry = { viewModel.loadMusicBrowse(if (showingMood) BROWSE_MOOD else key, force = true) },
                    onLoadMore = { viewModel.loadMoreMusicBrowse(if (showingMood) BROWSE_MOOD else key) },
                    onPlaylistClick = onPlaylistClick,
                    onArtistClick = { viewModel.requestArtistPage(it.name) },
                    onPlayTracks = onPlaySongs,
                    onMoodClick = { viewModel.openMood(it) },
                    onHoldCollection = onHoldCollection,
                    onSongLongPress = onSongLongPress,
                )
            }

            if (filter.browseKey() == null && !isInitialLoading && !isDiscoveryLoading && quickPicks.isEmpty() &&
                (filter == SpotlightFilter.Recommended || !showsRotation) &&
                (filter != SpotlightFilter.Recommended || discoveryCollections.isEmpty()) &&
                (filter != SpotlightFilter.Playlists || ownPlaylists.isEmpty())
            ) {
                item(key = "empty") { SpotlightEmptyState(filter) }
            }

            item(key = "tail") { Spacer(Modifier.height(24.dp)) }
        }
        }
    }
}

/**
 * YouTube Music's own auto-generated mixes, by name.
 *
 * There is no flag on the playlist saying "we made this for you" - the only
 * signal is the title, so this matches the shapes YouTube ships: "My Supermix",
 * "Discover Mix", "New Release Mix", "Replay Mix", and the per-artist
 * "<Artist> Mix" / "My Mix 3" forms. Matched case-insensitively and anchored on
 * the word "mix", so a user's own playlist called "Late night mixtape" is kept.
 */
private val AUTO_MIX_PATTERNS = listOf(
    Regex("""^my\s+supermix$""", RegexOption.IGNORE_CASE),
    Regex("""^supermix$""", RegexOption.IGNORE_CASE),
    Regex("""^my\s+mix(\s+\d+)?$""", RegexOption.IGNORE_CASE),
    Regex("""^(discover|new\s+release|replay)\s+mix$""", RegexOption.IGNORE_CASE),
    Regex("""\bradio$""", RegexOption.IGNORE_CASE),
)

internal fun isAutoMix(name: String): Boolean {
    val trimmed = name.trim()
    return AUTO_MIX_PATTERNS.any { it.containsMatchIn(trimmed) }
}

private const val QUICK_PICK_ROWS = 4

/**
 * One quick-picks page per 360dp of width, at most three: a phone shows one
 * page of four rows as it always has, a tablet shows two or three columns of
 * them instead of one row stretched across the whole screen.
 */
private object QuickPickPageSize : PageSize {
    override fun androidx.compose.ui.unit.Density.calculateMainAxisPageSize(
        availableSpace: Int,
        pageSpacing: Int,
    ): Int {
        val columns = (availableSpace / 360.dp.roundToPx()).coerceIn(1, 3)
        return (availableSpace - pageSpacing * (columns - 1)) / columns
    }
}
private const val QUICK_PICK_PAGES = 3
private const val SHELF_ITEMS = 12

/* ------------------------------------------------------------------ */
/* Filters                                                             */
/* ------------------------------------------------------------------ */

/**
 * Deliberately not YouTube Music's mood chips. Those are a browse call, and
 * this screen resolves everything from flows that already exist, so the chips
 * scope what is genuinely on the device instead of implying a catalogue.
 */
enum class SpotlightFilter(val label: String, val quickPickCaption: String?) {
    All("All", null),

    /**
     * The one filter that is not a view of what the user already has.
     *
     * It sits second because it is a peer of All rather than a corner of the
     * screen: everything else here scopes the library, and this is the only
     * entry that answers "what should I listen to that I have not heard".
     */
    Recommended("For you", "Not in your library yet"),
    MusicHome("Home", null),
    Explore("Explore", null),
    Charts("Charts", null),
    NewReleases("New", null),
    Liked("Liked", "From songs you liked"),
    Recent("Recent", "From what you played lately"),
    Playlists("Playlists", null),
}

internal fun SpotlightFilter.browseKey(): String? = when (this) {
    SpotlightFilter.MusicHome -> BROWSE_HOME
    SpotlightFilter.Explore -> BROWSE_EXPLORE
    SpotlightFilter.Charts -> BROWSE_CHARTS
    SpotlightFilter.NewReleases -> BROWSE_NEW
    else -> null
}

/** The Spin pool matching what a filter shows, so "spin these" means these. */
private fun SpotlightFilter.spinSource(): SpinSource = when (this) {
    SpotlightFilter.Recommended -> SpinSource.ForYou
    SpotlightFilter.Liked -> SpinSource.Liked
    SpotlightFilter.Recent -> SpinSource.Recent
    else -> SpinSource.Mix
}

@Composable
private fun spotlightFilterLabel(filter: SpotlightFilter): String = when (filter) {
    SpotlightFilter.All -> stringResource(R.string.filter_all)
    SpotlightFilter.Recommended -> stringResource(R.string.filter_recommended)
    SpotlightFilter.Liked -> stringResource(R.string.filter_liked)
    SpotlightFilter.Recent -> stringResource(R.string.filter_recent)
    SpotlightFilter.Playlists -> stringResource(R.string.filter_playlists)
    SpotlightFilter.MusicHome -> stringResource(R.string.filter_music_home)
    SpotlightFilter.Explore -> stringResource(R.string.filter_explore)
    SpotlightFilter.Charts -> stringResource(R.string.filter_charts)
    SpotlightFilter.NewReleases -> stringResource(R.string.filter_new_releases)
}

@Composable
private fun spotlightQuickPickCaption(filter: SpotlightFilter): String? = when (filter) {
    SpotlightFilter.Recommended -> stringResource(R.string.spotlight_new_for_you_caption)
    SpotlightFilter.Liked -> stringResource(R.string.spotlight_caption_liked)
    SpotlightFilter.Recent -> stringResource(R.string.spotlight_caption_recent)
    SpotlightFilter.All -> stringResource(R.string.spotlight_quick_picks_from_mix)
    else -> null
}

/* ------------------------------------------------------------------ */
/* Your rotation                                                       */
/* ------------------------------------------------------------------ */

/** Room for twelve covers: past that the row is a library, not a rotation. */
private const val ROTATION_SIZE = 12

/** The Mix and week cards stop growing here on a wide window. */
private val SPOTLIGHT_CARD_MAX_WIDTH = 640.dp

internal sealed interface RotationItem {
    val key: String

    data class Liked(val count: Int) : RotationItem {
        override val key = "liked"
    }

    data class Playlist(val playlist: PlaylistDisplayItem) : RotationItem {
        override val key = "pl-${playlist.id}"
    }

    data class Track(val song: Song) : RotationItem {
        override val key = "tr-${song.id}"
    }

    data class Album(val album: RecentAlbum) : RotationItem {
        override val key = "al-${album.albumId ?: (album.title + "\u0000" + album.artist)}"
    }

    data class Artist(val artist: TopArtist, val photo: String?) : RotationItem {
        override val key = "ar-${artist.name.lowercase()}"
    }
}

/**
 * Liked first when there are any - the one destination every music app puts
 * first - then a playlist, a song, an album and an artist in turn, so the row
 * is never twelve of one thing and each kind's best comes early.
 */
internal fun buildRotation(
    likedCount: Int,
    playlists: List<PlaylistDisplayItem>,
    recent: List<Song>,
    albums: List<RecentAlbum>,
    artists: List<TopArtist>,
    artistPhotos: Map<String, String>,
): List<RotationItem> {
    val sources: List<Iterator<RotationItem>> = listOf(
        playlists.asSequence().map { RotationItem.Playlist(it) }.iterator(),
        recent.asSequence().map { RotationItem.Track(it) }.iterator(),
        albums.asSequence().map { RotationItem.Album(it) }.iterator(),
        artists.asSequence().map { RotationItem.Artist(it, artistPhotos[it.name]) }.iterator(),
    )
    val out = ArrayList<RotationItem>(ROTATION_SIZE)
    val keys = HashSet<String>()
    if (likedCount > 0) out += RotationItem.Liked(likedCount).also { keys += it.key }
    while (out.size < ROTATION_SIZE && sources.any { it.hasNext() }) {
        for (source in sources) {
            if (out.size >= ROTATION_SIZE) break
            // Keys are unique per kind already; this guards the LazyRow from
            // a playlist listed twice by two stores.
            while (source.hasNext()) {
                val next = source.next()
                if (keys.add(next.key)) {
                    out += next
                    break
                }
            }
        }
    }
    return out
}

/**
 * One shape per kind, so the row is learned at a glance: the rounded square
 * of a playlist, the scalloped disc of a song, an album's arch, the circle a
 * person is drawn as everywhere in this app, and Liked's cookie.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun rotationShape(item: RotationItem): androidx.compose.ui.graphics.Shape = when (item) {
    is RotationItem.Liked -> androidx.compose.material3.MaterialShapes.Cookie9Sided
    is RotationItem.Playlist -> androidx.compose.material3.MaterialShapes.Square
    is RotationItem.Track -> androidx.compose.material3.MaterialShapes.Sunny
    is RotationItem.Album -> androidx.compose.material3.MaterialShapes.Arch
    is RotationItem.Artist -> androidx.compose.material3.MaterialShapes.Circle
}.toShape()

@Composable
private fun SpotlightRotation(
    items: List<RotationItem>,
    onClick: (RotationItem) -> Unit,
    onHold: (RotationItem) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.key }) { item ->
            val shape = rotationShape(item)
            val song = (item as? RotationItem.Track)?.song
            Column(
                modifier = Modifier
                    .width(92.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .songRowClick(
                        onClick = { onClick(item) },
                        onLongClick = { onHold(item) },
                    )
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(shape)
                        .background(
                            if (item is RotationItem.Liked) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when (item) {
                        is RotationItem.Liked -> Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                        is RotationItem.Playlist -> ShortcutImage(
                            item.playlist.thumbnailUrl,
                            com.ivor.ivormusic.data.googleImageAtSize(item.playlist.thumbnailUrl, 288),
                        )
                        is RotationItem.Track -> {
                            ShortcutImage(
                                item.song.albumArtUri?.toString() ?: item.song.thumbnailUrl,
                                item.song.albumArtUri?.toString() ?: item.song.highResThumbnailUrl,
                            )
                            com.ivor.ivormusic.ui.components.NowPlayingMark(item.song.id, Modifier.fillMaxSize(), barSize = 28.dp)
                        }
                        is RotationItem.Album -> ShortcutImage(
                            item.album.artwork,
                            com.ivor.ivormusic.data.googleImageAtSize(item.album.artwork, 288),
                        )
                        is RotationItem.Artist -> ShortcutImage(item.photo ?: item.artist.fallbackArtwork)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when (item) {
                        is RotationItem.Liked -> stringResource(R.string.shortcut_liked_songs)
                        is RotationItem.Playlist -> item.playlist.name
                        is RotationItem.Track -> item.song.title
                        is RotationItem.Album -> item.album.title
                        is RotationItem.Artist -> item.artist.name
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = com.ivor.ivormusic.ui.components.nowPlayingTitleColor(
                        song?.id,
                        MaterialTheme.colorScheme.onSurface,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = when (item) {
                        is RotationItem.Liked -> androidx.compose.ui.res.pluralStringResource(
                            R.plurals.spotlight_mix_songs, item.count, item.count,
                        )
                        is RotationItem.Playlist -> stringResource(R.string.spotlight_kind_playlist)
                        is RotationItem.Track -> stringResource(R.string.spotlight_kind_song)
                        is RotationItem.Album -> stringResource(R.string.spotlight_kind_album)
                        is RotationItem.Artist -> stringResource(R.string.spotlight_kind_artist)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Your Mix                                                            */
/* ------------------------------------------------------------------ */

/**
 * The mix as one card: two of its covers stacked, who is in it, and its two
 * ways to start - Play, and Spin as a full button rather than a badge, since
 * the wheel is the thing only Koda has. The whole card plays it too, so the
 * covers are not a dead area.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpotlightMixCard(
    songs: List<Song>,
    onPlay: () -> Unit,
    onSpin: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val artists = remember(songs) {
        songs.asSequence()
            .map { it.artist }
            .filterNot { com.ivor.ivormusic.data.isUnknownArtist(it) }
            .distinct()
            .take(2)
            .toList()
    }
    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(32.dp),
        color = scheme.surfaceContainer,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 20.dp)
            .widthIn(max = SPOTLIGHT_CARD_MAX_WIDTH)
            .fillMaxWidth()
            .snowLedge(RoundedCornerShape(32.dp)),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 132.dp, height = 128.dp)) {
                songs.getOrNull(1)?.let { back ->
                    Box(
                        Modifier
                            .padding(top = 12.dp)
                            .size(100.dp)
                            .graphicsLayer { rotationZ = -8f }
                            .clip(RoundedCornerShape(24.dp))
                            .background(scheme.surfaceContainerHigh),
                    ) {
                        ShortcutImage(back.albumArtUri?.toString() ?: back.thumbnailUrl, back.albumArtUri?.toString() ?: back.highResThumbnailUrl)
                    }
                }
                val front = songs.first()
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(108.dp)
                        .clip(androidx.compose.material3.MaterialShapes.Flower.toShape())
                        .background(scheme.surfaceContainerHigh),
                ) {
                    ShortcutImage(front.albumArtUri?.toString() ?: front.thumbnailUrl, front.albumArtUri?.toString() ?: front.highResThumbnailUrl)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.spotlight_mix_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when (artists.size) {
                        0 -> androidx.compose.ui.res.pluralStringResource(R.plurals.spotlight_mix_songs, songs.size, songs.size)
                        1 -> artists[0]
                        else -> stringResource(R.string.spotlight_mix_artists_two, artists[0], artists[1])
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.FilledIconButton(
                        onClick = onPlay,
                        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ),
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.spotlight_mix_play),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.material3.FilledTonalButton(
                        onClick = onSpin,
                        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.tertiaryContainer,
                            contentColor = scheme.onTertiaryContainer,
                        ),
                        contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.spin_action), maxLines = 1)
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* The last seven days                                                 */
/* ------------------------------------------------------------------ */

/**
 * Time heard on each of the last seven days, and the way into Recap: the card
 * is the button. "About" while any play in the total predates measured
 * listening, as everywhere a total is shown.
 */
@Composable
private fun SpotlightWeekCard(week: WeekListening) {
    val scheme = MaterialTheme.colorScheme
    val openRecap = com.ivor.ivormusic.ui.recap.LocalRecapLauncher.current
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val minutes = (week.totalMs / 60_000L).toInt()
    val total = if (minutes >= 60) {
        stringResource(R.string.spotlight_week_hours, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.spotlight_week_minutes, minutes.coerceAtLeast(1))
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val peak = week.dayMs.max().coerceAtLeast(1L)
    Surface(
        onClick = { haptics.tick(); openRecap() },
        shape = RoundedCornerShape(32.dp),
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 28.dp)
            .widthIn(max = SPOTLIGHT_CARD_MAX_WIDTH)
            .fillMaxWidth()
            .snowLedge(RoundedCornerShape(32.dp)),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.spotlight_week_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (week.approximate) stringResource(R.string.spotlight_week_about, total) else total,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val mostly = when (week.topArtists.size) {
                        0 -> null
                        1 -> stringResource(R.string.spotlight_week_mostly_one, week.topArtists[0])
                        else -> stringResource(R.string.spotlight_week_mostly_two, week.topArtists[0], week.topArtists[1])
                    }
                    if (mostly != null) {
                        Text(
                            mostly,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSecondaryContainer.copy(alpha = 0.8f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.onSecondaryContainer)
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.spotlight_week_recap),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.secondaryContainer,
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.secondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                week.dayMs.forEachIndexed { index, ms ->
                    val today = index == week.dayMs.lastIndex
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(52.dp)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    // A day with nothing keeps a stub, so the
                                    // week still reads as seven days.
                                    .fillMaxHeight((ms.toFloat() / peak).coerceIn(0.08f, 1f))
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (today) scheme.primary
                                        else scheme.onSecondaryContainer.copy(alpha = if (ms > 0) 0.45f else 0.15f)
                                    ),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            week.firstDay.plusDays(index.toLong()).dayOfWeek
                                .getDisplayName(java.time.format.TextStyle.NARROW, locale),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                            color = scheme.onSecondaryContainer.copy(alpha = if (today) 1f else 0.7f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Artwork for a shortcut tile or a shelf card.
 *
 * Goes through [VideoThumbnail] rather than a bare `AsyncImage` for the same
 * reasons the feed cards do: the sharper URL is layered over the one the feed
 * returned so a 404 upstairs is invisible, a dropped fetch is retried twice
 * instead of leaving a permanently blank card, and the Material 3 loading
 * indicator is held off long enough that a memory-cache hit never flashes one
 * during a fling.
 */
@Composable
private fun ShortcutImage(model: String?, highRes: String? = null) {
    com.ivor.ivormusic.ui.components.VideoThumbnail(
        thumbnailUrl = model,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        highResThumbnailUrl = highRes,
        contentScale = ContentScale.Crop,
        indicatorSize = 24.dp,
        emptyIcon = Icons.AutoMirrored.Rounded.QueueMusic,
        placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}

/* ------------------------------------------------------------------ */
/* Quick picks                                                         */
/* ------------------------------------------------------------------ */

/**
 * Four song rows per page, paged horizontally.
 *
 * Paging rather than free scrolling is the whole point: it snaps, so the
 * gesture resolves to one page or the next instead of leaving the reader
 * halfway between two, and it never steals a vertical drag the way a
 * free-scrolling carousel nested in a scrolling page does.
 */
@Composable
private fun SpotlightQuickPicks(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)? = null,
) {
    val pages = songs.chunked(QUICK_PICK_ROWS)
    val pagerState = rememberPagerState(pageCount = { pages.size })

    Column {
        HorizontalPager(
            state = pagerState,
            // The next page shows at the end edge, so the block says it
            // swipes before anyone tries.
            contentPadding = PaddingValues(start = 16.dp, end = if (pages.size > 1) 40.dp else 16.dp),
            pageSpacing = 10.dp,
            // Several pages side by side on a wide page, still snapping one
            // page at a time.
            pageSize = QuickPickPageSize,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            // One segmented group per page: the rows share a container, with
            // the outer corners round and the seams small. Rows of one Column,
            // never items of a list with its own spacing, or the group falls
            // apart into loose cards.
            val rows = pages[page]
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                rows.forEachIndexed { index, song ->
                    SpotlightQuickPickRow(
                        song = song,
                        shape = segmentShape(index, rows.size),
                        onClick = { onSongClick(song) },
                        onLongClick = onSongLongPress?.let { press -> { press(song) } },
                    )
                }
            }
        }

        if (pages.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pages.size) { index ->
                    val active = index == pagerState.currentPage
                    val width by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (active) 24.dp else 8.dp,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = 0.7f,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                        ),
                        label = "quickPickDot",
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = width, height = 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ),
                    )
                }
            }
        }
    }
}

/** Round outer corners, small seams: one row of a segmented group of [count]. */
private fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 24.dp
    val seam = 6.dp
    val top = if (index == 0) outer else seam
    val bottom = if (index == count - 1) outer else seam
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** A song's length as the player shows it: m:ss, or h:mm:ss past an hour. */
private fun songLength(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)
}

/**
 * One quick pick. The song that is playing fills its row with the accent
 * container and its cover rounds into a circle under the equaliser, so the
 * current song is found at a glance; the rest sit on the card tone. The
 * length closes the row where a menu button would be - the menu is a long
 * press, as on every song row in the app.
 */
@Composable
private fun SpotlightQuickPickRow(
    song: Song,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val current = com.ivor.ivormusic.ui.components.isNowPlayingSong(song.id)
    val container by androidx.compose.animation.animateColorAsState(
        if (current) scheme.primaryContainer else scheme.surfaceContainer,
        label = "quickPickRow",
    )
    val coverCorner by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (current) 26.dp else 14.dp,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.6f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ),
        label = "quickPickCover",
    )
    val titleColor = if (current) scheme.onPrimaryContainer else scheme.onSurface
    val secondary = if (current) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(container)
            .songRowClick(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 8.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(coverCorner))
                .background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            // A quick-pick row draws at 52dp, so the feed's own thumbnail is
            // already enough: asking for 1080 here would fetch a megabyte to
            // fill a thumbnail and evict the covers that do need it.
            ShortcutImage(song.albumArtUri?.toString() ?: song.thumbnailUrl)
            com.ivor.ivormusic.ui.components.NowPlayingMark(song.id, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (song.duration > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = songLength(song.duration),
                style = MaterialTheme.typography.labelLarge,
                color = secondary,
                maxLines = 1,
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Browse YouTube Music, and an opened view                            */
/* ------------------------------------------------------------------ */

/** How a view is drawn: its shape, its icon and its tone, the same on its tile and its page. */
private data class ViewLook(
    val shape: androidx.graphics.shapes.RoundedPolygon,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val container: androidx.compose.ui.graphics.Color,
    val content: androidx.compose.ui.graphics.Color,
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun viewLook(filter: SpotlightFilter): ViewLook {
    val scheme = MaterialTheme.colorScheme
    val shapes = androidx.compose.material3.MaterialShapes
    return when (filter) {
        SpotlightFilter.Charts -> ViewLook(shapes.SoftBurst, Icons.Rounded.Leaderboard, scheme.primaryContainer, scheme.onPrimaryContainer)
        SpotlightFilter.NewReleases -> ViewLook(shapes.Clover8Leaf, Icons.Rounded.NewReleases, scheme.tertiaryContainer, scheme.onTertiaryContainer)
        SpotlightFilter.Explore -> ViewLook(shapes.Pentagon, Icons.Rounded.Explore, scheme.secondaryContainer, scheme.onSecondaryContainer)
        SpotlightFilter.MusicHome -> ViewLook(shapes.Puffy, Icons.Rounded.Home, scheme.surfaceContainerHighest, scheme.onSurface)
        SpotlightFilter.Recommended -> ViewLook(shapes.Flower, Icons.Rounded.AutoAwesome, scheme.primaryContainer, scheme.onPrimaryContainer)
        SpotlightFilter.Liked -> ViewLook(shapes.Cookie9Sided, Icons.Rounded.Favorite, scheme.primaryContainer, scheme.onPrimaryContainer)
        SpotlightFilter.Recent -> ViewLook(shapes.Sunny, Icons.Rounded.History, scheme.secondaryContainer, scheme.onSecondaryContainer)
        SpotlightFilter.Playlists, SpotlightFilter.All ->
            ViewLook(shapes.Square, Icons.AutoMirrored.Rounded.QueueMusic, scheme.secondaryContainer, scheme.onSecondaryContainer)
    }
}

private val BROWSE_VIEWS = listOf(
    SpotlightFilter.Charts,
    SpotlightFilter.NewReleases,
    SpotlightFilter.Explore,
    SpotlightFilter.MusicHome,
)

@Composable
private fun browseSubtitle(filter: SpotlightFilter): String = when (filter) {
    SpotlightFilter.Charts -> stringResource(R.string.spotlight_browse_charts_sub)
    SpotlightFilter.NewReleases -> stringResource(R.string.spotlight_browse_new_sub)
    SpotlightFilter.Explore -> stringResource(R.string.spotlight_browse_explore_sub)
    else -> stringResource(R.string.spotlight_browse_home_sub)
}

/**
 * YouTube Music's four pages as large shaped tiles, in the rotation's
 * language: each keeps its shape and tone on the page it opens.
 */
@Composable
private fun SpotlightBrowseTiles(onOpen: (SpotlightFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(BROWSE_VIEWS, key = { it.name }) { view ->
            val look = viewLook(view)
            Column(
                modifier = Modifier
                    .width(124.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onOpen(view) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .clip(look.shape.toShape())
                        .background(look.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(look.icon, contentDescription = null, tint = look.content, modifier = Modifier.size(40.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = spotlightFilterLabel(view),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = browseSubtitle(view),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The head of an opened view: back, its shape, its name. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpotlightViewHeader(filter: SpotlightFilter, onBack: () -> Unit) {
    val look = viewLook(filter)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.FilledTonalIconButton(
            onClick = onBack,
            shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
        }
        Spacer(Modifier.width(14.dp))
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(look.shape.toShape())
                .background(look.container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(look.icon, contentDescription = null, tint = look.content, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = spotlightFilterLabel(filter),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (filter in BROWSE_VIEWS) {
                Text(
                    text = stringResource(R.string.spotlight_view_from_ytm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Shelves                                                             */
/* ------------------------------------------------------------------ */

internal data class ShelfItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artwork: String?,
    /**
     * The same picture asked for at a size worth drawing. Every shelf card is
     * 140dp - 420 physical pixels on a 3x screen - and a feed thumbnail
     * arrives at 120px or less, so the low one alone is being blown up three
     * to four times. Drawn over [artwork] rather than instead of it, because
     * `maxresdefault` does not exist for every video and a channel may have no
     * large avatar: a miss then costs sharpness, not an empty card.
     */
    val artworkHighRes: String? = null,
    /** Set for a song card. Playlists and albums leave it empty. */
    val mediaId: String? = null,
)

/**
 * The artwork row every music home is mostly made of. Cards are large enough
 * that the art is the content rather than a thumbnail, which is the difference
 * between a shelf and a list with pictures.
 */
@Composable
internal fun SpotlightShelf(
    items: List<ShelfItem>,
    onClick: (String) -> Unit,
    /** Required: a card without it ignores the hold every other card answers. */
    onHold: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items, key = { it.id }) { item ->
            Column(
                modifier = Modifier
                    .width(140.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .songRowClick(onClick = { onClick(item.id) }, onLongClick = { onHold(item.id) })
                    .padding(bottom = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .snowLedge(RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    ShortcutImage(item.artwork, item.artworkHighRes)
                    com.ivor.ivormusic.ui.components.NowPlayingMark(
                        item.mediaId,
                        Modifier.fillMaxSize(),
                        barSize = 36.dp,
                    )
                }
                Column(
                    modifier = Modifier.padding(
                        start = 8.dp,
                        top = 8.dp,
                        end = 8.dp,
                        bottom = 10.dp,
                    ),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = com.ivor.ivormusic.ui.components.nowPlayingTitleColor(
                            item.mediaId,
                            MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * A playlist or album as a shelf card.
 *
 * The high-res field is the point: an InnerTube search hands back covers at
 * whatever size the surface it was built for wanted - often 120px - and a shelf
 * card is 140dp, which is 420 physical pixels on a 3x screen. Asking for the
 * size actually being drawn is what separates a cover from a blur.
 */
private fun PlaylistDisplayItem.toShelfItem(): ShelfItem = ShelfItem(
    id = id,
    title = name,
    subtitle = when {
        uploaderName.isNotBlank() -> uploaderName
        itemCount >= 0 -> "$itemCount songs"
        else -> ""
    },
    artwork = thumbnailUrl,
    artworkHighRes = com.ivor.ivormusic.data.googleImageAtSize(thumbnailUrl, 512),
)

/**
 * Artists as a rail of circles.
 *
 * Round rather than the square shelf card above, and that is the whole reason
 * it is a separate composable: a person is drawn as a circle everywhere else in
 * this app - the account avatar, the channel page, the artist page it opens -
 * and a square card of a face in a row of square records reads as another
 * album. The name sits centred under the circle with the subscriber count
 * beneath it, so the rail scans as "people" at a glance.
 */
@Composable
internal fun SpotlightArtistRail(
    artists: List<com.ivor.ivormusic.data.ArtistItem>,
    onClick: (com.ivor.ivormusic.data.ArtistItem) -> Unit,
    onHold: (com.ivor.ivormusic.data.ArtistItem) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(artists, key = { it.id }) { artist ->
            Column(
                modifier = Modifier
                    .width(112.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .songRowClick(onClick = { onClick(artist) }, onLongClick = { onHold(artist) })
                    // Sides as well as ends: a name or subscriber count long
                    // enough to span the card otherwise ran into the rounded
                    // clip, which shaved its first and last letters.
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    com.ivor.ivormusic.ui.components.AvatarImage(
                        url = artist.thumbnailUrl,
                        contentDescription = null,
                        targetPx = 288,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                artist.subscriberCount?.takeIf { it.isNotBlank() }?.let { subscribers ->
                    Text(
                        text = subscribers,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Chrome                                                              */
/* ------------------------------------------------------------------ */

@Composable
internal fun SpotlightSectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onSpin: (() -> Unit)? = null,
    /** Plays one song of the section at random, straight away; no wheel. */
    onRandom: (() -> Unit)? = null,
    /** The arrow at the end of the row, for a shelf with a screen of its own. */
    onShowAll: (() -> Unit)? = null,
    /**
     * The page's main block: a filled Play all, with the buttons on a line of
     * their own where they would not fit beside the title.
     */
    prominent: Boolean = false,
) {
    if (prominent && actionLabel != null && onAction != null) {
        ProminentSectionHeader(title, subtitle, actionLabel, onAction, onSpin, onRandom, onShowAll)
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onSpin != null) {
            SpinButton(onClick = onSpin, size = 40.dp)
            Spacer(Modifier.width(8.dp))
        }
        if (onRandom != null) {
            RandomSongButton(onClick = onRandom)
            Spacer(Modifier.width(8.dp))
        }
        if (actionLabel != null && onAction != null) {
            Surface(
                onClick = onAction,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        if (onShowAll != null) {
            Spacer(Modifier.width(4.dp))
            ShelfArrowButton(title, onShowAll)
        }
    }
}

/**
 * Title and arrow on one line, the ways to start the block under them. A
 * phone has no room for the title beside four buttons; from
 * [PROMINENT_ONE_ROW_WIDTH] across everything shares one line.
 */
@Composable
private fun ProminentSectionHeader(
    title: String,
    subtitle: String?,
    actionLabel: String,
    onAction: () -> Unit,
    onSpin: (() -> Unit)?,
    onRandom: (() -> Unit)?,
    onShowAll: (() -> Unit)?,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 28.dp, bottom = 12.dp),
    ) {
        val oneRow = maxWidth >= PROMINENT_ONE_ROW_WIDTH
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (oneRow) {
                    Spacer(Modifier.width(8.dp))
                    ProminentActions(actionLabel, onAction, onSpin, onRandom)
                }
                if (onShowAll != null) {
                    Spacer(Modifier.width(8.dp))
                    ShelfArrowButton(title, onShowAll)
                }
            }
            if (!oneRow) {
                Spacer(Modifier.height(10.dp))
                ProminentActions(actionLabel, onAction, onSpin, onRandom)
            }
        }
    }
}

private val PROMINENT_ONE_ROW_WIDTH = 480.dp

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProminentActions(
    actionLabel: String,
    onAction: () -> Unit,
    onSpin: (() -> Unit)?,
    onRandom: (() -> Unit)?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Button(
            onClick = onAction,
            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
            contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
            modifier = Modifier.height(44.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(4.dp))
            Text(actionLabel, maxLines = 1)
        }
        if (onSpin != null) SpinButton(onClick = onSpin, size = 44.dp)
        if (onRandom != null) RandomSongButton(onClick = onRandom, size = 44.dp)
    }
}

/**
 * A random song, now: the plain sibling of Spin for when the wheel is more
 * ceremony than the moment wants. The shuffle arrows say "random" on every
 * player, and the tertiary tone keeps it apart from Spin's dice beside it.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RandomSongButton(onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 40.dp) {
    androidx.compose.material3.FilledTonalIconButton(
        onClick = onClick,
        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
        modifier = Modifier.size(size),
    ) {
        Icon(
            Icons.Rounded.Shuffle,
            contentDescription = stringResource(R.string.spotlight_random_song),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SpotlightEmptyState(filter: SpotlightFilter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = when (filter) {
                SpotlightFilter.Liked -> Icons.Rounded.Favorite
                SpotlightFilter.Recommended -> Icons.Rounded.AutoAwesome
                else -> Icons.Rounded.History
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = when (filter) {
                SpotlightFilter.Liked -> stringResource(R.string.spotlight_empty_no_liked)
                SpotlightFilter.Recent -> stringResource(R.string.spotlight_empty_no_recent)
                SpotlightFilter.Playlists -> stringResource(R.string.spotlight_empty_no_playlists)
                SpotlightFilter.Recommended -> stringResource(R.string.spotlight_discovery_empty)
                else -> stringResource(R.string.spotlight_empty_generic)
            },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = when (filter) {
                SpotlightFilter.Liked -> stringResource(R.string.spotlight_hint_liked)
                SpotlightFilter.Playlists -> stringResource(R.string.spotlight_hint_playlists)
                SpotlightFilter.Recommended -> stringResource(R.string.spotlight_discovery_empty_sub)
                else -> stringResource(R.string.spotlight_hint_all)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
