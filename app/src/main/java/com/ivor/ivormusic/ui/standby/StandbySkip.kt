package com.ivor.ivormusic.ui.standby

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.ui.components.SongArtwork
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether the song now arriving was swiped to, so covers travel up and down with the finger instead of across. */
internal val LocalStandbySwipedSkip = compositionLocalOf { false }

/** The skip a drag asks for: 1 next (up), -1 previous (down), 0 none, judged by where the flick was going. */
internal fun skipFor(pull: Float, velocity: Float, threshold: Float): Int {
    if (pull == 0f) return 0
    val landing = pull + projectedDistance(velocity)
    // A flick back the other way is a change of mind, however far it was pulled.
    if (landing.sign != pull.sign || abs(landing) < threshold) return 0
    return if (pull < 0f) 1 else -1
}

/**
 * Swipe up for the next song, down for the previous. The face leans after the
 * finger and a capsule rises from the edge it is pulled from; let go past the
 * threshold and the capsule turns into the song that starts, stays a moment,
 * and leaves the way it came.
 */
@Stable
internal class StandbySkipState(
    private val scope: CoroutineScope,
    val threshold: Float,
    private val onSkip: (Int) -> Unit,
    private val onThreshold: () -> Unit,
) {
    private val pull = Animatable(0f)
    private val presence = Animatable(0f)
    private var raw = 0f
    private var past = false
    private var linger: Job? = null

    /** Which edge the capsule belongs to: 1 the bottom (next), -1 the top (previous). */
    var direction by mutableIntStateOf(1)
        private set

    /** The skip was made, and the capsule is showing its song. */
    var made by mutableStateOf(false)
        private set

    /** Covers still travel vertically: true from the skip until its capsule has gone. */
    var travelling by mutableStateOf(false)
        private set

    /** How far the face leans, in px. Read in the draw phase. */
    val lean: Float get() = pull.value * 0.32f

    /** How much of the capsule is on screen; a spring may pass 1. Read in the draw phase. */
    val shown: Float get() = presence.value

    fun start() {
        linger?.cancel()
        raw = 0f
        past = false
        made = false
    }

    fun drag(dy: Float) {
        raw += dy
        if (raw != 0f) direction = if (raw < 0f) 1 else -1
        val beyond = abs(raw) >= threshold
        if (beyond != past) {
            past = beyond
            onThreshold()
        }
        scope.launch { pull.snapTo(raw) }
        scope.launch { presence.snapTo((abs(raw) / threshold).coerceIn(0f, 1f)) }
    }

    fun release(velocity: Float) {
        val skip = skipFor(raw, velocity, threshold)
        scope.launch { pull.animateTo(0f, appleSpring(0.5f, 0.68f), initialVelocity = velocity * 0.4f) }
        linger = scope.launch {
            if (skip != 0) {
                made = true
                travelling = true
                onSkip(skip)
                presence.animateTo(1f, appleSpring(0.42f, 0.7f))
                delay(LINGER_MS)
            }
            presence.animateTo(0f, appleSpring(0.42f))
            made = false
            travelling = false
        }
    }

    fun cancel() {
        raw = 0f
        release(0f)
    }
}

@Composable
internal fun rememberStandbySkip(
    scope: CoroutineScope,
    threshold: Float,
    onSkip: (Int) -> Unit,
    onThreshold: () -> Unit,
): StandbySkipState = remember(scope, threshold) { StandbySkipState(scope, threshold, onSkip, onThreshold) }

/** What the capsule says: the way a drag is going, then the song it led to. */
private sealed interface SkipLabel {
    data class Going(val direction: Int) : SkipLabel
    data class Arrived(val song: Song) : SkipLabel
}

/** The capsule itself. Place it at the edge [state] names; it slides itself in from there. */
@Composable
internal fun SkipCapsule(state: StandbySkipState, song: Song, modifier: Modifier = Modifier) {
    // The song changes a moment after the skip is asked for. Until it does the
    // capsule keeps its arrow, rather than flashing the song being left; if it
    // never does (the first song, or one started again) that song is the answer.
    var from by remember { mutableStateOf(song.id) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(state.made) {
        settled = false
        if (state.made) {
            delay(SETTLE_MS)
            settled = true
        } else {
            from = song.id
        }
    }
    LaunchedEffect(song.id) { if (!state.made) from = song.id }
    val label = if (state.made && (song.id != from || settled)) SkipLabel.Arrived(song) else SkipLabel.Going(state.direction)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .graphicsLayer {
                val p = state.shown
                translationY = (1f - p) * state.direction * (size.height + 40.dp.toPx())
                val s = 0.86f + 0.14f * p
                scaleX = s
                scaleY = s
                alpha = (p * 1.6f).coerceIn(0f, 1f)
            }
            .clip(RoundedCornerShape(32.dp))
            .background(scheme.surfaceContainerHigh)
            .border(0.5.dp, scheme.onSurface.copy(alpha = 0.14f), RoundedCornerShape(32.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) + scaleIn(appleSpring(0.4f, 0.75f), initialScale = 0.8f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.9f)) using
                    SizeTransform(clip = false) { _, _ -> appleSpring(0.42f, 0.8f) }
            },
            contentAlignment = Alignment.Center,
            label = "SkipCapsule",
        ) { shown ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (shown) {
                    is SkipLabel.Going -> {
                        Icon(
                            if (shown.direction > 0) Icons.Rounded.SkipNext else Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier
                                .graphicsLayer {
                                    // Fills in as the pull nears the point of no return.
                                    val s = 0.7f + 0.3f * state.shown.coerceIn(0f, 1f)
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(scheme.primary)
                                .size(48.dp)
                                .padding(10.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(if (shown.direction > 0) R.string.cd_next else R.string.cd_previous),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.width(18.dp))
                    }
                    is SkipLabel.Arrived -> {
                        SongArtwork(
                            song = shown.song,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.widthIn(max = 220.dp)) {
                            Text(
                                shown.song.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (shown.song.artist.isNotBlank()) {
                                Text(
                                    shown.song.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(18.dp))
                    }
                }
            }
        }
    }
}

/** How long the capsule stays once its song has started. */
private const val LINGER_MS = 1_900L
/** How long a skip is given to change the song before the one playing is taken as its answer. */
private const val SETTLE_MS = 900L
