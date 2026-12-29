package com.ivor.ivormusic.ui.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PersonUploads
import com.ivor.ivormusic.data.SubscribedChannel
import com.ivor.ivormusic.data.VideoItem
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.components.NowPlayingMark
import com.ivor.ivormusic.ui.components.VideoThumbnail
import com.ivor.ivormusic.ui.components.VideoThumbnailBadge
import com.ivor.ivormusic.ui.player.rememberArtworkColorScheme
import kotlinx.coroutines.delay

/*
 * The pieces of the Subscriptions page. It is about people before videos: whose
 * faces have something new, one card per person for it, and then an end.
 */

/** Where the order and the kept places of the faces are remembered. */
internal const val PEOPLE_ROW_PREFS = "subscription_channel_rail"

/** Faces the user keeps in one place: channel id to position, counted from one. */
internal fun readPinnedPeople(prefs: android.content.SharedPreferences): Map<String, Int> = runCatching {
    val json = org.json.JSONObject(prefs.getString("pinned_positions", "{}") ?: "{}")
    json.keys().asSequence().associateWith { json.optInt(it, 0) }.filterValues { it > 0 }
}.getOrDefault(emptyMap())

/** How many new videos each person has, under their channel id and their name. */
internal fun newCounts(catchUp: com.ivor.ivormusic.data.CatchUp): Map<String, Int> = buildMap {
    catchUp.people.forEach { person ->
        put(person.key, person.videos.size)
        put(person.videos.first().channelName.trim().lowercase(), person.videos.size)
    }
}

internal fun Map<String, Int>.countFor(channel: SubscribedChannel): Int =
    this[channel.channelId] ?: this[channel.name.trim().lowercase()] ?: 0

/** The faces in the order the user chose, the same on Home and on Subscriptions. */
internal fun orderPeople(
    channels: List<SubscribedChannel>,
    feed: List<VideoItem>,
    sort: String,
    watchCounts: Map<String, Int>,
    pinned: Map<String, Int>,
): List<SubscribedChannel> {
    val newestUploadById = mutableMapOf<String, Long>()
    val newestUploadByName = mutableMapOf<String, Long>()
    val now = System.currentTimeMillis()
    feed.forEachIndexed { index, video ->
        val uploadedAt = video.publishedAtMs
            ?: VideoItem.parseRelativeTime(video.uploadedDate, now)
            ?: (now - index)
        video.channelId?.takeIf { it.isNotBlank() }?.let { id ->
            newestUploadById[id] = maxOf(newestUploadById[id] ?: Long.MIN_VALUE, uploadedAt)
        }
        val normalizedName = video.channelName.trim().lowercase()
        if (normalizedName.isNotEmpty()) {
            newestUploadByName[normalizedName] = maxOf(
                newestUploadByName[normalizedName] ?: Long.MIN_VALUE, uploadedAt
            )
        }
    }
    val byRecent = compareByDescending<SubscribedChannel> { channel ->
        newestUploadById[channel.channelId]
            ?: newestUploadByName[channel.name.trim().lowercase()]
            ?: Long.MIN_VALUE
    }.thenBy { it.name.lowercase() }
    val sortedAll = when (sort) {
        "MOST_WATCHED" -> channels.sortedWith(
            compareByDescending<SubscribedChannel> {
                watchCounts[it.channelId] ?: watchCounts["name:" + it.name.trim().lowercase()] ?: 0
            }.thenBy { it.name.lowercase() }
        )
        "NAME" -> channels.sortedBy { it.name.lowercase() }
        "OLDEST" -> channels.sortedWith(
            compareBy<SubscribedChannel> { channel ->
                newestUploadById[channel.channelId]
                    ?: newestUploadByName[channel.name.trim().lowercase()]
                    ?: Long.MIN_VALUE
            }.thenBy { it.name.lowercase() }
        )
        // Official keeps YouTube's source subscription order. Recent is
        // explicitly ranked by the newest upload found in the loaded feed.
        "OFFICIAL" -> channels
        "RECENT" -> channels.sortedWith(byRecent)
        else -> channels.sortedWith(byRecent)
    }
    // Fixed channels occupy absolute 1-based positions; the selected sort
    // fills all remaining slots.
    val ordered = MutableList<SubscribedChannel?>(channels.size) { null }
    val channelById = channels.associateBy { it.channelId }
    pinned.entries
        .mapNotNull { (id, position) -> channelById[id]?.let { it to position } }
        .sortedWith(compareBy<Pair<SubscribedChannel, Int>> { it.second }.thenBy { it.first.name.lowercase() })
        .forEach { (channel, requestedPosition) ->
            if (ordered.isNotEmpty()) {
                val target = (requestedPosition - 1).coerceIn(0, ordered.lastIndex)
                var slot = target
                while (slot < ordered.size && ordered[slot] != null) slot++
                if (slot >= ordered.size) {
                    slot = target
                    while (slot >= 0 && ordered[slot] != null) slot--
                }
                if (slot >= 0) ordered[slot] = channel
            }
        }
    val fixedIds = pinned.keys
    val remaining = sortedAll.filter { it.channelId !in fixedIds }.iterator()
    ordered.indices.forEach { index -> if (ordered[index] == null && remaining.hasNext()) ordered[index] = remaining.next() }
    return ordered.filterNotNull()
}

