package com.ivor.ivormusic.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.proxy.KodaProxy
import com.ivor.ivormusic.data.proxy.ProxyAddress
import com.ivor.ivormusic.data.proxy.ProxyCheck
import com.ivor.ivormusic.data.proxy.ProxyConfig
import com.ivor.ivormusic.data.proxy.ProxyEntry
import com.ivor.ivormusic.data.proxy.ProxyFallback
import com.ivor.ivormusic.data.proxy.ProxyKind
import com.ivor.ivormusic.data.proxy.ProxyLinks
import com.ivor.ivormusic.data.proxy.ProxyProblem
import com.ivor.ivormusic.data.proxy.ProxyTester
import com.ivor.ivormusic.util.KLog
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val TAG = "ProxySettings"

/** Which proxy the editor is open on: a new one, or one in the list. */
private sealed interface ProxyEditorTarget {
    data class New(val prefill: ProxyEntry? = null) : ProxyEditorTarget
    data class Existing(val entry: ProxyEntry) : ProxyEditorTarget
}

/** A test the editor ran on what is typed, before anything is saved. */
private sealed interface DraftCheck {
    data object Idle : DraftCheck
    data object Running : DraftCheck
    data class Done(val check: ProxyCheck) : DraftCheck
}

/** Settings > Proxy, as the hub shows it: what Koda goes through right now. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProxyHubRow(onClick: () -> Unit, selected: Boolean = false) {
    val config by KodaProxy.config.collectAsStateWithLifecycle()
    val active = config.active
    SettingsHubRow(
        icon = Icons.Rounded.VpnLock,
        title = stringResource(R.string.proxy_title),
        value = active?.displayName ?: stringResource(R.string.proxy_hub_off),
        onClick = onClick,
        selected = selected,
        tint = if (active != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        iconShape = MaterialShapes.Cookie7Sided.toShape(),
        explanation = stringResource(R.string.proxy_hub_explanation),
    )
}

/**
 * Settings > Proxy.
 *
 * Its own page and its own store ([KodaProxy]): a list of proxies, one of
 * them picked, and a switch that sends all of Koda through the picked one.
 * Each proxy can be added by hand or pasted as a link, tested (does YouTube
 * answer through it, how fast, and which country it comes out in), edited and
 * removed. Under the list: what happens when the proxy cannot be reached, and
 * the hosts that always go directly. The footnote says plainly what does not
 * go through the proxy.
 *
 * Nothing is drawn until the encrypted passwords are read, so an editor never
 * opens on a proxy whose password has not arrived yet and saves it blank.
 */
