package com.ivor.ivormusic.ui.profile

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** The look on a drawn avatar's face; [Own] is the one its owner chose. */
internal enum class AvatarExpression { Own, Startled, Dizzy }

/**
 * What makes a drawn Koda avatar alive: it blinks, glances about, and minds
 * being poked.
 *
 * Everything here is read while drawing, so a blink redraws one face and
 * recomposes nothing, and between blinks no frame runs at all.
 */
@Stable
class AvatarLife internal constructor() {
    /** 1 open, 0 shut. */
    internal val lids = Animatable(1f)
    internal val gazeX = Animatable(0f)
    internal val gazeY = Animatable(0f)

    /** 1 flat as a pancake, 0 its own shape; springs through both. */
    internal val squash = Animatable(0f)

    /** 0 to 1 through a dizzy spell. */
    internal val spell = Animatable(0f)
    internal var expression by mutableStateOf(AvatarExpression.Own)
        private set

    private var pokes = 0
    private var lastPoke = 0L
    private var recovering: Job? = null

    /** How far the head rolls in a dizzy spell, in degrees; settles by the end of it. */
    internal val roll: Float
        get() = if (expression == AvatarExpression.Dizzy) {
            sin(spell.value * 6f * PI.toFloat()) * 14f * (1f - spell.value)
        } else 0f

    /** Startles it, or on the fifth in a row makes it dizzy. True when it just went dizzy. */
    internal fun poke(scope: CoroutineScope): Boolean {
        scope.launch {
            squash.snapTo(1f)
            squash.animateTo(0f, spring(dampingRatio = 0.28f, stiffness = Spring.StiffnessMediumLow))
        }
        // Too dizzy to notice.
        if (expression == AvatarExpression.Dizzy) return false

        val now = SystemClock.uptimeMillis()
        pokes = if (now - lastPoke < IN_A_ROW_MS) pokes + 1 else 1
        lastPoke = now
        val dizzy = pokes >= POKES_TO_DIZZY
        if (dizzy) pokes = 0
        recovering?.cancel()
        recovering = scope.launch {
            if (dizzy) {
                expression = AvatarExpression.Dizzy
                spell.snapTo(0f)
                if (ValueAnimator.areAnimatorsEnabled()) {
                    spell.animateTo(1f, tween(DIZZY_MS, easing = LinearEasing))
                } else {
                    delay(DIZZY_MS.toLong())
                }
            } else {
                expression = AvatarExpression.Startled
                delay(STARTLED_MS)
            }
            expression = AvatarExpression.Own
        }
        return dizzy
    }

    internal suspend fun live() {
        // With animations removed a blink would be a flicker, so it holds still.
        if (!ValueAnimator.areAnimatorsEnabled()) return
        while (true) {
            // Random, so a list of faces never blinks in step.
            delay(Random.nextLong(1800, 5200))
            if (Random.nextInt(3) == 0) glance() else blink()
            if (Random.nextInt(5) == 0) blink()
        }
    }

    private suspend fun blink() {
        lids.animateTo(0f, tween(70))
        lids.animateTo(1f, tween(130))
    }

    private suspend fun glance() {
        val look = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)
        val x = if (Random.nextBoolean()) 1f else -1f
        val y = Random.nextInt(-1, 2) * 0.6f
        coroutineScope {
            launch { gazeX.animateTo(x, look) }
            launch { gazeY.animateTo(y, look) }
        }
        delay(Random.nextLong(500, 1300))
        coroutineScope {
            launch { gazeX.animateTo(0f, look) }
            launch { gazeY.animateTo(0f, look) }
        }
    }

    private companion object {
        const val POKES_TO_DIZZY = 5
        const val IN_A_ROW_MS = 900L
        const val STARTLED_MS = 750L
        const val DIZZY_MS = 2800
    }
}

@Composable
fun rememberAvatarLife(): AvatarLife {
    val life = remember { AvatarLife() }
    LaunchedEffect(life) { life.live() }
    return life
}
