package com.ivor.ivormusic.ui.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.isUnknownArtist
import com.ivor.ivormusic.data.isUnknownTitle
import com.ivor.ivormusic.data.playerlayout.BlockShape
import com.ivor.ivormusic.data.playerlayout.ButtonLook
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutFont
import com.ivor.ivormusic.data.playerlayout.LayoutPhotos
import com.ivor.ivormusic.data.playerlayout.LayoutSticker
import com.ivor.ivormusic.data.playerlayout.LayoutText
import com.ivor.ivormusic.data.playerlayout.LayoutTextAlign
import com.ivor.ivormusic.data.playerlayout.SongWord
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.theme.MontserratFamily

/*
 * The pieces people bring to a custom player themselves. Each does nothing
 * when tapped until it is given a job, and then it is a button like any other.
 */

/** Makes a piece a button once it has a job. Without one it takes no touch at all. */
@Composable
internal fun Modifier.ownPieceTap(block: LayoutBlock, host: LayoutHost): Modifier {
    if (!host.interactive || block.action == LayoutAction.NONE) return this
    val label = block.action.label()
    val onClick = rememberLayoutCallback(host, block.action)
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "OwnPiecePress"
    )
    return this
        .graphicsLayer {
            scaleX = press
            scaleY = press
        }
        .clickable(interactionSource = touches, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }
}

/** A Material shape is square in the middle of its block; the rest follow the block. */
private fun Modifier.sizedFor(shape: BlockShape): Modifier =
    if (shape.isPolygon) aspectRatio(1f) else fillMaxSize()

/* ------------------------------------------------------------------ */
/* Text                                                                */
/* ------------------------------------------------------------------ */

@Composable
internal fun LayoutFont.style(): TextStyle {
    val base = MaterialTheme.typography.displaySmall.copy(letterSpacing = 0.em, lineHeight = 1.12.em)
    return when (this) {
        LayoutFont.BOLD -> base.copy(
            fontFamily = MontserratFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em
        )
        LayoutFont.CLEAN -> base.copy(fontWeight = FontWeight.Normal)
        LayoutFont.SERIF -> base.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        LayoutFont.TYPEWRITER -> base.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
        LayoutFont.HANDWRITTEN -> base.copy(fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold)
    }
}

