package com.ivor.ivormusic.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import com.ivor.ivormusic.R
import com.ivor.ivormusic.util.rememberKodaHaptics

/**
 * What holding the playing song's name does: open the menu a held song row
 * opens. Provided once by [ExpandablePlayer] above every player style; where
 * nothing provides it (the layout editor, previews) a hold does nothing.
 */
internal val LocalSongTitleHold = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * The hold on a player's song title. It leaves the down alone, so taps and
 * swipes on the title still reach the player behind it, and once it fires it
 * takes the rest of the touch, so letting go is not a tap. Some players set
 * the title on the cover, whose own hold opens the style picker: the title
 * claims the touch and [styleWheelHold] leaves a claimed one alone.
 */
@Composable
internal fun Modifier.songTitleHold(): Modifier {
    val hold = LocalSongTitleHold.current
    if (hold == null || LocalPlayerMiniature.current) return this
    val latestHold by rememberUpdatedState(hold)
    val haptics by rememberUpdatedState(rememberKodaHaptics())
    val wheel = LocalPlayerStyleWheelController.current
    val label = stringResource(R.string.cd_more_options)
    return this
        .semantics {
            onLongClick(label) {
                latestHold()
                true
            }
        }
        .pointerInput(wheel) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                wheel?.claimedPointer = down.id
                awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                haptics.longPress()
                latestHold()
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
}
