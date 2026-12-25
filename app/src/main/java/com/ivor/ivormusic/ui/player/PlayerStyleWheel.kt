package com.ivor.ivormusic.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayerStyle
import kotlin.math.roundToInt

/*
 * The style picker: hold the artwork in any player style and a card of
 * miniatures springs out of the finger, over the live player blurred beneath.
 *
 * Two ways to pick, as one gesture or two:
 * - Keep holding, slide onto a style and let go.
 * - Let go without moving, and tap one.
 *
 * What is under the finger is what is picked. This was once a ring round the
 * middle of the window that read the direction of the drag, so a hold anywhere
 * but the middle aimed at things the finger was nowhere near [scar December
 * 2026]. The card opens with the current style under the finger where the
 * window allows, so the first small movement never changes anything.
 */

/**
 * Bridges the artwork's hold gesture into the picker: where the finger is, in
 * the window's own coordinates, for as long as it is down.
 */
class PlayerStyleWheelController {
    var isOpen by mutableStateOf(false)
        private set
    var isHolding by mutableStateOf(false)
        private set

    /** Where the hold began, which is where the card opens. */
    var anchor by mutableStateOf(Offset.Zero)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set

    /** Counts hold releases, so the picker can commit what was aimed at. */
    var releaseTick by mutableIntStateOf(0)
        private set

    fun openFromHold(at: Offset) {
        anchor = at
        finger = at
        isOpen = true
        isHolding = true
    }

    fun moveTo(position: Offset) {
        if (isHolding) finger = position
    }

    fun releaseHold() {
        if (!isHolding) return
        isHolding = false
        releaseTick++
    }

    /** A touch the song title on the cover has taken: see [songTitleHold]. */
    internal var claimedPointer: androidx.compose.ui.input.pointer.PointerId? = null

    fun dismiss() {
        isOpen = false
        isHolding = false
    }
}

@Composable
fun rememberPlayerStyleWheelController(): PlayerStyleWheelController =
    remember { PlayerStyleWheelController() }

/**
 * Provided by ExpandablePlayer around the active style content so any
 * artwork can host the hold gesture without per-style plumbing. Null when
 * no picker is available (previews, standalone usage).
 */
val LocalPlayerStyleWheelController =
    staticCompositionLocalOf<PlayerStyleWheelController?> { null }

/**
 * Hold gesture for artwork: a long press opens the picker and, while the
 * finger stays down, reports where it is. Consumes everything after the long
 * press (including the up) so sibling tap and drag detectors on the same
 * artwork stay quiet. A no-op when no controller is provided.
 */
fun Modifier.styleWheelHold(controller: PlayerStyleWheelController?): Modifier {
    if (controller == null) return this
    return composed {
        // A plain holder: read when the finger moves, never drawn from.
        val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
        fun inWindow(local: Offset): Offset? =
            coordinates[0]?.takeIf { it.isAttached }?.localToWindow(local)

        onGloballyPositioned { coordinates[0] = it }.pointerInput(controller) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (controller.claimedPointer == down.id) return@awaitEachGesture
                val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                controller.openFromHold(inWindow(longPress.position) ?: return@awaitEachGesture)
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == longPress.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            change.consume()
                            break
                        }
                        if (change.positionChanged()) {
                            inWindow(change.position)?.let(controller::moveTo)
                            change.consume()
                        }
                    }
                } finally {
                    // Also when the gesture is taken away, or the picker would
                    // wait for a finger that has gone.
                    controller.releaseHold()
                }
            }
        }
    }
}

/**
 * Where everything in the card sits, in pixels from the card's own corner.
 * The tiles are placed from the same rectangles the finger is tested against,
 * so what is drawn under it and what is picked cannot disagree.
 */
internal class StylePickerLayout(val size: Size, val tiles: List<Rect>) {
    /** The tile under [point], with the gaps shared out between neighbours. */
    fun tileAt(point: Offset, slack: Float): Int? =
        tiles.indexOfFirst { it.inflate(slack).contains(point) }.takeIf { it >= 0 }

