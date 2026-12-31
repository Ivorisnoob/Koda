package com.ivor.ivormusic.ui.friends

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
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
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.FriendEvent
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsSharing
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.ui.cloud.CloudFormation
import com.ivor.ivormusic.ui.cloud.PairingQr
import com.ivor.ivormusic.ui.cloud.PairingScanScreen
import com.ivor.ivormusic.ui.cloud.SquaresField
import com.ivor.ivormusic.ui.cloud.canScanPairingCodes
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.launch

/** The most a note with a request may hold, in bytes of UTF-8 (the client's own limit). */
private const val NOTE_BYTES = 200

/** [text] cut to [bytes] of UTF-8 without splitting a character. */
internal fun clipBytes(text: String, bytes: Int): String {
    if (text.toByteArray().size <= bytes) return text
    var end = text.length
    while (end > 0 && text.substring(0, end).toByteArray().size > bytes) end = text.offsetByCodePoints(end, -1)
    return text.substring(0, end)
}

/** The invite to show: the newest that still works and that this phone has the link of. */
private fun FriendsState.openInvite(): FriendsState.Invite? =
    invites.filter { it.link != null && it.usesLeft > 0 && it.expiresMs > System.currentTimeMillis() }.maxByOrNull { it.expiresMs }

fun shareInvite(context: Context, link: String) {
    val text = context.getString(R.string.friends_share_text, link)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.friends_share_link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Becoming friends: this account's own code to show or send, the camera for
 * theirs, or their @name. The code is there without asking for it, because
 * showing it is what most people come here to do.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AddFriendScreen(onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends = state.friends
    val context = LocalContext.current
    val runner = rememberFriendsRunner()
    var scanning by remember { mutableStateOf(false) }
    var made by rememberSaveable { mutableStateOf(false) }
    val invite = friends.openInvite()
    LeaveWithoutFriends(state, onBack)

    LaunchedEffect(state.isOpen, friends.ready, invite == null, made) {
        // Once per visit: one that is used up is replaced when they ask for it.
        if (state.isOpen && friends.ready && invite == null && !made) {
            made = true
            CloudFriends.send("create_invite")
        }
    }

    SettingsDetailScaffold(title = stringResource(R.string.friends_add), onBack = onBack, itemSpacing = 2.dp) {
        if (state.isOffline) item(key = "offline") {
            Box(Modifier.padding(bottom = 12.dp)) { CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.friends_offline)) }
        }
        // Over the code, so nobody shows it without knowing what comes with it.
        if (state.isOpen && friends.ready) item(key = "new") { NewFriendsSee(Modifier.padding(bottom = 12.dp)) }
        item(key = "code") {
            InviteCode(
                invite = invite,
                name = friends.me.name,
                // On its way to the server: a scan would find nothing yet.
                isReady = "create_invite" !in friends.busy,
                onShare = { invite?.link?.let { shareInvite(context, it) } },
                onNew = { CloudFriends.send("create_invite") },
            )
        }
        if (canScanPairingCodes(context)) item(key = "scan") {
            FilledTonalButton(
                onClick = { scanning = true }, shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 60.dp),
            ) {
                Icon(Icons.Rounded.QrCodeScanner, null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.friends_scan_theirs), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        item(key = "nameTitle") { FriendsHeader(stringResource(R.string.friends_by_name)) }
        item(key = "name") { AddByName() }

        val requests = friends.outgoing
        val links = friends.invites.filter { it.inviteId != invite?.inviteId && it.usesLeft > 0 && it.expiresMs > System.currentTimeMillis() }
        if (requests.isNotEmpty()) {
            item(key = "outgoingTitle") { FriendsHeader(stringResource(R.string.friends_outgoing)) }
            itemsIndexed(requests, key = { _, it -> "request:${it.requestId}" }) { index, request ->
                FriendsRow(
                    request.username?.let { "@$it" } ?: stringResource(R.string.friends_by_link), index, requests.size, Modifier.animateItem(),
                    leading = { RowMark(Icons.Rounded.HourglassTop) },
                    trailing = {
                        TextButton(onClick = { runner.run("withdraw_request", "request_id" to request.requestId, key = request.requestId) }) {
                            Text(stringResource(R.string.friends_withdraw))
                        }
                    },
                ) {
                    RowNote(
                        if (request.isSending) stringResource(R.string.friends_sending)
                        else stringResource(R.string.friends_asked, timeAgo(request.createdMs)),
                    )
                }
            }
        }
        if (links.isNotEmpty()) {
            item(key = "linksTitle") { FriendsHeader(stringResource(R.string.friends_open_links)) }
            itemsIndexed(links, key = { _, it -> "link:${it.inviteId}" }) { index, link ->
                FriendsRow(
                    stringResource(R.string.friends_invite_link), index, links.size, Modifier.animateItem(),
                    onClick = link.link?.let { { shareInvite(context, it) } },
                    leading = { RowMark(Icons.Rounded.Link) },
                    trailing = {
                        TextButton(onClick = { runner.run("withdraw_invite", "invite_id" to link.inviteId, key = link.inviteId) }) {
                            Text(stringResource(R.string.friends_withdraw))
                        }
                    },
                ) { RowNote(stringResource(R.string.friends_works_until, untilWhen(link.expiresMs))) }
            }
        }
    }

    if (scanning) PairingScanScreen(
        onFound = {
            scanning = false
            CloudFriends.openInvite(it)
        },
        onTypeInstead = { scanning = false },
        onClose = { scanning = false },
        accepts = CloudFriends::isInvite,
        hint = R.string.friends_scan_hint,
        insteadLabel = R.string.friends_by_name_instead,
        refusedBody = R.string.friends_scan_refused,
    )
}

