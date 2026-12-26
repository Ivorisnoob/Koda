package com.ivor.ivormusic.ui.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay

/** How long the way back to the whole picture stays up. */
private const val RESET_ZOOM_VISIBLE_MS = 5_000L

/**
 * A small way back to the whole picture, up for five seconds each time the
 * video becomes zoomed on screen: a pinch, the settings switch, or fullscreen
 * opening on a video whose zoom was remembered.
 *
 * Outside the control-visibility gate like [ResumePlaybackChip], because a
 * remembered zoom arrives without being asked for in that moment.
 *
 * @param zoomed whether the picture is really filling the screen now, not only
 *   asked to: a zoom the crop limit refuses has nothing to reset.
 * @param suppressed hides the button without restarting its five seconds, for
 *   the screen lock.
 */
@Composable
internal fun ResetZoomButton(
    videoId: String,
    zoomed: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    suppressed: Boolean = false
) {
    val haptics = rememberKodaHaptics()
    var offered by remember(videoId) { mutableStateOf(false) }
    LaunchedEffect(videoId, zoomed) {
        offered = zoomed
        if (zoomed) {
            delay(RESET_ZOOM_VISIBLE_MS)
            offered = false
        }
    }

    AnimatedVisibility(
        visible = offered && zoomed && !suppressed,
        enter = fadeIn() + slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        ),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier
    ) {
        // The clickable Surface reserves a full touch target around the pill,
        // so it can be drawn this small and still be easy to hit.
        Surface(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.ToggleOff)
                onReset()
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            shadowElevation = 4.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ZoomOut,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.vpc_zoom_reset),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
