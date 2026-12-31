package com.ivor.ivormusic.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.FriendsSharing
import com.ivor.ivormusic.data.IncognitoMode
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold

/**
 * Who sees what this account plays: one switch that hides it from everyone,
 * and one for each friend. The sentence at the top always says how it stands.
 */
@Composable
fun FriendsPrivacyScreen(onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends = state.friends
    val context = LocalContext.current
    val runner = rememberFriendsRunner()
    var query by rememberSaveable { mutableStateOf("") }
    val choice by FriendsSharing.choice.collectAsStateWithLifecycle()
    val incognito = IncognitoMode.isEnabled(context)
    LeaveWithoutFriends(state, onBack)

    SettingsDetailScaffold(title = stringResource(R.string.friends_privacy), onBack = onBack, itemSpacing = 2.dp) {
        item(key = "hidden") {
            val hidden = friends.me.hidden
            val colors = MaterialTheme.colorScheme
            Surface(
                checked = hidden, onCheckedChange = { CloudFriends.send("set_hidden", "hidden" to it) },
                color = if (hidden) colors.tertiaryContainer else colors.surfaceContainerHigh,
                contentColor = if (hidden) colors.onTertiaryContainer else colors.onSurface,
                shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.friends_hide_all), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(if (hidden) R.string.friends_hide_all_on else R.string.friends_hide_all_off),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = hidden, onCheckedChange = null)
                }
            }
        }
        if (incognito) item(key = "incognito") {
            Column(Modifier.padding(top = 10.dp)) { CloudNote(Icons.Rounded.VisibilityOff, stringResource(R.string.friends_incognito_note)) }
        }
        item(key = "new") { NewFriendsSee(Modifier.padding(top = 10.dp)) }
        item(key = "each") { FriendsHeader(stringResource(R.string.friends_privacy_each)) }
        if (friends.friends.isEmpty()) item(key = "none") {
            Text(
                stringResource(if (choice.on) R.string.friends_privacy_none_yet else R.string.friends_privacy_none), Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (friends.friends.size >= 12) item(key = "search") {
            SearchField(query, { query = it }, stringResource(R.string.friends_search), Modifier.padding(bottom = 10.dp))
        }
        val shown = friends.matching(query)
        itemsIndexed(shown, key = { _, it -> "friend:${it.accountId}" }) { index, friend ->
            FriendsRow(
                friend.name.ifBlank { stringResource(R.string.friends_someone) }, index, shown.size, Modifier.animateItem(),
                onClick = { CloudFriends.send("set_sharing", "account_id" to friend.accountId, "share" to !friend.sharing) },
                leading = { FriendPicture(friend.picture, friend.name, friend.accountId, 44.dp) },
                trailing = {
                    Switch(
                        checked = friend.sharing,
                        onCheckedChange = { CloudFriends.send("set_sharing", "account_id" to friend.accountId, "share" to it) },
                    )
                },
            ) {
                RowNote(
                    when {
                        friend.sharing && friends.me.hidden -> stringResource(R.string.friends_would_see)
                        friend.sharing -> stringResource(R.string.friends_sees_you)
                        else -> stringResource(R.string.friends_sees_nothing)
                    }
                )
            }
        }
        item(key = "what") {
            Text(
                stringResource(R.string.friends_privacy_what), Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (friends.blocked.isNotEmpty()) {
            item(key = "blockedTitle") { FriendsHeader(stringResource(R.string.friends_blocked)) }
            itemsIndexed(friends.blocked, key = { _, it -> "blocked:${it.accountId}" }) { index, blocked ->
                FriendsRow(
                    blocked.name.ifBlank { stringResource(R.string.friends_someone) }, index, friends.blocked.size, Modifier.animateItem(),
                    leading = { RowMark(Icons.Rounded.Block) },
                    trailing = {
                        TextButton(
                            onClick = { runner.run("unblock", "account_id" to blocked.accountId, key = blocked.accountId) },
                            enabled = runner.busy == null,
                        ) { Text(stringResource(R.string.friends_unblock)) }
                    },
                ) { RowNote(stringResource(R.string.friends_blocked_note)) }
            }
        }
    }
}
