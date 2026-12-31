package com.ivor.ivormusic.ui.friends

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsState

/** One card of the strip on Home. */
private sealed interface HomeCard {
    val id: String

    class In(val room: FriendsState.Room) : HomeCard { override val id get() = "in" }
    class Invited(val invite: FriendsState.RoomInvite) : HomeCard { override val id get() = "room:${invite.room}" }
    class Sent(val letters: List<FriendsState.Received>) : HomeCard { override val id get() = "sent" }
    class Listening(val friend: FriendsState.Friend) : HomeCard { override val id get() = "friend:${friend.accountId}" }
}

private fun cards(friends: FriendsState): List<HomeCard> = buildList {
    friends.room?.takeIf { it.isJoined }?.let { add(HomeCard.In(it)) }
    friends.roomInvites.forEach { add(HomeCard.Invited(it)) }
    if (friends.unseen.isNotEmpty()) add(HomeCard.Sent(friends.unseen))
    friends.listeningNow.take(12).forEach { add(HomeCard.Listening(it)) }
}

/** Whether [HomeFriendsStrip] has something to show, for a list whose rows are spaced apart. */
@Composable
fun rememberHasFriendsNews(): Boolean {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    return state.isOpen && cards(state.friends).isNotEmpty()
}

/**
 * Friends on Home: who is listening, who invites, what was sent. There only
 * when there is something to say, and it opens the page out of the way slowly
 * rather than pushing what is under the thumb.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeFriendsStrip(modifier: Modifier = Modifier, sidePadding: androidx.compose.ui.unit.Dp = 20.dp) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current ?: return
    if (!state.isOpen) return
    val friends = state.friends
    val cards = cards(friends)
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        cards.isNotEmpty(), modifier,
        enter = expandVertically(motion.slowSpatialSpec()) + fadeIn(motion.slowEffectsSpec()),
        exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
    ) {
        Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
            Surface(onClick = { host.go(FriendsRoutes.LIST) }, color = Color.Transparent, shape = CircleShape, modifier = Modifier.padding(horizontal = sidePadding - 8.dp)) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = sidePadding, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cards, key = { it.id }) { card -> StripCard(card, friends, host, Modifier.animateItem()) }
            }
        }
    }
}

@Composable
private fun StripCard(card: HomeCard, friends: FriendsState, host: FriendsHost, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    when (card) {
        is HomeCard.In -> Pill(
            stringResource(if (card.room.isVideo) R.string.friends_room_in_video else R.string.friends_room_in), roomCompany(card.room), modifier,
            colors.primaryContainer, colors.onPrimaryContainer, onClick = host.openRoom,
        ) { PictureStack(card.room.members.filter { !it.isMe }.ifEmpty { card.room.members }.map { Triple(it.accountId, it.name, it.picture) }, 48.dp, max = 2) }
        is HomeCard.Invited -> {
            val from = friends.friend(card.invite.from)
            val name = from?.name ?: stringResource(R.string.friends_someone)
            Pill(
                stringResource(if (card.invite.item?.kind == "video") R.string.friends_room_invite_video else R.string.friends_notice_room, name),
                card.invite.item?.let { itemLine(it) } ?: card.invite.title, modifier, colors.tertiaryContainer, colors.onTertiaryContainer,
                onClick = { host.go(FriendsRoutes.LIST) },
            ) { FriendPicture(from?.picture, name, card.invite.from, 52.dp, listening = true) }
        }
        is HomeCard.Sent -> {
            val last = card.letters.first()
            val name = friends.friend(last.from)?.name ?: last.name.ifBlank { stringResource(R.string.friends_someone) }
            Pill(
                if (card.letters.size == 1) stringResource(R.string.friends_home_sent, name)
                else pluralStringResource(R.plurals.friends_home_sent_many, card.letters.size, card.letters.size),
                itemLine(last.item), modifier, colors.secondaryContainer, colors.onSecondaryContainer, onClick = { host.go(FriendsRoutes.RECEIVED) },
            ) { ItemArtwork(last.item, 52.dp) }
        }
        is HomeCard.Listening -> {
            val friend = card.friend
            val now = friend.now ?: return
            Pill(
                friend.name, null, modifier, colors.surfaceContainerHigh, colors.onSurface,
                onClick = { host.go(FriendsRoutes.friend(friend.accountId)) }, line = { ListeningLine(now) },
            ) { FriendPicture(friend.picture, friend.name, friend.accountId, 52.dp, listening = true) }
        }
    }
}

@Composable
private fun Pill(
    title: String,
    text: String?,
    modifier: Modifier,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    line: (@Composable () -> Unit)? = null,
    picture: @Composable () -> Unit,
) {
    Surface(onClick = onClick, color = container, contentColor = content, shape = RoundedCornerShape(28.dp), modifier = modifier) {
        Row(Modifier.padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            picture()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.widthIn(max = 200.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != null) line() else if (!text.isNullOrBlank()) RowNote(text, color = content.copy(alpha = 0.8f))
            }
        }
    }
}

/**
 * The way to friends on a Home top bar, beside Settings: behind the profile
 * picture nobody found them until they went to change their face. There only
 * while friends are open here. It brings its own trailing gap, as
 * `TopBarDownloadsButton` does and for the same reason.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TopBarFriendsButton(containerColor: Color, contentColor: Color) {
    val host = LocalFriendsHost.current
    AnimatedVisibility(
        visible = host != null && rememberHasFriends(),
        enter = expandHorizontally() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
        exit = shrinkHorizontally() + scaleOut() + fadeOut(),
    ) {
        Box(Modifier.padding(end = 12.dp)) {
            IconButton(
                onClick = { host?.go?.invoke(FriendsRoutes.LIST) },
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.iconButtonColors(containerColor = containerColor, contentColor = contentColor),
                modifier = Modifier.size(44.dp),
            ) { Icon(Icons.Rounded.Groups, stringResource(R.string.friends_title), Modifier.size(24.dp)) }
            FriendsBadge(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp))
        }
    }
}

/** How many things from friends wait, on the button that leads to them. Nothing when none do. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FriendsBadge(modifier: Modifier = Modifier) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val waiting = if (state.isOpen) state.friends.waiting else 0
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(waiting > 0, modifier, enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(), exit = scaleOut() + fadeOut()) {
        val said = pluralStringResource(R.plurals.friends_waiting, waiting.coerceAtLeast(1), waiting.coerceAtLeast(1))
        Box(
            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.background).padding(2.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary).defaultMinSize(17.dp, 17.dp).padding(horizontal = 4.dp).semantics { contentDescription = said },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (waiting > 9) "9+" else waiting.toString(), color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The way to friends from the profile and the account switcher: who is there, and what they are up to. */
