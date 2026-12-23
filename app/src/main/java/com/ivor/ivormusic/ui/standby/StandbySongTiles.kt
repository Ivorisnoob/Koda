package com.ivor.ivormusic.ui.standby

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.LyricsResult
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.ui.components.SongArtwork
import com.ivor.ivormusic.ui.player.PlayerViewModel
import com.ivor.ivormusic.ui.player.SyncedLyricsView
import com.ivor.ivormusic.util.rememberKodaHaptics

// ---------------------------------------------------------------------------
// Now playing
// ---------------------------------------------------------------------------

/**
 * The song as a small player: cover and title over the progress, and the
 * controls as a row of blocks across the foot of the card, big enough to hit
 * without looking.
 */
@Composable
internal fun NowPlayingTile(viewModel: PlayerViewModel, state: StandbyState) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val controls = (maxHeight * 0.26f).coerceIn(56.dp, 96.dp)
        val head = maxHeight - controls - PROGRESS_ROOM.dp - 14.dp
        val upright = head > maxWidth * 0.72f
        val cover = minOf(head, maxWidth * 0.46f)
        val roomForLike = head >= 128.dp
        Column(Modifier.fillMaxSize()) {
            if (upright) {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    StandbyCover(state.song, state.direction, Modifier.weight(1f), lifted = false)
                    Spacer(Modifier.height(14.dp))
                    SongLines(state.song, TextAlign.Center, titleLines = 1)
                }
            } else {
                Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    StandbyCover(state.song, state.direction, Modifier.size(cover), lifted = false)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        SongLines(state.song, TextAlign.Start, titleLines = 2)
                        if (roomForLike) {
                            Spacer(Modifier.height(4.dp))
                            LikeButton(viewModel)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            StandbyProgress(viewModel, onInteraction = {})
            Spacer(Modifier.height(6.dp))
            TileTransport(viewModel, state.isPaused, controls)
        }
    }
}

