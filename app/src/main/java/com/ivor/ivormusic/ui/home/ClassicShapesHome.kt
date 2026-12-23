package com.ivor.ivormusic.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlaylistDisplayItem
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.ui.components.NowPlayingMark
import com.ivor.ivormusic.ui.components.SkeletonBox
import com.ivor.ivormusic.ui.components.SkeletonTextLine
import com.ivor.ivormusic.ui.components.SongArtwork
import com.ivor.ivormusic.ui.components.nowPlayingTitleColor
import com.ivor.ivormusic.ui.festive.snowLedge
import kotlinx.coroutines.delay

/*
 * Classic Home, "Shapes": every cover is cut to one of Material's expressive
 * shapes, and each kind of thing keeps its own shape all the way down the page
 * - albums are arches, playlists leaves, artists the cookie their page draws
 * them in, songs whatever the collage or the speed dial hands them - so the
 * page is learned at a glance rather than read.
 *
 * Built to the design board "C - Shapes" (the Home redesign artifact), widened
 * for tablets: from CLASSIC_WIDE_HERO_MIN_WIDTH the mix's words and controls sit
 * beside the collage, the speed dial lays its nine out in one row, and every
 * shelf simply shows more of itself. Sizes are fixed in dp rather than scaled
 * with the window, so a cover on a tablet is the size a thumb expects.
 */

/* ------------------------------------------------------------------ */
/* Your Mix                                                            */
/* ------------------------------------------------------------------ */

/**
 * The heading's face: Roboto Flex at a firm 640, not a display weight. Twice
 * the title was set as a poster - Montserrat stretched half as wide again,
 * then Roboto Flex at 780 and 60sp over two lines - and both read as shouting
 * beside the collage. One line at headline size lets the shapes be the loud part.
 */
private val MixTitleFamily = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.googlefonts.Font(
        googleFont = com.ivor.ivormusic.ui.theme.RobotoFlexFont,
        fontProvider = com.ivor.ivormusic.ui.theme.provider,
        weight = FontWeight.SemiBold,
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight(640),
            androidx.compose.ui.text.font.FontVariation.width(100f),
        ),
    )
)

private val MIX_TITLE_STYLE = androidx.compose.ui.text.TextStyle(
    fontFamily = MixTitleFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 44.sp,
    lineHeight = 48.sp,
    letterSpacing = (-1).sp,
    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
)

/**
 * "Your Mix" on one line, never broken inside a word: it steps its size down
 * until it fits, so a long translation or a large font setting shrinks it.
 */
@Composable
private fun MixTitle() {
    androidx.compose.foundation.text.BasicText(
        text = stringResource(R.string.home_mix_title),
        style = MIX_TITLE_STYLE.copy(color = MaterialTheme.colorScheme.onBackground),
        maxLines = 1,
        softWrap = false,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
            minFontSize = 26.sp,
            maxFontSize = MIX_TITLE_STYLE.fontSize,
            stepSize = 2.sp,
        ),
    )
}

@Composable
private fun mixArtistLine(songs: List<Song>): String {
    val artists = remember(songs) {
        songs.asSequence()
            .map { it.artist }
            .filterNot { isUnknownArtist(it) }
            .distinct()
            .take(2)
            .toList()
    }
    return when (artists.size) {
        0 -> stringResource(R.string.unknown_artist)
        1 -> artists[0]
        else -> stringResource(R.string.artists_joined, artists[0], artists[1])
    }
}

