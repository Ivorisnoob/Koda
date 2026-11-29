package com.ivor.ivormusic.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.IncognitoMode
import com.ivor.ivormusic.data.ListenBrainzProtocol
import com.ivor.ivormusic.data.ListenBrainzRepository
import com.ivor.ivormusic.data.ListenBrainzState
import com.ivor.ivormusic.data.ListenBrainzTrack
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.ui.components.AvatarImage
import java.text.DateFormat
import java.text.NumberFormat

class ListenBrainzViewModel(application: Application) : AndroidViewModel(application) {
    val repository = ListenBrainzRepository.get(application)
    val state = repository.state
}

@Composable
internal fun ListenBrainzHubRow(
    onClick: () -> Unit,
    selected: Boolean = false,
    model: ListenBrainzViewModel = viewModel()
) {
    val state by model.state.collectAsStateWithLifecycle()
    SettingsHubRow(icon = Icons.Rounded.Headphones, title = stringResource(R.string.listenbrainz_title),
        value = when {
            !state.enabled -> stringResource(R.string.listenbrainz_off)
            state.connected -> state.user
            else -> stringResource(R.string.listenbrainz_not_connected)
        }, onClick = onClick, tint = MaterialTheme.colorScheme.tertiary,
        explanation = stringResource(R.string.listenbrainz_intro), selected = selected)
}

/**
 * Settings > ListenBrainz. Built from the same parts as the Last.fm page and
 * laid out the same way, so the two read as one family: a welcome card while
 * it is off, the token card while it is on but not connected, and once
 * connected the account header, sync status and the latest listens.
 */
@Composable
internal fun ListenBrainzSettingsPage(onBack: () -> Unit, model: ListenBrainzViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val repository = model.repository
    val context = LocalContext.current
    val incognito by IncognitoMode.enabled(context).collectAsStateWithLifecycle()
    val theme = remember { ThemePreferences(context.applicationContext) }
    val localOnly by theme.localOnlyMode.collectAsStateWithLifecycle()
    val paused = incognito || localOnly
    val online = state.enabled && !paused
    // The token never enters saved-instance state or navigation arguments.
    var token by remember { mutableStateOf("") }
    LaunchedEffect(state.connected) { if (state.connected) token = "" }
    val openBrowser: (String) -> Unit = { url ->
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: android.content.ActivityNotFoundException) { repository.reportBrowserFailure() }
    }
    val profileUrl = "${ListenBrainzProtocol.SITE_ROOT}/user/${Uri.encode(state.user)}/"
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, online, state.connected) {
        if (online && state.connected) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    repository.refresh()
                    kotlinx.coroutines.delay(60_000)
                }
            }
        }
    }
    val history = state.recent.filterNot { it.playingNow }
    // ListenBrainz keeps a playing-now notice for the length of the track;
    // one read more than a few minutes ago is not shown as live.
    val playingNow = state.playingNow?.takeIf { System.currentTimeMillis() - state.refreshedAt in 0L..120_000L }

    Box(Modifier.fillMaxSize().imePadding()) {
        SettingsDetailScaffold(title = stringResource(R.string.listenbrainz_title), onBack = onBack, itemSpacing = 4.dp) {
            if (state.connected) {
                item { ListenBrainzAccountHeader(state, onProfile = { openBrowser(profileUrl) }) }
                item { ListenBrainzSyncStatus(state, paused, onSync = repository::refresh) }
            } else {
                item {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.extraLarge) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Icon(Icons.Rounded.Headphones, null, modifier = Modifier.size(40.dp))
                            Text(stringResource(R.string.listenbrainz_welcome_title), style = MaterialTheme.typography.headlineMedium)
                            Text(stringResource(R.string.listenbrainz_welcome_body), style = MaterialTheme.typography.bodyLarge)
                            if (!state.enabled) Button(onClick = { repository.setEnabled(true) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.listenbrainz_get_started))
                            }
                        }
                    }
                }
            }
            state.error?.let { error -> item {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.large,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Info, null)
                        Text(error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } }
            item {
                SettingsCard {
                    SettingsToggleRow(icon = Icons.Rounded.Sync, title = stringResource(R.string.listenbrainz_enable),
                        subtitle = stringResource(R.string.listenbrainz_toggle_short), enabled = state.enabled,
                        onToggle = repository::setEnabled)
                }
            }
            if (paused) item {
                Text(stringResource(R.string.listenbrainz_paused), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            }
            if (state.enabled && !state.connected) item {
                ListenBrainzTokenCard(token, { token = it }, state, paused,
                    onGetToken = { openBrowser("${ListenBrainzProtocol.SITE_ROOT}/settings/") },
                    onConnect = { repository.connect(token) })
            }
            if (state.connected) {
                if (playingNow != null && online) item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.extraLarge) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp))
                                Text(stringResource(R.string.listenbrainz_now_playing), style = MaterialTheme.typography.labelLarge)
                            }
                            ListenBrainzTrackRow(playingNow, online, prominent = true)
                        }
                    }
                }
                item {
                    Text(stringResource(R.string.listenbrainz_recent), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
                }
                if (history.isEmpty()) item {
                    SettingsCard {
                        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.busy) LoadingIndicator(Modifier.size(40.dp))
                            else Icon(Icons.Rounded.History, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(if (state.busy) R.string.listenbrainz_loading else R.string.listenbrainz_history_empty_title),
                                style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.listenbrainz_history_empty_body), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                history.forEachIndexed { index, track ->
                    item(key = "listen:$index:${track.listenedAt}:${track.title}") {
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(topStart = if (index == 0) 24.dp else 6.dp,
                                topEnd = if (index == 0) 24.dp else 6.dp,
                                bottomStart = if (index == history.lastIndex) 24.dp else 6.dp,
                                bottomEnd = if (index == history.lastIndex) 24.dp else 6.dp)) {
                            Box(Modifier.padding(14.dp)) { ListenBrainzTrackRow(track, online) }
                        }
                    }
                }
                if (history.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        TextButton(onClick = { openBrowser(profileUrl) }) {
                            Text(stringResource(R.string.listenbrainz_full_history))
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                        }
                    }
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.listenbrainz_how_it_works)) {
                    SettingsCard {
                        ListenBrainzDetail(stringResource(R.string.listenbrainz_listen_definition),
                            stringResource(R.string.listenbrainz_listen_explanation))
                        SettingsDivider()
                        ListenBrainzDetail(stringResource(R.string.listenbrainz_privacy_title),
                            stringResource(R.string.listenbrainz_privacy_body))
                    }
                }
            }
            if (state.connected || state.user.isNotBlank()) item {
                TextButton(onClick = repository::disconnect, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text(stringResource(R.string.listenbrainz_disconnect))
                }
            }
        }
    }
}