@Composable
private fun SongLines(song: Song, align: TextAlign, titleLines: Int) {
    val scheme = MaterialTheme.colorScheme
    Text(
        song.title,
        style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 1.15.em, letterSpacing = (-0.01).em),
        fontWeight = FontWeight.Bold,
        color = scheme.onSurface,
        maxLines = titleLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = Modifier.fillMaxWidth(),
    )
    if (song.artist.isNotBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
            song.artist,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LikeButton(viewModel: PlayerViewModel) {
    val liked by viewModel.isCurrentSongLiked.collectAsState()
    val haptics = rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    // Pulled out by its own padding, so the heart lines up with the words above.
    Box(Modifier.graphicsLayer { translationX = -10.dp.toPx() }) {
        GlyphButton(stringResource(R.string.cd_favorite), 48.dp, { haptics.toggle(!liked); viewModel.toggleCurrentSongLike() }) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = if (liked) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun TileTransport(viewModel: PlayerViewModel, paused: Boolean, height: Dp) {
    val haptics = rememberKodaHaptics()
    BlockTransport(
        paused = paused,
        height = height,
        onPrevious = { haptics.confirm(); viewModel.skipToPrevious() },
        onPlayPause = { haptics.toggle(paused); viewModel.togglePlayPause() },
        onNext = { haptics.confirm(); viewModel.skipToNext() },
    )
}

/**
 * Previous, play or pause, next: three blocks filling the width, play the
 * widest and the brightest. Shared by the Now playing tile and the player on
 * its side.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BlockTransport(
    paused: Boolean,
    height: Dp,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    buffering: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val quiet = scheme.onSurface.copy(alpha = 0.12f)
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TransportBlock(1f, height, height / 2, quiet, stringResource(R.string.cd_previous), onPrevious) {
            BlockIcon(Icons.Rounded.SkipPrevious, scheme.onSurface, height * 0.46f)
        }
        // A pill while paused, a squarer block while it plays, as the player's own button is.
        TransportBlock(
            1.5f, height, if (paused) height / 2 else height * 0.32f, scheme.primary,
            stringResource(if (paused) R.string.cd_play else R.string.cd_pause), onPlayPause,
        ) {
            if (buffering) {
                androidx.compose.material3.LoadingIndicator(Modifier.size(height * 0.56f), color = scheme.onPrimary)
            } else {
                AnimatedContent(
                    targetState = paused,
                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                    label = "blockPlayPause",
                ) { showPlay ->
                    BlockIcon(if (showPlay) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, scheme.onPrimary, height * 0.56f)
                }
            }
        }
        TransportBlock(1f, height, height / 2, quiet, stringResource(R.string.cd_next), onNext) {
            BlockIcon(Icons.Rounded.SkipNext, scheme.onSurface, height * 0.46f)
        }
    }
}

@Composable
private fun BlockIcon(icon: ImageVector, tint: Color, size: Dp) =
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))

/** One block: it widens a little under the finger and its neighbours give way. */
@Composable
private fun RowScope.TransportBlock(
    weight: Float,
    height: Dp,
    corner: Dp,
    container: Color,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val share by animateFloatAsState(
        weight * if (pressed) 1.18f else 1f,
        if (pressed) appleSpring(0.2f) else appleSpring(0.4f, 0.6f),
        label = "blockShare",
    )
    val round by androidx.compose.animation.core.animateDpAsState(
        if (pressed) height * 0.24f else corner, appleSpring(0.35f, 0.8f), label = "blockCorner",
    )
    Box(
        Modifier
            .weight(share.coerceAtLeast(0.1f))
            .fillMaxHeight()
            .clip(RoundedCornerShape(round.coerceAtLeast(0.dp)))
            .background(container)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---------------------------------------------------------------------------
// Lyrics
// ---------------------------------------------------------------------------

/** Whose words these are, then the words. A song without any gets its cover instead. */
@Composable
internal fun LyricsTile(viewModel: PlayerViewModel, state: StandbyState) {
    val lyrics by viewModel.lyricsResult.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val hasLyrics = (lyrics as? LyricsResult.Success)?.lines?.isNotEmpty() == true
    if (!hasLyrics) {
        // A bedside screen says nothing rather than "No lyrics".
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            StandbyCover(state.song, state.direction, Modifier.weight(1f), lifted = false)
            Spacer(Modifier.height(14.dp))
            SongLines(state.song, TextAlign.Center, titleLines = 1)
        }
        return
    }
    val position by viewModel.progress.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    Column(Modifier.fillMaxSize()) {
        SongRow(state.song, cover = 44.dp, corner = 12.dp)
        Spacer(Modifier.height(10.dp))
        SyncedLyricsView(
            lyricsResult = lyrics,
            currentPositionMs = position,
            isPlaying = isPlaying,
            onSeekTo = viewModel::seekTo,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            primaryColor = scheme.primary,
            onSurfaceColor = scheme.onSurface,
            onSurfaceVariantColor = scheme.onSurfaceVariant,
            horizontalGutter = 0.dp,
            anchorFraction = 0.4f,
            cascadeScroll = false,
            // Standby shows the words; a swipe over them still moves the stack.
            interactive = false,
        )
    }
}

// ---------------------------------------------------------------------------
// Up next
// ---------------------------------------------------------------------------

/** The next song large in a card of its own, and as many after it as the height holds, sharing it evenly. */
@Composable
internal fun UpNextTile(viewModel: PlayerViewModel) {
    val queue by viewModel.currentQueue.collectAsState()
    val currentId by viewModel.currentQueueItemId.collectAsState()
    val haptics = rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    val upcoming = remember(queue, currentId) {
        val at = queue.indexOfFirst { it.id == currentId }
        if (at < 0) emptyList() else queue.drop(at + 1)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hero = (maxHeight * 0.32f).coerceIn(72.dp, 124.dp)
        val after = ((maxHeight - hero - LABEL_ROOM.dp) / 56.dp).toInt().coerceIn(0, 5)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(LABEL_ROOM.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.standby_widget_up_next),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                if (upcoming.isNotEmpty()) {
                    Text(
                        upcoming.size.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            val next = upcoming.firstOrNull()
            if (next == null) {
                Text(
                    stringResource(R.string.standby_up_next_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                )
                return@Column
            }
            fun play(id: String) {
                haptics.confirm()
                viewModel.skipToQueueItem(id)
            }
            SongRow(
                next.song,
                cover = hero - 20.dp,
                corner = 16.dp,
                large = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hero)
                    .clip(RoundedCornerShape(26.dp))
                    .background(scheme.onSurface.copy(alpha = 0.1f))
                    .clickable { play(next.id) }
                    .padding(10.dp),
            )
            Spacer(Modifier.height(6.dp))
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceEvenly) {
                upcoming.drop(1).take(after).forEach { item ->
                    SongRow(
                        item.song,
                        cover = 44.dp,
                        corner = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { play(item.id) }
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SongRow(song: Song, cover: Dp, corner: Dp, modifier: Modifier = Modifier, large: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SongArtwork(
            song = song,
            contentDescription = null,
            modifier = Modifier.size(cover).clip(RoundedCornerShape(corner)),
        )
        Spacer(Modifier.width(if (large) 14.dp else 12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = if (large) MaterialTheme.typography.titleLarge.copy(lineHeight = 1.15.em) else MaterialTheme.typography.titleMedium,
                fontWeight = if (large) FontWeight.Bold else FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = if (large) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (song.artist.isNotBlank()) {
                Text(
                    song.artist,
                    style = if (large) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** What the progress bar and its two times take. */
private const val PROGRESS_ROOM = 50
private const val LABEL_ROOM = 38
