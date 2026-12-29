package com.ivor.ivormusic.ui.video
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ivor.ivormusic.data.personKey
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.components.VideoThumbnailBadge
import com.ivor.ivormusic.ui.friends.pressScale
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.LocalVideo
import com.ivor.ivormusic.data.LocalVideoPlaylistsRepository
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoPlaylist
import com.ivor.ivormusic.ui.home.HomeViewModel
import kotlinx.coroutines.delay

/** Per-row save progress. */
private enum class SaveRowState { IDLE, SAVING, SAVED, FAILED }

/** Which page of the sheet is on screen. */
internal enum class OptionsPane { ACTIONS, PLAYLISTS, SHARE }

/**
 * Row ids for the two queue actions. They share the sheet's save-state machine
 * so they get the same check-then-dismiss, and they cannot collide with a real
 * playlist id.
 */
private const val ENQUEUE_NEXT_ROW = "__queue_next__"
private const val ENQUEUE_END_ROW = "__queue_end__"

/** Watch Later's account id, and the row id the sheet's state machine uses. */
private const val WATCH_LATER_ID = "WL"

/** Past this many playlists the picker earns a search field. */
private const val PICKER_SEARCH_THRESHOLD = 8

/**
 * What you get for long-pressing a video card, anywhere in video mode.
 *
 * **What people come for is big; everything else says what it does.** It was
 * nine rows of one weight, four of them some kind of "later" with nothing to
 * tell them apart. Watch later, Download and Share are buttons now, the rows
 * carry a line in everyday words, and sending to a friend, a device or another
 * app is one Share rather than three rows.
 *
 * **Panes in one sheet, not one long scroll.** The previous single-column
 * version laid ~1100dp of fixed rows into a sheet that gets ~890dp on a
 * Pixel-class phone, so New playlist and both "stop recommending" rows sat
 * below the fold with no gesture that could reach them - and in landscape,
 * which the video player opens this over, everything past the second row was
 * gone. Nothing about that depended on how many playlists the user had: the
 * playlist list was capped at 340dp, so it was the *fixed* chrome that
 * overflowed, and the queue rows made it worse rather than causing it.
 *
 * So the playlist targets moved behind [OptionsPane.PLAYLISTS], whose whole
 * body is a single [LazyColumn] with the create/close controls pinned under
 * it. That pane cannot overflow at any playlist count, and the actions pane
 * that remains is a fixed list short enough to fit without one. It is the same
 * split music mode has had all along (`SongOptionsSheet` handing off to
 * `AddToPlaylistSheet`), and the two panes swap in place so it stays one
 * gesture rather than a sheet on top of a sheet.
 *
 * Saving is inline and multi-target: a tapped row spins, then checks, and the
 * picker stays open so a video can go into several playlists at once. Only the
 * terminal actions - Watch later, the two queue rows - close the sheet behind
 * their check, because there is nothing left to do after one.
 *
 * [alreadyIn] marks targets that already hold the video. It covers the device's
 * playlists only, and deliberately: the account's would need a browse call
 * each, which is a request per playlist for a checkmark. Saving into one twice
 * is harmless (`LocalVideoPlaylistsRepository.addVideo` and YouTube both treat
 * it as a no-op), so the cost of not knowing is cosmetic.
 *
 * Passing null for [onNotInterested] / [onBlockChannel] hides the muted group
 * at the bottom, which is what surfaces with no recommendation feed behind them
 * do. [onDownload] hands off to the download sheet; [onEnqueue] is null where
 * there is no video player to queue into.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoOptionsSheet(
    video: VideoItem,
    playlists: List<VideoPlaylist>,
    isLoading: Boolean,
    onSave: (playlistId: String, onResult: (Boolean) -> Unit) -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
    onNotInterested: (() -> Unit)? = null,
    onBlockChannel: (() -> Unit)? = null,
    /**
     * Take this video out of the watch history.
     *
     * Supplied only by the surfaces that show history, because everywhere else
     * the row would be an offer to edit a list the user is not looking at - and
     * on a feed it reads as "hide this", which is what "Not interested" already
     * means and does something quite different.
     */
    onRemoveFromHistory: (() -> Unit)? = null,
    /**
     * Flip whether Koda counts this video as watched.
     *
     * Offered only where [onRemoveFromHistory] is not, and that is a rule
     * rather than a coincidence: on a feed this answers "I have seen this one"
     * and is what drives the Hide watched filter, while on the history screen
     * the same intent already has a row - Remove from history - and two
     * controls doing one thing on one sheet is worse than either alone.
     * Keeping them mutually exclusive also means the sheet's row count never
     * grows, which matters on a surface with a silent height ceiling.
     */
    onToggleWatched: (() -> Unit)? = null,
    /** Whether Koda currently counts this video as watched. */
    isWatched: Boolean = false,
    /**
     * True when there is no YouTube session, which changes what the Watch later
     * row promises: it is then the device's own list rather than the account's,
     * and saying so is the difference between a save the user can find again
     * and one they will go looking for on youtube.com.
     */
    isSignedOut: Boolean = false,
    /** Make a playlist without leaving the sheet. Null hides the control. */
    onCreatePlaylist: ((name: String, onCreated: (String?) -> Unit) -> Unit)? = null,
    /** Queue this video, either straight after what is playing or at the end. */
    onEnqueue: ((playNext: Boolean) -> Unit)? = null,
    /** Playlist ids that already contain this video, device and account. */
    alreadyIn: Set<String> = emptySet(),
    /**
     * Take the video out of a playlist it is in. Null keeps the picker
     * add-only; set, a checked row unticks on tap.
     */
    onRemove: ((playlistId: String, onResult: (Boolean) -> Unit) -> Unit)? = null,
    /**
     * Open this video's creator. Null hides the row, which is right where the
     * item carried no channel id, and where the channel is the page the sheet
     * was opened from.
     */
    onOpenChannel: (() -> Unit)? = null,
    /** The page to open on. Opened on an inner one, that page is the whole sheet and back closes it. */
    startPane: OptionsPane = OptionsPane.ACTIONS,
) {
    // Send to device replaces this sheet with its own, as the playlist picker does in the music one.
    var sendToDevice by remember { mutableStateOf(false) }
    val canSendToDevice = com.ivor.ivormusic.ui.cloud.rememberCanSendToDevice()
    val sendToFriend = com.ivor.ivormusic.ui.friends.rememberSendToFriend()
    if (sendToDevice) {
        com.ivor.ivormusic.ui.cloud.SendToDeviceSheet(video.toSendItem(), onDismiss = onDismiss)
        return
    }
    // Open fully expanded: in the half-expanded state the picker's list and the
    // sheet's drag-to-expand fight over scroll gestures, which reads as janky
    // scrolling.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()

    var pane by remember { mutableStateOf(startPane) }
    // Sets rather than single ids: the picker saves to several targets and a
    // second tap must not wait on the first request to come back.
    var savingIds by remember { mutableStateOf(emptySet<String>()) }
    var savedIds by remember { mutableStateOf(emptySet<String>()) }
    var failedIds by remember { mutableStateOf(emptySet<String>()) }
    // Removed in this sheet: wins over [alreadyIn], which can lag the write.
    var removedIds by remember { mutableStateOf(emptySet<String>()) }
    var showCreateDialog by remember { mutableStateOf(false) }

    // Only a terminal action closes the sheet behind its check. A save made in
    // the picker leaves it open, because the point of the picker is that a
    // video can go into more than one playlist.
    var confirmedTerminal by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(confirmedTerminal) {
        if (confirmedTerminal != null) {
            delay(700)
            onDismiss()
        }
    }

    fun rowState(id: String): SaveRowState = when {
        id in savingIds -> SaveRowState.SAVING
        id in savedIds || (id in alreadyIn && id !in removedIds) -> SaveRowState.SAVED
        id in failedIds -> SaveRowState.FAILED
        else -> SaveRowState.IDLE
    }

    /** @param terminal whether a successful save should close the sheet. */
    fun remove(id: String) {
        val removeFrom = onRemove ?: return
        if (id in savingIds) return
        haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
        failedIds = failedIds - id
        savingIds = savingIds + id
        removeFrom(id) { ok ->
            savingIds = savingIds - id
            if (ok) {
                savedIds = savedIds - id
                removedIds = removedIds + id
            } else {
                failedIds = failedIds + id
            }
        }
    }

    fun save(id: String, terminal: Boolean) {
        if (rowState(id) == SaveRowState.SAVED) {
            // A second tap takes it back out, unless the sheet is already
            // closing behind the first.
            if (confirmedTerminal == null) remove(id)
            return
        }
        if (id in savingIds) return
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        failedIds = failedIds - id
        savingIds = savingIds + id
        onSave(id) { ok ->
            savingIds = savingIds - id
            if (ok) {
                removedIds = removedIds - id
                savedIds = savedIds + id
                if (terminal) confirmedTerminal = id
            } else {
                failedIds = failedIds + id
            }
        }
    }

    fun enqueue(playNext: Boolean) {
        if (confirmedTerminal != null) return
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onEnqueue?.invoke(playNext)
        val id = if (playNext) ENQUEUE_NEXT_ROW else ENQUEUE_END_ROW
        // Queueing is synchronous - it edits in-memory state - so there is no
        // spinner to show, only the check.
        savedIds = savedIds + id
        confirmedTerminal = id
    }

    if (showCreateDialog && onCreatePlaylist != null) {
        NewPlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                showCreateDialog = false
                // Save straight into it: the only reason to make a playlist
                // from this sheet is to put this video in it, and leaving the
                // user to then find the new row would be the sheet ignoring
                // what it was just asked for.
                onCreatePlaylist(name) { newId -> if (newId != null) save(newId, terminal = false) }
            }
        )
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        // Back returns to the actions pane before it closes the sheet. It has
        // to be registered *inside* the sheet's content: handlers run last
        // registered first, and the one ModalBottomSheet installs for its own
        // dismissal is composed with the sheet, so a handler declared beside
        // the sheet would lose to it and close the whole thing.
        androidx.activity.compose.BackHandler(enabled = pane != startPane) {
            pane = OptionsPane.ACTIONS
        }

        val context = LocalContext.current
        val toDevice: (() -> Unit)? = if (canSendToDevice && !video.isLive) {
            { sendToDevice = true }
        } else null
        val toFriend: (() -> Unit)? = sendToFriend?.takeIf { video.canTravel }?.let { send ->
            {
                onDismiss()
                send(video.toSendItem())
            }
        }

        AnimatedContent(
            targetState = pane,
            transitionSpec = {
                if (targetState != OptionsPane.ACTIONS) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "videoOptionsPane"
        ) { current ->
            when (current) {
                OptionsPane.ACTIONS -> ActionsPane(
                    video = video,
                    onShare = {
                        // Nowhere inside Koda to send it: straight to the
                        // phone's own share sheet, not a page with one row.
                        if (toDevice != null || toFriend != null) pane = OptionsPane.SHARE
                        else shareVideoLink(context, video)
                    },
                    savedIn = playlists.filter {
                        // Watch later has its own button, which already says so.
                        it.playlistId != WATCH_LATER_ID &&
                            it.playlistId != LocalVideoPlaylistsRepository.WATCH_LATER_ID &&
                            rowState(it.playlistId) == SaveRowState.SAVED
                    }.map { it.title },
                    isSignedOut = isSignedOut,
                    watchLaterState = rowState(WATCH_LATER_ID),
                    playNextState = rowState(ENQUEUE_NEXT_ROW),
                    addToQueueState = rowState(ENQUEUE_END_ROW),
                    playlistCount = playlists.size,
                    onEnqueue = if (onEnqueue != null) {
                        { playNext -> enqueue(playNext) }
                    } else null,
                    onWatchLater = { save(WATCH_LATER_ID, terminal = true) },
                    onOpenPlaylists = { pane = OptionsPane.PLAYLISTS },
                    onDownload = onDownload,
                    // Both dismissals close the sheet on the spot rather than
                    // showing a check: the undo snackbar at the root of the app
                    // is the confirmation, and it is behind this sheet.
                    onNotInterested = onNotInterested?.let { action ->
                        {
                            action()
                            onDismiss()
                        }
                    },
                    onBlockChannel = onBlockChannel?.let { action ->
                        {
                            action()
                            onDismiss()
                        }
                    },
                    // Same treatment: the row removes an entry from the list
                    // behind this sheet, so the sheet has to get out of the way
                    // for the undo snackbar to be reachable.
                    onRemoveFromHistory = onRemoveFromHistory?.let { action ->
                        {
                            action()
                            onDismiss()
                        }
                    },
                    // Not terminal, deliberately: this is a state flip whose
                    // result shows on the row itself, and closing the sheet
                    // would take that confirmation away. It is also the one row
                    // here somebody may want to undo immediately, by tapping it
                    // again.
                    onToggleWatched = onToggleWatched,
                    isWatched = isWatched,
                    // Terminal: the sheet is over a screen the channel page is
                    // about to replace, and leaving it open would put it on top
                    // of the destination.
                    onOpenChannel = onOpenChannel?.let { action ->
                        {
                            onDismiss()
                            action()
                        }
                    }
                )

                OptionsPane.SHARE -> SharePane(
                    video = video,
                    onBack = { pane = OptionsPane.ACTIONS }.takeIf { startPane == OptionsPane.ACTIONS },
                    onSendToFriend = toFriend,
                    onSendToDevice = toDevice
                )

                OptionsPane.PLAYLISTS -> PlaylistPickerPane(
                    playlists = playlists,
                    isLoading = isLoading,
                    isSignedOut = isSignedOut,
                    stateOf = { id -> rowState(id) },
                    onPick = { id -> save(id, terminal = false) },
                    removable = onRemove != null,
                    onBack = { pane = OptionsPane.ACTIONS }.takeIf { startPane == OptionsPane.ACTIONS },
                    onCreatePlaylist = if (onCreatePlaylist != null) {
                        { showCreateDialog = true }
                    } else null,
                    onDone = onDismiss
                )
            }
        }
    }
}

