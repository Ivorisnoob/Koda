package com.ivor.ivormusic.ui.player

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayerMenuCustomization
import com.ivor.ivormusic.data.PlayerMenuItem
import com.ivor.ivormusic.data.PlayerMenuSection
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.QueueReorderState
import com.ivor.ivormusic.ui.components.queueDragHandle
import com.ivor.ivormusic.ui.components.rememberQueueReorderState
import com.ivor.ivormusic.ui.components.segmentedRowShape
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.util.rememberKodaHaptics

internal val PlayerMenuItem.icon: ImageVector
    get() = when (this) {
        PlayerMenuItem.RADIO -> Icons.Rounded.Radio
        PlayerMenuItem.PLAYLIST -> Icons.AutoMirrored.Rounded.PlaylistAdd
        PlayerMenuItem.LIKE -> Icons.Rounded.FavoriteBorder
        PlayerMenuItem.DOWNLOAD -> Icons.Rounded.Download
        PlayerMenuItem.WATCH_VIDEO -> Icons.Rounded.Movie
        PlayerMenuItem.SHARE -> Icons.Rounded.Share
        PlayerMenuItem.REFRESH -> Icons.Rounded.Refresh
        PlayerMenuItem.BLOCK_ARTIST -> Icons.Rounded.RemoveCircleOutline
        PlayerMenuItem.EQUALIZER -> Icons.Rounded.Equalizer
        PlayerMenuItem.LISTEN_TOGETHER -> Icons.Rounded.Groups
        PlayerMenuItem.SEND_FRIEND -> Icons.Rounded.Group
        PlayerMenuItem.ARTIST -> Icons.Rounded.AccountCircle
        PlayerMenuItem.ALBUM -> Icons.Rounded.Album
        PlayerMenuItem.SHARE_LYRICS -> Icons.Rounded.FormatQuote
        PlayerMenuItem.STANDBY -> Icons.Rounded.Bedtime
        PlayerMenuItem.LAYOUT -> Icons.Rounded.DashboardCustomize
        PlayerMenuItem.SPEED -> Icons.Rounded.Speed
        PlayerMenuItem.PITCH -> Icons.Rounded.GraphicEq
        PlayerMenuItem.VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
    }

@get:StringRes
internal val PlayerMenuItem.label: Int
    get() = when (this) {
        PlayerMenuItem.RADIO -> R.string.pm_radio
        PlayerMenuItem.PLAYLIST -> R.string.pm_playlist
        PlayerMenuItem.LIKE -> R.string.np_tile_like
        PlayerMenuItem.DOWNLOAD -> R.string.np_tile_download
        PlayerMenuItem.WATCH_VIDEO -> R.string.np_pill_watch_video
        PlayerMenuItem.SHARE -> R.string.action_share
        PlayerMenuItem.REFRESH -> R.string.np_refresh_stream
        PlayerMenuItem.BLOCK_ARTIST -> R.string.np_pill_block
        PlayerMenuItem.EQUALIZER -> R.string.eq_title
        PlayerMenuItem.LISTEN_TOGETHER -> R.string.friends_room_row
        PlayerMenuItem.SEND_FRIEND -> R.string.friends_send_row
        PlayerMenuItem.ARTIST -> R.string.pm_artist
        PlayerMenuItem.ALBUM -> R.string.pm_album
        PlayerMenuItem.SHARE_LYRICS -> R.string.lyrics_share_title
        PlayerMenuItem.STANDBY -> R.string.standby_title
        PlayerMenuItem.LAYOUT -> R.string.pm_layout
        PlayerMenuItem.SPEED -> R.string.pm_speed
        PlayerMenuItem.PITCH -> R.string.pm_pitch
        PlayerMenuItem.VOLUME -> R.string.pm_volume
    }

/** The editor as a page in Settings. */
@Composable
internal fun PlayerMenuSettingsPage(onBack: () -> Unit) {
    val list = rememberLazyListState()
    val editor = rememberPlayerMenuEditor(list)
    // Rows of a segmented group sit 2dp apart; the headings bring their own space.
    SettingsDetailScaffold(
        title = stringResource(R.string.pm_title), onBack = onBack, listState = list, itemSpacing = 2.dp,
    ) { playerMenuEditorItems(editor) }
}

/** The editor straight from the menu it edits. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerMenuEditorSheet(onDismiss: () -> Unit) {
    val list = rememberLazyListState()
    val editor = rememberPlayerMenuEditor(list)
    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
        ) {
            item(key = "title") {
                Text(
                    stringResource(R.string.pm_title),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
            playerMenuEditorItems(editor)
        }
    }
}

/** How much is hidden, for the row that opens the page. */
@Composable
internal fun playerMenuSummary(): String {
    val context = LocalContext.current
    val menu by remember(context) { ThemePreferences(context) }.playerMenu.collectAsState()
    return when {
        menu.hidden.isNotEmpty() -> androidx.compose.ui.res.pluralStringResource(
            R.plurals.pm_summary_hidden, menu.hidden.size, menu.hidden.size
        )
        menu.isDefault -> stringResource(R.string.pm_summary_default)
        else -> stringResource(R.string.pm_summary_arranged)
    }
}

