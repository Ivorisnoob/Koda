package com.ivor.ivormusic.ui.video

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.theme.onMediaScrim

/** Below this the frame is the watch page's, with the related list right under it. */
private val ROOMY_ENDING_HEIGHT = 300.dp

/**
 * What a finished video shows, over its last frame.
 *
 * With something lined up and [VideoEnding.countdown] running, that video and
 * the seconds left, with a way to stop it. Otherwise Watch again, and on a
 * frame with room for them, a few videos to go on with.
 *
 * It belongs inside [PlayerGestureSurface]: a pull down still minimizes and a
 * tap on the empty part still reaches the host. [locked] draws the countdown
 * without its buttons, since a locked screen answers nothing.
 */
@Composable
internal fun VideoEndingOverlay(
    ending: VideoEnding,
    next: VideoItem?,
    suggestions: List<VideoItem>,
    locked: Boolean,
    onBack: () -> Unit,
    onPlayNext: () -> Unit,
    onCancel: () -> Unit,
    onWatchAgain: () -> Unit,
    onSuggestion: (Int) -> Unit,
) {
    val countdown = ending.countdown?.takeIf { next != null }
    if (locked && countdown == null) return
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.78f))
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        val roomy = maxHeight >= ROOMY_ENDING_HEIGHT
        val wide = maxWidth >= 560.dp
        val back: @Composable () -> Unit = {
            if (!locked) PlayerButtonGroup(
                listOf(
                    PlayerButton(
                        label = stringResource(R.string.cd_back),
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = onBack,
                    )
                )
            )
        }
        if (!roomy) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    back()
                    if (countdown != null) CountdownText(countdown) else FinishedText()
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (countdown != null && next != null) {
                        UpNextRow(next, Modifier.fillMaxWidth(), pictureShare = 0.3f)
                    }
                }
                if (countdown != null) {
                    CountdownBar(countdown)
                    Spacer(Modifier.size(8.dp))
                    if (!locked) CountdownButtons(onCancel, onPlayNext)
                } else {
                    FinishedButtons(next != null, onWatchAgain, onPlayNext)
                }
            }
        } else {
            val scroll = rememberScrollState()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    // Only takes the drag when there is something to scroll to
                    // (a very large font): the pulls belong to the player.
                    .verticalScroll(
                        scroll,
                        enabled = scroll.canScrollForward || scroll.canScrollBackward,
                    )
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.widthIn(max = if (countdown != null) 480.dp else 640.dp),
                ) {
                    if (countdown != null && next != null) {
                        CountdownText(countdown)
                        UpNextRow(next, Modifier.fillMaxWidth(), pictureShare = 0.42f)
                        CountdownBar(countdown)
                        if (!locked) CountdownButtons(onCancel, onPlayNext)
                    } else {
                        // Clear of Back, which shares this corner.
                        Row(Modifier.padding(start = 64.dp)) { FinishedText() }
                        FinishedButtons(next != null, onWatchAgain, onPlayNext)
                        Suggestions(suggestions, wide, onSuggestion)
                    }
                }
            }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { back() }
        }
    }
}

@Composable
private fun CountdownText(countdown: VideoEnding.Countdown) {
    // Whole seconds, so this recomposes once a second and not every frame.
    val seconds by produceState(countdown.secondsLeft(SystemClock.elapsedRealtime()), countdown) {
        while (value > 0) {
            withFrameMillis { value = countdown.secondsLeft(SystemClock.elapsedRealtime()) }
        }
    }
    Text(
        text = stringResource(R.string.vp_next_in, seconds),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onMediaScrim,
        // The row below is what gets announced; a number read out every second
        // would talk over it.
        modifier = Modifier.clearAndSetSemantics { },
    )
}

@Composable
private fun FinishedText() {
    Text(
        text = stringResource(R.string.vp_finished),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onMediaScrim,
    )
}

@Composable
private fun CountdownBar(countdown: VideoEnding.Countdown) {
    val left = produceState(countdown.fractionLeft(SystemClock.elapsedRealtime()), countdown) {
        while (value > 0f) {
            withFrameMillis { value = countdown.fractionLeft(SystemClock.elapsedRealtime()) }
        }
    }
    LinearProgressIndicator(
        progress = { left.value },
        color = MaterialTheme.colorScheme.primaryContainer,
        trackColor = MaterialTheme.colorScheme.onMediaScrim.copy(alpha = 0.24f),
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
    )
}

@Composable
private fun UpNextRow(video: VideoItem, modifier: Modifier, pictureShare: Float) {
    val spoken = stringResource(R.string.vp_up_next_spoken, video.title)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            contentDescription = spoken
        },
    ) {
        VideoThumbnail(
            video = video,
            showProgress = false,
            modifier = Modifier
                .weight(pictureShare)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp)),
        )
        Column(Modifier.weight(1f - pictureShare)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onMediaScrim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (video.channelName.isNotBlank()) Text(
                text = video.channelName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onMediaScrim.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CountdownButtons(onCancel: () -> Unit, onPlayNow: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        EndingButton(stringResource(R.string.action_cancel), null, false, onCancel, Modifier.weight(1f))
        EndingButton(
            stringResource(R.string.vp_play_now), Icons.Rounded.PlayArrow, true, onPlayNow, Modifier.weight(1f)
        )
    }
}

@Composable
private fun FinishedButtons(hasNext: Boolean, onWatchAgain: () -> Unit, onPlayNext: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        EndingButton(
            stringResource(R.string.vp_watch_again), Icons.Rounded.Replay, true, onWatchAgain, Modifier.weight(1f)
        )
        if (hasNext) EndingButton(
            stringResource(R.string.vp_next_video), Icons.Rounded.SkipNext, false, onPlayNext, Modifier.weight(1f)
        )
    }
}

@Composable
private fun EndingButton(
    text: String,
    icon: ImageVector?,
    main: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (main) scheme.primaryContainer else scheme.onMediaScrim.copy(alpha = 0.18f),
            contentColor = if (main) scheme.onPrimaryContainer else scheme.onMediaScrim,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Side by side where there is width, one under another on an upright screen. */
@Composable
private fun Suggestions(videos: List<VideoItem>, wide: Boolean, onSelect: (Int) -> Unit) {
    if (videos.isEmpty()) return
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            videos.forEachIndexed { index, video ->
                Surface(
                    onClick = { onSelect(index) },
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onMediaScrim,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoThumbnail(
                            video = video,
                            showProgress = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            // One or two keep their size instead of stretching across.
            repeat((3 - videos.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            videos.forEachIndexed { index, video ->
                Surface(
                    onClick = { onSelect(index) },
                    color = MaterialTheme.colorScheme.onMediaScrim.copy(alpha = 0.1f),
                    contentColor = MaterialTheme.colorScheme.onMediaScrim,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    ) {
                        VideoThumbnail(
                            video = video,
                            showProgress = false,
                            modifier = Modifier
                                .width(112.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
