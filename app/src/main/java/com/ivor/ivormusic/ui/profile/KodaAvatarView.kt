package com.ivor.ivormusic.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.ivor.ivormusic.data.KodaAvatar
import com.ivor.ivormusic.data.KodaAvatarColors
import com.ivor.ivormusic.data.KodaProfileCard
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.data.Profile
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.ui.player.EditorialPolygonShape

/**
 * Opens the account switcher from wherever a profile picture is drawn. Provided
 * by the Home shell, which owns the sheet; null where there is no shell, in
 * which case the long-press that calls it simply is not offered.
 */
val LocalOpenAccountSwitcher = staticCompositionLocalOf<(() -> Unit)?> { null }

/** The outline an avatar is cut to, by its stored index. Wraps, so an unknown index still draws. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberAvatarShape(index: Int): Shape = remember(index) {
    when (Math.floorMod(index, KodaAvatar.SHAPES)) {
        0 -> CircleShape
        1 -> EditorialPolygonShape(MaterialShapes.Cookie9Sided)
        2 -> EditorialPolygonShape(MaterialShapes.Flower)
        3 -> EditorialPolygonShape(MaterialShapes.Cookie6Sided)
        4 -> EditorialPolygonShape(MaterialShapes.Clover4Leaf)
        5 -> EditorialPolygonShape(MaterialShapes.Cookie12Sided)
        6 -> EditorialPolygonShape(MaterialShapes.SoftBurst)
        7 -> EditorialPolygonShape(MaterialShapes.Cookie4Sided)
        else -> EditorialPolygonShape(MaterialShapes.Sunny)
    }
}

/**
 * One of Koda's drawn avatars: a coloured shape with a face on it.
 *
 * Everything is drawn as a fraction of the avatar's own size, so the same
 * avatar is right at 28dp in a row and at 140dp on the profile screen. The
 * face sits in the middle half of the shape, clear of every outline's edge,
 * which is what lets the nine shapes share one face.
 *
 * Its colours are the avatar's own (see `KodaAvatarColors`), not the theme's.
 *
 * With a [life] it blinks and looks about; without one, as in the avatar
 * maker's options, it is a still picture.
 */
@Composable
fun KodaAvatarView(avatar: KodaAvatar, modifier: Modifier = Modifier, life: AvatarLife? = null) {
    val colors = KodaAvatarColors[Math.floorMod(avatar.color, KodaAvatarColors.size)]
    val fill = Color(colors.fill)
    val ink = Color(colors.ink)
    val blush = Color(colors.blush)
    val shape = rememberAvatarShape(avatar.shape)
    // The fill is the avatar's own and ignores the theme, so on a page of
    // nearly the same lightness it has no edge: a butter face on the White
    // palette's page, a night face on Black's. Only then does it get a hairline
    // in the theme's outline, which is what gives it a shape again.
    val page = MaterialTheme.colorScheme.background
    val needsEdge = remember(fill, page) { contrastRatio(fill, page) < AVATAR_EDGE_CONTRAST }
    val edge = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .drawBehind {
                drawBack(avatar, fill, ink, blush)
                when (life?.expression) {
                    AvatarExpression.Startled -> {
                        drawStartledEyes(ink, fill)
                        drawMouth(ROUND_MOUTH, ink, blush)
                    }
                    AvatarExpression.Dizzy -> drawDizzyFace(ink, turn = life.spell.value * 1080f)
                    else -> {
                        val gazeX = life?.gazeX?.value ?: 0f
                        val gazeY = life?.gazeY?.value ?: 0f
                        // The mouth follows the eyes part of the way, which
                        // reads as the head turning rather than the eyes sliding.
                        translate(unit(0.045f) * gazeX, unit(0.035f) * gazeY) {
                            drawEyes(avatar.eyes, ink, fill, lids = life?.lids?.value ?: 1f)
                        }
                        translate(unit(0.02f) * gazeX, unit(0.015f) * gazeY) {
                            drawMouth(avatar.mouth, ink, blush)
                        }
                    }
                }
                drawExtraFront(avatar.extra, ink, blush)
            }
            .then(if (needsEdge) Modifier.border(1.5.dp, edge, shape) else Modifier)
    )
}

private fun DrawScope.drawBack(avatar: KodaAvatar, fill: Color, ink: Color, blush: Color) {
    drawRect(fill)
    if (avatar.blush) drawBlush(blush)
    drawExtraBehind(avatar.extra, ink, blush)
}

