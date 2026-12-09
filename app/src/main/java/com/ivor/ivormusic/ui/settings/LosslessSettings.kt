package com.ivor.ivormusic.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.lossless.LosslessAttempt
import com.ivor.ivormusic.data.lossless.LosslessCache
import com.ivor.ivormusic.data.lossless.LosslessCacheSize
import com.ivor.ivormusic.data.lossless.LosslessClient
import com.ivor.ivormusic.data.lossless.LosslessConfig
import com.ivor.ivormusic.data.lossless.LosslessLookupOrder
import com.ivor.ivormusic.data.lossless.LosslessQuality
import com.ivor.ivormusic.data.lossless.LosslessServer
import com.ivor.ivormusic.data.lossless.LosslessServerChain
import com.ivor.ivormusic.data.lossless.LosslessServerHealth
import com.ivor.ivormusic.data.lossless.LosslessSettings
import com.ivor.ivormusic.data.lossless.answered
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.LosslessPill
import com.ivor.ivormusic.ui.components.queueDragHandle
import com.ivor.ivormusic.ui.components.rememberQueueReorderState
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which server the editor is open on: a new one, or one already in the list. */
private sealed interface EditorTarget {
    data object New : EditorTarget
    data class Existing(val server: LosslessServer) : EditorTarget
}

/** A connection test's answer, as the editor shows it before anything is saved. */
private sealed interface ServerCheck {
    data object Idle : ServerCheck
    data object Running : ServerCheck
    data class Passed(val latencyMs: Long) : ServerCheck
    data class Failed(val attempt: LosslessAttempt) : ServerCheck
}

/**
 * Settings > Advanced > Lossless audio.
 *
 * Its own page with its own store ([LosslessSettings], encrypted, outside
 * backups), like the newer Customization pages, so nothing threads through
 * `SettingsScreen`. It leads with the servers, because nothing else here does
 * anything without one: a list in the order Koda asks them, dragged to rerank
 * as the lyrics providers are, each with its own switch and how it last
 * answered. The streaming and download switches sit greyed until a server is
 * on, and each one's options appear under it once it is. The server editor,
 * the explainer sheet and the confirmations are the page's own; nothing here
 * moves the page while they are open, which is the case `SettingsScreen` hosts
 * dialogs for.
 */
