package com.ivor.ivormusic.ui.friends

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsSharing
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.ui.settings.BigAction
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.LocalVideosOn
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import kotlinx.coroutines.delay

/** From how many friends on the list gets a field to find one. */
private const val SEARCH_FROM = 12

/**
 * Friends: what waits for an answer, who is listening now, everyone, and what
 * is shared with them. Everything else about friends is a page from here.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FriendsScreen(onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current ?: return
    val friends = state.friends
    val runner = rememberFriendsRunner()
    var query by rememberSaveable { mutableStateOf("") }
    // Whether to share, answered before the yes; until then it stands as it does for every new friend.
    val share = remember { mutableStateMapOf<String, Boolean>() }
    val newFriends by FriendsSharing.choice.collectAsStateWithLifecycle()

    SettingsDetailScaffold(title = stringResource(R.string.friends_title), onBack = onBack, itemSpacing = 2.dp) {
        if (state.access != CloudFriends.Access.OPEN) {
            item(key = "closed") {
                FriendsEmpty(
                    stringResource(R.string.friends_need_cloud_title), stringResource(R.string.friends_need_cloud_body),
                ) { BigAction(stringResource(R.string.friends_open_cloud), Icons.Rounded.PersonAdd, onClick = host.openCloud) }
            }
            return@SettingsDetailScaffold
        }
        if (!friends.ready) {
            item(key = "loading") { FriendsLoading() }
            return@SettingsDetailScaffold
        }
        if (state.isOffline) item(key = "offline") {
            Box(Modifier.padding(bottom = 12.dp)) { CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.friends_offline)) }
        }
        friends.room?.let { room -> item(key = "room") { RoomCard(room, onOpen = host.openRoom) } }
        asks(friends, host, runner, share, newFriends.on)
        // The first thing to do with friends. In a room already, its card above is the way in.
        if (friends.room == null && friends.friends.isNotEmpty()) item(key = "together") {
            Box(Modifier.padding(bottom = 12.dp)) {
                BigAction(togetherLabel(), Icons.Rounded.Groups, onClick = { host.startRoom(null) })
            }
        }

        if (friends.friends.isEmpty()) {
            item(key = "empty") {
                FriendsEmpty(stringResource(R.string.friends_empty_title), stringResource(R.string.friends_empty_body)) {
                    BigAction(stringResource(R.string.friends_add), Icons.Rounded.PersonAdd, onClick = { host.go(FriendsRoutes.ADD) })
                }
            }
        } else {
            val listening = friends.listeningNow
            if (listening.isNotEmpty()) {
                item(key = "listeningTitle") { FriendsHeader(stringResource(R.string.friends_listening_now)) }
                item(key = "listening") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 4.dp)) {
                        items(listening, key = { it.accountId }) { friend ->
                            ListeningCard(friend, onOpen = { host.go(FriendsRoutes.friend(friend.accountId)) }, onPlay = { host.playOrOpen(it) })
                        }
                    }
                }
            }
            item(key = "friendsTitle") {
                FriendsHeader(pluralStringResource(R.plurals.friends_count, friends.friends.size, friends.friends.size)) {
                    FilledTonalButton(onClick = { host.go(FriendsRoutes.ADD) }) {
                        Icon(Icons.Rounded.PersonAdd, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.friends_add_short))
                    }
                }
            }
            if (friends.friends.size >= SEARCH_FROM) item(key = "search") {
                SearchField(query, { query = it }, stringResource(R.string.friends_search), Modifier.padding(bottom = 10.dp))
            }
            val shown = friends.matching(query)
            if (shown.isEmpty()) item(key = "nobody") {
                Text(
                    stringResource(R.string.friends_search_none, query.trim()),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
            itemsIndexed(shown, key = { _, it -> "friend:${it.accountId}" }) { index, friend ->
                PersonRow(friend, index, shown.size, Modifier.animateItem()) { host.go(FriendsRoutes.friend(friend.accountId)) }
            }
        }
        together(friends, host)
        mine(friends, host)
    }
}

/** What waits for a yes or a no, newest kinds of company first. */
private fun LazyListScope.asks(
    friends: FriendsState,
    host: FriendsHost,
    runner: FriendsRunner,
    share: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>,
    newFriendsSee: Boolean,
) {
    items(friends.roomInvites, key = { "askRoom:${it.room}" }) { invite ->
        val from = friends.friend(invite.from)
        RoomInviteCard(friends, invite, from, runner, Modifier.animateItem().padding(bottom = 10.dp))
    }
    items(friends.incoming, key = { "askRequest:${it.requestId}" }) { request ->
        val name = request.name.ifBlank { stringResource(R.string.friends_someone) }
        val shares = share[request.requestId] ?: newFriendsSee
        AskCard(
            title = if (request.isReadable) stringResource(R.string.friends_notice_request, name) else stringResource(R.string.friends_request_unreadable),
            body = listOfNotNull(request.username?.let { "@$it" }, request.note.takeIf { it.isNotBlank() }?.let { "“$it”" }).joinToString("\n"),
            yes = stringResource(R.string.friends_accept),
            no = stringResource(R.string.friends_decline),
            enabled = request.isReadable,
            busy = runner.busy == request.requestId,
            onYes = {
                runner.run("accept_request", "request_id" to request.requestId, "share" to shares, key = request.requestId)
            },
            onNo = { runner.run("decline_request", "request_id" to request.requestId, key = request.requestId) },
            leading = { FriendPicture(request.picture, name, request.requestId, 56.dp) },
            modifier = Modifier.animateItem().padding(bottom = 10.dp),
        ) {
            if (request.isReadable) ShareChoice(name, shares) { share[request.requestId] = it }
        }
    }
    items(friends.playlistInvites, key = { "askPlaylist:${it.playlist}" }) { invite ->
        val context = LocalContext.current
        AskCard(
            title = stringResource(R.string.friends_playlist_invite, friends.nameOf(invite.from, context), invite.name),
            body = pluralStringResource(R.plurals.friends_songs, invite.songs, invite.songs),
            yes = stringResource(R.string.friends_join),
            busy = runner.busy == invite.playlist,
            onYes = {
                runner.run("playlist_answer", "playlist" to invite.playlist, "join" to true, key = invite.playlist) {
                    host.go(FriendsRoutes.playlist(invite.playlist))
                }
            },
            onNo = { runner.run("playlist_answer", "playlist" to invite.playlist, "join" to false, key = invite.playlist) },
            leading = { RowMark(Icons.AutoMirrored.Rounded.QueueMusic) },
            modifier = Modifier.animateItem().padding(bottom = 10.dp),
        )
    }
    items(friends.blendInvites, key = { "askBlend:${it.blend}" }) { invite ->
        val from = friends.friend(invite.from)
        val name = from?.name ?: stringResource(R.string.friends_someone)
        AskCard(
            title = stringResource(R.string.friends_notice_blend, name),
            body = stringResource(R.string.friends_blend_invite_body, name),
            yes = stringResource(R.string.friends_blend_yes),
            busy = runner.busy == invite.blend,
            onYes = {
                runner.run("blend_answer", "blend" to invite.blend, "join" to true, key = invite.blend) { host.go(FriendsRoutes.blend(invite.blend)) }
            },
            onNo = { runner.run("blend_answer", "blend" to invite.blend, "join" to false, key = invite.blend) },
            leading = { FriendPicture(from?.picture, name, invite.from, 56.dp) },
            modifier = Modifier.animateItem().padding(bottom = 10.dp),
        )
    }
}