/** The avatar at rest over the whole square, uncut: whoever shows the picture cuts it to a shape of their own. */
internal fun DrawScope.drawKodaFace(avatar: KodaAvatar) {
    val colors = KodaAvatarColors[Math.floorMod(avatar.color, KodaAvatarColors.size)]
    val fill = Color(colors.fill)
    val ink = Color(colors.ink)
    val blush = Color(colors.blush)
    drawBack(avatar, fill, ink, blush)
    drawEyes(avatar.eyes, ink, fill)
    drawMouth(avatar.mouth, ink, blush)
    drawExtraFront(avatar.extra, ink, blush)
}

/** WCAG contrast ratio between two colours, 1 (identical) to 21. */
private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (kotlin.math.max(la, lb) + 0.05f) / (kotlin.math.min(la, lb) + 0.05f)
}

/** Below this an avatar's fill and the page behind it read as one surface. */
private const val AVATAR_EDGE_CONTRAST = 1.5f

private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)
private fun DrawScope.unit(value: Float) = size.minDimension * value
private fun DrawScope.line(width: Float = 0.035f) =
    Stroke(width = unit(width), cap = StrokeCap.Round)

private const val EYE_Y = 0.45f
private const val EYE_LEFT = 0.37f
private const val EYE_RIGHT = 0.63f
private const val MOUTH_Y = 0.60f

private fun DrawScope.drawBlush(blush: Color) {
    drawCircle(blush.copy(alpha = 0.45f), radius = unit(0.065f), center = at(0.28f, 0.57f))
    drawCircle(blush.copy(alpha = 0.45f), radius = unit(0.065f), center = at(0.72f, 0.57f))
}

/** The mouth of [drawMouth] that is a small round "o". */
private const val ROUND_MOUTH = 4

/** Wide open, whatever eyes it usually has. */
private fun DrawScope.drawStartledEyes(ink: Color, fill: Color) {
    listOf(EYE_LEFT, EYE_RIGHT).forEach { x ->
        drawCircle(ink, radius = unit(0.075f), center = at(x, EYE_Y - 0.015f))
        drawCircle(fill, radius = unit(0.028f), center = at(x + 0.024f, EYE_Y - 0.042f))
    }
}

/** Spirals for eyes, turned by [turn] degrees, over a wobbly mouth. */
private fun DrawScope.drawDizzyFace(ink: Color, turn: Float) {
    val spiral = Path()
    val steps = 30
    for (i in 0..steps) {
        val along = i / steps.toFloat()
        val angle = along * 2.25f * 2f * kotlin.math.PI.toFloat()
        val reach = unit(0.085f) * along
        val x = kotlin.math.cos(angle) * reach
        val y = kotlin.math.sin(angle) * reach
        if (i == 0) spiral.moveTo(x, y) else spiral.lineTo(x, y)
    }
    listOf(EYE_LEFT to 1f, EYE_RIGHT to -1f).forEach { (x, direction) ->
        val eye = at(x, EYE_Y)
        translate(eye.x, eye.y) {
            rotate(turn * direction, pivot = Offset.Zero) { drawPath(spiral, ink, style = line(0.024f)) }
        }
    }
    val mouth = Path().apply {
        moveTo(size.width * 0.41f, size.height * (MOUTH_Y + 0.02f))
        for (i in 0..2) {
            val lift = if (i % 2 == 0) -0.045f else 0.045f
            relativeQuadraticTo(size.width * 0.03f, size.height * lift, size.width * 0.06f, 0f)
        }
    }
    drawPath(mouth, ink, style = line(0.03f))
}