/** Everybody keeps one shape, so a face is known by its outline as well. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun personShape(key: String): Shape = when (Math.floorMod(key.hashCode(), 8)) {
    0 -> MaterialShapes.Cookie9Sided
    1 -> MaterialShapes.Clover4Leaf
    2 -> MaterialShapes.Cookie6Sided
    3 -> MaterialShapes.Arch
    4 -> MaterialShapes.Sunny
    5 -> MaterialShapes.Gem
    6 -> MaterialShapes.Cookie12Sided
    else -> MaterialShapes.Slanted
}.toShape()

@Composable
internal fun PersonFace(
    name: String,
    avatarUrl: String?,
    shapeKey: String,
    size: Dp,
    modifier: Modifier = Modifier,
    ring: Boolean = false,
) {
    val shape = personShape(shapeKey)
    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = if (ring) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            // The letter stands until the picture is in, and stays without one.
            Text(
                text = name.trim().take(1).uppercase(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            if (avatarUrl != null) {
                AsyncImage(
                    model = com.ivor.ivormusic.data.googleImageAtSize(avatarUrl, 256),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

/** Dresses [content] in one person's own colours, when album colours are on. */
@Composable
internal fun PersonColours(avatarUrl: String?, enabled: Boolean, content: @Composable () -> Unit) {
    val scheme = rememberArtworkColorScheme(enabled, avatarUrl, MaterialTheme.colorScheme)
    val readable = remember(scheme) {
        scheme.copy(primaryContainer = scheme.primaryContainer.readableUnder(scheme.onPrimaryContainer))
    }
    MaterialTheme(colorScheme = readable, content = content)
}

/** This colour moved away from [ink] until text in that ink reads easily on it. */
private fun Color.readableUnder(ink: Color): Color {
    val away = if (ink.luminance() > 0.5f) Color.Black else Color.White
    var card = this
    repeat(12) {
        val light = maxOf(card.luminance(), ink.luminance()) + 0.05f
        val dark = minOf(card.luminance(), ink.luminance()) + 0.05f
        if (light / dark >= READABLE_CONTRAST) return card
        card = lerp(card, away, 0.12f)
    }
    return card
}

/** The stricter of the two accessibility levels for body text. */
private const val READABLE_CONTRAST = 7f

/** The page's one headline: what happened, in words, and who did it. */
@Composable
internal fun SubscriptionsHeadline(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    /** Checking for the first time: a small indicator stands beside the words. */
    checking: Boolean = false,
    progress: Pair<Int, Int>? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            )
            if (checking) LoadingIndicator(Modifier.size(40.dp))
        }
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (progress != null && progress.second > 0) {
            Spacer(Modifier.height(12.dp))
            LinearWavyProgressIndicator(
                progress = { progress.first.toFloat() / progress.second },
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            )
        }
    }
}

