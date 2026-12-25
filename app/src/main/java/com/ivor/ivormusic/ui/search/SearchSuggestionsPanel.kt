package com.ivor.ivormusic.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.LocalSearchMatcher
import com.ivor.ivormusic.data.SearchSuggestions
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SuggestedResult
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.ui.components.SegmentedGroup
import com.ivor.ivormusic.ui.components.segmentedColorsOver

/** How many of the device's own matches the panel shows before "See all". */
private const val DEVICE_ROWS = 4

/** How many recent searches can lead the list, so YouTube's suggestions stay in reach. */
private const val HISTORY_ROWS = 3

/** One line of the queries group: what was typed, a past search, or a suggestion. */
private sealed interface QueryRow {
    val text: String

    data class Typed(override val text: String) : QueryRow
    data class Recent(override val text: String) : QueryRow
    data class Suggested(override val text: String) : QueryRow
}

/**
 * What the search box offers while someone is still typing, drawn in place of
 * the results until they choose.
 *
 * Three groups, most certain first: the queries (what was typed, matching
 * recent searches, then YouTube's completions), the things YouTube Music would
 * open straight away, and the songs already on this phone. The last needs no
 * network, so offline it is the whole panel and still answers.
 *
 * Every row is a whole-width target of at least the list item's height, its
 * text read as one phrase, and each group opens with a heading TalkBack can
 * jump between. The arrow on a query row puts it in the box to keep typing
 * from, the way the YouTube app's does, without searching.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchSuggestionsPanel(
    query: String,
    isOnline: Boolean,
    history: List<String>,
    suggestions: SearchSuggestions,
    deviceMatches: List<Song>,
    /** Songs in [deviceMatches] that are downloads rather than the phone's own files. */
    downloadedIds: Set<String>,
    onSearch: (String) -> Unit,
    onFill: (String) -> Unit,
    onResult: (SuggestedResult) -> Unit,
    onDeviceSong: (Song) -> Unit,
    onDeviceSongLongPress: ((Song) -> Unit)?,
    onSeeAllOnDevice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typed = query.trim()
    val queryRows = remember(typed, history, suggestions.queries) {
        buildQueryRows(typed, history, suggestions.queries)
    }
    val colors = segmentedColorsOver(MaterialTheme.colorScheme.background)

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        if (!isOnline) {
            OfflineNote(modifier = Modifier.padding(bottom = 12.dp))
        }

        SegmentedGroup(queryRows) { index, count, row ->
            QuerySuggestionRow(
                row = row,
                typed = typed,
                shapes = ListItemDefaults.segmentedShapes(index, count),
                colors = colors,
                onSearch = onSearch,
                onFill = onFill,
            )
        }

        if (suggestions.results.isNotEmpty()) {
            PanelHeading(stringResource(R.string.search_suggest_top_results))
            SegmentedGroup(suggestions.results) { index, count, result ->
                ResultSuggestionRow(
                    result = result,
                    shapes = ListItemDefaults.segmentedShapes(index, count),
                    colors = colors,
                    onClick = { onResult(result) },
                )
            }
        }

        if (deviceMatches.isNotEmpty()) {
            val shown = deviceMatches.take(DEVICE_ROWS)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PanelHeading(
                    stringResource(R.string.search_suggest_on_device),
                    modifier = Modifier.weight(1f)
                )
                if (deviceMatches.size > shown.size) {
                    TextButton(
                        onClick = onSeeAllOnDevice,
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        Text(stringResource(R.string.search_suggest_see_all, deviceMatches.size))
                    }
                }
            }
            SegmentedGroup(shown) { index, count, song ->
                DeviceSongRow(
                    song = song,
                    downloaded = song.id in downloadedIds,
                    shapes = ListItemDefaults.segmentedShapes(index, count),
                    colors = colors,
                    onClick = { onDeviceSong(song) },
                    onLongClick = onDeviceSongLongPress?.let { press -> { press(song) } },
                )
            }
        }
    }
}

/**
 * The queries group: the typed text first, as an explicit way to search for
 * exactly that, then up to [HISTORY_ROWS] recent searches it starts (or, failing
 * that, matches), then YouTube's completions. Nothing appears twice.
 */