/** [lids] is how open the eyes are, 1 to 0. Eyes drawn as a line are shut already and do not blink. */
private fun DrawScope.drawEyes(kind: Int, ink: Color, fill: Color, lids: Float = 1f) {
    // Never quite nothing: a shut eye is a thin line.
    fun lidded(draw: DrawScope.() -> Unit) =
        scale(1f, lids.coerceIn(0.14f, 1f), pivot = at(0.5f, EYE_Y)) { draw() }
    fun dot(x: Float, radius: Float = 0.042f) =
        lidded { drawCircle(ink, radius = unit(radius), center = at(x, EYE_Y)) }
    // An arc opening downward: a closed, smiling eye.
    fun smile(x: Float) = drawArc(
        color = ink,
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = at(x - 0.055f, EYE_Y - 0.035f),
        size = Size(unit(0.11f), unit(0.09f)),
        style = line()
    )
    when (Math.floorMod(kind, KodaAvatar.EYES)) {
        0 -> { dot(EYE_LEFT); dot(EYE_RIGHT) }
        1 -> { smile(EYE_LEFT); smile(EYE_RIGHT) }
        2 -> { dot(EYE_LEFT); smile(EYE_RIGHT) }
        3 -> listOf(EYE_LEFT, EYE_RIGHT).forEach { x ->
            // Big and shiny: a highlight cut out of the pupil in the fill colour.
            lidded {
                drawCircle(ink, radius = unit(0.062f), center = at(x, EYE_Y))
                drawCircle(fill, radius = unit(0.022f), center = at(x + 0.02f, EYE_Y - 0.022f))
            }
        }
        4 -> listOf(EYE_LEFT, EYE_RIGHT).forEach { x ->
            // Sleepy: a short flat line.
            drawLine(ink, at(x - 0.045f, EYE_Y), at(x + 0.045f, EYE_Y), strokeWidth = unit(0.035f), cap = StrokeCap.Round)
        }
        else -> listOf(EYE_LEFT, EYE_RIGHT).forEach { x ->
            // Tall ovals.
            lidded {
                drawOval(ink, topLeft = at(x - 0.032f, EYE_Y - 0.06f), size = Size(unit(0.064f), unit(0.12f)))
            }
        }
    }
}

private fun DrawScope.drawMouth(kind: Int, ink: Color, blush: Color) {
    when (Math.floorMod(kind, KodaAvatar.MOUTHS)) {
        0 -> drawArc(
            ink, startAngle = 20f, sweepAngle = 140f, useCenter = false,
            topLeft = at(0.42f, MOUTH_Y - 0.06f), size = Size(unit(0.16f), unit(0.11f)), style = line()
        )
        1 -> drawArc(
            // Open and happy: a filled half.
            ink, startAngle = 0f, sweepAngle = 180f, useCenter = true,
            topLeft = at(0.41f, MOUTH_Y - 0.075f), size = Size(unit(0.18f), unit(0.15f))
        )
        2 -> {
            // The cat's ":3": two small bowls meeting in the middle.
            drawArc(
                ink, startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = at(0.42f, MOUTH_Y - 0.035f), size = Size(unit(0.08f), unit(0.07f)), style = line()
            )
            drawArc(
                ink, startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = at(0.50f, MOUTH_Y - 0.035f), size = Size(unit(0.08f), unit(0.07f)), style = line()
            )
        }
        3 -> drawLine(
            ink, at(0.45f, MOUTH_Y + 0.01f), at(0.55f, MOUTH_Y + 0.01f),
            strokeWidth = unit(0.035f), cap = StrokeCap.Round
        )
        4 -> drawCircle(ink, radius = unit(0.035f), center = at(0.5f, MOUTH_Y + 0.01f), style = line(0.03f))
        else -> {
            // A grin with the tongue out.
            drawArc(
                ink, startAngle = 20f, sweepAngle = 140f, useCenter = false,
                topLeft = at(0.42f, MOUTH_Y - 0.06f), size = Size(unit(0.16f), unit(0.11f)), style = line()
            )
            drawCircle(blush, radius = unit(0.032f), center = at(0.53f, MOUTH_Y + 0.055f))
        }
    }
}

/** Extras that sit behind the face. */
private fun DrawScope.drawExtraBehind(kind: Int, ink: Color, blush: Color) {
    when (Math.floorMod(kind, KodaAvatar.EXTRAS)) {
        1 -> {
            // Headphones: a band over the top and a cup at each ear.
            drawArc(
                ink, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = at(0.22f, 0.20f), size = Size(unit(0.56f), unit(0.52f)), style = line(0.045f)
            )
            drawRoundRect(
                blush, topLeft = at(0.16f, 0.40f), size = Size(unit(0.10f), unit(0.17f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit(0.04f))
            )
            drawRoundRect(
                blush, topLeft = at(0.74f, 0.40f), size = Size(unit(0.10f), unit(0.17f)),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit(0.04f))
            )
        }
        3 -> {
            // A sprout: a stem and two leaves.
            drawLine(ink, at(0.5f, 0.30f), at(0.5f, 0.20f), strokeWidth = unit(0.03f), cap = StrokeCap.Round)
            drawOval(blush, topLeft = at(0.41f, 0.155f), size = Size(unit(0.09f), unit(0.055f)))
            drawOval(blush, topLeft = at(0.50f, 0.155f), size = Size(unit(0.09f), unit(0.055f)))
        }
        4 -> {
            // A bow: two wings and a knot.
            val bow = Path().apply {
                moveTo(size.width * 0.5f, size.height * 0.235f)
                lineTo(size.width * 0.38f, size.height * 0.175f)
                lineTo(size.width * 0.38f, size.height * 0.295f)
                close()
                moveTo(size.width * 0.5f, size.height * 0.235f)
                lineTo(size.width * 0.62f, size.height * 0.175f)
                lineTo(size.width * 0.62f, size.height * 0.295f)
                close()
            }
            drawPath(bow, blush)
            drawCircle(ink, radius = unit(0.025f), center = at(0.5f, 0.235f))
        }
        else -> Unit
    }
}

