package com.ivor.ivormusic.ui.cloud

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudLive
import kotlinx.coroutines.delay

// Playing on another device of the profile (cloud/CloudLive.kt): the pieces
// that show what it plays, control it there, and bring its music here.

/** Commands the play button stands for while they are on their way. */
private val TRANSPORT_ACTIONS = setOf("play", "pause", "next", "previous")

/** The kind of device, as an icon. */
fun livePlatformIcon(platform: String?): ImageVector = when (platform) {
    "ios" -> Icons.Rounded.PhoneIphone
    "macos" -> Icons.Rounded.LaptopMac
    "windows" -> Icons.Rounded.DesktopWindows
    "android" -> Icons.Rounded.PhoneAndroid
    else -> Icons.Rounded.Devices
}

/** [peer]'s place in its song, ticking while it plays. */
@Composable
private fun rememberPeerPosition(peer: CloudLive.Peer): Long {
    var position by remember { mutableLongStateOf(CloudLive.positionOf(peer)) }
    LaunchedEffect(peer.presence) {
        while (true) {
            position = CloudLive.positionOf(peer)
            if (!peer.isPlaying) break
            delay(250)
        }
    }
    return position
}

private fun clock(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)
}

/** "Play on this phone", or tablet, by the screen this is. */
@Composable
private fun playHereTitle(short: Boolean): String = when {
    short -> stringResource(R.string.cloud_live_play_here_short)
    LocalConfiguration.current.smallestScreenWidthDp >= 600 -> stringResource(R.string.cloud_live_play_here_tablet)
    else -> stringResource(R.string.cloud_live_play_here_phone)
}

private val thisDeviceIcon: ImageVector
    @Composable get() = if (LocalConfiguration.current.smallestScreenWidthDp >= 600) Icons.Rounded.TabletAndroid else Icons.Rounded.PhoneAndroid

