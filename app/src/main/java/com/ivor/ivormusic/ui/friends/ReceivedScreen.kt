package com.ivor.ivormusic.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold

/**
 * What friends sent: the thing itself and the words that came with it. New
 * ones carry a dot until this page is left or they are opened, so what is new
 * can still be told apart while reading.
 */
@Composable
fun ReceivedScreen(onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends = state.friends
    val host = LocalFriendsHost.current ?: return
    val runner = rememberFriendsRunner()
    val playingId by host.playingId.collectAsStateWithLifecycle(null)
    val shownHere = remember { mutableStateSetOf<String>() }
    val unseen by rememberUpdatedState(friends.unseen.map { it.letterId })
    LeaveWithoutFriends(state, onBack)
    DisposableEffect(Unit) {
        onDispose { for (id in unseen) if (id in shownHere) CloudFriends.send("seen_item", "letter_id" to id) }
    }

    SettingsDetailScaffold(title = stringResource(R.string.friends_received), onBack = onBack, itemSpacing = 10.dp) {
        if (!friends.ready) {
            item(key = "loading") { FriendsLoading() }
            return@SettingsDetailScaffold
        }
        if (state.isOffline) item(key = "offline") { CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.friends_offline)) }
        if (friends.received.isEmpty()) item(key = "empty") {
            FriendsEmpty(stringResource(R.string.friends_received_empty_title), stringResource(R.string.friends_received_empty_body))
        }
        items(friends.received, key = { "letter:${it.letterId}" }) { letter ->
            DisposableEffect(letter.letterId) {
                shownHere += letter.letterId
                onDispose {}
            }
            val markSeen = { if (!letter.isSeen) CloudFriends.send("seen_item", "letter_id" to letter.letterId) }
            LetterCard(
                letter, friends.friend(letter.from), Modifier.animateItem(),
                isPlaying = letter.item.isSong && letter.item.youtubeId == playingId,
                onOpen = {
                    markSeen()
                    host.playOrOpen(letter.item)
                },
                onPlayPause = {
                    markSeen()
                    host.playOrPause(letter.item)
                },
                onFriend = { host.go(com.ivor.ivormusic.cloud.FriendsRoutes.friend(letter.from)) },
                onRemove = { runner.run("remove_item", "letter_id" to letter.letterId, key = letter.letterId) },
            )
        }
    }
}

@Composable
private fun LetterCard(
    letter: FriendsState.Received,
    from: FriendsState.Friend?,
    modifier: Modifier = Modifier,
    isPlaying: Boolean,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onFriend: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val name = from?.name?.takeIf { it.isNotBlank() } ?: letter.name.ifBlank { stringResource(R.string.friends_someone) }
    val fresh = stringResource(R.string.friends_new)
    Surface(
        onClick = onOpen, color = if (letter.isSeen) colors.surfaceContainer else colors.secondaryContainer,
        contentColor = if (letter.isSeen) colors.onSurface else colors.onSecondaryContainer,
        shape = RoundedCornerShape(28.dp), modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onFriend, enabled = from != null, color = androidx.compose.ui.graphics.Color.Transparent, shape = CircleShape) {
                    FriendPicture(from?.picture, name, letter.from, 36.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(timeAgo(letter.sentMs), style = MaterialTheme.typography.bodySmall)
                }
                if (!letter.isSeen) Box(
                    Modifier.padding(horizontal = 8.dp).size(10.dp).semantics { contentDescription = fresh },
                ) { Surface(color = colors.primary, shape = CircleShape, modifier = Modifier.size(10.dp)) {} }
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Delete, stringResource(R.string.friends_remove), Modifier.size(20.dp)) }
            }
            // Their words in a bubble that points at who said them.
            if (letter.note.isNotBlank()) Surface(
                color = colors.surface.copy(alpha = 0.6f), contentColor = colors.onSurface,
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 22.dp),
            ) { Text(letter.note, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyLarge) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemArtwork(letter.item, 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(letter.item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(kindLine(letter.item.kind, letter.item.artist), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = onPlayPause, modifier = Modifier.size(48.dp)) {
                    if (isPlaying) Icon(Icons.Rounded.Pause, stringResource(R.string.cd_pause))
                    else Icon(
                        if (letter.item.isSong) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.OpenInNew,
                        stringResource(if (letter.item.isSong) R.string.friends_play_item else R.string.friends_open_item, letter.item.title),
                    )
                }
            }
        }
    }
}

/** "Album • Artist", so an album isn't taken for a song. */
@Composable
fun kindLine(kind: String, artist: String): String {
    val name = when (kind) {
        "video" -> stringResource(R.string.friends_kind_video)
        "album" -> stringResource(R.string.friends_kind_album)
        "playlist" -> stringResource(R.string.friends_kind_playlist)
        "artist" -> stringResource(R.string.friends_kind_artist)
        else -> stringResource(R.string.friends_kind_song)
    }
    return if (artist.isBlank()) name else stringResource(R.string.friends_dot, name, artist)
}
