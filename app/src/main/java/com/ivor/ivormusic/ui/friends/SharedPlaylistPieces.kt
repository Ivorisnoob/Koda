package com.ivor.ivormusic.ui.friends

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.CloudLibrary
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.cloud.SharedPlaylists
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.ui.components.segmentedColorsOver
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.launch

/** Its first covers, read again when it changes; empty until then and when it holds nothing. */
@Composable
private fun rememberCovers(list: FriendsState.SharedPlaylist): List<String> {
    val covers by produceState(emptyList<String>(), list.playlist, list.changedMs, list.songs) {
        value = try {
            SharedPlaylists.read(list.playlist).songs.mapNotNull { it.song.thumbnailUrl }.distinct().take(4)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            value
        }
    }
    return covers
}

private fun FriendsState.membersOf(list: FriendsState.SharedPlaylist) = list.members.filter { it != me.accountId }.ifEmpty { list.members }
    .map { id -> Triple(id, list.names[id] ?: friend(id)?.name.orEmpty(), friend(id)?.picture ?: me.picture.takeIf { id == me.accountId }) }

/** A shared playlist among the listener's own: the same tile, wearing the people who are in it. */
@Composable
fun SharedPlaylistTile(list: FriendsState.SharedPlaylist, friends: FriendsState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val covers = rememberCovers(list)
    val colors = MaterialTheme.colorScheme
    Column(modifier.pressScale(pressed).clickable(touch, null, role = Role.Button, onClick = onClick)) {
        Surface(Modifier.aspectRatio(1f).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer) {
            Box {
                when {
                    covers.size == 4 -> Column {
                        covers.chunked(2).forEach { row ->
                            Row(Modifier.weight(1f)) { row.forEach { AsyncImage(it, null, Modifier.weight(1f).fillMaxSize(), contentScale = ContentScale.Crop) } }
                        }
                    }
                    covers.isNotEmpty() -> AsyncImage(covers.first(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else -> Icon(Icons.Rounded.Groups, null, Modifier.align(Alignment.Center).size(48.dp))
                }
                Surface(shape = CircleShape, color = colors.tertiaryContainer, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                    PictureStack(friends.membersOf(list), 30.dp, Modifier.padding(3.dp), max = 3)
                }
            }
        }
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
            Text(list.name.ifBlank { stringResource(R.string.friends_playlist_untitled) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sharedPlaylistLine(list), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The shared playlists in the library's grid, matching [matches]; and where there are none yet, the way to make one. */
fun LazyGridScope.sharedPlaylistTiles(friends: FriendsState, isFiltering: Boolean, matches: (String) -> Boolean, onOpen: (String) -> Unit, onCreate: () -> Unit) {
    val lists = friends.playlists.filter { matches(it.name) }
    if (lists.isEmpty() && isFiltering) return
    item(key = "shared_header", span = { GridItemSpan(maxLineSpan) }) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.friends_playlists_shared), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (lists.isNotEmpty() && !isFiltering) TextButton(onClick = onCreate) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.friends_playlist_new_short))
            }
        }
    }
    if (lists.isEmpty()) item(key = "shared_none", span = { GridItemSpan(maxLineSpan) }) {
        Surface(onClick = onCreate, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Groups, null, Modifier.size(32.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.friends_playlist_first), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.friends_playlist_first_sub), style = MaterialTheme.typography.bodyMedium)
                }
                Icon(Icons.Rounded.Add, null)
            }
        }
    } else items(lists, key = { "shared_${it.playlist}" }) { list ->
        SharedPlaylistTile(list, friends, Modifier.animateItem()) { onOpen(list.playlist) }
    }
}

/**
 * The shared playlists in an "Add to playlist" sheet, for [songs]. With one
 * song a row says whether it is in there and a tap takes it out again, as the
 * listener's own playlists do; several are only added.
 */
class SharedPlaylistPicker internal constructor(
    val lists: List<FriendsState.SharedPlaylist>,
    internal val friends: FriendsState,
    internal val holding: Set<String>,
    internal val busy: String?,
    internal val onTap: (FriendsState.SharedPlaylist) -> Unit,
)