@Composable
fun FriendsEntryCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.secondaryContainer, onOpen: () -> Unit = {}) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current ?: return
    if (!state.isOpen) return
    val friends = state.friends
    Surface(
        onClick = {
            onOpen()
            host.go(FriendsRoutes.LIST)
        },
        color = color, contentColor = contentColorFor(color), shape = RoundedCornerShape(28.dp), modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (friends.friends.isEmpty()) Icon(Icons.Rounded.Groups, null, Modifier.size(32.dp))
            else PictureStack((friends.listeningNow + friends.friends).distinctBy { it.accountId }.map { Triple(it.accountId, it.name, it.picture) }, 40.dp, max = 3)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(friendsLine(friends), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            CountBadge(friends.waiting, Modifier.padding(horizontal = 8.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
        }
    }
}

/** How friends stand, in one line: listening, how many, or an invitation to have some. */
@Composable
fun friendsLine(friends: FriendsState): String {
    val listening = friends.listeningNow
    return when {
        !friends.ready -> stringResource(R.string.friends_loading)
        friends.friends.isEmpty() -> stringResource(R.string.friends_entry_none)
        listening.size == 1 -> stringResource(R.string.friends_entry_listening, listening.first().name)
        listening.size > 1 -> pluralStringResource(R.plurals.friends_entry_listening_many, listening.size, listening.size)
        else -> pluralStringResource(R.plurals.friends_count, friends.friends.size, friends.friends.size)
    }
}