@Composable
internal fun LosslessSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val listState = rememberLazyListState()

    var config by remember { mutableStateOf<LosslessConfig?>(null) }
    var editor by remember { mutableStateOf<EditorTarget?>(null) }
    var showExplainer by remember { mutableStateOf(false) }
    var confirmForgetAll by remember { mutableStateOf(false) }
    var cacheBytes by remember { mutableStateOf(0L) }
    /** Servers being tested right now; their results land in [LosslessServerHealth]. */
    val testing = remember { mutableStateMapOf<String, Boolean>() }
    // Read so status lines redraw as the service and tests report.
    val healthVersion by LosslessServerHealth.version.collectAsState()

    LaunchedEffect(Unit) {
        config = withContext(Dispatchers.IO) {
            runCatching { LosslessSettings.read(context) }.getOrDefault(LosslessConfig())
        }
        cacheBytes = withContext(Dispatchers.IO) { runCatching { LosslessCache.sizeBytes(context) }.getOrDefault(0L) }
    }

    fun save(next: LosslessConfig) {
        config = next
        scope.launch(Dispatchers.IO) {
            runCatching { LosslessSettings.write(context, next) }
            // The switch and the limit apply to the very next song, not the next resolution.
            LosslessCache.apply(next)
        }
    }

    fun runTest(server: LosslessServer) {
        if (testing[server.id] == true || !server.hasValidAddress) return
        testing[server.id] = true
        scope.launch {
            try {
                val ms = LosslessClient(context, server).check()
                LosslessServerHealth.record(server.id, LosslessAttempt.FOUND, latencyMs = ms)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LosslessServerHealth.record(server.id, LosslessServerChain.classify(e))
            } finally {
                testing.remove(server.id)
            }
        }
    }

    val current = config
    val servers = current?.servers.orEmpty()
    val configured = current?.isConfigured == true

    // The list as drawn: moved row by row while a drag runs, saved when it settles.
    var order by remember(servers) { mutableStateOf(servers) }
    val reorder = rememberQueueReorderState(
        listState = listState,
        keys = order.map { it.id },
        onMove = { from, to -> order = order.toMutableList().apply { add(to, removeAt(from)) } },
        onSettle = { current?.let { save(it.copy(servers = order)) } }
    )
    val firstActiveId = order.firstOrNull { it.isUsable }?.id

    SettingsDetailScaffold(
        title = stringResource(R.string.lossless_title),
        onBack = onBack,
        listState = listState,
        // The server rows are segments of one group, so the page spaces its
        // sections itself rather than through the list.
        itemSpacing = 4.dp
    ) {
        item(key = "intro") {
            LosslessIntroCard(
                primary = current?.primaryServer,
                activeCount = current?.activeServers?.size ?: 0,
                onExplain = { showExplainer = true }
            )
            Spacer(Modifier.height(20.dp))
        }

        item(key = "servers_header") {
            SettingsSection(title = stringResource(R.string.lossless_section_servers)) {
                if (current != null && order.isEmpty()) {
                    NoServersCard(
                        onAdd = { editor = EditorTarget.New },
                        onExplain = { showExplainer = true }
                    )
                } else if (order.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            if (order.size > 1) R.string.lossless_servers_hint_many else R.string.lossless_servers_hint_one
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    )
                }
            }
        }

        // Keyed by the server's id alone: the reorder state finds the dragged
        // row in the list's layout by that key.
        itemsIndexed(order, key = { _, server -> server.id }) { index, server ->
            val dragging = reorder.isDragging(server.id)
            val move: (Int) -> Boolean = { delta ->
                val destination = index + delta
                if (destination in order.indices) {
                    order = order.toMutableList().apply { add(destination, removeAt(index)) }
                    current?.let { save(it.copy(servers = order)) }
                    haptics.confirm()
                    true
                } else false
            }
            ServerRow(
                server = server,
                rank = index + 1,
                first = index == 0,
                last = index == order.lastIndex,
                preferred = server.id == firstActiveId,
                draggable = order.size > 1,
                dragging = dragging,
                testing = testing[server.id] == true,
                report = remember(healthVersion, server.id) { LosslessServerHealth.of(server.id) },
                dragHandle = Modifier.queueDragHandle(reorder, server.id),
                moveUp = if (index > 0) ({ move(-1) }) else null,
                moveDown = if (index < order.lastIndex) ({ move(1) }) else null,
                onToggle = { on ->
                    haptics.toggle(on)
                    val next = order.map { if (it.id == server.id) it.copy(enabled = on) else it }
                    order = next
                    current?.let { save(it.copy(servers = next)) }
                },
                onClick = { editor = EditorTarget.Existing(server) },
                modifier = Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = reorder.offsetFor(server.id) }
                    .animateItem(placementSpec = if (dragging) null else spring())
            )
        }

        item(key = "server_actions") {
            Spacer(Modifier.height(if (order.isEmpty()) 0.dp else 8.dp))
            if (order.isNotEmpty()) {
                SettingsCard {
                    val full = order.size >= LosslessServer.MAX_SERVERS
                    SettingsRow(
                        icon = Icons.Rounded.Add,
                        title = stringResource(R.string.lossless_add_server),
                        subtitle = stringResource(
                            if (full) R.string.lossless_add_server_full else R.string.lossless_add_server_sub,
                            LosslessServer.MAX_SERVERS
                        ),
                        onClick = { if (!full) editor = EditorTarget.New }
                    )
                    val testable = order.filter { it.hasValidAddress }
                    val anyTesting = testable.any { testing[it.id] == true }
                    SettingsRow(
                        icon = Icons.Rounded.NetworkCheck,
                        title = stringResource(
                            if (order.size > 1) R.string.lossless_test_all else R.string.lossless_test
                        ),
                        subtitle = stringResource(
                            when {
                                anyTesting -> R.string.lossless_test_running
                                order.size > 1 -> R.string.lossless_test_all_sub
                                else -> R.string.lossless_test_idle
                            }
                        ),
                        onClick = { testable.forEach(::runTest) }
                    )
                    if (order.count { it.isUsable } > 1 && current != null) {
                        val orders = LosslessLookupOrder.entries
                        SettingsChoiceRow(
                            icon = Icons.Rounded.FormatListNumbered,
                            title = stringResource(R.string.lossless_lookup_order),
                            subtitle = stringResource(
                                if (current.lookupOrder == LosslessLookupOrder.ALL_AT_ONCE) R.string.lossless_lookup_together_sub
                                else R.string.lossless_lookup_in_order_sub
                            ),
                            labels = listOf(
                                stringResource(R.string.lossless_lookup_in_order),
                                stringResource(R.string.lossless_lookup_together)
                            ),
                            selectedIndex = orders.indexOf(current.lookupOrder).coerceAtLeast(0),
                            onSelect = { save(current.copy(lookupOrder = orders[it])) }
                        )
                    }
                    SettingsRow(
                        icon = Icons.Rounded.LinkOff,
                        title = stringResource(
                            if (order.size > 1) R.string.lossless_forget_all else R.string.lossless_forget
                        ),
                        subtitle = stringResource(R.string.lossless_forget_sub),
                        onClick = { confirmForgetAll = true },
                        tint = SettingsRowDefaults.destructiveTint,
                        titleColor = SettingsRowDefaults.destructiveTint
                    )
                }
            }
        }

        item(key = "streaming") {
            Spacer(Modifier.height(16.dp))
            SettingsSection(title = stringResource(R.string.lossless_section_streaming)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.PlayCircle,
                        title = stringResource(R.string.lossless_stream),
                        subtitle = stringResource(
                            if (configured) R.string.lossless_stream_sub else R.string.lossless_needs_server
                        ),
                        enabled = current?.streaming == true && configured,
                        onToggle = { on -> current?.let { save(it.copy(streaming = on)) } },
                        available = configured,
                        explanation = stringResource(R.string.lossless_stream_explanation)
                    )
                    if (configured && current?.streaming == true) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.Wifi,
                            title = stringResource(R.string.lossless_unmetered),
                            subtitle = stringResource(R.string.lossless_unmetered_sub),
                            enabled = current.streamingUnmeteredOnly,
                            onToggle = { on -> save(current.copy(streamingUnmeteredOnly = on)) }
                        )
                        QualityChoice(
                            title = stringResource(R.string.lossless_stream_quality),
                            selected = current.streamingQuality,
                            onSelect = { save(current.copy(streamingQuality = it)) }
                        )
                    }
                }
            }
        }

        item(key = "downloads") {
            Spacer(Modifier.height(16.dp))
            SettingsSection(title = stringResource(R.string.lossless_section_downloads)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.lossless_downloads),
                        subtitle = stringResource(
                            if (configured) R.string.lossless_downloads_sub else R.string.lossless_needs_server
                        ),
                        enabled = current?.downloads == true && configured,
                        onToggle = { on -> current?.let { save(it.copy(downloads = on)) } },
                        available = configured
                    )
                    if (configured && current?.downloads == true) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.Star,
                            title = stringResource(R.string.lossless_default),
                            subtitle = stringResource(R.string.lossless_default_sub),
                            enabled = current.downloadByDefault,
                            onToggle = { on -> save(current.copy(downloadByDefault = on)) }
                        )
                        QualityChoice(
                            title = stringResource(R.string.lossless_download_quality),
                            selected = current.downloadQuality,
                            onSelect = { save(current.copy(downloadQuality = it)) }
                        )
                        SettingsToggleRow(
                            icon = Icons.Rounded.SwapHoriz,
                            title = stringResource(R.string.lossless_fallback),
                            subtitle = stringResource(
                                if (current.downloadFallback) R.string.lossless_fallback_on
                                else R.string.lossless_fallback_off
                            ),
                            enabled = current.downloadFallback,
                            onToggle = { on -> save(current.copy(downloadFallback = on)) }
                        )
                    }
                }
            }
        }

        item(key = "cache") {
            Spacer(Modifier.height(16.dp))
            SettingsSection(title = stringResource(R.string.lossless_section_cache)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.OfflinePin,
                        title = stringResource(R.string.lossless_cache),
                        subtitle = stringResource(
                            if (configured) R.string.lossless_cache_sub else R.string.lossless_needs_server
                        ),
                        enabled = current?.cacheEnabled == true && configured,
                        onToggle = { on -> current?.let { save(it.copy(cacheEnabled = on)) } },
                        available = configured,
                        explanation = stringResource(R.string.lossless_cache_explanation)
                    )
                    if (configured && current?.cacheEnabled == true) {
                        val sizes = LosslessCacheSize.entries
                        SettingsChoiceRow(
                            icon = Icons.Rounded.Storage,
                            title = stringResource(R.string.lossless_cache_size),
                            subtitle = stringResource(R.string.lossless_cache_size_sub, formatBytes(cacheBytes)),
                            labels = sizes.map { "${it.id} GB" },
                            selectedIndex = sizes.indexOf(current.cacheSize).coerceAtLeast(0),
                            onSelect = { index ->
                                val next = current.copy(cacheSize = sizes[index])
                                save(next)
                                scope.launch(Dispatchers.IO) {
                                    LosslessCache.apply(next)
                                    cacheBytes = LosslessCache.sizeBytes(context)
                                }
                            }
                        )
                    }
                    if (cacheBytes > 0L) {
                        SettingsRow(
                            icon = Icons.Rounded.DeleteSweep,
                            title = stringResource(R.string.lossless_cache_clear),
                            subtitle = stringResource(R.string.lossless_cache_clear_sub, formatBytes(cacheBytes)),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    LosslessCache.clear(context)
                                    cacheBytes = LosslessCache.sizeBytes(context)
                                }
                            },
                            tint = SettingsRowDefaults.destructiveTint
                        )
                    }
                }
            }
        }

        item(key = "footnote") {
            Spacer(Modifier.height(16.dp))
            SettingsFootnote(
                icon = Icons.Rounded.Info,
                text = stringResource(R.string.lossless_footnote)
            )
        }
    }

    editor?.let { target ->
        val editing = (target as? EditorTarget.Existing)?.server
        LosslessServerEditor(
            initial = editing,
            others = servers.filter { it.id != editing?.id },
            onDismiss = { editor = null },
            onSave = { saved ->
                editor = null
                val base = current ?: LosslessConfig()
                val firstTime = !base.isConfigured && saved.isUsable
                val list = if (editing == null) base.servers + saved
                else base.servers.map { if (it.id == saved.id) saved else it }
                // A first server turns both uses on: setting one up is asking for them.
                save(
                    base.copy(
                        servers = list,
                        streaming = if (firstTime) true else base.streaming,
                        downloads = if (firstTime) true else base.downloads,
                    )
                )
                // What the old address said is not what this one will.
                if (editing != null && (editing.url != saved.url || editing.secret != saved.secret)) {
                    LosslessServerHealth.forget(saved.id)
                }
                runTest(saved)
            },
            onRemove = editing?.let { server ->
                {
                    editor = null
                    current?.let { save(it.copy(servers = it.servers.filter { s -> s.id != server.id })) }
                    LosslessServerHealth.forget(server.id)
                }
            }
        )
    }

    if (showExplainer) {
        LosslessExplainerSheet(
            hasServers = servers.isNotEmpty(),
            onAddServer = {
                showExplainer = false
                editor = EditorTarget.New
            },
            onDismiss = { showExplainer = false }
        )
    }

    if (confirmForgetAll) {
        AlertDialog(
            onDismissRequest = { confirmForgetAll = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            icon = { DialogIcon(Icons.Rounded.LinkOff, MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    stringResource(
                        if (servers.size > 1) R.string.lossless_forget_all_title else R.string.lossless_forget_title
                    )
                )
            },
            text = { Text(stringResource(R.string.lossless_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForgetAll = false
                    servers.forEach { LosslessServerHealth.forget(it.id) }
                    config = LosslessConfig()
                    scope.launch(Dispatchers.IO) { runCatching { LosslessSettings.forget(context) } }
                }) {
                    Text(stringResource(R.string.lossless_forget_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForgetAll = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

/** The page's opening: what this is, the pill it puts on songs, and the way into the explainer. */
@Composable
private fun LosslessIntroCard(primary: LosslessServer?, activeCount: Int, onExplain: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(28.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lossless_intro_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LosslessPill(compact = true)
                        LosslessPill(hiRes = true, compact = true)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = when {
                    primary == null -> stringResource(R.string.lossless_intro_body)
                    activeCount > 1 -> stringResource(R.string.lossless_intro_ready_many, primary.displayName, activeCount)
                    else -> stringResource(R.string.lossless_intro_ready, primary.displayName)
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onExplain,
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                )
            ) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.lossless_what_is_server))
            }
        }
    }
}

/** Before any server: what is missing, and the two ways forward. */
@Composable
private fun NoServersCard(onAdd: () -> Unit, onExplain: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(60.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.lossless_no_servers_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.lossless_no_servers_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAdd,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.lossless_add_server), fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onExplain) {
                Text(stringResource(R.string.lossless_what_is_server))
            }
        }
    }
}

