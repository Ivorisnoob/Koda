package com.ivor.ivormusic.ui.player

import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutDrawings
import com.ivor.ivormusic.data.playerlayout.hasTwoStates
import kotlinx.coroutines.delay

/** A drawing at one size. */
private data class DrawingKey(val name: String, val width: Int, val height: Int)

/** The drawings on screen, already drawn, so going back to one does not blink. */
private object DrawnSvgs : LruCache<DrawingKey, ImageBitmap>(24 * 1024) {
    override fun sizeOf(key: DrawingKey, value: ImageBitmap): Int = (value.width * value.height / 256).coerceAtLeast(1)
}

/** While a block is being resized its last drawing is stretched, and drawn again once it holds still. */
private const val RESIZE_SETTLE_MS = 90L

@Composable
private fun rememberDrawing(name: String?, width: Int, height: Int): ImageBitmap? {
    val context = LocalContext.current
    var shown by remember(name) {
        mutableStateOf(name?.let { DrawnSvgs.get(DrawingKey(it, width, height)) })
    }
    LaunchedEffect(name, width, height) {
        if (name == null || width <= 0 || height <= 0) return@LaunchedEffect
        val key = DrawingKey(name, width, height)
        DrawnSvgs.get(key)?.let { shown = it; return@LaunchedEffect }
        if (shown != null) delay(RESIZE_SETTLE_MS)
        LayoutDrawings.render(context, name, width, height)?.asImageBitmap()?.let {
            DrawnSvgs.put(key, it)
            shown = it
        }
    }
    return shown
}

/** One drawing, in its own colours or all in [tint]. */
@Composable
internal fun SvgPicture(name: String, tint: Color?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        DrawnPicture(rememberDrawing(name, constraints.maxWidth, constraints.maxHeight), tint)
    }
}

@Composable
private fun DrawnPicture(picture: ImageBitmap?, tint: Color?) {
    if (picture == null) return
    Image(
        bitmap = picture,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = tint?.let { ColorFilter.tint(it) },
        modifier = Modifier.fillMaxSize()
    )
}

/**
 * The user's drawing, and a second one that takes its place while the job it
 * was given is on: their own play and pause, or an empty and a full heart.
 */
@Composable
internal fun OwnSvgBlock(block: LayoutBlock, host: LayoutHost, ink: LayoutInk) {
    val scheme = MaterialTheme.colorScheme
    val svg = block.svg
    if (svg == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Draw,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.fillMaxSize(0.6f).aspectRatio(1f)
            )
        }
        return
    }
    val tint = if (block.tinted) roleColors(block.color, ink).role else null
    val state = rememberLayoutActionState(block.action, host)
    val second = block.svgOn.takeIf { block.action.hasTwoStates }
    val on = second != null &&
        if (block.action == LayoutAction.PLAY_PAUSE) state.isPlaying else state.checked == true
    BoxWithConstraints(Modifier.fillMaxSize().ownPieceTap(block, host)) {
        // Both are drawn up front, so the first swap has something to show.
        val rest = rememberDrawing(svg, constraints.maxWidth, constraints.maxHeight)
        val active = rememberDrawing(second, constraints.maxWidth, constraints.maxHeight)
        if (second == null) {
            DrawnPicture(rest, tint)
        } else {
            val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
            val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
            AnimatedContent(
                targetState = on,
                transitionSpec = {
                    (scaleIn(spring, initialScale = 0.6f) + fadeIn(fade)) togetherWith
                        (scaleOut(spring, targetScale = 0.6f) + fadeOut(fade))
                },
                label = "SvgSwap",
                modifier = Modifier.fillMaxSize()
            ) { showsSecond -> DrawnPicture(if (showsSecond) active else rest, tint) }
        }
    }
}
