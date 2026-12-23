package com.ivor.ivormusic.ui.player

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.view.View
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.ivor.ivormusic.data.LocalMotionCover
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.util.KLog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The listener's own moving cover for one song; see [LocalMotionCover]. */
internal class LocalMotion(override val songId: String, private val cover: LocalMotionCover.Found) : HeroMotion {
    fun file(tall: Boolean): File? = if (tall) cover.tall ?: cover.square else cover.square ?: cover.tall
}

/** [checked] is false until the folder has been looked at, so nothing is fetched for a song that has its own. */
internal class LocalMotionLookup(val checked: Boolean, val motion: LocalMotion?)

@Composable
internal fun rememberLocalMotion(song: Song, active: Boolean): LocalMotionLookup {
    val none = remember { LocalMotionLookup(checked = true, motion = null) }
    val context = LocalContext.current.applicationContext
    val enabled by remember(context) { ThemePreferences(context) }.localMotionCovers.collectAsState()
    if (!enabled || !active || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return none
    // Battery Saver and reduced motion hold it still, as they do Apple's; a network plays no part.
    if (!rememberMotionArtworkAllowed(wifiOnly = false, online = false)) return none
    var lookup by remember(song.id, song.filePath) { mutableStateOf(LocalMotionLookup(checked = false, motion = null)) }
    LaunchedEffect(song.id, song.filePath) {
        val found = withContext(Dispatchers.IO) { LocalMotionCover.find(song) }
        lookup = LocalMotionLookup(checked = true, motion = found?.let { LocalMotion(song.id, it) })
    }
    return lookup
}

/** The moving cover over an album's still one, on its own page. Draws nothing when there is none. */
@Composable
internal fun AlbumMotionCover(song: Song?, modifier: Modifier = Modifier) {
    val file = rememberLocalMotion(song ?: return, active = true).motion?.file(tall = false) ?: return
    LocalMotionSurface(file, playing = true, ContentScale.Crop, modifier)
}

/** Nothing until the first frame is ready, so the still cover underneath shows meanwhile. */
@Composable
internal fun LocalMotionSurface(file: File, playing: Boolean, contentScale: ContentScale, modifier: Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    var drawable by remember(file) { mutableStateOf<AnimatedImageDrawable?>(null) }
    LaunchedEffect(file) { drawable = withContext(Dispatchers.IO) { decode(file) } }
    val moving = drawable ?: return
    key(moving) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                ImageView(context).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    setImageDrawable(moving)
                }
            },
            update = { view ->
                view.scaleType =
                    if (contentScale == ContentScale.Crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
            },
            onRelease = { view -> view.setImageDrawable(null) },
        )
        // Follows the music, and holds its frame while paused.
        LaunchedEffect(moving, playing) { if (playing) moving.start() else moving.stop() }
        DisposableEffect(moving) { onDispose { moving.stop() } }
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decode(file: File): AnimatedImageDrawable? = runCatching {
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        // Every frame is decoded at this size, so an oversized file is brought down to what a screen shows.
        val longest = maxOf(info.size.width, info.size.height)
        if (longest > MAX_SIDE) decoder.setTargetSampleSize((longest + MAX_SIDE - 1) / MAX_SIDE)
    } as? AnimatedImageDrawable
}.onFailure { KLog.w("MotionArtwork", "Could not read ${file.name} beside the song", it) }
    .getOrNull()?.apply { repeatCount = AnimatedImageDrawable.REPEAT_INFINITE }

private const val MAX_SIDE = 1600
