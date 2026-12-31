package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.ui.components.segmentedRowShape
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** What the friends screens need of the app around them; provided once above the navigation host. */
class FriendsHost(
    /** Goes to one of `FriendsRoutes`. */
    val go: (String) -> Unit,
    val back: () -> Unit,
    /** Plays songs from [start] on, or watches a video, on this phone. */
    val play: (items: List<CloudLive.SendItem>, start: Int) -> Unit,
    /** The id of the song or video sounding on this phone, null while nothing is. */
    val playingId: Flow<String?>,
    /** Pauses the item, or goes on with it where it was paused; false when it isn't what the player has. */
    val toggle: (CloudLive.SendItem) -> Boolean,
    /** Opens an album's, playlist's or artist's page. */
    val open: (CloudLive.SendItem) -> Unit,
    /** Koda Cloud's settings, where an account is made. */
    val openCloud: () -> Unit,
    /** The player the room is on, opened. */
    val openPlayer: () -> Unit,
    /** The room's panel, over whatever is on screen. */
    val openRoom: () -> Unit,
    /** Asks who to start a room with; the friend to begin with, if any. */
    val startRoom: (String?) -> Unit,
    /** Asks who to send something to. */
    val send: (CloudLive.SendItem) -> Unit,
) {
    /** Plays what can be played and opens what has a page. */
    fun playOrOpen(item: CloudLive.SendItem) = if (item.isSong) play(listOf(item), 0) else open(item)

    /** What a button does that shows pause while its own item plays. */
    fun playOrPause(item: CloudLive.SendItem) {
        if (!item.isSong || !toggle(item)) playOrOpen(item)
    }
}

val LocalFriendsHost = compositionLocalOf<FriendsHost?> { null }

/** What a room is for, before anything is on: only listening while videos are off. */
@Composable
internal fun togetherLabel(): String {
    val context = LocalContext.current
    val videos = remember { ThemePreferences.areVideosEnabled(context) }
    return stringResource(if (videos) R.string.friends_listen_or_watch else R.string.friends_listen_together)
}

/** Whether friends are open here, for a button that offers something with them. */
@Composable
fun rememberHasFriends(): Boolean {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    return state.isOpen
}

/** Sends something to a friend; null where there are no friends to have, which hides the button that offers it. */
@Composable
fun rememberSendToFriend(): ((CloudLive.SendItem) -> Unit)? {
    val host = LocalFriendsHost.current
    return if (rememberHasFriends()) host?.send else null
}

/** A section's title inside a list whose rows sit close together. */
@Composable
fun FriendsHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 24.dp, bottom = 8.dp).heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing?.invoke()
    }
}

/** One row of a segmented list, [index] of [count]: a picture or mark, two lines, and what belongs at its end. */
@Composable
fun FriendsRow(
    title: String,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    leading: @Composable () -> Unit,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.invoke()
            }
            trailing?.let {
                Spacer(Modifier.width(8.dp))
                it()
            }
        }
    }
    val shape = segmentedRowShape(index, count)
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = color, modifier = modifier.fillMaxWidth(), content = content)
    else Surface(shape = shape, color = color, modifier = modifier.fillMaxWidth(), content = content)
}

@Composable
fun RowNote(text: String, maxLines: Int = 1, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** A mark in a rounded square, for rows that are about something rather than someone. */
@Composable
fun RowMark(icon: ImageVector, container: Color = MaterialTheme.colorScheme.secondaryContainer, content: Color = MaterialTheme.colorScheme.onSecondaryContainer) {
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(16.dp), modifier = Modifier.size(48.dp)) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp)) }
    }
}

/** Something that waits for a yes or a no: who and what above, the two answers below. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AskCard(
    title: String,
    body: String?,
    yes: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier = Modifier,
    no: String = stringResource(R.string.friends_not_now),
    busy: Boolean = false,
    enabled: Boolean = true,
    leading: @Composable () -> Unit,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                leading()
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (!body.isNullOrBlank()) Text(body, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            extra?.invoke(this)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onNo, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(no, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(onClick = onYes, enabled = !busy && enabled, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    if (busy) LoadingIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onSurface)
                    else {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(yes, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * Runs friends' actions for a screen, one at a time: what is under way, and
 * the word when one was refused or still waits for a connection.
 */
class FriendsRunner(private val launch: (suspend () -> Unit) -> Unit, private val say: (String) -> Unit, private val context: android.content.Context) {
    /** The action under way, with what it is about ([key]), for its own button to show. */
    var busy by mutableStateOf<String?>(null)
        private set

    fun run(action: String, vararg params: Pair<String, Any?>, key: String = action, onDone: () -> Unit = {}) {
        if (busy != null) return
        busy = key
        launch {
            try {
                when (val outcome = CloudFriends.finish(action, *params)) {
                    CloudFriends.Outcome.Done -> onDone()
                    // It goes on by itself once there is a connection.
                    CloudFriends.Outcome.Waiting -> {
                        say(context.getString(R.string.friends_waiting_connection))
                        onDone()
                    }
                    is CloudFriends.Outcome.Refused -> say(failureText(context, outcome.event))
                }
            } finally {
                busy = null
            }
        }
    }
}

@Composable
fun rememberFriendsRunner(): FriendsRunner {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return remember(context) {
        FriendsRunner(
            launch = { body -> scope.launch { body() } },
            say = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() },
            context = context,
        )
    }
}

/** Leaves the page once friends are gone from under it: another profile, a removed account. */
@Composable
fun LeaveWithoutFriends(state: CloudFriends.State, onGone: () -> Unit) {
    var wasOpen by remember { mutableStateOf(state.isOpen) }
    LaunchedEffect(state.isOpen) {
        if (state.isOpen) wasOpen = true else if (wasOpen) onGone()
    }
}

/** The people of [state] by what one searches for: name or @name. */
fun FriendsState.matching(query: String): List<FriendsState.Friend> {
    val q = query.trim().trimStart('@')
    if (q.isEmpty()) return friends
    return friends.filter { it.name.contains(q, ignoreCase = true) || it.username?.contains(q, ignoreCase = true) == true }
}
