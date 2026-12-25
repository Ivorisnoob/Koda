package com.ivor.ivormusic.ui.friends

import android.animation.ValueAnimator
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** What can be thrown into a room. Each is one emoji, sent as it is. */
val REACTIONS = listOf("❤️", "🔥", "😂", "😮", "👏", "🎉")

/** The other people in the room, for "With Ana and 2 others". */
@Composable
fun roomCompany(room: FriendsState.Room): String {
    val others = room.members.filter { !it.isMe }
    val first = others.firstOrNull()?.name?.ifBlank { null } ?: return stringResource(R.string.friends_room_alone)
    return when (others.size) {
        1 -> stringResource(R.string.friends_room_with, first)
        2 -> stringResource(R.string.friends_room_with_two, first, others[1].name)
        else -> stringResource(R.string.friends_room_with_more, first, others.size - 1)
    }
}

/** The room this device is in, for a player of that kind; null when there is none or it is on the other player. */
@Composable
fun rememberRoomOf(video: Boolean): FriendsState.Room? {
    val friends by CloudFriends.state.collectAsStateWithLifecycle()
    val room by CloudRoom.state.collectAsStateWithLifecycle()
    return friends.friends.room?.takeIf { room.isIn && it.isJoined && it.isVideo == video }
}

/**
 * The room, floating over the player: who is there, that this phone is out of
 * step when it is, and a row of reactions to throw. Tapping it opens the
 * room's panel. The same over every player style and over a video.
 */
@Composable
fun RoomPill(room: FriendsState.Room, modifier: Modifier = Modifier) {
    val host = LocalFriendsHost.current ?: return
    val state by CloudRoom.state.collectAsStateWithLifecycle()
    val haptics = rememberKodaHaptics()
    var reacting by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val outOfStep = state.held != null || state.unplayable != null
    val motion = MaterialTheme.motionScheme
    val open = stringResource(R.string.friends_room_open)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = host.openRoom, shape = CircleShape, shadowElevation = 3.dp,
            color = if (outOfStep) colors.tertiaryContainer else colors.primaryContainer,
            contentColor = if (outOfStep) colors.onTertiaryContainer else colors.onPrimaryContainer,
            modifier = Modifier.semantics { contentDescription = open },
        ) {
            Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (outOfStep) Icon(Icons.Rounded.PauseCircle, null, Modifier.padding(start = 4.dp).size(24.dp))
                else PictureStack(room.members.filter { !it.isMe }.ifEmpty { room.members }.map { Triple(it.accountId, it.name, it.picture) }, 30.dp, max = 3)
                Text(
                    if (outOfStep) stringResource(R.string.friends_room_out_of_step) else roomCompany(room),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp),
                )
                if (outOfStep) IconButton(onClick = {
                    haptics.confirm()
                    if (state.unplayable != null) CloudRoom.tryAgain() else CloudRoom.release()
                }, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Rounded.Sync, stringResource(R.string.friends_room_back_in_step), Modifier.size(22.dp))
                } else IconButton(onClick = {
                    haptics.subtle()
                    reacting = !reacting
                }, modifier = Modifier.size(42.dp)) {
                    Icon(if (reacting) Icons.Rounded.Close else Icons.Rounded.AddReaction, stringResource(R.string.friends_room_react), Modifier.size(22.dp))
                }
            }
        }
        AnimatedVisibility(
            reacting && !outOfStep,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.7f) + expandVertically(motion.fastSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f) + shrinkVertically(motion.fastSpatialSpec()),
        ) {
            Surface(shape = CircleShape, color = colors.surfaceContainerHigh, shadowElevation = 3.dp) { ReactionRow(Modifier.padding(4.dp)) }
        }
    }
}

/** The room on a video's page: who is watching along, and the reactions within reach. */
@Composable
fun RoomStrip(room: FriendsState.Room, modifier: Modifier = Modifier) {
    val host = LocalFriendsHost.current ?: return
    val state by CloudRoom.state.collectAsStateWithLifecycle()
    val haptics = rememberKodaHaptics()
    val outOfStep = state.held != null || state.unplayable != null
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = host.openRoom, shape = RoundedCornerShape(24.dp), modifier = modifier.fillMaxWidth(),
        color = if (outOfStep) colors.tertiaryContainer else colors.primaryContainer,
        contentColor = if (outOfStep) colors.onTertiaryContainer else colors.onPrimaryContainer,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PictureStack(room.members.filter { !it.isMe }.ifEmpty { room.members }.map { Triple(it.accountId, it.name, it.picture) }, 40.dp, max = 3)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.friends_room_in_video), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        if (outOfStep) stringResource(R.string.friends_room_out_of_step) else roomCompany(room),
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (outOfStep) IconButton(onClick = {
                    haptics.confirm()
                    if (state.unplayable != null) CloudRoom.tryAgain() else CloudRoom.release()
                }) { Icon(Icons.Rounded.Sync, stringResource(R.string.friends_room_back_in_step)) }
                else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
            }
            if (!outOfStep) ReactionRow(Modifier.padding(top = 4.dp))
        }
    }
}

