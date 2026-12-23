package com.ivor.ivormusic.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ExploreTopic

/**
 * Video Home's Explore row (#358): "For you" (the feed), then YouTube's
 * topics. Picking a topic shows its videos in place of the feed; "For you"
 * brings the feed back where it was.
 */
@Composable
internal fun ExploreTopicRow(
    selected: ExploreTopic?,
    onSelect: (ExploreTopic?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    val entries: List<ExploreTopic?> = remember { listOf(null) + ExploreTopic.entries }
    val rowState = rememberLazyListState()
    // A tab picked while half off the edge comes fully into view, with the
    // one before it still showing that there is more that way.
    LaunchedEffect(selected) {
        val index = entries.indexOf(selected)
        val info = rowState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        if (item == null || item.offset < 0 || item.offset + item.size > info.viewportEndOffset) {
            rowState.animateScrollToItem((index - 1).coerceAtLeast(0))
        }
    }
    LazyRow(
        state = rowState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(entries, key = { it?.name ?: "for_you" }) { topic ->
            val isSelected = topic == selected
            ToggleButton(
                checked = isSelected,
                onCheckedChange = {
                    if (!isSelected) {
                        haptics.tick()
                        onSelect(topic)
                    }
                },
                modifier = Modifier
                    .height(44.dp)
                    .semantics { role = Role.Tab },
                // The card tone at rest, so a tab reads as a button on the
                // tinted page without an outline round it.
                colors = ToggleButtonDefaults.colors(
                    containerColor = scheme.surfaceContainer,
                    contentColor = scheme.onSurfaceVariant,
                    checkedContainerColor = scheme.primary,
                    checkedContentColor = scheme.onPrimary,
                ),
                contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
            ) {
                Icon(topic.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(topic?.labelRes ?: R.string.explore_for_you),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The icon on a topic's tab; null is the feed. */
private val ExploreTopic?.icon: ImageVector
    get() = when (this) {
        null -> Icons.Rounded.AutoAwesome
        ExploreTopic.HYPE -> Icons.Rounded.Whatshot
        ExploreTopic.MUSIC -> Icons.Rounded.MusicNote
        ExploreTopic.GAMING -> Icons.Rounded.SportsEsports
        ExploreTopic.NEWS -> Icons.Rounded.Newspaper
        ExploreTopic.SPORTS -> Icons.Rounded.SportsSoccer
        ExploreTopic.LIVE -> Icons.Rounded.Sensors
        ExploreTopic.LEARNING -> Icons.Rounded.School
        ExploreTopic.FASHION -> Icons.Rounded.Checkroom
    }

/** A topic that is loading for the first time, or came back empty. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExploreTopicStatus(
    isLoading: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            LoadingIndicator(modifier = Modifier.size(48.dp), color = MaterialTheme.colorScheme.primary)
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.explore_failed),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                FilledTonalButton(onClick = onRetry) {
                    Text(stringResource(R.string.explore_retry))
                }
            }
        }
    }
}
