package com.ivor.ivormusic.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.AppleWebToken
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.songlink.MusicService
import com.ivor.ivormusic.data.songlink.ServiceLink
import com.ivor.ivormusic.data.songlink.ShareFavourites
import com.ivor.ivormusic.data.songlink.SongLinkQueries
import com.ivor.ivormusic.data.songlink.SongLinkRepository
import com.ivor.ivormusic.data.songlink.SongLinks
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.friends.rememberSendToFriend
import com.ivor.ivormusic.ui.player.OptionGroup
import com.ivor.ivormusic.ui.player.OptionRow
import com.ivor.ivormusic.ui.player.OptionRowTrailing
import com.ivor.ivormusic.ui.player.SongOptionsHeader
import com.ivor.ivormusic.util.rememberKodaHaptics
import java.util.Locale

/** How many services sit in the first row beside More. */
private const val TOP_COUNT = 3

/** Tiles to a row: the top three and More, then the rest in rows of the same width. */
private const val TILES_PER_ROW = 4

private val TILE_BADGE = 60.dp
private val ACTION_HEIGHT = 56.dp
private const val MISSING_ALPHA = 0.38f

/**
 * Share a song as a link on whichever service a friend listens with.
 *
 * The three services the user shares to most stand in the first row, with the
 * rest folded behind More, so the common case is one tap on a short sheet.
 * Their order is read once when the sheet opens: a tile never moves under a
 * finger while the search fills in. Opening the sheet starts the search;
 * YouTube's own links are there at once, the other services fill in as each
 * answers, and one with no confident match stays in its place, dimmed and
 * marked Not found, rather than offering a link that might be another song.
 * Tapping a service shares its link; holding it copies the link instead.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SongShareSheet(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val repository = remember { SongLinkRepository(AppleWebToken(context.applicationContext.cacheDir)) }
    val country = remember { userCountry(context) }
    val links by produceState(SongLinks(emptyMap()), song.id) {
        repository.links(song, country).collect { value = it }
    }
    // YouTube's two links exist only for a song that came from YouTube, the
    // same test the repository makes; a device file has neither to offer.
    // JioSaavn is offered only where the repository searches it.
    val order = remember(song.id) {
        val fromYouTube = song.source == SongSource.YOUTUBE && song.id.isNotBlank()
        val withJioSaavn = SongLinkQueries.usesJioSaavn(country)
        ShareFavourites.order(context).filter {
            (fromYouTube || (it != MusicService.YOUTUBE_MUSIC && it != MusicService.YOUTUBE)) &&
                (withJioSaavn || it != MusicService.JIOSAAVN)
        }
    }
    val top = order.take(TOP_COUNT)
    val rest = order.drop(TOP_COUNT)
    var showAll by rememberSaveable(song.id) { mutableStateOf(false) }

    val found = order.mapNotNull { service -> (links.links[service] as? ServiceLink.Found)?.let { service to it } }
    val names = MusicService.entries.associateWith { stringResource(it.label) }
    val shareLabel = stringResource(R.string.action_share)
    val copiedLabel = stringResource(R.string.song_share_copied)
    val copiedAllLabel = stringResource(R.string.song_share_copied_all)
    val artist = song.artist.takeIf { !isUnknownArtist(it) }
    val allLinks = buildString {
        append(song.title)
        if (artist != null) append(" – ").append(artist)
        for ((service, link) in found) append('\n').append(names.getValue(service)).append(": ").append(link.url)
    }

    val onShare: (MusicService, String) -> Unit = { service, url ->
        haptics.confirm()
        ShareFavourites.record(context, service)
        shareText(context, url, song.title, shareLabel)
        onDismiss()
    }
    val onCopy: (MusicService, String) -> Unit = { service, url ->
        haptics.confirm()
        ShareFavourites.record(context, service)
        copyText(context, song.title, url, copiedLabel)
    }

    @Composable
    fun Tile(service: MusicService, modifier: Modifier) {
        ServiceTile(
            service = service,
            name = names.getValue(service),
            link = links.links[service],
            searchDone = links.isDone,
            onShare = { url -> onShare(service, url) },
            onCopy = { url -> onCopy(service, url) },
            modifier = modifier,
        )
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
        ) {
            SongOptionsHeader(song)

            // Straight to a friend in Koda, with a note, before a link for anyone.
            val sendToFriend = rememberSendToFriend()
            val item = remember(song.id) { com.ivor.ivormusic.cloud.CloudLive.SendItem.of(song) }
            if (sendToFriend != null && item != null) Column(Modifier.padding(top = 12.dp)) {
                OptionGroup {
                    OptionRow(
                        icon = Icons.Rounded.Group,
                        title = stringResource(R.string.friends_send_row),
                        subtitle = stringResource(R.string.friends_send_row_sub),
                        trailing = OptionRowTrailing.CHEVRON,
                        onClick = {
                            onDismiss()
                            sendToFriend(item)
                        },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                for (service in top) Tile(service, Modifier.weight(1f))
                if (rest.isNotEmpty()) {
                    MoreTile(
                        count = rest.size,
                        expanded = showAll,
                        onClick = { showAll = !showAll },
                        modifier = Modifier.weight(1f),
                    )
                }
                val filled = top.size + (if (rest.isNotEmpty()) 1 else 0)
                repeat(TILES_PER_ROW - filled) { Spacer(Modifier.weight(1f)) }
            }

            AnimatedVisibility(
                visible = showAll && rest.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (row in rest.chunked(TILES_PER_ROW)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            for (service in row) Tile(service, Modifier.weight(1f))
                            repeat(TILES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        haptics.confirm()
                        shareText(context, allLinks, song.title, shareLabel)
                        onDismiss()
                    },
                    enabled = found.size > 1,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = ButtonDefaults.contentPaddingFor(ACTION_HEIGHT),
                    modifier = Modifier
                        .weight(1f)
                        .height(ACTION_HEIGHT),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Text(
                        text = stringResource(R.string.song_share_all),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        haptics.confirm()
                        copyText(context, song.title, allLinks, copiedAllLabel)
                    },
                    enabled = found.isNotEmpty(),
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(ACTION_HEIGHT),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.song_share_copy_all))
                }
            }

            Text(
                text = stringResource(R.string.song_share_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp),
            )
        }
    }
}

/**
 * One service: its badge and name. Tap shares, hold copies. While the search
 * runs the badge is a loading indicator; a service with no match stays where
 * it is, dimmed, so the row never reflows under a finger.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServiceTile(
    service: MusicService,
    name: String,
    link: ServiceLink?,
    searchDone: Boolean,
    onShare: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val found = link as? ServiceLink.Found
    // Tidal and Amazon Music are only ever reported when found, so once the
    // search is over a service it never mentioned is as missing as one it ruled out.
    val missing = link is ServiceLink.Missing || (searchDone && found == null)
    val note = when {
        missing -> stringResource(R.string.song_share_not_found)
        found?.isSearch == true -> stringResource(R.string.song_share_search)
        else -> null
    }
    val looking = stringResource(R.string.song_share_looking)
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                enabled = found != null,
                onClickLabel = stringResource(R.string.action_share),
                onLongClickLabel = stringResource(R.string.song_share_copy),
                onLongClick = { found?.let { onCopy(it.url) } },
                onClick = { found?.let { onShare(it.url) } },
            )
            .then(if (found == null && !missing) Modifier.semantics { stateDescription = looking } else Modifier)
            .padding(horizontal = 2.dp, vertical = 8.dp)
            .alpha(if (missing) MISSING_ALPHA else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Crossfade(targetState = found != null || missing, label = "serviceBadge") { settled ->
            Box(Modifier.size(TILE_BADGE), contentAlignment = Alignment.Center) {
                if (settled) ServiceBadge(service, name) else LoadingIndicator(Modifier.size(TILE_BADGE))
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (note != null) {
            Text(
                text = note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Opens and closes the services outside the top three. */
