package com.ivor.ivormusic.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.AccountSwitcher
import com.ivor.ivormusic.data.KodaProfileCard
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** How far a finger travels to roll one whole profile past. */
private val STEP = 56.dp

/** A drag this far through a step lands on the next profile when let go. */
private const val COMMIT_FRACTION = 0.4f

/** A flick this fast lands on the next profile however short it was. */
private val FLICK_VELOCITY = 320.dp

/** How long the name stays after landing, so it can be read. */
private const val NAME_LINGER_MS = 900L

/**
 * [ActiveProfileAvatar] that rolls to the next profile on a swipe up and the
 * previous one on a swipe down, in the switcher sheet's order and wrapping at
 * both ends. Taps and long presses stay with whatever the caller wraps it in.
 *
 * The switch is made when the roll has settled, not when the finger lifts:
 * every ViewModel resets inline inside [AccountSwitcher.switchTo], and that
 * work on the main thread would drop frames out of the landing. It also means
 * swiping on past a profile never loads the ones in between.
 */
@Composable
fun SwipeProfileAvatar(modifier: Modifier = Modifier, accountAvatarUrl: String? = null) {
    val context = LocalContext.current
    val switcher = remember(context) { AccountSwitcher(context) }
    val store = remember(context) { KodaProfileStore(context) }
    val profiles by switcher.profiles.collectAsState()
    val activeId by switcher.activeProfileId.collectAsState()
    val cards by store.cards.collectAsState()

    if (profiles.size < 2) {
        ActiveProfileAvatar(modifier, accountAvatarUrl)
        return
    }

    val ids = profiles.map { it.id }
    // A change to the roster renumbers the wheel, so everything on it restarts.
    key(ids) {
        val count = ids.size
        val haptics = rememberKodaHaptics()
        val scope = rememberCoroutineScope()
        val stepPx = with(LocalDensity.current) { STEP.toPx() }
        val flickPx = with(LocalDensity.current) { FLICK_VELOCITY.toPx() }

        // Where the wheel stands, in profiles. Unbounded, so rolling past the
        // last one carries on to the first instead of running back.
        val start = remember { ids.indexOf(activeId).coerceAtLeast(0) }
        var position by remember { mutableFloatStateOf(start.toFloat()) }
        var origin by remember { mutableIntStateOf(start) }
        var settling by remember { mutableStateOf<Job?>(null) }
        var dragging by remember { mutableStateOf(false) }
        var showName by remember { mutableStateOf(false) }

        fun settleOn(target: Int, velocity: Float = 0f) {
            settling?.cancel()
            origin = target
            settling = scope.launch {
                animate(
                    initialValue = position,
                    targetValue = target.toFloat(),
                    initialVelocity = velocity,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.005f
                    )
                ) { value, _ -> position = value }
                switcher.switchTo(ids[Math.floorMod(target, count)])
                delay(NAME_LINGER_MS)
                showName = false
            }
        }

        // A switch made elsewhere (the sheet, a mode with its own profile)
        // rolls the wheel round to it, the short way.
        LaunchedEffect(activeId) {
            val active = ids.indexOf(activeId)
            if (active < 0 || dragging || Math.floorMod(origin, count) == active) return@LaunchedEffect
            val forward = Math.floorMod(active - origin, count)
            settleOn(origin + if (forward * 2 <= count) forward else forward - count)
        }

        val dragState = rememberDraggableState { delta ->
            val before = position.roundToInt()
            // One profile a swipe: past that the wheel stops following.
            position = (position - delta / stepPx).coerceIn(origin - 1f, origin + 1f)
            if (position.roundToInt() != before) haptics.tick()
        }

        val lower by remember { derivedStateOf { floor(position).toInt() } }
        val nearest by remember { derivedStateOf { position.roundToInt() } }
        val nearestName = profiles[Math.floorMod(nearest, count)].name
        val switchLabel = stringResource(R.string.kp_switch)

        Box(
            modifier = modifier
                .semantics {
                    stateDescription = nearestName
                    customActions = listOf(
                        CustomAccessibilityAction(switchLabel) {
                            settleOn(origin + 1)
                            true
                        }
                    )
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStarted = {
                        settling?.cancel()
                        dragging = true
                        showName = true
                    },
                    onDragStopped = { velocity ->
                        dragging = false
                        val moved = position - origin
                        val step = when {
                            // Up is a negative velocity and the next profile.
                            velocity < -flickPx && moved > 0f -> 1
                            velocity > flickPx && moved < 0f -> -1
                            abs(velocity) > flickPx -> 0
                            moved > COMMIT_FRACTION -> 1
                            moved < -COMMIT_FRACTION -> -1
                            else -> 0
                        }
                        // Capped, or a hard flick overshoots into a third face.
                        settleOn(origin + step, (-velocity / stepPx).coerceIn(-8f, 8f))
                    }
                )
        ) {
            for (page in lower..lower + 1) {
                key(page) {
                    val profile = profiles[Math.floorMod(page, count)]
                    ProfileAvatar(
                        profile = profile,
                        card = cards[profile.id] ?: KodaProfileCard(),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val away = page - position
                                val distance = abs(away).coerceAtMost(1f)
                                translationY = away * size.height
                                rotationZ = away * 50f
                                val scale = 1f - 0.6f * distance
                                scaleX = scale
                                scaleY = scale
                                alpha = (1f - distance * 1.15f).coerceIn(0f, 1f)
                            },
                        accountAvatarUrl = accountAvatarUrl?.takeIf { profile.id == activeId }
                            ?: profile.avatarUrl
                    )
                }
            }

            // Whose face is coming up. Laid out in no space of its own, over
            // whatever is beside the avatar, so the bar never shifts for it.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .wrapContentSize(Alignment.CenterStart, unbounded = true)
            ) {
                AnimatedVisibility(
                    visible = showName,
                    enter = fadeIn() + scaleIn(
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        initialScale = 0.7f,
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    ),
                    exit = fadeOut() + scaleOut(
                        targetScale = 0.85f,
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    )
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        // The avatar's own 44dp, and a gap.
                        modifier = Modifier.padding(start = 54.dp)
                    ) {
                        Text(
                            text = nearestName,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 180.dp)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