@Composable
internal fun ProxySettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()

    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { KodaProxy.awaitSecrets() }
        loaded = true
    }
    val config by KodaProxy.config.collectAsStateWithLifecycle()
    val results by ProxyTester.results.collectAsStateWithLifecycle()
    val testing = remember { mutableStateMapOf<String, Boolean>() }

    var editor by remember { mutableStateOf<ProxyEditorTarget?>(null) }
    var importing by remember { mutableStateOf(false) }
    var editingBypass by remember { mutableStateOf(false) }
    var explaining by remember { mutableStateOf(false) }
    var confirmRemoveAll by remember { mutableStateOf(false) }

    fun save(transform: (ProxyConfig) -> ProxyConfig) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { KodaProxy.update(context.applicationContext, transform) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.w(TAG, "Could not save the proxy settings", e)
                Toast.makeText(context, R.string.proxy_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun runTest(entry: ProxyEntry) {
        if (testing[entry.id] == true || !entry.isValid) return
        testing[entry.id] = true
        scope.launch {
            try {
                ProxyTester.test(entry)
            } finally {
                testing.remove(entry.id)
            }
        }
    }

    SettingsDetailScaffold(
        title = stringResource(R.string.proxy_title),
        onBack = onBack,
        itemSpacing = 4.dp,
    ) {
        item(key = "status") {
            ProxyStatusCard(
                config = config,
                check = config.active?.let { results[it.id] },
                testing = config.active?.let { testing[it.id] == true } == true,
                onExplain = { explaining = true },
            )
            Spacer(Modifier.height(12.dp))
        }

        if (!loaded) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return@SettingsDetailScaffold
        }

        item(key = "switch") {
            val selected = config.selected?.takeIf { it.isValid }
            SettingsCard {
                SettingsToggleRow(
                    icon = Icons.Rounded.Shield,
                    title = stringResource(R.string.proxy_use),
                    subtitle = when {
                        selected == null -> stringResource(R.string.proxy_use_needs_one)
                        config.enabled -> stringResource(R.string.proxy_use_on, selected.displayName)
                        else -> stringResource(R.string.proxy_use_off, selected.displayName)
                    },
                    enabled = config.enabled && selected != null,
                    onToggle = { on ->
                        haptics.toggle(on)
                        save { it.copy(enabled = on) }
                        // Turning it on is when the person wants to know it works.
                        if (on && selected != null) runTest(selected)
                    },
                    available = selected != null,
                    explanation = stringResource(R.string.proxy_use_explanation),
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        item(key = "list_header") {
            SettingsSection(title = stringResource(R.string.proxy_section_list)) {
                if (config.entries.isEmpty()) {
                    NoProxiesCard(
                        onAdd = { editor = ProxyEditorTarget.New() },
                        onPaste = { importing = true },
                    )
                } else {
                    Text(
                        text = stringResource(R.string.proxy_list_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    )
                }
            }
        }

        itemsIndexed(config.entries, key = { _, entry -> entry.id }) { index, entry ->
            ProxyRow(
                entry = entry,
                picked = entry.id == config.activeId,
                inUse = config.active?.id == entry.id,
                first = index == 0,
                last = index == config.entries.lastIndex,
                testing = testing[entry.id] == true,
                check = results[entry.id],
                onPick = {
                    if (entry.id != config.activeId) {
                        haptics.confirm()
                        save { it.copy(activeId = entry.id) }
                        if (config.enabled) runTest(entry)
                    }
                },
                onEdit = { editor = ProxyEditorTarget.Existing(entry) },
                modifier = Modifier.animateItem(),
            )
        }

        item(key = "actions") {
            Spacer(Modifier.height(if (config.entries.isEmpty()) 0.dp else 8.dp))
            if (config.entries.isNotEmpty()) {
                val full = config.entries.size >= ProxyEntry.MAX_ENTRIES
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Add,
                        title = stringResource(R.string.proxy_add),
                        subtitle = stringResource(
                            if (full) R.string.proxy_add_full else R.string.proxy_add_sub,
                            ProxyEntry.MAX_ENTRIES,
                        ),
                        onClick = { if (!full) editor = ProxyEditorTarget.New() },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.ContentPaste,
                        title = stringResource(R.string.proxy_paste),
                        subtitle = stringResource(R.string.proxy_paste_sub),
                        onClick = { if (!full) importing = true },
                    )
                    val anyTesting = config.entries.any { testing[it.id] == true }
                    SettingsRow(
                        icon = Icons.Rounded.NetworkCheck,
                        title = stringResource(
                            if (config.entries.size > 1) R.string.proxy_test_all else R.string.proxy_test
                        ),
                        subtitle = stringResource(
                            if (anyTesting) R.string.proxy_testing else R.string.proxy_test_sub
                        ),
                        onClick = { config.entries.forEach(::runTest) },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.ContentCopy,
                        title = stringResource(R.string.proxy_copy_all),
                        subtitle = stringResource(R.string.proxy_copy_all_sub),
                        onClick = {
                            val text = config.entries.joinToString("\n") { ProxyLinks.format(it) }
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.proxy_title), text))
                            Toast.makeText(context, R.string.proxy_copied, Toast.LENGTH_SHORT).show()
                        },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = stringResource(R.string.proxy_remove_all),
                        subtitle = stringResource(R.string.proxy_remove_all_sub),
                        onClick = { confirmRemoveAll = true },
                        tint = SettingsRowDefaults.destructiveTint,
                        titleColor = SettingsRowDefaults.destructiveTint,
                    )
                }
            }
        }

        item(key = "behaviour") {
            Spacer(Modifier.height(16.dp))
            SettingsSection(title = stringResource(R.string.proxy_section_behaviour)) {
                SettingsCard {
                    val fallbacks = ProxyFallback.entries
                    SettingsChoiceRow(
                        icon = if (config.fallback == ProxyFallback.BLOCK) Icons.Rounded.Block else Icons.Rounded.AltRoute,
                        title = stringResource(R.string.proxy_fallback),
                        subtitle = stringResource(
                            if (config.fallback == ProxyFallback.BLOCK) R.string.proxy_fallback_block_sub
                            else R.string.proxy_fallback_direct_sub
                        ),
                        labels = listOf(
                            stringResource(R.string.proxy_fallback_block),
                            stringResource(R.string.proxy_fallback_direct),
                        ),
                        selectedIndex = fallbacks.indexOf(config.fallback).coerceAtLeast(0),
                        onSelect = { index -> save { it.copy(fallback = fallbacks[index]) } },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Lan,
                        title = stringResource(R.string.proxy_bypass),
                        subtitle = if (config.bypass.isEmpty()) {
                            stringResource(R.string.proxy_bypass_none)
                        } else {
                            pluralStringResource(
                                R.plurals.proxy_bypass_some,
                                config.bypass.size,
                                config.bypass.size,
                                config.bypass.take(3).joinToString(", "),
                            )
                        },
                        onClick = { editingBypass = true },
                        explanation = stringResource(R.string.proxy_bypass_explanation),
                    )
                }
            }
        }

        item(key = "footnote") {
            Spacer(Modifier.height(16.dp))
            SettingsFootnote(icon = Icons.Rounded.Info, text = stringResource(R.string.proxy_footnote))
        }
    }

    editor?.let { target ->
        val editing = (target as? ProxyEditorTarget.Existing)?.entry
        ProxyEditor(
            initial = editing ?: (target as ProxyEditorTarget.New).prefill,
            isNew = editing == null,
            others = config.entries.filter { it.id != editing?.id },
            onDismiss = { editor = null },
            onSave = { saved ->
                editor = null
                save { current ->
                    if (current.entries.none { it.id == saved.id }) {
                        // The first proxy is picked straight away; the switch stays as it was.
                        current.copy(
                            entries = current.entries + saved,
                            activeId = current.activeId ?: saved.id,
                        )
                    } else {
                        current.copy(entries = current.entries.map { if (it.id == saved.id) saved else it })
                    }
                }
                if (editing == null || !editing.sameServer(saved) || editing.password != saved.password) {
                    ProxyTester.forget(saved.id)
                    runTest(saved)
                }
            },
            onRemove = editing?.let { entry ->
                {
                    editor = null
                    ProxyTester.forget(entry.id)
                    save { current ->
                        val left = current.entries.filter { it.id != entry.id }
                        val stillPicked = current.activeId != entry.id
                        current.copy(
                            entries = left,
                            activeId = if (stillPicked) current.activeId else null,
                            // Removing the proxy in use turns the proxy off
                            // rather than quietly moving traffic to another one.
                            enabled = if (stillPicked) current.enabled else false,
                        )
                    }
                }
            },
        )
    }

    if (importing) {
        ProxyImportDialog(
            existing = config.entries,
            room = ProxyEntry.MAX_ENTRIES - config.entries.size,
            onDismiss = { importing = false },
            onImport = { added ->
                importing = false
                if (added.isEmpty()) return@ProxyImportDialog
                save { current ->
                    current.copy(
                        entries = current.entries + added,
                        activeId = current.activeId ?: added.first().id,
                    )
                }
                added.forEach(::runTest)
                Toast.makeText(
                    context,
                    context.resources.getQuantityString(R.plurals.proxy_imported, added.size, added.size),
                    Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }

    if (editingBypass) {
        BypassDialog(
            initial = config.bypass,
            onDismiss = { editingBypass = false },
            onSave = { rules ->
                editingBypass = false
                save { it.copy(bypass = rules) }
            },
        )
    }

    if (explaining) {
        ProxyExplainerDialog(onDismiss = { explaining = false })
    }

    if (confirmRemoveAll) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAll = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            icon = { ProxyDialogIcon(Icons.Rounded.DeleteSweep, MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.proxy_remove_all_title)) },
            text = { Text(stringResource(R.string.proxy_remove_all_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoveAll = false
                    config.entries.forEach { ProxyTester.forget(it.id) }
                    save { it.copy(entries = emptyList(), activeId = null, enabled = false) }
                }) {
                    Text(stringResource(R.string.proxy_remove_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveAll = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

/** The page's opening: whether Koda goes through a proxy right now, and where it comes out. */
@Composable
private fun ProxyStatusCard(
    config: ProxyConfig,
    check: ProxyCheck?,
    testing: Boolean,
    onExplain: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val active = config.active
    val failing = check is ProxyCheck.Failed
    val container = when {
        active == null -> scheme.surfaceContainerHigh
        failing -> scheme.errorContainer
        else -> scheme.tertiaryContainer
    }
    val content = when {
        active == null -> scheme.onSurface
        failing -> scheme.onErrorContainer
        else -> scheme.onTertiaryContainer
    }
    val accent = when {
        active == null -> scheme.secondary
        failing -> scheme.error
        else -> scheme.tertiary
    }
    val onAccent = when {
        active == null -> scheme.onSecondary
        failing -> scheme.onError
        else -> scheme.onTertiary
    }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = accent,
                    contentColor = onAccent,
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (active == null) Icons.Rounded.Public else Icons.Rounded.VpnLock,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (active == null) stringResource(R.string.proxy_status_off_title)
                        else stringResource(R.string.proxy_status_on_title, active.displayName),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (active != null) {
                        Text(
                            text = "${kindLabel(active.kind)} · ${active.address}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = when {
                    active == null -> stringResource(R.string.proxy_status_off_body)
                    testing -> stringResource(R.string.proxy_testing)
                    check is ProxyCheck.Passed -> passedLine(check)
                    check is ProxyCheck.Failed -> stringResource(
                        if (config.fallback == ProxyFallback.BLOCK) R.string.proxy_status_failing_block
                        else R.string.proxy_status_failing_direct,
                        problemText(check.problem),
                    )
                    else -> stringResource(R.string.proxy_status_on_unchecked)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onExplain,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = accent, contentColor = onAccent),
            ) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.proxy_what_is))
            }
        }
    }
}

/** Before any proxy: what is missing, and the two ways to add one. */
@Composable
private fun NoProxiesCard(onAdd: () -> Unit, onPaste: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(60.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.VpnLock, contentDescription = null, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.proxy_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.proxy_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAdd,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.proxy_add), fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onPaste,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.proxy_paste))
            }
        }
    }
}

