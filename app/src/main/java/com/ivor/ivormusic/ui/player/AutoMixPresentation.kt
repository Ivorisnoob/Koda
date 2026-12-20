package com.ivor.ivormusic.ui.player

import android.animation.ValueAnimator
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.service.AutoMixArrival
import com.ivor.ivormusic.service.TransitionStyle
import com.ivor.ivormusic.service.liveAutoMix
import com.ivor.ivormusic.service.liveAutoMixArrival
import com.ivor.ivormusic.ui.components.SongArtwork
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay

// Only the real player provides this. Layout editor replicas stay still.
internal val LocalMixStyle = compositionLocalOf<PlayerStyle?> { null }

/** Smoothstep: the handover eases in and out like the audio's own curves. */
private fun eased(t: Float): Float = t * t * (3f - 2f * t)

/**
 * The player's cover through an AutoMix, as on iOS: the playing cover
 * dissolves outwards (growing a little, blurring, fading) while the next one
 * settles up from just below full size beneath it, over exactly the time the
 * two songs overlap. While beats are locked the pair gives the faintest pulse
 * on the shared beat. With animations off only the crossfade remains.
 *
 * Once the mix hands over, this song's artwork keeps showing the cover it
 * dissolved into until the player has caught up with the new song, so the
 * old cover never flashes back for the frames in between.
 *
 * Nothing is drawn over the cover: the dissolve itself says the songs are
 * mixing, and a label inside the cover's clip is cut away by the shaped
 * covers (Editorial's die cuts among them).
 *
 * [content] is the cover itself (the still and any motion artwork); it keeps
 * its place in composition whether or not a mix is running.
 */
@Composable
internal fun MixingArtwork(
    songId: String,
    scale: ContentScale,
    landscape: Boolean,
    eligible: Boolean,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = LocalMixStyle.current?.takeIf { eligible }
    val current by liveAutoMix.collectAsState()
    val mix = current?.takeIf { style != null && it.fromId == songId }
    val arrival by liveAutoMixArrival.collectAsState()
    val holding = holdingCover(arrival?.takeIf { style != null && mix == null && it.fromId == songId })
    val motion = remember(mix) { ValueAnimator.areAnimatorsEnabled() }
    val progress = mix?.progress?.collectAsState()
    val beatPhase = mix?.beatPhase?.collectAsState()
    val pulsing = mix?.style == TransitionStyle.BASS_SWAP

    Box(
        modifier.graphicsLayer {
            if (motion && pulsing && progress != null && beatPhase != null) {
                // Up 1.2 % on each locked beat, decaying within the beat,
                // strongest mid-blend.
                val phase = beatPhase.value
                val presence = sin(PI * progress.value).toFloat()
                val pulse = if (phase < 1f) 1f + 0.012f * exp(-phase * 6f) * presence else 1f
                scaleX = pulse
                scaleY = pulse
            }
        }
    ) {
        if (mix != null && progress != null) {
            SongArtwork(
                mix.target, null,
                Modifier.matchParentSize().graphicsLayer {
                    if (motion) {
                        val settle = 0.95f + 0.05f * eased(progress.value)
                        scaleX = settle
                        scaleY = settle
                    }
                },
                scale
            )
        }
        Box(
            Modifier.matchParentSize().graphicsLayer {
                if (progress == null) return@graphicsLayer
                val e = eased(progress.value)
                alpha = 1f - e
                if (motion) {
                    val grow = 1f + 0.05f * e
                    scaleX = grow
                    scaleY = grow
                    val radius = 18.dp.toPx() * e
                    renderEffect = if (radius >= 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        BlurEffect(radius, radius, TileMode.Clamp)
                    } else null
                }
            },
            content = content
        )
        if (holding != null) {
            SongArtwork(holding.target, null, Modifier.matchParentSize(), scale)
        }
    }
}

/** The arrival this cover should keep showing, while it is fresh. */
@Composable
private fun holdingCover(arrival: AutoMixArrival?): AutoMixArrival? {
    if (arrival == null) return null
    val fresh by produceState(arrival.freshAt(SystemClock.uptimeMillis()), arrival) {
        val left = AutoMixArrival.ARRIVAL_WINDOW_MS - (SystemClock.uptimeMillis() - arrival.atMs)
        if (left > 0) delay(left)
        value = false
    }
    return arrival.takeIf { fresh }
}
