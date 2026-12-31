package com.ivor.ivormusic.ui.settings

import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudHttp
import com.ivor.ivormusic.cloud.CloudPairing
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.ui.cloud.CloudFormation
import com.ivor.ivormusic.ui.cloud.PairingQr
import com.ivor.ivormusic.ui.cloud.PairingScanScreen
import com.ivor.ivormusic.ui.cloud.canScanPairingCodes
import com.ivor.ivormusic.ui.cloud.SplitFlapCode
import com.ivor.ivormusic.ui.cloud.SquaresField
import com.ivor.ivormusic.ui.cloud.WaitingSquares
import com.ivor.ivormusic.ui.onboarding.HeroShape
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** What a refusal says to the person: the server's own reason when there is one. */
private fun Throwable.friendly(): String = (this as? CloudHttp.Failure)?.friendly ?: message.orEmpty()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun KodaCloudHubRow(onClick: () -> Unit, selected: Boolean = false) {
    val state by KodaCloud.state.collectAsStateWithLifecycle()
    SettingsHubRow(
        icon = Icons.Rounded.Cloud,
        title = stringResource(R.string.cloud_title),
        value = when {
            !state.isAvailable -> stringResource(R.string.cloud_not_in_build_short)
            state.needsChoice != null -> stringResource(R.string.choice_open)
            !state.hasAccount -> stringResource(R.string.cloud_off)
            state.isRemoved -> stringResource(R.string.cloud_removed_short)
            state.isSyncing -> stringResource(R.string.cloud_syncing)
            else -> state.server
        },
        onClick = onClick,
        tint = MaterialTheme.colorScheme.primary,
        iconShape = MaterialShapes.Cookie9Sided.toShape(),
        explanation = stringResource(R.string.cloud_intro),
        selected = selected,
    )
}

/** A full-screen step the page opens over itself. */
internal sealed interface CloudSheet {
    data class Pairing(val pairing: CloudPairing) : CloudSheet
    /** The camera, looking for another device's pairing code. */
    data object Scan : CloudSheet
    data class Words(val words: List<String>, val replaced: Boolean) : CloudSheet
    data object Recover : CloudSheet
}

/**
 * Getting an account: making one, joining one with a code, or recovering one,
 * and the steps each opens over the screen ([CloudSetupLayer]). Shared by the
 * Koda Cloud page and the first-run setup, which both offer it.
 */
@Stable
internal class CloudSetup(private val scope: kotlinx.coroutines.CoroutineScope) {
    var sheet by mutableStateOf<CloudSheet?>(null)
    var error by mutableStateOf<String?>(null)
    var joining by mutableStateOf(false)
    var busy by mutableStateOf(false)
        private set
    private var typedServer by mutableStateOf(runCatching { KodaCloud.serverDraft }.getOrDefault(KodaCloud.DEFAULT_SERVER))
    var server: String
        get() = typedServer
        set(value) {
            typedServer = value
            KodaCloud.serverDraft = value
        }

    /** [block] with its button busy; what goes wrong is shown by [CloudSetupLayer]. */
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.friendly()
            } finally {
                busy = false
            }
        }
    }

    fun create() = run {
        val words = KodaCloud.createAccount(server)
        sheet = CloudSheet.Words(words.split(" ").filter { it.isNotBlank() }, replaced = false)
    }
}

@Composable
internal fun rememberCloudSetup(): CloudSetup {
    val scope = rememberCoroutineScope()
    return remember { CloudSetup(scope) }
}