/**
 * What the Your Mix section is and what it does: a "Made for you" label, the
 * title, who is in it, then Play and Spin side by side. Shared by both widths,
 * so a phone and a tablet cannot drift apart.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MixHeading(
    songs: List<Song>,
    isLoading: Boolean,
    skeletonAlpha: Float,
    onPlayClick: () -> Unit,
    onSpinClick: () -> Unit,
    week: WeekListening?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_mix_overline),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.6.sp,
            )
            Spacer(Modifier.height(2.dp))
            MixTitle()
            Spacer(Modifier.height(4.dp))
            if (isLoading) {
                SkeletonTextLine(width = 168.dp, height = 14.dp, modifier = Modifier.padding(vertical = 3.dp), alpha = skeletonAlpha)
            } else {
                Text(
                    text = mixArtistLine(songs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPlayClick,
                    enabled = songs.isNotEmpty(),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.height(52.dp),
                    contentPadding = ButtonDefaults.contentPaddingFor(52.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.cd_play), style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalButton(
                    onClick = onSpinClick,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.height(52.dp),
                    contentPadding = ButtonDefaults.contentPaddingFor(52.dp),
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.spin_action), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (week != null) {
            Spacer(Modifier.width(12.dp))
            WeekBadge(week)
        }
    }
}

/**
 * The last seven days of listening, in a slowly turning sunny shape on the end
 * side of the heading - the room the old square Play button left - and the way
 * into Recap from Classic Home, which had none. The same [WeekListening]
 * Spotlight's week card draws, so the two Homes never disagree on the number.
 *
 * Only the whole hours once past one: "6 h 12 m" does not fit a badge, and a
 * glance wants the size of the week, not the minute. "About" above the number
 * while any play in the total predates measured listening, as everywhere a
 * total is shown. The shape turns and the words stay upright; the turn is read
 * only in the layer, so it redraws and recomposes nothing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WeekBadge(week: WeekListening) {
    val openRecap = com.ivor.ivormusic.ui.recap.LocalRecapLauncher.current
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "weekBadge")
        .animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(WEEK_BADGE_TURN_MS, easing = androidx.compose.animation.core.LinearEasing)
            ),
            label = "weekBadgeTurn",
        )
    val minutes = (week.totalMs / 60_000L).toInt()
    val amount = if (minutes >= 60) {
        stringResource(R.string.home_week_hours_short, (minutes + 30) / 60)
    } else {
        stringResource(R.string.spotlight_week_minutes, minutes.coerceAtLeast(1))
    }
    val ink = MaterialTheme.colorScheme.onTertiaryContainer
    Box(
        Modifier
            .size(WEEK_BADGE_SIZE)
            .homeCardClickable(shape = CircleShape, onClick = { haptics.tick(); openRecap() }),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = turn.value }
                .clip(MaterialShapes.Sunny.toShape())
                .background(MaterialTheme.colorScheme.tertiaryContainer),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (week.approximate) {
                Text(
                    text = stringResource(R.string.home_week_about),
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    maxLines = 1,
                )
            }
            BasicTextFitted(
                text = amount,
                style = MIX_TITLE_STYLE.copy(fontSize = 28.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp, color = ink),
            )
            Text(
                text = stringResource(R.string.home_week_label),
                style = MaterialTheme.typography.labelSmall,
                color = ink,
                maxLines = 1,
            )
        }
    }
}

/** One line that shrinks to fit rather than wrapping: "12 h" and "45 m" are the same width as "6 h". */
@Composable
private fun BasicTextFitted(text: String, style: androidx.compose.ui.text.TextStyle) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
            minFontSize = 16.sp,
            maxFontSize = style.fontSize,
            stepSize = 1.sp,
        ),
        modifier = Modifier.widthIn(max = WEEK_BADGE_SIZE * 0.66f),
    )
}

private val WEEK_BADGE_SIZE = 100.dp

/** One full turn of the week badge: slow enough to notice only on a second look. */
private const val WEEK_BADGE_TURN_MS = 40_000

/** Your Mix on a phone: the heading; the collage follows as its own list item. */
@Composable
internal fun ShapesMixHero(
    songs: List<Song>,
    isLoading: Boolean,
    skeletonAlpha: Float,
    onPlayClick: () -> Unit,
    onSpinClick: () -> Unit,
    /** The week badge; null (nothing heard in seven days) leaves the space empty. */
    weekListening: WeekListening?,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp),
    ) {
        MixHeading(songs, isLoading, skeletonAlpha, onPlayClick, onSpinClick, weekListening)
    }
}

/**
 * Your Mix on a wide page: the heading and the next songs of the mix on the
 * start side, the collage beside them at the height the window can spare.
 */
