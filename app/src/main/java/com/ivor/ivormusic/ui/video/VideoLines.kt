package com.ivor.ivormusic.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.data.VideoPlaylist
import com.ivor.ivormusic.ui.components.NowPlayingMark
import com.ivor.ivormusic.ui.components.ThumbnailBadge
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.components.VideoThumbnailBadge
import com.ivor.ivormusic.ui.components.nowPlayingTitleColor
import com.ivor.ivormusic.ui.components.segmentedColorsOver

/*
 * The lines video mode's lists are made of, one Material segmented row each, so
 * a video or a playlist looks the same in the Library and in Search. They stand
 * straight on a page: a lazy list gives each its place in the group and the
 * gap above it with [segmentedLine].
 */

private val LineFrame = Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
private val LinePadding = PaddingValues(start = 8.dp, top = 8.dp, end = 12.dp, bottom = 8.dp)

/** Space round a line that is an item of a lazy list with no spacing of its own. */
internal fun Modifier.segmentedLine(index: Int): Modifier =
    padding(start = 16.dp, end = 16.dp, top = if (index == 0) 0.dp else ListItemDefaults.SegmentedGap)

/** A section's title, with what can be done to the section at its end. */
@Composable
internal fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

@Composable
internal fun VideoLine(
    video: VideoItem,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    SegmentedListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedColorsOver(MaterialTheme.colorScheme.background),
        contentPadding = LinePadding,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
        leadingContent = {
            Box(LineFrame) {
                VideoThumbnail(video = video, modifier = Modifier.fillMaxSize(), indicatorSize = 24.dp)
                NowPlayingMark(video.videoId, Modifier.fillMaxSize(), barSize = 28.dp, video = true)
                VideoThumbnailBadge(video, Modifier.align(Alignment.BottomEnd).padding(4.dp))
            }
        },
        supportingContent = {
            Text(
                listOf(video.channelName, video.viewCount).filter { it.isNotBlank() }.joinToString(" • "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) {
        Text(
            video.title,
            style = MaterialTheme.typography.titleSmall,
            color = nowPlayingTitleColor(video.videoId, MaterialTheme.colorScheme.onSurface, video = true),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun VideoPlaylistLine(
    playlist: VideoPlaylist,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** On the picture. Search has it; the Library shows none, since an account's list does not carry a true one. */
    countText: String? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    SegmentedListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedColorsOver(MaterialTheme.colorScheme.background),
        contentPadding = LinePadding.let { if (trailing == null) it else PaddingValues(8.dp, 8.dp, 4.dp, 8.dp) },
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
        leadingContent = {
            Box(
                LineFrame.background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                // Under the picture, so a playlist without one still says what it is.
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                if (!playlist.thumbnailUrl.isNullOrBlank()) AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                if (!countText.isNullOrBlank()) {
                    ThumbnailBadge(countText, Modifier.align(Alignment.BottomEnd).padding(4.dp))
                }
            }
        },
        supportingContent = supporting,
        trailingContent = trailing,
    ) {
        Text(
            playlist.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