/**
 * One server in the list: its rank, name, host and how it last answered, a
 * switch to skip it, and a handle to rerank it. A tap opens the editor.
 */
@Composable
private fun ServerRow(
    server: LosslessServer,
    rank: Int,
    first: Boolean,
    last: Boolean,
    preferred: Boolean,
    draggable: Boolean,
    dragging: Boolean,
    testing: Boolean,
    report: LosslessServerHealth.Report?,
    dragHandle: Modifier,
    moveUp: (() -> Boolean)?,
    moveDown: (() -> Boolean)?,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val corner = { end: Boolean -> if (end || dragging) 24.dp else 4.dp }
    val dimmed by animateFloatAsState(if (server.enabled) 1f else 0.55f, label = "serverDim")
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(
            topStart = corner(first), topEnd = corner(first),
            bottomStart = corner(last), bottomEnd = corner(last)
        ),
        color = when {
            dragging -> scheme.secondaryContainer
            else -> scheme.surfaceContainer
        },
        shadowElevation = if (dragging) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(start = if (draggable) 4.dp else 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (draggable) {
                val dragLabel = stringResource(R.string.lossless_reorder_server, server.displayName)
                val upLabel = stringResource(R.string.lossless_move_up, server.displayName)
                val downLabel = stringResource(R.string.lossless_move_down, server.displayName)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .then(dragHandle)
                        .semantics {
                            contentDescription = dragLabel
                            customActions = buildList {
                                moveUp?.let { add(CustomAccessibilityAction(upLabel, it)) }
                                moveDown?.let { add(CustomAccessibilityAction(downLabel, it)) }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = scheme.onSurfaceVariant)
                }
            }
            RankBadge(rank = rank, preferred = preferred, modifier = Modifier.graphicsLayer { alpha = dimmed })
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = dimmed }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (server.isSigned) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.lossless_signed),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                // The host only under a name of the listener's own; otherwise the name is the host.
                if (server.name.isNotBlank() && server.host != null) {
                    Text(
                        text = server.host.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                ServerStatusLine(server = server, preferred = preferred, testing = testing, report = report)
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = server.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics { contentDescription = server.displayName }
            )
        }
    }
}

