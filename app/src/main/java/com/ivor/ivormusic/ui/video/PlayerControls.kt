package com.ivor.ivormusic.ui.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.VideoCentreButtons
import com.ivor.ivormusic.ui.theme.onMediaScrim
import kotlinx.coroutines.launch

/** How dark the controls' own plates are, over a frame that can be any colour. */
internal const val PLAYER_PLATE_ALPHA = 0.64f

private val TRANSPORT_GAP = 4.dp

/** Height of a [PlayerButtonGroup]: Material's small button. */
private val GROUP_HEIGHT = 40.dp

/** One button in a [PlayerButtonGroup]: an icon, or [text] where the value is the label. */
internal class PlayerButton(
    val label: String,
    val icon: ImageVector? = null,
    val text: String? = null,
    /** On, and worth seeing at a glance. */
    val lit: Boolean = false,
    val onClick: () -> Unit,
)

/** One row of the player's menu. [checked] is null for a row that is not a switch. */
internal class PlayerMenuEntry(
    val label: String,
    val icon: ImageVector,
    val checked: Boolean? = null,
    val onClick: () -> Unit,
)

/**
 * Buttons that belong together: round on the outside, nearly square where they
 * meet, so a cluster reads as one thing instead of a handful of loose circles.
 * The corners under a finger round off, which lifts that button out of the row.
 *
 * A non-empty [menu] adds the overflow button at the end. [onMenuOpenChange]
 * lets the host hold the controls up while it is open: they hide on a timer,
 * and would take the menu away mid-read.
 */
@Composable
internal fun PlayerButtonGroup(
    buttons: List<PlayerButton>,
    modifier: Modifier = Modifier,
    menu: List<PlayerMenuEntry> = emptyList(),
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    if (buttons.isEmpty() && menu.isEmpty()) return
    var menuOpen by remember { mutableStateOf(false) }
    val openChanged by rememberUpdatedState(onMenuOpenChange)
    val setOpen = { open: Boolean ->
        menuOpen = open
        openChanged(open)
    }
    DisposableEffect(Unit) { onDispose { openChanged(false) } }

    val all = if (menu.isEmpty()) {
        buttons
    } else {
        buttons + PlayerButton(
            label = stringResource(R.string.cd_more_options),
            icon = Icons.Rounded.MoreVert,
            onClick = { setOpen(true) },
        )
    }
    Box(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            all.forEachIndexed { index, button ->
                PlayerGroupButton(button, first = index == 0, last = index == all.lastIndex)
            }
        }
        DropdownMenu(expanded = menuOpen && menu.isNotEmpty(), onDismissRequest = { setOpen(false) }) {
            menu.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.label) },
                    leadingIcon = { Icon(entry.icon, contentDescription = null) },
                    trailingIcon = if (entry.checked == true) {
                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        setOpen(false)
                        entry.onClick()
                    },
                    modifier = if (entry.checked != null) {
                        Modifier.semantics { selected = entry.checked }
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

@Composable
private fun PlayerGroupButton(button: PlayerButton, first: Boolean, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val container = if (button.lit) scheme.primaryContainer else scheme.scrim.copy(alpha = PLAYER_PLATE_ALPHA)
    val content = if (button.lit) scheme.onPrimaryContainer else scheme.onMediaScrim
    val start = if (first) GROUP_HEIGHT / 2 else 8.dp
    val end = if (last) GROUP_HEIGHT / 2 else 8.dp
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    val pressedShape = RoundedCornerShape(if (first && last) 12.dp else GROUP_HEIGHT / 2)
    // Drawn smaller than a finger: Compose still widens the touch area to 48dp,
    // but the layout must not, or the joined buttons drift apart.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        if (button.icon != null) {
            FilledIconButton(
                onClick = button.onClick,
                shapes = IconButtonDefaults.shapes(shape, pressedShape),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = content),
                modifier = Modifier.size(width = if (first && last) GROUP_HEIGHT else 44.dp, height = GROUP_HEIGHT),
            ) {
                Icon(button.icon, contentDescription = button.label, modifier = Modifier.size(20.dp))
            }
        } else {
            Button(
                onClick = button.onClick,
                shapes = ButtonDefaults.shapes(shape, pressedShape),
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .height(GROUP_HEIGHT)
                    .semantics { contentDescription = button.label },
            ) {
                Text(button.text.orEmpty(), maxLines = 1, softWrap = false)
            }
        }
    }
}

private enum class TransportPart { PREVIOUS, BACK, PLAY, FORWARD, NEXT }

/**
 * Play and pause with whatever the centre-button setting asks to put beside it,
 * as one joined shape. The part under a finger takes room from its neighbours,
 * so the row answers a touch without moving.
 *
 * A playlist in Skip mode still replaces the skips with previous and next, and
 * [showSkipInSkipMode] false (a vertical live stream) leaves play on its own. A
 * button with nowhere to go stays put and dims, so the row does not shuffle
 * under a finger.
 *
 * [tall] is the height asked for. Five parts on a narrow window come out
 * shorter, in proportion, rather than scrolling.
 */
