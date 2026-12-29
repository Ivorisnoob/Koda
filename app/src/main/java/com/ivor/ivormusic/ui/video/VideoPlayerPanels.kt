package com.ivor.ivormusic.ui.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.VideoChapter
import com.ivor.ivormusic.ui.components.segmentedColorsOver
import kotlinx.coroutines.delay

/**
 * The panel beside the video in fullscreen: playback settings and chapters.
 *
 * It does not dim the picture, which is what a quality, a zoom or a chapter is
 * judged on. A tap anywhere off the panel closes it.
 */
@Composable
internal fun PlayerSidePanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        if (visible) Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
        )
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(),
            exit = slideOutHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(),
        ) {
            Surface(
                modifier = Modifier
                    .imePadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                    .padding(12.dp)
                    .fillMaxHeight()
                    .width(360.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(content = content)
            }
        }
    }
}

/** The title line of a panel or sheet: back on an inner page, close on a panel. */
@Composable
internal fun PlayerPanelBar(
    title: String,
    onBack: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    /** Takes the title's place: beside a keyboard on a sideways phone, a line of its own would leave no list. */
    search: (@Composable () -> Unit)? = null,
) {
    TopAppBar(
        title = { if (search != null) search() else Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
        },
        actions = {
            if (onClose != null) FilledTonalIconButton(
                onClick = onClose,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
            }
        },
        expandedHeight = 64.dp,
        windowInsets = WindowInsets(0),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
    )
}

/** The inside of a panel page, clear of the panel's edges. */
internal val PanelPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)

/**
 * The video's chapters. Opens with the one playing in view, a row of what came
 * before it above, and shows how far through it the video is.
 */
