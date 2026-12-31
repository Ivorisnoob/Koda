package com.ivor.ivormusic.ui.friends

import android.content.Context
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudCore
import com.ivor.ivormusic.cloud.CloudLive
import com.ivor.ivormusic.cloud.FriendEvent
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.data.googleImageAtSize
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.components.PlayingBars
import com.ivor.ivormusic.ui.profile.rememberAvatarShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Friends' pictures, opened. They are small and few, and every list shows the same ones. */
private val pictures = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

@Composable
private fun rememberPicture(picture: String?): ImageBitmap? {
    if (picture == null) return null
    val opened by produceState(pictures.get(picture), picture) {
        if (value == null) value = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = CloudCore.unb64(picture)
                // Told its size before it is opened: a friend's picture is still someone else's data.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()?.also { pictures.put(picture, it) }
        }
    }
    return opened
}

/**
 * A person's picture, cut to one of Koda's avatar shapes: always the same one
 * for the same person ([seed], their account), so they are known at a glance
 * even without a picture, where their initial stands in. A Koda face is drawn
 * from its numbers instead, in the shape its owner gave it.
 *
 * [listening] turns a ring of the shape around it while they are playing
 * something, drawn without recomposing.
 */
@Composable
fun FriendPicture(
    picture: String?,
    name: String,
    seed: String,
    size: Dp,
    modifier: Modifier = Modifier,
    listening: Boolean = false,
) {
    val hash = remember(seed) { seed.hashCode() and 0x7fffffff }
    val face = remember(picture) { com.ivor.ivormusic.cloud.CloudCard.faceIn(picture) }
    val shape = rememberAvatarShape(face?.shape ?: hash)
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (hash % 3) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val image = rememberPicture(picture.takeIf { face == null })
    // Beside their name everywhere it is shown; said twice it would only be noise.
    Box(modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (listening) ListeningRing(shape = shape, color = colors.primary, modifier = Modifier.fillMaxSize())
        val inset = if (listening) size * 0.075f else 0.dp
        if (face != null) com.ivor.ivormusic.ui.profile.KodaAvatarView(face, Modifier.fillMaxSize().padding(inset))
        else Box(
            Modifier.fillMaxSize().padding(inset).clip(shape).background(container),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                val initial = name.trim().trimStart('@').take(1).uppercase()
                if (initial.isEmpty()) {
                    Icon(Icons.Rounded.Person, null, Modifier.size(size * 0.5f), tint = content)
                } else {
                    // Sized to the picture, not to the reader's text size: it is a picture.
                    val fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.42f).toSp() }
                    Text(initial, color = content, fontWeight = FontWeight.Black, fontSize = fontSize, lineHeight = fontSize)
                }
            }
        }
    }
}

/** The shape itself, a little larger behind the picture, slowly turning and breathing. */
@Composable
private fun ListeningRing(shape: androidx.compose.ui.graphics.Shape, color: Color, modifier: Modifier = Modifier) {
    val turning = rememberInfiniteTransition(label = "listening")
    val turn by turning.animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "turn")
    val breath by turning.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1_400), RepeatMode.Reverse), label = "breath")
    Box(
        modifier.drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            rotate(turn) { drawOutline(outline, color, alpha = breath) }
        }
    )
}

/** Up to [max] pictures overlapping, and how many more there are. */
@Composable
fun PictureStack(people: List<Triple<String, String, String?>>, size: Dp, modifier: Modifier = Modifier, max: Int = 4) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(-size * 0.28f), verticalAlignment = Alignment.CenterVertically) {
        people.take(max).forEach { (id, name, picture) -> FriendPicture(picture, name, id, size) }
        if (people.size > max) {
            Text(
                "+${people.size - max}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = size * 0.4f),
            )
        }
    }
}