@Composable
private fun ListenBrainzDetail(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ListenBrainzAccountHeader(state: ListenBrainzState, onProfile: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.padding(bottom = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.AccountCircle, null, Modifier.size(56.dp))
                Text(state.user, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(state.listenCount?.let { NumberFormat.getIntegerInstance().format(it) } ?: "—",
                    style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.listenbrainz_total), style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(onClick = onProfile, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.listenbrainz_view_profile))
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ListenBrainzSyncStatus(state: ListenBrainzState, paused: Boolean, onSync: () -> Unit) {
    val active = state.enabled && !paused
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.busy) LoadingIndicator(Modifier.size(28.dp))
                else Icon(if (active) Icons.Rounded.CheckCircle else Icons.Rounded.PauseCircle, null,
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(when {
                        !active -> R.string.listenbrainz_sync_paused
                        state.busy -> R.string.listenbrainz_syncing
                        state.queued > 0 -> R.string.listenbrainz_waiting
                        else -> R.string.listenbrainz_on
                    }), style = MaterialTheme.typography.titleSmall)
                    if (state.queued > 0) Text(stringResource(R.string.listenbrainz_queue, state.queued), style = MaterialTheme.typography.bodySmall)
                    else if (state.refreshedAt > 0) Text(stringResource(R.string.listenbrainz_refreshed,
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(java.util.Date(state.refreshedAt))),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (active) TextButton(onClick = onSync, enabled = !state.busy, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.listenbrainz_sync))
            }
        }
    }
}

@Composable
private fun ListenBrainzTrackRow(track: ListenBrainzTrack, online: Boolean, prominent: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        AvatarImage(url = track.artwork.takeIf { online }, contentDescription = null, emptyIcon = Icons.Rounded.MusicNote,
            showProgress = false, modifier = Modifier.size(if (prominent) 72.dp else 56.dp).clip(MaterialTheme.shapes.medium))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(track.title, style = if (prominent) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (track.release.isNotBlank()) Text(track.release, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (prominent)
                    MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
            if (!track.playingNow) track.listenedAt?.let {
                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(java.util.Date(it * 1000)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ListenBrainzTokenCard(
    token: String, onToken: (String) -> Unit, state: ListenBrainzState, paused: Boolean,
    onGetToken: () -> Unit, onConnect: () -> Unit
) {
    var reveal by remember { mutableStateOf(false) }
    SettingsCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.listenbrainz_connect), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.listenbrainz_token_detail), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = token, onValueChange = onToken, singleLine = true, enabled = !state.busy,
                label = { Text(stringResource(R.string.listenbrainz_token)) }, modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { reveal = !reveal }) {
                        Icon(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            stringResource(if (reveal) R.string.listenbrainz_hide_token else R.string.listenbrainz_show_token))
                    }
                })
            TextButton(onClick = onGetToken) { Text(stringResource(R.string.listenbrainz_get_token)) }
            Button(onClick = onConnect, enabled = !state.busy && !paused && token.isNotBlank(),
                shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                if (state.busy) LoadingIndicator(Modifier.size(24.dp))
                else Text(stringResource(R.string.listenbrainz_connect_button))
            }
        }
    }
}