/** The server's place in the order: the one asked first wears the accent. */
@Composable
private fun RankBadge(rank: Int, preferred: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (preferred) scheme.primary else scheme.secondaryContainer,
        contentColor = if (preferred) scheme.onPrimary else scheme.onSecondaryContainer,
        modifier = modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** How a server stands, as a coloured dot and a line: tested, answering, refusing, gone. */
@Composable
private fun ServerStatusLine(
    server: LosslessServer,
    preferred: Boolean,
    testing: Boolean,
    report: LosslessServerHealth.Report?,
) {
    val scheme = MaterialTheme.colorScheme
    val (text, color) = when {
        !server.hasValidAddress -> stringResource(R.string.lossless_status_bad_address) to scheme.error
        testing -> stringResource(R.string.lossless_test_running) to scheme.onSurfaceVariant
        !server.enabled -> stringResource(R.string.lossless_status_off) to scheme.onSurfaceVariant
        report == null -> stringResource(
            if (preferred) R.string.lossless_status_first_unchecked else R.string.lossless_status_unchecked
        ) to scheme.onSurfaceVariant
        else -> statusText(report) to if (report.attempt.answered) scheme.tertiary else scheme.error
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (testing) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(10.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun statusText(report: LosslessServerHealth.Report): String {
    val ago = relativeTime(report.atMillis)
    return when (report.attempt) {
        LosslessAttempt.FOUND, LosslessAttempt.MISSING -> report.latencyMs
            ?.let { stringResource(R.string.lossless_status_ok_latency, it, ago) }
            ?: stringResource(R.string.lossless_status_ok, ago)
        LosslessAttempt.REFUSED -> stringResource(R.string.lossless_status_refused, ago)
        LosslessAttempt.UNREACHABLE -> stringResource(R.string.lossless_status_unreachable, ago)
        LosslessAttempt.TIMED_OUT -> stringResource(R.string.lossless_status_slow, ago)
        LosslessAttempt.FAILED -> stringResource(R.string.lossless_status_failed, ago)
    }
}

@Composable
private fun relativeTime(atMillis: Long): String {
    val now = System.currentTimeMillis()
    if (now - atMillis < 60_000L) return stringResource(R.string.lossless_just_now)
    return android.text.format.DateUtils.getRelativeTimeSpanString(
        atMillis, now, android.text.format.DateUtils.MINUTE_IN_MILLIS
    ).toString()
}

@Composable
private fun QualityChoice(
    title: String,
    selected: LosslessQuality,
    onSelect: (LosslessQuality) -> Unit,
) {
    val options = listOf(LosslessQuality.HI_RES, LosslessQuality.CD)
    SettingsChoiceRow(
        icon = Icons.Rounded.HighQuality,
        title = title,
        subtitle = stringResource(
            if (selected == LosslessQuality.HI_RES) R.string.lossless_quality_hires_sub
            else R.string.lossless_quality_cd_sub
        ),
        labels = listOf(
            stringResource(R.string.lossless_quality_hires),
            stringResource(R.string.lossless_quality_cd)
        ),
        selectedIndex = options.indexOf(selected).coerceAtLeast(0),
        onSelect = { onSelect(options[it]) }
    )
}

@Composable
private fun DialogIcon(icon: ImageVector, tint: Color) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.14f),
        contentColor = tint,
        modifier = Modifier.size(64.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(30.dp))
        }
    }
}