@Composable
internal fun ShapesWideMixHero(
    songs: List<Song>,
    isLoading: Boolean,
    skeletonAlpha: Float,
    onPlayClick: () -> Unit,
    onSpinClick: () -> Unit,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
    maxCollageHeight: Dp,
    animateIntro: Boolean,
    onIntroPlayed: () -> Unit,
    weekListening: WeekListening?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(0.9f)) {
            MixHeading(songs, isLoading, skeletonAlpha, onPlayClick, onSpinClick, weekListening)
            // The collage carries the first five; the next few go here, the
            // room a phone does not have spent on the thing this section is.
            val upNext = songs.drop(COLLAGE_PIECES.size).take(4)
            if (!isLoading && upNext.isNotEmpty()) {
                Spacer(Modifier.height(28.dp))
                Text(
                    text = stringResource(R.string.home_mix_up_next),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                upNext.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { song ->
                            MixSongRow(
                                song = song,
                                onClick = { onSongClick(song) },
                                onLongClick = onSongLongPress?.let { press -> { press(song) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        ShapesCollage(
            songs = songs,
            isLoading = isLoading,
            skeletonAlpha = skeletonAlpha,
            onSongClick = onSongClick,
            onSongLongPress = onSongLongPress,
            maxHeight = maxCollageHeight,
            animateIntro = animateIntro,
            onIntroPlayed = onIntroPlayed,
            modifier = Modifier.weight(1.1f),
        )
    }
}

/* ------------------------------------------------------------------ */
/* The collage                                                         */
/* ------------------------------------------------------------------ */

private enum class PieceShape { Cookie, Circle, Pill, Sunny, Arch, Burst, Clover }

/** One cut-out on the collage, in the board's 390 by 340 coordinates. */
private class Piece(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val shape: PieceShape,
    val rotation: Float = 0f,
)

private const val COLLAGE_W = 390f
private const val COLLAGE_H = 340f

/** The five covers, in the order they are dealt: the first song is the big cookie. */
private val COLLAGE_PIECES = listOf(
    Piece(84f, 28f, 220f, 220f, PieceShape.Cookie),
    Piece(16f, 6f, 96f, 96f, PieceShape.Circle),
    Piece(262f, 6f, 112f, 170f, PieceShape.Pill, rotation = 18f),
    Piece(24f, 200f, 120f, 120f, PieceShape.Sunny),
    Piece(272f, 216f, 96f, 96f, PieceShape.Arch),
)

/**
 * Two small shapes in the gaps, in the accent containers: what makes it a
 * composition rather than five pictures, and they arrive last.
 */
private val COLLAGE_ACCENTS = listOf(
    Piece(226f, 262f, 30f, 30f, PieceShape.Burst, rotation = 12f),
    Piece(160f, 280f, 20f, 20f, PieceShape.Clover),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PieceShape.toComposeShape(): Shape = when (this) {
    PieceShape.Cookie -> MaterialShapes.Cookie9Sided.toShape()
    PieceShape.Circle -> CircleShape
    PieceShape.Pill -> RoundedCornerShape(50)
    PieceShape.Sunny -> MaterialShapes.Sunny.toShape()
    PieceShape.Arch -> MaterialShapes.Arch.toShape()
    PieceShape.Burst -> MaterialShapes.SoftBurst.toShape()
    PieceShape.Clover -> MaterialShapes.Clover4Leaf.toShape()
}

/**
 * A spring from 0 to 1 that starts after [index] beats, or sits at 1 when
 * [animate] is off. Scale overshoots past 1 on the way, which is the bounce.
 */
@Composable
private fun rememberEntrance(index: Int, animate: Boolean): Animatable<Float, AnimationVector1D> {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value >= 1f) return@LaunchedEffect
        delay(ENTRANCE_BEAT_MS * index)
        progress.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
    }
    return progress
}

private const val ENTRANCE_BEAT_MS = 70L

/**
 * The mix's first five songs as cut-outs: a cookie, a circle, a tilted pill, a
 * sunny disc and an arch. Each plays its song on a tap and opens its options on
 * a long press. Drawn at the board's proportions and scaled to the width it is
 * given, never past [maxHeight] and never larger than a third again.
 *
 * The first time it appears the pieces spring in one after another and settle
 * out of a small turn; after that ([animateIntro] off) they are simply there,
 * so scrolling back up does not replay it.
 */
@Composable
internal fun ShapesCollage(
    songs: List<Song>,
    isLoading: Boolean,
    skeletonAlpha: Float,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
    maxHeight: Dp,
    animateIntro: Boolean,
    onIntroPlayed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth.value / COLLAGE_W, maxHeight.value / COLLAGE_H, MAX_COLLAGE_SCALE)
            .coerceAtLeast(MIN_COLLAGE_SCALE)
        Box(Modifier.requiredSize((COLLAGE_W * scale).dp, (COLLAGE_H * scale).dp)) {
            if (isLoading) {
                COLLAGE_PIECES.forEach { piece ->
                    SkeletonBox(
                        modifier = Modifier
                            .offset((piece.x * scale).dp, (piece.y * scale).dp)
                            .size((piece.w * scale).dp, (piece.h * scale).dp)
                            .graphicsLayer { rotationZ = piece.rotation },
                        shape = piece.shape.toComposeShape(),
                        alpha = skeletonAlpha,
                    )
                }
                return@Box
            }
            if (songs.isEmpty()) return@Box
            LaunchedEffect(Unit) { onIntroPlayed() }
            // One slow turn shared by every name ring, read only when drawing,
            // so the circling redraws the rings and recomposes nothing.
            val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "collageNames")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        androidx.compose.animation.core.tween(NAME_RING_TURN_MS, easing = androidx.compose.animation.core.LinearEasing)
                    ),
                    label = "collageNamesTurn",
                )
            val names = com.ivor.ivormusic.ui.components.rememberHomeTopBarOptions().mixNames
            COLLAGE_PIECES.zip(songs).forEachIndexed { index, (piece, song) ->
                // Neighbours turn opposite ways, like gears.
                val phase: () -> Float = if (index % 2 == 0) {
                    { turn.value }
                } else {
                    { 1f - turn.value }
                }
                CollageCover(piece, song, scale, rememberEntrance(index, animateIntro), phase.takeIf { names }, onSongClick, onSongLongPress)
            }
            COLLAGE_ACCENTS.forEachIndexed { index, piece ->
                val entrance = rememberEntrance(COLLAGE_PIECES.size + index, animateIntro)
                Box(
                    Modifier
                        .offset((piece.x * scale).dp, (piece.y * scale).dp)
                        .size((piece.w * scale).dp, (piece.h * scale).dp)
                        .graphicsLayer {
                            val v = entrance.value
                            scaleX = v
                            scaleY = v
                            alpha = v.coerceIn(0f, 1f)
                            rotationZ = piece.rotation + (1f - v) * 90f
                        }
                        .clip(piece.shape.toComposeShape())
                        .background(
                            if (index == 0) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer
                        )
                )
            }
        }
    }
}

