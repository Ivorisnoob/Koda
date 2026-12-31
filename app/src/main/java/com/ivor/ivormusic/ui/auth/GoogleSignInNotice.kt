package com.ivor.ivormusic.ui.auth

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.AccountChoice
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.ui.settings.CloudConfirm

/**
 * [signIn], after saying what happens when it starts from a Koda Cloud
 * profile: Google gets a profile of its own, and that one doesn't sync
 * ([AccountChoice]). From any other profile it is just [signIn].
 */
@Composable
internal fun GoogleSignInNotice(onDismiss: () -> Unit, signIn: @Composable () -> Unit) {
    val context = LocalContext.current
    // Read once: signing in changes the active profile while this is still up.
    var told by remember {
        val active = ProfileManager(context).active()
        mutableStateOf(!(active.isLocal && AccountChoice.usesCloud(context, active.id)))
    }
    if (told) signIn()
    else CloudConfirm(
        icon = Icons.Rounded.PersonAdd,
        title = stringResource(R.string.choice_new_profile_title),
        body = stringResource(R.string.choice_new_profile_body),
        confirm = stringResource(R.string.ob_continue),
        onDismiss = onDismiss,
        onConfirm = { told = true },
    )
}