/**
 * The fixed half: three buttons, then one action per row, no dynamic content,
 * and therefore a height the sheet can always show. It scrolls anyway, because landscape (which
 * the video player opens this over) leaves under 400dp and no arrangement of
 * eight rows fits that.
 */
@Composable
private fun ActionsPane(
    video: VideoItem,
    isSignedOut: Boolean,
    watchLaterState: SaveRowState,
    playNextState: SaveRowState,
    addToQueueState: SaveRowState,
    playlistCount: Int,
    onEnqueue: ((Boolean) -> Unit)?,
    onWatchLater: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onDownload: () -> Unit,
    onNotInterested: (() -> Unit)?,
    onBlockChannel: (() -> Unit)?,
    onToggleWatched: (() -> Unit)? = null,
    isWatched: Boolean = false,
    onRemoveFromHistory: (() -> Unit)?,
    onOpenChannel: (() -> Unit)?,
    onShare: () -> Unit,
    /** The playlists it is already in, by name. */
    savedIn: List<String> = emptyList(),
) {
    val context = LocalContext.current

    // A file on this device, reached from watch history or the device library.
    // Derived from the item rather than threaded from the call site, for the
    // same reason addVideoToPlaylist owns its own routing: six surfaces open
    // this sheet and every one would otherwise have to remember.
    //
    // Most of this menu is about a video YouTube knows: there is nothing to
    // download that is not already on the phone, no watch URL to share, no
    // channel to open. What a local file has instead is the hand-off, which is
    // also how it gets renamed, moved or deleted - jobs a file manager already
    // does properly and Koda deliberately does not do at all.
    val isDeviceVideo = LocalVideo.isDeviceVideoId(video.videoId)
    val deviceUri = remember(video.videoId) { LocalVideo.uriFor(video.videoId) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        VideoOptionsHeader(video)

        Spacer(modifier = Modifier.height(16.dp))

        if (!isDeviceVideo) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OptionTile(
                    icon = if (watchLaterState == SaveRowState.SAVED) Icons.Rounded.Check else Icons.Rounded.WatchLater,
                    label = when (watchLaterState) {
                        SaveRowState.SAVING -> stringResource(R.string.vo_saving)
                        SaveRowState.SAVED -> stringResource(R.string.vo_saved)
                        SaveRowState.FAILED -> stringResource(R.string.action_try_again)
                        SaveRowState.IDLE -> stringResource(R.string.video_options_watch_later)
                    },
                    busy = watchLaterState == SaveRowState.SAVING,
                    on = watchLaterState == SaveRowState.SAVED,
                    onClick = onWatchLater,
                    modifier = Modifier.weight(1f)
                )
                OptionTile(
                    icon = Icons.Rounded.Download,
                    label = stringResource(R.string.video_options_download),
                    onClick = onDownload,
                    modifier = Modifier.weight(1f)
                )
                OptionTile(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.video_options_share),
                    onClick = onShare,
                    modifier = Modifier.weight(1f)
                )
            }
            val note = when {
                watchLaterState == SaveRowState.FAILED -> stringResource(R.string.vo_not_saved)
                // Signed out the save lands on the phone, not on the account
                // somebody may well think they are saving to.
                isSignedOut && watchLaterState == SaveRowState.SAVED -> stringResource(R.string.vo_saved_here)
                watchLaterState == SaveRowState.SAVED -> stringResource(R.string.vo_saved_tap)
                else -> null
            }
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (watchLaterState == SaveRowState.FAILED) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .padding(top = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // With nothing on, both queue rows used to start the video on the spot,
        // which is not what either of them says. And a video cannot be lined up
        // behind itself.
        val playingId = com.ivor.ivormusic.ui.components.LocalNowPlaying.current.videoId
        if (onEnqueue != null && playingId != video.videoId) {
            OptionGroup {
                if (playingId == null) {
                    OptionRow(
                        icon = Icons.Rounded.PlayArrow,
                        title = stringResource(R.string.widget_action_play),
                        subtitle = stringResource(R.string.vo_play_sub),
                        state = playNextState,
                        onClick = { onEnqueue(true) }
                    )
                } else {
                    OptionRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        title = stringResource(R.string.song_options_play_next),
                        subtitle = stringResource(R.string.vo_play_next_sub),
                        state = playNextState,
                        onClick = { onEnqueue(true) }
                    )
                    OptionRow(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = stringResource(R.string.song_options_add_to_queue),
                        subtitle = stringResource(R.string.vo_queue_sub),
                        state = addToQueueState,
                        onClick = { onEnqueue(false) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        OptionGroup {
            if (isDeviceVideo) {
                OptionRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = stringResource(R.string.dv_open_with),
                    subtitle = stringResource(R.string.dv_open_with_subtitle),
                    onClick = {
                        deviceUri?.let { openVideoWithExternalApp(context, it) }
                    }
                )
            } else {
                // The universal way into a creator's page. Every video-mode surface
                // opens this sheet, so putting it here is what makes "tap a
                // channel" mean the same thing in the feed, in search, in history
                // and in a playlist - rather than being a thing only the player
                // could do. Absent when the card never carried a channel id (RSS
                // and some legacy renderers), which is honest: there is nothing to
                // open.
                onOpenChannel?.let { action ->
                    OptionRow(
                        icon = Icons.Rounded.AccountCircle,
                        title = video.channelName.takeIf { it.isNotBlank() }
                            ?.let { stringResource(R.string.song_options_go_to_artist, it) }
                            ?: stringResource(R.string.video_options_go_to_channel),
                        subtitle = stringResource(R.string.vo_channel_sub),
                        trailing = OptionRowTrailing.CHEVRON,
                        // The same face, in the same shape, as on Subscriptions.
                        leading = video.channelIconUrl?.takeIf { it.isNotBlank() }?.let { url ->
                            { PersonFace(video.channelName, url, video.personKey(), 32.dp) }
                        },
                        onClick = action
                    )
                }
                OptionRow(
                    icon = Icons.Rounded.PlaylistAdd,
                    title = stringResource(R.string.video_options_save_to_playlist),
                    subtitle = when {
                        savedIn.isNotEmpty() -> stringResource(R.string.vo_playlist_in, savedIn.joinToString(", "))
                        playlistCount == 0 -> stringResource(R.string.vo_playlist_sub_none)
                        else -> stringResource(R.string.vo_playlist_sub)
                    },
                    trailing = OptionRowTrailing.CHEVRON,
                    onClick = onOpenPlaylists
                )
                // Suppressed on the history surfaces, which have Remove.
                if (onToggleWatched != null) {
                    OptionRow(
                        icon = if (isWatched) Icons.Rounded.VisibilityOff else Icons.Rounded.CheckCircle,
                        title = stringResource(
                            if (isWatched) R.string.video_options_mark_unwatched
                            else R.string.video_options_mark_watched
                        ),
                        subtitle = stringResource(
                            if (isWatched) R.string.vo_unwatched_sub else R.string.vo_watched_sub
                        ),
                        onClick = onToggleWatched
                    )
                }
            }
        }

        if (onNotInterested != null || onBlockChannel != null || onRemoveFromHistory != null) {
            Spacer(modifier = Modifier.height(12.dp))

            // Its own group, in the muted tone the rows above are not. These
            // are destructive in a small way and share a surface with Save, so
            // they should never be the thing a thumb lands on by accident.
            OptionGroup {
                onRemoveFromHistory?.let { action ->
                    OptionRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = stringResource(R.string.video_options_remove_from_history),
                        muted = true,
                        onClick = action
                    )
                    if (onNotInterested != null || onBlockChannel != null) OptionRowDivider()
                }
                onNotInterested?.let { action ->
                    OptionRow(
                        icon = Icons.Rounded.NotInterested,
                        title = stringResource(R.string.video_options_not_interested),
                        subtitle = stringResource(R.string.vo_not_interested_sub),
                        muted = true,
                        onClick = action
                    )
                }
                onBlockChannel?.let { action ->
                    if (onNotInterested != null) OptionRowDivider()
                    OptionRow(
                        icon = Icons.Rounded.RemoveCircleOutline,
                        title = video.channelName.takeIf { it.isNotBlank() }
                            ?.let { stringResource(R.string.video_options_dont_recommend_channel_name, it) }
                            ?: stringResource(R.string.video_options_dont_recommend_channel),
                        subtitle = stringResource(R.string.vo_block_sub),
                        muted = true,
                        onClick = action
                    )
                }
            }
        }
    }
}

/** One of the three things people open this menu for. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OptionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Done: filled, so it reads as switched on. */
    on: Boolean = false,
    busy: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Surface(
        onClick = { if (!busy) onClick() },
        modifier = modifier.fillMaxHeight().pressScale(pressed),
        shape = RoundedCornerShape(28.dp),
        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
        interactionSource = interaction
    ) {
        Column(
            modifier = Modifier.heightIn(min = 92.dp).padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            if (busy) {
                LoadingIndicator(modifier = Modifier.size(28.dp), color = LocalContentColor.current)
            } else {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(28.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Back arrow and title of a page inside the sheet. */
@Composable
private fun PaneTitle(title: String, onBack: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (onBack != null) 4.dp else 24.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Everywhere a video can be sent, in one place. */
@Composable
private fun SharePane(
    video: VideoItem,
    onBack: (() -> Unit)?,
    onSendToFriend: (() -> Unit)?,
    onSendToDevice: (() -> Unit)?
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 16.dp)
    ) {
        PaneTitle(stringResource(R.string.video_options_share_chooser), onBack)
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            OptionGroup {
                onSendToFriend?.let { action ->
                    OptionRow(
                        icon = Icons.Rounded.Group,
                        title = stringResource(R.string.friends_send_row),
                        subtitle = stringResource(R.string.friends_send_row_sub),
                        trailing = OptionRowTrailing.CHEVRON,
                        onClick = action
                    )
                }
                onSendToDevice?.let { action ->
                    OptionRow(
                        icon = Icons.Rounded.Devices,
                        title = stringResource(R.string.cloud_send_row),
                        subtitle = stringResource(R.string.cloud_send_row_sub),
                        trailing = OptionRowTrailing.CHEVRON,
                        onClick = action
                    )
                }
                OptionRow(
                    icon = Icons.Rounded.Share,
                    title = stringResource(R.string.vo_other_apps),
                    subtitle = stringResource(R.string.vo_other_apps_sub),
                    trailing = OptionRowTrailing.CHEVRON,
                    onClick = { shareVideoLink(context, video) }
                )
            }
        }
    }
}

internal fun shareVideoLink(context: android.content.Context, video: VideoItem) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, "https://youtube.com/watch?v=${video.videoId}")
    }
    context.startActivity(
        android.content.Intent.createChooser(send, context.getString(R.string.video_options_share_chooser))
    )
}