private const val MAX_COLLAGE_SCALE = 1.35f
private const val MIN_COLLAGE_SCALE = 0.6f

@Composable
private fun CollageCover(
    piece: Piece,
    song: Song,
    scale: Float,
    entrance: Animatable<Float, AnimationVector1D>,
    /** Null leaves the cover bare. */
    ringPhase: (() -> Float)?,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
) {
    val shape = piece.shape.toComposeShape()
    val title = song.title.takeIf { !isUnknownTitle(it) } ?: stringResource(R.string.untitled_song)
    val ringText = song.artist.takeIf { !isUnknownArtist(it) }?.let { "$title  ·  $it" } ?: title
    val band = MaterialTheme.colorScheme.scrim.copy(alpha = 0.38f)
    Box(
        modifier = Modifier
            .offset((piece.x * scale).dp, (piece.y * scale).dp)
            .size((piece.w * scale).dp, (piece.h * scale).dp)
            .graphicsLayer {
                val v = entrance.value
                val s = 0.55f + 0.45f * v
                scaleX = s
                scaleY = s
                alpha = v.coerceIn(0f, 1f)
                rotationZ = piece.rotation - (1f - v) * 14f
            }
            .homeCardClickable(
                shape = shape,
                onClick = { onSongClick(song) },
                onLongClick = onSongLongPress?.let { press -> { press(song) } },
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(ringPhase?.let { Modifier.nameRing(ringText, shape, band, it) } ?: Modifier),
    ) {
        SongArtwork(song = song, contentDescription = song.title, modifier = Modifier.fillMaxSize())
        NowPlayingMark(song.id, Modifier.fillMaxSize(), barSize = (piece.w * scale * 0.22f).dp)
    }
}

/** One full turn of a collage name ring. Slow: it is read, not watched. */
private const val NAME_RING_TURN_MS = 28_000

/**
 * The song's name running round the inside of its cut-out, on a band of scrim
 * so it reads over any cover, and turning with [phase] (0 to 1 is one lap).
 *
 * The outline is walked into evenly spaced points, made clockwise if the shape
 * was drawn the other way (so the letters stand upright at the top and face
 * out), and pulled in from the edge by a text height; the text is then laid
 * along it as often as it fits, spaced evenly so a lap joins up seamlessly.
 * The phase is read only in the draw, so the turning never recomposes.
 *
 * White on scrim, as ThumbnailBadge does for the same reason: it sits on a
 * photograph, so it must not change with the theme.
 */
private fun Modifier.nameRing(
    text: String,
    shape: Shape,
    band: androidx.compose.ui.graphics.Color,
    phase: () -> Float,
): Modifier = drawWithCache {
    val textSize = (size.minDimension * 0.058f).coerceIn(9.sp.toPx(), 13.sp.toPx())
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.textSize = textSize
        color = android.graphics.Color.WHITE
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        letterSpacing = 0.06f
    }
    val bandPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = textSize * 1.75f
        color = band.toArgb()
    }
    val outline = shape.createOutline(size, layoutDirection, this)
    // The letters sit on the path and rise outward from it, so the path runs a
    // text height in from the edge and the band is centred on the letters.
    // The text goes on a path that runs round twice: a copy that starts late in
    // the first lap carries on into the second. Drawn on one lap, the letters
    // past its end were piled up at the start point as a white blob [scar].
    val textPath = ringPath(outline, size, inset = textSize * 1.35f, laps = 2)
    val bandPath = ringPath(outline, size, inset = textSize * 1.0f)
    val length = android.graphics.PathMeasure(ringPath(outline, size, inset = textSize * 1.35f), true).length
    val unit = if (length <= 0f) "" else android.text.TextUtils.ellipsize(
        "$text     ", android.text.TextPaint(paint), length * 0.96f, android.text.TextUtils.TruncateAt.END,
    ).toString()
    val copies = if (unit.isEmpty()) 0 else (length / paint.measureText(unit)).toInt().coerceAtLeast(1)
    val spacing = if (copies == 0) 0f else length / copies
    onDrawWithContent {
        drawContent()
        if (copies == 0) return@onDrawWithContent
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.drawPath(bandPath, bandPaint)
            val shift = phase() * length
            for (i in 0 until copies) {
                val offset = (i * spacing + shift) % length
                native.drawTextOnPath(unit, textPath, offset, 0f, paint)
            }
        }
    }
}

