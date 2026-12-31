package com.ivor.ivormusic.ui.account
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.data.IncognitoMode
import com.ivor.ivormusic.data.AccountSwitcher
import com.ivor.ivormusic.data.Profile
import com.ivor.ivormusic.data.BrandChannel
import com.ivor.ivormusic.data.YouTubeRepository
import com.ivor.ivormusic.ui.profile.shownName

/**
 * The profile switcher.
 *
 * Opened from the home avatar, because that is where the current identity is
 * already shown and it sits under the thumb. A bottom sheet rather than a menu:
 * a row here has to carry an avatar, a name, a handle and sometimes a
 * "reconnect" state, which a dropdown cannot hold legibly.
 *
 * Switching is instant and offline - the cookies are already on device - so
 * there is no confirm step and no blocking spinner. The sheet closes on tap and
 * the feeds refill behind it.
 */
@Composable
fun AccountSwitcherSheet(
    onDismiss: () -> Unit,
    onAddYouTubeAccount: () -> Unit,
    /**
     * Sign back into the profile that is now active, rather than adding a new
     * one. Separate from [onAddYouTubeAccount] because the two must not share
     * a path: adding captures the session into a *new* profile, which for a
     * row that already exists would strand that profile's subscriptions and
     * blocklist on an id nothing is active on any more.
     */
    onReconnectProfile: () -> Unit = onAddYouTubeAccount,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val switcher = remember(context) { AccountSwitcher(context) }
    val profiles by switcher.profiles.collectAsState()
    val activeId by switcher.activeProfileId.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val incognito by IncognitoMode.enabled(context).collectAsState()

    var pendingRemoval by remember { mutableStateOf<Profile?>(null) }
    var showAddLocal by remember { mutableStateOf(false) }
    var showChannelPicker by remember { mutableStateOf(false) }

    /**
     * YouTube profiles with no stored session: restored from a backup, or
     * otherwise never signed into on this device. Resolved once per roster
     * change rather than per row, since each lookup is a decrypt.
     */
    val needSignIn = remember(profiles) {
        profiles.filter { !it.isLocal && !switcher.hasStoredSession(it.id) }
            .map { it.id }
            .toSet()
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = stringResource(R.string.profiles_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
            Text(
                text = stringResource(R.string.profiles_kept_apart),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp)
            )

            profiles.forEach { profile ->
                ProfileRow(
                    profile = profile,
                    isActive = profile.id == activeId,
                    needsSignIn = profile.id in needSignIn,
                    // The last profile standing cannot be deleted, but a
                    // YouTube account on it can still be disconnected - that is
                    // the plain "sign out" case, and it must not disappear just
                    // because the roster has one row.
                    canRemove = profiles.size > 1 || !profile.isLocal,
                    onClick = {
                        // The row has been promising "tap to reconnect" while
                        // doing nothing but switch, so tapping the profile that
                        // was already active was a dead tap. Switch first so
                        // the captured session is stored against this profile,
                        // then hand off to the sign-in flow.
                        val broken = profile.expired || profile.id in needSignIn
                        if (profile.id != activeId) switcher.switchTo(profile.id)
                        onDismiss()
                        if (broken) onReconnectProfile()
                    },
                    onRemove = { pendingRemoval = profile }
                )
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(8.dp))

            AddRow(
                icon = Icons.Rounded.Add,
                title = stringResource(R.string.add_youtube_account),
                subtitle = stringResource(R.string.add_youtube_account_subtitle),
                onClick = {
                    onDismiss()
                    onAddYouTubeAccount()
                }
            )
            // A Google account that manages brand channels signs in as its
            // personal channel; this is the way onto the others. Only offered
            // for a working login, since the list comes from the account.
            val active = profiles.firstOrNull { it.id == activeId }
            if (active != null && !active.isLocal && !active.expired && active.id !in needSignIn) {
                Spacer(Modifier.height(8.dp))
                AddRow(
                    icon = Icons.Rounded.SwitchAccount,
                    title = stringResource(R.string.switch_channel),
                    subtitle = stringResource(R.string.switch_channel_subtitle),
                    onClick = { showChannelPicker = true }
                )
            }
            Spacer(Modifier.height(8.dp))
            AddRow(
                icon = Icons.Rounded.PhoneAndroid,
                title = stringResource(R.string.add_device_profile),
                subtitle = stringResource(R.string.add_device_profile_subtitle),
                onClick = { showAddLocal = true }
            )

            // Incognito lives with the profiles rather than in Settings because
            // it is the same kind of decision - who the app is being right now
            // - and because it is meant to be turned on for one sitting and off
            // again, which a control three screens deep would not be.
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))
            com.ivor.ivormusic.ui.friends.FriendsEntryCard(
                modifier = Modifier.padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                onOpen = onDismiss,
            )
            IncognitoRow(
                enabled = incognito,
                onCheckedChange = { IncognitoMode.setEnabled(context, it) }
            )
        }
    }

    if (showAddLocal) {
        NameProfileDialog(
            onConfirm = { name ->
                showAddLocal = false
                switcher.addLocalProfileAndSwitch(name)
                onDismiss()
            },
            onDismiss = { showAddLocal = false }
        )
    }

    if (showChannelPicker) {
        ChannelPickerDialog(
            activeProfile = profiles.firstOrNull { it.id == activeId },
            onPick = { channel ->
                showChannelPicker = false
                switcher.useChannel(channel)
                onDismiss()
            },
            onDismiss = { showChannelPicker = false }
        )
    }

    pendingRemoval?.let { target ->
        // With one profile left there is nothing to fall back to, so the
        // account is disconnected in place instead of the row being deleted.
        val isLastProfile = profiles.size <= 1
        RemoveProfileDialog(
            profile = target,
            isSignOutOnly = isLastProfile,
            onConfirm = {
                if (isLastProfile) switcher.signOut(target.id) else switcher.remove(target.id)
                pendingRemoval = null
            },
            onDismiss = { pendingRemoval = null }
        )
    }
}