    /** The card's corner that puts tile [index] under [finger], kept inside [window]. */
    fun originFor(index: Int, finger: Offset, window: Size): Offset {
        val wanted = finger - (tiles.getOrNull(index)?.center ?: size.let { Offset(it.width / 2, it.height / 2) })
        return Offset(
            wanted.x.coerceIn(0f, (window.width - size.width).coerceAtLeast(0f)),
            wanted.y.coerceIn(0f, (window.height - size.height).coerceAtLeast(0f))
        )
    }
}

/**
 * Two rows of five where there is width for it, three to a row on a phone. A
 * tile left over there takes the whole last row, half as tall. Tiles shrink
 * before the card outgrows the window.
 */
internal fun stylePickerLayout(count: Int, window: Size, unit: Float): StylePickerLayout {
    val pad = 14f * unit
    val gap = 8f * unit
    val header = 60f * unit
    val columns = if (window.width >= 560f * unit) 5 else 3
    val rows = (count + columns - 1) / columns
    val lone = rows > 1 && count % columns == 1
    val tileWidth = ((window.width - 2 * pad - (columns - 1) * gap) / columns).coerceAtMost(124f * unit)
    val rowUnits = if (lone) rows - 0.5f else rows.toFloat()
    val tileHeight = ((window.height - header - pad - (rows - 1) * gap) / rowUnits)
        .coerceAtMost(tileWidth * 1.12f)
    val width = columns * tileWidth + (columns - 1) * gap
    val tiles = List(count) { index ->
        val row = index / columns
        val top = header + row * (tileHeight + gap)
        if (lone && row == rows - 1) {
            Rect(pad, top, pad + width, top + tileHeight / 2)
        } else {
            // A short last row sits in the middle.
            val inRow = minOf(columns, count - row * columns)
            val start = pad + (width - (inRow * tileWidth + (inRow - 1) * gap)) / 2
            val left = start + (index % columns) * (tileWidth + gap)
            Rect(left, top, left + tileWidth, top + tileHeight)
        }
    }
    return StylePickerLayout(Size(width + 2 * pad, (tiles.maxOfOrNull { it.bottom } ?: header) + pad), tiles)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerStyleWheel(
    currentStyle: PlayerStyle,
    controller: PlayerStyleWheelController,
    onStyleSelected: (PlayerStyle) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = true) { onDismiss() }
    val styles = playerStyleCatalog
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Over the blurred player, and first, so a touch on a tile never
        // reaches it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.scrim.copy(alpha = 0.32f))
                .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) }
        )

        var area by remember { mutableStateOf<LayoutCoordinates?>(null) }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
                .onGloballyPositioned { area = it }
        ) {
            val window = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val layout = remember(window, density.density) {
                stylePickerLayout(styles.size, window, density.density)
            }
            fun local(point: Offset): Offset? = area?.takeIf { it.isAttached }?.windowToLocal(point)

            // Where the finger was when it opened, not where it is: the card
            // holds still while the finger crosses it.
            val anchor = local(controller.anchor) ?: return@BoxWithConstraints
            val startIndex = remember { styles.indexOfFirst { it.style == currentStyle } }
            val origin = layout.originFor(startIndex, anchor, window)

            // Until the finger has moved nothing is aimed at, so letting go
            // straight after the hold leaves the card open to tap.
            val slop = with(density) { 14.dp.toPx() }
            var moved by remember { mutableStateOf(false) }
            if (!moved && (controller.finger - controller.anchor).getDistance() > slop) moved = true
            val aimed = if (moved && controller.isHolding) {
                local(controller.finger)?.let { layout.tileAt(it - origin, slack = 4f * density.density) }
            } else {
                null
            }
            // The release clears isHolding, and with it the aim, before anything
            // can act on it, so what it was is kept a moment longer.
            val lastAimed = remember { mutableStateOf<Int?>(null) }
            if (controller.isHolding) lastAimed.value = aimed

            LaunchedEffect(aimed) {
                if (aimed != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }

            val pick by rememberUpdatedState<(PlayerStyle) -> Unit> { style ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                if (style != currentStyle) onStyleSelected(style)
                onDismiss()
            }
            val openedAt = remember { controller.releaseTick }
            LaunchedEffect(controller.releaseTick) {
                if (controller.releaseTick != openedAt) {
                    lastAimed.value?.let { pick(styles[it].style) }
                }
            }

            val bloom = remember { Animatable(0f) }
            val bloomSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
            LaunchedEffect(Unit) { bloom.animateTo(1f, bloomSpec) }

            Surface(
                shape = RoundedCornerShape(32.dp),
                color = scheme.surfaceContainer,
                contentColor = scheme.onSurface,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                    .size(with(density) { layout.size.width.toDp() }, with(density) { layout.size.height.toDp() })
                    .graphicsLayer {
                        // Out of the finger, wherever on the card that is.
                        transformOrigin = TransformOrigin(
                            ((anchor.x - origin.x) / layout.size.width).coerceIn(0f, 1f),
                            ((anchor.y - origin.y) / layout.size.height).coerceIn(0f, 1f)
                        )
                        val scale = 0.6f + 0.4f * bloom.value
                        scaleX = scale
                        scaleY = scale
                        alpha = (bloom.value * 2f).coerceIn(0f, 1f)
                    }
                    // A touch between two tiles is not a touch outside the card.
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
                Box(Modifier.fillMaxSize()) {
                    PickerHeader(
                        name = playerStyleLabel(aimed?.let { styles[it].style } ?: currentStyle),
                        hint = stringResource(
                            when {
                                aimed != null -> R.string.style_picker_release
                                controller.isHolding -> R.string.style_picker_slide
                                else -> R.string.style_picker_tap
                            }
                        )
                    )
                    styles.forEachIndexed { index, info ->
                        val tile = layout.tiles[index]
                        PickerTile(
                            info = info,
                            current = info.style == currentStyle,
                            aimed = aimed == index,
                            wide = tile.width > tile.height * 2.5f,
                            onClick = { pick(info.style) },
                            modifier = Modifier
                                .offset { IntOffset(tile.left.roundToInt(), tile.top.roundToInt()) }
                                .size(with(density) { tile.width.toDp() }, with(density) { tile.height.toDp() })
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(name: String, hint: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = name,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            contentAlignment = Alignment.CenterStart,
            label = "pickerName",
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = it,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = hint,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** One style as a miniature of itself. The current one is outlined by its fill, the aimed one lifts. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PickerTile(
    info: PlayerStyleInfo,
    current: Boolean,
    aimed: Boolean,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val lift by animateFloatAsState(
        if (aimed) 1.07f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "pickerLift"
    )
    val container by animateColorAsState(
        when {
            aimed -> scheme.primary
            current -> scheme.primaryContainer
            else -> scheme.surfaceContainerHighest
        },
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "pickerFill"
    )
    val content = when {
        aimed -> scheme.onPrimary
        current -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    val name = playerStyleLabel(info.style)
    Surface(
        selected = current,
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
        modifier = modifier
            .graphicsLayer {
                scaleX = lift
                scaleY = lift
            }
            .semantics { contentDescription = name }
    ) {
        val preview: @Composable (Modifier) -> Unit = {
            Box(it.clip(RoundedCornerShape(14.dp)).background(scheme.surface)) {
                PlayerStylePreview(info.style, Modifier.fillMaxSize().padding(7.dp))
            }
        }
        if (wide) {
            Row(
                Modifier.fillMaxSize().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                preview(Modifier.fillMaxHeight().width(84.dp))
                Column {
                    TileLabel(name)
                    Text(
                        playerStyleSubtitle(info.style),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                preview(Modifier.weight(1f).fillMaxWidth())
                TileLabel(name)
            }
        }
    }
}

@Composable
private fun TileLabel(name: String) {
    Text(
        text = name,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
