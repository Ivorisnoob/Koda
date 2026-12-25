package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateSet
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.launch
import org.json.JSONArray

private const val ITEM_NOTE_BYTES = 280

/**
 * Sends [item] to one friend or several, with a few words along. Whoever
 * is listening now comes first.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SendToFriendsSheet(item: CloudLive.SendItem, onDismiss: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val chosen = remember { mutableStateSetOf<String>() }
    var note by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        PickerColumn { picker ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ItemArtwork(item, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.friends_send_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        itemLine(item), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.friends.friends.isEmpty()) {
                FriendsEmpty(stringResource(R.string.friends_empty_title), stringResource(R.string.friends_send_nobody)) {
                    WideButton(stringResource(R.string.friends_add), Icons.Rounded.PersonAdd) {
                        onDismiss()
                        host?.go?.invoke(FriendsRoutes.ADD)
                    }
                }
            } else {
                FriendPicker(state.friends, chosen, picker)
                OutlinedTextField(
                    value = note, onValueChange = { note = clipBytes(it, ITEM_NOTE_BYTES) }, enabled = !busy,
                    label = { Text(stringResource(R.string.friends_send_note)) }, maxLines = 3, shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth(),
                )
                WideButton(
                    if (chosen.size > 1) pluralStringResource(R.plurals.friends_send_many, chosen.size, chosen.size) else stringResource(R.string.friends_send),
                    Icons.AutoMirrored.Rounded.Send, busy = busy, enabled = chosen.isNotEmpty(),
                ) {
                    busy = true
                    val to = chosen.toList()
                    scope.launch {
                        val outcome = CloudFriends.finish("send_item", "to" to JSONArray(to), "item" to item.toJson(), "note" to note.trim(), timeoutMs = 12_000)
                        busy = false
                        val name = state.friends.nameOf(to.first(), context)
                        val word = when (outcome) {
                            CloudFriends.Outcome.Done ->
                                if (to.size == 1) context.getString(R.string.friends_sent_one, name)
                                else context.resources.getQuantityString(R.plurals.friends_sent_many, to.size, to.size)
                            CloudFriends.Outcome.Waiting -> context.getString(R.string.friends_waiting_connection)
                            is CloudFriends.Outcome.Refused -> failureText(context, outcome.event)
                        }
                        Toast.makeText(context, word, Toast.LENGTH_SHORT).show()
                        if (outcome !is CloudFriends.Outcome.Refused) {
                            haptics.confirm()
                            onDismiss()
                        }
                    }
                }
            }
        }
    }
}

/**
 * A sheet's column around a [FriendPicker]. The list gives way so the button
 * under it stays in sight; where that would leave no list at all, with the
 * keyboard up or a phone on its side, the whole column scrolls instead.
 */
@Composable
fun PickerColumn(content: @Composable ColumnScope.(picker: Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().imePadding()) {
        val isShort = maxHeight < 560.dp
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxWidth().then(if (isShort) Modifier.verticalScroll(scroll) else Modifier).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content(if (isShort) Modifier else Modifier.weight(1f, fill = false)) }
    }
}

/** Friends to tick, with a field to find one among many. [exclude] are already in on it. */
@Composable
fun FriendPicker(
    friends: FriendsState,
    chosen: SnapshotStateSet<String>,
    modifier: Modifier = Modifier,
    exclude: Set<String> = emptySet(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    val haptics = rememberKodaHaptics()
    // Settled when it opens: a row must not move away under the finger.
    val order = remember(friends.friends.map { it.accountId }, exclude) {
        friends.friends.filter { it.accountId !in exclude && !it.isForked }
            .sortedWith(compareByDescending<FriendsState.Friend> { it.now?.isPlaying == true }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .map { it.accountId }
    }
    val matching = friends.matching(query).associateBy { it.accountId }
    val shown = order.mapNotNull { matching[it] }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (order.size >= 8) SearchField(query, { query = it }, stringResource(R.string.friends_search))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (shown.isEmpty()) item {
                Text(
                    stringResource(if (query.isBlank()) R.string.friends_everyone_in else R.string.friends_search_none, query.trim()),
                    Modifier.fillMaxWidth().padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            itemsIndexed(shown, key = { _, it -> it.accountId }) { index, friend ->
                val on = friend.accountId in chosen
                FriendsRow(
                    friend.name.ifBlank { stringResource(R.string.friends_someone) }, index, shown.size,
                    Modifier.semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(on)
                    },
                    onClick = {
                        haptics.toggle(!on)
                        if (on) chosen.remove(friend.accountId) else chosen.add(friend.accountId)
                    },
                    color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    leading = { FriendPicture(friend.picture, friend.name, friend.accountId, 44.dp, listening = friend.now?.isPlaying == true) },
                    trailing = {
                        if (on) Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shape = CircleShape) {
                            Icon(Icons.Rounded.Check, null, Modifier.padding(6.dp).size(18.dp))
                        } else Spacer(Modifier.width(30.dp))
                    },
                ) {
                    val now = friend.now?.takeIf { it.isPlaying }
                    if (now != null) ListeningLine(now, color = MaterialTheme.colorScheme.onSurfaceVariant) else friend.username?.let { RowNote("@$it") }
                }
            }
        }
    }
}