/** The three ways to an account. */
@Composable
internal fun CloudSetupActions(setup: CloudSetup) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BigAction(
            stringResource(R.string.cloud_create), Icons.Rounded.AddCircle, busy = setup.busy,
            enabled = setup.server.isNotBlank(), onClick = setup::create,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(
                onClick = { setup.joining = true }, enabled = !setup.busy,
                modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Icon(Icons.Rounded.QrCode2, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_join), style = MaterialTheme.typography.titleSmall)
            }
            OutlinedButton(
                onClick = { setup.sheet = CloudSheet.Recover }, enabled = !setup.busy,
                modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Icon(Icons.Rounded.Key, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_recover), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** The step the welcome shows as a page of its own. The camera is always over everything. */
internal val CloudSetup.pageSheet: CloudSheet? get() = sheet.takeIf { it !is CloudSheet.Scan }

/** Whether a full-screen step is a page of the screen it is on, which then has the way out of it, or its own window. */
private val LocalStepInPage = staticCompositionLocalOf { false }

/** [sheet] as a page: no window and no ground of its own, so it wears whatever is round it. */
@Composable
internal fun CloudSheetPage(setup: CloudSetup, sheet: CloudSheet) {
    CompositionLocalProvider(LocalStepInPage provides true) { CloudSheetContent(setup, sheet) }
}

/** What [setup] opens over the screen it is on: everything, or with [stepsInPage] only what [CloudSheetPage] doesn't show. */
@Composable
internal fun CloudSetupLayer(setup: CloudSetup, stepsInPage: Boolean = false) {
    if (setup.joining) {
        JoinDialog(
            initialServer = setup.server,
            onDismiss = { setup.joining = false },
            onScan = {
                setup.joining = false
                setup.sheet = CloudSheet.Scan
            },
            onJoin = { code, typedServer ->
                setup.joining = false
                setup.server = typedServer
                setup.sheet = CloudSheet.Pairing(CloudPairing(CloudPairing.Role.JOIN).also { it.startJoining(code, typedServer) })
            },
        )
    }
    setup.error?.let { message ->
        CloudConfirm(
            icon = Icons.Rounded.ErrorOutline,
            title = stringResource(R.string.cloud_error_title),
            body = message,
            confirm = stringResource(R.string.cloud_ok),
            showCancel = false,
            onDismiss = { setup.error = null },
            onConfirm = { setup.error = null },
        )
    }
    setup.sheet?.let { if (!stepsInPage || it is CloudSheet.Scan) CloudSheetContent(setup, it) }
}

@Composable
private fun CloudSheetContent(setup: CloudSetup, open: CloudSheet) {
    val state by KodaCloud.state.collectAsStateWithLifecycle()
    // Only its own: the page going away still answers a tap for a moment.
    val close = { if (setup.sheet == open) setup.sheet = null }
    when (open) {
        is CloudSheet.Pairing -> PairingScreen(open.pairing, server = state.server, onClose = close)
        is CloudSheet.Words -> RecoveryWordsScreen(open.words, open.replaced, onClose = close)
        CloudSheet.Recover -> RecoverScreen(initialServer = setup.server, onClose = close)
        CloudSheet.Scan -> PairingScanScreen(
            onFound = { link -> setup.sheet = CloudSheet.Pairing(CloudPairing(CloudPairing.Role.JOIN).also { it.startJoining(link) }) },
            onTypeInstead = {
                setup.sheet = null
                setup.joining = true
            },
            onClose = close,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun KodaCloudSettingsPage(onBack: () -> Unit) {
    val state by KodaCloud.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val setup = rememberCloudSetup()
    val profileManager = remember { com.ivor.ivormusic.data.ProfileManager(context) }
    val profiles by profileManager.profiles.collectAsStateWithLifecycle()
    val activeProfileId by profileManager.activeProfileId.collectAsStateWithLifecycle()
    // A profile has a Google account or a Koda Cloud one (AccountChoice).
    val usesGoogle = profiles.firstOrNull { it.id == activeProfileId }?.isLocal == false
    val copied by com.ivor.ivormusic.data.KodaCopy.state.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    var confirmInstead by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<KodaCloud.Device?>(null) }
    var removing by remember { mutableStateOf<KodaCloud.Device?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var keptStale by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { KodaCloud.refresh() }
    val live by com.ivor.ivormusic.cloud.CloudLive.state.collectAsStateWithLifecycle()
    val hasFriends = com.ivor.ivormusic.ui.friends.rememberHasFriends()
    var remoteSheet by remember { mutableStateOf<String?>(null) }

    SettingsDetailScaffold(title = stringResource(R.string.cloud_title), onBack = onBack) {
        item(key = "hero") { CloudHero(state) }
        when {
            !state.isAvailable -> item(key = "unavailable") {
                CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.cloud_not_in_build))
            }
            state.isRemoved -> item(key = "removed") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.cloud_removed_body), tone = MaterialTheme.colorScheme.errorContainer)
                    BigAction(stringResource(R.string.cloud_leave), Icons.AutoMirrored.Rounded.Logout, onClick = { setup.run { KodaCloud.leave() } })
                }
            }
            state.needsChoice != null -> item(key = "choice") {
                CloudNote(
                    Icons.Rounded.PauseCircle,
                    stringResource(R.string.choice_body, profiles.firstOrNull { it.id == state.needsChoice }?.name.orEmpty()),
                    tone = MaterialTheme.colorScheme.tertiaryContainer,
                    action = stringResource(R.string.choice_open) to { choosing = true },
                )
            }
            !state.hasAccount && usesGoogle -> item(key = "google") {
                com.ivor.ivormusic.ui.account.GoogleProfileCloud(onUseInstead = { confirmInstead = true })
            }
            !state.hasAccount -> {
                if (copied.made == activeProfileId) item(key = "copied") {
                    CloudNote(
                        Icons.Rounded.CheckCircle,
                        stringResource(if (copied.isPartial) R.string.fi_copy_partial else R.string.fi_settings_copied),
                        tone = MaterialTheme.colorScheme.tertiaryContainer,
                    )
                }
                item(key = "server") { ServerField(setup.server, onChange = { setup.server = it }) }
                item(key = "setup") { CloudSetupActions(setup) }
                item(key = "explain") {
                    CloudNote(Icons.Rounded.Lock, stringResource(R.string.cloud_explain))
                }
            }
            else -> {
                if (state.justRecovered) item(key = "recovered") {
                    CloudNote(
                        Icons.Rounded.Key, stringResource(R.string.cloud_recovered_body),
                        tone = MaterialTheme.colorScheme.tertiaryContainer,
                        action = stringResource(R.string.cloud_done) to { KodaCloud.seenRecoveredDevices() },
                    )
                }
                state.plan?.takeIf { it.isReadOnly }?.let { plan ->
                    item(key = "read_only") {
                        CloudNote(
                            Icons.Rounded.WarningAmber,
                            stringResource(R.string.cloud_plan_read_only, plan.deviceLimit),
                            tone = MaterialTheme.colorScheme.errorContainer,
                        )
                    }
                }
                item(key = "status") { SyncCard(state) }
                if (hasFriends) item(key = "friends") {
                    com.ivor.ivormusic.ui.friends.FriendsEntryCard()
                }
                if (state.readsPlan) item(key = "plan") {
                    SettingsSection(title = stringResource(R.string.cloud_plan)) { PlanCard(state.plan, state.server) }
                }
                if (live.peers.isNotEmpty()) item(key = "live") {
                    SettingsSection(title = stringResource(R.string.cloud_live_on_now)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            live.peers.forEach { peer ->
                                key(peer.id) {
                                    com.ivor.ivormusic.ui.cloud.LiveDeviceRow(
                                        peer,
                                        isMoving = live.takingFrom == peer.id,
                                        onOpen = { remoteSheet = peer.id },
                                    )
                                }
                            }
                            Text(
                                stringResource(R.string.cloud_live_on_now_footer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
                // A device the server hasn't seen in 90 days: offered for removal, once.
                KodaCloud.staleDevices(state).forEach { device ->
                    if (device.id !in keptStale) item(key = "stale_${device.id}") {
                        CloudNote(
                            Icons.Rounded.PhonelinkErase,
                            stringResource(R.string.cloud_device_stale, deviceLabel(device)),
                            tone = MaterialTheme.colorScheme.tertiaryContainer,
                            action = stringResource(R.string.cloud_remove) to { removing = device },
                            secondary = stringResource(R.string.cloud_not_now) to {
                                KodaCloud.keepStaleDevice(state, device)
                                keptStale = keptStale + device.id
                            },
                        )
                    }
                }
                item(key = "devices") {
                    SettingsSection(title = stringResource(R.string.cloud_devices)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.devices.filter { it.isActive }
                                .sortedWith(compareByDescending<KodaCloud.Device> { it.isThisDevice }.thenBy { it.addedMs ?: 0 })
                                .forEach { device ->
                                    key(device.id) {
                                        DeviceCard(
                                            device,
                                            lastSeenMs = KodaCloud.lastSeen(state, device),
                                            onRename = { renaming = device },
                                            onRemove = { removing = device },
                                        )
                                    }
                                }
                            Spacer(Modifier.height(4.dp))
                            // The plan's count is the server's; the list can be a sync behind it,
                            // so a device removed just now frees its place at once.
                            val limit = state.plan?.deviceLimit ?: 0
                            val atLimit = limit > 0 &&
                                minOf(state.plan?.devices ?: 0, state.devices.count { it.isActive }) >= limit
                            BigAction(
                                stringResource(R.string.cloud_add_device), Icons.Rounded.AddLink,
                                onClick = { setup.sheet = CloudSheet.Pairing(CloudPairing(CloudPairing.Role.ADD_DEVICE).also { it.startAddingDevice() }) },
                                enabled = !atLimit,
                            )
                            AnimatedVisibility(atLimit, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                Text(
                                    pluralStringResource(R.plurals.cloud_plan_device_limit, limit, limit),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                }
                item(key = "account") {
                    SettingsSection(title = stringResource(R.string.cloud_account)) {
                        SettingsCard {
                            SettingsRow(
                                icon = Icons.Rounded.Key,
                                title = stringResource(R.string.cloud_replace_words),
                                subtitle = stringResource(R.string.cloud_replace_words_sub),
                                onClick = { confirmReplace = true },
                            )
                            SettingsRow(
                                icon = Icons.AutoMirrored.Rounded.Logout,
                                title = stringResource(R.string.cloud_leave),
                                subtitle = stringResource(R.string.cloud_leave_sub),
                                onClick = { confirmLeave = true },
                            )
                            SettingsRow(
                                icon = Icons.Rounded.DeleteForever,
                                title = stringResource(R.string.cloud_delete),
                                subtitle = stringResource(R.string.cloud_delete_sub),
                                onClick = { confirmDelete = true },
                                tint = SettingsRowDefaults.destructiveTint,
                                titleColor = SettingsRowDefaults.destructiveTint,
                            )
                        }
                    }
                }
            }
        }
        item(key = "bottom") { Spacer(Modifier.height(24.dp)) }
    }

    // Dialogs and the full-screen steps.

    state.needsChoice?.takeIf { choosing }?.let { id ->
        com.ivor.ivormusic.ui.account.AccountChoiceDialog(id, onDismiss = { choosing = false })
    }
    if (confirmInstead) {
        CloudConfirm(
            icon = Icons.Rounded.Cloud,
            title = stringResource(R.string.choice_use_cloud_title),
            body = stringResource(R.string.choice_use_cloud_body),
            confirm = stringResource(R.string.choice_use_cloud_confirm),
            onDismiss = { confirmInstead = false },
            onConfirm = {
                confirmInstead = false
                com.ivor.ivormusic.data.AccountChoice.keepCloud(context, activeProfileId)
            },
        )
    }
    renaming?.let { device ->
        RenameDialog(
            device = device,
            onDismiss = { renaming = null },
            onRename = { name ->
                renaming = null
                setup.run { KodaCloud.rename(device, name) }
            },
        )
    }
    removing?.let { device ->
        CloudConfirm(
            icon = Icons.Rounded.PhonelinkErase,
            title = stringResource(R.string.cloud_remove_title, deviceLabel(device)),
            body = stringResource(R.string.cloud_remove_body),
            confirm = stringResource(R.string.cloud_remove),
            destructive = true,
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                setup.run { KodaCloud.removeDevice(device.id) }
            },
        )
    }
    if (confirmReplace) {
        CloudConfirm(
            icon = Icons.Rounded.Key,
            title = stringResource(R.string.cloud_replace_words),
            body = stringResource(R.string.cloud_replace_body),
            confirm = stringResource(R.string.cloud_replace_confirm),
            onDismiss = { confirmReplace = false },
            onConfirm = {
                confirmReplace = false
                setup.run {
                    val words = KodaCloud.replaceRecoveryWords()
                    setup.sheet = CloudSheet.Words(words.split(" ").filter { it.isNotBlank() }, replaced = true)
                }
            },
        )
    }
    if (confirmLeave) {
        CloudConfirm(
            icon = Icons.AutoMirrored.Rounded.Logout,
            title = stringResource(R.string.cloud_leave_title),
            body = stringResource(R.string.cloud_leave_body),
            confirm = stringResource(R.string.cloud_leave),
            onDismiss = { confirmLeave = false },
            onConfirm = {
                confirmLeave = false
                setup.run { KodaCloud.leave() }
            },
        )
    }
    if (confirmDelete) {
        CloudConfirm(
            icon = Icons.Rounded.DeleteForever,
            title = stringResource(R.string.cloud_delete_title),
            body = stringResource(R.string.cloud_delete_body),
            confirm = stringResource(R.string.cloud_delete_confirm),
            destructive = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                setup.run { KodaCloud.deleteAccount() }
            },
        )
    }
    CloudSetupLayer(setup)

    // Another device's controls; the sheet shows a failed Play here itself.
    val openRemote = remoteSheet
    if (openRemote != null) {
        com.ivor.ivormusic.ui.cloud.LiveRemoteSheet(openRemote, onDismiss = { remoteSheet = null })
    } else {
        com.ivor.ivormusic.ui.cloud.LiveHandoffFailureDialog()
    }
}

// MARK: Pieces of the page

@Composable
private fun CloudHero(state: KodaCloud.State) {
    val formation = when {
        !state.isAvailable || state.isRemoved -> CloudFormation.Fall
        !state.hasAccount -> CloudFormation.Galaxy
        state.isSyncing -> CloudFormation.Ring
        else -> CloudFormation.Globe
    }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(36.dp))
            .background(Brush.verticalGradient(listOf(colors.primaryContainer.copy(alpha = 0.55f), colors.surfaceContainer)))
    ) {
        SquaresField(
            formation,
            Modifier.fillMaxWidth().height(210.dp).padding(top = 12.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 20.dp)) {
            AnimatedContent(
                targetState = when {
                    !state.isAvailable -> stringResource(R.string.cloud_title)
                    state.isRemoved -> stringResource(R.string.cloud_removed_short)
                    !state.hasAccount -> stringResource(R.string.cloud_hero_off)
                    state.isSyncing -> stringResource(R.string.cloud_hero_syncing)
                    else -> stringResource(R.string.cloud_hero_on)
                },
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith fadeOut() },
                label = "heroTitle",
            ) { title ->
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Black,
                    color = colors.onSurface,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Text(
                when {
                    !state.hasAccount -> stringResource(R.string.cloud_hero_off_sub)
                    else -> pluralStringResource(R.plurals.cloud_devices_count, state.devices.count { it.isActive }, state.devices.count { it.isActive }, state.server)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CloudNote(
    icon: ImageVector,
    text: String,
    tone: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    action: Pair<String, () -> Unit>? = null,
    secondary: Pair<String, () -> Unit>? = null,
) {
    Surface(color = tone, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                if (action != null || secondary != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        action?.let { FilledTonalButton(onClick = it.second, shape = RoundedCornerShape(16.dp)) { Text(it.first) } }
                        secondary?.let { TextButton(onClick = it.second) { Text(it.first) } }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BigAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    busy: Boolean = false,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shape = RoundedCornerShape(24.dp),
    ) {
        if (busy) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
        else Icon(icon, null)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ServerField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.cloud_server)) },
        placeholder = { Text(stringResource(R.string.cloud_server_placeholder)) },
        supportingText = { Text(stringResource(R.string.cloud_server_help)) },
        leadingIcon = { Icon(Icons.Rounded.Dns, null) },
        trailingIcon = if (value.trim() != KodaCloud.DEFAULT_SERVER) {
            {
                IconButton(onClick = { onChange(KodaCloud.DEFAULT_SERVER) }) {
                    Icon(Icons.Rounded.Restore, stringResource(R.string.cloud_server_default))
                }
            }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SyncCard(state: KodaCloud.State) {
    val spin by animateFloatAsState(
        if (state.isSyncing) 360f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessVeryLow),
        label = "syncSpin",
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(48.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Dns, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(state.server, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            state.isSyncing -> stringResource(R.string.cloud_syncing)
                            state.lastSyncedMs != null -> stringResource(
                                R.string.cloud_synced_at,
                                DateUtils.getRelativeTimeSpanString(state.lastSyncedMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
                            )
                            else -> stringResource(R.string.cloud_not_synced)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalIconButton(
                    onClick = { KodaCloud.syncNow() },
                    enabled = !state.isSyncing,
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Rounded.Sync, stringResource(R.string.cloud_sync_now), Modifier.graphicsLayer { rotationZ = -spin })
                }
            }
            AnimatedVisibility(state.lastError != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Text(
                    state.lastError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                stringResource(R.string.cloud_what_syncs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The account's plan as the server reports it: its name, the encrypted library's
 * storage against its limit, devices, and how far back restores go. Before the
 * server's first answer it says it's checking and grows into the card.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlanCard(plan: KodaCloud.Plan?, server: String) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainerHigh, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.animateContentSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(48.dp).clip(MaterialShapes.Pill.toShape()).background(colors.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Cloud, null, tint = colors.onTertiaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (plan == null) stringResource(R.string.cloud_plan_checking)
                        else stringResource(R.string.cloud_plan_name, plan.name.replaceFirstChar { it.titlecase() }),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.cloud_plan_set_by, server.ifEmpty { stringResource(R.string.cloud_plan_the_server) }),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (plan == null) LoadingIndicator(Modifier.size(32.dp))
            }
            if (plan != null) {
                val fraction by animateFloatAsState(plan.storageFraction, spring(stiffness = Spring.StiffnessVeryLow), label = "storage")
                val used = binarySize(plan.syncBytes)
                val of = binarySize(plan.syncLimit)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    PlanFact(stringResource(R.string.cloud_plan_storage), stringResource(R.string.cloud_plan_of, used, of))
                    LinearWavyProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (plan.storageFraction >= 0.9f) colors.error else colors.primary,
                    )
                }
                PlanFact(
                    stringResource(R.string.cloud_devices),
                    stringResource(R.string.cloud_plan_of, plan.devices.toString(), plan.deviceLimit.toString()),
                )
                PlanFact(
                    stringResource(R.string.cloud_plan_restore),
                    pluralStringResource(R.plurals.cloud_plan_days, plan.restoreDays, plan.restoreDays),
                )
                Text(
                    stringResource(if (plan.storageFraction >= 1f) R.string.cloud_plan_full else R.string.cloud_plan_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (plan.storageFraction >= 1f) colors.error else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlanFact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Bytes in binary units, as the server's limits are set (50 MB = 50 × 2^20
 * bytes). Android's own Formatter counts in powers of 1000 since Android 8 and
 * would call that limit 52 MB.
 */
private fun binarySize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble().coerceAtLeast(0.0)
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) { value /= 1024; unit++ }
    val number = if (unit == 0 || value >= 100 || value % 1.0 < 0.05) "%.0f".format(value) else "%.1f".format(value)
    return "$number ${units[unit]}"
}

private fun platformIcon(platform: String?): ImageVector = when (platform) {
    "ios" -> Icons.Rounded.PhoneIphone
    "macos" -> Icons.Rounded.LaptopMac
    "windows" -> Icons.Rounded.DesktopWindows
    "android" -> Icons.Rounded.PhoneAndroid
    else -> Icons.Rounded.Devices
}

@Composable
private fun platformName(platform: String?): String = when (platform) {
    "ios" -> stringResource(R.string.cloud_platform_iphone)
    "macos" -> stringResource(R.string.cloud_platform_mac)
    "windows" -> stringResource(R.string.cloud_platform_windows)
    "android" -> stringResource(R.string.cloud_platform_android)
    else -> stringResource(R.string.cloud_platform_unknown)
}

@Composable
private fun deviceLabel(device: KodaCloud.Device): String =
    device.name ?: if (device.isThisDevice) stringResource(R.string.cloud_this_device) else stringResource(R.string.cloud_another_device)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeviceCard(device: KodaCloud.Device, lastSeenMs: Long?, onRename: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (device.isThisDevice) colors.secondaryContainer else colors.surfaceContainerHigh,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip((if (device.isThisDevice) MaterialShapes.Cookie9Sided else MaterialShapes.Circle).toShape())
                    .background(if (device.isThisDevice) colors.primary else colors.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    platformIcon(device.platform), null,
                    tint = if (device.isThisDevice) colors.onPrimary else colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        deviceLabel(device),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (device.isThisDevice) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.cloud_this_device),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimary,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.primary).padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                val added = device.addedMs?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
                Text(
                    if (added != null) stringResource(R.string.cloud_device_sub, platformName(device.platform), added)
                    else platformName(device.platform),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                // When the server last saw it sign in; this device is here now.
                if (!device.isThisDevice && lastSeenMs != null) {
                    Text(
                        if (lastSeenMs > 0) stringResource(
                            R.string.cloud_device_seen,
                            android.text.format.DateUtils.getRelativeTimeSpanString(
                                lastSeenMs, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                            ).toString(),
                        ) else stringResource(R.string.cloud_device_never_seen),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_more_options))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(18.dp)) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cloud_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menu = false; onRename() },
                    )
                    if (!device.isThisDevice) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cloud_remove), color = colors.error) },
                            leadingIcon = { Icon(Icons.Rounded.PhonelinkErase, null, tint = colors.error) },
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
            }
        }
    }
}