/**
 * One proxy in the list: a radio for picking it, its name, kind and address,
 * and how its last test went. A tap picks it; the pencil opens the editor.
 */
@Composable
private fun ProxyRow(
    entry: ProxyEntry,
    picked: Boolean,
    inUse: Boolean,
    first: Boolean,
    last: Boolean,
    testing: Boolean,
    check: ProxyCheck?,
    onPick: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val corner = { end: Boolean -> if (end) 24.dp else 4.dp }
    val dimmed by animateFloatAsState(if (entry.isValid) 1f else 0.55f, label = "proxyDim")
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(
            topStart = corner(first), topEnd = corner(first),
            bottomStart = corner(last), bottomEnd = corner(last),
        ),
        color = if (inUse) scheme.secondaryContainer else scheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .selectable(selected = picked, onClick = onPick, role = Role.RadioButton)
                .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = picked, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = dimmed },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.hasCredentials) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.proxy_has_sign_in),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = if (entry.name.isNotBlank()) "${kindLabel(entry.kind)} · ${entry.address}"
                    else kindLabel(entry.kind),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                ProxyStatusLine(entry = entry, inUse = inUse, testing = testing, check = check)
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.proxy_edit_named, entry.displayName),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** How a proxy stands, as a coloured dot and a line. */
@Composable
private fun ProxyStatusLine(entry: ProxyEntry, inUse: Boolean, testing: Boolean, check: ProxyCheck?) {
    val scheme = MaterialTheme.colorScheme
    val (text, color) = when {
        !entry.isValid -> stringResource(R.string.proxy_status_bad_address) to scheme.error
        testing -> stringResource(R.string.proxy_testing) to scheme.onSurfaceVariant
        check is ProxyCheck.Passed -> passedLine(check) to scheme.tertiary
        check is ProxyCheck.Failed -> problemText(check.problem) to scheme.error
        inUse -> stringResource(R.string.proxy_status_in_use_unchecked) to scheme.onSurfaceVariant
        else -> stringResource(R.string.proxy_status_unchecked) to scheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (testing) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(10.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun kindLabel(kind: ProxyKind): String = stringResource(
    when (kind) {
        ProxyKind.SOCKS5 -> R.string.proxy_kind_socks5
        ProxyKind.HTTP -> R.string.proxy_kind_http
    }
)

/** "Works · 240 ms · comes out in Germany", with the exit address when Cloudflare gave one. */
@Composable
private fun passedLine(check: ProxyCheck.Passed): String {
    val country = check.country?.let { countryName(it) }
    return when {
        country != null && check.exitIp != null ->
            stringResource(R.string.proxy_result_ok_where_ip, check.latencyMs, country, check.exitIp)
        country != null -> stringResource(R.string.proxy_result_ok_where, check.latencyMs, country)
        else -> stringResource(R.string.proxy_result_ok, check.latencyMs)
    }
}

private fun countryName(code: String): String {
    if (code.length != 2 || code.equals("XX", ignoreCase = true)) return code
    val name = Locale("", code.uppercase(Locale.ROOT)).displayCountry
    return name.ifBlank { code }
}

@Composable
private fun problemText(problem: ProxyProblem): String = stringResource(
    when (problem) {
        ProxyProblem.NOT_FOUND -> R.string.proxy_problem_not_found
        ProxyProblem.UNREACHABLE -> R.string.proxy_problem_unreachable
        ProxyProblem.SIGN_IN_REFUSED -> R.string.proxy_problem_sign_in
        ProxyProblem.NOT_A_PROXY -> R.string.proxy_problem_not_a_proxy
        ProxyProblem.DESTINATION_REFUSED -> R.string.proxy_problem_destination
        ProxyProblem.TLS_BROKEN -> R.string.proxy_problem_tls
        ProxyProblem.YOUTUBE_REFUSED -> R.string.proxy_problem_youtube
        ProxyProblem.TIMED_OUT -> R.string.proxy_problem_timed_out
        ProxyProblem.OTHER -> R.string.proxy_problem_other
    }
)

@Composable
private fun ProxyDialogIcon(icon: ImageVector, tint: Color) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.14f),
        contentColor = tint,
        modifier = Modifier.size(64.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(30.dp))
        }
    }
}

