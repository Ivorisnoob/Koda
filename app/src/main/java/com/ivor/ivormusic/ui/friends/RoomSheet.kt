package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhonelinkOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.queueRowKeys
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsCard
import com.ivor.ivormusic.ui.settings.SettingsRow
import com.ivor.ivormusic.ui.settings.SettingsToggleRow
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.launch
import org.json.JSONArray

private const val TITLE_BYTES = 64
private const val CHAT_BYTES = 500

/** Below this height the sheet keeps to its name, its tabs and what is in them. */
private val SHORT = 520.dp

private enum class RoomTab { CHAT, NEXT, PEOPLE }

/**
 * The room: what is on in it, a short chat, what comes next, and the people.
 * Reactions stay at the foot over every tab, since they are what one reaches
 * for in the middle of a song. It closes by itself when the room is over.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoomSheet(onDismiss: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val here by CloudRoom.state.collectAsStateWithLifecycle()
    val room = state.friends.room
    var tab by rememberSaveable { mutableStateOf(RoomTab.CHAT) }
    var asked by remember { mutableStateOf(room != null) }
    val answering = "room_answer" in state.friends.busy || "room_start" in state.friends.busy
    LaunchedEffect(room == null, answering) {
        if (room != null) asked = true
        else if (asked && !answering) onDismiss()
        else if (!answering) {
            // Opened on the way into one that never came.
            kotlinx.coroutines.delay(20_000)
            onDismiss()
        }
    }
    AdaptiveModalSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        if (room == null || !room.isJoined) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FriendsLoading(stringResource(R.string.friends_room_joining))
                if (room != null) TextButton(onClick = {
                    CloudRoom.leave()
                    onDismiss()
                }) { Text(stringResource(R.string.friends_room_leave)) }
            }
            return@AdaptiveModalSheet
        }
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(0.94f).imePadding()) {
            // With the keyboard up, or a phone on its side, the tab's own
            // content needs the height more than what is on does.
            val isShort = maxHeight < SHORT
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoomHead(room, isShort)
                    AnimatedVisibility(!isShort) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            RoomTrouble(room, here)
                            RoomNow(room)
                        }
                    }
                    TabRow(tab) { tab = it }
                }
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        RoomTab.CHAT -> Chat(room, Modifier.fillMaxSize())
                        RoomTab.NEXT -> UpNext(room, state.friends, Modifier.fillMaxSize())
                        RoomTab.PEOPLE -> People(room, state.friends, onDismiss, Modifier.fillMaxSize())
                    }
                }
                Column(
                    Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimatedVisibility(!isShort || tab != RoomTab.CHAT) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) { ReactionRow(Modifier.padding(4.dp)) }
                    }
                    if (tab == RoomTab.CHAT) ChatField()
                }
            }
            RoomReactions(Modifier.matchParentSize())
        }
    }
}

@Composable
private fun RoomHead(room: FriendsState.Room, isShort: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                room.title.ifBlank { stringResource(R.string.friends_room_untitled) },
                style = if (isShort) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black, maxLines = if (isShort) 1 else 2, overflow = TextOverflow.Ellipsis,
            )
            if (!isShort) Text(
                if (room.isHosting) stringResource(R.string.friends_room_you_host) else stringResource(R.string.friends_room_hosted_by, room.hostName),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PictureStack(room.members.map { Triple(it.accountId, it.name, it.picture) }, if (isShort) 32.dp else 44.dp)
    }
}

/** Why this phone isn't playing along, and the way back. */
@Composable
private fun RoomTrouble(room: FriendsState.Room, here: CloudRoom.State) {
    val back = stringResource(R.string.friends_room_back_in_step) to { CloudRoom.release() }
    val tone = MaterialTheme.colorScheme.tertiaryContainer
    Box(Modifier.fillMaxWidth().animateContentSize().semantics { liveRegion = LiveRegionMode.Polite }) {
        when {
            here.unplayable != null -> CloudNote(
                Icons.Rounded.Sync, stringResource(R.string.friends_room_unplayable), tone,
                action = stringResource(R.string.friends_try_again) to { CloudRoom.tryAgain() },
            )
            here.held == CloudRoom.Held.PAUSED -> CloudNote(Icons.Rounded.StopCircle, stringResource(R.string.friends_room_paused_here), tone, action = back)
            here.held == CloudRoom.Held.INTERRUPTED -> CloudNote(Icons.Rounded.StopCircle, stringResource(R.string.friends_room_interrupted), tone, action = back)
            here.held == CloudRoom.Held.HEADPHONES -> CloudNote(Icons.Rounded.Headphones, stringResource(R.string.friends_room_headphones), tone, action = back)
            here.held == CloudRoom.Held.NO_PLAYER -> CloudNote(
                Icons.Rounded.Sync, stringResource(R.string.friends_room_is_video), tone, action = stringResource(R.string.friends_room_watch) to { CloudRoom.release() },
            )
            here.isOnlyHere -> CloudNote(Icons.Rounded.PhonelinkOff, stringResource(R.string.friends_room_only_here), tone)
            room.members.size <= 1 -> CloudNote(
                Icons.Rounded.Groups,
                if (room.invited.isEmpty()) stringResource(R.string.friends_room_nobody) else stringResource(R.string.friends_room_waiting),
            )
        }
    }
}