/** Extras that sit over the face. */
private fun DrawScope.drawExtraFront(kind: Int, ink: Color, blush: Color) {
    when (Math.floorMod(kind, KodaAvatar.EXTRAS)) {
        2 -> {
            // A sparkle: a four-point star up and to the side.
            val cx = size.width * 0.74f
            val cy = size.height * 0.27f
            val long = unit(0.075f)
            val short = unit(0.022f)
            val star = Path().apply {
                moveTo(cx, cy - long)
                lineTo(cx + short, cy - short)
                lineTo(cx + long, cy)
                lineTo(cx + short, cy + short)
                lineTo(cx, cy + long)
                lineTo(cx - short, cy + short)
                lineTo(cx - long, cy)
                lineTo(cx - short, cy - short)
                close()
            }
            drawPath(star, blush)
        }
        5 -> {
            // Round glasses.
            drawCircle(ink, radius = unit(0.085f), center = at(EYE_LEFT, EYE_Y), style = line(0.025f))
            drawCircle(ink, radius = unit(0.085f), center = at(EYE_RIGHT, EYE_Y), style = line(0.025f))
            drawLine(ink, at(EYE_LEFT + 0.085f, EYE_Y), at(EYE_RIGHT - 0.085f, EYE_Y), strokeWidth = unit(0.025f))
        }
        else -> Unit
    }
}

/**
 * A profile's picture, whatever it is made of: the photo it was given, else
 * its Koda avatar, else (an account with neither chosen) the account's own
 * picture. A device-only profile always has a Koda avatar - the one it chose,
 * or the one its id works out to - so it is never the grey person icon.
 */
@Composable
fun ProfileAvatar(
    profile: Profile,
    card: KodaProfileCard,
    modifier: Modifier = Modifier,
    /** The account's picture as the session knows it, when that is fresher than the roster's. */
    accountAvatarUrl: String? = profile.avatarUrl,
    life: AvatarLife = rememberAvatarLife()
) {
    val photo = card.photoPath
    val chosen = card.avatar
    when {
        photo != null -> AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(java.io.File(photo))
                // The path is reused for every new photo; the version is what
                // tells the image cache it changed.
                .memoryCacheKey("$photo#${card.photoVersion}")
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(rememberAvatarShape(chosen?.shape ?: 0))
        )
        chosen != null -> KodaAvatarView(chosen, modifier, life)
        !profile.isLocal && !accountAvatarUrl.isNullOrBlank() -> AsyncImage(
            model = accountAvatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // An account's picture arrives over the network, so it has a
            // disc to sit on while it loads. Callers do not draw one: a
            // disc behind a Koda avatar shows through its outline.
            modifier = modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
        )
        else -> KodaAvatarView(KodaAvatar.forSeed(profile.id), modifier, life)
    }
}

/**
 * Whether [ProfileAvatar] draws this profile as a Koda face rather than as a
 * photo or an account's picture, which have nothing to blink with.
 */
internal fun hasKodaFace(profile: Profile, card: KodaProfileCard): Boolean =
    card.photoPath == null && (card.avatar != null || profile.isLocal || profile.avatarUrl.isNullOrBlank())

/** [ProfileAvatar] for whichever profile is active, following a switch and an edit. */
@Composable
fun ActiveProfileAvatar(modifier: Modifier = Modifier, accountAvatarUrl: String? = null) {
    val context = LocalContext.current
    val profileManager = remember(context) { ProfileManager(context) }
    val store = remember(context) { KodaProfileStore(context) }
    val activeId by profileManager.activeProfileId.collectAsState()
    val profiles by profileManager.profiles.collectAsState()
    val cards by store.cards.collectAsState()
    val profile = profiles.firstOrNull { it.id == activeId } ?: return
    Box(modifier = modifier) {
        ProfileAvatar(
            profile = profile,
            card = cards[profile.id] ?: KodaProfileCard(),
            modifier = Modifier.fillMaxSize(),
            accountAvatarUrl = accountAvatarUrl ?: profile.avatarUrl
        )
    }
}