/** Playlists and blends shared with friends, and what they sent. */
private fun LazyListScope.together(friends: FriendsState, host: FriendsHost) {
    val hasSent = friends.received.isNotEmpty()
    if (friends.playlists.isEmpty() && friends.blends.isEmpty() && !hasSent) return
    item(key = "togetherTitle") { FriendsHeader(stringResource(R.string.friends_together)) }
    val count = friends.playlists.size + friends.blends.size + if (hasSent) 1 else 0
    if (hasSent) item(key = "received") {
        val last = friends.received.first()
        val from = friends.friend(last.from)?.name ?: last.name.ifBlank { stringResource(R.string.friends_someone) }
        FriendsRow(
            stringResource(R.string.friends_received), 0, count,
            onClick = { host.go(FriendsRoutes.RECEIVED) },
            leading = { RowMark(Icons.Rounded.Inbox, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) },
            trailing = { CountBadge(friends.unseen.size) },
        ) { RowNote(stringResource(R.string.friends_received_last, last.item.title, from)) }
    }
    val before = if (hasSent) 1 else 0
    itemsIndexed(friends.blends, key = { _, it -> "blend:${it.blend}" }) { index, blend ->
        val with = friends.friend(blend.with)
        val name = with?.name ?: stringResource(R.string.friends_someone)
        FriendsRow(
            stringResource(R.string.friends_blend_with, name), before + index, count,
            onClick = { host.go(FriendsRoutes.blend(blend.blend)) },
            leading = { PictureStack(listOf(Triple(friends.me.accountId, friends.me.name, friends.me.picture), Triple(blend.with, name, with?.picture)), 34.dp) },
        ) {
            RowNote(
                if (blend.isReady) stringResource(R.string.friends_blend_match, blend.matchPercent)
                else stringResource(R.string.friends_blend_waiting, name)
            )
        }
    }
    itemsIndexed(friends.playlists, key = { _, it -> "playlist:${it.playlist}" }) { index, list ->
        FriendsRow(
            list.name.ifBlank { stringResource(R.string.friends_playlist_untitled) }, before + friends.blends.size + index, count,
            onClick = { host.go(FriendsRoutes.playlist(list.playlist)) },
            leading = { RowMark(Icons.AutoMirrored.Rounded.QueueMusic) },
        ) { RowNote(sharedPlaylistLine(list)) }
    }
}