/**
 * The playlist half: header and controls pinned, everything else one lazy list.
 *
 * `weight(1f, fill = false)` is what makes this safe at any length - the list
 * takes what it needs up to the space left over and shrinks below that, so
 * three playlists give a short sheet and three hundred give a scrolling one,
 * and in neither case can the footer be pushed off the bottom.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlaylistPickerPane(
    playlists: List<VideoPlaylist>,
    isLoading: Boolean,
    isSignedOut: Boolean,
    stateOf: (String) -> SaveRowState,
    onPick: (String) -> Unit,
    onBack: (() -> Unit)?,
    onCreatePlaylist: (() -> Unit)?,
    onDone: () -> Unit,
    /** A checked row unticks on tap. */
    removable: Boolean = false,
) {
    var query by remember { mutableStateOf("") }

    // Signed out the pinned Watch later row *is* the device's Watch Later, so
    // listing it again here would offer the same target twice under two names.
    // Opened on this page there is no such row to go back to, so it leads here.
    val watchLater = VideoPlaylist(WATCH_LATER_ID, stringResource(R.string.video_options_watch_later))
    val targets = remember(playlists, isSignedOut, onBack == null) {
        val others = if (isSignedOut) {
            playlists.filterNot { it.playlistId == LocalVideoPlaylistsRepository.WATCH_LATER_ID }
        } else {
            playlists
        }
        if (onBack == null) listOf(watchLater) + others.filterNot { it.playlistId == WATCH_LATER_ID } else others
    }
    val filtered = remember(targets, query) {
        val q = query.trim()
        if (q.isEmpty()) targets else targets.filter { it.title.contains(q, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
    ) {
        PaneTitle(stringResource(R.string.video_options_save_to_playlist), onBack)

        // A search field over six playlists is a control in the way. Over
        // sixty it is the only way to find one.
        if (targets.size >= PICKER_SEARCH_THRESHOLD) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_playlists_placeholder)) },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            isLoading && playlists.isEmpty() && onBack != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            }

            filtered.isEmpty() -> {
                Text(
                    text = when {
                        query.isNotBlank() -> stringResource(R.string.no_playlist_matches, query.trim())
                        onCreatePlaylist != null ->
                            stringResource(R.string.no_playlists_yet_hint)
                        else -> stringResource(R.string.spotlight_empty_no_playlists)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp)
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(
                        androidx.compose.material3.ListItemDefaults.SegmentedGap
                    )
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.playlistId }) { index, playlist ->
                        PlaylistPickRow(
                            playlist = playlist,
                            state = stateOf(playlist.playlistId),
                            removable = removable,
                            onClick = { onPick(playlist.playlistId) },
                            index = index,
                            count = filtered.size
                        )
                    }
                }
            }
        }

        // Pinned: the create and close controls stay reachable however long the
        // list runs, which is the half of this pane the old sheet lost first.
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onCreatePlaylist != null) {
                TextButton(onClick = onCreatePlaylist) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_new_playlist))
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onDone) { Text(stringResource(R.string.action_done)) }
        }
    }
}

