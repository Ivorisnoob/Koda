package com.ivor.ivormusic.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.KodaCopy
import com.ivor.ivormusic.ui.onboarding.JoinedRow
import com.ivor.ivormusic.ui.onboarding.JoinedRows
import com.ivor.ivormusic.ui.settings.BigAction
import com.ivor.ivormusic.ui.settings.CloudNote
import java.text.NumberFormat

/** What comes along into the new Koda profile, each with its number once it is there. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KodaCopyRows(copy: KodaCopy.State, modifier: Modifier = Modifier) = JoinedRows(modifier) {
    KodaCopy.Part.entries.forEach { part ->
        val count = copy.counts[part]?.takeIf { !copy.hasFailed }
        val isNow = copy.isRunning && copy.now == part
        JoinedRow(
            icon = when (part) {
                KodaCopy.Part.LIKES -> Icons.Rounded.Favorite
                KodaCopy.Part.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
                KodaCopy.Part.CHANNELS -> Icons.Rounded.Subscriptions
                KodaCopy.Part.HISTORY -> Icons.Rounded.History
            },
            title = stringResource(
                when (part) {
                    KodaCopy.Part.LIKES -> R.string.fi_part_likes
                    KodaCopy.Part.PLAYLISTS -> R.string.fi_part_playlists
                    KodaCopy.Part.CHANNELS -> R.string.fi_part_channels
                    KodaCopy.Part.HISTORY -> R.string.fi_part_history
                }
            ),
            subtitle = if (isNow && part == KodaCopy.Part.PLAYLISTS && copy.playlistsToRead > 0) {
                stringResource(R.string.fi_part_progress, copy.playlistsRead, copy.playlistsToRead)
            } else null,
        ) {
            if (count != null) Text(NumberFormat.getIntegerInstance().format(count), style = MaterialTheme.typography.titleLargeEmphasized)
            else if (isNow) LoadingIndicator(Modifier.size(32.dp))
        }
    }
}

/** What there is to say about [copy] besides its numbers, if anything. */
@Composable
internal fun copyWords(copy: KodaCopy.State): String? = when {
    copy.hasFailed -> stringResource(R.string.fi_copy_failed)
    copy.made != null && copy.isPartial -> stringResource(R.string.fi_copy_partial)
    else -> null
}

/** The Koda Cloud page on a Google profile: a Koda profile beside it, or this one without Google. */
@Composable
internal fun GoogleProfileCloud(onUseInstead: () -> Unit) {
    val context = LocalContext.current
    val copy by KodaCopy.state.collectAsStateWithLifecycle()
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        CloudNote(Icons.Rounded.AccountCircle, stringResource(R.string.fi_settings_google))
        if (copy.isRunning) KodaCopyRows(copy)
        copyWords(copy)?.takeIf { copy.hasFailed }?.let { CloudNote(Icons.Rounded.AccountCircle, it) }
        BigAction(stringResource(R.string.fi_settings_copy), Icons.Rounded.LibraryMusic, busy = copy.isRunning, onClick = { KodaCopy.start(context) })
        TextButton(onClick = onUseInstead, enabled = !copy.isRunning) { Text(stringResource(R.string.choice_use_cloud)) }
    }
}