/**
 * [outline]'s edge, pulled [inset] in towards the middle and running clockwise
 * on screen, as an even polyline. Each axis is pulled in on its own, so a tall
 * pill gets the same margin along its sides as at its ends.
 */
private fun ringPath(
    outline: androidx.compose.ui.graphics.Outline,
    size: androidx.compose.ui.geometry.Size,
    inset: Float,
    /** Times round; more than one is left open, a closed path being one lap. */
    laps: Int = 1,
): android.graphics.Path {
    val source = when (outline) {
        is androidx.compose.ui.graphics.Outline.Generic -> outline.path
        is androidx.compose.ui.graphics.Outline.Rounded -> androidx.compose.ui.graphics.Path().apply { addRoundRect(outline.roundRect) }
        is androidx.compose.ui.graphics.Outline.Rectangle -> androidx.compose.ui.graphics.Path().apply { addRect(outline.rect) }
    }
    val measure = android.graphics.PathMeasure(source.asAndroidPath(), true)
    val total = measure.length
    val out = android.graphics.Path()
    if (total <= 0f || size.width <= 2 * inset || size.height <= 2 * inset) return out
    val count = RING_POINTS
    val xs = FloatArray(count)
    val ys = FloatArray(count)
    val pos = FloatArray(2)
    for (i in 0 until count) {
        measure.getPosTan(total * i / count, pos, null)
        xs[i] = pos[0]
        ys[i] = pos[1]
    }
    // Shoelace with y pointing down: positive is clockwise as seen.
    var area = 0f
    for (i in 0 until count) {
        val j = (i + 1) % count
        area += xs[i] * ys[j] - xs[j] * ys[i]
    }
    val cx = size.width / 2f
    val cy = size.height / 2f
    val sx = (size.width - 2 * inset) / size.width
    val sy = (size.height - 2 * inset) / size.height
    for (k in 0..count * laps) {
        val step = k % count
        val i = if (area >= 0f) step else count - 1 - step
        val x = cx + (xs[i] - cx) * sx
        val y = cy + (ys[i] - cy) * sy
        if (k == 0) out.moveTo(x, y) else out.lineTo(x, y)
    }
    if (laps == 1) out.close()
    return out
}

