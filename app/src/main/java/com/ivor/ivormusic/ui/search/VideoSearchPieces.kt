package com.ivor.ivormusic.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.SubscribedChannel
import com.ivor.ivormusic.data.VideoPlaylist
import com.ivor.ivormusic.data.VideoSearchDateFilter
import com.ivor.ivormusic.data.VideoSearchSort
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.components.PlaylistRowSkeleton
import com.ivor.ivormusic.ui.components.SkeletonList
import com.ivor.ivormusic.ui.components.VideoCardSkeleton
import com.ivor.ivormusic.ui.components.segmentedColorsOver
import com.ivor.ivormusic.ui.video.PersonFace
import com.ivor.ivormusic.ui.video.VideoPlaylistLine

/**
 * When it was uploaded and what comes first: two chips that open their choices,
 * on one line. Every choice as a chip of its own took two scrolling rows, and
 * the results started half way down the page.
 */
@Composable
internal fun VideoSearchFilters(
    date: VideoSearchDateFilter,
    onDate: (VideoSearchDateFilter) -> Unit,
    sort: VideoSearchSort,
    onSort: (VideoSearchSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChoiceChip(
            name = stringResource(R.string.vs_uploaded),
            icon = Icons.Rounded.CalendarMonth,
            choices = VideoSearchDateFilter.entries,
            chosen = date,
            label = { it.label },
            onChoose = onDate,
        )
        ChoiceChip(
            name = stringResource(R.string.vs_sort_by),
            icon = Icons.AutoMirrored.Rounded.Sort,
            choices = VideoSearchSort.entries,
            chosen = sort,
            label = { it.label },
            onChoose = onSort,
        )
    }
}

/** Named after the question until something other than the first, usual choice is made; then after the answer. */
@Composable
private fun <T> ChoiceChip(
    name: String,
    icon: ImageVector,
    choices: List<T>,
    chosen: T,
    label: (T) -> String,
    onChoose: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val changed = chosen != choices.first()
    Box {
        FilterChip(
            selected = changed,
            onClick = { open = true },
            label = { Text(if (changed) label(chosen) else name, maxLines = 1) },
            leadingIcon = { Icon(icon, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
            trailingIcon = {
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize))
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(label(choice)) },
                    onClick = {
                        open = false
                        onChoose(choice)
                    },
                    trailingIcon = if (choice == chosen) {
                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                    } else null,
                    modifier = Modifier.semantics { selected = choice == chosen },
                )
            }
        }
    }
}

@Composable
internal fun ChannelLine(
    channel: SubscribedChannel,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val about = listOfNotNull(channel.handle, channel.subscriberCountText).filter { it.isNotBlank() }
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedColorsOver(MaterialTheme.colorScheme.background),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
        // The same face they have on Subscriptions.
        leadingContent = { PersonFace(channel.name, channel.avatarUrl, channel.channelId, 56.dp) },
        supportingContent = if (about.isEmpty()) null else {
            { Text(about.joinToString(" • "), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
    ) {
        Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun FoundPlaylistLine(
    playlist: VideoPlaylist,
    index: Int,
    count: Int,
    saved: Boolean,
    onClick: () -> Unit,
    onToggleSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    VideoPlaylistLine(
        playlist = playlist,
        index = index,
        count = count,
        onClick = onClick,
        modifier = modifier,
        countText = playlist.videoCountText,
        supporting = playlist.subtitle?.takeIf { it.isNotBlank() }?.let {
            { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailing = {
            IconButton(onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onToggleSave()
            }) {
                Icon(
                    if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = stringResource(
                        if (saved) R.string.cd_remove_from_library else R.string.cd_save_to_library
                    ),
                    tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

/** The shape of what is coming, so the page does not jump when it arrives. */
@Composable
internal fun VideoSearchLoading(category: VideoSearchCategory, columns: Int) {
    val modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    if (category == VideoSearchCategory.VIDEOS) SkeletonList(3, modifier) { alpha ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(columns.coerceAtLeast(1)) { VideoCardSkeleton(Modifier.weight(1f), alpha) }
        }
    } else SkeletonList(6, modifier, spacing = ListItemDefaults.SegmentedGap) { alpha ->
        PlaylistRowSkeleton(alpha = alpha)
    }
}

/** Nothing searched for yet and nothing to suggest. */
@Composable
internal fun VideoSearchIdle() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        KodaCat(CatMood.Sleeping)
        Text(
            stringResource(R.string.search_video_idle_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