@Composable
internal fun ChapterList(
    chapters: List<VideoChapter>,
    positionMs: Long,
    durationMs: Long,
    onChapterClick: (VideoChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = currentChapterIndex(chapters, positionMs)
    LazyColumn(
        state = rememberLazyListState(initialFirstVisibleItemIndex = (active - 1).coerceAtLeast(0)),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PanelPadding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        itemsIndexed(chapters) { index, chapter ->
            val playing = index == active
            SegmentedListItem(
                selected = playing,
                onClick = { onChapterClick(chapter) },
                shapes = ListItemDefaults.segmentedShapes(index, chapters.size),
                colors = segmentedColorsOver(MaterialTheme.colorScheme.surfaceContainer),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                leadingContent = chapter.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    {
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(80.dp)
                                .aspectRatio(16f / 9f)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                    }
                },
                trailingContent = if (playing) {
                    { Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_now_playing)) }
                } else {
                    null
                },
                supportingContent = {
                    Column {
                        Text(formatChapterTime(chapter.startMs))
                        val end = chapters.getOrNull(index + 1)?.startMs ?: durationMs
                        if (playing && end > chapter.startMs) {
                            val done = (positionMs - chapter.startMs).toFloat() / (end - chapter.startMs)
                            LinearProgressIndicator(
                                progress = { done.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            )
                        }
                    }
                },
            ) {
                Text(
                    chapter.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One option out of several on a settings page: a quality, a language, an audio track. */
@Composable
internal fun SettingsChoice(
    title: String,
    selected: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    detail: String? = null,
) {
    SegmentedListItem(
        selected = selected,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedColorsOver(MaterialTheme.colorScheme.surfaceContainer),
        supportingContent = detail?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        trailingContent = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null) }
        } else {
            null
        },
    ) {
        Text(title)
    }
}

/** One tile on the first page of the playback settings. */
internal class SettingsTile(
    val icon: ImageVector,
    val label: String,
    /** What it is set to; null for a switch or a shortcut, whose label is enough. */
    val value: String? = null,
    /** Set to something out of the ordinary, so worth seeing at a glance. */
    val lit: Boolean = false,
    /** A switch flips here; null opens something. */
    val checked: Boolean? = null,
    val busy: Boolean = false,
    /** Read instead of the label where it says more. */
    val spoken: String? = null,
    val onClick: () -> Unit,
)

/** Two tiles to a row; one left without a neighbour takes the whole row. */
@Composable
internal fun SettingsTiles(tiles: List<SettingsTile>) {
    if (tiles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
                row.forEach { tile -> SettingsTileButton(tile, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun SettingsTileButton(tile: SettingsTile, modifier: Modifier) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    val rest = RoundedCornerShape(24.dp)
    val pressed = RoundedCornerShape(12.dp)
    val place = modifier.heightIn(min = 52.dp).then(
        if (tile.spoken != null) Modifier.semantics { contentDescription = tile.spoken } else Modifier
    )
    val padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    val body: @Composable RowScope.() -> Unit = { TileBody(tile) }
    when {
        tile.checked != null -> ToggleButton(
            checked = tile.checked,
            onCheckedChange = {
                haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                tile.onClick()
            },
            modifier = place,
            shapes = ToggleButtonShapes(shape = rest, pressedShape = pressed, checkedShape = RoundedCornerShape(16.dp)),
            colors = ToggleButtonDefaults.colors(
                containerColor = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurface,
            ),
            contentPadding = padding,
            content = body,
        )
        tile.value != null -> Button(
            onClick = tile.onClick,
            modifier = place,
            shapes = ButtonDefaults.shapes(shape = rest, pressedShape = pressed),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (tile.lit) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                contentColor = if (tile.lit) scheme.onSecondaryContainer else scheme.onSurface,
            ),
            contentPadding = padding,
            content = body,
        )
        else -> OutlinedButton(
            onClick = tile.onClick,
            modifier = place,
            shapes = ButtonDefaults.shapes(shape = rest, pressedShape = pressed),
            contentPadding = padding,
            content = body,
        )
    }
}

@Composable
private fun RowScope.TileBody(tile: SettingsTile) {
    if (tile.busy) {
        LoadingIndicator(color = LocalContentColor.current, modifier = Modifier.size(20.dp))
    } else {
        Icon(tile.icon, contentDescription = null, modifier = Modifier.size(20.dp))
    }
    Spacer(Modifier.width(10.dp))
    Column(Modifier.weight(1f)) {
        Text(
            tile.label,
            style = if (tile.value == null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            maxLines = if (tile.value == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (tile.value != null) Text(
            tile.value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val SLEEP_MINUTES = listOf(5, 10, 15, 30, 45, 60)

/**
 * The sleep timer: how long is left on top, what to set it to underneath. The
 * choices stay while it runs, so changing it does not mean turning it off first.
 */
@Composable
internal fun SleepTimerPage(
    endsAt: Long?,
    endOfVideo: Boolean,
    onMinutes: (Int) -> Unit,
    onEndOfVideo: () -> Unit,
    onOff: () -> Unit,
) {
    // Against the wall clock, so it stays true across a screen-off stretch.
    val remainingMs by produceState((endsAt ?: 0L) - System.currentTimeMillis(), endsAt) {
        while (endsAt != null) {
            value = (endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
            delay(1_000)
        }
    }
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    endOfVideo -> stringResource(R.string.sleep_timer_status_video)
                    endsAt != null -> formatChapterTime(remainingMs.coerceAtLeast(0L))
                    else -> stringResource(R.string.vpc_off)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = if (endOfVideo || endsAt != null) scheme.primary else scheme.onSurface,
            )
            Text(
                stringResource(
                    if (endOfVideo) R.string.sleep_timer_detail_video else R.string.sleep_timer_detail_duration_video
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        if (endOfVideo || endsAt != null) FilledTonalButton(onClick = onOff, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(R.string.sleep_timer_turn_off))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SLEEP_MINUTES.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { minutes ->
                    Button(
                        onClick = { onMinutes(minutes) },
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.surfaceContainerHighest,
                            contentColor = scheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.minutes_short, minutes), maxLines = 1)
                    }
                }
            }
        }
        ToggleButton(
            checked = endOfVideo,
            onCheckedChange = { if (it) onEndOfVideo() else onOff() },
            colors = ToggleButtonDefaults.colors(
                containerColor = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurface,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.sleep_timer_end_of_video))
        }
    }
}
