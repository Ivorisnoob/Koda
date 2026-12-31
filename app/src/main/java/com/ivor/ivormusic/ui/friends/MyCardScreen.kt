package com.ivor.ivormusic.ui.friends

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudCard
import com.ivor.ivormusic.cloud.CloudCore
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.data.KodaProfileCard
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.StatsRepository
import com.ivor.ivormusic.data.YouTubeRepository
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.ui.profile.ProfileEditSheet
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.util.decodePickedPhoto
import com.ivor.ivormusic.util.rememberKodaHaptics
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PICTURE_SIDE = 256

/** The client refuses a larger one. */
private const val PICTURE_BYTES = 24 * 1024
private const val BIO_BYTES = 160
private const val NAME_LENGTH = 60

/** A picked photo as friends get it: the middle square, 256 px, as light a JPEG as it takes. */
private suspend fun cardPicture(context: Context, source: Uri): String? = withContext(Dispatchers.IO) {
    try {
        val opened = decodePickedPhoto(context, source) { w, h -> PICTURE_SIDE.toFloat() / minOf(w, h) } ?: return@withContext null
        val side = minOf(opened.width, opened.height)
        val square = Bitmap.createBitmap(opened, (opened.width - side) / 2, (opened.height - side) / 2, side, side)
        var size = PICTURE_SIDE
        while (size >= 96) {
            val scaled = if (side == size) square else Bitmap.createScaledBitmap(square, size, size, true)
            for (quality in intArrayOf(88, 76, 64, 50)) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (out.size() <= PICTURE_BYTES) return@withContext CloudCore.b64(out.toByteArray())
            }
            size = size * 3 / 4
        }
        null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

/**
 * This account's own card: the picture, name, few words and song friends see,
 * and the @name they find it by. Shown at the top as friends will see it, and
 * saved with one button, so a half-typed name never goes out.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyCardScreen(onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val me = state.friends.me
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val runner = rememberFriendsRunner()
    LeaveWithoutFriends(state, onBack)
    // The Koda profile is what friends see (CloudCard): its face is changed here as on the profile page.
    val profileManager = remember { ProfileManager(context) }
    val profileStore = remember { KodaProfileStore(context) }
    val profiles by profileManager.profiles.collectAsStateWithLifecycle()
    val cards by profileStore.cards.collectAsStateWithLifecycle()
    val profile = profiles.firstOrNull { it.id == CloudFriends.profileId }
    val isPhoto = remember(me.picture) { me.picture != null && CloudCard.faceIn(me.picture) == null }
    var editingFace by remember { mutableStateOf(false) }

    // What was typed, or null where nothing was: a change from another device still shows then.
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var bio by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var pictureBusy by remember { mutableStateOf(false) }
    var pictureFailed by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            pictureBusy = true
            pictureFailed = false
            val picture = cardPicture(context, uri)
            if (picture == null) pictureFailed = true else CloudFriends.finish("set_profile", "picture" to picture)
            pictureBusy = false
        }
    }
    val changed = (name != null && name?.trim() != me.name) || (bio != null && bio?.trim() != me.bio)

    SettingsDetailScaffold(title = stringResource(R.string.friends_your_card), onBack = onBack) {
        if (!state.friends.ready) {
            item(key = "loading") { FriendsLoading() }
            return@SettingsDetailScaffold
        }
        if (state.isOffline) item(key = "offline") { CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.friends_offline)) }
        item(key = "card") {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(36.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val change = stringResource(R.string.friends_picture_change)
                    Box(
                        Modifier.clip(RoundedCornerShape(40.dp))
                            .clickable(enabled = !pictureBusy, role = Role.Button) {
                                if (isPhoto || profile == null) {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                } else editingFace = true
                            }
                            .semantics { contentDescription = change },
                    ) {
                        FriendPicture(me.picture, name ?: me.name, me.accountId, 128.dp)
                        Surface(
                            color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shape = CircleShape,
                            modifier = Modifier.align(Alignment.BottomEnd).size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (pictureBusy) LoadingIndicator(Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
                                else Icon(if (isPhoto) Icons.Rounded.CameraAlt else Icons.Rounded.Edit, null, Modifier.size(20.dp))
                            }
                        }
                    }
                    Text(
                        (name ?: me.name).ifBlank { stringResource(R.string.friends_card_nameless) },
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                    )
                    me.username?.let { Text("@$it", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                    if (pictureFailed) Text(
                        stringResource(R.string.friends_picture_failed), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    )
                    if (isPhoto || me.picture == null) TextButton(
                        onClick = {
                            scope.launch {
                                pictureBusy = true
                                pictureFailed = CloudCard.useFace().let { it == null || it is CloudFriends.Outcome.Refused }
                                pictureBusy = false
                            }
                        },
                        enabled = !pictureBusy,
                    ) { Text(stringResource(R.string.friends_picture_face)) }
                    if (!isPhoto) TextButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !pictureBusy,
                    ) { Text(stringResource(R.string.kp_photo_choose)) }
                    if (me.picture != null) TextButton(onClick = { runner.run("set_profile", "picture" to null, key = "picture") }, enabled = !pictureBusy) {
                        Text(stringResource(R.string.friends_picture_remove))
                    }
                }
            }
        }
        item(key = "words") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name ?: me.name, onValueChange = { name = it.take(NAME_LENGTH) },
                    label = { Text(stringResource(R.string.friends_card_name)) }, singleLine = true, shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bio ?: me.bio, onValueChange = { bio = clipBytes(it, BIO_BYTES) },
                    label = { Text(stringResource(R.string.friends_card_bio)) }, maxLines = 4, shape = RoundedCornerShape(20.dp),
                    supportingText = { Text(stringResource(R.string.friends_card_seen_by)) },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val called = (name ?: me.name).trim()
                        runner.run("set_profile", "name" to called, "bio" to (bio ?: me.bio).trim()) {
                            haptics.confirm()
                            if (name != null && profile != null) profileManager.updateIdentity(profile.id, name = called)
                            name = null
                            bio = null
                        }
                    },
                    enabled = changed && runner.busy == null && (name ?: me.name).isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    if (runner.busy == "set_profile") LoadingIndicator(Modifier.size(26.dp)) else Text(stringResource(R.string.friends_save))
                }
            }
        }
        item(key = "username") { UsernameCard(me.username) }
        item(key = "favourite") {
            Column {
                FriendsHeader(stringResource(R.string.friends_favourite))
                FriendsRow(
                    me.favourite?.title ?: stringResource(R.string.friends_favourite_pick), 0, 1,
                    onClick = { picking = true },
                    leading = { if (me.favourite != null) ItemArtwork(me.favourite, 48.dp) else RowMark(Icons.Rounded.Favorite) },
                    trailing = if (me.favourite != null) {
                        { TextButton(onClick = { runner.run("set_profile", "favourite" to null, key = "favourite") }) { Text(stringResource(R.string.friends_remove)) } }
                    } else null,
                ) { RowNote(me.favourite?.artist ?: stringResource(R.string.friends_favourite_note)) }
            }
        }
    }

    if (editingFace && profile != null) ProfileEditSheet(
        profile = profile, card = cards[profile.id] ?: KodaProfileCard(), store = profileStore, profileManager = profileManager,
        photos = false, onDismiss = { editingFace = false },
    )
    if (picking) FavouriteSheet(
        onPick = {
            picking = false
            runner.run("set_profile", "favourite" to it.toJson(), key = "favourite")
        },
        onDismiss = { picking = false },
    )
}

/** The @name: checked as it is typed, taken with one tap, given up with a warning. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UsernameCard(current: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val runner = rememberFriendsRunner()
    var typed by rememberSaveable(current) { mutableStateOf(current.orEmpty()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var refused by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val wanted = typed.trim().trimStart('@').lowercase()

    LaunchedEffect(wanted) {
        problem = null
        if (wanted.isEmpty() || wanted == current) return@LaunchedEffect
        // Not while a name is only half written.
        delay(350)
        problem = try {
            val answer = CloudFriends.ask("check_username", "username" to wanted)
            answer.optString("problem").takeIf { !answer.optBoolean("ok") && it.isNotEmpty() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = typed,
                onValueChange = {
                    typed = it.take(24)
                    refused = null
                },
                label = { Text(stringResource(R.string.friends_username)) }, leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                singleLine = true, enabled = !busy, isError = problem != null || refused != null, shape = RoundedCornerShape(20.dp),
                supportingText = {
                    Text(
                        refused ?: when (problem) {
                            null -> stringResource(R.string.friends_username_note)
                            "short" -> stringResource(R.string.friends_username_short)
                            "long" -> stringResource(R.string.friends_username_long)
                            "start" -> stringResource(R.string.friends_username_start)
                            else -> stringResource(R.string.friends_username_letters)
                        },
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                },
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (current != null) TextButton(onClick = { clearing = true }, enabled = !busy) { Text(stringResource(R.string.friends_username_clear)) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            when (val outcome = CloudFriends.finish("set_username", "username" to wanted)) {
                                CloudFriends.Outcome.Done -> haptics.confirm()
                                CloudFriends.Outcome.Waiting -> refused = context.getString(R.string.friends_waiting_connection)
                                is CloudFriends.Outcome.Refused -> refused = failureText(context, outcome.event)
                            }
                            busy = false
                        }
                    },
                    enabled = !busy && wanted.isNotEmpty() && wanted != current && problem == null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (busy) LoadingIndicator(Modifier.size(24.dp))
                    else Text(stringResource(if (current == null) R.string.friends_username_take else R.string.friends_username_change))
                }
            }
        }
    }
    if (clearing) CloudConfirm(
        Icons.Rounded.AlternateEmail, stringResource(R.string.friends_username_clear_title),
        stringResource(R.string.friends_username_clear_body, current.orEmpty()), stringResource(R.string.friends_username_clear),
        onDismiss = { clearing = false },
        onConfirm = {
            clearing = false
            runner.run("clear_username")
        },
        destructive = true,
    )
}

/** Choosing a favourite: what is played most here, or anything by its name. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FavouriteSheet(onPick: (CloudLive.SendItem) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var query by rememberSaveable { mutableStateOf("") }
    var most by remember { mutableStateOf<List<CloudLive.SendItem>?>(null) }
    var found by remember { mutableStateOf<List<CloudLive.SendItem>?>(null) }
    LaunchedEffect(Unit) {
        most = StatsRepository(context).loadHistory()
            .filter { it.source == SongSource.YOUTUBE && it.songId.isNotBlank() }
            .groupBy { it.songId }.values.sortedByDescending { it.size }.take(30)
            .map { plays -> plays.first().let { CloudLive.SendItem("song", it.songId, it.title, it.artist, it.thumbnailUrl, it.duration) } }
    }
    LaunchedEffect(query) {
        found = null
        if (query.isBlank()) return@LaunchedEffect
        delay(450)
        found = try {
            // A search can name one song twice, and a list row needs its own key.
            YouTubeRepository(context).search(query.trim()).mapNotNull { CloudLive.SendItem.of(it) }.distinctBy { it.youtubeId }.take(30)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
    val shown = if (query.isBlank()) most else found
    AdaptiveModalSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.friends_favourite_pick), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            SearchField(query, { query = it }, stringResource(R.string.friends_favourite_search))
            LazyColumn(Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 520.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when {
                    shown == null -> item { FriendsLoading(stringResource(R.string.friends_searching)) }
                    shown.isEmpty() -> item {
                        Text(
                            stringResource(if (query.isBlank()) R.string.friends_favourite_none else R.string.friends_favourite_not_found),
                            Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> itemsIndexed(shown, key = { _, it -> it.youtubeId }) { index, item ->
                        FriendsRow(
                            item.title, index, shown.size, onClick = { onPick(item) }, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            leading = { ItemArtwork(item, 48.dp) },
                        ) { RowNote(item.artist) }
                    }
                }
                item { Spacer(Modifier.size(20.dp)) }
            }
        }
    }
}
