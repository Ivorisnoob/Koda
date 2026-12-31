package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.ui.settings.KodaCloudSettingsPage
import kotlinx.coroutines.launch
import org.json.JSONArray

/** Every page about friends. They all slide the way the app's other pages do. */
fun NavGraphBuilder.friendsPages(onBack: () -> Unit) {
    page(FriendsRoutes.CLOUD) { KodaCloudSettingsPage(onBack = onBack) }
    page(FriendsRoutes.INTRO) { FriendsIntroScreen(onBack) }
    page(FriendsRoutes.LIST) { FriendsScreen(onBack) }
    page(FriendsRoutes.ADD) { AddFriendScreen(onBack) }
    page(FriendsRoutes.ME) { MyCardScreen(onBack) }
    page(FriendsRoutes.PRIVACY) { FriendsPrivacyScreen(onBack) }
    page(FriendsRoutes.RECEIVED) { ReceivedScreen(onBack) }
    page(FriendsRoutes.FRIEND) { FriendScreen(it, onBack) }
    page(FriendsRoutes.SAFETY) { SafetyCodeScreen(it, onBack) }
    page(FriendsRoutes.BLEND) { BlendScreen(it, onBack) }
    page(FriendsRoutes.PLAYLIST) { SharedPlaylistScreen(it, onBack) }
}

private fun NavGraphBuilder.page(route: String, content: @Composable (id: String) -> Unit) = composable(
    route = route,
    enterTransition = { slideInHorizontally(initialOffsetX = { it }) + fadeIn() },
    exitTransition = { slideOutHorizontally(targetOffsetX = { -it / 3 }) + fadeOut() },
    popEnterTransition = { slideInHorizontally(initialOffsetX = { -it / 3 }) + fadeIn() },
    popExitTransition = { slideOutHorizontally(targetOffsetX = { it }) + fadeOut() },
) { entry -> content(entry.arguments?.getString("id").orEmpty()) }

/** The panels about friends that open over any screen, and which of them is open. */
@Stable
class FriendsSheets {
    var isRoomOpen by mutableStateOf(false)
    var isStarting by mutableStateOf(false)

    /** The friend a room is being started with, ticked already. */
    var startWith by mutableStateOf<String?>(null)
    var sending by mutableStateOf<CloudLive.SendItem?>(null)
}

/**
 * What friends put over whatever is on screen: the room's panel, starting one,
 * sending something, an invite link that was opened, and the room's own words.
 * [nowPlaying] is what a room would start with; [isEnabled] is false while
 * something else owns the window, and all of it waits.
 */
@Composable
fun FriendsLayer(sheets: FriendsSheets, nowPlaying: CloudLive.SendItem?, isEnabled: Boolean) {
    if (!isEnabled) return
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val invite by CloudFriends.invite.collectAsStateWithLifecycle()
    val destination by CloudFriends.destination.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current
    LaunchedEffect(destination) {
        val route = destination ?: return@LaunchedEffect
        CloudFriends.placeOpened()
        host?.go?.invoke(route)
    }
    RoomWords()
    FriendsBanner()
    invite?.let { link -> InviteSheet(link, onDismiss = CloudFriends::inviteTaken) }
    if (!state.isOpen) return
    if (sheets.isRoomOpen) RoomSheet(onDismiss = { sheets.isRoomOpen = false })
    if (sheets.isStarting) StartRoomSheet(
        sheets.startWith, nowPlaying, onDismiss = { sheets.isStarting = false },
        onStarted = {
            sheets.isStarting = false
            sheets.isRoomOpen = true
        },
    )
    sheets.sending?.let { item -> SendToFriendsSheet(item, onDismiss = { sheets.sending = null }) }
}

/**
 * Listening together from a friend's card or the player: a new room, or when
 * this account already hosts one, that friend is asked into it.
 */
@Composable
fun rememberStartRoom(sheets: FriendsSheets): (String?) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return start@{ friend ->
        val friends = CloudFriends.state.value.friends
        val room = friends.room
        if (room == null) {
            sheets.startWith = friend
            sheets.isStarting = true
            return@start
        }
        sheets.isRoomOpen = true
        if (friend == null || !room.isHosting || room.member(friend) != null || friend in room.invited) return@start
        scope.launch {
            val word = when (val outcome = CloudFriends.finish("room_invite", "invite" to JSONArray(listOf(friend)))) {
                is CloudFriends.Outcome.Refused -> failureText(context, outcome.event)
                else -> context.getString(R.string.friends_room_asked, friends.nameOf(friend, context))
            }
            Toast.makeText(context, word, Toast.LENGTH_SHORT).show()
        }
    }
}
