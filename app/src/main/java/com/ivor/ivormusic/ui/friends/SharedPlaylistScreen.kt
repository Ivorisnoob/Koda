package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.cloud.SharedPlaylistPage
import com.ivor.ivormusic.cloud.SharedPlaylists
import com.ivor.ivormusic.cloud.SharedSong
import com.ivor.ivormusic.data.PlaylistRepository
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.QueueDragHandle
import com.ivor.ivormusic.ui.components.QueueRowContainer
import com.ivor.ivormusic.ui.components.rememberQueueReorderState
import com.ivor.ivormusic.ui.components.queueRowKeys
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsCard
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.ui.settings.SettingsRow
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.launch

/**
 * A playlist several people keep together: whose each song is, dragging and
 * swiping to edit it as in the player's queue, and the people in it. Anyone in
 * it may edit; only who made it asks people in or takes them out.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SharedPlaylistScreen(playlist: String, onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends = state.friends
    val host = LocalFriendsHost.current ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runner = rememberFriendsRunner()
    val haptics = rememberKodaHaptics()
    val list = friends.playlists.firstOrNull { it.playlist == playlist }
    var page by remember(playlist) { mutableStateOf<SharedPlaylistPage?>(null) }
    // The songs as a finger left them, until every edit of them is saved.
    var held by remember { mutableStateOf<List<SharedSong>?>(null) }
    var saving by remember { mutableIntStateOf(0) }
    var gone by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<PlaylistSheet?>(null) }
    val listState = rememberLazyListState()
    LeaveWithoutFriends(state, onBack)

    suspend fun reread() {
        page = try {
            SharedPlaylists.read(playlist)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            page
        }
    }

    fun edit(change: (SharedPlaylistPage) -> SharedPlaylistPage?) {
        saving++
        scope.launch {
            try {
                val outcome = SharedPlaylists.edit(playlist, change)
                if (outcome is CloudFriends.Outcome.Refused) Toast.makeText(context, failureText(context, outcome.event), Toast.LENGTH_LONG).show()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, context.getString(R.string.friends_error_general), Toast.LENGTH_LONG).show()
            }
            reread()
            saving--
        }
    }

    LaunchedEffect(playlist, state.isOpen, list?.changedMs, list?.songs, list?.name) { if (list != null) reread() }
    LaunchedEffect(list == null, friends.ready) { if (list == null && friends.ready && page != null) gone = true }

    val songs = held ?: page?.songs.orEmpty()
    // Two people may have put the same song in: each row is its own.
    val keys = remember(songs) { rowKeys(songs) }
    val reorder = rememberQueueReorderState(
        listState, keys,
        onMove = { from, to ->
            val now = (held ?: page?.songs.orEmpty()).toMutableList()
            if (from in now.indices && to in now.indices) held = now.apply { add(to, removeAt(from)) }
        },
        onSettle = {
            val order = held?.let(::rowKeys)
            if (order != null) edit { was ->
                // What someone else added meanwhile stays, at the end.
                val place = order.withIndex().associate { (i, key) -> key to i }
                was.copy(songs = was.songs.zip(rowKeys(was.songs)).sortedBy { (_, key) -> place[key] ?: Int.MAX_VALUE }.map { it.first })
            }
        },
    )
    // An edit that ends says nothing of the one after it, nor of a drag begun meanwhile.
    val isSettled = saving == 0 && !reorder.isDragging
    LaunchedEffect(isSettled) { if (isSettled) held = null }
    fun items(all: List<SharedSong>): List<CloudLive.SendItem> = all.mapNotNull { CloudLive.SendItem.of(it.song) }

    SettingsDetailScaffold(
        title = list?.name?.ifBlank { null } ?: page?.name?.ifBlank { null } ?: stringResource(R.string.friends_playlist_untitled),
        onBack = onBack, listState = listState, itemSpacing = 2.dp,
    ) {
        if (list == null) {
            item(key = "gone") {
                if (gone || friends.ready) FriendsEmpty(
                    stringResource(R.string.friends_playlist_gone_title), stringResource(R.string.friends_playlist_gone_body),
                    mood = com.ivor.ivormusic.ui.components.CatMood.Puzzled,
                ) else FriendsLoading()
            }
            return@SettingsDetailScaffold
        }
        if (state.isOffline) item(key = "offline") {
            Box(Modifier.padding(bottom = 12.dp)) { CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.friends_offline)) }
        }
        item(key = "head") {
            PlaylistHead(
                list, friends, page?.summary.orEmpty(), hasSongs = songs.isNotEmpty(),
                onPeople = { sheet = PlaylistSheet.PEOPLE },
                onPlay = { host.play(items(songs), 0) },
                onShuffle = { host.play(items(songs).shuffled(), 0) },
            )
        }
        when {
            page == null -> item(key = "loading") { FriendsLoading(stringResource(R.string.friends_playlist_loading)) }
            songs.isEmpty() -> item(key = "empty") {
                FriendsEmpty(stringResource(R.string.friends_playlist_empty_title), stringResource(R.string.friends_playlist_empty_body))
            }
            else -> itemsIndexed(songs, key = { index, _ -> keys[index] }) { index, shared ->
                val key = keys[index]
                val dragging = reorder.isDragging(key)
                QueueRowContainer(
                    isDragging = dragging, dragOffset = reorder.offsetFor(key), removeEnabled = !reorder.isDragging,
                    onRemove = {
                        haptics.subtle()
                        held = without(songs, key)
                        edit { was -> was.copy(songs = without(was.songs, key)) }
                    },
                    modifier = if (dragging) Modifier else Modifier.animateItem(),
                ) {
                    val item = CloudLive.SendItem.of(shared.song)
                    FriendsRow(
                        shared.song.title, index, songs.size,
                        // By its place, since the same song may be in twice.
                        onClick = { if (item != null) host.play(items(songs), items(songs.take(index)).size) },
                        leading = { ItemArtwork(item, 48.dp) },
                        trailing = { QueueDragHandle(reorder, key, MaterialTheme.colorScheme.onSurfaceVariant) },
                    ) {
                        RowNote(shared.song.artist)
                        shared.addedBy?.let {
                            RowNote(stringResource(R.string.friends_added_by, friends.nameOf(it, context, list.names)), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        item(key = "more") {
            Column(Modifier.padding(top = 24.dp)) {
                SettingsCard {
                    if (list.isMine) SettingsRow(
                        Icons.Rounded.PersonAdd, stringResource(R.string.friends_playlist_invite_more), stringResource(R.string.friends_playlist_invite_note),
                        onClick = { sheet = PlaylistSheet.INVITE },
                    )
                    SettingsRow(
                        Icons.Rounded.Edit, stringResource(R.string.friends_playlist_edit), stringResource(R.string.friends_playlist_edit_note),
                        onClick = { sheet = PlaylistSheet.EDIT },
                    )
                    SettingsRow(
                        Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.friends_playlist_copy), stringResource(R.string.friends_playlist_copy_note),
                        onClick = {
                            val all = songs.map { it.song }
                            scope.launch { copyToOwn(context, list.name, page?.summary.orEmpty(), all) }
                        },
                    )
                    SettingsRow(
                        if (list.isMine) Icons.Rounded.Delete else Icons.AutoMirrored.Rounded.Logout,
                        stringResource(if (list.isMine) R.string.friends_playlist_delete else R.string.friends_playlist_leave),
                        stringResource(if (list.isMine) R.string.friends_playlist_delete_note else R.string.friends_playlist_leave_note),
                        onClick = { sheet = PlaylistSheet.LEAVE },
                        tint = MaterialTheme.colorScheme.error, titleColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (list != null) when (sheet) {
        PlaylistSheet.PEOPLE -> PeopleSheet(list, friends, onDismiss = { sheet = null }, onInvite = { sheet = PlaylistSheet.INVITE }) { account ->
            runner.run("playlist_remove_member", "playlist" to playlist, "account_id" to account, key = account)
        }
        PlaylistSheet.INVITE -> PickFriendsSheet(
            stringResource(R.string.friends_playlist_invite_more), stringResource(R.string.friends_invite),
            exclude = (list.members + list.invited).toSet(), onDismiss = { sheet = null },
        ) { chosen ->
            sheet = null
            runner.run("playlist_invite", "playlist" to playlist, "invite" to org.json.JSONArray(chosen))
        }
        PlaylistSheet.EDIT -> EditSheet(list.name, page?.summary.orEmpty(), onDismiss = { sheet = null }) { name, summary ->
            sheet = null
            edit { it.copy(name = name, summary = summary) }
        }
        PlaylistSheet.LEAVE -> CloudConfirm(
            if (list.isMine) Icons.Rounded.Delete else Icons.AutoMirrored.Rounded.Logout,
            stringResource(if (list.isMine) R.string.friends_playlist_delete_title else R.string.friends_playlist_leave_title, list.name),
            stringResource(if (list.isMine) R.string.friends_playlist_delete_body else R.string.friends_playlist_leave_body),
            stringResource(if (list.isMine) R.string.friends_delete else R.string.friends_leave),
            onDismiss = { sheet = null },
            onConfirm = {
                sheet = null
                runner.run(if (list.isMine) "playlist_delete" else "playlist_leave", "playlist" to playlist, onDone = onBack)
            },
            destructive = true,
        )
        null -> {}
    }
}

private fun rowKeys(songs: List<SharedSong>) = queueRowKeys(songs.map { it.song.id }, "song")

private fun without(songs: List<SharedSong>, key: String) = songs.zip(rowKeys(songs)).filter { it.second != key }.map { it.first }

private enum class PlaylistSheet { PEOPLE, INVITE, EDIT, LEAVE }

/** A copy among this device's own playlists, which nobody else changes. */
private suspend fun copyToOwn(context: android.content.Context, name: String, summary: String, songs: List<Song>) {
    val word = try {
        val own = PlaylistRepository(context.applicationContext)
        own.addSongsToPlaylist(
            own.createPlaylist(name.ifBlank { context.getString(R.string.friends_playlist_untitled) }, summary.takeIf { it.isNotBlank() }), songs,
        )
        R.string.friends_playlist_copied
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        R.string.friends_error_general
    }
    Toast.makeText(context, context.getString(word), Toast.LENGTH_SHORT).show()
}

