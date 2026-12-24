package com.ivor.ivormusic.ui.cloud

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.home.HomeViewModel
import kotlinx.coroutines.launch

// Send to device (koda-cloud live.md, "Send to device"): a song, video, album,
// playlist or artist goes to another of the profile's devices, to play or to
// open there. A device on now gets it at once; one that isn't takes it from
// the account's inbox when it next syncs, on a server that keeps one.

/** Whether the profile has another device in its Koda Cloud account to send things to. */
@Composable
fun rememberCanSendToDevice(): Boolean {
    val cloud by KodaCloud.state.collectAsStateWithLifecycle()
    return cloud.hasAccount && !cloud.isRemoved && cloud.devices.any { it.isActive && !it.isThisDevice }
}

/** The account's other devices, each to tap to send [item] there; play or open is chosen first. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SendToDeviceSheet(item: CloudLive.SendItem, onDismiss: () -> Unit) {
    val cloud by KodaCloud.state.collectAsStateWithLifecycle()
    val live by CloudLive.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var play by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf<String?>(null) }
    val devices = cloud.devices.filter { it.isActive && !it.isThisDevice }
    val keepsInbox = cloud.collections?.contains("inbox") == true
    val colors = MaterialTheme.colorScheme

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.cloud_send_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                if (item.artist.isNotBlank()) stringResource(R.string.cloud_live_now_song, item.title, item.artist) else item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = play,
                    onClick = { play = true },
                    label = { Text(stringResource(R.string.cloud_send_play)) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(FilterChipDefaults.IconSize)) },
                )
                FilterChip(
                    selected = !play,
                    onClick = { play = false },
                    label = { Text(stringResource(R.string.cloud_send_open)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(FilterChipDefaults.IconSize)) },
                )
            }
            Spacer(Modifier.size(2.dp))
            devices.forEach { device ->
                val online = live.status == CloudLive.Status.CONNECTED && live.peers.any { it.id == device.id }
                val reachable = online || keepsInbox
                val name = device.name ?: stringResource(R.string.cloud_another_device)
                Surface(
                    onClick = {
                        if (sending != null) return@Surface
                        sending = device.id
                        scope.launch {
                            val outcome = CloudLive.sendItem(device.id, if (play) "play_item" else "open_item", item)
                            sending = null
                            val message = when (outcome) {
                                CloudLive.SendOutcome.SENT -> context.getString(R.string.cloud_sent_live, name)
                                CloudLive.SendOutcome.WAITING -> context.getString(R.string.cloud_sent_waiting, name)
                                CloudLive.SendOutcome.UNREACHABLE -> context.getString(R.string.cloud_live_failed_unreachable, name)
                            }
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            if (outcome != CloudLive.SendOutcome.UNREACHABLE) onDismiss()
                        }
                    },
                    enabled = reachable,
                    shape = RoundedCornerShape(24.dp),
                    color = if (online) colors.primaryContainer else colors.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(MaterialShapes.Cookie9Sided.toShape())
                                .background(if (online) colors.primary else colors.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(livePlatformIcon(device.platform), null, tint = if (online) colors.onPrimary else colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                stringResource(
                                    when {
                                        online -> R.string.cloud_live_on_now
                                        keepsInbox -> R.string.cloud_send_later
                                        else -> R.string.cloud_send_not_on
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        if (sending == device.id) LoadingIndicator(Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

/**
 * Opens an album, playlist or artist another device sent to open: its page,
 * the way a shared link opens one. Songs are offered by the app's snackbar.
 */
@Composable
fun SentItemHandler(
    enabled: Boolean,
    homeViewModel: HomeViewModel,
    onNavigateHome: () -> Unit,
    onOpenChannel: (String) -> Unit,
) {
    val opened by CloudLive.opened.collectAsStateWithLifecycle()
    LaunchedEffect(opened, enabled) {
        val open = opened ?: return@LaunchedEffect
        if (!enabled) return@LaunchedEffect
        CloudLive.consumeOpened(open)
        openSentPage(open.item, homeViewModel, onNavigateHome, onOpenChannel)
    }
}

/** The page of an album, playlist or artist that was sent, by another device or a friend. */
fun openSentPage(item: CloudLive.SendItem, homeViewModel: HomeViewModel, onNavigateHome: () -> Unit, onOpenChannel: (String) -> Unit) {
    when (item.kind) {
        "album", "playlist" -> {
            onNavigateHome()
            homeViewModel.requestPlaylistPage(
                PlaylistDisplayItem(
                    name = item.title,
                    url = if (item.kind == "album") "https://music.youtube.com/browse/${item.youtubeId}"
                    else "https://music.youtube.com/playlist?list=${item.youtubeId}",
                    uploaderName = item.artist,
                    thumbnailUrl = item.artworkUrl,
                )
            )
        }
        "artist" -> onOpenChannel(item.youtubeId)
    }
}