/** Thumbnail, title and channel, so the sheet says which card was pressed. */
@Composable
private fun VideoOptionsHeader(video: VideoItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(128.dp)
                .height(72.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            VideoThumbnail(video = video, modifier = Modifier.fillMaxSize(), showProgress = false)
            VideoThumbnailBadge(video, Modifier.align(Alignment.BottomEnd).padding(5.dp))
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val facts = listOfNotNull(video.channelName, video.uploadedDate).filter { it.isNotBlank() }
            if (facts.isNotEmpty()) {
                Text(
                    text = facts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** A run of [OptionRow]s as a segmented group; the music sheets' twin. */
@Composable
private fun OptionGroup(content: @Composable ColumnScope.() -> Unit) {
    com.ivor.ivormusic.ui.components.SegmentedColumn(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content
    )
}

@Composable
private fun OptionRowDivider() {
    if (com.ivor.ivormusic.ui.components.LocalInSegmentedColumn.current) return
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
    )
}

private enum class OptionRowTrailing { NONE, CHEVRON }

/**
 * One action inside a group: 24dp icon, title, optional subtitle, and a
 * trailing slot that shows either a chevron (this row navigates) or the
 * spinner/check/error walk (this row acts in place).
 *
 * Deliberately lighter than the standalone cards this replaced - no icon
 * plate, no per-row spring scale, ripple instead - because eight of those is
 * what did not fit.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OptionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    state: SaveRowState = SaveRowState.IDLE,
    trailing: OptionRowTrailing = OptionRowTrailing.NONE,
    muted: Boolean = false,
    /** Drawn in place of [icon]. */
    leading: (@Composable () -> Unit)? = null
) {
    val contentColor = if (muted) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val iconTint: Color = if (muted) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(enabled = state != SaveRowState.SAVING, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // One width for a picture and an icon, so every title starts in line.
        Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.Center) {
            if (leading != null) leading()
            else Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        when {
            state == SaveRowState.SAVING -> LoadingIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.primary
            )

            state == SaveRowState.SAVED -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.cd_saved),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )

            state == SaveRowState.FAILED -> Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = stringResource(R.string.cd_couldnt_save),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )

            trailing == OptionRowTrailing.CHEVRON -> Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * One playlist in the picker: artwork, title, count, and the same
 * idle/spinner/check walk the action rows use.
 *
 * With [removable] a checked row unticks on tap, as YouTube's own save sheet
 * does; without it a checked row is inert.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlaylistPickRow(
    playlist: VideoPlaylist,
    state: SaveRowState,
    onClick: () -> Unit,
    index: Int,
    count: Int,
    removable: Boolean = false,
) {
    val saved = state == SaveRowState.SAVED
    val tappable = state == SaveRowState.IDLE || state == SaveRowState.FAILED ||
        (removable && state == SaveRowState.SAVED)

    // A segmented row whose "selected" state is "already in this playlist":
    // filled, fully rounded and ticked, like the music sheet. Taps during a
    // save are ignored rather than disabling the row, which would grey it out
    // mid-spinner.
    androidx.compose.material3.SegmentedListItem(
        selected = saved,
        onClick = { if (tappable) onClick() },
        shapes = androidx.compose.material3.ListItemDefaults.segmentedShapes(index, count),
        colors = com.ivor.ivormusic.ui.components.segmentedColorsOver(MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (!playlist.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = playlist.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        // The count and "On this device" are the two things that tell one
        // playlist from another of the same name, so both show.
        supportingContent = listOfNotNull(
            playlist.videoCountText?.takeIf { it.isNotBlank() },
            playlist.subtitle?.takeIf { it.isNotBlank() }
        ).joinToString(" · ").takeIf { it.isNotBlank() }?.let { line ->
            { Text(text = line, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = {
            when (state) {
                SaveRowState.SAVING -> LoadingIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.primary
                )

                SaveRowState.SAVED -> Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.cd_in_this_playlist),
                    modifier = Modifier.size(22.dp)
                )

                SaveRowState.FAILED -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = stringResource(R.string.cd_couldnt_save),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )

                SaveRowState.IDLE -> Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    ) {
        Text(
            text = playlist.title,
            fontWeight = if (saved) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Name-only dialog for a playlist made from the options sheet.
 *
 * Deliberately not the Library's create dialog: there is no store to pick here.
 * A playlist created mid-save is a device one, because the sheet is reachable
 * signed out and because the video it was opened on is going into it either
 * way.
 */
@Composable
private fun NewPlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.action_new_playlist)) },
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
            Button(onClick = { onCreate(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.action_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/**
 * [VideoOptionsSheet] wired to a [HomeViewModel], plus the download sheet it
 * hands off to.
 *
 * Every video-mode feed opens the same sheet against the same ViewModel, and
 * re-declaring those twelve arguments per surface is what let the Home tab ship
 * without `onEnqueue` - the whole queue section silently absent on one screen
 * of four, with nothing to compile-fail. One host, and a new surface is three
 * lines that cannot be half-wired.
 *
 * The player keeps its own call: it drives a `VideoPlayerViewModel`, and its
 * two actions are conditioned on the video that is currently playing.
 */
@Composable
fun VideoOptionsSheetHost(
    video: VideoItem,
    viewModel: HomeViewModel,
    onDismiss: () -> Unit,
    onEnqueue: ((playNext: Boolean) -> Unit)? = null,
    /**
     * False where hiding the video would visibly do nothing. Search results are
     * never filtered, so the row is left out there rather than lying.
     */
    allowNotInterested: Boolean = true,
    /**
     * False in the Subscriptions feed: blocking a channel you deliberately
     * follow, from the feed that exists to show it, is a contradiction.
     */
    allowBlockChannel: Boolean = true,
    /**
     * Offered only by the history surfaces. Null everywhere else, which is what
     * keeps the row off feeds where it would have nothing to act on.
     */
    onRemoveFromHistory: (() -> Unit)? = null,
    /**
     * Open this video's creator. Threaded from the screen because it is a
     * navigation, which no sheet can perform on its own; a call site that
     * leaves it null simply has no channel row.
     */
    onOpenChannel: ((channelId: String) -> Unit)? = null,
    /**
     * Dismissals routed somewhere other than [HomeViewModel]'s feeds.
     *
     * Only Shorts needs this, and it needs it because it is the one surface
     * that filters on *ingestion* rather than through a derived flow: the
     * pager index and playIndex both address `_shorts` positionally, so the
     * hide has to be taken by `ShortsPlayerViewModel`, which removes the item
     * and advances the pager. Writing it through the home feeds instead would
     * record the hide correctly and leave the Short sitting on screen.
     *
     * Null everywhere else, which keeps the default routing exactly as it was.
     */
    onNotInterestedOverride: (() -> Unit)? = null,
    onBlockChannelOverride: (() -> Unit)? = null
) {
    val isDeviceVideo = LocalVideo.isDeviceVideoId(video.videoId)
    val context = androidx.compose.ui.platform.LocalContext.current
    val watchHistoryRepository = remember(context) {
        com.ivor.ivormusic.data.VideoHistoryRepository(context)
    }
    // Read from the store's own flow rather than asked once, so tapping the row
    // flips the label under the finger instead of after the sheet is reopened.
    val watchHistory by watchHistoryRepository.history.collectAsState()
    val isWatched = remember(watchHistory, video.videoId) {
        watchHistory.any { it.videoId == video.videoId }
    }
    val playlists by viewModel.videoPlaylists.collectAsState()
    val isLoading by viewModel.isVideoPlaylistsLoading.collectAsState()
    val isConnected by viewModel.isYouTubeConnected.collectAsState()
    val localPlaylists by viewModel.localVideoPlaylists.collectAsState()
    var showDownload by remember { mutableStateOf(false) }

    // No sign-in wall: device playlists are always a valid target, so only the
    // account's half waits on a session.
    LaunchedEffect(video.videoId, isConnected) {
        if (isConnected) viewModel.loadVideoPlaylists()
        if (isConnected && !isDeviceVideo) viewModel.loadVideoPlaylistMembership(video.videoId)
    }
    val accountContaining by viewModel.accountPlaylistsContainingVideo.collectAsState()

    val alreadyIn = remember(localPlaylists, video.videoId, isConnected, accountContaining) {
        val ids = localPlaylists
            .filter { list -> list.videos.any { it.videoId == video.videoId } }
            .map { it.id }
            .toSet()
        // Signed out the pinned Watch later row saves into the device list, so
        // that is what tells it whether the video is already there.
        if (!isConnected && LocalVideoPlaylistsRepository.WATCH_LATER_ID in ids) {
            ids + WATCH_LATER_ID
        } else if (isConnected) {
            ids + accountContaining
        } else {
            ids
        }
    }

    if (showDownload) {
        VideoDownloadSheet(
            video = video,
            onDismiss = {
                showDownload = false
                onDismiss()
            }
        )
        return
    }

    VideoOptionsSheet(
        video = video,
        playlists = playlists,
        isLoading = isLoading,
        onSave = { playlistId, onResult ->
            viewModel.addVideoToPlaylist(playlistId, video, onResult)
        },
        onRemove = { playlistId, onResult ->
            viewModel.removeVideoFromPlaylist(playlistId, video, onResult)
        },
        onDownload = { showDownload = true },
        onDismiss = onDismiss,
        // A device file has no recommendations to tune and no channel behind it,
        // so both rows are suppressed here rather than at every call site.
        onNotInterested = if (allowNotInterested && !isDeviceVideo) {
            onNotInterestedOverride ?: { viewModel.markNotInterested(video) }
        } else null,
        onBlockChannel = if (allowBlockChannel && !isDeviceVideo) {
            onBlockChannelOverride ?: { viewModel.blockChannelFor(video) }
        } else null,
        onRemoveFromHistory = onRemoveFromHistory,
        // Wired here rather than per call site, which is the whole reason this
        // host exists: a nullable parameter left unset ships a feature that is
        // silently absent and nothing compile-fails. A device file is excluded
        // for the same reason its dismissal rows are - Koda records local
        // watches, but "watched" as a feed filter is about YouTube videos.
        onToggleWatched = if (isDeviceVideo || onRemoveFromHistory != null) {
            null
        } else {
            {
                if (isWatched) {
                    watchHistoryRepository.markUnwatched(video.videoId)
                } else {
                    watchHistoryRepository.markWatched(video)
                }
            }
        },
        isWatched = isWatched,
        isSignedOut = !isConnected,
        onCreatePlaylist = { name, onCreated ->
            viewModel.createLocalVideoPlaylist(name, onCreated)
        },
        onEnqueue = onEnqueue,
        alreadyIn = alreadyIn,
        onOpenChannel = if (isDeviceVideo) null else onOpenChannel?.let { open ->
            video.channelId?.takeIf { it.startsWith("UC") }?.let { id -> { open(id) } }
        }
    )
}
