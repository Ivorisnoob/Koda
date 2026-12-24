package com.ivor.ivormusic.ui.home

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.LocalVideoPlaylistsRepository
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.TasteArtist
import com.ivor.ivormusic.data.TasteProfileStore
import com.ivor.ivormusic.data.googleImageAtSize
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.library.NON_SAVABLE_PLAYLIST_IDS
import com.ivor.ivormusic.ui.player.OptionGroup
import com.ivor.ivormusic.ui.player.OptionRow
import com.ivor.ivormusic.ui.player.OptionRowDivider
import com.ivor.ivormusic.ui.player.OptionTile
import com.ivor.ivormusic.ui.player.PlayerViewModel
import kotlinx.coroutines.launch

/** What was held on a Home shelf, when it is not a song. */
sealed interface HeldCollection {
    data class Playlist(val item: PlaylistDisplayItem) : HeldCollection
    data class Album(val album: RecentAlbum) : HeldCollection
    data class Artist(val name: String, val id: String?, val photo: String?) : HeldCollection
}

/** Liked songs as something to hold; "LM" is the id its page opens by. */
internal fun likedCollection(name: String, count: Int) =
    HeldCollection.Playlist(PlaylistDisplayItem(name, "LM", "", count, null))

private enum class CollectionAction { PLAY, SHUFFLE, NEXT, QUEUE }

