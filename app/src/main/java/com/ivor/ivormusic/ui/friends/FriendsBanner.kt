package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudFriendsNotices
import com.ivor.ivormusic.cloud.CloudRoom
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay

/** Actions sent without waiting for how they end: only their refusal is worth a word. */
private val UNWATCHED = setOf("set_sharing", "set_hidden", "set_verified", "create_invite", "room_command", "room_chat")

private class Shown(val notice: CloudFriendsNotices.Notice, val from: String?, val room: String?)

/**
 * What a notification says while Koda is off the screen, said on it: someone
 * asks, sends or invites, in a card that comes down from the top and goes by
 * itself. An invitation to a room can be answered right there, since a song
 * does not wait.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FriendsBanner() {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends by androidx.compose.runtime.rememberUpdatedState(state.friends)
    val host = LocalFriendsHost.current
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val runner = rememberFriendsRunner()
    var shown by remember { mutableStateOf<Shown?>(null) }
    var isUp by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        CloudFriends.events.collect { event ->
            if (event.type == "error") {
                if (event.text("action") in UNWATCHED) Toast.makeText(context, failureText(context, event), Toast.LENGTH_SHORT).show()
                return@collect
            }
            val notice = CloudFriendsNotices.notice(context, event, friends) ?: return@collect
            shown = Shown(notice, event.text("from") ?: event.text("account_id"), event.text("room").takeIf { event.type == "room_invited" })
        }
    }
    LaunchedEffect(shown) {
        val one = shown ?: return@LaunchedEffect
        isUp = true
        haptics.tick()
        delay(if (one.room != null) 14_000 else 6_000)
        isUp = false
    }

    val motion = MaterialTheme.motionScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            isUp && shown != null,
            enter = slideInVertically(motion.defaultSpatialSpec()) { -it } + fadeIn(motion.fastEffectsSpec()),
            exit = slideOutVertically(motion.fastSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec()),
        ) {
            val one = shown ?: return@AnimatedVisibility
            val friend = friends.friend(one.from)
            Surface(
                onClick = {
                    isUp = false
                    host?.go?.invoke(one.notice.route)
                },
                shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp,
                modifier = Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 520.dp).fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FriendPicture(friend?.picture, friend?.name.orEmpty(), one.from.orEmpty(), 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(one.notice.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        one.notice.text?.let { RowNote(it) }
                    }
                    if (one.room != null) {
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            isUp = false
                            if (friends.room != null) CloudRoom.leave()
                            runner.run("room_answer", "room" to one.room, "join" to true) { host?.openRoom?.invoke() }
                        }) { Text(stringResource(R.string.friends_join)) }
                    }
                    IconButton(onClick = { isUp = false }) { Icon(Icons.Rounded.Close, stringResource(R.string.cloud_close), Modifier.size(20.dp)) }
                }
            }
        }
    }
}