/**
 * Adds or edits one proxy: name, kind, address, port and the optional sign-in.
 * A link pasted into the address field fills in every field it carries. Test
 * checks what is typed before anything is saved; Save is offered only for a
 * valid address that is not already in the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProxyEditor(
    initial: ProxyEntry?,
    isNew: Boolean,
    others: List<ProxyEntry>,
    onDismiss: () -> Unit,
    onSave: (ProxyEntry) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val id = remember { initial?.id ?: ProxyEntry.newId() }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: ProxyKind.SOCKS5) }
    var host by remember { mutableStateOf(initial?.host.orEmpty()) }
    var portText by remember { mutableStateOf(initial?.port?.toString() ?: ProxyKind.SOCKS5.defaultPort.toString()) }
    var portTouched by remember { mutableStateOf(initial != null) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf(initial?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }
    var hostTouched by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<DraftCheck>(DraftCheck.Idle) }
    var confirmRemove by remember { mutableStateOf(false) }

    val draft = ProxyEntry(
        id = id,
        name = name.trim(),
        kind = kind,
        host = ProxyAddress.normalizeHost(host.trim()),
        port = portText.trim().toIntOrNull() ?: -1,
        username = username,
        password = if (username.isEmpty()) "" else password,
    )
    val hostValid = ProxyAddress.isValidHost(draft.host)
    val portValid = draft.port in 1..65535
    val duplicate = others.firstOrNull { it.sameServer(draft) }
    val hostError = when {
        !hostTouched || host.isBlank() -> null
        !hostValid -> stringResource(R.string.proxy_host_invalid)
        duplicate != null -> stringResource(R.string.proxy_duplicate, duplicate.displayName)
        else -> null
    }

    /** A pasted link fills in what it carries; anything else is a host typed by hand. */
    fun onHostChange(text: String) {
        hostTouched = true
        check = DraftCheck.Idle
        val looksLikeLink = text.contains("://") || text.contains('@') ||
            (text.count { it == ':' } >= 3 && !text.trim().startsWith("["))
        if (looksLikeLink && text.length > 3) {
            val parsed = ProxyLinks.parse(text, kind)
            if (parsed is ProxyLinks.Result.Parsed) {
                val e = parsed.entry
                kind = e.kind
                host = e.host
                portText = e.port.toString()
                portTouched = true
                if (e.username.isNotEmpty()) {
                    username = e.username
                    password = e.password
                }
                if (name.isBlank() && e.name.isNotBlank()) name = e.name
                return
            }
        }
        // "host:port" typed in one go.
        val colon = text.lastIndexOf(':')
        if (colon > 0 && text.indexOf(':') == colon && !text.startsWith("[")) {
            val maybePort = text.substring(colon + 1).toIntOrNull()
            if (maybePort != null && maybePort in 1..65535) {
                host = text.substring(0, colon)
                portText = maybePort.toString()
                portTouched = true
                return
            }
        }
        host = text
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { ProxyDialogIcon(Icons.Rounded.VpnLock, MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(if (isNew) R.string.proxy_add else R.string.proxy_edit)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.proxy_editor_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                val kinds = ProxyKind.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    kinds.forEachIndexed { index, k ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = {
                                if (!portTouched || portText == kind.defaultPort.toString()) {
                                    portText = k.defaultPort.toString()
                                }
                                kind = k
                                check = DraftCheck.Idle
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = kinds.size),
                        ) { Text(kindLabel(k)) }
                    }
                }
                Text(
                    text = stringResource(
                        if (kind == ProxyKind.SOCKS5) R.string.proxy_kind_socks5_sub else R.string.proxy_kind_http_sub
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.proxy_name)) },
                    placeholder = { Text(draft.host.ifBlank { stringResource(R.string.proxy_name_hint) }) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Top) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = ::onHostChange,
                        label = { Text(stringResource(R.string.proxy_host)) },
                        placeholder = { Text(stringResource(R.string.proxy_host_hint)) },
                        singleLine = true,
                        isError = hostError != null,
                        supportingText = { Text(hostError ?: stringResource(R.string.proxy_host_sub)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { text ->
                            portText = text.filter { it.isDigit() }.take(5)
                            portTouched = true
                            check = DraftCheck.Idle
                        },
                        label = { Text(stringResource(R.string.proxy_port)) },
                        singleLine = true,
                        isError = portText.isNotEmpty() && !portValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.width(96.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.take(255)
                        check = DraftCheck.Idle
                    },
                    label = { Text(stringResource(R.string.proxy_username)) },
                    supportingText = { Text(stringResource(R.string.proxy_username_sub)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedVisibility(visible = username.isNotEmpty()) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it.take(255)
                            check = DraftCheck.Idle
                        },
                        label = { Text(stringResource(R.string.proxy_password)) },
                        supportingText = {
                            Text(
                                stringResource(
                                    if (kind == ProxyKind.HTTP) R.string.proxy_password_http_sub
                                    else R.string.proxy_password_sub
                                )
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = stringResource(
                                        if (showPassword) R.string.proxy_password_hide else R.string.proxy_password_show
                                    ),
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            check = DraftCheck.Running
                            scope.launch {
                                // Not remembered under the id: what is typed may never be saved.
                                check = DraftCheck.Done(ProxyTester.test(draft, remember = false))
                            }
                        },
                        enabled = hostValid && portValid && check != DraftCheck.Running,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.proxy_test_short))
                    }
                    Spacer(Modifier.width(12.dp))
                    DraftCheckResult(check, modifier = Modifier.weight(1f))
                }
                if (onRemove != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmRemove = true }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.proxy_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draft) },
                enabled = hostValid && portValid && duplicate == null,
            ) { Text(stringResource(R.string.proxy_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )

    if (confirmRemove && onRemove != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            icon = { ProxyDialogIcon(Icons.Rounded.DeleteOutline, MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.proxy_remove_title, initial?.displayName.orEmpty())) },
            text = { Text(stringResource(R.string.proxy_remove_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemove()
                }) {
                    Text(stringResource(R.string.proxy_remove_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DraftCheckResult(check: DraftCheck, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(visible = check != DraftCheck.Idle, modifier = modifier) {
        val (text, color) = when (check) {
            DraftCheck.Idle, DraftCheck.Running -> stringResource(R.string.proxy_testing) to scheme.onSurfaceVariant
            is DraftCheck.Done -> when (val c = check.check) {
                is ProxyCheck.Passed -> passedLine(c) to scheme.tertiary
                is ProxyCheck.Failed -> problemText(c.problem) to scheme.error
            }
        }
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/**
 * Pastes a list of proxies, one per line, in any of the usual forms. Shows
 * what it read before anything is added: how many, which lines it could not
 * read and why, and which are already in the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProxyImportDialog(
    existing: List<ProxyEntry>,
    room: Int,
    onDismiss: () -> Unit,
    onImport: (List<ProxyEntry>) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ProxyKind.SOCKS5) }
    LaunchedEffect(Unit) {
        // Offered, not forced: a clipboard that holds proxies fills the box.
        val clip = context.getSystemService(ClipboardManager::class.java)
            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (!clip.isNullOrBlank() && ProxyLinks.parseAll(clip).any { it is ProxyLinks.Result.Parsed }) {
            text = clip.take(20_000)
        }
    }
    val results = remember(text, kind) { ProxyLinks.parseAll(text, kind) }
    val parsed = results.filterIsInstance<ProxyLinks.Result.Parsed>().map { it.entry }
    val fresh = buildList<ProxyEntry> {
        for (entry in parsed) {
            if (existing.none { it.sameServer(entry) } && none { it.sameServer(entry) }) add(entry)
        }
    }
    val toAdd = fresh.take(room.coerceAtLeast(0))
    val rejected = results.filterIsInstance<ProxyLinks.Result.Rejected>()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { ProxyDialogIcon(Icons.Rounded.ContentPaste, MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.proxy_paste)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.proxy_paste_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(20_000) },
                    placeholder = { Text(stringResource(R.string.proxy_paste_placeholder)) },
                    minLines = 4,
                    maxLines = 10,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        autoCorrectEnabled = false,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.proxy_paste_plain_kind),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                val kinds = ProxyKind.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    kinds.forEachIndexed { index, k ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = { kind = k },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = kinds.size),
                        ) { Text(kindLabel(k)) }
                    }
                }
                if (results.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = pluralStringResource(R.plurals.proxy_paste_found, toAdd.size, toAdd.size),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val skipped = parsed.size - fresh.size
                    if (skipped > 0) {
                        Text(
                            text = pluralStringResource(R.plurals.proxy_paste_duplicates, skipped, skipped),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (fresh.size > toAdd.size) {
                        Text(
                            text = stringResource(R.string.proxy_paste_over_limit, ProxyEntry.MAX_ENTRIES),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    rejected.take(5).forEach { r ->
                        Text(
                            text = stringResource(
                                R.string.proxy_paste_rejected,
                                r.line.take(40),
                                stringResource(
                                    when (r.problem) {
                                        ProxyLinks.Problem.UNSUPPORTED_KIND -> R.string.proxy_link_unsupported
                                        ProxyLinks.Problem.BAD_HOST -> R.string.proxy_link_bad_host
                                        ProxyLinks.Problem.BAD_PORT -> R.string.proxy_link_bad_port
                                        ProxyLinks.Problem.UNREADABLE -> R.string.proxy_link_unreadable
                                    }
                                ),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (rejected.size > 5) {
                        Text(
                            text = pluralStringResource(R.plurals.proxy_paste_more_rejected, rejected.size - 5, rejected.size - 5),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(toAdd) }, enabled = toAdd.isNotEmpty()) {
                Text(stringResource(R.string.proxy_paste_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

/** The hosts that always connect directly, one per line or separated by commas. */
@Composable
private fun BypassDialog(initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var text by remember { mutableStateOf(initial.joinToString("\n")) }
    val rules = remember(text) { ProxyAddress.parseBypassList(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { ProxyDialogIcon(Icons.Rounded.Lan, MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.proxy_bypass)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.proxy_bypass_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(4_000) },
                    placeholder = { Text(stringResource(R.string.proxy_bypass_placeholder)) },
                    minLines = 3,
                    maxLines = 8,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.proxy_bypass_count, rules.size, rules.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(rules) }) { Text(stringResource(R.string.proxy_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

/** "What's a proxy?" in plain words: what it does, the two kinds, what it costs, what it does not cover. */
@Composable
private fun ProxyExplainerDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { ProxyDialogIcon(Icons.Rounded.HelpOutline, MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.proxy_what_is)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                listOf(
                    R.string.proxy_explain_what,
                    R.string.proxy_explain_kinds,
                    R.string.proxy_explain_privacy,
                    R.string.proxy_explain_region,
                    R.string.proxy_explain_test,
                    R.string.proxy_explain_limits,
                ).forEach { res ->
                    Text(
                        text = stringResource(res),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.proxy_got_it)) }
        },
    )
}
