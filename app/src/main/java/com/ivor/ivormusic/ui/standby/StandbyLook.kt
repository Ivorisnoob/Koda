package com.ivor.ivormusic.ui.standby

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.util.rememberKodaHaptics
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min

/** The Clock face's three faces. Persisted by [id]: frozen, append only. */
internal enum class StandbyClockStyle(val id: String, @StringRes val titleRes: Int) {
    ANALOG("analog", R.string.standby_clock_analog),
    BOLD("bold", R.string.standby_clock_bold),
    MINIMAL("minimal", R.string.standby_clock_minimal),
}

/** Standby's colours: the cover's, or the same in greys. Persisted by [id]. */
internal enum class StandbyTint(val id: String, @StringRes val titleRes: Int) {
    ALBUM("album", R.string.standby_tint_album),
    MONO("mono", R.string.standby_tint_mono),
}

/** What is behind every face: the cover's glow, or black. Persisted by [id]. */
internal enum class StandbyBackground(val id: String, @StringRes val titleRes: Int) {
    GLOW("glow", R.string.standby_background_glow),
    BLACK("black", R.string.standby_background_black),
}

/**
 * One painted face's choices, each face keeping its own. A null [colour] is
 * the Widgets face's glass cards over the glow. [style] is the id of whichever
 * style enum the face reads, empty where it has none.
 */
internal data class StandbyFaceLook(
    val colour: StandbyColour?,
    val finish: StandbyFinish,
    val style: String = "",
    val extra: StandbyExtra = StandbyExtra.SONG,
)

/** What a face wears until it is changed. */
internal fun defaultFaceLook(face: StandbyFace): StandbyFaceLook = when (face) {
    StandbyFace.DIGITAL -> StandbyFaceLook(StandbyColour.OCEAN, StandbyFinish.DEEP, DigitStyle.BLOCK.id)
    StandbyFace.DIAL -> StandbyFaceLook(StandbyColour.SAGE, StandbyFinish.COLOUR, DialStyle.TICKS.id)
    StandbyFace.MONTH -> StandbyFaceLook(StandbyColour.SKY, StandbyFinish.PAPER)
    StandbyFace.COVER -> StandbyFaceLook(StandbyColour.ALBUM, StandbyFinish.BLACK, CoverStyle.CORNER.id)
    else -> StandbyFaceLook(null, StandbyFinish.COLOUR)
}

/** Whether [this] is one of the faces drawn in a [StandbyColour]. */
internal val StandbyFace.isPainted: Boolean
    get() = this == StandbyFace.DIGITAL || this == StandbyFace.DIAL || this == StandbyFace.MONTH || this == StandbyFace.COVER

/**
 * The listener's choices for how Standby looks, chosen from the zoomed-out
 * picker and remembered. One holder for the whole screen, because the colour
 * and the background are drawn by the host while the clock style is drawn by
 * a face.
 */
@Stable
internal class StandbyLook(private val prefs: ThemePreferences) {
    var clockStyle by mutableStateOf(
        StandbyClockStyle.entries.firstOrNull { it.id == prefs.getStandbyLook(KEY_CLOCK) } ?: StandbyClockStyle.ANALOG
    )
        private set
    var tint by mutableStateOf(
        StandbyTint.entries.firstOrNull { it.id == prefs.getStandbyLook(KEY_TINT) } ?: StandbyTint.ALBUM
    )
        private set
    var background by mutableStateOf(
        StandbyBackground.entries.firstOrNull { it.id == prefs.getStandbyLook(KEY_BACKGROUND) } ?: StandbyBackground.GLOW
    )
        private set

    private val faces = StandbyFace.entries.associateWith { face ->
        val fallback = defaultFaceLook(face)
        fun read(part: String) = prefs.getStandbyLook("${face.id}_$part")
        mutableStateOf(
            StandbyFaceLook(
                colour = StandbyColour.fromId(read("colour")) ?: fallback.colour,
                finish = StandbyFinish.fromId(read("finish")) ?: fallback.finish,
                style = read("style") ?: fallback.style,
                extra = StandbyExtra.fromId(read("extra")) ?: fallback.extra,
            )
        )
    }

    fun of(face: StandbyFace): StandbyFaceLook = faces.getValue(face).value

    fun choose(face: StandbyFace, look: StandbyFaceLook) {
        faces.getValue(face).value = look
        prefs.setStandbyLook("${face.id}_colour", look.colour?.id ?: "none")
        prefs.setStandbyLook("${face.id}_finish", look.finish.id)
        prefs.setStandbyLook("${face.id}_style", look.style)
        prefs.setStandbyLook("${face.id}_extra", look.extra.id)
    }

    /** The tiles a preset asked for, until the stacks have gone to them. */
    var presetTiles by mutableStateOf<Pair<StandbyWidget, StandbyWidget>?>(null)
        private set

    fun presetTilesShown() {
        presetTiles = null
    }

    fun apply(preset: StandbyPreset) {
        choose(preset.face, preset.look)
        preset.tiles?.let {
            // Stored as well: the stacks may not be composed to hear about it.
            prefs.setStandbyStackWidget(0, it.first.id)
            prefs.setStandbyStackWidget(1, it.second.id)
            presetTiles = it
        }
    }