/** Null when there is nothing to offer: no shared playlists, or only songs that can't travel. */
@Composable
fun rememberSharedPlaylistPicker(songs: List<Song>, onAdded: () -> Unit = {}): SharedPlaylistPicker? {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val scope = rememberCoroutineScope()
    val travelling = remember(songs) { songs.filter(CloudLibrary::travels) }
    val lists = state.friends.playlists
    var holding by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf<String?>(null) }
    val only = travelling.singleOrNull()?.id.takeIf { songs.size == 1 }
    LaunchedEffect(only, lists.map { it.changedMs }) {
        if (only == null) return@LaunchedEffect
        holding = lists.mapNotNullTo(HashSet()) { list ->
            val songsIn = try {
                SharedPlaylists.read(list.playlist).songs
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            list.playlist.takeIf { songsIn.any { it.song.id == only } }
        }
    }
    if (!state.isOpen || lists.isEmpty() || travelling.isEmpty()) return null
    return SharedPlaylistPicker(lists, state.friends, holding, busy) { list ->
        if (busy != null) return@SharedPlaylistPicker
        busy = list.playlist
        val takeOut = only != null && list.playlist in holding
        haptics.toggle(!takeOut)
        scope.launch {
            val word = try {
                if (takeOut) {
                    SharedPlaylists.edit(list.playlist) { page -> page.copy(songs = page.songs.filter { it.song.id != only }) }
                    holding = holding - list.playlist
                    null
                } else {
                    val added = SharedPlaylists.add(list.playlist, travelling)
                    if (only != null) holding = holding + list.playlist
                    when {
                        only != null -> null
                        added == 0 -> context.getString(R.string.sel_already_in_playlist, list.name)
                        else -> context.resources.getQuantityString(R.plurals.sel_added_to_playlist, added, added, list.name)
                    }.also { onAdded() }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                context.getString(R.string.friends_error_general)
            }
            busy = null
            word?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
        }
    }
}

/** [SharedPlaylistPicker]'s rows, in the sheet's own segmented style. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun LazyListScope.sharedPlaylistRows(picker: SharedPlaylistPicker) {
    item(key = "shared_title") {
        Text(
            stringResource(R.string.friends_playlists_shared), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp).semantics { heading() },
        )
    }
    itemsIndexed(picker.lists, key = { _, it -> "shared_${it.playlist}" }) { index, list ->
        val isIn = list.playlist in picker.holding
        SegmentedListItem(
            selected = isIn, onClick = { picker.onTap(list) },
            shapes = ListItemDefaults.segmentedShapes(index = index, count = picker.lists.size),
            colors = segmentedColorsOver(MaterialTheme.colorScheme.surface),
            modifier = Modifier.animateItem(),
            leadingContent = {
                val cover = rememberCovers(list).firstOrNull()
                Surface(Modifier.size(48.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                    if (cover != null) AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Groups, null) }
                }
            },
            supportingContent = { Text(sharedPlaylistLine(list), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingContent = {
                if (picker.busy == list.playlist) LoadingIndicator(Modifier.size(28.dp))
                else AnimatedVisibility(isIn, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) { Icon(Icons.Rounded.Check, stringResource(R.string.cd_in_playlist)) }
            },
        ) { Text(list.name.ifBlank { stringResource(R.string.friends_playlist_untitled) }, fontWeight = if (isIn) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    item(key = "shared_end") { Spacer(Modifier.height(8.dp)) }
}

/** What the library needs for its shared playlists, or null where friends are closed. */
class LibraryFriends(val state: FriendsState, val open: (String) -> Unit, val create: () -> Unit)

/** With the sheet that makes a new one, shown over the library when asked for. */
@Composable
fun rememberLibraryFriends(): LibraryFriends? {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val host = LocalFriendsHost.current
    var isMaking by remember { mutableStateOf(false) }
    if (!state.isOpen || host == null) return null
    if (isMaking) CreateSharedPlaylistSheet(emptyList(), onDismiss = { isMaking = false })
    return LibraryFriends(state.friends, { host.go(FriendsRoutes.playlist(it)) }) { isMaking = true }
}
