package com.ivor.ivormusic.ui.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.googleImageAtSize
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.library.OfferSongsForSelection
import com.ivor.ivormusic.ui.library.SongListItem

/**
 * A music Home shelf whose header arrow opens a screen of its own.
 *
 * [Recent] and [Playlists] are here because their arrows are asked for the same
 * way, but HomeScreen sends them to the Library, which already has the fuller
 * page: the listening history and the Playlists tab.
 */
enum class HomeShelf(@StringRes val title: Int, @StringRes val subtitle: Int? = null) {
    Recent(R.string.home_section_jump_back_in),
    Playlists(R.string.spotlight_your_playlists),
    Offline(R.string.ready_offline, R.string.home_offline_subtitle),
    QuickPicks(R.string.spotlight_quick_picks, R.string.spotlight_quick_picks_from_mix),
    /** Classic's name for the most played songs; [OnRepeat] is Spotlight's. */
    SpeedDial(R.string.home_section_speed_dial, R.string.spotlight_on_repeat_sub),
    OnRepeat(R.string.spotlight_on_repeat, R.string.spotlight_on_repeat_sub),
    RecentAlbums(R.string.home_section_recent_albums),
    TopArtists(R.string.home_section_top_artists),
    Mixes(R.string.home_section_mixes),
    NewForYou(R.string.spotlight_new_for_you, R.string.spotlight_new_for_you_caption),
    AlbumsToExplore(R.string.spotlight_albums_to_explore, R.string.spotlight_albums_to_explore_sub),
    ArtistsForYou(R.string.spotlight_artists_for_you, R.string.spotlight_artists_for_you_sub),
    PlaylistsToTry(R.string.spotlight_playlists_to_try, R.string.spotlight_playlists_to_try_sub),
}

/** One card of a shelf page that is not a song. */
private data class ShelfPageCard(
    val key: String,
    val title: String,
    val subtitle: String,
    val artwork: String?,
    val held: HeldCollection,
    val onClick: () -> Unit,
)