    /** The World clock's cities by [WorldCity.id]; null while Koda chooses them. */
    private var cityIds by mutableStateOf(
        prefs.getStandbyLook(KEY_CITIES)?.split(CITY_SEPARATOR)?.filter { it.isNotBlank() }?.ifEmpty { null }
    )
    val citiesChosen: Boolean get() = cityIds != null

    fun worldCities(now: Instant): List<WorldCity> =
        cityIds?.mapNotNull(WorldCity::fromId)?.take(MAX_WORLD_CITIES)?.ifEmpty { null }
            ?: worldZones(ZoneId.systemDefault(), now).map { WorldCity(it) }

    fun chooseCities(ids: List<String>?) {
        cityIds = ids
        prefs.setStandbyLook(KEY_CITIES, ids.orEmpty().joinToString(CITY_SEPARATOR))
    }

    /** The clock whose city is being changed, or null while the editor is closed. */
    var editingCity by mutableStateOf<Int?>(null)
        private set

    fun editCity(index: Int?) {
        editingCity = index
    }

    private val shownTiles = mutableStateListOf<StandbyWidget?>(null, null)
    val showsWorldClock: Boolean get() = StandbyWidget.WORLD in shownTiles

    fun tileShown(stack: Int, widget: StandbyWidget) {
        shownTiles[stack] = widget
    }

    fun choose(style: StandbyClockStyle) {
        clockStyle = style
        prefs.setStandbyLook(KEY_CLOCK, style.id)
    }

    fun choose(tint: StandbyTint) {
        this.tint = tint
        prefs.setStandbyLook(KEY_TINT, tint.id)
    }

    fun choose(background: StandbyBackground) {
        this.background = background
        prefs.setStandbyLook(KEY_BACKGROUND, background.id)
    }

    private companion object {
        const val KEY_CLOCK = "clock_style"
        const val KEY_TINT = "tint"
        const val KEY_BACKGROUND = "background"
        const val KEY_CITIES = "world_cities"
        /** Never in a zone id or a city's name. */
        const val CITY_SEPARATOR = ";"
    }
}

@Composable
internal fun rememberStandbyLook(): StandbyLook {
    val context = LocalContext.current
    return remember(context) { StandbyLook(ThemePreferences(context)) }
}

/**
 * The picker's options, as a frosted capsule of choices: the clock's style
 * when the Clock face is chosen, then the colour and the background, which
 * every face shares. A choice applies at once, so it is judged on the face
 * right under it.
 */
@Composable
internal fun StandbyLookBar(look: StandbyLook, face: StandbyFace, modifier: Modifier = Modifier) {
    val haptics = rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest.copy(alpha = 0.72f))
            .border(0.5.dp, scheme.onSurface.copy(alpha = 0.12f), CircleShape)
            .horizontalScroll(rememberScrollState())
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (face == StandbyFace.CLOCK) {
            StandbyClockStyle.entries.forEach { style ->
                LookChip(stringResource(style.titleRes), look.clockStyle == style) {
                    haptics.tick()
                    look.choose(style)
                }
            }
            LookDivider()
        }
        if (face == StandbyFace.WIDGETS && look.showsWorldClock) {
            LookChip(stringResource(R.string.standby_cities), selected = false, role = Role.Button) {
                haptics.tick()
                look.editCity(0)
            }
            LookDivider()
        }
        if (face.isPainted || face == StandbyFace.WIDGETS) {
            FaceLookOptions(look, face)
            // A painted page covers what the shared choices change.
            if (look.of(face).colour != null) return@Row
            LookDivider()
        }
        StandbyTint.entries.forEach { tint ->
            LookChip(stringResource(tint.titleRes), look.tint == tint) {
                haptics.tick()
                look.choose(tint)
            }
        }
        LookDivider()
        StandbyBackground.entries.forEach { background ->
            LookChip(stringResource(background.titleRes), look.background == background) {
                haptics.tick()
                look.choose(background)
            }
        }
    }
}

/** A painted face's own options: its style, its colour, how that is laid on, and the small detail. */
@Composable
private fun FaceLookOptions(look: StandbyLook, face: StandbyFace) {
    val haptics = rememberKodaHaptics()
    val now = look.of(face)
    fun set(next: StandbyFaceLook) {
        haptics.tick()
        look.choose(face, next)
    }
    val styles: List<Pair<String, Int>> = when (face) {
        StandbyFace.DIGITAL -> DigitStyle.entries.map { it.id to it.titleRes }
        StandbyFace.DIAL -> DialStyle.entries.map { it.id to it.titleRes }
        StandbyFace.COVER -> CoverStyle.entries.map { it.id to it.titleRes }
        else -> emptyList()
    }
    styles.forEach { (id, title) ->
        LookChip(stringResource(title), now.style == id) { set(now.copy(style = id)) }
    }
    if (styles.isNotEmpty()) LookDivider()
    if (face == StandbyFace.WIDGETS) {
        LookChip(stringResource(R.string.standby_colour_glass), now.colour == null) { set(now.copy(colour = null)) }
    }
    StandbyColour.entries.forEach { colour ->
        ColourSwatch(colour, now.colour == colour) { set(now.copy(colour = colour)) }
    }
    if (face != StandbyFace.COVER && now.colour != null) {
        LookDivider()
        StandbyFinish.entries.forEach { finish ->
            LookChip(stringResource(finish.titleRes), now.finish == finish) { set(now.copy(finish = finish)) }
        }
    }
    if (face != StandbyFace.WIDGETS) {
        LookDivider()
        StandbyExtra.entries.forEach { extra ->
            LookChip(stringResource(extra.titleRes), now.extra == extra) { set(now.copy(extra = extra)) }
        }
    }
}

