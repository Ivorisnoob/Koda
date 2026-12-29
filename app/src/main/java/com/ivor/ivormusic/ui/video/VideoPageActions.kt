package com.ivor.ivormusic.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.DownloadRepository
import com.ivor.ivormusic.data.DownloadStatus
import com.ivor.ivormusic.data.LikeStatus
import com.ivor.ivormusic.data.VideoEngagement
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.SegmentedGroup
import com.ivor.ivormusic.ui.components.segmentedColorsOver

/**
 * What people do with the video they are watching: like it, save it, share it,
 * download it. Four named buttons of one width and a fifth for the rest
 * ([VideoMoreSheet]), so nothing is off the edge waiting for a sideways scroll.
 * It is the foot of the title's card: the same tone, rounded only below.
 */
@Composable
internal fun VideoActionBar(
    engagement: VideoEngagement?,
    video: VideoItem,
    onLikeClick: () -> Unit,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val repository = LocalContext.current.let { context ->
        remember(context) { DownloadRepository.getInstance(context) }
    }
    val downloadedVideos by repository.downloadedVideos.collectAsState()
    val progressMap by repository.downloadProgress.collectAsState()
    val downloaded = downloadedVideos.any { it.id == video.videoId }
    val progress = progressMap[video.videoId]?.takeIf {
        it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
    }

    var confirmDelete by remember(video.videoId) { mutableStateOf(false) }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.delete_download_title)) },
        text = { Text(stringResource(R.string.delete_download_body, video.title)) },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                repository.deleteVideoDownload(video.videoId)
            }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )

    Surface(
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        ) {
            val each = Modifier.weight(1f)
            LikeButton(engagement, onLikeClick, each)
            ActionButton(Icons.Rounded.PlaylistAdd, stringResource(R.string.action_save), onSaveClick, each)
            ActionButton(Icons.Rounded.Share, stringResource(R.string.action_share), onShareClick, each)
            // A new download asks for a quality; a running one stops, a finished one asks before it is deleted.
            ActionButton(
                icon = when {
                    downloaded -> Icons.Rounded.CheckCircle
                    progress != null -> Icons.Rounded.Close
                    else -> Icons.Rounded.Download
                },
                label = when {
                    downloaded -> stringResource(R.string.song_options_downloaded)
                    progress != null -> "${(progress.progress * 100).toInt()}%"
                    else -> stringResource(R.string.song_options_download)
                },
                onClick = {
                    when {
                        downloaded -> confirmDelete = true
                        progress != null -> repository.cancelDownload(video.videoId)
                        else -> onDownloadClick()
                    }
                },
                modifier = each,
            )
            ActionButton(Icons.Rounded.MoreHoriz, stringResource(R.string.ac_section_more), onMoreClick, each)
        }
    }
}

private val ACTION_HEIGHT = 60.dp
private val ActionShape = RoundedCornerShape(20.dp)
private val ActionPressedShape = RoundedCornerShape(12.dp)
private val ActionPadding = PaddingValues(horizontal = 2.dp)

@Composable
private fun LikeButton(engagement: VideoEngagement?, onClick: () -> Unit, modifier: Modifier) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val liked = engagement?.likeStatus == LikeStatus.LIKE
    val spoken = stringResource(if (liked) R.string.vp_remove_like else R.string.like)
    ToggleButton(
        checked = liked,
        onCheckedChange = {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onClick()
        },
        // Nothing to like until the page has loaded.
        enabled = engagement != null,
        shapes = ToggleButtonShapes(ActionShape, ActionPressedShape, RoundedCornerShape(ACTION_HEIGHT / 2)),
        colors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        contentPadding = ActionPadding,
        modifier = modifier.height(ACTION_HEIGHT).semantics { contentDescription = spoken },
    ) {
        ActionBody(
            if (liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
            engagement?.likeCount?.takeIf { it.isNotBlank() } ?: stringResource(R.string.like),
        )
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(ActionShape, ActionPressedShape),
        contentPadding = ActionPadding,
        modifier = modifier.height(ACTION_HEIGHT),
    ) {
        ActionBody(icon, label)
    }
}

@Composable
private fun ActionBody(icon: ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        // A fifth of a narrow phone, and "Download" is a long word in some
        // languages: it shrinks a little rather than losing its end.
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
            maxLines = 1,
        )
    }
}

private class MoreAction(
    val icon: ImageVector,
    val title: String,
    val detail: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** What is left once the four common actions have buttons, each saying what it does. */
@Composable
internal fun VideoMoreSheet(
    video: VideoItem,
    engagement: VideoEngagement?,
    dislikeCount: String?,
    onDislike: () -> Unit,
    /** Null where the video has no way into the music player: live, device and external ones. */
    onListenAsMusic: (() -> Unit)?,
    onBlockChannel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val friends = com.ivor.ivormusic.ui.friends.LocalFriendsHost.current
        .takeIf { video.canTravel && com.ivor.ivormusic.ui.friends.rememberSendToFriend() != null }
    val room = com.ivor.ivormusic.ui.friends.rememberRoomOf(video = true)
    val disliked = engagement?.likeStatus == LikeStatus.DISLIKE
    val actions = buildList {
        add(
            MoreAction(
                if (disliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                stringResource(if (disliked) R.string.vp_remove_dislike else R.string.cd_dislike),
                detail = dislikeCount?.takeIf { it.isNotBlank() },
                selected = disliked,
                enabled = engagement != null,
                onClick = onDislike,
            )
        )
        if (onListenAsMusic != null) add(
            MoreAction(
                Icons.Rounded.MusicNote,
                stringResource(R.string.vpc_listen_as_music),
                detail = stringResource(R.string.vpc_listen_as_music_sub),
                onClick = onListenAsMusic,
            )
        )
        // In a room already, its strip on the page says so and opens it.
        if (friends != null && room == null) add(
            MoreAction(Icons.Rounded.Groups, stringResource(R.string.friends_room_row_video)) { friends.startRoom(null) }
        )
        add(
            MoreAction(
                Icons.Rounded.RemoveCircleOutline,
                video.channelName.takeIf { it.isNotBlank() }
                    ?.let { stringResource(R.string.video_options_dont_recommend_channel_name, it) }
                    ?: stringResource(R.string.video_options_dont_recommend_channel),
                detail = stringResource(R.string.vo_block_sub),
                onClick = onBlockChannel,
            )
        )
    }
    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        PlayerPanelBar(stringResource(R.string.ac_section_more))
        SegmentedGroup(
            actions,
            Modifier.verticalScroll(rememberScrollState()).padding(PanelPadding).navigationBarsPadding(),
        ) { index, count, action ->
            SegmentedListItem(
                selected = action.selected,
                enabled = action.enabled,
                onClick = {
                    onDismiss()
                    action.onClick()
                },
                shapes = ListItemDefaults.segmentedShapes(index, count),
                colors = segmentedColorsOver(MaterialTheme.colorScheme.surfaceContainer),
                leadingContent = { Icon(action.icon, contentDescription = null) },
                supportingContent = action.detail?.let { { Text(it) } },
            ) {
                Text(action.title)
            }
        }
    }
}