/** The reactions, each a button that pops under the finger and may be pressed again and again. */
@Composable
fun ReactionRow(modifier: Modifier = Modifier) {
    val haptics = rememberKodaHaptics()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (emoji in REACTIONS) {
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            IconButton(
                onClick = {
                    haptics.tick()
                    CloudRoom.react(emoji)
                },
                interactionSource = touch, modifier = Modifier.size(48.dp).pressScale(pressed),
            ) { Text(emoji, fontSize = 24.sp) }
        }
    }
}

private class Flying(val id: Long, val emoji: String, val name: String?, val lane: Float, val sway: Float, val tilt: Float)

/**
 * Reactions rising through the player as they are thrown, each on its own
 * path, with the name of whoever threw it. At most a dozen at once: a burst
 * should feel like a crowd, not hide the picture. With animations off they
 * appear and go in place.
 */
@Composable
fun RoomReactions(modifier: Modifier = Modifier) {
    val friends by CloudFriends.state.collectAsStateWithLifecycle()
    val flying = remember { mutableStateListOf<Flying>() }
    val room by androidx.compose.runtime.rememberUpdatedState(friends.friends.room)
    LaunchedEffect(Unit) {
        CloudRoom.reactions.collect { reaction ->
            if (flying.size >= 12) flying.removeAt(0)
            val seed = (reaction.id * 7919 % 1000) / 1000f
            flying += Flying(
                reaction.id, reaction.emoji.take(16), if (reaction.isMine) null else room?.member(reaction.from)?.name,
                lane = 0.12f + 0.76f * seed, sway = if (reaction.id % 2 == 0L) 1f else -1f, tilt = (seed - 0.5f) * 36f,
            )
        }
    }
    // Decoration: the people in the room are told apart by the chat and the names on it.
    BoxWithConstraints(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.BottomStart) {
        val width = maxWidth
        val rise = with(LocalDensity.current) { (maxHeight * 0.62f).toPx() }
        for (one in flying) key(one.id) {
            FlyingReaction(one, rise, Modifier.offset(x = width * one.lane - 32.dp, y = -maxHeight * 0.16f)) { flying.remove(one) }
        }
    }
}

@Composable
private fun FlyingReaction(one: Flying, rise: Float, modifier: Modifier, onGone: () -> Unit) {
    val still = remember { !ValueAnimator.areAnimatorsEnabled() }
    val pop = remember { Animatable(if (still) 1f else 0.2f) }
    val way = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (still) {
            kotlinx.coroutines.delay(1_600)
        } else coroutineScope {
            launch { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
            way.animateTo(1f, tween(2_600, easing = LinearEasing))
        }
        onGone()
    }
    val swayBy = with(LocalDensity.current) { 22.dp.toPx() }
    Column(
        modifier.graphicsLayer {
            val t = way.value
            // Quick off the hand, slower near the top, gone in the last third.
            translationY = -rise * (1f - (1f - t) * (1f - t))
            translationX = one.sway * swayBy * sin(t * 7f)
            rotationZ = one.tilt * (1f - t)
            scaleX = pop.value * (1f + 0.25f * t)
            scaleY = scaleX
            alpha = if (t < 0.66f) 1f else 1f - (t - 0.66f) / 0.34f
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(one.emoji, fontSize = 44.sp, lineHeight = 52.sp)
        one.name?.takeIf { it.isNotBlank() }?.let {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface) {
                Text(it, Modifier.padding(horizontal = 8.dp, vertical = 2.dp).widthIn(max = 110.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * What a room has to say in passing, and the question before something else
 * is played instead of the room's. Once, above every screen.
 */
@Composable
fun RoomWords() {
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val out by CloudRoom.wayOut.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        // One at a time: pressing a button five times is not five sentences.
        var last: Toast? = null
        CloudRoom.notes.collect { note ->
            if (note is CloudRoom.Note.HostOnly) haptics.reject()
            val word = when (note) {
                is CloudRoom.Note.HostOnly ->
                    if (note.host.isBlank()) context.getString(R.string.friends_error_not_allowed) else context.getString(R.string.friends_room_host_only, note.host)
                is CloudRoom.Note.Ended -> context.getString(if (note.lost) R.string.friends_room_lost else R.string.friends_room_ended)
                is CloudRoom.Note.Full -> context.getString(R.string.friends_room_full)
                is CloudRoom.Note.TurnedAway ->
                    context.getString(R.string.friends_room_turned_away, note.name.ifBlank { context.getString(R.string.friends_someone) })
                is CloudRoom.Note.NowHosting -> context.getString(R.string.friends_room_you_host)
                is CloudRoom.Note.Added -> context.getString(R.string.friends_room_added, note.title)
            }
            last?.cancel()
            // Someone waited for these, and they say what to do.
            val isLonger = note is CloudRoom.Note.Full || note is CloudRoom.Note.TurnedAway
            last = Toast.makeText(context, word, if (isLonger) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).also { it.show() }
        }
    }
    out?.let { way ->
        CloudConfirm(
            Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.friends_room_way_out),
            stringResource(R.string.friends_room_way_out_body, way.title), stringResource(R.string.friends_room_leave_and_play),
            onDismiss = { CloudRoom.answerWayOut(false) }, onConfirm = { CloudRoom.answerWayOut(true) },
        )
    }
}
