package com.ivor.ivormusic.ui.onboarding

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VisualizerPreferences
import com.ivor.ivormusic.util.HapticsLevel
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------- The player, alive ----------------

/** What makes the player move, on a small player that does each thing as it is switched on. */
@Composable
internal fun LivePage(settings: OnboardingSettings) {
    val context = LocalContext.current
    val visualizerPrefs = remember(context) { VisualizerPreferences(context) }
    val visualizer by visualizerPrefs.enabled.collectAsState()
    LivePlayer(
        moving = settings.movingCovers, bars = visualizer, waveform = settings.waveform, coverColors = settings.coverColors,
        modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TilePair {
            LiveTile(
                Icons.Rounded.PlayCircle, stringResource(R.string.ob_live_covers), stringResource(R.string.ob_live_covers_sub),
                settings.movingCovers, it, settings.onMovingCovers
            )
            LiveTile(
                Icons.Rounded.GraphicEq, stringResource(R.string.ob_live_bars), stringResource(R.string.ob_live_bars_sub),
                visualizer, it, visualizerPrefs::setEnabled
            )
        }
        TilePair {
            LiveTile(
                Icons.Rounded.Timeline, stringResource(R.string.ob_live_waveform), stringResource(R.string.ob_live_waveform_sub),
                settings.waveform, it, settings.onWaveform
            )
            LiveTile(
                Icons.Rounded.Palette, stringResource(R.string.ob_live_colors), stringResource(R.string.ob_live_colors_sub),
                settings.coverColors, it, settings.onCoverColors
            )
        }
    }
}

/** Two tiles side by side, as tall as the taller one. */
@Composable
private fun TilePair(content: @Composable (tile: Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        content(Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun LiveTile(icon: ImageVector, title: String, subtitle: String, on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    BigTile(
        on, { onChange(!on) }, modifier, isSwitch = true,
        padding = PaddingValues(horizontal = 12.dp, vertical = 18.dp), round = 40.dp
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp))
        Text(
            title, style = MaterialTheme.typography.titleMediumEmphasized, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)
        )
        Text(subtitle, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Seconds gone by while [running]. Stands still where animations are turned off in the phone's settings. */
@Composable
private fun rememberClock(running: Boolean): FloatState {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        var last = 0L
        while (true) withInfiniteAnimationFrameMillis { now ->
            if (last != 0L) time.floatValue += (now - last) / 1000f
            last = now
        }
    }
    return time
}

/** Only for looks: the tiles under it say the same in words. */
@Composable
private fun LivePlayer(moving: Boolean, bars: Boolean, waveform: Boolean, coverColors: Boolean, modifier: Modifier) {
    val tone = LocalTone.current
    val motion = MaterialTheme.motionScheme
    val card by animateColorAsState(if (coverColors) tone.popSoft else cardColor, motion.defaultEffectsSpec(), label = "liveCard")
    val ink by animateColorAsState(
        if (coverColors) tone.onPopSoft else MaterialTheme.colorScheme.onSurface, motion.defaultEffectsSpec(), label = "liveInk"
    )
    val accent by animateColorAsState(if (coverColors) tone.pop else tone.main, motion.defaultEffectsSpec(), label = "liveAccent")
    val onAccent = if (coverColors) tone.onPop else tone.onMain
    // The song plays on whatever is switched on; the cover has a clock of its own, to stop where it is.
    val song = rememberClock(true)
    val cover = rememberClock(moving)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp)).background(card).padding(16.dp).clearAndSetSemantics { }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveCover(cover, 124.dp)
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth(0.85f).height(16.dp).background(ink, CircleShape))
                Box(Modifier.padding(top = 10.dp).fillMaxWidth(0.55f).height(10.dp).background(ink.copy(alpha = 0.45f), CircleShape))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 14.dp)
                ) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
                    Box(Modifier.size(52.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(accent), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, tint = onAccent, modifier = Modifier.size(28.dp))
                    }
                    Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
                }
            }
        }
        AnimatedVisibility(visible = bars) { LiveBars(song, accent) }
        LiveSeekBar(song, waveform, played = accent, rest = ink.copy(alpha = 0.25f))
    }
}