/** True once [waiting] has gone on long enough that saying nothing would be worrying. */
@Composable
internal fun rememberTakingLong(waiting: Boolean): Boolean {
    var long by remember(waiting) { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        if (waiting) {
            delay(TAKING_LONG_MS)
            long = true
        }
    }
    return long
}

private const val TAKING_LONG_MS = 8_000L

/** Who the new videos are from, the way somebody would say it. */
@Composable
internal fun newFromText(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> stringResource(R.string.subs_from_one, names[0])
    2 -> stringResource(R.string.subs_from_two, names[0], names[1])
    else -> pluralStringResource(R.plurals.subs_from_many, names.size - 2, names[0], names[1], names.size - 2)
}

/**
 * The people followed, all one size: a badge says who has something new. Bigger
 * faces for those made the row jagged, and most of them have something. A tap
 * shows one person's videos on this page and another tap goes back to everyone.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PeopleRow(
    channels: List<SubscribedChannel>,
    newCount: (SubscribedChannel) -> Int,
    selectedId: String?,
    onSelect: (SubscribedChannel) -> Unit,
    onLongPress: ((SubscribedChannel) -> Unit)?,
    onSeeAll: () -> Unit,
    /** Faces spring in the first time only, not on every way back. */
    arrive: Boolean,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.subs_your_people),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            // Drawn low so the heading sits close to the faces; a tap just
            // outside it still counts.
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 0.dp
            ) {
                TextButton(
                    onClick = onSeeAll,
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) { Text(stringResource(R.string.action_see_all)) }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            itemsIndexed(channels, key = { _, it -> it.channelId }) { index, channel ->
                val count = newCount(channel)
                val selected = channel.channelId == selectedId
                val pop = remember { Animatable(if (arrive && index < 8) 0.5f else 1f) }
                LaunchedEffect(Unit) {
                    if (pop.value < 1f) {
                        delay(index * 45L)
                        pop.animateTo(1f, spring(0.45f, Spring.StiffnessMediumLow))
                    }
                }
                val newText = if (count > 0) pluralStringResource(R.plurals.subs_n_new, count, count) else null
                val spoken = listOfNotNull(channel.name, newText).joinToString(", ")
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .combinedClickable(
                            onClick = { onSelect(channel) },
                            onLongClick = onLongPress?.let { press -> { press(channel) } },
                        )
                        .semantics(mergeDescendants = true) {
                            contentDescription = spoken
                            this.selected = selected
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .width(FACE_SIZE)
                        .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                ) {
                    Box(contentAlignment = Alignment.BottomCenter) {
                        PersonFace(channel.name, channel.avatarUrl, channel.channelId, FACE_SIZE, ring = selected)
                        if (newText != null) {
                            Surface(
                                modifier = Modifier.offset(y = 6.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.background),
                            ) {
                                Text(
                                    text = newText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected || count > 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val FACE_SIZE = 76.dp

/** [PeopleRow] before anybody has arrived: the same title and the same height. */
@Composable
internal fun PeopleRowLoading() {
    val alpha = com.ivor.ivormusic.ui.components.rememberSkeletonAlpha()
    Column {
        Box(Modifier.height(32.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                text = stringResource(R.string.subs_your_people),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState(), enabled = false)
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(8) {
                Box(
                    Modifier
                        .padding(bottom = 24.dp)
                        .size(FACE_SIZE)
                        .graphicsLayer { this.alpha = alpha }
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                )
            }
        }
    }
}

/** One person, once their face is tapped: who this is, their channel, and the way back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonStage(
    channel: SubscribedChannel,
    onOpenChannel: (() -> Unit)?,
    onEveryone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PersonFace(channel.name, channel.avatarUrl, channel.channelId, 96.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                channel.subscriberCountText?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenChannel != null) {
                        Button(
                            onClick = onOpenChannel,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                contentColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        ) { Text(stringResource(R.string.subs_open_channel)) }
                    }
                    OutlinedButton(
                        onClick = onEveryone,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onPrimaryContainer),
                    ) { Text(stringResource(R.string.subs_show_everyone)) }
                }
            }
        }
    }
}

/**
 * What one person has put out since the last visit: the newest one big, the
 * rest in a strip under it, all in that person's colours.
 */
@Composable
internal fun PersonCard(
    uploads: PersonUploads,
    avatarUrl: String?,
    onVideoClick: (VideoItem) -> Unit,
    onVideoLongPress: (VideoItem) -> Unit,
    onOpenChannel: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val first = uploads.videos.first()
    val rest = uploads.videos.drop(1).take(MAX_STRIP)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .then(if (onOpenChannel != null) Modifier.clickable(onClick = onOpenChannel) else Modifier)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PersonFace(first.channelName, avatarUrl, uploads.key, 52.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = first.channelName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.subs_new_videos, uploads.videos.size, uploads.videos.size
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (onOpenChannel != null) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
            Spacer(Modifier.height(6.dp))
            VideoTile(
                video = first,
                big = true,
                onClick = { onVideoClick(first) },
                onLongClick = { onVideoLongPress(first) },
                modifier = Modifier.padding(horizontal = 10.dp).fillMaxWidth(),
            )
            if (rest.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                // Not a lazy row: cards side by side on a wide window measure
                // each other's height, which a lazy one cannot answer.
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rest.forEach { video ->
                        VideoTile(
                            video = video,
                            big = false,
                            onClick = { onVideoClick(video) },
                            onLongClick = { onVideoLongPress(video) },
                            modifier = Modifier.width(if (rest.size == 1) 232.dp else 188.dp),
                        )
                    }
                }
            }
        }
    }
}

private const val MAX_STRIP = 12

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoTile(
    video: VideoItem,
    big: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(if (big) 26.dp else 22.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(if (big) 26.dp else 22.dp))
        ) {
            VideoThumbnail(video = video, modifier = Modifier.fillMaxSize())
            NowPlayingMark(video.videoId, Modifier.fillMaxSize(), barSize = if (big) 36.dp else 24.dp, video = true)
            VideoThumbnailBadge(video, Modifier.align(Alignment.BottomEnd).padding(8.dp))
        }
        Text(
            text = video.title,
            style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
        )
        val facts = listOfNotNull(video.uploadedDate, video.viewCount.takeIf { big }).filter { it.isNotBlank() }
        if (facts.isNotEmpty()) {
            Text(
                text = facts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp),
            )
        }
    }
}

/** The end of what is new. There is one, and it says so. */
@Composable
internal fun CaughtUpCard(hasOlder: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            KodaCat(CatMood.Sleeping)
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.subs_thats_everyone),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(if (hasOlder) R.string.subs_thats_everyone_older else R.string.subs_thats_everyone_sub),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Why there may be nothing new, over videos that are still there to watch. */
@Composable
internal fun SubscriptionsNotice(text: String, offline: Boolean, onRetry: (() -> Unit)?) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (offline) Icons.Rounded.WifiOff else Icons.Rounded.CloudOff, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            if (onRetry != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.action_try_again)) }
        }
    }
}

/** A page with nothing on it: what happened, whether it matters, and one thing to do. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionsMessage(
    mood: CatMood,
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    action: Pair<String, () -> Unit>? = null,
    secondAction: Pair<String, () -> Unit>? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
    ) {
        KodaCat(mood)
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
        if (action != null || secondAction != null) {
            Spacer(Modifier.height(20.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                action?.let { (label, onClick) -> Button(onClick = onClick) { Text(label) } }
                secondAction?.let { (label, onClick) -> FilledTonalButton(onClick = onClick) { Text(label) } }
            }
        }
    }
}

/** Over the short rows of everybody who did not get a card, with a way to be done with them all. */
@Composable
internal fun EveryoneElseHeading(videoCount: Int, onSeen: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.subs_everyone_else),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = pluralStringResource(R.plurals.subs_new_videos, videoCount, videoCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onSeen != null) {
            FilledTonalButton(onClick = onSeen) { Text(stringResource(R.string.subs_mark_seen)) }
        }
    }
}

/** "Yesterday", "This week": where a stretch of older videos starts. */
@Composable
internal fun OlderHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp).semantics { heading() },
    )
}
