package com.ivor.ivormusic.ui.video

import android.content.Intent
import android.net.Uri
import android.view.ContextThemeWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.theme.onMediaScrim
import com.ivor.ivormusic.video.cast.CastPhase
import com.ivor.ivormusic.video.cast.VideoCastState

@Composable
internal fun VideoCastButton(viewModel: VideoPlayerViewModel) {
    val state by viewModel.cast.state.collectAsState()
    val reason = state.unavailable
    val colors = MaterialTheme.colorScheme
    val background = Modifier.size(48.dp).background(colors.scrim.copy(alpha = .64f), CircleShape)
    if (reason == null) {
        // The SDK owns discovery, route availability, connection animation, volume
        // and disconnect. Only this Android view needs an AppCompat theme.
        AndroidView(
            modifier = background,
            factory = { context ->
                MediaRouteButton(ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar))
                    .also { CastButtonFactory.setUpMediaRouteButton(context.applicationContext, it) }
            }
        )
        return
    }

    val context = LocalContext.current
    val video by viewModel.currentVideo.collectAsState()
    val id = video?.videoId
    var explain by remember(id, reason) { mutableStateOf(false) }
    IconButton(onClick = { explain = true }, modifier = background) {
        Icon(Icons.Rounded.Cast, stringResource(reason), tint = colors.onMediaScrim.copy(alpha = .55f))
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text(stringResource(R.string.video_cast_unavailable)) },
            text = { Text(stringResource(reason)) },
            confirmButton = {
                TextButton(onClick = { explain = false }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                if (reason == R.string.video_cast_online && id != null && id.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                    TextButton(onClick = {
                        val seconds = viewModel.positionMs.value.coerceAtLeast(0) / 1000
                        val uri = Uri.parse("https://www.youtube.com/watch?v=$id&t=${seconds}s")
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube"))
                            viewModel.pause()
                            explain = false
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(context, R.string.video_cast_no_youtube, Toast.LENGTH_SHORT).show()
                        }
                    }) { Text(stringResource(R.string.video_cast_youtube)) }
                }
            },
        )
    }
}

@Composable
internal fun PendingVideoCast(viewModel: VideoPlayerViewModel, device: String) {
    AlertDialog(
        onDismissRequest = { viewModel.cast.end() },
        title = { Text(stringResource(R.string.video_cast_loading, device)) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = { viewModel.cast.end() }) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
internal fun ConfirmVideoCast(viewModel: VideoPlayerViewModel, state: VideoCastState, title: String) {
    AlertDialog(
        onDismissRequest = { viewModel.cast.end() },
        title = { Text(stringResource(R.string.video_cast_confirm, state.device)) },
        text = {
            val prompt = if (state.online) R.string.video_cast_direct_permission else R.string.video_cast_permission
            Text(stringResource(prompt, title))
        },
        confirmButton = {
            Button(onClick = viewModel.cast::start) { Text(stringResource(R.string.video_cast_start)) }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.cast.end() }) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
internal fun VideoCastControls(
    viewModel: VideoPlayerViewModel,
    state: VideoCastState,
    title: String,
    expanded: Boolean,
    bottom: Dp,
) {
    val ready = state.phase == CastPhase.REMOTE
    val status = stringResource(when (state.phase) {
        CastPhase.RECONNECTING -> R.string.video_cast_reconnecting
        CastPhase.STARTING -> R.string.video_cast_loading
        CastPhase.RETURNING -> R.string.video_cast_returning
        else -> if (state.buffering) R.string.video_cast_buffering else R.string.video_cast_device
    }, state.device)
    val toggle: @Composable () -> Unit = {
        FilledIconButton(enabled = ready, onClick = viewModel::togglePlayPause) {
            if (state.playing) Icon(Icons.Rounded.Pause, stringResource(R.string.video_cast_pause))
            else Icon(Icons.Rounded.PlayArrow, stringResource(R.string.video_cast_play))
        }
    }
    if (!expanded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = bottom + 8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.setExpanded(true) }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VideoCastButton(viewModel)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(status, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    toggle()
                }
            }
        }
        return
    }
    BackHandler { viewModel.setExpanded(false) }
    val duration by viewModel.durationMs.collectAsState()
    val position by viewModel.positionMs.collectAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.setExpanded(false) }) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.video_cast_minimize))
                }
                Text(status, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                VideoCastButton(viewModel)
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (!ready || state.buffering) LinearProgressIndicator()
            val total = duration.coerceAtLeast(1)
            val fraction = drag ?: (position.toFloat() / total).coerceIn(0f, 1f)
            Slider(
                value = fraction, enabled = ready && duration > 0,
                onValueChange = { drag = it },
                onValueChangeFinished = {
                    drag?.let { viewModel.seekTo((it * total).toLong()) }
                    drag = null
                }
            )
            Text("${formatChapterTime((fraction * total).toLong())} / ${formatChapterTime(total)}")
            toggle()
            Button(enabled = ready, onClick = viewModel.cast::playHere) { Text(stringResource(R.string.video_cast_here)) }
            TextButton(onClick = { viewModel.cast.end() }) { Text(stringResource(R.string.video_cast_stop)) }
        }
    }
}