/** "Thu 31 Dec", in the phone's own way of writing a day. */
@Composable
fun untilWhen(ms: Long): String = android.text.format.DateUtils.formatDateTime(
    LocalContext.current, ms, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or
        android.text.format.DateUtils.FORMAT_ABBREV_ALL,
)

/** This account's code: the squares fly into it, and it is what the other person scans. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InviteCode(invite: FriendsState.Invite?, name: String, isReady: Boolean, onShare: () -> Unit, onNew: () -> Unit) {
    val link = invite?.link?.takeIf { isReady }
    val qr = remember(link) { link?.let(PairingQr::of) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(36.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SquaresField(
                qr?.let { CloudFormation.Code(it) } ?: CloudFormation.Galaxy,
                Modifier.widthIn(max = 340.dp).fillMaxWidth().height(300.dp),
                count = 1200, resting = 420,
                description = stringResource(R.string.friends_code_description).takeIf { qr != null },
            )
            Text(
                if (qr == null) stringResource(R.string.friends_code_making)
                else if (name.isBlank()) stringResource(R.string.friends_code_title) else stringResource(R.string.friends_code_title_name, name),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                if (invite != null) stringResource(R.string.friends_code_body, untilWhen(invite.expiresMs)) else stringResource(R.string.friends_code_wait),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onNew, enabled = isReady) { Text(stringResource(R.string.friends_code_new)) }
                Button(onClick = onShare, enabled = link != null, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.friends_share_link))
                }
            }
        }
    }
}

/** Finding someone by their @name, with a word along so they know who asks. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddByName() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val haptics = rememberKodaHaptics()
    var username by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val name = username.trim().trimStart('@').lowercase()

    fun send() {
        if (busy || name.isEmpty()) return
        keyboard?.hide()
        busy = true
        said = null
        scope.launch {
            FriendsSharing.asked(name)
            val ended = CloudFriends.settle("add_by_username", "username" to name, "note" to note.trim()) {
                it.type == "request_sent" || it.type == "friend_added"
            }
            busy = false
            if (ended?.type == "error") FriendsSharing.asked(name, stands = false)
            said = when (ended?.type) {
                "request_sent" -> true to context.getString(R.string.friends_request_sent, name)
                "friend_added" -> true to context.getString(R.string.friends_notice_added, ended.text("name") ?: "@$name")
                "error" -> false to failureText(context, ended)
                else -> true to context.getString(if (CloudFriends.state.value.isOffline) R.string.friends_waiting_connection else R.string.friends_invite_almost)
            }
            if (said?.first == true) {
                haptics.confirm()
                username = ""
                note = ""
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = username, onValueChange = {
                    // A chat app may not make the link tappable: pasting the whole message here does the same.
                    val link = CloudFriends.inviteIn(it)
                    if (link != null) {
                        username = ""
                        keyboard?.hide()
                        CloudFriends.openInvite(link)
                    } else username = it.take(40)
                    said = null
                },
                label = { Text(stringResource(R.string.friends_their_name)) },
                supportingText = { Text(stringResource(R.string.friends_or_paste)) },
                leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                singleLine = true, enabled = !busy, shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note, onValueChange = { note = clipBytes(it, NOTE_BYTES) },
                label = { Text(stringResource(R.string.friends_note_optional)) },
                placeholder = { Text(stringResource(R.string.friends_note_hint)) },
                enabled = !busy, maxLines = 3, shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedContent(said, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "said") { word ->
                if (word != null) Text(
                    word.second, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    color = if (word.first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(onClick = ::send, enabled = !busy && name.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                if (busy) LoadingIndicator(Modifier.size(26.dp))
                else Text(stringResource(R.string.friends_send_request))
            }
        }
    }
}

/**
 * An invite link someone sent, opened from anywhere: who can use it, what
 * becoming friends means, and the way there. With no Koda Cloud account yet it
 * says what one is and leads to making it; the link is asked for again after,
 * since it is a secret and is never written down here.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InviteSheet(link: String, onDismiss: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val cloud by KodaCloud.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    var note by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf<FriendEvent?>(null) }
    var waits by remember { mutableStateOf(false) }
    // Follows the switch for new friends until it is answered here: the account may still be opening.
    val newFriends by FriendsSharing.choice.collectAsStateWithLifecycle()
    var answered by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val share = answered ?: newFriends.on
    val origin = remember(link) { runCatching { android.net.Uri.parse(link).getQueryParameter("s") }.getOrNull() }
    val reading = state.isOpen
    var sameServer by remember { mutableStateOf<Boolean?>(null) }
    var broken by remember { mutableStateOf(false) }
    LaunchedEffect(link, reading) {
        if (!reading) return@LaunchedEffect
        try {
            val read = CloudFriends.ask("read_link", "link" to link)
            // A refusal comes as an event beside the answer.
            val refused = read.optJSONArray("events")?.optJSONObject(0)?.optString("type") == "error"
            broken = refused
            sameServer = read.optBoolean("same_server", !refused)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            broken = true
        }
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val added = ended?.takeIf { it.type == "friend_added" }
            SquaresField(
                when {
                    added != null -> CloudFormation.Check
                    busy -> CloudFormation.Ring
                    broken || sameServer == false -> CloudFormation.Fall
                    else -> CloudFormation.Globe
                },
                Modifier.fillMaxWidth().height(170.dp),
            )
            when {
                added != null -> {
                    val friend = state.friends.friend(added.text("account_id"))
                    val name = friend?.name?.takeIf { it.isNotBlank() } ?: added.text("name") ?: stringResource(R.string.friends_someone)
                    FriendPicture(friend?.picture, name, added.text("account_id").orEmpty(), 84.dp)
                    SheetWords(stringResource(R.string.friends_notice_added, name), stringResource(R.string.friends_added_body))
                    ShareChoice(name, share) {
                        answered = it
                        CloudFriends.send("set_sharing", "account_id" to added.text("account_id"), "share" to it)
                    }
                    WideButton(stringResource(R.string.friends_see_card, name), Icons.Rounded.Check) {
                        onDismiss()
                        added.text("account_id")?.let { host?.go?.invoke(FriendsRoutes.friend(it)) }
                    }
                }
                !cloud.isAvailable || (cloud.hasAccount && state.access == CloudFriends.Access.NONE) -> {
                    SheetWords(stringResource(R.string.friends_invite_title), stringResource(R.string.friends_invite_unsupported))
                    WideButton(stringResource(R.string.cloud_ok), null, onClick = onDismiss)
                }
                !state.isOpen -> {
                    SheetWords(stringResource(R.string.friends_invite_title), stringResource(R.string.friends_invite_no_account))
                    WideButton(stringResource(R.string.friends_open_cloud), Icons.Rounded.PersonAdd) {
                        // The friend's server, so the account is made where they can be friends.
                        origin?.takeIf { it.startsWith("https://") }?.let { KodaCloud.serverDraft = it }
                        host?.openCloud?.invoke()
                        onDismiss()
                    }
                }
                broken || ended?.type == "error" -> {
                    SheetWords(
                        stringResource(R.string.friends_invite_failed),
                        ended?.let { failureText(context, it) } ?: stringResource(R.string.friends_error_bad_link),
                    )
                    WideButton(stringResource(R.string.cloud_ok), null, onClick = onDismiss)
                }
                sameServer == false -> {
                    SheetWords(stringResource(R.string.friends_invite_failed), stringResource(R.string.friends_error_other_server))
                    WideButton(stringResource(R.string.cloud_ok), null, onClick = onDismiss)
                }
                waits -> {
                    // Friends already, but their phone has not said who it is yet.
                    SheetWords(
                        stringResource(R.string.friends_invite_title),
                        stringResource(if (state.isOffline) R.string.friends_waiting_connection else R.string.friends_invite_almost),
                    )
                    WideButton(stringResource(R.string.cloud_ok), null, onClick = onDismiss)
                }
                else -> {
                    SheetWords(stringResource(R.string.friends_invite_title), stringResource(R.string.friends_invite_body))
                    OutlinedTextField(
                        value = note, onValueChange = { note = clipBytes(it, NOTE_BYTES) }, enabled = !busy,
                        label = { Text(stringResource(R.string.friends_note_optional)) }, maxLines = 3,
                        shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                    )
                    ShareChoice(null, share) { answered = it }
                    WideButton(stringResource(R.string.friends_become), Icons.Rounded.PersonAdd, busy = busy) {
                        busy = true
                        scope.launch {
                            FriendsSharing.usingLink(share)
                            val end = CloudFriends.settle("add_by_link", "link" to link, "note" to note.trim(), timeoutMs = 20_000) { it.type == "friend_added" }
                            busy = false
                            if (end == null) waits = true else ended = end
                            if (end?.type == "error") FriendsSharing.linkFailed()
                            if (end?.type == "friend_added") haptics.confirm()
                        }
                    }
                    TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.friends_not_now)) }
                }
            }
        }
    }
}

@Composable
internal fun SheetWords(title: String, body: String) {
    Text(
        title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WideButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, enabled = enabled && !busy, shape = RoundedCornerShape(24.dp), modifier = modifier.fillMaxWidth().heightIn(min = 60.dp)) {
        if (busy) LoadingIndicator(Modifier.size(28.dp))
        else icon?.let { Icon(it, null) }
        if (icon != null || busy) Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}
