package com.ivor.ivormusic.ui.onboarding

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.KodaAvatar
import com.ivor.ivormusic.ui.components.SegmentedColumn
import com.ivor.ivormusic.ui.profile.AvatarLife
import com.ivor.ivormusic.ui.profile.KodaAvatarView
import com.ivor.ivormusic.ui.profile.rememberAvatarLife
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The colours of one page: the page itself is a strong colour, [main] is its one large button and
 * [pop] the contrasting colour, kept for whatever is chosen. Two of these take turns.
 */
internal data class Tone(
    val page: Color, val onPage: Color,
    val main: Color, val onMain: Color,
    val pop: Color, val onPop: Color,
    val popSoft: Color, val onPopSoft: Color,
)

internal fun ColorScheme.tone(second: Boolean): Tone = if (second) Tone(
    tertiaryContainer, onTertiaryContainer, tertiary, onTertiary, primary, onPrimary, primaryContainer, onPrimaryContainer
) else Tone(
    primaryContainer, onPrimaryContainer, primary, onPrimary, tertiary, onTertiary, tertiaryContainer, onTertiaryContainer
)

/**
 * The scheme for a step made elsewhere, standing on a page of this [tone]: what it calls its surface
 * is the page, and its cards, buttons and badges are the colours the rest of the setup gives those.
 */
internal fun ColorScheme.standingOn(tone: Tone): ColorScheme {
    val card = surfaceContainerLowest
    return copy(
        background = tone.page, onBackground = tone.onPage,
        surface = tone.page, onSurface = tone.onPage, onSurfaceVariant = tone.onPage,
        surfaceContainerLow = card, surfaceContainer = card, surfaceContainerHigh = card, surfaceContainerHighest = card,
        primary = tone.main, onPrimary = tone.onMain, primaryContainer = card, onPrimaryContainer = tone.onPage,
        secondaryContainer = tone.popSoft, onSecondaryContainer = tone.onPopSoft,
        tertiary = tone.pop, onTertiary = tone.onPop, tertiaryContainer = tone.pop, onTertiaryContainer = tone.onPop,
        outline = tone.onPage.copy(alpha = 0.7f), outlineVariant = tone.onPage.copy(alpha = 0.35f),
    )
}

internal val LocalTone = staticCompositionLocalOf<Tone> { error("No tone outside onboarding") }

/** The tile and card colour on a coloured page: white on it in light, near black in dark. */
internal val cardColor: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLowest

/**
 * The page's one large shape. It opens out of a circle as the page arrives, and gives a turn each
 * time [turns] goes up, so it answers what is done on the page and is otherwise still.
 */
@Composable
internal fun HeroShape(polygon: RoundedPolygon, color: Color, turns: Int, modifier: Modifier = Modifier) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 120f)) }
    val turn by animateFloatAsState(turns * 45f, spring(dampingRatio = 0.45f, stiffness = 160f), label = "heroTurn")
    val morph = remember(polygon) { Morph(MaterialShapes.Circle, polygon) }
    Box(
        modifier
            .graphicsLayer {
                rotationZ = turn + (open.value - 1f) * 60f
                val scale = 0.6f + 0.4f * open.value
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                val path = morph.toPath(open.value.coerceIn(0f, 1f)).asComposePath()
                path.transform(Matrix().apply { scale(size.width, size.height) })
                drawPath(path, color)
            }
    )
}

/** The launcher icon's own two layers. */
@Composable
internal fun AppMark(size: Dp) {
    Box(Modifier.size(size).clip(MaterialShapes.Cookie9Sided.toShape())) {
        Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(
            painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.3f
                scaleY = 1.3f
            }
        )
    }
}

/** A face that squashes, startles and gets dizzy when poked. */
@Composable
internal fun Pokeable(
    size: Dp,
    modifier: Modifier = Modifier,
    life: AvatarLife = rememberAvatarLife(),
    onPoke: () -> Unit = {},
    face: @Composable (Modifier, AvatarLife) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    face(
        modifier
            .size(size)
            .graphicsLayer {
                val squash = life.squash.value
                scaleX = 1f + squash * 0.14f
                scaleY = 1f - squash * 0.18f
                rotationZ = life.roll
            }
            .pointerInput(life) {
                detectTapGestures {
                    if (life.poke(scope)) haptics.reject() else haptics.tick()
                    onPoke()
                }
            },
        life
    )
}

/** Koda's faces, in the order they turn up round the ring. */
private val Company = listOf(
    KodaAvatar(shape = 1, color = 4, eyes = 0, mouth = 0, extra = 1, blush = true),
    KodaAvatar(shape = 6, color = 3, eyes = 2, mouth = 1, extra = 0, blush = false),
    KodaAvatar(shape = 4, color = 5, eyes = 1, mouth = 2, extra = 3, blush = true),
    KodaAvatar(shape = 8, color = 10, eyes = 3, mouth = 0, extra = 2, blush = false),
    KodaAvatar(shape = 2, color = 1, eyes = 4, mouth = 3, extra = 4, blush = true),
    KodaAvatar(shape = 5, color = 7, eyes = 5, mouth = 4, extra = 0, blush = true),
    KodaAvatar(shape = 3, color = 2, eyes = 2, mouth = 5, extra = 5, blush = false),
)