/**
 * The incognito switch.
 *
 * Worded as what it does rather than as a mode name, because "incognito" means
 * subtly different things in different apps and the difference that matters
 * here is which things stop being recorded. Playback, downloads, playlists and
 * likes are untouched, and the subtitle says so: someone who reads this as
 * "nothing I do is saved" would be surprised by a download appearing later.
 */
@Composable
private fun IncognitoRow(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable { onCheckedChange(!enabled) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.incognito_title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = stringResource(R.string.incognito_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = enabled, onCheckedChange = onCheckedChange)
        }
    }
}

/**
 * One profile.
 *
 * An expired session is called out here rather than failing silently later:
 * before profiles, a dead session showed up only as inexplicably empty
 * account screens, with nothing saying that signing in again was the fix.
 */
@Composable
private fun ProfileRow(
    profile: Profile,
    isActive: Boolean,
    /** A YouTube profile with no stored session: restored, or never signed in. */
    needsSignIn: Boolean,
    canRemove: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val flagged = profile.expired || needsSignIn
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "profileRowScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (isActive) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatar(profile = profile, size = 48)

        Spacer(Modifier.width(14.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = profile.shownName(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = if (isActive) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = when {
                // Order matters: a restored profile is also flagged expired,
                // and "signed out" is the accurate half of that. Nothing
                // expired on a phone the account was never signed into.
                needsSignIn -> stringResource(R.string.profile_signed_out)
                profile.expired -> stringResource(R.string.profile_session_expired)
                profile.isLocal -> stringResource(R.string.profile_on_this_device)
                else -> profile.handle ?: stringResource(R.string.profile_youtube_account)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (flagged) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (flagged) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(visible = isActive, enter = fadeIn(), exit = fadeOut()) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.cd_active_profile),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }

        if (canRemove) {
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_remove_profile, profile.shownName()),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * A profile's picture, or a stand-in.
 *
 * A local profile has no avatar by definition, so it gets an icon rather than
 * a broken image - and an expired account is ringed in the error color, so the
 * state is legible from the home avatar too, not only inside this sheet.
 */
@Composable
fun ProfileAvatar(profile: Profile, size: Int, modifier: Modifier = Modifier) {
    val ringColor = if (profile.expired) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(width = if (profile.expired) 2.dp else 0.dp, color = ringColor, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val avatar = profile.avatarUrl
        if (!avatar.isNullOrBlank()) {
            AsyncImage(
                model = avatar,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = if (profile.isLocal) Icons.Rounded.PhoneAndroid
                else Icons.Rounded.PersonOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((size * 0.5f).dp)
            )
        }
    }
}

@Composable
private fun AddRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "addRowScale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NameProfileDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.new_profile_dialog_title)) },
        text = {
            Column {
                Text(
                    text = "It gets its own subscriptions and hidden recommendations, " +
                        "with no Google account involved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.name_label)) },
                    shape = RoundedCornerShape(16.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank()
            ) { Text(stringResource(R.string.action_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun RemoveProfileDialog(
    profile: Profile,
    isSignOutOnly: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = {
            Text(if (isSignOutOnly) stringResource(R.string.sign_out_confirm_title, profile.shownName()) else stringResource(R.string.remove_profile_confirm_title, profile.name))
        },
        text = {
            Text(
                text = when {
                    isSignOutOnly ->
                        "The account is disconnected from this device. Your subscriptions " +
                            "and hidden recommendations stay, and nothing changes on YouTube."
                    profile.isLocal ->
                        "Its subscriptions and hidden recommendations are deleted. " +
                            "Playlists, liked songs and downloads are shared and stay."
                    else ->
                        "Signs this account out on this device and deletes its subscriptions " +
                            "and hidden recommendations. Nothing changes on YouTube itself."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(if (isSignOutOnly) stringResource(R.string.sign_out) else stringResource(R.string.remove)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/**
 * The channels the active profile's Google account can act as, read from the
 * account each time the dialog opens, since brand channels are added and
 * removed on YouTube rather than here.
 *
 * The current channel is ticked and does nothing when tapped. Picking another
 * one switches to its row, adding the row the first time.
 */
@Composable
private fun ChannelPickerDialog(
    activeProfile: Profile?,
    onPick: (BrandChannel) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { YouTubeRepository(context) }
    var channels by remember { mutableStateOf<List<BrandChannel>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        failed = false
        channels = null
        val result = repository.fetchBrandChannels()
        if (result == null) failed = true else channels = result
    }

    fun isCurrent(channel: BrandChannel): Boolean =
        activeProfile != null && (
            (channel.datasyncId != null && channel.datasyncId == activeProfile.datasyncId) ||
                (channel.pageId != null && channel.pageId == activeProfile.pageId) ||
                (activeProfile.datasyncId == null && channel.pageId == activeProfile.pageId)
            )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SwitchAccount, contentDescription = null) },
        title = { Text(stringResource(R.string.channel_picker_title)) },
        text = {
            val list = channels
            when {
                failed -> Text(
                    text = stringResource(R.string.channel_picker_failed),
                    style = MaterialTheme.typography.bodyMedium
                )
                list == null -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
                list.size <= 1 -> Text(
                    text = stringResource(R.string.channel_picker_only_one),
                    style = MaterialTheme.typography.bodyMedium
                )
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    list.forEach { channel ->
                        val current = isCurrent(channel)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !current) { onPick(channel) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (channel.avatarUrl != null) {
                                AsyncImage(
                                    model = channel.avatarUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp).clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.PersonOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = channel.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                channel.handle?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (current) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.cd_current_channel),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (failed) {
                TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.action_try_again)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
