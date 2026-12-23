package com.ivor.ivormusic.ui.standby

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.player.PlayerViewModel
import com.ivor.ivormusic.util.rememberKodaHaptics

/** A face ready to use: what to show, and every choice the picker would ask for. */
internal class StandbyPreset(
    val face: StandbyFace,
    val look: StandbyFaceLook,
    /** For [StandbyFace.WIDGETS]: what the two stacks open on. */
    val tiles: Pair<StandbyWidget, StandbyWidget>? = null,
)

private fun preset(
    face: StandbyFace,
    colour: StandbyColour,
    finish: StandbyFinish,
    style: String = "",
    extra: StandbyExtra = StandbyExtra.SONG,
    tiles: Pair<StandbyWidget, StandbyWidget>? = null,
) = StandbyPreset(face, StandbyFaceLook(colour, finish, style, extra), tiles)

/** One shelf of the gallery. */
internal class StandbyPresetGroup(
    @StringRes val titleRes: Int,
    @StringRes val aboutRes: Int,
    val presets: List<StandbyPreset>,
)

internal val STANDBY_PRESETS: List<StandbyPresetGroup> = listOf(
    StandbyPresetGroup(
        R.string.standby_face_digital, R.string.standby_about_digital,
        listOf(
            preset(StandbyFace.DIGITAL, StandbyColour.OCEAN, StandbyFinish.DEEP, DigitStyle.BLOCK.id),
            preset(StandbyFace.DIGITAL, StandbyColour.BLUSH, StandbyFinish.COLOUR, DigitStyle.BLOCK.id, StandbyExtra.MOON),
            preset(StandbyFace.DIGITAL, StandbyColour.MINT, StandbyFinish.BLACK, DigitStyle.DOTS.id, StandbyExtra.BATTERY),
            preset(StandbyFace.DIGITAL, StandbyColour.LILAC, StandbyFinish.DEEP, DigitStyle.OUTLINE.id),
            preset(StandbyFace.DIGITAL, StandbyColour.SAND, StandbyFinish.PAPER, DigitStyle.LINE.id),
            preset(StandbyFace.DIGITAL, StandbyColour.RED, StandbyFinish.BLACK, DigitStyle.BLOCK.id, StandbyExtra.NONE),
        ),
    ),
    StandbyPresetGroup(
        R.string.standby_face_dial, R.string.standby_about_dial,
        listOf(
            preset(StandbyFace.DIAL, StandbyColour.SAGE, StandbyFinish.COLOUR, DialStyle.TICKS.id),
            preset(StandbyFace.DIAL, StandbyColour.DENIM, StandbyFinish.COLOUR, DialStyle.QUARTERS.id),
            preset(StandbyFace.DIAL, StandbyColour.SAND, StandbyFinish.COLOUR, DialStyle.HOURS.id, StandbyExtra.BATTERY),
            preset(StandbyFace.DIAL, StandbyColour.GRAPHITE, StandbyFinish.BLACK, DialStyle.HOURS.id),
            preset(StandbyFace.DIAL, StandbyColour.SUN, StandbyFinish.COLOUR, DialStyle.ROMAN.id, StandbyExtra.MOON),
            preset(StandbyFace.DIAL, StandbyColour.ALBUM, StandbyFinish.DEEP, DialStyle.TICKS.id),
        ),
    ),
    StandbyPresetGroup(
        R.string.standby_face_month, R.string.standby_about_month,
        listOf(
            preset(StandbyFace.MONTH, StandbyColour.SKY, StandbyFinish.PAPER),
            preset(StandbyFace.MONTH, StandbyColour.GRAPHITE, StandbyFinish.BLACK),
            preset(StandbyFace.MONTH, StandbyColour.SAGE, StandbyFinish.COLOUR, extra = StandbyExtra.MOON),
            preset(StandbyFace.MONTH, StandbyColour.LILAC, StandbyFinish.DEEP),
        ),
    ),
    StandbyPresetGroup(
        R.string.standby_face_widgets, R.string.standby_about_widgets,
        listOf(
            preset(StandbyFace.WIDGETS, StandbyColour.SUN, StandbyFinish.COLOUR, tiles = StandbyWidget.DATE to StandbyWidget.ANALOG),
            preset(StandbyFace.WIDGETS, StandbyColour.BLUSH, StandbyFinish.COLOUR, tiles = StandbyWidget.CALENDAR to StandbyWidget.NOW_PLAYING),
            preset(StandbyFace.WIDGETS, StandbyColour.SKY, StandbyFinish.COLOUR, tiles = StandbyWidget.WORLD to StandbyWidget.BLOCK_CLOCK),
            preset(StandbyFace.WIDGETS, StandbyColour.MINT, StandbyFinish.DEEP, tiles = StandbyWidget.MOON to StandbyWidget.BATTERY),
            preset(StandbyFace.WIDGETS, StandbyColour.ALBUM, StandbyFinish.DEEP, tiles = StandbyWidget.COVER to StandbyWidget.BLOCK_CLOCK),
        ),
    ),
    StandbyPresetGroup(
        R.string.standby_face_cover, R.string.standby_about_cover,
        listOf(
            preset(StandbyFace.COVER, StandbyColour.ALBUM, StandbyFinish.BLACK, CoverStyle.CORNER.id),
            preset(StandbyFace.COVER, StandbyColour.SUN, StandbyFinish.BLACK, CoverStyle.CENTRE.id, StandbyExtra.NONE),
            preset(StandbyFace.COVER, StandbyColour.GRAPHITE, StandbyFinish.BLACK, CoverStyle.CENTRE.id),
        ),
    ),
)

