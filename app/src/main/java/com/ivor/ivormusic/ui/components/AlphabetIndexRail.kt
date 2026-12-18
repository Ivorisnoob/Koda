package com.ivor.ivormusic.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.INDEX_OTHER
import com.ivor.ivormusic.data.INDEX_SYMBOLS
import com.ivor.ivormusic.data.IndexSection
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How far a list's rows keep clear of the edge so the index never sits on them. */
val AlphabetIndexRailInset: Dp = 14.dp

private val RailWidth = 22.dp
private val RailWidthDragging = 28.dp
private val RailTouchWidth = 40.dp
private val RailEdgeGap = 2.dp
private val RailPadding = 6.dp
private val TouchSlack = 16.dp
private val SlotMax = 20.dp
private val SlotMin = 14.dp
private val BubbleSize = 76.dp
private val BubbleGap = 12.dp

/**
 * The A–Z index beside a long alphabetical list, as Contacts has it: touch a
 * letter or slide along the column and the list jumps there, one tick a letter.
 *
 * Only letters that are in the list are offered, so every letter leads
 * somewhere. When the column is too short for all of them every few letters
 * are drawn, but the finger still lands on each one. While a finger is down a
 * large letter in a cookie shape follows it beside the column, the way the
 * Pixel launcher's app drawer shows where a scrub has got to, since the
 * column's own letters are under the thumb.
 *
 * Fills its parent (a Box over the list) and draws at its end edge; only the
 * column takes touches, so the list beneath scrolls and taps as before.
 * [currentSection] lights the section the list shows as it scrolls by hand.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlphabetIndexRail(
    visible: Boolean,
    sections: List<IndexSection>,
    currentSection: Int,
    onSectionSelected: (IndexSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberKodaHaptics()
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    var touchedSection by remember { mutableIntStateOf(-1) }
    // Where the finger is, in this box's coordinates, for the bubble.
    var fingerY by remember { mutableFloatStateOf(0f) }
    val latestSections by rememberUpdatedState(sections)
    val latestOnSelected by rememberUpdatedState(onSectionSelected)
    val lit = (if (dragging && touchedSection >= 0) touchedSection else currentSection)
        .coerceIn(-1, sections.lastIndex)

    val symbolsLabel = stringResource(R.string.library_index_symbols)
    val otherLabel = stringResource(R.string.library_index_other)
    val railLabel = stringResource(R.string.library_index_cd)
    fun spoken(letter: String) = when (letter) {
        INDEX_SYMBOLS -> symbolsLabel
        INDEX_OTHER -> otherLabel
        else -> letter
    }

    BoxWithConstraints(modifier = modifier) {
        val boxHeight = maxHeight
        // Every letter gets a slot no shorter than a fingertip can tell
        // apart; past that, letters are drawn at a stride and the slots
        // between them are still touchable through the column's height.
        val available = (boxHeight - RailPadding * 2 - TouchSlack * 2).coerceAtLeast(SlotMin)
        val count = sections.size.coerceAtLeast(1)
        val stride = ceil(count * SlotMin.value / available.value).toInt().coerceAtLeast(1)
        val drawn = (0 until count step stride).toList()
        val slot = (available / drawn.size).coerceAtMost(SlotMax)
        val columnHeight = slot * drawn.size
        val touchHeight = columnHeight + RailPadding * 2 + TouchSlack * 2
        val touchTopPx = with(density) { ((boxHeight - touchHeight) / 2).toPx() }
        val columnTopPx = with(density) { (TouchSlack + RailPadding).toPx() }
        val columnHeightPx = with(density) { columnHeight.toPx() }

        AnimatedVisibility(
            visible = (visible || dragging) && sections.isNotEmpty(),
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                slideInHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) { it / 2 },
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                slideOutHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val railColor by animateColorAsState(
                if (dragging) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "indexRailColor"
            )
            val railWidth by animateDpAsState(
                if (dragging) RailWidthDragging else RailWidth,
                MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "indexRailWidth"
            )
            val litDrawn = if (lit >= 0) (lit / stride).coerceAtMost(drawn.lastIndex) else -1
            val indicatorY by animateDpAsState(
                slot * litDrawn.coerceAtLeast(0),
                MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "indexRailIndicator"
            )
            val letterSize = with(density) { minOf(slot.toPx() * 0.68f, 11.dp.toPx() * fontScale).toSp() }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(RailTouchWidth)
                    .height(touchHeight)
                    .semantics {
                        contentDescription = railLabel
                        if (lit >= 0) stateDescription = spoken(sections[lit].letter)
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = lit.coerceAtLeast(0).toFloat(),
                            range = 0f..(count - 1).coerceAtLeast(1).toFloat(),
                            steps = (count - 2).coerceAtLeast(0)
                        )
                        setProgress { target ->
                            val index = target.roundToInt()
                            val section = sections.getOrNull(index) ?: return@setProgress false
                            onSectionSelected(section)
                            true
                        }
                    }
                    // Keyed on the geometry so a rotation or a new set of
                    // letters maps the finger afresh; none of it changes
                    // while a finger is down.
                    .pointerInput(touchTopPx, columnTopPx, columnHeightPx) {
                        fun select(y: Float) {
                            val all = latestSections
                            if (all.isEmpty()) return
                            fingerY = touchTopPx + y
                            val fraction = ((y - columnTopPx) / columnHeightPx).coerceIn(0f, 0.9999f)
                            val index = (fraction * all.size).toInt().coerceIn(0, all.lastIndex)
                            if (index != touchedSection) {
                                touchedSection = index
                                haptics.tick()
                                latestOnSelected(all[index])
                            }
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            try {
                                dragging = true
                                select(down.position.y)
                                while (true) {
                                    val change = awaitPointerEvent().changes
                                        .firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    select(change.position.y)
                                    change.consume()
                                }
                            } finally {
                                dragging = false
                                touchedSection = -1
                            }
                        }
                    }
            ) {
                Surface(
                    shape = CircleShape,
                    color = railColor,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = RailEdgeGap)
                        .width(railWidth)
                        .height(columnHeight + RailPadding * 2)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(vertical = RailPadding)
                            .clearAndSetSemantics {}
                    ) {
                        if (litDrawn >= 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = indicatorY + (slot - minOf(slot, railWidth - 4.dp)) / 2)
                                    .size(minOf(slot, railWidth - 4.dp))
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                            )
                        }
                        Column {
                            drawn.forEachIndexed { position, index ->
                                val isLit = position == litDrawn
                                val color by animateColorAsState(
                                    if (isLit) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    MaterialTheme.motionScheme.fastEffectsSpec(),
                                    label = "indexLetterColor"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.height(slot).fillMaxWidth()
                                ) {
                                    Text(
                                        text = sections[index].letter,
                                        color = color,
                                        fontSize = letterSize,
                                        lineHeight = letterSize,
                                        fontWeight = if (isLit) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // The letter under the thumb, large, beside the column. It follows
        // the finger without easing (direct manipulation) and turns a little
        // with each new letter, which is what makes the scrub feel physical.
        val bubbleTurn by animateFloatAsState(
            targetValue = touchedSection.coerceAtLeast(0) * 40f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "indexBubbleTurn"
        )
        val shownSection = sections.getOrNull(touchedSection)
        // offset {} is not mirrored, so the bubble's step towards the list
        // goes the other way when the end edge is the left one.
        val towardsList = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
        AnimatedVisibility(
            visible = dragging && shownSection != null,
            enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) +
                fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
            exit = scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()) +
                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    val size = BubbleSize.roundToPx()
                    val maxY = (boxHeight.roundToPx() - size).coerceAtLeast(0)
                    IntOffset(
                        x = towardsList * (RailTouchWidth + BubbleGap).roundToPx(),
                        y = (fingerY - size / 2f).roundToInt().coerceIn(0, maxY)
                    )
                }
        ) {
            // Kept from the last letter while the exit plays.
            val letter = remember { mutableStateOf("") }
            if (shownSection != null) letter.value = shownSection.letter
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(BubbleSize)) {
                Box(
                    Modifier
                        .size(BubbleSize)
                        .graphicsLayer { rotationZ = bubbleTurn }
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialShapes.Cookie9Sided.toShape()
                        )
                )
                Text(
                    text = letter.value,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1
                )
            }
        }
    }
}
