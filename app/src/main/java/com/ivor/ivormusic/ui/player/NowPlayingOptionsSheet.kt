package com.ivor.ivormusic.ui.player

import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.hasWatchableVideo
import com.ivor.ivormusic.data.PlayerMenuItem
import com.ivor.ivormusic.data.PlayerMenuSection
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.isUnknownAlbum
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.util.MediaVolumeState
import com.ivor.ivormusic.util.rememberMediaVolume
import kotlin.math.roundToInt

/**
 * Everything you can do to the song that is playing, from any of the eight
 * player styles.
 *
 * **This is what the overflow button in each player opens, and it replaced the
 * Add-to-playlist button that used to sit there.** One action had a permanent
 * place in the top bar of every style while start-a-radio, go-to-artist,
 * go-to-album and share had no place at all - and each style separately hosted
 * its own `AddToPlaylistSheet`, so the one thing that *was* reachable was
 * implemented eight times. The styles now own the button and nothing else: the
 * menu behind it is this file, once.
 *
 * **The button is per style, the sheet is not.** Each player draws the dots
 * with its own primitive - Editorial's die-cut circle, Bento's tile, Morph's
 * utility button, Classic's filled icon button - because the top bar is part of
 * that style's identity and a shared button would be the one foreign element in
 * it. What opens is the same menu everywhere, because the actions are not a
 * style choice.
 *
 * **It is a control panel, not a list.** [judgement, September 2026] Two
 * blocks, each built on one set of edges. The top is an **action grid**: four
 * filled **tiles** for the things this menu is opened to press, and under them
 * the occasional actions (watch video, share, refresh stream, don't recommend)
 * unfilled on the same four columns, so every icon sits under the one above it
 * and the fill alone says which row is primary. The bottom is a **list**: the
 * places it can leave to (the artist, the album) as rows, since a name is the
 * label, then the two **sliders** - one container family, one icon edge, one
 * inset. The centre used to be a wrapping row of pills, which lined up with
 * nothing: every pill was as wide as its label, so the rows ended raggedly and
 * a destination looked exactly like an action. The long-press
 * [SongOptionsSheet] stays a list on purpose: it acts on an arbitrary row in a
 * screen, where a name and a subtitle are the point. Both still draw from
 * `PlayerOptionRows.kt`, so the vocabulary is shared even where the shape is not.
 *
 * **Speed and volume sit at the foot, together.** They are the only two
 * controls here and the only two things that are dragged; as one deck at the
 * bottom they are under the thumb that opened the sheet, rather than above a
 * row of buttons the hand has to reach across. Volume is the device's own media
 * level - see [VolumeRow] for why it cannot be an app-level gain.
 *
 * **Actions appear only where they lead somewhere.** Go to album is
 * device-library only: [Song.album] is a display string, so it resolves to a
 * real album page for a file on this device and to nothing at all for a YouTube
 * song, and a control that opens a guess is worse than none. Share is the
 * mirror image - a device file has no link to send. Both are hidden rather than
 * disabled, because a greyed control still asks the user to work out why.
 *
 * **Only Like stays open.** It is the one action someone plausibly takes and
 * then follows with another; everything else here either finishes the job or
 * leaves for a screen this sheet would sit on top of.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingOptionsSheet(
    song: Song,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
    /** Offered only where there is somewhere to go; null hides the row. */
    onArtistClick: ((String) -> Unit)? = null,
    onAlbumClick: ((String) -> Unit)? = null,
    /**
     * Open a YouTube album (MPRE id) in the album detail. The device-library
     * [onAlbumClick] path is separate: a file's album name is a library key,
     * a stream's is a browse id.
     */
    onOpenAlbum: (PlaylistDisplayItem) -> Unit = {},
    /**
     * Take this song over to the video player at its current position. Null
     * where the host has no video pipeline to hand it to; the pill also hides
     * itself for a song with no video behind it.
     */
    onWatchAsVideo: (() -> Unit)? = null,
) {
    var showPlaylists by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    // The equalizer is an upright page: a tall curve over its presets. On its
    // side the menu does not offer it, and turning the phone while it is open
    // comes back to the menu.
    val isLandscape = com.ivor.ivormusic.ui.theme.currentWindowLayout().isLandscape
    LaunchedEffect(isLandscape) { if (isLandscape) showEqualizer = false }
    var showMenuEditor by remember { mutableStateOf(false) }

    // The account's playlists are a network read, and seven of the eight styles
    // never asked for them - their picker listed local playlists only. Asking
    // once when the menu opens means the list is ready by the time anyone taps
    // through to it.
    LaunchedEffect(Unit) { viewModel.loadYouTubePlaylistsForSheet() }

    if (showPlaylists) {
        // The same palette as the sheet below: the picker is the same flow one
        // tap on, and a menu that changed palette halfway through it would be
        // the worst of both.
        SongPlaylistPicker(song = song, viewModel = viewModel, onDismiss = onDismiss)
        return
    }

    if (showShare) {
        com.ivor.ivormusic.ui.share.SongShareSheet(song = song, onDismiss = onDismiss)
        return
    }

    if (showEqualizer && !isLandscape) {
        com.ivor.ivormusic.ui.equalizer.EqualizerSheet(onDismiss = onDismiss)
        return
    }

    // Closing it comes back here, to the menu as it now is.
    if (showMenuEditor) {
        PlayerMenuEditorSheet(onDismiss = { showMenuEditor = false })
        return
    }

    val context = LocalContext.current
    val sendToFriend = com.ivor.ivormusic.ui.friends.rememberSendToFriend()
    val friendsHost = com.ivor.ivormusic.ui.friends.LocalFriendsHost.current
    val room = com.ivor.ivormusic.ui.friends.rememberRoomOf(video = false)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val menu by remember(context) { ThemePreferences(context) }.playerMenu.collectAsState()
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    // Follows the hardware keys and the system panel while the sheet is open;
    // hides itself on a device whose output volume cannot be moved.
    val volume = rememberMediaVolume()
    val lyrics by viewModel.lyricsResult.collectAsState()
    // Off by default; Settings, Playback turns it on.
    val pitchControl by remember(context) { ThemePreferences(context) }.pitchControlEnabled.collectAsState()
    // Which player this menu belongs to decides how the layout editor opens:
    // on the layout in use, or on a new one started from this style.
    val playerStyle by remember(context) { ThemePreferences(context) }.playerStyle.collectAsState()
    val hasShareableLyrics = (lyrics as? com.ivor.ivormusic.data.LyricsResult.Success)
        ?.lines?.any { it.text.isNotBlank() } == true
    val likedIds by viewModel.likedSongIds.collectAsState()
    val isLiked = song.id in likedIds
    // Keyed on the store's own flows so the row follows a download that
    // finishes while the menu is open, rather than reading once at open time.
    val downloadedSongs by viewModel.downloadedSongs.collectAsState()
    val downloadingIds by viewModel.downloadingIds.collectAsState()
    val isDownloaded = remember(downloadedSongs, song.id) { viewModel.isDownloaded(song.id) }
    val isDownloading = remember(downloadingIds, song.id) { viewModel.isDownloading(song.id) }
    val isLocalOriginal = remember(song.id) { viewModel.isLocalOriginal(song) }

    val artist = song.artist.takeIf { !isUnknownArtist(it) }
    // A device file's album name is the key the Library groups by, so it opens
    // a real page. A YouTube song's is free text with no browse id behind it.
    val album = song.album
        .takeIf { !isUnknownAlbum(it) }
        ?.takeIf { song.source == SongSource.LOCAL }
    // A stream always has its own link to share; a device file can still be
    // found on other services by its title and artist.
    val canShare = song.source == SongSource.YOUTUBE ||
        (song.title.isNotBlank() && !com.ivor.ivormusic.data.isUnknownArtist(song.artist))

    // A stream's album arrives as a link on some rows and not others. When
    // the song itself carries none, one music /next call names it; device
    // files never take this path.
    var resolvedAlbumId by remember(song.id, song.albumId) { mutableStateOf(song.albumId) }
    var resolvedAlbumTitle by remember(song.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(song.id) {
        if (song.source == SongSource.YOUTUBE && resolvedAlbumId == null) {
            val ref = viewModel.getSongAlbumRef(song.id)
            resolvedAlbumId = ref?.albumId
            resolvedAlbumTitle = ref?.albumTitle
        }
    }

    // Where this song came from, worked out before anything is drawn so the
    // pill row knows whether it has anything in it. Streams resolve to a browse
    // id rather than a library key, so they leave through onOpenAlbum.
    val goToArtist = onArtistClick?.takeIf { artist != null }
    val goToAlbum = onAlbumClick?.takeIf { album != null }
    val streamingAlbumTitle = resolvedAlbumTitle
        ?: song.album.takeIf { !isUnknownAlbum(it) }
    val goToStreamingAlbum = if (song.source == SongSource.YOUTUBE) {
        val albumId = resolvedAlbumId
        if (albumId != null && streamingAlbumTitle != null) albumId to streamingAlbumTitle else null
    } else null
    val canBlockArtist = artist != null && song.source == SongSource.YOUTUBE

    // **This sheet wears whatever the player behind it wears.** [judgement
    // October 2026, reversing September's] It is composed inside the expanded
    // player, and a bottom sheet is a subcomposition, so it inherits the
    // player's scheme: the app's palette, or with Album colours on, the app's
    // surfaces with accents from the cover. It was forced back to the app's
    // palette for a while, on the reasoning that a menu is app furniture; in
    // use that read as the menu belonging to a different screen from the
    // player it slid up over, whose controls were all album-coloured. The rule
    // that survives is the other half of that decision: take the scheme
    // whole. Do not pick roles from the app's palette and the player's here.
    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Before the insets and the padding, so the last row can be
                // scrolled clear of the gesture bar. This menu is opened from
                // a full-screen player, which is exactly where a sheet has the
                // least room and where silent clipping would go unnoticed.
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SongOptionsHeader(song)

            // One grid in the listener's order: the first row as filled tiles,
            // everything after it unfilled on the same columns, so every icon
            // sits under the one above it and the fill alone says which row is
            // the loud one. Only what applies to this song takes a place, so a
            // device file with no download closes up rather than leaving a gap.
            val watchAsVideo = onWatchAsVideo?.takeIf { song.hasWatchableVideo(context) }
            val actions = menu.shown(PlayerMenuSection.ACTIONS).mapNotNull { item ->
                when (item) {
                    PlayerMenuItem.RADIO -> MenuAction(
                        icon = Icons.Rounded.Radio,
                        label = stringResource(R.string.np_tile_radio),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.playSongRadio(song)
                            onDismiss()
                        }
                    )
                    PlayerMenuItem.PLAYLIST -> MenuAction(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = stringResource(R.string.np_tile_playlist),
                        onClick = { showPlaylists = true }
                    )
                    // Like and Download carry their state in the tile rather
                    // than in a trailing tick, so what is already done is
                    // legible without reading a label.
                    PlayerMenuItem.LIKE -> MenuAction(
                        icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = stringResource(if (isLiked) R.string.np_tile_liked else R.string.np_tile_like),
                        selected = isLiked,
                        onClick = {
                            haptics.performHapticFeedback(
                                if (isLiked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                            )
                            viewModel.toggleLike(song)
                        }
                    )
                    // A file already on this device has nothing to download,
                    // and undoing a download belongs on the downloads screen
                    // rather than one tap from the player.
                    PlayerMenuItem.DOWNLOAD -> if (isLocalOriginal) null else MenuAction(
                        icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        label = when {
                            isDownloaded -> stringResource(R.string.np_tile_downloaded)
                            isDownloading -> stringResource(R.string.np_tile_downloading)
                            else -> stringResource(R.string.np_tile_download)
                        },
                        selected = isDownloaded,
                        enabled = !isDownloaded && !isDownloading,
                        loading = isDownloading,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.toggleDownload(song)
                            onDismiss()
                        }
                    )
                    PlayerMenuItem.WATCH_VIDEO -> watchAsVideo?.let { watch ->
                        MenuAction(
                            icon = Icons.Rounded.Movie,
                            label = stringResource(R.string.np_pill_watch_video),
                            onClick = {
                                onDismiss()
                                watch()
                            }
                        )
                    }
                    PlayerMenuItem.SHARE -> if (!canShare) null else MenuAction(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.action_share),
                        onClick = { showShare = true }
                    )
                    // For a song that stalls, sounds wrong or keeps failing: a
                    // new stream for this song only, at the same position. A
                    // file on this device has no stream to refresh.
                    PlayerMenuItem.REFRESH -> if (song.source != SongSource.YOUTUBE) null else MenuAction(
                        icon = Icons.Rounded.Refresh,
                        label = stringResource(R.string.np_util_refresh),
                        contentDescription = stringResource(R.string.np_refresh_stream),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.refreshCurrentStream()
                            onDismiss()
                        }
                    )
                    // Muted, because it is the one action here that takes
                    // something away - and only for a song a feed could have
                    // served, since nothing recommended the files on this device.
                    PlayerMenuItem.BLOCK_ARTIST -> artist?.takeIf { canBlockArtist }?.let { blockedArtist ->
                        MenuAction(
                            icon = Icons.Rounded.RemoveCircleOutline,
                            label = stringResource(R.string.np_pill_block),
                            contentDescription = stringResource(R.string.song_options_block_artist, blockedArtist),
                            quiet = true,
                            onClick = {
                                // The undo snackbar sits at the root of the app,
                                // under this sheet; the sheet has to leave for
                                // it to be reachable.
                                onDismiss()
                                viewModel.blockArtist(song)
                            }
                        )
                    }
                    else -> null
                }
            }
            actions.chunked(ACTION_COLUMNS).forEachIndexed { row, slice ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slice.forEach { action ->
                        if (row == 0) OptionTile(
                            icon = action.icon,
                            label = action.label,
                            selected = action.selected,
                            enabled = action.enabled,
                            loading = action.loading,
                            modifier = Modifier.weight(1f),
                            onClick = action.onClick
                        ) else OptionUtility(
                            icon = action.icon,
                            label = action.label,
                            contentDescription = action.contentDescription,
                            quiet = action.quiet,
                            accented = action.selected,
                            enabled = action.enabled,
                            modifier = Modifier.weight(1f),
                            onClick = action.onClick
                        )
                    }
                    // Unfilled rows keep the tiles' columns; a first row that
                    // is the only one may spread.
                    if (row > 0) repeat(ACTION_COLUMNS - slice.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Where this song came from and the places this menu leads to. Rows,
            // because the name is the label and names are as long as they are;
            // the same container, icon edge and inset as the deck below, so the
            // lower half of the sheet is one aligned list. Each leaves the
            // player, so each closes the sheet ahead of the screen that
            // replaces it.
            val rows = menu.shown(PlayerMenuSection.ROWS).flatMap { item ->
                when (item) {
                    PlayerMenuItem.EQUALIZER -> if (isLandscape) emptyList() else listOf<@Composable () -> Unit> {
                        OptionRow(
                            icon = Icons.Rounded.Equalizer,
                            title = stringResource(R.string.eq_title),
                            subtitle = com.ivor.ivormusic.ui.equalizer.equalizerSummary(),
                            trailing = OptionRowTrailing.CHEVRON,
                            onClick = { showEqualizer = true }
                        )
                    }
                    // The same song at the same moment, with friends. A device
                    // file cannot travel, so a room starts from something that can.
                    PlayerMenuItem.LISTEN_TOGETHER ->
                        if (sendToFriend == null || friendsHost == null || (room == null && song.source != SongSource.YOUTUBE)) emptyList()
                        else listOf<@Composable () -> Unit> {
                            OptionRow(
                                icon = Icons.Rounded.Groups,
                                title = stringResource(if (room != null) R.string.friends_room_in else R.string.friends_room_row),
                                subtitle = room?.let { com.ivor.ivormusic.ui.friends.roomCompany(it) }
                                    ?: stringResource(R.string.friends_room_row_sub),
                                trailing = OptionRowTrailing.CHEVRON,
                                onClick = {
                                    onDismiss()
                                    if (room != null) friendsHost.openRoom() else friendsHost.startRoom(null)
                                }
                            )
                        }
                    PlayerMenuItem.SEND_FRIEND -> {
                        val item = com.ivor.ivormusic.cloud.CloudLive.SendItem.of(song)
                        if (sendToFriend == null || item == null) emptyList() else listOf<@Composable () -> Unit> {
                            OptionRow(
                                icon = Icons.Rounded.Group,
                                title = stringResource(R.string.friends_send_row),
                                subtitle = stringResource(R.string.friends_send_row_sub),
                                trailing = OptionRowTrailing.CHEVRON,
                                onClick = {
                                    onDismiss()
                                    sendToFriend(item)
                                }
                            )
                        }
                    }
                    // One row per artist of a collaboration, each opening its own page.
                    PlayerMenuItem.ARTIST -> if (goToArtist == null || artist == null) emptyList()
                    else com.ivor.ivormusic.ui.artist.artistMenuNames(artist, song.artistCredits)
                        .map<String, @Composable () -> Unit> { name ->
                            {
                                OptionRow(
                                    icon = Icons.Rounded.AccountCircle,
                                    title = name,
                                    subtitle = stringResource(R.string.np_dest_artist),
                                    trailing = OptionRowTrailing.CHEVRON,
                                    onClick = {
                                        onDismiss()
                                        goToArtist(name)
                                    }
                                )
                            }
                        }
                    PlayerMenuItem.ALBUM -> listOfNotNull<@Composable () -> Unit>(
                        if (goToAlbum == null || album == null) null else ({
                            OptionRow(
                                icon = Icons.Rounded.Album,
                                title = album,
                                subtitle = stringResource(R.string.np_dest_album),
                                trailing = OptionRowTrailing.CHEVRON,
                                onClick = {
                                    onDismiss()
                                    goToAlbum(album)
                                }
                            )
                        }),
                        goToStreamingAlbum?.let { (streamingAlbumId, streamingTitle) ->
                            {
                                OptionRow(
                                    icon = Icons.Rounded.Album,
                                    title = streamingTitle,
                                    subtitle = stringResource(R.string.np_dest_album),
                                    trailing = OptionRowTrailing.CHEVRON,
                                    onClick = {
                                        onDismiss()
                                        onOpenAlbum(
                                            PlaylistDisplayItem(
                                                name = streamingTitle,
                                                url = "https://music.youtube.com/browse/$streamingAlbumId",
                                                uploaderName = artist ?: song.artist,
                                                thumbnailUrl = song.highResThumbnailUrl ?: song.thumbnailUrl,
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    )
                    // The lines of this song as a card to share. Only with
                    // lyrics to share: a row that opens onto nothing is worse
                    // than no row.
                    PlayerMenuItem.SHARE_LYRICS -> if (!hasShareableLyrics) emptyList() else listOf<@Composable () -> Unit> {
                        OptionRow(
                            icon = Icons.Rounded.FormatQuote,
                            title = stringResource(R.string.lyrics_share_title),
                            subtitle = stringResource(R.string.lyrics_share_row_subtitle),
                            trailing = OptionRowTrailing.CHEVRON,
                            onClick = {
                                onDismiss()
                                viewModel.openLyricsShare()
                            }
                        )
                    }
                    // A place too: the song full screen, for a phone set down.
                    // Here rather than on each style's own controls, so every
                    // player style reaches it through the one menu they share.
                    PlayerMenuItem.STANDBY -> listOf<@Composable () -> Unit> {
                        OptionRow(
                            icon = Icons.Rounded.Bedtime,
                            title = stringResource(R.string.standby_title),
                            subtitle = stringResource(R.string.standby_row_subtitle),
                            trailing = OptionRowTrailing.CHEVRON,
                            onClick = {
                                onDismiss()
                                viewModel.openStandby()
                            }
                        )
                    }
                    PlayerMenuItem.LAYOUT -> listOf<@Composable () -> Unit> {
                        PlayerLayoutRow(playerStyle, onDismiss)
                    }
                    else -> emptyList()
                }
            }
            if (rows.isNotEmpty()) OptionGroup {
                rows.forEachIndexed { index, row ->
                    if (index > 0) OptionRowDivider()
                    row()
                }
            }

            // The two controls, last and together - see the deck's own note.
            val controls = menu.shown(PlayerMenuSection.CONTROLS).filter {
                (it != PlayerMenuItem.PITCH || pitchControl) && (it != PlayerMenuItem.VOLUME || volume.isAvailable)
            }
            if (controls.isNotEmpty()) OptionGroup {
                controls.forEachIndexed { index, item ->
                    if (index > 0) OptionRowDivider()
                    when (item) {
                        PlayerMenuItem.PITCH -> PlaybackPitchRow(viewModel)
                        PlayerMenuItem.VOLUME -> VolumeRow(volume)
                        else -> PlaybackSpeedRow(viewModel)
                    }
                }
            }

            // Always here, or a menu with everything hidden could not be undone.
            androidx.compose.material3.TextButton(
                onClick = { showMenuEditor = true },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.pm_edit))
            }
        }
    }
}

/** One action of the grid, before the row it lands in decides how it is drawn. */
private class MenuAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val contentDescription: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val quiet: Boolean = false,
)

/** The player itself, laid out by hand. From a built-in style it starts a new layout from the closest preset. */
@Composable
private fun PlayerLayoutRow(playerStyle: com.ivor.ivormusic.data.PlayerStyle, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val isCustom = playerStyle == com.ivor.ivormusic.data.PlayerStyle.CUSTOM
    OptionRow(
        icon = Icons.Rounded.DashboardCustomize,
        title = stringResource(if (isCustom) R.string.cpl_edit_layout else R.string.cpl_make_own),
        subtitle = if (isCustom) null else stringResource(R.string.cpl_make_own_sub),
        trailing = OptionRowTrailing.CHEVRON,
        onClick = {
            onDismiss()
            val store = com.ivor.ivormusic.data.playerlayout.PlayerLayoutStore(context)
            val active = com.ivor.ivormusic.data.playerlayout.PlayerLayoutStore.active(
                store.layouts.value, store.activeId.value
            )
            com.ivor.ivormusic.ui.playerlayout.PlayerLayoutEditorBus.open(
                if (isCustom && active != null) {
                    com.ivor.ivormusic.ui.playerlayout.LayoutEditorRequest.Gallery(active.id)
                } else {
                    com.ivor.ivormusic.ui.playerlayout.LayoutEditorRequest.New(
                        preset = com.ivor.ivormusic.data.playerlayout.PlayerLayoutPresets
                            .forStyle(playerStyle),
                        // Straight onto this player, its parts ready to swap.
                        choose = false,
                    )
                }
            )
        }
    )
}

/**
 * The shape both of this sheet's controls take: a labelled line with the live
 * value at its end and one button, over a slider the width of the group.
 *
 * One scaffold rather than two rows that look alike, so speed and volume cannot
 * drift apart - the label column, the value's reserved width and the slider's
 * inset are the same measurements in both, which is the whole reason they read
 * as one deck instead of two widgets that happen to be adjacent.
 */
@Composable
private fun ControlRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    valueText: String,
    /** The value is off its resting point, so it is worth the accent. */
    valueAccented: Boolean,
    trailing: @Composable () -> Unit,
    slider: @Composable () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (valueAccented) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                // A minimum width, so the row does not shuffle sideways as the
                // number goes from two digits to three during a drag.
                modifier = Modifier.widthIn(min = 48.dp)
            )
            trailing()
        }
        slider()
    }
}