/**
 * [center] on a large shape, with Koda's faces swinging in round it. Each pops up in its turn once
 * [isHere], and minds being poked. Only for looks, so a screen reader passes it by.
 */
@Composable
internal fun Cast(
    polygon: RoundedPolygon,
    maxSize: Dp,
    isHere: (Int) -> Boolean = { true },
    center: @Composable (room: Dp, onPoke: () -> Unit) -> Unit
) {
    val tone = LocalTone.current
    val arrive = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrive.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 90f)) }
    var turns by remember { mutableIntStateOf(0) }
    BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
        val room = min(min(maxWidth, maxHeight), maxSize)
        Box(Modifier.size(room).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            HeroShape(polygon, tone.main, turns, Modifier.size(room * 0.72f))
            center(room) { turns++ }
            Company.forEachIndexed { index, face ->
                val pop = remember { Animatable(0f) }
                val here = isHere(index)
                LaunchedEffect(here) {
                    if (here && ValueAnimator.areAnimatorsEnabled()) delay(180L + index * 90L)
                    pop.animateTo(if (here) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 260f))
                }
                Pokeable(
                    size = room * 0.24f,
                    onPoke = { turns++ },
                    modifier = Modifier
                        .offset {
                            val angle = (index * 2f / Company.size - 0.5f - 0.5f * (1f - arrive.value)) * PI.toFloat()
                            val radius = room.toPx() * 0.38f
                            IntOffset((cos(angle) * radius).toInt(), (sin(angle) * radius).toInt())
                        }
                        .graphicsLayer {
                            val scale = pop.value.coerceAtLeast(0f)
                            scaleX = scale
                            scaleY = scale
                        }
                ) { modifier, life -> KodaAvatarView(face, modifier, life) }
            }
        }
    }
}

/**
 * A large answer. Round while it is only on offer, square and in the contrasting colour once
 * chosen, squarer still under the finger. [isSwitch] tiles go on and off; the others are one of a few.
 * [round] has to stay near the content's own corner plus the padding, or the tile cuts its content off.
 */
@Composable
internal fun BigTile(
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSwitch: Boolean = false,
    padding: PaddingValues = PaddingValues(16.dp),
    round: Dp = 48.dp,
    square: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val tone = LocalTone.current
    val haptics = rememberKodaHaptics()
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val motion = MaterialTheme.motionScheme
    val corner by animateDpAsState(
        if (pressed) 14.dp else if (chosen) square else round, motion.fastSpatialSpec(), label = "tileCorner"
    )
    val fill by animateColorAsState(if (chosen) tone.pop else cardColor, motion.fastEffectsSpec(), label = "tileFill")
    val ink by animateColorAsState(
        if (chosen) tone.onPop else MaterialTheme.colorScheme.onSurface, motion.fastEffectsSpec(), label = "tileInk"
    )
    val click = {
        if (isSwitch) haptics.toggle(!chosen) else haptics.subtle()
        onClick()
    }
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
                .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                .background(fill)
                .then(
                    if (isSwitch) Modifier.toggleable(chosen, touch, ripple(), role = Role.Switch) { click() }
                    else Modifier.selectable(chosen, touch, ripple(), role = Role.RadioButton, onClick = click)
                )
                .padding(padding),
            content = content
        )
    }
}

/** Rows joined into one group, for what a choice brings with it. */
@Composable
internal fun JoinedRows(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        SegmentedColumn(modifier = modifier.fillMaxWidth(), containerColor = cardColor, content = content)
    }
}

@Composable
internal fun JoinedRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}

@Composable
internal fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val tone = LocalTone.current
    val haptics = rememberKodaHaptics()
    JoinedRow(
        icon, title, subtitle,
        Modifier.toggleable(checked, role = Role.Switch) {
            haptics.toggle(it)
            onChange(it)
        }
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = tone.pop, checkedThumbColor = tone.onPop)
        )
    }
}

/** A few short answers side by side, joined; the chosen one goes round. */
@Composable
internal fun Choices(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onCard: Boolean = false, onSelect: (Int) -> Unit) {
    val tone = LocalTone.current
    val haptics = rememberKodaHaptics()
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = modifier.fillMaxWidth().selectableGroup()
    ) {
        labels.forEachIndexed { index, label ->
            ToggleButton(
                checked = index == selected,
                onCheckedChange = {
                    if (index != selected) {
                        haptics.subtle()
                        onSelect(index)
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                contentPadding = PaddingValues(horizontal = 6.dp),
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = if (onCard) tone.popSoft else cardColor,
                    contentColor = if (onCard) tone.onPopSoft else MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = tone.pop,
                    checkedContentColor = tone.onPop
                )
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (index == selected) FontWeight.Black else FontWeight.SemiBold
                )
            }
        }
    }
}