/**
 * Adds or edits one server: a name, the address (with its token) and the
 * optional signing secret. Test checks what is typed before anything is
 * saved; Save is offered only for an http(s) address not already in the list.
 * An existing server can be removed from here, after a confirmation.
 */
@Composable
private fun LosslessServerEditor(
    initial: LosslessServer?,
    others: List<LosslessServer>,
    onDismiss: () -> Unit,
    onSave: (LosslessServer) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = remember { initial?.id ?: LosslessServer.newId() }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    var secret by remember { mutableStateOf(initial?.secret.orEmpty()) }
    var showSecret by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<ServerCheck>(ServerCheck.Idle) }
    var confirmRemove by remember { mutableStateOf(false) }

    val draft = LosslessServer(
        id = id,
        name = name.trim(),
        url = url.trim(),
        secret = secret.trim(),
        enabled = initial?.enabled ?: true
    )
    val valid = draft.hasValidAddress
    val duplicate = others.firstOrNull { LosslessServer.sameAddress(it.url, draft.url) }
    val addressError = when {
        !touched || url.isBlank() -> null
        !valid -> stringResource(R.string.lossless_server_url_invalid)
        duplicate != null -> stringResource(R.string.lossless_server_duplicate, duplicate.displayName)
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        icon = { DialogIcon(Icons.Rounded.Dns, MaterialTheme.colorScheme.primary) },
        title = {
            Text(stringResource(if (initial == null) R.string.lossless_add_server else R.string.lossless_edit_server))
        },
        text = {
            // Scrolls: three fields, a test and a note overrun a landscape window.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.lossless_server_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.lossless_server_name)) },
                    placeholder = { Text(draft.host ?: stringResource(R.string.lossless_server_name_hint)) },
                    supportingText = { Text(stringResource(R.string.lossless_server_name_sub)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        touched = true
                        check = ServerCheck.Idle
                    },
                    label = { Text(stringResource(R.string.lossless_server_url)) },
                    placeholder = { Text("https://host/a/token/") },
                    singleLine = true,
                    isError = addressError != null,
                    supportingText = if (addressError != null) {
                        { Text(addressError) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = secret,
                    onValueChange = {
                        secret = it
                        check = ServerCheck.Idle
                    },
                    label = { Text(stringResource(R.string.lossless_server_secret)) },
                    supportingText = { Text(stringResource(R.string.lossless_server_secret_hint)) },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(
                                    if (showSecret) R.string.lossless_secret_hide else R.string.lossless_secret_show
                                )
                            )
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            check = ServerCheck.Running
                            scope.launch {
                                check = try {
                                    ServerCheck.Passed(LosslessClient(context, draft).check())
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    ServerCheck.Failed(LosslessServerChain.classify(e))
                                }
                            }
                        },
                        enabled = valid && check != ServerCheck.Running,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.lossless_test_short))
                    }
                    Spacer(Modifier.width(12.dp))
                    CheckResult(check, modifier = Modifier.weight(1f))
                }
                if (onRemove != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmRemove = true }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.lossless_remove_server), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draft) },
                enabled = valid && duplicate == null
            ) { Text(stringResource(R.string.lossless_server_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )

    if (confirmRemove && onRemove != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(32.dp),
            icon = { DialogIcon(Icons.Rounded.DeleteOutline, MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.lossless_remove_title, initial?.displayName.orEmpty())) },
            text = { Text(stringResource(R.string.lossless_remove_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    onRemove()
                }) {
                    Text(stringResource(R.string.lossless_remove_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

/** The editor's test answer, in words and the colour it deserves. */
@Composable
private fun CheckResult(check: ServerCheck, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(visible = check != ServerCheck.Idle, modifier = modifier) {
        val (text, color) = when (check) {
            ServerCheck.Idle, ServerCheck.Running -> stringResource(R.string.lossless_test_running) to scheme.onSurfaceVariant
            is ServerCheck.Passed -> stringResource(R.string.lossless_check_passed, check.latencyMs) to scheme.tertiary
            is ServerCheck.Failed -> stringResource(
                when (check.attempt) {
                    LosslessAttempt.REFUSED -> R.string.lossless_test_refused
                    LosslessAttempt.UNREACHABLE -> R.string.lossless_test_unreachable
                    LosslessAttempt.TIMED_OUT -> R.string.lossless_check_slow
                    else -> R.string.lossless_check_failed
                }
            ) to scheme.error
        }
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/**
 * "What's a lossless server?": the page's plain-words explainer. Lossless,
 * what a server does, that Koda brings none, how several are ranked, what it
 * costs, what stays private, and how to check a song. It scrolls, as every
 * sheet must.
 */
@Composable
private fun LosslessExplainerSheet(
    hasServers: Boolean,
    onAddServer: () -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(28.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.lossless_what_is_server),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.lossless_explain_lead),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            ExplainerGroup {
                ExplainerPoint(Icons.Rounded.GraphicEq, R.string.lossless_explain_lossless_title, R.string.lossless_explain_lossless_body)
                ExplainerPoint(Icons.Rounded.Dns, R.string.lossless_explain_server_title, R.string.lossless_explain_server_body)
                ExplainerPoint(Icons.Rounded.Key, R.string.lossless_explain_none_title, R.string.lossless_explain_none_body)
                ExplainerPoint(Icons.Rounded.FormatListNumbered, R.string.lossless_explain_many_title, R.string.lossless_explain_many_body)
                ExplainerPoint(Icons.Rounded.DataUsage, R.string.lossless_explain_data_title, R.string.lossless_explain_data_body)
                ExplainerPoint(Icons.Rounded.Lock, R.string.lossless_explain_private_title, R.string.lossless_explain_private_body)
                ExplainerPoint(Icons.Rounded.Verified, R.string.lossless_explain_check_title, R.string.lossless_explain_check_body)
            }
            if (!hasServers) {
                Button(
                    onClick = onAddServer,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.lossless_add_server), fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.lossless_explain_done))
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(stringResource(R.string.lossless_explain_done), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** The explainer's points as one segmented group, as settings cards are. */
@Composable
private fun ExplainerGroup(content: @Composable ColumnScope.() -> Unit) {
    SettingsCard(content = content)
}

@Composable
private fun ExplainerPoint(icon: ImageVector, title: Int, body: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    val mib = bytes / (1024.0 * 1024.0)
    return if (mib >= 1024.0) String.format(java.util.Locale.US, "%.1f GB", mib / 1024.0)
    else String.format(java.util.Locale.US, "%.0f MB", mib)
}

/** The Advanced row's live value: off, or where songs come from and what for. */
@Composable
internal fun losslessSummary(config: LosslessConfig?): String {
    if (config == null) return ""
    val primary = config.primaryServer ?: return stringResource(
        if (config.servers.isNotEmpty()) R.string.lossless_summary_all_off else R.string.lossless_summary_off
    )
    val count = config.activeServers.size
    val where = if (count > 1) stringResource(R.string.lossless_summary_servers, primary.displayName, count - 1)
    else primary.displayName
    return when {
        config.streaming && config.downloads -> stringResource(R.string.lossless_summary_both, where)
        config.streaming -> stringResource(R.string.lossless_summary_streaming, where)
        config.downloads -> stringResource(R.string.lossless_summary_downloads, where)
        else -> stringResource(R.string.lossless_summary_idle, where)
    }
}