private const val RING_POINTS = 240

/* ------------------------------------------------------------------ */
/* Speed dial                                                          */
/* ------------------------------------------------------------------ */

/**
 * Three calm shapes laid as a Latin square - every row and every column has
 * one of each - so the dial has a pattern rather than nine competing outlines.
 * Only shapes that leave a small cover readable: the flower, clover and
 * many-sided cookies first tried here ate dark sleeves into blobs.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun speedDialShape(row: Int, column: Int): Shape = when ((row + column) % 3) {
    0 -> MaterialShapes.Circle
    1 -> MaterialShapes.Square
    else -> MaterialShapes.Sunny
}.toShape()

/** A cover on the speed dial: a dial, not a gallery. */
private val SPEED_DIAL_ART = 52.dp

/** The widest a speed dial column grows, so a title stays near its cover. */
private val SPEED_DIAL_COLUMN_MAX = 300.dp

/**
 * The most played songs, each one tap away: three tight rows of a small shaped
 * cover with its title and artist beside it, in columns of three that scroll
 * sideways. On a phone the next column peeks in at the edge, which says there
 * is more; on a wide page every column fits and nothing scrolls.
 *
 * Twice rebuilt as a grid of covers with the title underneath - first a third
 * of the width each, then 76dp on a card - and both read as loose, about
 * 450dp for nine songs. Rows put nine songs in about 200dp.
 */