/**
 * Every preset by kind, each drawn by the face it makes, so what is tapped is
 * what appears. It covers the picker and takes its touches; back or the cross
 * returns to it.
 */
@Composable
internal fun StandbyGallery(
    viewModel: PlayerViewModel,
    state: StandbyState,
    album: Color,
    onPick: (StandbyPreset) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberKodaHaptics()
    Column(
        Modifier
            .fillMaxSize()
            // Standby's own taps and long press are behind this.
            .pointerInput(Unit) { detectTapGestures { } }
            .background(scheme.scrim)
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                stringResource(R.string.standby_presets),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
            GlyphButton(stringResource(R.string.standby_presets_close), 48.dp, onClose) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(26.dp))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            items(STANDBY_PRESETS, key = { it.titleRes }) { group ->
                Column {
                    Text(
                        stringResource(group.titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Text(
                        stringResource(group.aboutRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 12.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(group.presets) { preset ->
                            PresetCard(preset, viewModel, state, album) {
                                haptics.confirm()
                                onPick(preset)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: StandbyPreset,
    viewModel: PlayerViewModel,
    state: StandbyState,
    album: Color,
    onPick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.95f else 1f,
        if (pressed) appleSpring(0.16f) else appleSpring(0.38f, 0.6f),
        label = "presetPress",
    )
    val name = stringResource(preset.face.titleRes) + ", " + stringResource(preset.look.colour!!.titleRes) +
        ", " + stringResource(preset.look.finish.titleRes)
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .border(1.5.dp, scheme.onSurface.copy(alpha = 0.24f), RoundedCornerShape(30.dp))
            .padding(5.dp)
            .size(width = CARD_W.dp, height = CARD_H.dp)
            .clip(shape)
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = name
                onClick { onPick(); true }
            },
    ) {
        val paint = rememberStandbyPaint(preset.look.colour, preset.look.finish, album)
        Box(
            Modifier
                // The real face at a phone's size, drawn small.
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        Constraints.fixed((CARD_W * CARD_SHRINK).dp.roundToPx(), (CARD_H * CARD_SHRINK).dp.roundToPx())
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeWithLayer(0, 0) {
                            scaleX = 1f / CARD_SHRINK
                            scaleY = 1f / CARD_SHRINK
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                    }
                }
                .background(paint.page),
        ) {
            if (preset.tiles != null) {
                PaintedTheme(paint) {
                    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        listOf(preset.tiles.first, preset.tiles.second).forEach { tile ->
                            Box(Modifier.weight(1f).fillMaxHeight().padding(tilePadding(tile))) {
                                StandbyWidgetContent(tile, viewModel, state)
                            }
                        }
                    }
                }
            } else {
                if (preset.face == StandbyFace.COVER) CoverPage(state)
                PaintedFace(preset.face, preset.look, paint, state, onPlayPause = {})
            }
        }
        // Over the face, so its own buttons never answer.
        Box(Modifier.fillMaxSize().clickable(interaction, indication = null, onClick = onPick))
    }
}

/** The way into the gallery, beside the picker's name and dots. */
@Composable
internal fun PresetsCapsule(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest.copy(alpha = 0.72f))
            .border(0.5.dp, scheme.onSurface.copy(alpha = 0.12f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(
            stringResource(R.string.standby_presets),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
        )
    }
}

private const val CARD_W = 236
private const val CARD_H = 112
private const val CARD_SHRINK = 3.1f