// MARK: Dialogs

@Composable
internal fun CloudConfirm(
    icon: ImageVector,
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    destructive: Boolean = false,
    showCancel: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(22.dp))
                    .background(if (destructive) colors.errorContainer else colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = if (destructive) colors.onErrorContainer else colors.onPrimaryContainer)
            }
        },
        title = { Text(title, textAlign = TextAlign.Center) },
        text = { Text(body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (destructive) ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
                else ButtonDefaults.buttonColors(),
            ) { Text(confirm) }
        },
        dismissButton = if (showCancel) {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cloud_cancel)) } }
        } else null,
    )
}

@Composable
private fun JoinDialog(initialServer: String, onDismiss: () -> Unit, onScan: () -> Unit, onJoin: (String, String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(initialServer) }
    val focus = remember { FocusRequester() }
    val context = LocalContext.current
    val scans = remember(context) { canScanPairingCodes(context) }
    // With a camera, scanning comes first, so the keyboard waits to be asked for.
    LaunchedEffect(Unit) { if (!scans) runCatching { focus.requestFocus() } }
    val ready = code.length == 8 && server.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { Icon(Icons.Rounded.QrCode2, null) },
        title = { Text(stringResource(R.string.cloud_join)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.cloud_join_body))
                if (scans) {
                    Button(
                        onClick = onScan,
                        modifier = Modifier.fillMaxWidth().height(60.dp),
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.cloud_scan), style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        stringResource(R.string.cloud_or_type),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { typed -> code = typed.uppercase().filter { it.isLetterOrDigit() }.take(8) },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text(stringResource(R.string.cloud_code)) },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 6.sp,
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                )
                ServerField(server, onChange = { server = it })
            }
        },
        confirmButton = {
            Button(onClick = { onJoin(code, server) }, enabled = ready) { Text(stringResource(R.string.cloud_join_go)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cloud_cancel)) } },
    )
}