/** Play or pause on another device; its shape eases from a circle to a squircle while it plays. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RemotePlayPause(peer: CloudLive.Peer, size: Dp, iconSize: Dp, prominent: Boolean) {
    val haptics = LocalHapticFeedback.current
    val corner by animateIntAsState(
        if (peer.isPlaying) 32 else 50,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "remotePlayShape",
    )
    val label = stringResource(if (peer.isPlaying) R.string.cloud_live_cd_pause_on else R.string.cloud_live_cd_play_on, peer.name)
    // A transport command on its way shows as pending until the device says what it did.
    val live by CloudLive.state.collectAsStateWithLifecycle()
    val waiting = live.pending[peer.id]?.action in TRANSPORT_ACTIONS
    FilledIconButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            CloudLive.command(if (peer.isPlaying) "pause" else "play", peer)
        },
        modifier = Modifier.size(size).semantics { contentDescription = label },
        shape = RoundedCornerShape(corner),
        colors = if (prominent) IconButtonDefaults.filledIconButtonColors()
        else IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.onPrimaryContainer,
            contentColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        AnimatedContent(
            targetState = if (waiting) null else peer.isPlaying,
            transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) },
            label = "remotePlayIcon",
        ) { playing ->
            when (playing) {
                null -> LoadingIndicator(Modifier.size(iconSize), color = androidx.compose.material3.LocalContentColor.current)
                else -> Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(iconSize))
            }
        }
    }
}

/** The cover another device plays, or a note while there is none. */
@Composable
private fun RemoteCover(url: String?, modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * The mini player while another of the profile's devices plays and this one
 * doesn't: its song and "Playing on <device>", play/pause and next act there.
 * A tap opens its controls. Laid out as the music pill, in its place.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveRemoteMiniPlayer(peer: CloudLive.Peer, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val song = peer.presence?.song
    val colors = MaterialTheme.colorScheme
    val position = rememberPeerPosition(peer)
    val duration = song?.duration ?: 0L
    val fraction by animateFloatAsState(
        if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
        label = "remoteMiniProgress",
    )
    Surface(
        modifier = modifier.clip(CircleShape).clickable(onClick = onOpen),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        shape = CircleShape,
    ) {
        Box(Modifier.fillMaxSize()) {
            // How far into the song it is, filling the pill from its start.
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .background(colors.onPrimaryContainer.copy(alpha = 0.08f))
            )
            Row(
                Modifier.fillMaxSize().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    RemoteCover(song?.thumbnailUrl, Modifier.size(52.dp).clip(CircleShape))
                    // The device it plays on, as a badge on the cover.
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .border(2.dp, colors.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(livePlatformIcon(peer.platform), null, Modifier.size(12.dp), tint = colors.onPrimary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    AnimatedContent(song?.title.orEmpty(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "remoteMiniTitle") { title ->
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SpeakerGroup, null, Modifier.size(14.dp), tint = colors.primary)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.cloud_live_playing_on, peer.name),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                RemotePlayPause(peer, size = 44.dp, iconSize = 24.dp, prominent = false)
                IconButton(onClick = { CloudLive.command("next", peer) }) {
                    Icon(Icons.Rounded.SkipNext, stringResource(R.string.cloud_live_cd_next_on, peer.name))
                }
            }
        }
    }
}

/** Another device's controls, as a sheet over the app: its song, progress, transport, volume, and Play here. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveRemoteSheet(peerId: String, onDismiss: () -> Unit) {
    val live by CloudLive.state.collectAsStateWithLifecycle()
    val peer = live.peers.firstOrNull { it.id == peerId }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Play here worked: the music is this device's own now, and its mini player shows it.
    var wasPlayingHere by remember { mutableStateOf(live.isPlayingHere) }
    LaunchedEffect(live.isPlayingHere) {
        if (live.isPlayingHere && !wasPlayingHere) onDismiss()
        wasPlayingHere = live.isPlayingHere
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val song = peer?.presence?.song
        if (peer == null || song == null) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(72.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SpeakerGroup, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(R.string.cloud_live_nothing_there_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.cloud_live_nothing_there_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            RemotePlayerContent(peer, song, isMoving = live.takingFrom == peer.id)
        }
    }
    LiveHandoffFailureDialog()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RemotePlayerContent(peer: CloudLive.Peer, song: com.ivor.ivormusic.data.Song, isMoving: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Where it plays.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(livePlatformIcon(peer.platform), null, tint = colors.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (peer.isPlaying) R.string.cloud_live_playing_on_label else R.string.cloud_live_paused_on_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
                Text(peer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(24.dp))

        // The cover, settling back a little while it is paused there.
        val scale by animateFloatAsState(
            if (peer.isPlaying) 1f else 0.9f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
            label = "remoteCoverScale",
        )
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, 320.dp)
            RemoteCover(
                song.highResThumbnailUrl ?: song.thumbnailUrl,
                Modifier
                    .size(side)
                    .aspectRatio(1f)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .shadow(24.dp, RoundedCornerShape(32.dp))
                    .clip(RoundedCornerShape(32.dp)),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            song.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().basicMarquee(),
            textAlign = TextAlign.Center,
        )
        Text(
            song.artist,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        RemoteProgress(peer, song.duration)
        Spacer(Modifier.height(8.dp))

        // Transport, acting there.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            IconButton(onClick = { CloudLive.command("previous", peer) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.cloud_live_cd_previous_on, peer.name), Modifier.size(36.dp))
            }
            RemotePlayPause(peer, size = 84.dp, iconSize = 40.dp, prominent = true)
            IconButton(onClick = { CloudLive.command("next", peer) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, stringResource(R.string.cloud_live_cd_next_on, peer.name), Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        RemoteVolume(peer)
        Spacer(Modifier.height(20.dp))

        // Play here: its queue, from the same moment.
        Button(
            onClick = { CloudLive.playHere(peer) },
            enabled = !isMoving,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(24.dp),
        ) {
            AnimatedContent(isMoving, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "playHere") { moving ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (moving) LoadingIndicator(Modifier.size(28.dp))
                    else Icon(thisDeviceIcon, null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (moving) stringResource(R.string.cloud_live_moving) else playHereTitle(short = false),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Another device's place in its song: ticks while it plays; a drag moves it there on release. */
@Composable
private fun RemoteProgress(peer: CloudLive.Peer, duration: Long) {
    val position = rememberPeerPosition(peer)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val length = duration.coerceAtLeast(1L)
    // A seek on its way stays where it was let go until the device says where it is.
    val live by CloudLive.state.collectAsStateWithLifecycle()
    val seeking = live.pending[peer.id]?.takeIf { it.action == "seek" }
    val fraction = when {
        dragging -> dragFraction
        seeking != null -> (seeking.positionMs.toFloat() / length).coerceIn(0f, 1f)
        else -> (position.toFloat() / length).coerceIn(0f, 1f)
    }
    val label = stringResource(R.string.cloud_live_cd_position_on, peer.name)
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = fraction,
            onValueChange = { dragging = true; dragFraction = it },
            onValueChangeFinished = {
                if (dragging) CloudLive.command("seek", peer, positionMs = (dragFraction * length).toLong())
                dragging = false
            },
            enabled = duration > 0,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
        Row(Modifier.fillMaxWidth()) {
            Text(clock((fraction * length).toLong()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("-" + clock(((1f - fraction) * length).toLong()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Another device's volume: its media volume, set when the slider is let go. */
@Composable
private fun RemoteVolume(peer: CloudLive.Peer) {
    var editing by remember { mutableStateOf<Float?>(null) }
    // A volume on its way stays where it was let go until the device says what it is.
    val live by CloudLive.state.collectAsStateWithLifecycle()
    val setting = live.pending[peer.id]?.takeIf { it.action == "set_volume" }
    val value = editing ?: setting?.let { it.volumePercent / 100f } ?: ((peer.presence?.volumePercent ?: 100) / 100f)
    val label = stringResource(R.string.cloud_live_cd_volume_on, peer.name)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.VolumeDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = value,
            onValueChange = { editing = it },
            onValueChangeFinished = {
                editing?.let { CloudLive.command("set_volume", peer, volumePercent = (it * 100).toInt().coerceIn(0, 100)) }
                editing = null
            },
            colors = SliderDefaults.colors(),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = label },
        )
        Icon(Icons.Rounded.VolumeUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The profile's devices that are on now and what each plays. A device that
 * plays can be brought here, or tapped to control it there.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LiveDeviceRow(peer: CloudLive.Peer, isMoving: Boolean, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val song = peer.presence?.song
    val tone by animateColorAsState(if (peer.isPlaying) colors.primaryContainer else colors.surfaceContainerHigh, label = "liveRowTone")
    Surface(
        color = tone,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).let { if (song != null) it.clickable(onClick = onOpen) else it },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                if (song != null) {
                    RemoteCover(song.thumbnailUrl, Modifier.size(52.dp).clip(MaterialShapes.Cookie9Sided.toShape()))
                } else {
                    Box(
                        Modifier.size(52.dp).clip(MaterialShapes.Circle.toShape()).background(colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(livePlatformIcon(peer.platform), null, tint = colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(livePlatformIcon(peer.platform), null, Modifier.size(16.dp), tint = if (peer.isPlaying) colors.primary else colors.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(peer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    when {
                        song == null -> stringResource(R.string.cloud_live_not_playing)
                        peer.isPlaying -> stringResource(R.string.cloud_live_now_song, song.title, song.artist)
                        else -> stringResource(R.string.cloud_live_paused_song, song.title)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (song != null) {
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { CloudLive.playHere(peer) },
                    enabled = !isMoving,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    if (isMoving) LoadingIndicator(Modifier.size(20.dp))
                    else Text(playHereTitle(short = true))
                }
            }
        }
    }
}

/** Why a Play here failed, shown once. */
@Composable
fun LiveHandoffFailureDialog() {
    val live by CloudLive.state.collectAsStateWithLifecycle()
    val failure = live.handoffFailure ?: return
    AlertDialog(
        onDismissRequest = { CloudLive.clearHandoffFailure() },
        icon = { Icon(Icons.Rounded.SpeakerGroup, null) },
        title = { Text(stringResource(R.string.cloud_live_failed_title)) },
        text = {
            Text(
                when (failure) {
                    is CloudLive.Failure.NoAnswer -> stringResource(R.string.cloud_live_failed_no_answer, failure.name)
                    is CloudLive.Failure.Unreachable -> stringResource(R.string.cloud_live_failed_unreachable, failure.name)
                    CloudLive.Failure.NothingPlaying -> stringResource(R.string.cloud_live_failed_nothing)
                    CloudLive.Failure.NotReady -> stringResource(R.string.cloud_live_failed_not_ready)
                }
            )
        },
        confirmButton = { TextButton(onClick = { CloudLive.clearHandoffFailure() }) { Text(stringResource(android.R.string.ok)) } },
    )
}