@Composable
private fun MoreTile(count: Int, expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(TILE_BADGE)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(targetState = expanded, label = "moreBadge") { open ->
                if (open) {
                    Icon(Icons.Rounded.ExpandLess, contentDescription = null, tint = scheme.onSurfaceVariant)
                } else {
                    Text(
                        text = stringResource(R.string.song_share_more_count, count),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            text = stringResource(if (expanded) R.string.song_share_less else R.string.song_share_more),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * A service's initials on a shape of its own, in the theme's containers. No
 * brand colours: the name beneath it identifies the service, and the sheet keeps
 * to the user's palette like the rest of Koda.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServiceBadge(service: MusicService, name: String) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (service.ordinal % 3) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
    Box(
        modifier = Modifier
            .size(TILE_BADGE)
            .clip(service.shape.toShape())
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials(name),
            color = content,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

private val MusicService.label: Int
    get() = when (this) {
        MusicService.YOUTUBE_MUSIC -> R.string.service_youtube_music
        MusicService.YOUTUBE -> R.string.service_youtube
        MusicService.SPOTIFY -> R.string.service_spotify
        MusicService.APPLE_MUSIC -> R.string.service_apple_music
        MusicService.DEEZER -> R.string.service_deezer
        MusicService.TIDAL -> R.string.service_tidal
        MusicService.AMAZON_MUSIC -> R.string.service_amazon_music
        MusicService.JIOSAAVN -> R.string.service_jiosaavn
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val MusicService.shape
    get() = when (this) {
        MusicService.YOUTUBE_MUSIC -> MaterialShapes.Cookie9Sided
        MusicService.YOUTUBE -> MaterialShapes.Pill
        MusicService.SPOTIFY -> MaterialShapes.Circle
        MusicService.APPLE_MUSIC -> MaterialShapes.Cookie4Sided
        MusicService.DEEZER -> MaterialShapes.Sunny
        MusicService.TIDAL -> MaterialShapes.Diamond
        MusicService.AMAZON_MUSIC -> MaterialShapes.Clover4Leaf
        MusicService.JIOSAAVN -> MaterialShapes.Flower
    }

/**
 * Where the user is, for which services to offer: the mobile network's country,
 * else the SIM's, else the phone's region. Many phones in India are set to an
 * English (US) region, so the network says more than the language settings do.
 */
private fun userCountry(context: Context): String {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    return listOfNotNull(
        runCatching { telephony?.networkCountryIso }.getOrNull(),
        runCatching { telephony?.simCountryIso }.getOrNull(),
        Locale.getDefault().country,
    ).map { it.trim() }.firstOrNull { it.length == 2 }.orEmpty()
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase()

private fun shareText(context: Context, text: String, subject: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, subject)
    }
    context.startActivity(Intent.createChooser(send, title))
}

private fun copyText(context: Context, label: String, text: String, copied: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    // Android 13 and later confirm a copy themselves.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
    }
}