private class PlayerMenuEditorState(
    val menu: PlayerMenuCustomization,
    val hasFriends: Boolean,
    val reorder: Map<PlayerMenuSection, QueueReorderState>,
    val onSet: (PlayerMenuCustomization) -> Unit,
) {
    fun rows(section: PlayerMenuSection) = menu.rows(section, hasFriends)
}

private fun PlayerMenuCustomization.rows(section: PlayerMenuSection, hasFriends: Boolean) =
    all(section).filter { hasFriends || it !in PlayerMenuCustomization.WITH_FRIENDS }

@Composable
private fun rememberPlayerMenuEditor(list: LazyListState): PlayerMenuEditorState {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val stored by prefs.playerMenu.collectAsState()
    // The arrangement under the finger; stored once, when it is let go.
    var working by remember { mutableStateOf(stored) }
    LaunchedEffect(stored) { working = stored }
    // One drag per section: only its own rows are places to drop, so an action
    // cannot be let go among the rows.
    val hasFriends = com.ivor.ivormusic.ui.friends.rememberHasFriends()
    val reorder = PlayerMenuSection.entries.associateWith { section ->
        val items = working.rows(section, hasFriends)
        rememberQueueReorderState(
            listState = list,
            keys = items.map { it.id },
            onMove = { from, to ->
                val moved = working.rows(section, hasFriends).toMutableList()
                moved.add(to, moved.removeAt(from))
                working = working.withOrder(section, moved)
            },
            onSettle = { prefs.setPlayerMenu(working) },
        )
    }
    return PlayerMenuEditorState(working, hasFriends, reorder) {
        working = it
        prefs.setPlayerMenu(it)
    }
}

private fun LazyListScope.playerMenuEditorItems(editor: PlayerMenuEditorState) {
    item(key = "intro") {
        Text(
            stringResource(R.string.pm_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
    PlayerMenuSection.entries.forEach { section ->
        val rows = editor.rows(section)
        val reorder = editor.reorder.getValue(section)
        item(key = "heading_$section") {
            Column(Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp)) {
                Text(
                    stringResource(
                        when (section) {
                            PlayerMenuSection.ACTIONS -> R.string.pm_section_actions
                            PlayerMenuSection.ROWS -> R.string.pm_section_rows
                            PlayerMenuSection.CONTROLS -> R.string.pm_section_controls
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (section == PlayerMenuSection.ACTIONS) Text(
                    stringResource(R.string.pm_section_actions_sub),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsIndexed(rows, key = { _, it -> it.id }) { index, item ->
            val dragging = reorder.isDragging(item.id)
            MenuItemRow(
                item = item, index = index, count = rows.size, shown = item !in editor.menu.hidden,
                editor = editor, dragging = dragging,
                modifier = (if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                    .graphicsLayer { translationY = reorder.offsetFor(item.id) },
            )
        }
    }
    item(key = "reset") {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
            TextButton(
                onClick = { editor.onSet(PlayerMenuCustomization()) }, enabled = !editor.menu.isDefault,
            ) { Text(stringResource(R.string.pm_reset)) }
        }
    }
}

@Composable
private fun MenuItemRow(
    item: PlayerMenuItem, index: Int, count: Int, shown: Boolean, editor: PlayerMenuEditorState, dragging: Boolean,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberKodaHaptics()
    val label = stringResource(item.label)
    val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "menuRowLift")
    val container by animateColorAsState(
        if (dragging) scheme.surfaceContainerHighest else scheme.surfaceContainer, label = "menuRow"
    )
    val ink = if (shown) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.6f)
    val up = stringResource(R.string.pm_move_up)
    val down = stringResource(R.string.pm_move_down)
    val handle = stringResource(R.string.pm_drag, label)

    fun move(by: Int): Boolean {
        val rows = editor.rows(item.section).toMutableList()
        val target = index + by
        if (target !in rows.indices) return false
        rows.add(target, rows.removeAt(index))
        editor.onSet(editor.menu.withOrder(item.section, rows))
        return true
    }

    Surface(
        shape = segmentedRowShape(index, count, rounding = lift), color = container,
        shadowElevation = (6 * lift).dp, modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.heightIn(min = 60.dp).padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 52.dp, height = 60.dp)
                    .queueDragHandle(editor.reorder.getValue(item.section), item.id)
                    .semantics {
                        contentDescription = handle
                        customActions = listOf(
                            CustomAccessibilityAction(up) { move(-1) },
                            CustomAccessibilityAction(down) { move(1) },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = scheme.onSurfaceVariant) }
            Icon(item.icon, contentDescription = null, tint = if (shown) scheme.primary else ink, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ink, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = shown,
                onCheckedChange = {
                    haptics.toggle(it)
                    editor.onSet(editor.menu.withHidden(item, !it))
                },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}
