package com.ivor.ivormusic.ui.player

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.service.LiveMix
import com.ivor.ivormusic.service.TransitionStyle
import com.ivor.ivormusic.service.liveAutoMix
import com.ivor.ivormusic.ui.components.SongArtwork
import kotlin.math.PI
import kotlin.math.sin

// Only the real player provides this. Layout editor replicas stay still.
internal val LocalMixStyle = compositionLocalOf<PlayerStyle?> { null }

@Composable
internal fun BoxScope.MixingCover(songId: String, scale: ContentScale, landscape: Boolean) {
    val style = LocalMixStyle.current ?: return
    val current by liveAutoMix.collectAsState()
    val mix = current?.takeIf { it.fromId == songId } ?: return
    val progress = mix.progress.collectAsState()
    val motion = remember(mix) { ValueAnimator.areAnimatorsEnabled() }
    val beatPhase = mix.beatPhase.collectAsState()
    // The outgoing player owns the session until swap. Dissolve towards
    // the incoming still without ever starting a second artwork decoder.
    SongArtwork(
        mix.target, null,
        Modifier.matchParentSize().graphicsLayer {
            val t = progress.value
            alpha = t * t * (3f - 2f * t)
            if (motion) {
                val zoom = when (style) {
                    PlayerStyle.HERO, PlayerStyle.POSTER -> 0.055f
                    PlayerStyle.GESTURE -> 0f
                    else -> 0.025f
                }
                val pulse = if (mix.style == TransitionStyle.BASS_SWAP) {
                    val strength = if (style == PlayerStyle.MORPH) 0.022f else 0.012f
                    strength * (1f - beatPhase.value).let { it * it * it } * sin(PI * t).toFloat()
                } else 0f
                scaleX = 1f + zoom * (1f - t) + pulse
                scaleY = scaleX
                if (style == PlayerStyle.GESTURE) translationX = size.width * 0.08f * (1f - t)
            }
        }, scale
    )
    // Custom layouts can have multiple covers, tiny covers or none.
    // Landscape always has one dedicated square, even with no art.
    if (style == PlayerStyle.CUSTOM && !landscape) return
    val alignment = when (style) {
        PlayerStyle.BENTO -> Alignment.BottomStart
        PlayerStyle.POSTER, PlayerStyle.HERO -> Alignment.CenterStart
        PlayerStyle.GESTURE -> Alignment.BottomEnd
        else -> Alignment.Center
    }
    MixMark(mix, style, Modifier.align(alignment).padding(12.dp), motion, landscape)
}

/** A small, non-interactive fallback outside the artwork's clip. */
@Composable
internal fun BoxScope.MixFallback(songId: String) {
    val current by liveAutoMix.collectAsState()
    val mix = current?.takeIf { it.fromId == songId } ?: return
    MixMark(
        mix, PlayerStyle.CUSTOM,
        Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp),
        remember(mix) { ValueAnimator.areAnimatorsEnabled() }
    )
}

@Composable
private fun MixMark(
    mix: LiveMix,
    style: PlayerStyle,
    modifier: Modifier,
    motion: Boolean,
    landscape: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val (field, ink) = when (style) {
        PlayerStyle.EDITORIAL, PlayerStyle.DIAL -> colors.inverseSurface to colors.inverseOnSurface
        PlayerStyle.POSTER -> Color.Black.copy(alpha = 0.78f) to Color.White
        PlayerStyle.STICKER, PlayerStyle.MORPH -> colors.tertiaryContainer to colors.onTertiaryContainer
        PlayerStyle.BENTO -> colors.secondaryContainer to colors.onSecondaryContainer
        PlayerStyle.HERO -> colors.primary to colors.onPrimary
        else -> colors.primaryContainer to colors.onPrimaryContainer
    }
    val shape = when (style) {
        PlayerStyle.BENTO -> RoundedCornerShape(6.dp, 18.dp, 18.dp, 6.dp)
        PlayerStyle.EDITORIAL -> RoundedCornerShape(2.dp)
        PlayerStyle.HERO -> RoundedCornerShape(24.dp, 24.dp, 24.dp, 4.dp)
        PlayerStyle.GESTURE -> RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp)
        else -> CircleShape
    }
    val description = stringResource(
        if (mix.repeating) R.string.automix_loop_destination else R.string.automix_destination,
        mix.target.title
    )
    val detail = when (mix.style) {
        TransitionStyle.BASS_SWAP -> R.string.automix_beats
        TransitionStyle.ECHO_OUT -> R.string.automix_echo
        TransitionStyle.FADE_RIDE -> R.string.automix_fade
        TransitionStyle.FILTER_BLEND, TransitionStyle.BLEND -> R.string.automix_blend
    }
    val label = stringResource(if (mix.repeating) R.string.automix_loop else detail)
    val progress = mix.progress.collectAsState()
    val emblem = remember(style) { EditorialPolygonShape(playerStyleInfo(style).polygon) }
    val sticker = style == PlayerStyle.STICKER
    val beat = mix.beatPhase.collectAsState()
    Row(
        modifier
            .widthIn(max = if (style == PlayerStyle.CUSTOM) 160.dp else 192.dp)
            .then(if (sticker) Modifier.rotate(-7f).border(3.dp, Color.White, shape) else Modifier)
            .background(field, shape)
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = description
                stateDescription = label
            }
            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(Modifier.size(if (style == PlayerStyle.DIAL) 36.dp else 28.dp).background(ink, emblem)) {
            val t = if (motion) progress.value else 0.5f
            val unit = size.minDimension / 28f
            if (style == PlayerStyle.DIAL) {
                drawArc(field, -90f, 360f * t, false, Offset(5f, 5f) * unit,
                    size * (18f / 28f), style = Stroke(1.6f * unit, cap = StrokeCap.Round))
            }
            for (i in -2..2) {
                val cycle = if (motion && beat.value < 1f) beat.value else t * 4
                val phase = (cycle - i * 0.18f) * PI
                val height = (2f + 3f * sin(phase).toFloat().let { it * it }) * unit
                val x = center.x + i * unit * 2.6f
                drawLine(field, Offset(x, center.y - height), Offset(x, center.y + height),
                    1.6f * unit, StrokeCap.Round)
            }
        }
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                if (style == PlayerStyle.EDITORIAL) label.uppercase() else label,
                color = ink,
                style = if (style == PlayerStyle.EDITORIAL) typography.titleSmall else typography.labelMedium,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (landscape || style == PlayerStyle.HERO || style == PlayerStyle.POSTER ||
                style == PlayerStyle.BENTO || style == PlayerStyle.EDITORIAL
            ) {
                Text(mix.target.title, color = ink, style = typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