/**
 * Hold a playlist, an album or an artist on music Home: what the song sheet
 * does, for everything in it.
 *
 * The songs are fetched when an action needs them, not when the sheet opens,
 * so holding a card to look costs nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollectionOptionsSheet(
    held: HeldCollection,
    viewModel: HomeViewModel,
    playerViewModel: PlayerViewModel,
    onPlaybackStarted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedIds by viewModel.savedPlaylistIds.collectAsState()
    val localIds by viewModel.localPlaylistIds.collectAsState()
    val libraryPlaylists by viewModel.userPlaylists.collectAsState()
    var running by remember { mutableStateOf<CollectionAction?>(null) }
    val sendToFriend = com.ivor.ivormusic.ui.friends.rememberSendToFriend()

    // The page behind the card. A recent album finds its own; a device album
    // has none, and then there is nothing to save or share.
    val page by produceState((held as? HeldCollection.Playlist)?.item, held) {
        if (held is HeldCollection.Album) value = viewModel.resolveRecentAlbum(held.album)
    }

    suspend fun songs(): List<Song> = when (held) {
        is HeldCollection.Playlist -> viewModel.fetchPlaylistSongs(held.item.id)
        is HeldCollection.Album -> {
            val release = page ?: viewModel.resolveRecentAlbum(held.album)
            release?.let { viewModel.fetchPlaylistSongs(it.id) }.orEmpty()
                .ifEmpty { viewModel.recentAlbumQueue(held.album) }
        }
        is HeldCollection.Artist -> held.id?.takeIf { it.startsWith("UC") }
            ?.let { viewModel.getArtistDetails(it).first }.orEmpty()
            .ifEmpty { viewModel.searchArtistSongs(held.name) }
    }

    fun run(action: CollectionAction) {
        if (running != null) return
        running = action
        scope.launch {
            val found = songs()
            running = null
            if (found.isEmpty()) {
                Toast.makeText(context, R.string.hold_no_songs, Toast.LENGTH_SHORT).show()
                return@launch
            }
            when (action) {
                CollectionAction.PLAY -> playerViewModel.playQueue(found)
                CollectionAction.SHUFFLE -> playerViewModel.playQueueShuffled(found)
                CollectionAction.NEXT -> playerViewModel.playNext(found)
                CollectionAction.QUEUE -> playerViewModel.addToQueue(found)
            }
            onDismiss()
            if (action == CollectionAction.PLAY || action == CollectionAction.SHUFFLE) onPlaybackStarted()
        }
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CollectionHeader(held)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionTile(
                    icon = Icons.Rounded.PlayArrow,
                    label = stringResource(R.string.cd_play),
                    onClick = { run(CollectionAction.PLAY) },
                    loading = running == CollectionAction.PLAY,
                    modifier = Modifier.weight(1f),
                )
                OptionTile(
                    icon = Icons.Rounded.Shuffle,
                    label = stringResource(R.string.cd_shuffle),
                    onClick = { run(CollectionAction.SHUFFLE) },
                    loading = running == CollectionAction.SHUFFLE,
                    modifier = Modifier.weight(1f),
                )
                OptionTile(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = stringResource(R.string.song_options_play_next),
                    onClick = { run(CollectionAction.NEXT) },
                    loading = running == CollectionAction.NEXT,
                    modifier = Modifier.weight(1f),
                )
                OptionTile(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = stringResource(R.string.song_options_add_to_queue),
                    onClick = { run(CollectionAction.QUEUE) },
                    loading = running == CollectionAction.QUEUE,
                    modifier = Modifier.weight(1f),
                )
            }

            // On YouTube, so there is a link to it and something to save. The
            // same rule the playlist page uses for its own buttons.
            page?.takeIf {
                it.id !in localIds && it.id !in NON_SAVABLE_PLAYLIST_IDS &&
                    !LocalVideoPlaylistsRepository.isLocal(it.id)
            }?.let { item ->
                val isSaved = item.id in savedIds
                val isAlbum = held is HeldCollection.Album || item.id.startsWith("MPRE")
                val canSave = isSaved || libraryPlaylists.none { it.id == item.id }
                OptionGroup {
                    if (canSave) {
                        OptionRow(
                            icon = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            title = stringResource(
                                if (isSaved) R.string.cd_remove_from_library else R.string.cd_save_to_library
                            ),
                            onClick = { viewModel.toggleSavedPlaylist(item, isAlbum = isAlbum) },
                        )
                        OptionRowDivider()
                    }
                    OptionRow(
                        icon = Icons.Rounded.Share,
                        title = stringResource(R.string.action_share),
                        onClick = {
                            val url = if (item.id.startsWith("MPRE")) {
                                "https://music.youtube.com/browse/${item.id}"
                            } else {
                                "https://music.youtube.com/playlist?list=${item.id.removePrefix("MPSP")}"
                            }
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, url)
                            context.startActivity(
                                Intent.createChooser(send, context.getString(R.string.share_playlist_chooser))
                            )
                            onDismiss()
                        },
                    )
                    if (sendToFriend != null) {
                        OptionRowDivider()
                        OptionRow(
                            icon = Icons.Rounded.Group,
                            title = stringResource(R.string.friends_send_row),
                            onClick = {
                                onDismiss()
                                val album = item.id.startsWith("MPRE")
                                sendToFriend(
                                    com.ivor.ivormusic.cloud.CloudLive.SendItem(
                                        kind = if (album) "album" else "playlist",
                                        youtubeId = item.id.removePrefix("VL"),
                                        title = item.name,
                                        artist = item.uploaderName,
                                        artworkUrl = item.thumbnailUrl,
                                    )
                                )
                            },
                        )
                    }
                }
            }

            if (held is HeldCollection.Artist) {
                val store = remember(context) { TasteProfileStore(context) }
                val taste by store.profile.collectAsState()
                val artist = TasteArtist(
                    id = held.id?.takeIf { it.startsWith("UC") }.orEmpty(),
                    name = held.name,
                    thumbnailUrl = held.photo,
                )
                val following = taste.artists.any { it.sameArtistAs(artist) }
                OptionGroup {
                    OptionRow(
                        icon = if (following) Icons.Rounded.Favorite else Icons.Rounded.PersonAdd,
                        title = stringResource(if (following) R.string.unfollow else R.string.artist_follow),
                        onClick = { if (following) store.unfollow(artist) else store.follow(artist) },
                    )
                    if (sendToFriend != null && artist.id.isNotBlank()) {
                        OptionRowDivider()
                        OptionRow(
                            icon = Icons.Rounded.Group,
                            title = stringResource(R.string.friends_send_row),
                            onClick = {
                                onDismiss()
                                sendToFriend(
                                    com.ivor.ivormusic.cloud.CloudLive.SendItem(
                                        kind = "artist",
                                        youtubeId = artist.id,
                                        title = artist.name,
                                        artist = "",
                                        artworkUrl = artist.thumbnailUrl,
                                    )
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionHeader(held: HeldCollection) {
    val (title, subtitle, artwork) = when (held) {
        is HeldCollection.Playlist -> Triple(held.item.name, held.item.uploaderName, held.item.thumbnailUrl)
        is HeldCollection.Album -> Triple(held.album.title, held.album.artist, held.album.artwork)
        is HeldCollection.Artist -> Triple(held.name, "", held.photo)
    }
    val liked = held is HeldCollection.Playlist && held.item.id == "LM"
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(if (held is HeldCollection.Artist) CircleShape else RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            VideoThumbnail(
                thumbnailUrl = artwork,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                highResThumbnailUrl = googleImageAtSize(artwork, 288),
                showProgress = false,
                emptyIcon = when {
                    liked -> Icons.Rounded.Favorite
                    held is HeldCollection.Artist -> Icons.Rounded.Person
                    else -> Icons.AutoMirrored.Rounded.QueueMusic
                },
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
