package com.ivor.ivormusic.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsCard
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.ui.settings.SettingsRow

/**
 * A friend: who they are, what they are on, what there is to do with them, and
 * what the two have together. Ending it is at the very bottom.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FriendScreen(accountId: String, onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends = state.friends
    val host = LocalFriendsHost.current ?: return
    val runner = rememberFriendsRunner()
    val friend = friends.friend(accountId)
    var asking by remember { mutableStateOf<Ending?>(null) }
    LeaveWithoutFriends(state, onBack)

    SettingsDetailScaffold(title = "", onBack = onBack, itemSpacing = 2.dp) {
        if (friend == null) {
            item(key = "gone") {
                if (friends.ready) FriendsEmpty(stringResource(R.string.friends_gone_title), stringResource(R.string.friends_gone_body), mood = com.ivor.ivormusic.ui.components.CatMood.Puzzled)
                else FriendsLoading()
            }
            return@SettingsDetailScaffold
        }
        val now = friend.now
        item(key = "header") { FriendHeader(friend) }
        if (friend.isForked) item(key = "forked") {
            Box(Modifier.padding(vertical = 8.dp)) {
                CloudNote(
                    Icons.Rounded.GppMaybe, stringResource(R.string.friends_forked, friend.name), MaterialTheme.colorScheme.errorContainer,
                    action = stringResource(R.string.friends_safety) to { host.go(FriendsRoutes.safety(accountId)) },
                )
            }
        }
        item(key = "actions") {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { host.startRoom(accountId) }, enabled = !friend.isForked,
                    shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                ) { ActionLabel(Icons.Rounded.Groups, stringResource(R.string.friends_listen_together)) }
                FilledTonalButton(
                    onClick = {
                        val blend = friends.blends.firstOrNull { it.with == accountId }
                        if (blend != null) host.go(FriendsRoutes.blend(blend.blend))
                        else runner.run("blend_start", "account_id" to accountId)
                    },
                    enabled = !friend.isForked && runner.busy == null,
                    shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                ) { ActionLabel(Icons.Rounded.AutoAwesome, stringResource(R.string.friends_blend)) }
            }
        }
        if (now?.item != null) item(key = "now") { NowCard(friend, now, now.item, onPlay = { host.playOrOpen(it) }) }

        item(key = "share") {
            FriendsHeader(stringResource(R.string.friends_between_you))
            ShareRow(friend, friends.me.hidden)
        }

        val recent = friend.activity?.recent.orEmpty()
        if (recent.isNotEmpty()) {
            item(key = "recentTitle") { FriendsHeader(stringResource(R.string.friends_recent)) }
            itemsIndexed(recent, key = { index, play -> "recent:$index:${play.item.youtubeId}" }) { index, play ->
                FriendsRow(
                    play.item.title, index, recent.size, onClick = { host.playOrOpen(play.item) },
                    leading = { ItemArtwork(play.item, 48.dp) },
                ) { RowNote(stringResource(R.string.friends_dot, play.item.artist, timeAgo(play.playedMs))) }
            }
        } else if (now == null) item(key = "quiet") {
            Text(
                stringResource(if (friend.sharesWithMe) R.string.friends_quiet else R.string.friends_keeps_private, friend.name),
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        friend.favourite?.let { favourite ->
            item(key = "favourite") {
                FriendsHeader(stringResource(R.string.friends_favourite))
                FriendsRow(favourite.title, 0, 1, onClick = { host.playOrOpen(favourite) }, leading = { ItemArtwork(favourite, 48.dp) }) { RowNote(favourite.artist) }
            }
        }

        val lists = friends.playlists.filter { accountId in it.members }
        val blends = friends.blends.filter { it.with == accountId }
        if (lists.isNotEmpty() || blends.isNotEmpty()) {
            item(key = "togetherTitle") { FriendsHeader(stringResource(R.string.friends_together)) }
            val count = lists.size + blends.size
            itemsIndexed(blends, key = { _, it -> "blend:${it.blend}" }) { index, blend ->
                FriendsRow(
                    stringResource(R.string.friends_blend_with, friend.name), index, count, onClick = { host.go(FriendsRoutes.blend(blend.blend)) },
                    leading = { RowMark(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) },
                ) {
                    RowNote(
                        if (blend.isReady) stringResource(R.string.friends_blend_match, blend.matchPercent)
                        else stringResource(R.string.friends_blend_waiting, friend.name)
                    )
                }
            }
            itemsIndexed(lists, key = { _, it -> "playlist:${it.playlist}" }) { index, list ->
                FriendsRow(
                    list.name.ifBlank { stringResource(R.string.friends_playlist_untitled) }, blends.size + index, count,
                    onClick = { host.go(FriendsRoutes.playlist(list.playlist)) }, leading = { RowMark(Icons.AutoMirrored.Rounded.QueueMusic) },
                ) { RowNote(sharedPlaylistLine(list)) }
            }
        }

        item(key = "more") {
            Column(Modifier.padding(top = 24.dp)) {
                SettingsCard {
                    SettingsRow(
                        Icons.Rounded.Password, stringResource(R.string.friends_safety),
                        stringResource(if (friend.isVerified) R.string.friends_safety_done else R.string.friends_safety_note),
                        onClick = { host.go(FriendsRoutes.safety(accountId)) }, showChevron = true,
                    )
                    SettingsRow(
                        Icons.Rounded.PersonRemove, stringResource(R.string.friends_remove_friend), stringResource(R.string.friends_remove_friend_note),
                        onClick = { asking = Ending.REMOVE }, tint = MaterialTheme.colorScheme.error, titleColor = MaterialTheme.colorScheme.error,
                    )
                    SettingsRow(
                        Icons.Rounded.Block, stringResource(R.string.friends_block), stringResource(R.string.friends_block_note),
                        onClick = { asking = Ending.BLOCK }, tint = MaterialTheme.colorScheme.error, titleColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    asking?.let { ending ->
        val name = friend?.name ?: stringResource(R.string.friends_someone)
        val block = ending == Ending.BLOCK
        CloudConfirm(
            if (block) Icons.Rounded.Block else Icons.Rounded.PersonRemove,
            stringResource(if (block) R.string.friends_block_title else R.string.friends_remove_title, name),
            stringResource(if (block) R.string.friends_block_body else R.string.friends_remove_body, name),
            stringResource(if (block) R.string.friends_block else R.string.friends_remove),
            onDismiss = { asking = null },
            onConfirm = {
                asking = null
                runner.run("remove_friend", "account_id" to accountId, "block" to block, onDone = onBack)
            },
            destructive = true,
        )
    }
}

private enum class Ending { REMOVE, BLOCK }

@Composable
private fun ActionLabel(icon: ImageVector, label: String) {
    Icon(icon, null, Modifier.size(22.dp))
    Spacer(Modifier.width(8.dp))
    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
}

@Composable
private fun FriendHeader(friend: FriendsState.Friend) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FriendPicture(friend.picture, friend.name, friend.accountId, 136.dp, listening = friend.now?.isPlaying == true)
        Spacer(Modifier.size(8.dp))
        Text(
            friend.name.ifBlank { stringResource(R.string.friends_someone) }, style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        friend.username?.let { Text("@$it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
        if (friend.bio.isNotBlank()) Text(
            friend.bio, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = 420.dp).padding(top = 6.dp),
        )
        if (!friend.isForked) {
            val known = friend.isKnown
            Surface(
                color = if (known) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (known) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = CircleShape, modifier = Modifier.padding(top = 8.dp),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (known) Icons.Rounded.Verified else Icons.Rounded.Password, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            when {
                                friend.isVerified -> R.string.friends_verified
                                known -> R.string.friends_by_invite
                                else -> R.string.friends_not_verified
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/** What they are on, large: its artwork, how far they are, and playing it here too. */
@Composable
private fun NowCard(friend: FriendsState.Friend, now: FriendsState.Now, item: CloudLive.SendItem, onPlay: (CloudLive.SendItem) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, shape = RoundedCornerShape(32.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemArtwork(item, 88.dp, corner = 24.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.ivor.ivormusic.ui.components.PlayingBars(playing = now.isPlaying, color = colors.onPrimaryContainer, modifier = Modifier.size(14.dp))
                        Text(
                            stringResource(if (!now.isPlaying) R.string.friends_now_paused else if (now.isVideo) R.string.friends_now_watching else R.string.friends_now_listening),
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(item.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledIconButton(onClick = { onPlay(item) }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.PlayArrow, stringResource(R.string.friends_play_item, item.title), Modifier.size(30.dp))
                }
            }
            FriendProgress(now, color = colors.onPrimaryContainer)
        }
    }
}

/** Whether they see what this account plays, and whether they show theirs. */
@Composable
private fun ShareRow(friend: FriendsState.Friend, isHidden: Boolean) {
    ShareChoice(friend.name, friend.sharing) { CloudFriends.send("set_sharing", "account_id" to friend.accountId, "share" to it) }
    val line = when {
        friend.sharing && isHidden -> stringResource(R.string.friends_would_see)
        friend.sharesWithMe -> stringResource(R.string.friends_shares_with_you, friend.name)
        else -> null
    }
    if (line != null) Text(
        line, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