/**
 * The playback rate, as a slider over the whole group's width.
 *
 * **A control rather than an action, and one of two.** Both controls now sit at
 * the foot of the sheet, under the tiles and the pills: the actions above are
 * pressed once and finish the job, while these two are dragged and listened to,
 * and a control deck belongs where the thumb rests rather than above a row of
 * buttons it would be reached across. It led the sheet while it was the only
 * control in a stack of list rows, which is a different sheet from this one.
 *
 * **The rate applies as it moves and persists once, when the finger lifts.**
 * Speed is judged by ear, so a slider that only took effect on release is one
 * the user has to guess at; but writing preferences on every frame of a drag
 * is forty writes for one decision. [PlayerViewModel.setPlaybackSpeed] carries
 * that distinction and the service honours it.
 *
 * **Values snap to five percent.** The slider is continuous, but the thumb is
 * drawn at the rounded value, so the label, the thumb and what is audible all
 * agree - and a drag past the recorded speed detents onto it with a haptic,
 * because 100% is the one value people want to land on exactly. Material's own
 * tick marks were the alternative and 38 of them read as clutter.
 */
@Composable
private fun PlaybackSpeedRow(viewModel: PlayerViewModel) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val speed by viewModel.playbackSpeed.collectAsState()
    var dragging by remember { mutableStateOf(false) }
    var sliderSpeed by remember { mutableFloatStateOf(speed) }
    // Follow the service while the control is at rest - another surface, or a
    // restored session, can change the rate under an open sheet - but never
    // under the finger, where it would fight the drag.
    LaunchedEffect(speed, dragging) { if (!dragging) sliderSpeed = speed }

    val percent = (sliderSpeed * 100f).roundToInt()
    val isNormal = percent == 100

    ControlRow(
        icon = Icons.Rounded.Speed,
        iconTint = MaterialTheme.colorScheme.primary,
        label = stringResource(R.string.song_options_speed),
        valueText = stringResource(R.string.song_options_speed_value, percent),
        valueAccented = !isNormal,
        trailing = {
            // Only where it leads somewhere: at the recorded speed there is
            // nothing to reset to, and a permanently dead button beside a
            // control is worse than none.
            AnimatedVisibility(visible = !isNormal) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        dragging = false
                        sliderSpeed = ThemePreferences.DEFAULT_PLAYBACK_SPEED
                        viewModel.setPlaybackSpeed(ThemePreferences.DEFAULT_PLAYBACK_SPEED)
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_speed_reset),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) {
        Slider(
            value = speedToSlider(sliderSpeed),
            onValueChange = { position ->
                dragging = true
                val snapped = snapPlaybackSpeed(sliderToSpeed(position))
                if (snapped != sliderSpeed) {
                    // One tick as the thumb crosses the recorded speed, so the
                    // detent can be felt without looking at the number.
                    if (snapped == ThemePreferences.DEFAULT_PLAYBACK_SPEED) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    sliderSpeed = snapped
                    // persist = false: this is one frame of a gesture, not a
                    // decision. It still applies, because the choice is made
                    // by ear.
                    viewModel.setPlaybackSpeed(snapped, persist = false)
                }
            },
            onValueChangeFinished = {
                dragging = false
                viewModel.setPlaybackSpeed(sliderSpeed)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * The key, a semitone at a time, an octave either way: for singing along in a
 * comfortable range or matching a song to an instrument. Offered only when
 * the pitch control is on in Settings.
 *
 * It follows the speed row's rules: heard as it moves, stored once when the
 * finger lifts, a tick on every semitone and a reset only when there is
 * something to reset.
 */
@Composable
private fun PlaybackPitchRow(viewModel: PlayerViewModel) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val pitch by viewModel.playbackPitch.collectAsState()
    var dragging by remember { mutableStateOf(false) }
    var sliderPitch by remember { mutableFloatStateOf(pitch.toFloat()) }
    LaunchedEffect(pitch, dragging) { if (!dragging) sliderPitch = pitch.toFloat() }
    val semitones = sliderPitch.roundToInt()

    ControlRow(
        icon = Icons.Rounded.GraphicEq,
        iconTint = MaterialTheme.colorScheme.primary,
        label = stringResource(R.string.np_pitch),
        valueText = when {
            semitones == 0 -> stringResource(R.string.np_pitch_normal)
            semitones > 0 -> "+$semitones"
            else -> "\u2212${-semitones}"
        },
        valueAccented = semitones != 0,
        trailing = {
            AnimatedVisibility(visible = semitones != 0) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        dragging = false
                        sliderPitch = 0f
                        viewModel.setPlaybackPitch(0)
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_pitch_reset),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) {
        Slider(
            value = sliderPitch,
            onValueChange = { position ->
                dragging = true
                val snapped = position.roundToInt()
                if (snapped != sliderPitch.roundToInt()) {
                    haptics.performHapticFeedback(
                        if (snapped == 0) HapticFeedbackType.Confirm else HapticFeedbackType.SegmentTick
                    )
                    viewModel.setPlaybackPitch(snapped, persist = false)
                }
                sliderPitch = snapped.toFloat()
            },
            onValueChangeFinished = {
                dragging = false
                viewModel.setPlaybackPitch(sliderPitch.roundToInt())
            },
            valueRange = ThemePreferences.MIN_PITCH_SEMITONES.toFloat()..ThemePreferences.MAX_PITCH_SEMITONES.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * The device's media volume, beside the speed it is judged against.
 *
 * **It is the system stream level, not an app-level gain**, for the reason
 * [com.ivor.ivormusic.util.MediaVolumeState] spells out: `player.volume`
 * already carries the loudness correction and the crossfade/duck curve, and a
 * third factor on that field would be the first thing to break a fade. This is
 * the same level the hardware keys move and the same one the video player's
 * vertical drag moves, so the three controls can never disagree - and it
 * follows the keys live while the sheet is open.
 *
 * **It snaps to the stream's own steps**, the rule the speed slider follows: a
 * device has 15 positions (sometimes 25, sometimes 100), so a continuous thumb
 * would sit between two of them and name a level that is not audible. The tick
 * lands on each crossing, which is what a volume drag feels like on the keys.
 *
 * **The leading icon reports, the trailing button acts.** Mute lives in the
 * trailing slot rather than on the icon so the geometry matches the speed row
 * exactly, and it is always offered: it either silences or restores the level it
 * silenced, so unlike speed's reset there is no state where it does nothing.
 */
@Composable
private fun VolumeRow(volume: MediaVolumeState) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    var dragging by remember { mutableStateOf(false) }
    var sliderVolume by remember { mutableFloatStateOf(volume.fraction) }
    // Follow the device while the control is at rest - the keys, a headset or
    // the system panel can all move it under an open sheet - but never under
    // the finger, where it would fight the drag.
    LaunchedEffect(volume.fraction, dragging) { if (!dragging) sliderVolume = volume.fraction }

    val percent = (sliderVolume * 100f).roundToInt()
    val muted = sliderVolume <= 0f

    ControlRow(
        icon = when {
            muted -> Icons.AutoMirrored.Rounded.VolumeOff
            sliderVolume < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        },
        iconTint = if (muted) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = stringResource(R.string.np_volume),
        valueText = stringResource(R.string.np_volume_value, percent),
        valueAccented = false,
        trailing = {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(
                        if (muted) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                    )
                    dragging = false
                    volume.toggleMute()
                    sliderVolume = volume.fraction
                }
            ) {
                Icon(
                    imageVector = if (muted) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (muted) {
                        stringResource(R.string.cd_volume_unmute)
                    } else {
                        stringResource(R.string.cd_volume_mute)
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    ) {
        Slider(
            value = sliderVolume,
            onValueChange = { raw ->
                dragging = true
                val before = (sliderVolume * volume.steps).roundToInt()
                val step = volume.set(raw)
                // One tick per step the drag crosses, not per frame: that is
                // the cadence the hardware keys have, and what the finger is
                // listening for.
                if (step != before) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                sliderVolume = volume.fraction
            },
            onValueChangeFinished = {
                dragging = false
                // Nothing to persist: the stream level is the store.
                sliderVolume = volume.fraction
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Round a raw slider position to the nearest five percent, with a wider catch
 * around the recorded speed so a drag settles on exactly 100% rather than on
 * the 95% or 105% either side of it.
 */
private fun snapPlaybackSpeed(raw: Float): Float {
    val bounded = raw.coerceIn(
        ThemePreferences.MIN_PLAYBACK_SPEED,
        ThemePreferences.MAX_PLAYBACK_SPEED,
    )
    if (kotlin.math.abs(bounded - ThemePreferences.DEFAULT_PLAYBACK_SPEED) < SPEED_DETENT) {
        return ThemePreferences.DEFAULT_PLAYBACK_SPEED
    }
    // Five percent is too fine above 2x, where a finger moves a lot of speed.
    return if (bounded <= 2f) (bounded * 20f).roundToInt() / 20f else (bounded * 4f).roundToInt() / 4f
}

/**
 * The slider is logarithmic: 0.1x to 8x linearly would put 0.5x-2x, the range
 * nearly everyone uses, into a fifth of the track. Log spacing puts 1x near
 * the middle and gives halving and doubling equal travel.
 */
private val SPEED_LOG_SPAN = kotlin.math.ln(ThemePreferences.MAX_PLAYBACK_SPEED / ThemePreferences.MIN_PLAYBACK_SPEED)

private fun speedToSlider(speed: Float): Float =
    (kotlin.math.ln(speed.coerceIn(ThemePreferences.MIN_PLAYBACK_SPEED, ThemePreferences.MAX_PLAYBACK_SPEED) /
        ThemePreferences.MIN_PLAYBACK_SPEED) / SPEED_LOG_SPAN).coerceIn(0f, 1f)

private fun sliderToSpeed(position: Float): Float =
    ThemePreferences.MIN_PLAYBACK_SPEED * kotlin.math.exp(position.coerceIn(0f, 1f) * SPEED_LOG_SPAN)

/** Columns in the action grid: the tiles, and the utility row laid on the same slots. */
private const val ACTION_COLUMNS = 4

/** Half a step either side of the recorded speed, so 100% is easy to hit. */
private const val SPEED_DETENT = 0.03f

/**
 * Whether the expanded player's options sheet is open. Hoisted into
 * [ExpandablePlayer] so its swipe-up gesture can open the sheet of whichever
 * style is showing; each style falls back to its own state without it.
 */
internal val LocalNowPlayingOptionsOpen = compositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun rememberNowPlayingOptionsOpen(): MutableState<Boolean> =
    LocalNowPlayingOptionsOpen.current ?: remember { mutableStateOf(false) }

/**
 * Whether the expanded player is showing its queue (in Classic, its Up next,
 * Lyrics and Related panel). Hoisted into [ExpandablePlayer] beside
 * [LocalNowPlayingOptionsOpen] so back can close the queue and return to the
 * player, in every style, instead of collapsing the player from inside it.
 * Each style falls back to its own state without it.
 */
internal val LocalPlayerQueueOpen = compositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun rememberPlayerQueueOpen(): MutableState<Boolean> =
    LocalPlayerQueueOpen.current ?: remember { mutableStateOf(false) }

/**
 * Whether the expanded player is showing its lyrics in place of the cover.
 * Hoisted into [ExpandablePlayer] like [LocalPlayerQueueOpen], so back closes
 * the lyrics and returns to the cover instead of collapsing the player. Each
 * style kept this as its own `remember` before, out of the container's sight,
 * so back went straight past it.
 */
internal val LocalPlayerLyricsOpen = compositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun rememberPlayerLyricsOpen(): MutableState<Boolean> =
    LocalPlayerLyricsOpen.current ?: remember { mutableStateOf(false) }