/** A colour and its partner in one disc, ringed when chosen. */
@Composable
private fun ColourSwatch(colour: StandbyColour, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val page = colour.pageSeed(scheme.primary)
    val pop = colour.popSeed() ?: scheme.tertiary
    val name = stringResource(colour.titleRes)
    val ring by animateFloatAsState(if (selected) 1f else 0f, appleSpring(0.35f), label = "swatchRing")
    Canvas(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = name
            }
            .clickable(onClick = onClick),
    ) {
        val r = size.minDimension / 2f
        val fill = r * (0.74f - 0.1f * ring)
        drawCircle(page, fill)
        drawArc(
            pop, -45f, 180f, true,
            topLeft = androidx.compose.ui.geometry.Offset(center.x - fill, center.y - fill),
            size = androidx.compose.ui.geometry.Size(fill * 2f, fill * 2f),
        )
        drawCircle(scheme.onSurface.copy(alpha = ring.coerceIn(0f, 1f)), r * 0.86f, style = Stroke(r * 0.1f))
    }
}

@Composable
private fun LookDivider() {
    Box(
        Modifier
            .padding(horizontal = 6.dp)
            .size(width = 1.dp, height = 18.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
    )
}

/** One choice: a capsule that fills when chosen and presses in under the finger. */
@Composable
private fun LookChip(label: String, selected: Boolean, role: Role = Role.RadioButton, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) scheme.onSurface else scheme.onSurface.copy(alpha = 0f),
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "lookChip",
    )
    val content by animateColorAsState(
        if (selected) scheme.surface else scheme.onSurface,
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "lookChipText",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.9f else 1f,
        if (pressed) appleSpring(0.16f) else appleSpring(0.38f, 0.6f),
        label = "lookChipScale",
    )
    Box(
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(container)
            .semantics {
                this.role = role
                if (role == Role.RadioButton) this.selected = selected
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = content, maxLines = 1)
    }
}

/**
 * [base] at the size that fills [widthFraction] of [roomW] and
 * [heightFraction] of [roomH] with "00:00", measured in that very style.
 */
@Composable
internal fun rememberFittedClockStyle(
    base: TextStyle,
    roomW: Int,
    roomH: Int,
    widthFraction: Float,
    heightFraction: Float,
): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(base, roomW, roomH, density, widthFraction, heightFraction) {
        val probe = base.copy(fontSize = 100.sp)
        val atHundred = measurer.measure("00:00", probe).size
        val byWidth = 100f * roomW * widthFraction / atHundred.width.coerceAtLeast(1)
        val byHeight = 100f * roomH * heightFraction / atHundred.height.coerceAtLeast(1)
        probe.copy(fontSize = min(byWidth, byHeight).coerceAtLeast(12f).sp)
    }
}

/**
 * Digits as the whole screen: heavy, in the album's accent, the date above
 * and the song beneath. Measured to the room, with a margin for the
 * downloadable display font arriving wider than its fallback.
 */
@Composable
internal fun BoldClock(
    timeText: String,
    dateText: String,
    footer: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp)) {
        val style = rememberFittedClockStyle(
            base = MaterialTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.Black,
                lineHeight = 1.em,
                letterSpacing = (-0.04).em,
                fontFeatureSettings = "tnum, lnum",
                color = scheme.primary,
            ),
            roomW = constraints.maxWidth,
            roomH = constraints.maxHeight,
            widthFraction = 0.82f,
            heightFraction = 0.6f,
        )
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(
                dateText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            StandbyClock(timeText = timeText, style = style)
            footer()
        }
    }
}

/** Thin digits in the middle of the dark, the date under them, the song at the foot. */
@Composable
internal fun MinimalClock(
    timeText: String,
    dateText: String,
    footer: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp)) {
        val style = rememberFittedClockStyle(
            base = MaterialTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.ExtraLight,
                lineHeight = 1.em,
                letterSpacing = (-0.02).em,
                fontFeatureSettings = "tnum, lnum",
                color = scheme.onSurface,
            ),
            roomW = constraints.maxWidth,
            roomH = constraints.maxHeight,
            widthFraction = 0.5f,
            heightFraction = 0.4f,
        )
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.weight(1f))
            StandbyClock(timeText = timeText, style = style)
            Spacer(Modifier.height(8.dp))
            Text(
                dateText.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.18.em,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            footer()
        }
    }
}