@Composable
private fun RenameDialog(device: KodaCloud.Device, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    val label = deviceLabel(device)
    var name by remember { mutableStateOf(device.name ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { Icon(platformIcon(device.platform), null) },
        title = { Text(stringResource(R.string.cloud_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = KodaCloud.clipped(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(label) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onRename(name) }),
            )
        },
        confirmButton = { Button(onClick = { onRename(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.cloud_rename)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cloud_cancel)) } },
    )
}

// MARK: Full-screen steps

@Composable
private fun FullScreen(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalStepInPage.current) {
        BackHandler(onBack = onClose)
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        return
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Spacer(Modifier.weight(1f))
                    FilledTonalIconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.cloud_close)) }
                }
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PairingScreen(pairing: CloudPairing, server: String, onClose: () -> Unit) {
    val phase by pairing.phase.collectAsStateWithLifecycle()
    DisposableEffect(pairing) { onDispose { pairing.dispose() } }
    val link = (phase as? CloudPairing.Phase.ShowingCode)?.link
    val qr = remember(link) { link?.let { PairingQr.of(it) } }
    val formation = when (val p = phase) {
        CloudPairing.Phase.Starting -> CloudFormation.Galaxy
        is CloudPairing.Phase.ShowingCode -> qr?.let { CloudFormation.Code(it) } ?: CloudFormation.Galaxy
        is CloudPairing.Phase.Comparing -> CloudFormation.Digits(p.digits, confirmed = false)
        is CloudPairing.Phase.Waiting -> CloudFormation.Digits(p.digits, confirmed = true)
        CloudPairing.Phase.Finishing -> CloudFormation.Ring
        CloudPairing.Phase.Done -> CloudFormation.Check
        is CloudPairing.Phase.Failed -> CloudFormation.Fall
    }
    FullScreen(onClose = onClose) {
        Text(
            stringResource(if (pairing.role == CloudPairing.Role.ADD_DEVICE) R.string.cloud_add_device else R.string.cloud_join),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SquaresField(
            formation, Modifier.fillMaxWidth().weight(1f),
            // Enough squares for a QR code's modules; the other shapes use the first 420.
            count = 1200, resting = 420,
            description = when (val p = phase) {
                is CloudPairing.Phase.Comparing -> p.digits
                is CloudPairing.Phase.ShowingCode -> stringResource(R.string.cloud_qr_description)
                else -> null
            },
        )
        AnimatedContent(
            targetState = phase,
            contentKey = { it::class },
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith fadeOut() },
            label = "pairingPhase",
            modifier = Modifier.padding(bottom = 28.dp),
        ) { p ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (p) {
                    CloudPairing.Phase.Starting -> {
                        PhaseTitle(stringResource(R.string.cloud_pair_starting))
                        WaitingSquares()
                    }
                    is CloudPairing.Phase.ShowingCode -> {
                        PhaseTitle(stringResource(R.string.cloud_pair_code_title))
                        SplitFlapCode(p.code)
                        PhaseBody(stringResource(R.string.cloud_pair_code_body, server))
                    }
                    is CloudPairing.Phase.Comparing -> {
                        PhaseTitle(stringResource(R.string.cloud_pair_compare_title))
                        Text(
                            p.digits.chunked(3).joinToString(" "),
                            style = MaterialTheme.typography.displaySmall,
                            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black,
                        )
                        PhaseBody(stringResource(R.string.cloud_pair_compare_body))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { pairing.cancel() }, modifier = Modifier.height(60.dp), shape = RoundedCornerShape(22.dp)) {
                                Text(stringResource(R.string.cloud_pair_no_match))
                            }
                            Button(onClick = { pairing.confirm() }, modifier = Modifier.height(60.dp).widthIn(min = 160.dp), shape = RoundedCornerShape(22.dp)) {
                                Icon(Icons.Rounded.Check, null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.cloud_pair_match), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    is CloudPairing.Phase.Waiting -> {
                        PhaseTitle(stringResource(R.string.cloud_pair_waiting))
                        WaitingSquares(color = MaterialTheme.colorScheme.tertiary)
                    }
                    CloudPairing.Phase.Finishing -> {
                        PhaseTitle(stringResource(R.string.cloud_pair_finishing))
                        LoadingIndicator(Modifier.size(40.dp))
                    }
                    CloudPairing.Phase.Done -> {
                        PhaseTitle(stringResource(if (pairing.role == CloudPairing.Role.ADD_DEVICE) R.string.cloud_pair_done_add else R.string.cloud_pair_done_join))
                        BigAction(stringResource(R.string.cloud_done), Icons.Rounded.Check, onClick = onClose)
                    }
                    is CloudPairing.Phase.Failed -> {
                        PhaseTitle(stringResource(R.string.cloud_pair_failed))
                        PhaseBody(p.reason)
                        FilledTonalButton(onClick = onClose, modifier = Modifier.height(56.dp), shape = RoundedCornerShape(22.dp)) {
                            Text(stringResource(R.string.cloud_close))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhaseTitle(text: String) {
    val type = MaterialTheme.typography
    Text(
        text, style = if (LocalStepInPage.current) type.headlineLargeEmphasized else type.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun PhaseBody(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp),
    )
}

/** The 24 words, once: blurred until the person asks to see them, never copied. */
@Composable
private fun RecoveryWordsScreen(words: List<String>, replaced: Boolean, onClose: () -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    val blur by animateFloatAsState(if (revealed) 0f else 14f, spring(stiffness = Spring.StiffnessLow), label = "reveal")
    FullScreen(onClose = onClose) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                HeroShape(MaterialShapes.Cookie9Sided, MaterialTheme.colorScheme.tertiaryContainer, turns = if (revealed) 1 else 0, Modifier.fillMaxSize())
                Icon(Icons.Rounded.Key, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            PhaseTitle(stringResource(if (replaced) R.string.cloud_words_new_title else R.string.cloud_words_title))
            PhaseBody(stringResource(R.string.cloud_words_body))
            Box(contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .widthIn(max = 480.dp)
                        .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(blur.dp) else Modifier)
                        .clickable(enabled = !revealed) { revealed = true },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    words.chunked(3).forEachIndexed { row, three ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            three.forEachIndexed { col, word ->
                                val n = row * 3 + col + 1
                                // The number above and not beside: an eight-letter word needs the width.
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text("$n", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        if (revealed || Build.VERSION.SDK_INT >= 31) word else "•".repeat(word.length),
                                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (!revealed) {
                    Button(onClick = { revealed = true }, shape = RoundedCornerShape(28.dp), modifier = Modifier.height(64.dp)) {
                        Icon(Icons.Rounded.Visibility, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.cloud_words_reveal))
                    }
                }
            }
        }
        Box(Modifier.padding(vertical = 20.dp)) {
            BigAction(stringResource(R.string.cloud_words_done), Icons.Rounded.Check, onClick = onClose, enabled = revealed)
        }
    }
}

/** Recover With Words: 24 cells checked against the word list as they are typed, then the recovery itself. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecoverScreen(initialServer: String, onClose: () -> Unit) {
    val list = remember { KodaCloud.wordList }
    val known = remember(list) { list.toHashSet() }
    val words = remember { mutableStateListOf(*Array(24) { "" }) }
    var current by remember { mutableIntStateOf(0) }
    var entry by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(initialServer) }
    var stage by remember { mutableStateOf(0) } // 0 typing, 1 working, 2 done, 3 failed
    var failure by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val suggestions = remember(entry, list) {
        val typed = entry.trim().lowercase()
        if (typed.isEmpty()) emptyList() else list.asSequence().filter { it.startsWith(typed) }.take(6).toList()
    }
    fun place(word: String) {
        words[current] = word
        entry = ""
        current = (current + 1).coerceAtMost(23)
    }
    fun typed(text: String) {
        val parts = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (parts.size > 1) {
            // Pasted: fill from this cell on.
            parts.take(24 - current).forEachIndexed { k, w -> words[current + k] = w }
            current = (current + parts.size).coerceAtMost(23)
            entry = ""
            return
        }
        val word = parts.firstOrNull().orEmpty()
        entry = word
        // Four letters name a BIP-39 word uniquely.
        if (word.length >= 4) list.filter { it.startsWith(word) }.singleOrNull()?.let { place(it) }
    }
    val valid = words.count { it in known }
    val ready = valid == 24 && server.isNotBlank()

    FullScreen(onClose = onClose) {
        when (stage) {
            0 -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PhaseTitle(stringResource(R.string.cloud_recover))
                    PhaseBody(stringResource(R.string.cloud_recover_body))
                    // Progress: a square per word, lit once it is a word.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        words.forEach { w ->
                            val lit by animateColorAsState(
                                if (w in known) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                label = "progress",
                            )
                            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(3.dp)).background(lit))
                        }
                    }
                    words.chunked(3).forEachIndexed { row, three ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            three.forEachIndexed { col, w ->
                                val n = row * 3 + col
                                WordCell(n + 1, w, isWord = w in known, selected = n == current, modifier = Modifier.weight(1f)) {
                                    current = n
                                    entry = words[n]
                                }
                            }
                        }
                    }
                    ServerField(server, onChange = { server = it })
                }
                Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestions) { s ->
                            SuggestionChip(onClick = { place(s) }, label = { Text(s, fontWeight = FontWeight.SemiBold) }, shape = RoundedCornerShape(14.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = entry,
                            onValueChange = { typed(it) },
                            modifier = Modifier.weight(1f).focusRequester(focus),
                            placeholder = { Text(stringResource(R.string.cloud_recover_word_n, current + 1)) },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { suggestions.firstOrNull()?.let { place(it) } }),
                        )
                        Button(
                            onClick = {
                                stage = 1
                                scope.launch {
                                    try {
                                        KodaCloud.serverDraft = server
                                        KodaCloud.recover(server, words.joinToString(" "))
                                        stage = 2
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        failure = e.friendly()
                                        stage = 3
                                    }
                                }
                            },
                            enabled = ready,
                            modifier = Modifier.height(56.dp),
                            shape = RoundedCornerShape(50),
                        ) { Text(stringResource(R.string.cloud_recover_go), fontWeight = FontWeight.Bold) }
                    }
                }
            }
            else -> {
                SquaresField(
                    when (stage) { 1 -> CloudFormation.Ring; 2 -> CloudFormation.Check; else -> CloudFormation.Fall },
                    Modifier.fillMaxWidth().weight(1f),
                )
                Column(Modifier.padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (stage) {
                        1 -> { PhaseTitle(stringResource(R.string.cloud_recovering)); WaitingSquares() }
                        2 -> {
                            PhaseTitle(stringResource(R.string.cloud_recovered_title))
                            PhaseBody(stringResource(R.string.cloud_recovered_body))
                            BigAction(stringResource(R.string.cloud_done), Icons.Rounded.Check, onClick = onClose)
                        }
                        else -> {
                            PhaseTitle(stringResource(R.string.cloud_pair_failed))
                            PhaseBody(failure)
                            FilledTonalButton(onClick = { stage = 0 }, modifier = Modifier.height(56.dp), shape = RoundedCornerShape(22.dp)) {
                                Text(stringResource(R.string.cloud_recover_back))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordCell(n: Int, word: String, isWord: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val wrong = word.isNotEmpty() && !isWord
    // A wrong word shakes once when it lands.
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(wrong, word) {
        if (wrong) {
            for (x in listOf(10f, -8f, 6f, -4f, 0f)) shake.animateTo(x, spring(stiffness = Spring.StiffnessHigh))
        }
    }
    val background by animateColorAsState(
        when {
            isWord -> colors.tertiaryContainer
            selected -> colors.primaryContainer
            else -> colors.surfaceContainerHigh
        },
        label = "cell",
    )
    Row(
        modifier
            .graphicsLayer { translationX = shake.value }
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .then(
                when {
                    wrong -> Modifier.border(BorderStroke(2.dp, colors.error), RoundedCornerShape(14.dp))
                    selected -> Modifier.border(BorderStroke(2.dp, colors.primary), RoundedCornerShape(14.dp))
                    else -> Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$n", style = MaterialTheme.typography.labelSmall, color = if (isWord) colors.onTertiaryContainer else colors.primary, modifier = Modifier.width(20.dp))
        Text(
            word.ifEmpty { " " },
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
            color = if (isWord) colors.onTertiaryContainer else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Clip,
        )
    }
}