/** A made-up album cover: a sun and a moon, which go round while the cover moves. */
@Composable
private fun LiveCover(clock: FloatState, size: Dp) {
    val tone = LocalTone.current
    Box(Modifier.size(size).clip(RoundedCornerShape(24.dp)).background(tone.pop), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize(0.78f).graphicsLayer {
                rotationZ = clock.floatValue * 28f
                val breath = 1f + 0.08f * sin(clock.floatValue * 1.8f)
                scaleX = breath
                scaleY = breath
            }.clip(MaterialShapes.Sunny.toShape()).background(tone.popSoft)
        )
        Box(
            Modifier.fillMaxSize(0.3f).graphicsLayer {
                val angle = clock.floatValue * 0.9f - 0.8f
                translationX = cos(angle) * size.toPx() * 0.3f
                translationY = sin(angle) * size.toPx() * 0.3f
            }.background(tone.main, CircleShape)
        )
    }
}

@Composable
private fun LiveBars(clock: FloatState, color: Color) {
    Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(52.dp)) {
        val step = size.width / BARS
        val width = step * 0.56f
        repeat(BARS) { index ->
            // Two beats that never quite meet, so it doesn't look like a loop.
            val level = 0.18f + 0.82f *
                (sin(clock.floatValue * (4f + index % 5) + index * 1.3f) * sin(clock.floatValue * 2.3f + index * 0.5f + 1f)).absoluteValue
            val tall = size.height * level
            drawRoundRect(
                color, Offset(index * step + (step - width) / 2, size.height - tall), Size(width, tall), CornerRadius(width / 2)
            )
        }
    }
}

@Composable
private fun LiveSeekBar(clock: FloatState, waveform: Boolean, played: Color, rest: Color) {
    val shape = remember { List(WAVES) { 0.2f + 0.8f * (sin(it * 0.55f) * cos(it * 1.9f + 0.4f)).absoluteValue } }
    // The line grows into the waveform, and back.
    val open = remember { Animatable(if (waveform) 1f else 0f) }
    LaunchedEffect(waveform) { open.animateTo(if (waveform) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 260f)) }
    Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(32.dp)) {
        val step = size.width / WAVES
        val thin = 6.dp.toPx()
        val at = (0.3f + clock.floatValue / 30f) % 1f
        repeat(WAVES) { index ->
            val tall = (thin + (size.height * shape[index] - thin) * open.value).coerceIn(thin * 0.6f, size.height)
            // Closed, the pieces touch and read as one line.
            val width = step * (1.05f - 0.4f * open.value.coerceIn(0f, 1f))
            drawRoundRect(
                if ((index + 0.5f) / WAVES < at) played else rest,
                Offset(index * step + (step - width) / 2, (size.height - tall) / 2), Size(width, tall),
                CornerRadius(width / 2 * open.value.coerceIn(0f, 1f))
            )
        }
        drawCircle(played, 8.dp.toPx() * (1f - 0.4f * open.value.coerceIn(0f, 1f)), Offset(size.width * at, size.height / 2))
    }
}

private const val BARS = 28
private const val WAVES = 40

// ---------------- The little things ----------------

/** Small habits of the app, each tried out here: a buzz to feel, a song to swipe. */
@Composable
internal fun FeelPage(settings: OnboardingSettings) {
    val haptics = rememberKodaHaptics()
    // Felt as it is picked, once the new strength is in place.
    var picked by remember { mutableStateOf(false) }
    LaunchedEffect(settings.haptics) {
        if (!picked) return@LaunchedEffect
        repeat(3) {
            delay(110)
            haptics.tick()
        }
    }
    Heading(stringResource(R.string.sp_haptics), null)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().selectableGroup()) {
        listOf(
            HapticsLevel.OFF to R.string.haptic_level_off, HapticsLevel.SUBTLE to R.string.haptic_level_subtle,
            HapticsLevel.BALANCED to R.string.haptic_level_balanced, HapticsLevel.EXPRESSIVE to R.string.haptic_level_rich
        ).forEach { (level, label) ->
            val chosen = HapticsLevel.fromPref(settings.haptics) == level
            BigTile(
                chosen,
                {
                    picked = true
                    settings.onHaptics(HapticsLevel.toPref(level))
                },
                Modifier.weight(1f), padding = PaddingValues(horizontal = 2.dp, vertical = 18.dp), round = 32.dp, square = 18.dp
            ) {
                Rings(level.ordinal)
                Text(
                    stringResource(label), style = MaterialTheme.typography.labelLargeEmphasized, textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
    Heading(stringResource(R.string.sp_playlist_swipe), null)
    SwipeSong(settings.swipe, settings.swipeRight, settings.swipeLeft)
    JoinedRows(Modifier.padding(top = 8.dp)) {
        SwitchRow(
            Icons.Rounded.SwapHoriz, stringResource(R.string.ob_swipe), stringResource(R.string.ob_swipe_sub), settings.swipe, settings.onSwipe
        )
        if (settings.swipe) Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.sp_playlist_swipe_right), style = MaterialTheme.typography.titleMediumEmphasized)
            Choices(RightActions.map { swipeLabel(it) }, RightActions.indexOf(settings.swipeRight), onCard = true) {
                settings.onSwipeRight(RightActions[it])
            }
        }
    }
    // Of no use without Discord's own app, which is what shows it.
    val context = LocalContext.current
    val hasDiscord = remember { runCatching { context.packageManager.getPackageInfo("com.discord", 0) }.isSuccess }
    if (hasDiscord) JoinedRows(Modifier.padding(top = 12.dp)) {
        SwitchRow(
            Icons.Rounded.Public, stringResource(R.string.sp_discord_presence), stringResource(R.string.st_discord_sub),
            settings.discord, settings.onDiscord
        )
    }
}

