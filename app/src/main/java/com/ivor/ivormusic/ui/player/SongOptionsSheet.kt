package com.ivor.ivormusic.ui.player

import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.isUnknownAlbum
import com.ivor.ivormusic.data.isUnknownArtist

/**
 * What you get for long-pressing a song anywhere in music mode.
 *
 * Music mode had no such sheet. Songs could be tapped to play and nothing else,
 * which is why "add to queue" existed on `PlayerViewModel` and could not be
 * reached from anywhere in the app - the queue was something you could only
 * build by starting playback over from a new list, and adding one track to what
 * was already playing was impossible.
 *
 * **Play next and Add to queue lead**, because they are the two this sheet
 * exists for and they are the two with no other route. Adding to a playlist
 * hands off to [AddToPlaylistSheet] rather than reimplementing it; the two
 * sheets swap in place so it stays one gesture rather than a sheet on top of a
 * sheet.
 *
 * **The body scrolls, and that is not decoration.** A bottom sheet whose
 * content is a plain `Column` has a silent hard ceiling: rows past the sheet's
 * height are clipped with nothing logged, identically at every data size, which
 * is exactly how `VideoOptionsSheet` shipped with its last three rows
 * unreachable. This sheet fits a Pixel-class phone upright today, but it does
 * not fit one at a large interface scale or system font size, and it does not
 * fit landscape at all - both of which grow the rows without growing the sheet.
 *
 * **The rows are grouped, not stacked.** They used to be standalone cards with
 * their own icon plate, press spring and 8dp gap, which is roughly 76dp per
 * action for a menu of six. Grouping the related ones into shared containers -
 * queue, library, creator - is both what this actually is and what keeps it a
 * screenful. A chevron means the row navigates somewhere; a row with no
 * trailing glyph acts and closes.
 *
 * **Like toggles in place.** Every other row here is terminal, but liking a
 * song is the one thing someone plausibly does *and then* queues it, and
 * closing the sheet under them made the second action a second long press.
 * [onArtistClick] is nullable because it is only honest where there is an
 * artist page to reach.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsSheet(
    song: Song,
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
    /** Offered only where there is somewhere to go; null hides the row. */
    onArtistClick: ((String) -> Unit)? = null,
    /**
     * The two "don't recommend this" taps. Null on a surface with no
     * recommendation feed behind it - the same gate `VideoOptionsSheet` uses -
     * and both are null for a device file, which no feed recommended in the
     * first place.
     */
    onNotInterested: (() -> Unit)? = null,
    onBlockArtist: (() -> Unit)? = null,
    /**
     * Open a YouTube album (MPRE id) in the album detail. Streams resolve to
     * a browse id; device files have no stream album to open.
     */
    onOpenAlbum: (PlaylistDisplayItem) -> Unit = {},
    /** Start picking songs with this one ticked. Null hides the row. */
    onSelect: (() -> Unit)? = null,
    /** After a song leaves the music cache, so lists built from it (Ready offline) refresh. */
    onRemovedFromCache: () -> Unit = {},
) {
    var showPlaylists by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var sendToDevice by remember { mutableStateOf(false) }
    // Only a YouTube song travels: a file on this device has nothing another can play.
    val canSendToDevice = com.ivor.ivormusic.ui.cloud.rememberCanSendToDevice()
    val sendItem = if (canSendToDevice) com.ivor.ivormusic.cloud.CloudLive.SendItem.of(song) else null
    val sendToFriend = com.ivor.ivormusic.ui.friends.rememberSendToFriend()
    val friendItem = if (sendToFriend != null) com.ivor.ivormusic.cloud.CloudLive.SendItem.of(song) else null

    if (showPlaylists) {
        SongPlaylistPicker(song = song, viewModel = viewModel, onDismiss = onDismiss)
        return
    }
    if (sendToDevice && sendItem != null) {
        com.ivor.ivormusic.ui.cloud.SendToDeviceSheet(sendItem, onDismiss = onDismiss)
        return
    }

    if (showShare) {
        com.ivor.ivormusic.ui.share.SongShareSheet(song = song, onDismiss = onDismiss)
        return
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val likedIds by viewModel.likedSongIds.collectAsState()
    val isLiked = song.id in likedIds
    val isDownloaded = remember(song.id) { viewModel.isDownloaded(song.id) }
    // What the music cache holds of a streamed song, for "Remove from cache".
    // Not for a download (its file is elsewhere) or the song playing (its
    // reader holds the cached spans).
    val currentSong by viewModel.currentSong.collectAsState()
    var cachedBytes by remember(song.id) { mutableStateOf(0L) }
    LaunchedEffect(song.id) {
        if (song.source == SongSource.YOUTUBE) cachedBytes = viewModel.cachedSongBytes(song.id)
    }
    val canRemoveFromCache = cachedBytes > 0 && !isDownloaded && currentSong?.id != song.id
    val artist = song.artist.takeIf { !isUnknownArtist(it) }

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
                // scrolled clear of the gesture bar rather than sitting under
                // it on a short window.
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SongOptionsHeader(song)

            // Queue. The two actions this sheet was built for, first and
            // together, because they are a pair: the only difference is where
            // in the queue the song lands.
            OptionGroup {
                OptionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    title = stringResource(R.string.song_options_play_next),
                    subtitle = stringResource(R.string.song_options_play_next_subtitle),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        viewModel.playNext(song)
                        onDismiss()
                    }
                )
                OptionRowDivider()
                OptionRow(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = stringResource(R.string.song_options_add_to_queue),
                    subtitle = stringResource(R.string.song_options_add_to_queue_subtitle),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        viewModel.addToQueue(song)
                        onDismiss()
                    }
                )
            }

            // Koda Cloud: to a friend, or to another of the profile's devices, to play or open there.
            if (sendItem != null || friendItem != null) {
                OptionGroup {
                    if (friendItem != null) OptionRow(
                        icon = Icons.Rounded.Group,
                        title = stringResource(R.string.friends_send_row),
                        subtitle = stringResource(R.string.friends_send_row_sub),
                        trailing = OptionRowTrailing.CHEVRON,
                        onClick = {
                            onDismiss()
                            sendToFriend?.invoke(friendItem)
                        }
                    )
                    if (sendItem != null && friendItem != null) OptionRowDivider()
                    if (sendItem != null) OptionRow(
                        icon = Icons.Rounded.Devices,
                        title = stringResource(R.string.cloud_send_row),
                        subtitle = stringResource(R.string.cloud_send_row_sub),
                        trailing = OptionRowTrailing.CHEVRON,
                        onClick = { sendToDevice = true }
                    )
                }
            }

            // The way into acting on several songs at once: this one ticked,
            // and every song row a tap from joining it.
            if (onSelect != null) {
                OptionGroup {
                    OptionRow(
                        icon = Icons.Rounded.Checklist,
                        title = stringResource(R.string.sel_select),
                        subtitle = stringResource(R.string.sel_select_subtitle),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelect()
                            onDismiss()
                        }
                    )
                }
            }

            // Library. What keeping this song looks like: a playlist, the liked
            // list, or the device.
            OptionGroup {
                OptionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    title = stringResource(R.string.song_options_add_to_playlist),
                    trailing = OptionRowTrailing.CHEVRON,
                    onClick = { showPlaylists = true }
                )
                OptionRowDivider()
                OptionRow(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    title = if (isLiked) {
                        stringResource(R.string.song_options_remove_from_liked)
                    } else {
                        stringResource(R.string.song_options_like)
                    },
                    iconTint = if (isLiked) MaterialTheme.colorScheme.primary else null,
                    onClick = {
                        haptics.performHapticFeedback(
                            if (isLiked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
                        )
                        viewModel.toggleLike(song)
                    }
                )

                // A song already on the device has nothing to download, and a
                // row that would undo the download belongs on the downloads
                // screen rather than one tap from a list of everything.
                if (isDownloaded) {
                    OptionRowDivider()
                    OptionRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.song_options_downloaded),
                        trailing = OptionRowTrailing.CHECK,
                        enabled = false,
                        onClick = {}
                    )
                } else if (!viewModel.isLocalOriginal(song)) {
                    OptionRowDivider()
                    OptionRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.song_options_download),
                        subtitle = stringResource(R.string.song_options_download_subtitle),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.toggleDownload(song)
                            onDismiss()
                        }
                    )
                }
                if (canRemoveFromCache) {
                    OptionRowDivider()
                    OptionRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = stringResource(R.string.song_options_remove_cache),
                        subtitle = stringResource(
                            R.string.song_options_remove_cache_sub,
                            com.ivor.ivormusic.data.CacheManager.formatSize(cachedBytes)
                        ),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.removeFromMusicCache(song.id, onRemovedFromCache)
                            onDismiss()
                        }
                    )
                }
            }

            // Sharing, as a link on whichever service the friend listens with.
            // A device file has no link of its own, so it needs an artist to be
            // found by elsewhere.
            if (song.source == SongSource.YOUTUBE || (song.title.isNotBlank() && artist != null)) {
                OptionGroup {
                    OptionRow(
                        icon = Icons.Rounded.Share,
                        title = stringResource(R.string.action_share),
                        subtitle = stringResource(R.string.song_share_options_subtitle),
                        trailing = OptionRowTrailing.CHEVRON,
                        onClick = { showShare = true }
                    )
                }
            }

            // The creator, where the caller has a page to send them to.
            // A stream's album resolves the same way: its link rides some rows and
            // one music /next call names it when the song carries none.
            var resolvedAlbumId by remember(song.id, song.albumId) { mutableStateOf(song.albumId) }
            var resolvedAlbumTitle by remember(song.id) { mutableStateOf<String?>(null) }
            LaunchedEffect(song.id) {
                if (song.source == SongSource.YOUTUBE && resolvedAlbumId == null) {
                    val ref = viewModel.getSongAlbumRef(song.id)
                    resolvedAlbumId = ref?.albumId
                    resolvedAlbumTitle = ref?.albumTitle
                }
            }
            val streamingAlbumTitle = resolvedAlbumTitle
                ?: song.album.takeIf { !isUnknownAlbum(it) }
            val goToStreamingAlbum = if (song.source == SongSource.YOUTUBE) {
                val albumId = resolvedAlbumId
                if (albumId != null && streamingAlbumTitle != null) albumId to streamingAlbumTitle else null
            } else null
            if ((onArtistClick != null && artist != null) || goToStreamingAlbum != null) {
                OptionGroup {
                    if (onArtistClick != null && artist != null) {
                        // One row per artist of a collaboration, each opening
                        // its own page.
                        com.ivor.ivormusic.ui.artist.artistMenuNames(artist, song.artistCredits)
                            .forEachIndexed { index, name ->
                                if (index > 0) OptionRowDivider()
                                OptionRow(
                                    icon = Icons.Rounded.AccountCircle,
                                    title = stringResource(R.string.song_options_go_to_artist, name),
                                    trailing = OptionRowTrailing.CHEVRON,
                                    onClick = {
                                        // Terminal: the sheet is over a screen the artist
                                        // page is about to replace, and leaving it open
                                        // would put it on top of the destination.
                                        onDismiss()
                                        onArtistClick(name)
                                    }
                                )
                            }
                    }
                    if (onArtistClick != null && artist != null && goToStreamingAlbum != null) {
                        OptionRowDivider()
                    }
                    if (goToStreamingAlbum != null) {
                        val (streamingAlbumId, streamingTitle) = goToStreamingAlbum
                        OptionRow(
                            icon = Icons.Rounded.Album,
                            title = stringResource(R.string.song_options_go_to_artist, streamingTitle),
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
            }

            // Dismissals last and on their own, the way the video sheet has
            // them: they are the destructive-shaped actions here, and a row
            // that removes something from a feed should not sit next to the
            // rows that add it to one.
            if (onNotInterested != null || onBlockArtist != null) {
                OptionGroup {
                    onNotInterested?.let { dismiss ->
                        OptionRow(
                            icon = Icons.Rounded.NotInterested,
                            title = stringResource(R.string.song_options_not_interested),
                            subtitle = stringResource(
                                R.string.song_options_not_interested_subtitle
                            ),
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = {
                                // The undo snackbar lives at the root of the
                                // app, behind this sheet, so the sheet has to
                                // get out of the way for it to be reachable.
                                onDismiss()
                                dismiss()
                            }
                        )
                    }
                    if (onNotInterested != null && onBlockArtist != null && artist != null) {
                        OptionRowDivider()
                    }
                    if (onBlockArtist != null && artist != null) {
                        OptionRow(
                            icon = Icons.Rounded.RemoveCircleOutline,
                            title = stringResource(R.string.song_options_block_artist, artist),
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = {
                                onDismiss()
                                onBlockArtist()
                            }
                        )
                    }
                }
            }
        }
    }
}