@Composable
private fun PlaylistHead(
    list: FriendsState.SharedPlaylist,
    friends: FriendsState,
    summary: String,
    hasSongs: Boolean,
    onPeople: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(onClick = onPeople, color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                PictureStack(list.members.map { memberOf(it, list, friends, context) }, 40.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        pluralStringResource(R.plurals.friends_people, list.members.size.coerceAtLeast(1), list.members.size.coerceAtLeast(1)),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    )
                    RowNote(
                        if (list.invited.isNotEmpty()) pluralStringResource(R.plurals.friends_playlist_asked, list.invited.size, list.invited.size)
                        else pluralStringResource(R.plurals.friends_songs, list.songs, list.songs),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPlay, enabled = hasSongs, shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.friends_play), fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(onClick = onShuffle, enabled = hasSongs, shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Icon(Icons.Rounded.Shuffle, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.friends_shuffle), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A member as pictures take them; [Triple] of id, name and picture. */
private fun memberOf(id: String, list: FriendsState.SharedPlaylist, friends: FriendsState, context: android.content.Context): Triple<String, String, String?> =
    if (id == friends.me.accountId) Triple(id, friends.me.name, friends.me.picture)
    else Triple(id, friends.nameOf(id, context, list.names), friends.friend(id)?.picture)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeopleSheet(
    list: FriendsState.SharedPlaylist,
    friends: FriendsState,
    onDismiss: () -> Unit,
    onInvite: () -> Unit,
    onRemove: (String) -> Unit,
) {
    val context = LocalContext.current
    val host = LocalFriendsHost.current
    val people = list.members.map { it to false } + list.invited.map { it to true }
    AdaptiveModalSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(R.string.friends_playlist_people), Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            people.forEachIndexed { index, (id, isAsked) ->
                val member = memberOf(id, list, friends, context)
                val isFriend = friends.friend(id) != null
                FriendsRow(
                    if (id == friends.me.accountId) stringResource(R.string.friends_you) else member.second, index, people.size,
                    onClick = if (isFriend) {
                        {
                            onDismiss()
                            host?.go?.invoke(FriendsRoutes.friend(id))
                        }
                    } else null,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    leading = { FriendPicture(member.third, member.second, id, 44.dp) },
                    trailing = if (list.isMine && id != friends.me.accountId) {
                        { TextButton(onClick = { onRemove(id) }) { Text(stringResource(R.string.friends_remove)) } }
                    } else null,
                ) {
                    when {
                        isAsked -> RowNote(stringResource(R.string.friends_playlist_asked_one))
                        id == list.owner -> RowNote(stringResource(R.string.friends_playlist_owner))
                    }
                }
            }
            if (list.isMine) {
                Spacer(Modifier.size(12.dp))
                WideButton(stringResource(R.string.friends_playlist_invite_more), Icons.Rounded.PersonAdd, onClick = onInvite)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(name: String, summary: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var newName by rememberSaveable { mutableStateOf(name) }
    var newSummary by rememberSaveable { mutableStateOf(summary) }
    AdaptiveModalSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.friends_playlist_edit), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            NameField(newName, stringResource(R.string.friends_playlist_name)) { newName = it }
            OutlinedTextField(
                value = newSummary, onValueChange = { newSummary = it.take(300) }, label = { Text(stringResource(R.string.friends_playlist_summary)) },
                maxLines = 4, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            )
            WideButton(stringResource(R.string.friends_save), null, enabled = newName.isNotBlank()) { onSave(newName.trim(), newSummary.trim()) }
        }
    }
}

@Composable
internal fun NameField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(80)) }, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
}