/** A dot with a ring for each step of strength. */
@Composable
private fun Rings(count: Int) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(44.dp)) {
        drawCircle(color, 5.dp.toPx())
        repeat(count) { ring ->
            val radius = (10 + ring * 5).dp.toPx()
            val box = Size(radius * 2, radius * 2)
            val corner = Offset(center.x - radius, center.y - radius)
            // Open at the top and bottom, like something buzzing.
            listOf(-40f, 140f).forEach { drawArc(color, it, 80f, false, corner, box, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)) }
        }
    }
}

private val RightActions = listOf(
    ThemePreferences.PLAYLIST_SWIPE_ACTION_PLAY, ThemePreferences.PLAYLIST_SWIPE_ACTION_QUEUE, ThemePreferences.PLAYLIST_SWIPE_ACTION_OPTIONS
)

@Composable
private fun swipeLabel(action: String): String = stringResource(
    when (action) {
        ThemePreferences.PLAYLIST_SWIPE_ACTION_PLAY -> R.string.swipe_action_play
        ThemePreferences.PLAYLIST_SWIPE_ACTION_QUEUE -> R.string.swipe_action_queue
        ThemePreferences.PLAYLIST_SWIPE_ACTION_REMOVE -> R.string.swipe_action_remove
        ThemePreferences.PLAYLIST_SWIPE_ACTION_OPTIONS -> R.string.swipe_action_options
        else -> R.string.swipe_action_off
    }
)

/** A song to try the swipes on. It leans over once by itself, to show that it can be, and always comes back. */
@Composable
private fun SwipeSong(enabled: Boolean, right: String, left: String) {
    val tone = LocalTone.current
    val haptics = rememberKodaHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val far = with(density) { 132.dp.toPx() }
    val enough = with(density) { 84.dp.toPx() }
    val drag = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    val back = spring<Float>(dampingRatio = 0.5f, stiffness = 320f)
    LaunchedEffect(enabled, right) {
        if (!enabled || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        delay(500)
        drag.animateTo(far * 0.7f, spring(dampingRatio = 0.8f, stiffness = 220f))
        drag.animateTo(0f, back)
    }
    val toRight by remember { derivedStateOf { drag.value >= 0f } }
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().height(80.dp).clip(shape).background(if (toRight) tone.pop else tone.main).clearAndSetSemantics { }
    ) {
        Text(
            swipeLabel(if (toRight) right else left), color = if (toRight) tone.onPop else tone.onMain,
            style = MaterialTheme.typography.titleMediumEmphasized, fontWeight = FontWeight.Black,
            modifier = Modifier.align(if (toRight) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 24.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .offset { IntOffset(drag.value.roundToInt(), 0) }
                .fillMaxSize()
                .clip(shape)
                .background(cardColor)
                .draggable(
                    rememberDraggableState { by ->
                        val to = (drag.value + by).coerceIn(-far, far)
                        if (!armed && to.absoluteValue >= enough) haptics.threshold()
                        armed = to.absoluteValue >= enough
                        scope.launch { drag.snapTo(to) }
                    },
                    Orientation.Horizontal, enabled = enabled,
                    reverseDirection = LocalLayoutDirection.current == LayoutDirection.Rtl,
                    onDragStopped = {
                        if (armed) haptics.confirm()
                        armed = false
                        scope.launch { drag.animateTo(0f, back) }
                    }
                )
                .padding(horizontal = 14.dp)
        ) {
            Box(Modifier.size(52.dp).background(tone.popSoft, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = tone.onPopSoft)
            }
            Text(
                stringResource(R.string.ob_swipe_me), color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMediumEmphasized, fontWeight = FontWeight.Black
            )
        }
    }
}