private fun buildQueryRows(typed: String, history: List<String>, suggested: List<String>): List<QueryRow> {
    if (typed.isEmpty()) return emptyList()
    val seen = hashSetOf(typed.lowercase())
    val rows = mutableListOf<QueryRow>(QueryRow.Typed(typed))
    val prefix = LocalSearchMatcher.normalize(typed)
    val terms = LocalSearchMatcher.terms(typed)
    history.asSequence()
        .filter { LocalSearchMatcher.normalize(it).startsWith(prefix) }
        .plus(history.asSequence().filter { LocalSearchMatcher.matches(terms, it) })
        .filter { seen.add(it.lowercase()) }
        .take(HISTORY_ROWS)
        .forEach { rows += QueryRow.Recent(it) }
    suggested.filter { seen.add(it.lowercase()) }.forEach { rows += QueryRow.Suggested(it) }
    return rows
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuerySuggestionRow(
    row: QueryRow,
    typed: String,
    shapes: androidx.compose.material3.ListItemShapes,
    colors: androidx.compose.material3.ListItemColors,
    onSearch: (String) -> Unit,
    onFill: (String) -> Unit,
) {
    val icon = if (row is QueryRow.Recent) Icons.Rounded.History else Icons.Rounded.Search
    val fillLabel = stringResource(R.string.search_suggest_fill, row.text)
    SegmentedListItem(
        onClick = { onSearch(row.text) },
        shapes = shapes,
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = if (row is QueryRow.Typed) null else {
            {
                // Mirrored in right-to-left layouts, where the box's start is
                // on the right and the arrow has to point at it.
                val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
                IconButton(onClick = { onFill(row.text) }) {
                    Icon(
                        Icons.Rounded.NorthWest,
                        contentDescription = fillLabel,
                        modifier = Modifier.graphicsLayer { if (mirrored) scaleX = -1f }
                    )
                }
            }
        }
    ) {
        if (row is QueryRow.Typed) {
            Text(
                stringResource(R.string.search_suggest_search_for, row.text),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            Text(
                highlightCompletion(row.text, typed),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * [text] with the part already typed quiet and the rest of it strong, so the
 * eye lands on what the suggestion would add. Text that does not start with
 * what was typed (a correction, a reordering) is drawn plain.
 */
@Composable
private fun highlightCompletion(text: String, typed: String): AnnotatedString {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (typed.isEmpty() || !text.startsWith(typed, ignoreCase = true)) return AnnotatedString(text)
    return buildAnnotatedString {
        withStyle(SpanStyle(color = quiet)) { append(text.substring(0, typed.length)) }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text.substring(typed.length)) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ResultSuggestionRow(
    result: SuggestedResult,
    shapes: androidx.compose.material3.ListItemShapes,
    colors: androidx.compose.material3.ListItemColors,
    onClick: () -> Unit,
) {
    val title: String
    val subtitle: String
    val art: String?
    val artShape: Shape
    val fallback: ImageVector
    val plays: Boolean
    when (result) {
        is SuggestedResult.SongResult -> {
            val song = result.song
            title = song.title.takeUnless(::isUnknownTitle) ?: stringResource(R.string.untitled_song)
            val kind = stringResource(if (result.isVideo) R.string.badge_video else R.string.badge_song)
            subtitle = listOfNotNull(
                kind,
                song.artist.takeUnless(::isUnknownArtist),
                song.album.takeIf { song.albumId != null && it.isNotBlank() && !result.isVideo },
            ).joinToString(" • ")
            art = song.thumbnailUrl
            artShape = RoundedCornerShape(10.dp)
            fallback = Icons.Rounded.MusicNote
            plays = true
        }
        is SuggestedResult.ArtistResult -> {
            title = result.artist.name
            subtitle = listOfNotNull(
                stringResource(R.string.label_artist),
                result.artist.subscriberCount?.takeIf(String::isNotBlank),
            ).joinToString(" • ")
            art = result.artist.thumbnailUrl
            artShape = CircleShape
            fallback = Icons.Rounded.Person
            plays = false
        }
        is SuggestedResult.AlbumResult -> {
            val album = result.album
            title = album.name.orEmpty()
            subtitle = listOfNotNull(
                stringResource(album.releaseType?.labelRes ?: R.string.label_album),
                album.uploaderName.takeIf { it.isNotBlank() },
                album.releaseYear?.toString(),
            ).joinToString(" • ")
            art = album.thumbnailUrl
            artShape = RoundedCornerShape(10.dp)
            fallback = Icons.Rounded.Album
            plays = false
        }
        is SuggestedResult.PlaylistResult -> {
            val playlist = result.playlist
            title = playlist.name.orEmpty()
            subtitle = listOfNotNull(
                stringResource(R.string.label_playlist),
                playlist.uploaderName.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            art = playlist.thumbnailUrl
            artShape = RoundedCornerShape(10.dp)
            fallback = Icons.Rounded.QueueMusic
            plays = false
        }
    }
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        leadingContent = { SuggestionArtwork(art, artShape, fallback) },
        supportingContent = {
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            // A cue for what the tap does, not a second target: the row is
            // the button, and its text already says what it is.
            Icon(
                if (plays) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (plays) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    ) {
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeviceSongRow(
    song: Song,
    downloaded: Boolean,
    shapes: androidx.compose.material3.ListItemShapes,
    colors: androidx.compose.material3.ListItemColors,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    SegmentedListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        shapes = shapes,
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        leadingContent = {
            Box {
                SuggestionArtwork(
                    url = (song.albumArtUri ?: song.thumbnailUrl)?.toString(),
                    shape = RoundedCornerShape(10.dp),
                    fallback = Icons.Rounded.MusicNote
                )
                com.ivor.ivormusic.ui.components.NowPlayingMark(song.id, Modifier.matchParentSize())
            }
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (downloaded) {
                    Icon(
                        Icons.Rounded.DownloadDone,
                        contentDescription = stringResource(R.string.search_suggest_downloaded),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    song.artist.takeUnless(::isUnknownArtist) ?: stringResource(R.string.unknown_artist),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        trailingContent = {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        Text(
            song.title.takeUnless(::isUnknownTitle) ?: stringResource(R.string.untitled_song),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium,
            color = com.ivor.ivormusic.ui.components.nowPlayingTitleColor(
                song.id, MaterialTheme.colorScheme.onSurface
            )
        )
    }
}

@Composable
private fun SuggestionArtwork(url: String?, shape: Shape, fallback: ImageVector) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(fallback, contentDescription = null, modifier = Modifier.size(22.dp))
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(shape)
                )
            }
        }
    }
}

@Composable
private fun PanelHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(start = 4.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

/** Offline, said once and politely, so the panel's shortness is not a mystery. */
@Composable
internal fun OfflineNote(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
        ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.search_offline_note),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