/** Friends to ask along, for a playlist or a room. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickFriendsSheet(title: String, action: String, exclude: Set<String>, onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val chosen = remember { mutableStateSetOf<String>() }
    AdaptiveModalSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        PickerColumn { picker ->
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FriendPicker(state.friends, chosen, picker, exclude)
            WideButton(action, Icons.Rounded.PersonAdd, enabled = chosen.isNotEmpty()) { onPick(chosen.toList()) }
        }
    }
}

/** Making a shared playlist, empty or out of one the listener has ([songs]): a name, and who is in it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CreateSharedPlaylistSheet(songs: List<Song>, onDismiss: () -> Unit, name: String = "", summary: String = "") {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val chosen = remember { mutableStateSetOf<String>() }
    var title by rememberSaveable { mutableStateOf(name) }
    var busy by remember { mutableStateOf(false) }
    val left = songs.count { !com.ivor.ivormusic.cloud.CloudLibrary.travels(it) }
    AdaptiveModalSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        PickerColumn { picker ->
            Text(stringResource(R.string.friends_playlist_new), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.friends_playlist_new_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            NameField(title, stringResource(R.string.friends_playlist_name)) { title = it }
            if (left > 0) RowNote(pluralStringResource(R.plurals.friends_playlist_files, left, left), maxLines = 3)
            FriendPicker(state.friends, chosen, picker)
            WideButton(stringResource(R.string.friends_playlist_create), Icons.Rounded.Groups, busy = busy, enabled = title.isNotBlank()) {
                busy = true
                scope.launch {
                    val made = try {
                        SharedPlaylists.create(title, summary, songs, chosen.toList())
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                    busy = false
                    if (made == null) Toast.makeText(context, context.getString(R.string.friends_error_general), Toast.LENGTH_LONG).show()
                    else {
                        haptics.confirm()
                        onDismiss()
                        host?.go?.invoke(FriendsRoutes.playlist(made))
                    }
                }
            }
        }
    }
}