/** A song's, album's, playlist's, artist's or video's picture; a mark for its kind when it has none. */
@Composable
fun ItemArtwork(item: CloudLive.SendItem?, size: Dp, modifier: Modifier = Modifier, corner: Dp = size * 0.24f) {
    val shape = if (item?.kind == "artist") androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(corner)
    Box(
        modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(kindIcon(item?.kind), null, Modifier.size(size * 0.45f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (item?.artworkUrl != null) {
            val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
            AsyncImage(
                model = googleImageAtSize(item.artworkUrl, px) ?: item.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

fun kindIcon(kind: String?): ImageVector = when (kind) {
    "video" -> Icons.Rounded.SmartDisplay
    "album" -> Icons.Rounded.Album
    "playlist" -> Icons.AutoMirrored.Rounded.QueueMusic
    "artist" -> Icons.Rounded.Person
    else -> Icons.Rounded.MusicNote
}

/** "Song by Artist", or the title alone. */
@Composable
fun itemLine(item: CloudLive.SendItem): String =
    if (item.artist.isBlank()) item.title else stringResource(R.string.cloud_live_now_song, item.title, item.artist)

/** The server's clock, read again every second while [running], to run a friend's position forward with. */
@Composable
fun rememberServerNow(running: Boolean): State<Long> = produceState(CloudLive.serverMs(System.currentTimeMillis()), running) {
    // Asks the client, which may be busy with a loop: never on the main thread.
    value = withContext(Dispatchers.Default) { CloudLive.serverNow() }
    while (running) {
        delay(1_000)
        value = withContext(Dispatchers.Default) { CloudLive.serverNow() }
    }
}

/** Where a friend is in what they play, moving as they do. Nothing for a song whose length isn't known. */
@Composable
fun FriendProgress(now: FriendsState.Now, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val length = now.item?.durationMs ?: 0
    if (length <= 0) return
    val clock = rememberServerNow(now.isPlaying)
    LinearProgressIndicator(
        progress = { (now.positionAt(clock.value).toFloat() / length).coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
        color = color,
        trackColor = color.copy(alpha = 0.2f),
        drawStopIndicator = {},
    )
}

/** What a friend is on now, in one line with moving bars; for rows and cards. */
@Composable
fun ListeningLine(now: FriendsState.Now, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val item = now.item ?: return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PlayingBars(playing = now.isPlaying, color = color, modifier = Modifier.size(14.dp))
        Text(
            itemLine(item), style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** An empty place, with the cat for company and, where there is one, the way on. */
@Composable
fun FriendsEmpty(title: String, body: String, modifier: Modifier = Modifier, mood: CatMood = CatMood.Sleeping, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KodaCat(mood)
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp),
        )
        action?.let {
            Spacer(Modifier.size(4.dp))
            it()
        }
    }
}

/** A small count, for what waits. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Text(
        if (count > 99) "99+" else count.toString(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/** "5 minutes ago", in the phone's own words. */
fun timeAgo(ms: Long): String =
    if (ms <= 0) "" else DateUtils.getRelativeTimeSpanString(
        ms, System.currentTimeMillis().coerceAtLeast(ms), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

/** The name to show for an account: a friend's, a member's, or "Someone" for one not known here. */
fun FriendsState.nameOf(accountId: String?, context: Context, names: Map<String, String> = emptyMap()): String = when {
    accountId != null && accountId == me.accountId -> context.getString(R.string.friends_you)
    else -> friend(accountId)?.name?.takeIf { it.isNotBlank() }
        ?: names[accountId]?.takeIf { it.isNotBlank() }
        ?: room?.member(accountId)?.name?.takeIf { it.isNotBlank() }
        ?: context.getString(R.string.friends_someone)
}

/** What went wrong, in words. Codes this version doesn't know get the general sentence. */
fun failureText(context: Context, event: FriendEvent): String = context.getString(
    when (event.text("code")) {
        "username_taken" -> R.string.friends_error_username_taken
        "rate_limited" -> R.string.friends_error_rate_limited
        "not_found" -> when (event.text("action")) {
            "add_by_link" -> R.string.friends_error_bad_link
            "add_by_username" -> R.string.friends_error_nobody
            else -> R.string.friends_error_gone
        }
        "already_friends" -> R.string.friends_error_already
        "bad_link" -> R.string.friends_error_bad_link
        "other_server" -> R.string.friends_error_other_server
        "yourself" -> R.string.friends_error_yourself
        "unreadable" -> R.string.friends_error_unreadable
        "in_room" -> R.string.friends_error_in_room
        "not_hosting" -> R.string.friends_error_not_hosting
        "not_allowed" -> R.string.friends_error_not_allowed
        "not_owner" -> R.string.friends_error_not_owner
        "limit_reached" -> R.string.friends_error_limit
        else -> R.string.friends_error_general
    }
)

/** Something pressed: a button that pops a little under the finger. */
@Composable
fun Modifier.pressScale(pressed: Boolean): Modifier {
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.92f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