@Composable
fun sharedPlaylistLine(list: FriendsState.SharedPlaylist): String {
    val songs = pluralStringResource(R.plurals.friends_songs, list.songs, list.songs)
    val people = list.members.size.coerceAtLeast(1)
    return stringResource(R.string.friends_dot, songs, pluralStringResource(R.plurals.friends_people, people, people))
}

/** The listener's own card and who sees what. */
private fun LazyListScope.mine(friends: FriendsState, host: FriendsHost) {
    item(key = "mineTitle") { FriendsHeader(stringResource(R.string.friends_you)) }
    item(key = "me") {
        val me = friends.me
        FriendsRow(
            me.name.ifBlank { stringResource(R.string.friends_your_card) }, 0, 3,
            onClick = { host.go(FriendsRoutes.ME) },
            leading = { FriendPicture(me.picture, me.name, me.accountId, 48.dp) },
        ) { RowNote(me.username?.let { "@$it" } ?: stringResource(R.string.friends_no_username)) }
    }
    item(key = "privacy") {
        FriendsRow(
            stringResource(R.string.friends_privacy), 1, 3,
            onClick = { host.go(FriendsRoutes.PRIVACY) },
            leading = { RowMark(if (friends.me.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Shield) },
        ) { RowNote(whoSees(friends)) }
    }
    item(key = "code") {
        FriendsRow(
            stringResource(R.string.friends_your_code), 2, 3,
            onClick = { host.go(FriendsRoutes.ADD) },
            leading = { RowMark(Icons.Rounded.QrCode2) },
        ) { RowNote(stringResource(R.string.friends_your_code_note)) }
    }
}

/** Who sees what this account plays, in one sentence. */
@Composable
fun whoSees(friends: FriendsState): String {
    val shared = friends.friends.count { it.sharing }
    val choice by FriendsSharing.choice.collectAsStateWithLifecycle()
    return when {
        friends.me.hidden -> stringResource(R.string.friends_hidden_now)
        shared == 0 && choice.on && choice.isDecided -> stringResource(R.string.friends_shared_new)
        shared == 0 -> stringResource(R.string.friends_shared_nobody)
        else -> pluralStringResource(R.plurals.friends_shared_with, shared, shared)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FriendsLoading(text: String = stringResource(R.string.friends_loading)) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 72.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LoadingIndicator(Modifier.size(56.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Whether every new friend sees what is played, beside each way of making one. Koda goes by it only
 * once it has been seen, so it says in plain words what is shown and to whom.
 */
@Composable
fun NewFriendsSee(modifier: Modifier = Modifier) {
    val choice by FriendsSharing.choice.collectAsStateWithLifecycle()
    val hasFriends = CloudFriends.state.collectAsStateWithLifecycle().value.friends.friends.isNotEmpty()
    // Long enough to have been read past, not only scrolled by.
    LaunchedEffect(Unit) {
        delay(1_000)
        FriendsSharing.shown()
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        checked = choice.on, onCheckedChange = FriendsSharing::choose,
        color = colors.surfaceContainer, contentColor = colors.onSurface,
        shape = RoundedCornerShape(28.dp), modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (choice.on) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null, Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.friends_new_see), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(
                        if (!choice.on) R.string.friends_new_see_off
                        else if (LocalVideosOn.current) R.string.friends_new_see_on_videos else R.string.friends_new_see_on
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (hasFriends) Text(stringResource(R.string.friends_new_see_others), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = choice.on, onCheckedChange = null)
        }
    }
}

/** The choice that comes with a yes: whether they see what you play. [name] is null while it isn't known. */
@Composable
fun ShareChoice(name: String?, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Surface(
        checked = on, onCheckedChange = onChange,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(20.dp), modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.friends_share_choice), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                RowNote(
                    if (name == null) stringResource(if (on) R.string.friends_share_them_on else R.string.friends_share_them_off)
                    else stringResource(if (on) R.string.friends_share_choice_on else R.string.friends_share_choice_off, name),
                    maxLines = 3,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

/** One friend in the list: who, and what they are on or were on. */
@Composable
fun PersonRow(friend: FriendsState.Friend, index: Int, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val now = friend.now?.takeIf { it.isPlaying }
    FriendsRow(
        friend.name.ifBlank { stringResource(R.string.friends_someone) }, index, count, modifier.animateContentSize(),
        onClick = onClick,
        leading = { FriendPicture(friend.picture, friend.name, friend.accountId, 48.dp, listening = now != null) },
        trailing = if (friend.sharing) {
            {
                Icon(
                    Icons.Rounded.Visibility, stringResource(R.string.friends_sees_you), Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else null,
    ) {
        val last = friend.activity?.recent?.firstOrNull()
        when {
            friend.isForked -> RowNote(stringResource(R.string.friends_forked_short), color = MaterialTheme.colorScheme.error)
            now != null -> ListeningLine(now)
            last != null -> RowNote(stringResource(R.string.friends_dot, last.item.title, timeAgo(last.playedMs)))
            friend.username != null -> RowNote("@${friend.username}")
            else -> RowNote(stringResource(R.string.friends_since, timeAgo(friend.sinceMs)))
        }
    }
}

/** A friend and the song they are on, moving along with them. */
@Composable
fun ListeningCard(friend: FriendsState.Friend, onOpen: () -> Unit, onPlay: (com.ivor.ivormusic.cloud.CloudLive.SendItem) -> Unit, modifier: Modifier = Modifier) {
    val now = friend.now ?: return
    val item = now.item ?: return
    Surface(
        onClick = onOpen, color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(28.dp),
        modifier = modifier.width(196.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Box {
                ItemArtwork(item, 172.dp, corner = 20.dp)
                FriendPicture(
                    friend.picture, friend.name, friend.accountId, 52.dp,
                    Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 6.dp), listening = true,
                )
                FilledIconButton(
                    onClick = { onPlay(item) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(44.dp),
                ) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.friends_play_item, item.title)) }
            }
            Spacer(Modifier.height(10.dp))
            Text(friend.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                item.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            FriendProgress(now)
        }
    }
}

/** An invitation to listen or watch along, answered here. */
@Composable
fun RoomInviteCard(
    friends: FriendsState,
    invite: FriendsState.RoomInvite,
    from: FriendsState.Friend?,
    runner: FriendsRunner,
    modifier: Modifier = Modifier,
) {
    val host = LocalFriendsHost.current
    val name = from?.name ?: stringResource(R.string.friends_someone)
    val inRoom = friends.room != null
    AskCard(
        title = stringResource(if (invite.item?.kind == "video") R.string.friends_room_invite_video else R.string.friends_notice_room, name),
        body = listOfNotNull(
            invite.title.takeIf { it.isNotBlank() },
            invite.item?.let { itemLine(it) },
            stringResource(R.string.friends_room_leaves_other).takeIf { inRoom },
        ).joinToString("\n"),
        yes = stringResource(R.string.friends_join),
        busy = runner.busy == invite.room,
        onYes = {
            // One room at a time: the other is left first.
            if (inRoom) CloudRoom.leave()
            runner.run("room_answer", "room" to invite.room, "join" to true, key = invite.room) { host?.openRoom?.invoke() }
        },
        onNo = { runner.run("room_answer", "room" to invite.room, "join" to false, key = invite.room) },
        leading = {
            if (from != null) FriendPicture(from.picture, name, invite.from, 56.dp, listening = true) else RowMark(Icons.Rounded.Groups)
        },
        modifier = modifier,
    )
}

/** The room this device is in, as a way back to it. */
@Composable
fun RoomCard(room: FriendsState.Room, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onOpen, color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(32.dp), modifier = modifier.fillMaxWidth().padding(bottom = 10.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (room.isJoined) R.string.friends_room_in else R.string.friends_room_joining),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        room.title.ifBlank { stringResource(R.string.friends_room_untitled) },
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                PictureStack(room.members.map { Triple(it.accountId, it.name, it.picture) }, 40.dp)
            }
            room.state?.current?.item?.let { item ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ItemArtwork(item, 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