@Composable
internal fun ShapesSpeedDial(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
    onShowAll: () -> Unit,
) {
    if (songs.size < SPEED_DIAL_MIN) return
    Column(Modifier.fillMaxWidth()) {
        HomeSectionHeader(title = stringResource(R.string.home_section_speed_dial), onShowAll = onShowAll)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columnWidth = ((maxWidth - 32.dp) * 0.84f).coerceAtMost(SPEED_DIAL_COLUMN_MAX)
            val columns = songs.chunked(3)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(columns.size, key = { "speed-dial-$it" }) { columnIndex ->
                    Column(
                        modifier = Modifier.width(columnWidth),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        columns[columnIndex].forEachIndexed { rowIndex, song ->
                            SpeedDialRow(
                                song = song,
                                shape = speedDialShape(rowIndex, columnIndex),
                                onSongClick = onSongClick,
                                onSongLongPress = onSongLongPress,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialRow(
    song: Song,
    shape: Shape,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .homeCardClickable(
                shape = RoundedCornerShape(18.dp),
                onClick = { onSongClick(song) },
                onLongClick = onSongLongPress?.let { press -> { press(song) } },
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(SPEED_DIAL_ART)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            SongArtwork(song = song, contentDescription = null, modifier = Modifier.fillMaxSize())
            NowPlayingMark(song.id, Modifier.fillMaxSize(), barSize = 20.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title.takeIf { !isUnknownTitle(it) } ?: stringResource(R.string.untitled_song),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = nowPlayingTitleColor(song.id, MaterialTheme.colorScheme.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isUnknownArtist(song.artist)) {
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Shelves                                                             */
/* ------------------------------------------------------------------ */

/** An album is an arch: a round top, the corners of a sleeve at the bottom. */
private val ALBUM_ART_SHAPE = RoundedCornerShape(
    topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 14, bottomStartPercent = 14,
)

/** A playlist is a leaf. Mixes wear it mirrored, so the two shelves are told apart. */
private val PLAYLIST_ART_SHAPE = RoundedCornerShape(topStart = 70.dp, topEnd = 20.dp, bottomEnd = 70.dp, bottomStart = 20.dp)
private val MIX_ART_SHAPE = RoundedCornerShape(topStart = 20.dp, topEnd = 70.dp, bottomEnd = 20.dp, bottomStart = 70.dp)

private val ALBUM_CARD_WIDTH = 176.dp
private val ALBUM_ART_HEIGHT = 200.dp
private val PLAYLIST_ART_SIZE = 140.dp
private val ARTIST_ART_SIZE = 104.dp

/** A picture for a non-song cover, sharp copy over the small one; see SpotlightHomeContent. */
@Composable
private fun ShelfImage(url: String?, sizePx: Int, emptyIcon: androidx.compose.ui.graphics.vector.ImageVector) {
    com.ivor.ivormusic.ui.components.VideoThumbnail(
        thumbnailUrl = url,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        highResThumbnailUrl = com.ivor.ivormusic.data.googleImageAtSize(url, sizePx),
        indicatorSize = 24.dp,
        emptyIcon = emptyIcon,
        placeholderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
}

@Composable
internal fun ShapesRecentAlbums(
    albums: List<RecentAlbum>,
    onAlbumClick: (RecentAlbum) -> Unit,
    onAlbumHold: (RecentAlbum) -> Unit,
    onShowAll: (() -> Unit)?,
) {
    if (albums.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        HomeSectionHeader(title = stringResource(R.string.home_section_recent_albums), onShowAll = onShowAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { "album_${it.albumId ?: (it.title + "\u0000" + it.artist)}" }) { album ->
                Column(
                    Modifier
                        .width(ALBUM_CARD_WIDTH)
                        .homeCardClickable(
                            shape = RoundedCornerShape(
                                topStart = ALBUM_CARD_WIDTH / 2, topEnd = ALBUM_CARD_WIDTH / 2,
                                bottomEnd = 28.dp, bottomStart = 28.dp,
                            ),
                            onClick = { onAlbumClick(album) },
                            onLongClick = { onAlbumHold(album) },
                        )
                        .padding(bottom = CAPTION_BOTTOM_INSET),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(ALBUM_ART_HEIGHT)
                            .snowLedge(ALBUM_ART_SHAPE)
                            .clip(ALBUM_ART_SHAPE)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        ShelfImage(album.artwork, 600, Icons.Rounded.Album)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET),
                    )
                    if (album.artist.isNotBlank()) {
                        Text(
                            text = album.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Your playlists (leaves, led by Liked songs) or YouTube Music's mixes
 * ([mixes]: the leaf mirrored, no Liked tile).
 */
@Composable
internal fun ShapesPlaylistShelf(
    title: String,
    playlists: List<PlaylistDisplayItem>,
    onPlaylistClick: (PlaylistDisplayItem) -> Unit,
    onHold: (HeldCollection) -> Unit,
    onShowAll: (() -> Unit)?,
    likedCount: Int = 0,
    onLikedClick: () -> Unit = {},
    mixes: Boolean = false,
) {
    // distinctBy: a LazyRow key seen twice throws, and three sources merge here.
    val shown = remember(playlists) { playlists.distinctBy { it.id }.take(20) }
    if (shown.isEmpty() && likedCount <= 0) return
    val likedName = stringResource(R.string.liked_songs)
    val artShape = if (mixes) MIX_ART_SHAPE else PLAYLIST_ART_SHAPE
    Column(Modifier.fillMaxWidth()) {
        HomeSectionHeader(title = title, onShowAll = onShowAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (likedCount > 0) item(key = "liked") {
                ShelfCard(
                    title = stringResource(R.string.shortcut_liked_songs),
                    subtitle = pluralStringResource(R.plurals.n_songs, likedCount, likedCount),
                    onClick = onLikedClick,
                    onLongClick = { onHold(likedCollection(likedName, likedCount)) },
                ) {
                    Box(
                        Modifier
                            .size(PLAYLIST_ART_SIZE)
                            .snowLedge(artShape)
                            .clip(artShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        LikedBurst()
                    }
                }
            }
            items(shown, key = { "playlist_${it.id}" }) { playlist ->
                val subtitle = when {
                    playlist.itemCount >= 0 -> pluralStringResource(R.plurals.n_songs, playlist.itemCount, playlist.itemCount)
                    else -> playlist.uploaderName
                }
                ShelfCard(
                    title = playlist.name,
                    subtitle = subtitle,
                    onClick = { onPlaylistClick(playlist) },
                    onLongClick = { onHold(HeldCollection.Playlist(playlist)) },
                ) {
                    Box(
                        Modifier
                            .size(PLAYLIST_ART_SIZE)
                            .snowLedge(artShape)
                            .clip(artShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        ShelfImage(playlist.thumbnailUrl, 512, Icons.AutoMirrored.Rounded.QueueMusic)
                    }
                }
            }
        }
    }
}

/** The heart on a soft burst in primary: Liked's mark everywhere on Classic. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LikedBurst() {
    Box(
        Modifier
            .size(72.dp)
            .clip(MaterialShapes.SoftBurst.toShape())
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
    }
}

/** Artwork with a title and a line under it, pressed as one card. */
@Composable
private fun ShelfCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    art: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(PLAYLIST_ART_SIZE)
            .homeCardClickable(HOME_CARD_SHAPE, onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = CAPTION_BOTTOM_INSET),
    ) {
        art()
        Spacer(Modifier.height(CAPTION_GAP))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET),
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET),
            )
        }
    }
}

/**
 * The artists played most lately, in the 9-sided cookie the artist page
 * draws them in, so the rail and the page read as the same person. The
 * initial stands in until a photo is known; never a stranger's face.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShapesArtists(
    artists: List<TopArtist>,
    photos: Map<String, String>,
    onArtistClick: (TopArtist) -> Unit,
    onArtistHold: (TopArtist) -> Unit,
    onShowAll: () -> Unit,
) {
    if (artists.isEmpty()) return
    val shape = MaterialShapes.Cookie9Sided.toShape()
    Column(Modifier.fillMaxWidth()) {
        HomeSectionHeader(title = stringResource(R.string.home_section_top_artists), onShowAll = onShowAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(artists, key = { "artist_${it.name.lowercase()}" }) { artist ->
                Column(
                    modifier = Modifier
                        .width(ARTIST_ART_SIZE + 16.dp)
                        .homeCardClickable(
                            HOME_CARD_SHAPE,
                            onClick = { onArtistClick(artist) },
                            onLongClick = { onArtistHold(artist) },
                        )
                        .padding(top = 8.dp, bottom = CAPTION_BOTTOM_INSET),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(ARTIST_ART_SIZE)
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = artist.name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        photos[artist.name]?.let { url ->
                            coil3.compose.AsyncImage(
                                model = url,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        }
                    }
                    Spacer(Modifier.height(CAPTION_GAP))
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET),
                    )
                    Text(
                        text = pluralStringResource(R.plurals.n_plays, artist.plays, artist.plays),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = CAPTION_SIDE_INSET),
                    )
                }
            }
        }
    }
}

/**
 * Songs as pills: a round cover and two lines in a tonal capsule. Jump back
 * in, and Ready offline when there is no connection ([title] set).
 */
@Composable
internal fun ShapesSongPills(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongPress: ((Song) -> Unit)?,
    onShowAll: (() -> Unit)?,
    title: String? = null,
    subtitle: String? = null,
) {
    if (songs.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        HomeSectionHeader(
            title = title ?: stringResource(R.string.home_section_jump_back_in),
            onShowAll = onShowAll,
            subtitle = subtitle,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(songs, key = { "pill_${it.id}" }) { song ->
                Row(
                    modifier = Modifier
                        .width(260.dp)
                        .heightIn(min = 72.dp)
                        .homeCardClickable(
                            shape = RoundedCornerShape(36.dp),
                            onClick = { onSongClick(song) },
                            onLongClick = onSongLongPress?.let { press -> { press(song) } },
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(start = 10.dp, end = 22.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        SongArtwork(song = song, contentDescription = null, modifier = Modifier.fillMaxSize())
                        NowPlayingMark(song.id, Modifier.fillMaxSize(), barSize = 22.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = song.title.takeIf { !isUnknownTitle(it) } ?: stringResource(R.string.untitled_song),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = nowPlayingTitleColor(song.id, MaterialTheme.colorScheme.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artist.takeIf { !isUnknownArtist(it) } ?: stringResource(R.string.unknown_artist),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
