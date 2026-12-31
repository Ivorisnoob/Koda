package com.ivor.ivormusic.data

import android.content.Context
import com.ivor.ivormusic.cloud.CloudFiles
import com.ivor.ivormusic.cloud.KodaCloud

/**
 * A profile has one account: Google's or Koda Cloud's, never both.
 *
 * With both, a like or a saved playlist was written to two places that each
 * thought they were the library, and what one of them removed came back from
 * the other. The rule is the profile's and not the device's, because that is
 * how both accounts are kept: another profile may have the other kind.
 *
 * - Signing in to Google from a device-only profile makes a profile of its own
 *   ([SessionManager.startSession]), so a Koda Cloud profile stays as it is.
 *   `ui/auth/GoogleSignInNotice` says so first.
 * - Koda Cloud is refused where an account is made, joined or recovered on a
 *   Google profile (`KodaCloud.requireNoGoogle`); its page offers the change.
 * - Koda Cloud was out before the rule was, so a profile may already have both.
 *   Its Koda Cloud account then stays closed, nothing deleted, until the
 *   listener says which one stays (`ui/account/AccountChoiceDialog`).
 */
object AccountChoice {
    /** A profile that stands for a Google account, signed in at this moment or not. */
    fun usesGoogle(context: Context, profileId: String): Boolean =
        ProfileManager(context).get(profileId)?.isLocal == false

    fun usesCloud(context: Context, profileId: String): Boolean = CloudFiles.hasAccount(context, profileId)

    /** [profileId] stays with Google: this device leaves its Koda Cloud account. */
    suspend fun keepGoogle(profileId: String) = KodaCloud.leave(profileId)

    /** [profileId] stays with Koda Cloud, or is about to: its Google account is taken off it. */
    fun keepCloud(context: Context, profileId: String) {
        AccountSwitcher(context).giveUpGoogle(profileId)
        KodaCloud.refresh()
    }
}
