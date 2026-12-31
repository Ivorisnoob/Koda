package com.ivor.ivormusic.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.data.AccountChoice
import com.ivor.ivormusic.data.ProfileManager
import kotlinx.coroutines.launch

/**
 * Asked at launch of a profile that has both accounts, from before it could
 * have only one ([AccountChoice]). Put off, it comes back with the next launch
 * and stays on the Koda Cloud page; Koda Cloud waits until then.
 */
@Composable
fun AccountChoicePrompt(isEnabled: Boolean) {
    val state by KodaCloud.state.collectAsStateWithLifecycle()
    var putOff by rememberSaveable { mutableStateOf<String?>(null) }
    val profile = state.needsChoice?.takeIf { isEnabled && it != putOff } ?: return
    AccountChoiceDialog(profile, onDismiss = { putOff = profile })
}

/** Koda Cloud or Google for [profileId]. Nothing is picked beforehand: either one gives something up. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccountChoiceDialog(profileId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val name = remember(profileId) { ProfileManager(context).get(profileId)?.name.orEmpty() }
    var keepsCloud by rememberSaveable(profileId) { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.choice_title), textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.choice_body, name))
                Choice(
                    Icons.Rounded.Cloud, stringResource(R.string.choice_cloud), stringResource(R.string.choice_cloud_sub),
                    selected = keepsCloud == true, enabled = !busy, onClick = { keepsCloud = true },
                )
                Choice(
                    Icons.Rounded.AccountCircle, stringResource(R.string.choice_google), stringResource(R.string.choice_google_sub),
                    selected = keepsCloud == false, enabled = !busy, onClick = { keepsCloud = false },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cloud = keepsCloud ?: return@Button
                    busy = true
                    scope.launch {
                        if (cloud) AccountChoice.keepCloud(context, profileId) else AccountChoice.keepGoogle(profileId)
                        onDismiss()
                    }
                },
                enabled = keepsCloud != null && !busy,
            ) {
                if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(stringResource(R.string.choice_go))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.choice_later)) } },
    )
}

@Composable
private fun Choice(icon: ImageVector, title: String, body: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Surface(
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        shape = shape,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
        modifier = Modifier.fillMaxWidth().clip(shape).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
