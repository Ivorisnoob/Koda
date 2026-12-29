package com.ivor.ivormusic.ui.video

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.VideoTimeSlot
import com.ivor.ivormusic.data.WatchedElsewhere
import com.ivor.ivormusic.ui.components.VideoThumbnail

/** One quiet row for a video left part way on YouTube, ready to go on from there. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WatchedElsewhereRow(
    left: WatchedElsewhere,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val minutes = ((left.secondsLeft + 59) / 60).toInt().coerceAtLeast(1)
    val timeLeft = if (minutes < 60) pluralStringResource(R.plurals.home_minutes_left, minutes, minutes)
    else stringResource(R.string.home_hours_left, minutes / 60, minutes % 60)
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            VideoThumbnail(
                video = left.video,
                modifier = Modifier.width(100.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_elsewhere),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = left.video.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = timeLeft,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.home_carry_on_hide))
            }
        }
    }
}

/** Time is what people are short of, so it is asked for before anything is offered. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TimePicker(selected: VideoTimeSlot, onSelect: (VideoTimeSlot) -> Unit, modifier: Modifier = Modifier) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            text = stringResource(R.string.home_how_long),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onBackground,
            modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VideoTimeSlot.entries.forEach { slot ->
                ToggleButton(
                    checked = slot == selected,
                    onCheckedChange = {
                        if (slot != selected) {
                            haptics.tick()
                            onSelect(slot)
                        }
                    },
                    modifier = Modifier.height(44.dp).semantics { role = Role.RadioButton },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = scheme.surfaceContainer,
                        contentColor = scheme.onSurfaceVariant,
                        checkedContainerColor = scheme.primary,
                        checkedContentColor = scheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                ) {
                    Text(
                        text = stringResource(
                            when (slot) {
                                VideoTimeSlot.ANY -> R.string.home_any_length
                                VideoTimeSlot.TEN_MINUTES -> R.string.home_ten_minutes
                                VideoTimeSlot.HALF_HOUR -> R.string.home_half_hour
                                VideoTimeSlot.EVENING -> R.string.home_evening
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