/** What is on, with the room's own clock under it. */
@Composable
private fun RoomNow(room: FriendsState.Room) {
    val host = LocalFriendsHost.current
    val playing = room.state
    val item = playing?.current?.item
    if (item == null) {
        CloudNote(Icons.Rounded.Groups, stringResource(if (room.canControl) R.string.friends_room_silent_you else R.string.friends_room_silent))
        return
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { host?.openPlayer?.invoke() }, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
        shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemArtwork(item, 60.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                com.ivor.ivormusic.ui.components.PlayingBars(playing = playing.isPlaying, color = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
            if (item.durationMs > 0) {
                val clock = rememberServerNow(playing.isPlaying)
                LinearProgressIndicator(
                    progress = { (playing.positionAt(clock.value).toFloat() / item.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}, color = colors.onPrimaryContainer,
                    trackColor = colors.onPrimaryContainer.copy(alpha = 0.2f), drawStopIndicator = {},
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TabRow(tab: RoomTab, onTab: (RoomTab) -> Unit) {
    val haptics = rememberKodaHaptics()
    val labels = listOf(
        RoomTab.CHAT to R.string.friends_room_chat, RoomTab.NEXT to R.string.friends_room_next, RoomTab.PEOPLE to R.string.friends_room_people,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        labels.forEachIndexed { index, (one, label) ->
            ToggleButton(
                checked = tab == one,
                onCheckedChange = {
                    if (tab != one) {
                        haptics.tick()
                        onTab(one)
                    }
                },
                modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp),
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun Chat(room: FriendsState.Room, modifier: Modifier) {
    val me = room.members.firstOrNull { it.isMe }?.accountId
    if (room.chat.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.friends_room_chat_empty), Modifier.padding(32.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val messages = room.chat.asReversed()
    // Counted from the oldest. Only so many are kept, so neither how many
    // there are nor a message's place among them says which one it is.
    val keys = remember(room.chat) { queueRowKeys(room.chat.map { "${it.from}:${it.atMs}" }, "chat").asReversed() }
    val list = rememberLazyListState()
    LaunchedEffect(keys.first()) { if (list.firstVisibleItemIndex <= 1) list.animateScrollToItem(0) }
    LazyColumn(
        modifier, state = list, reverseLayout = true, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(messages, key = { index, _ -> keys[index] }) { index, message ->
            val mine = message.from == me
            // Their name and picture once for a run of messages; the list is newest first.
            val startsRun = messages.getOrNull(index + 1)?.from != message.from
            val member = room.member(message.from)
            val colors = MaterialTheme.colorScheme
            Row(
                Modifier.fillMaxWidth().animateItem().padding(top = if (startsRun) 8.dp else 0.dp),
                horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top,
            ) {
                if (!mine) {
                    if (startsRun) FriendPicture(member?.picture, member?.name.orEmpty(), message.from, 32.dp) else Spacer(Modifier.width(32.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    if (startsRun && !mine) Text(
                        member?.name?.ifBlank { null } ?: stringResource(R.string.friends_someone), style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold, color = colors.primary, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                    )
                    Surface(
                        color = if (mine) colors.primary else colors.surfaceContainerHighest, contentColor = if (mine) colors.onPrimary else colors.onSurface,
                        shape = RoundedCornerShape(
                            topStart = if (!mine && startsRun) 6.dp else 22.dp, topEnd = if (mine && startsRun) 6.dp else 22.dp, bottomEnd = 22.dp, bottomStart = 22.dp,
                        ),
                        modifier = Modifier.widthIn(max = 280.dp),
                    ) { Text(message.text, Modifier.padding(horizontal = 14.dp, vertical = 9.dp), style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    }
}

@Composable
private fun ChatField() {
    var text by rememberSaveable { mutableStateOf("") }
    val haptics = rememberKodaHaptics()
    fun send() {
        val said = text.trim()
        if (said.isEmpty()) return
        haptics.tick()
        CloudFriends.send("room_chat", "text" to said)
        text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = clipBytes(it, CHAT_BYTES) }, modifier = Modifier.weight(1f), maxLines = 3,
            placeholder = { Text(stringResource(R.string.friends_room_say)) }, shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
        )
        FilledIconButton(onClick = ::send, enabled = text.isNotBlank(), modifier = Modifier.size(56.dp)) {
            Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.friends_send))
        }
    }
}

/** The host's queue, with who put each song there; anyone who may control can move one up or take it out. */
@Composable
private fun UpNext(room: FriendsState.Room, friends: FriendsState, modifier: Modifier) {
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val queue = room.state?.queue.orEmpty()
    // The rows' ids are another phone's word: one said twice must not end the list.
    val keys = remember(queue) { queueRowKeys(queue.map { it.occurrenceId }, "next") }
    fun ask(ask: CloudRoom.Ask) {
        haptics.tick()
        CloudRoom.change(ask)
    }
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item {
            Text(
                stringResource(if (room.canControl) R.string.friends_room_next_you else R.string.friends_room_next_host), Modifier.padding(bottom = 10.dp, start = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (queue.isEmpty()) item {
            Text(
                stringResource(R.string.friends_room_next_empty), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(queue, key = { index, _ -> keys[index] }) { index, entry ->
            FriendsRow(
                entry.item.title, index, queue.size, Modifier.animateItem(), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                leading = { ItemArtwork(entry.item, 44.dp) },
                trailing = if (room.canControl) {
                    {
                        val occurrence = CloudLive.uuid(entry.occurrenceId)
                        if (index > 0) IconButton(onClick = { occurrence?.let { ask(CloudRoom.Ask.Move(it, 0)) } }) {
                            Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.friends_room_play_next))
                        }
                        IconButton(onClick = { occurrence?.let { ask(CloudRoom.Ask.Remove(it)) } }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.friends_remove), Modifier.size(20.dp))
                        }
                    }
                } else null,
            ) {
                RowNote(entry.item.artist)
                entry.addedBy?.let { RowNote(stringResource(R.string.friends_added_by, friends.nameOf(it, context)), color = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}

@Composable
private fun People(room: FriendsState.Room, friends: FriendsState, onDismiss: () -> Unit, modifier: Modifier) {
    val runner = rememberFriendsRunner()
    val context = LocalContext.current
    var inviting by remember { mutableStateOf(false) }
    var handing by remember { mutableStateOf<FriendsState.Member?>(null) }
    var ending by remember { mutableStateOf(false) }
    val people = room.members.size + room.invited.size
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(room.members, key = { _, it -> "member:${it.accountId}" }) { index, member ->
            FriendsRow(
                if (member.isMe) stringResource(R.string.friends_you) else member.name.ifBlank { stringResource(R.string.friends_someone) }, index, people,
                Modifier.animateItem(), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                leading = { FriendPicture(member.picture, member.name, member.accountId, 44.dp, listening = room.state?.isPlaying == true) },
                trailing = when {
                    member.accountId == room.host -> {
                        { Icon(Icons.Rounded.Star, stringResource(R.string.friends_room_host), tint = MaterialTheme.colorScheme.primary) }
                    }
                    room.isHosting -> {
                        { TextButton(onClick = { handing = member }) { Text(stringResource(R.string.friends_room_make_host)) } }
                    }
                    else -> null
                },
            ) { if (member.accountId == room.host) RowNote(stringResource(R.string.friends_room_host)) }
        }
        itemsIndexed(room.invited, key = { _, it -> "invited:$it" }) { index, id ->
            val friend = friends.friend(id)
            FriendsRow(
                friends.nameOf(id, context), room.members.size + index, people, Modifier.animateItem(), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                leading = { FriendPicture(friend?.picture, friend?.name.orEmpty(), id, 44.dp) },
            ) { RowNote(stringResource(R.string.friends_room_invited)) }
        }
        item(key = "more") {
            Column(Modifier.padding(top = 14.dp)) {
                SettingsCard {
                    if (room.isHosting) {
                        SettingsRow(
                            Icons.Rounded.PersonAdd, stringResource(R.string.friends_playlist_invite_more), stringResource(R.string.friends_room_invite_note),
                            onClick = { inviting = true },
                        )
                        SettingsToggleRow(
                            Icons.Rounded.TouchApp, stringResource(R.string.friends_room_open_control), stringResource(R.string.friends_room_open_control_note),
                            enabled = room.openControl, onToggle = { CloudRoom.setOpenControl(it) },
                        )
                    }
                    SettingsRow(
                        Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.friends_room_leave),
                        stringResource(if (room.isHosting && room.members.size > 1) R.string.friends_room_leave_host_note else R.string.friends_room_leave_note),
                        onClick = {
                            if (room.isHosting && room.members.size > 1) ending = true
                            else {
                                CloudRoom.leave(end = room.isHosting)
                                onDismiss()
                            }
                        },
                        tint = MaterialTheme.colorScheme.error, titleColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
    if (inviting) PickFriendsSheet(
        stringResource(R.string.friends_playlist_invite_more), stringResource(R.string.friends_invite),
        exclude = room.members.mapTo(HashSet()) { it.accountId } + room.invited, onDismiss = { inviting = false },
    ) { chosen ->
        inviting = false
        runner.run("room_invite", "invite" to JSONArray(chosen))
    }
    handing?.let { member ->
        CloudConfirm(
            Icons.Rounded.Star, stringResource(R.string.friends_room_hand_title, member.name), stringResource(R.string.friends_room_hand_body, member.name),
            stringResource(R.string.friends_room_make_host), onDismiss = { handing = null },
            onConfirm = {
                handing = null
                runner.run("room_give_host", "account_id" to member.accountId)
            },
        )
    }
    if (ending) CloudConfirm(
        Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.friends_room_end_title), stringResource(R.string.friends_room_end_body),
        stringResource(R.string.friends_room_end), onDismiss = { ending = false },
        onConfirm = {
            ending = false
            CloudRoom.leave(end = true)
            onDismiss()
        },
        destructive = true,
    )
}

/**
 * Starting a room: who to ask along and who may touch what plays. It begins
 * with [item], what is on now, when there is something.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartRoomSheet(first: String?, item: CloudLive.SendItem?, onDismiss: () -> Unit, onStarted: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val chosen = remember { mutableStateSetOf<String>().apply { first?.let(::add) } }
    val mine = state.friends.me.name
    var title by rememberSaveable { mutableStateOf(if (mine.isBlank()) "" else context.getString(R.string.friends_room_default, mine)) }
    var open by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val video = item?.kind == "video"
    AdaptiveModalSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        PickerColumn { picker ->
            Text(
                if (item == null) togetherLabel()
                else stringResource(if (video) R.string.friends_watch_together else R.string.friends_listen_together),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (item != null) ItemArtwork(item, 48.dp)
                Text(
                    if (item == null) stringResource(R.string.friends_room_start_empty) else stringResource(R.string.friends_room_start_with, itemLine(item)),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
            }
            NameField(title, stringResource(R.string.friends_room_name)) { title = clipBytes(it, TITLE_BYTES) }
            FriendPicker(state.friends, chosen, picker)
            SettingsCard {
                SettingsToggleRow(
                    Icons.Rounded.TouchApp, stringResource(R.string.friends_room_open_control), stringResource(R.string.friends_room_open_control_note),
                    enabled = open, onToggle = { open = it },
                )
            }
            WideButton(
                if (chosen.isEmpty()) stringResource(R.string.friends_room_start) else pluralStringResource(R.plurals.friends_room_start_friends, chosen.size, chosen.size),
                Icons.Rounded.Groups, Modifier.heightIn(min = 60.dp), busy = busy,
            ) {
                busy = true
                scope.launch {
                    val outcome = CloudFriends.finish(
                        "room_start", "title" to title.trim(), "item" to item?.toJson(), "invite" to JSONArray(chosen.toList()), "open_control" to open,
                    )
                    busy = false
                    when (outcome) {
                        CloudFriends.Outcome.Done -> {
                            haptics.confirm()
                            onStarted()
                        }
                        // A room is for now: one that opens an hour later is no use to anybody.
                        CloudFriends.Outcome.Waiting -> {
                            CloudRoom.leave(end = true)
                            Toast.makeText(context, context.getString(R.string.friends_room_offline), Toast.LENGTH_LONG).show()
                        }
                        is CloudFriends.Outcome.Refused -> Toast.makeText(context, failureText(context, outcome.event), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
}