/** The user's words, as large as their block has room for. */
@Composable
internal fun OwnTextBlock(block: LayoutBlock, host: LayoutHost, ink: LayoutInk) {
    val song by host.viewModel.currentSong.collectAsState()
    val current = song
    val title = if (current == null) stringResource(R.string.cpl_sample_title)
    else current.title.takeIf { !isUnknownTitle(it) } ?: stringResource(R.string.untitled_song)
    val artist = if (current == null) stringResource(R.string.cpl_sample_artist)
    else current.artist.takeIf { !isUnknownArtist(it) } ?: stringResource(R.string.unknown_artist)
    val album = if (current == null) stringResource(R.string.cpl_sample_album) else current.album.orEmpty()
    val words = remember(block.text, title, artist, album) {
        LayoutText.fill(block.text) {
            when (it) {
                SongWord.TITLE -> title
                SongWord.ARTIST -> artist
                SongWord.ALBUM -> album
            }
        }
    }
    val style = block.font.style()
    val textAlign = when (block.align) {
        LayoutTextAlign.START -> TextAlign.Start
        LayoutTextAlign.CENTER -> TextAlign.Center
        LayoutTextAlign.END -> TextAlign.End
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().ownPieceTap(block, host),
        contentAlignment = Alignment.Center
    ) {
        if (words.isEmpty()) return@BoxWithConstraints
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        // Read so the words are sized again when a downloaded face arrives.
        val face by LocalFontFamilyResolver.current.resolve(style.fontFamily, style.fontWeight ?: FontWeight.Normal)
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val size = remember(words, style, face, width, height, density) {
            largestThatFits(measurer, words, style, width, height, density)
        }
        Text(
            text = words,
            style = style.copy(fontSize = with(density) { size.toSp() }),
            color = roleColors(block.color, ink).role,
            textAlign = textAlign,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private const val MIN_TEXT_PX = 14f
private const val MAX_TEXT_PX = 900f

/**
 * The largest size, in pixels, at which [words] fit the block with no word cut
 * in two. The platform's own auto-size only asks whether the text overflows,
 * and a long word broken across lines does not.
 */
private fun largestThatFits(
    measurer: TextMeasurer,
    words: String,
    style: TextStyle,
    width: Int,
    height: Int,
    density: Density,
): Float {
    if (width <= 0 || height <= 0) return MIN_TEXT_PX
    fun at(px: Float) = style.copy(fontSize = with(density) { px.toSp() })
    val trial = 100f
    val widest = measurer.measure(words, at(trial)).multiParagraph.minIntrinsicWidth.coerceAtLeast(1f)
    var high = (trial * width / widest * 0.97f).coerceIn(MIN_TEXT_PX, MAX_TEXT_PX)
    fun fits(px: Float) =
        measurer.measure(words, at(px), constraints = Constraints(maxWidth = width)).size.height <= height
    if (fits(high)) return high
    var low = MIN_TEXT_PX
    repeat(9) {
        val middle = (low + high) / 2f
        if (fits(middle)) low = middle else high = middle
    }
    return low
}

/* ------------------------------------------------------------------ */
/* Photo, shape and sticker                                            */
/* ------------------------------------------------------------------ */

@Composable
internal fun OwnPhotoBlock(block: LayoutBlock, host: LayoutHost) {
    val scheme = MaterialTheme.colorScheme
    val photo = block.photo
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .sizedFor(block.shape)
                .ownPieceTap(block, host)
                .clip(block.shape.composeShape())
                // Nothing behind a cut-out: what is under it should show.
                .then(if (photo == null) Modifier.background(scheme.secondaryContainer) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (photo == null) {
                Icon(
                    Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxSize(0.4f)
                )
            } else {
                val context = LocalContext.current
                coil3.compose.AsyncImage(
                    model = remember(photo) { LayoutPhotos.file(context, photo) },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
internal fun OwnShapeBlock(block: LayoutBlock, host: LayoutHost, ink: LayoutInk) {
    val roles = roleColors(block.color, ink)
    val shape = block.shape.composeShape()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .sizedFor(block.shape)
                .ownPieceTap(block, host)
                .then(
                    when (block.look) {
                        ButtonLook.OUTLINED -> Modifier.border(4.dp, roles.role, shape)
                        ButtonLook.TONAL -> Modifier.clip(shape).background(roles.container)
                        ButtonLook.FILLED, ButtonLook.PLAIN -> Modifier.clip(shape).background(roles.role)
                    }
                )
        )
    }
}

@Composable
internal fun OwnStickerBlock(block: LayoutBlock, host: LayoutHost, ink: LayoutInk) {
    if (block.sticker.isCat) {
        val playing by host.viewModel.isPlaying.collectAsState()
        val moves = playing && host.interactive && !LocalPlayerMiniature.current && !rememberStillPreferred()
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().ownPieceTap(block, host),
            contentAlignment = Alignment.Center
        ) {
            KodaCat(
                mood = if (block.sticker == LayoutSticker.CAT_SLEEPING) CatMood.Sleeping else CatMood.Puzzled,
                height = min(maxHeight, maxWidth * CAT_HEIGHT_OVER_WIDTH),
                // With a job of its own the tap is the block's, not the cat's.
                live = moves && block.action == LayoutAction.NONE,
            )
        }
        return
    }
    val colors = stickerColors(roleColors(block.color, ink))
    Canvas(Modifier.fillMaxSize().ownPieceTap(block, host)) { drawSticker(block.sticker, colors) }
}

/** The cat's drawing is 248 by 200. */
private const val CAT_HEIGHT_OVER_WIDTH = 200f / 248f
