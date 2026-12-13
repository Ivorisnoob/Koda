package com.ivor.ivormusic.service

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Most transitions are equal-power. A measured fade already loses energy:
// hold its gain through 60%, then gently close it. Finish bringing up the
// new song at 70% so the recorded tail doesn't leave a hole.
internal fun TransitionStyle.outgoingGain(progress: Float): Float {
    if (this != TransitionStyle.FADE_RIDE) return cos(progress * PI / 2).toFloat()
    val t = ((progress - 0.6f) / 0.4f).coerceIn(0f, 1f)
    return (0.5 + 0.5 * cos(t * PI)).toFloat()
}

internal fun TransitionStyle.incomingGain(progress: Float): Float {
    val t = if (this == TransitionStyle.FADE_RIDE) minOf(progress / 0.7f, 1f) else progress
    return sin(t * PI / 2).toFloat()
}