/** The shelf page over Home, sliding in and out as Spin does. */
@Composable
internal fun HomeShelfOverlay(
    shelf: HomeShelf?,
    committedByGesture: Boolean,
    mix: List<Song>,
    offlineSongs: List<Song>,
    viewModel: HomeViewModel,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    onPlay: (List<Song>, Song) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onPlaylistClick: (PlaylistDisplayItem) -> Unit,
    onRecentAlbumClick: (RecentAlbum) -> Unit,
    onHoldCollection: (HeldCollection) -> Unit,
    onBack: () -> Unit,
) {
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = shelf,
        label = "HomeShelfPage",
        transitionSpec = {
            val content = when {
                committedByGesture -> EnterTransition.None togetherWith ExitTransition.None
                targetState == null ->
                    fadeIn(animationSpec = effectsSpec) togetherWith
                        (slideOutHorizontally(animationSpec = spatialSpec) { it } +
                            fadeOut(animationSpec = effectsSpec))
                else ->
                    (slideInHorizontally(animationSpec = spatialSpec) { it } +
                        fadeIn(animationSpec = effectsSpec)) togetherWith
                        fadeOut(animationSpec = effectsSpec)
            }
            // The closed state is empty, so the default SizeTransform would
            // clip the page while it grew from nothing.
            content using SizeTransform(clip = false) { _, _ -> snap() }
        },
    ) { open ->
        if (open == null) {
            Box(Modifier.fillMaxSize())
        } else {
            HomeShelfPage(
                shelf = open,
                mix = mix,
                offlineSongs = offlineSongs,
                viewModel = viewModel,
                gridState = gridState,
                contentPadding = contentPadding,
                onPlay = onPlay,
                onShuffle = onShuffle,
                onSongLongPress = onSongLongPress,
                onPlaylistClick = onPlaylistClick,
                onRecentAlbumClick = onRecentAlbumClick,
                onHoldCollection = onHoldCollection,
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun HomeShelfPage(
    shelf: HomeShelf,
    mix: List<Song>,
    offlineSongs: List<Song>,
    viewModel: HomeViewModel,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    onPlay: (List<Song>, Song) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onPlaylistClick: (PlaylistDisplayItem) -> Unit,
    onRecentAlbumClick: (RecentAlbum) -> Unit,
    onHoldCollection: (HeldCollection) -> Unit,
    onBack: () -> Unit,
) {
    fun List<PlaylistDisplayItem>.cards() = distinctBy { it.id }.map { playlist ->
        ShelfPageCard(playlist.id, playlist.name, playlist.uploaderName, playlist.thumbnailUrl, HeldCollection.Playlist(playlist)) {
            onPlaylistClick(playlist)
        }
    }

    when (shelf) {
        HomeShelf.Offline -> SongsPage(shelf, offlineSongs, emptyMap(), gridState, contentPadding, onPlay, onShuffle, onSongLongPress, onBack)
        HomeShelf.QuickPicks -> SongsPage(shelf, mix, emptyMap(), gridState, contentPadding, onPlay, onShuffle, onSongLongPress, onBack)
        HomeShelf.NewForYou -> {
            val songs by viewModel.discoverySongs.collectAsState()
            SongsPage(shelf, songs, emptyMap(), gridState, contentPadding, onPlay, onShuffle, onSongLongPress, onBack)
        }
        HomeShelf.SpeedDial, HomeShelf.OnRepeat -> {
            // Read once per visit: the order must not move under the thumb
            // because the song playing was just counted.
            val songs by produceState<List<Song>?>(null) { value = viewModel.allMostPlayed() }
            val counts by viewModel.playCounts.collectAsState()
            SongsPage(shelf, songs, counts, gridState, contentPadding, onPlay, onShuffle, onSongLongPress, onBack)
        }
        HomeShelf.RecentAlbums -> {
            val albums by produceState<List<RecentAlbum>?>(null) { value = viewModel.allRecentAlbums() }
            CardsPage(
                shelf = shelf,
                cards = albums?.map { album ->
                    ShelfPageCard(
                        key = album.albumId ?: "${album.source}\u0000${album.title}\u0000${album.artist}",
                        title = album.title,
                        subtitle = album.artist,
                        artwork = album.artwork,
                        held = HeldCollection.Album(album),
                        onClick = { onRecentAlbumClick(album) },
                    )
                },
                emptyIcon = Icons.Rounded.Album,
                gridState = gridState,
                contentPadding = contentPadding,
                onHold = onHoldCollection,
                onBack = onBack,
            )
        }
        HomeShelf.TopArtists -> {
            val artists by produceState<List<TopArtist>?>(null) { value = viewModel.allTopArtists() }
            val photos by viewModel.artistPhotos.collectAsState()
            CardsPage(
                shelf = shelf,
                cards = artists?.map { artist ->
                    ShelfPageCard(
                        key = artist.name.lowercase(),
                        title = artist.name,
                        subtitle = pluralStringResource(R.plurals.n_plays, artist.plays, artist.plays),
                        // The rail looks up photos for its own ten. A search for
                        // each of a hundred is not worth it, so the rest wear
                        // the cover of the song last heard from them.
                        artwork = photos[artist.name] ?: artist.fallbackArtwork,
                        held = HeldCollection.Artist(artist.name, null, photos[artist.name]),
                        onClick = { viewModel.requestArtistPage(artist.name) },
                    )
                },
                people = true,
                emptyIcon = Icons.Rounded.Person,
                gridState = gridState,
                contentPadding = contentPadding,
                onHold = onHoldCollection,
                onBack = onBack,
            )
        }
        HomeShelf.Mixes, HomeShelf.Playlists -> {
            val playlists by viewModel.musicModePlaylists.collectAsState()
            val wantMixes = shelf == HomeShelf.Mixes
            CardsPage(
                shelf, remember(playlists, wantMixes) { playlists.filter { isAutoMix(it.name) == wantMixes } }.cards(),
                Icons.AutoMirrored.Rounded.QueueMusic, gridState, contentPadding, onHoldCollection, onBack,
            )
        }
        HomeShelf.AlbumsToExplore, HomeShelf.PlaylistsToTry -> {
            val found by viewModel.discoveryCollections.collectAsState()
            val albums = shelf == HomeShelf.AlbumsToExplore
            CardsPage(
                shelf, (if (albums) found.albums else found.playlists).cards(),
                if (albums) Icons.Rounded.Album else Icons.AutoMirrored.Rounded.QueueMusic,
                gridState, contentPadding, onHoldCollection, onBack,
            )
        }
        HomeShelf.ArtistsForYou -> {
            val found by viewModel.discoveryCollections.collectAsState()
            CardsPage(
                shelf = shelf,
                cards = found.artists.distinctBy { it.id }.map { artist ->
                    ShelfPageCard(
                        artist.id, artist.name, artist.subscriberCount.orEmpty(), artist.thumbnailUrl,
                        HeldCollection.Artist(artist.name, artist.id, artist.thumbnailUrl),
                    ) {
                        viewModel.requestArtistPage(artist.name)
                    }
                },
                people = true,
                emptyIcon = Icons.Rounded.Person,
                gridState = gridState,
                contentPadding = contentPadding,
                onHold = onHoldCollection,
                onBack = onBack,
            )
        }
        // Opened in the Library by HomeScreen, never here.
        HomeShelf.Recent -> Unit
    }
}

/** A null [songs] is still being read. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SongsPage(
    shelf: HomeShelf,
    songs: List<Song>?,
    playCounts: Map<String, Int>,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    onPlay: (List<Song>, Song) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onBack: () -> Unit,
) {
    val shown = remember(songs) { songs.orEmpty().distinctBy { it.id } }
    OfferSongsForSelection(shown)
    ShelfPageGrid(GridCells.Adaptive(340.dp), 4.dp, gridState, contentPadding) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                ShelfPageHeader(shelf, onBack)
                if (shown.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onPlay(shown, shown.first()) },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = { onShuffle(shown) },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.cpl_action_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        if (songs == null) loadingItem()
        items(shown, key = { it.id }) { song ->
            SongListItem(
                song = song,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                showDuration = true,
                trailingLabel = playCounts[song.id]?.let { pluralStringResource(R.plurals.n_plays, it, it) },
                onLongClick = { onSongLongPress(song) },
                onClick = { onPlay(shown, song) },
            )
        }
    }
}

/** A null [cards] is still being read. [people] draws the artist page's cookie. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CardsPage(
    shelf: HomeShelf,
    cards: List<ShelfPageCard>?,
    emptyIcon: ImageVector,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    onHold: (HeldCollection) -> Unit,
    onBack: () -> Unit,
    people: Boolean = false,
) {
    val artShape: Shape = if (people) MaterialShapes.Cookie9Sided.toShape() else HOME_CARD_SHAPE
    val align = if (people) TextAlign.Center else TextAlign.Start
    ShelfPageGrid(GridCells.Adaptive(if (people) 112.dp else 148.dp), 12.dp, gridState, contentPadding) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { ShelfPageHeader(shelf, onBack) }
        if (cards == null) loadingItem()
        items(cards.orEmpty(), key = { it.key }) { card ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .homeCardClickable(HOME_CARD_SHAPE, onClick = card.onClick, onLongClick = { onHold(card.held) })
                    .padding(bottom = CAPTION_BOTTOM_INSET),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(artShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    VideoThumbnail(
                        thumbnailUrl = card.artwork,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        highResThumbnailUrl = googleImageAtSize(card.artwork, 512),
                        indicatorSize = 24.dp,
                        emptyIcon = emptyIcon,
                        placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
                Spacer(Modifier.height(CAPTION_GAP))
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = align,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = CAPTION_SIDE_INSET),
                )
                if (card.subtitle.isNotBlank()) {
                    Text(
                        text = card.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = align,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = CAPTION_SIDE_INSET),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfPageGrid(
    columns: GridCells,
    rowGap: androidx.compose.ui.unit.Dp,
    state: LazyGridState,
    contentPadding: PaddingValues,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    LazyVerticalGrid(
        columns = columns,
        state = state,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(rowGap),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.loadingItem() {
    item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.fillMaxWidth().padding(vertical = 56.dp), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShelfPageHeader(shelf: HomeShelf, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(shelf.title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            shelf.subtitle?.let {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
