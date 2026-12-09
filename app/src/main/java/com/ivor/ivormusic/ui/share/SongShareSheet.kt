package com.ivor.ivormusic.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.songlink.MusicService
import com.ivor.ivormusic.data.songlink.ServiceLink
import com.ivor.ivormusic.data.songlink.SongLinkRepository
import com.ivor.ivormusic.data.songlink.SongLinks
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.animatedSegmentedShapes
import com.ivor.ivormusic.ui.components.segmentedColorsOver
import com.ivor.ivormusic.ui.player.SongOptionsHeader
import com.ivor.ivormusic.util.rememberKodaHaptics
import java.net.URI

/**
 * Share a song as a link on whichever service a friend listens with.
 *
 * Opening the sheet starts the search: YouTube's own links are there at once,
 * the other services fill in as each answers, and a service with no confident
 * match folds away and is named in a line at the foot, rather than offering a
 * link that might be another song. Tapping a service shares its link; the
 * button beside it copies the link instead.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SongShareSheet(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val repository = remember { SongLinkRepository() }
    val links by produceState(SongLinks(emptyMap()), song.id) {
        repository.links(song).collect { value = it }
    }
    // Every service the search has mentioned keeps a slot, so one that turns
    // out missing can animate away instead of vanishing mid-layout.
    val slots = MusicService.entries.filter { it in links.links }
    val shown = slots.filter { links.links[it] !is ServiceLink.Missing }
    val missing = slots.filter { links.links[it] is ServiceLink.Missing }
    val found = shown.mapNotNull { service -> (links.links[service] as? ServiceLink.Found)?.let { service to it } }
    val names = MusicService.entries.associateWith { stringResource(it.label) }
    val shareLabel = stringResource(R.string.action_share)
    val copiedLabel = stringResource(R.string.song_share_copied)
    val artist = song.artist.takeIf { !isUnknownArtist(it) }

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
            SongOptionsHeader(song)
            Column(Modifier.padding(horizontal = 8.dp)) {
                Text(
                    text = stringResource(R.string.song_share_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.song_share_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                for (service in slots) {
                    val link = links.links[service]
                    val index = shown.indexOf(service)
                    AnimatedVisibility(
                        visible = link !is ServiceLink.Missing,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        ServiceRow(
                            service = service,
                            name = names.getValue(service),
                            link = link,
                            index = index.coerceAtLeast(0),
                            count = shown.size.coerceAtLeast(1),
                            onShare = { url ->
                                haptics.confirm()
                                shareText(context, url, song.title, shareLabel)
                                onDismiss()
                            },
                            onCopy = { url ->
                                haptics.confirm()
                                copyText(context, song.title, url, copiedLabel)
                            },
                        )
                    }
                }
            }

            if (links.isDone && missing.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.song_share_not_found, missing.joinToString(", ") { names.getValue(it) }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }

            FilledTonalButton(
                onClick = {
                    haptics.confirm()
                    val text = buildString {
                        append(song.title)
                        if (artist != null) append(" – ").append(artist)
                        for ((service, link) in found) append('\n').append(names.getValue(service)).append(": ").append(link.url)
                    }
                    shareText(context, text, song.title, shareLabel)
                    onDismiss()
                },
                enabled = found.size > 1,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Text(stringResource(R.string.song_share_all), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
            }

            Text(
                text = stringResource(R.string.song_share_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ServiceRow(
    service: MusicService,
    name: String,
    link: ServiceLink?,
    index: Int,
    count: Int,
    onShare: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val found = link as? ServiceLink.Found
    SegmentedListItem(
        onClick = { found?.let { onShare(it.url) } },
        enabled = found != null,
        shapes = animatedSegmentedShapes(index, count),
        colors = segmentedColorsOver(MaterialTheme.colorScheme.surfaceContainer),
        leadingContent = {
            Crossfade(targetState = found != null, label = "serviceBadge") { ready ->
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (ready) ServiceBadge(service, name) else LoadingIndicator(Modifier.size(48.dp))
                }
            }
        },
        supportingContent = {
            Text(
                text = when {
                    found == null -> stringResource(R.string.song_share_looking)
                    found.isSearch -> stringResource(R.string.song_share_search_hint, name)
                    else -> found.detail ?: hostOf(found.url)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = if (found != null) {
            {
                IconButton(onClick = { onCopy(found.url) }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.song_share_copy))
                }
            }
        } else {
            null
        },
    ) {
        Text(name, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A service's initials on a shape of its own, in the theme's containers. No
 * brand colours: the name beside it identifies the service, and the sheet keeps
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
            .size(48.dp)
            .clip(service.shape.toShape())
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials(name),
            color = content,
            style = MaterialTheme.typography.titleSmall,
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
    }

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase()

private fun hostOf(url: String): String =
    runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: url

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