@Composable
internal fun PlayerCentreTransport(
    centre: VideoCentreButtons,
    showSkipInSkipMode: Boolean,
    queueActive: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    skipSeconds: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    tall: Dp,
    modifier: Modifier = Modifier,
) {
    val showEnds = centre != VideoCentreButtons.SKIP || queueActive
    val showSkip = centre == VideoCentreButtons.BOTH ||
        (centre == VideoCentreButtons.SKIP && showSkipInSkipMode && !queueActive)
    val parts = buildList {
        if (showEnds) add(TransportPart.PREVIOUS)
        if (showSkip) add(TransportPart.BACK)
        add(TransportPart.PLAY)
        if (showSkip) add(TransportPart.FORWARD)
        if (showEnds) add(TransportPart.NEXT)
    }
    val sideShare = if (parts.size > 3) 0.8f else 1.05f
    val playShare = if (parts.size == 1) 1f else 1.5f

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val shares = sideShare * (parts.size - 1) + playShare
        val room = maxWidth - TRANSPORT_GAP * (parts.size - 1)
        val height = tall.coerceAtMost(room / shares).coerceAtLeast(0.dp)
        val sources = TransportPart.entries.map { remember(it) { MutableInteractionSource() } }

        // The group's own press: the button under a finger widens and its
        // neighbours give way. Five parts can be narrower than 48dp each, which
        // the group would otherwise answer by hiding the last ones.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) { ButtonGroup(
            overflowIndicator = {},
            horizontalArrangement = Arrangement.spacedBy(TRANSPORT_GAP),
            modifier = Modifier.size(height * shares + TRANSPORT_GAP * (parts.size - 1), height),
        ) {
            parts.forEachIndexed { index, part -> customItem({
                val source = sources[part.ordinal]
                val place = Modifier
                    .weight(if (part == TransportPart.PLAY) playShare else sideShare)
                    .fillMaxHeight()
                    .animateWidth(source)
                val start = index == 0
                val end = index == parts.lastIndex
                when (part) {
                    TransportPart.PLAY -> TransportPlay(
                        isPlaying, isBuffering, onPlayPause, height, source, place
                    )
                    TransportPart.BACK, TransportPart.FORWARD -> {
                        val forward = part == TransportPart.FORWARD
                        TransportSide(
                            onClick = if (forward) onSeekForward else onSeekBackward,
                            enabled = true,
                            height = height, modifier = place,
                            start = start, end = end, source = source,
                            // The arrow winds the way it goes, then springs back.
                            windTo = if (forward) 50f else -50f,
                        ) { turn ->
                            SkipStepIcon(
                                seconds = skipSeconds,
                                forward = forward,
                                modifier = turn.size((height * 0.4f).coerceAtLeast(24.dp)),
                            )
                        }
                    }
                    TransportPart.PREVIOUS, TransportPart.NEXT -> {
                        val next = part == TransportPart.NEXT
                        TransportSide(
                            onClick = if (next) onNext else onPrevious,
                            enabled = if (next) hasNext else hasPrevious,
                            height = height, modifier = place,
                            start = start, end = end, source = source,
                            windTo = 0f,
                        ) { turn ->
                            Icon(
                                if (next) Icons.Rounded.SkipNext else Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(
                                    if (next) R.string.cd_next else R.string.cd_previous
                                ),
                                modifier = turn.size((height * 0.4f).coerceAtLeast(24.dp)),
                            )
                        }
                    }
                }
            }) {} }
        } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TransportPlay(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onClick: () -> Unit,
    height: Dp,
    source: MutableInteractionSource,
    modifier: Modifier,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    // Fully round while paused, squarer while playing, tighter under the finger.
    val corner by animateDpAsState(
        if (isPlaying) height * 0.32f else height / 2,
        pressSpring(),
        label = "playCorner"
    )
    FilledIconButton(
        onClick = {
            haptics.performHapticFeedback(
                if (isPlaying) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn
            )
            onClick()
        },
        interactionSource = source,
        shapes = IconButtonDefaults.shapes(
            RoundedCornerShape(corner.coerceAtLeast(0.dp)), RoundedCornerShape(height * 0.2f)
        ),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = modifier,
    ) {
        Box(contentAlignment = Alignment.Center) {
            val iconSize = height * 0.5f
            if (isBuffering && !isPlaying) {
                LoadingIndicator(
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(iconSize),
                )
            } else {
                val morph: FiniteAnimationSpec<Float> = spring(stiffness = Spring.StiffnessMedium)
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (scaleIn(morph) + fadeIn(morph)) togetherWith (scaleOut(morph) + fadeOut(morph))
                    },
                    label = "playOrPause",
                ) { playing ->
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (playing) R.string.cd_pause else R.string.cd_play),
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportSide(
    onClick: () -> Unit,
    enabled: Boolean,
    height: Dp,
    modifier: Modifier,
    start: Boolean,
    end: Boolean,
    source: MutableInteractionSource,
    windTo: Float,
    icon: @Composable (Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val turn = remember { Animatable(0f) }
    val meeting = height * 0.16f
    val startCorner = if (start) height / 2 else meeting
    val endCorner = if (end) height / 2 else meeting
    val scheme = MaterialTheme.colorScheme
    FilledIconButton(
        onClick = {
            onClick()
            if (windTo != 0f) scope.launch {
                turn.snapTo(windTo)
                turn.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
            }
        },
        enabled = enabled,
        interactionSource = source,
        shapes = IconButtonDefaults.shapes(
            RoundedCornerShape(
                topStart = startCorner, bottomStart = startCorner, topEnd = endCorner, bottomEnd = endCorner
            ),
            RoundedCornerShape(height / 2),
        ),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = scheme.scrim.copy(alpha = PLAYER_PLATE_ALPHA),
            contentColor = scheme.onMediaScrim,
            disabledContainerColor = scheme.scrim.copy(alpha = 0.45f),
            disabledContentColor = scheme.onMediaScrim.copy(alpha = 0.35f),
        ),
        modifier = modifier,
    ) {
        icon(Modifier.graphicsLayer { rotationZ = turn.value })
    }
}

/**
 * How much of the controls to draw: all of them, or none while the timeline is
 * dragged, so the picture can be seen. Read it in a layer, not in composition.
 */
@Composable
internal fun rememberStepAside(scrubbing: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (scrubbing) 0f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
    label = "stepAside",
)

private fun pressSpring(): FiniteAnimationSpec<Dp> =
    spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)
