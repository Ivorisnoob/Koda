package com.ivor.ivormusic.ui.standby

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.theme.AppPalette
import com.ivor.ivormusic.ui.theme.PaletteStyle
import com.ivor.ivormusic.ui.theme.buildSeedColorScheme
import com.ivor.ivormusic.ui.theme.findPalette

/**
 * The colours a painted face can wear. Each is a pair of the app's own palette
 * seeds: one for the page and its ink, one for the single thing on the face
 * that should pop (the digits, the date, the second hand). [ALBUM] takes the
 * playing cover's colour for both. Persisted by [id]: frozen, append only.
 */
internal enum class StandbyColour(
    val id: String,
    @StringRes val titleRes: Int,
    private val page: () -> Color?,
    private val pop: () -> Color?,
    val style: PaletteStyle = PaletteStyle.VIBRANT,
    /** A dusty page rather than a clear one: the scheme's quieter second palette. */
    val muted: Boolean = false,
) {
    ALBUM("album", R.string.standby_tint_album, { null }, { null }, PaletteStyle.TONAL_SPOT),
    SAGE("sage", R.string.standby_colour_sage, seed("sagesand"), seed("terracotta"), PaletteStyle.TONAL_SPOT, muted = true),
    DENIM("denim", R.string.standby_colour_denim, seed("fadeddenim"), seed("citrus"), PaletteStyle.TONAL_SPOT, muted = true),
    SAND("sand", R.string.standby_colour_sand, seed("oatlatte"), seed("terracotta"), PaletteStyle.TONAL_SPOT, muted = true),
    SUN("sun", R.string.standby_colour_sun, seed("citrus") { seedSecondary }, seed("electric")),
    BLUSH("blush", R.string.standby_colour_blush, seed("dustyrose"), seed("crimson")),
    SKY("sky", R.string.standby_colour_sky, seed("electric"), seed("crimson") { seedSecondary }),
    OCEAN("ocean", R.string.standby_colour_ocean, seed("ocean"), seed("citrus") { seedSecondary }),
    LILAC("lilac", R.string.standby_colour_lilac, seed("lavender"), seed("citrus") { seedSecondary }),
    MINT("mint", R.string.standby_colour_mint, seed("mint"), seed("magenta")),
    RED("red", R.string.standby_colour_red, seed("crimson"), seed("peach")),
    GRAPHITE("graphite", R.string.standby_colour_graphite, seed("graphite"), seed("crimson"), PaletteStyle.MONOCHROME);

    fun pageSeed(album: Color): Color = page() ?: album

    /** Null for [ALBUM], whose second colour is its own scheme's tertiary. */
    fun popSeed(): Color? = pop()

    companion object {
        fun fromId(id: String?): StandbyColour? = entries.firstOrNull { it.id == id }
    }
}

private fun seed(palette: String, pick: AppPalette.() -> Color = { seedPrimary }): () -> Color? =
    { findPalette(palette)?.pick() }

/** How a [StandbyColour] is laid on. Persisted by [id]: frozen, append only. */
internal enum class StandbyFinish(val id: String, @StringRes val titleRes: Int) {
    /** The whole page in the colour, dark ink on it. */
    COLOUR("colour", R.string.standby_finish_colour),

    /** A near-white page, coloured ink. */
    PAPER("paper", R.string.standby_finish_paper),

    /** A deep page of the colour, light ink, the digits in the second colour. */
    DEEP("deep", R.string.standby_finish_deep),

    /** Black, coloured ink: the one for a dark bedroom. */
    BLACK("black", R.string.standby_background_black);

    companion object {
        fun fromId(id: String?): StandbyFinish? = entries.firstOrNull { it.id == id }
    }
}

/** What a painted face draws with, every one of them a role of a generated scheme. */
@Immutable
internal data class StandbyPaint(
    val page: Color,
    val ink: Color,
    /** The largest thing on the face: its digits. */
    val headline: Color,
    /** The one accent: second hand, giant date, small labels. */
    val pop: Color,
    /** The giant date standing behind the month, which [ink] is read over. */
    val figure: Color,
    /** Clock hands. */
    val hand: Color,
    /** Text on a disc of [ink]. */
    val onInk: Color,
)

/** Pure: the paint for a colour and finish, [album] being the cover's seed. */
internal fun standbyPaint(colour: StandbyColour, finish: StandbyFinish, album: Color): StandbyPaint {
    val dark = finish == StandbyFinish.DEEP || finish == StandbyFinish.BLACK
    val main = buildSeedColorScheme(colour.pageSeed(album), dark, colour.style)
    val popSeed = colour.popSeed()
    val pop = popSeed?.let { buildSeedColorScheme(it, dark, PaletteStyle.VIBRANT).primary } ?: main.tertiary
    // On a dark page the light accent would swallow light figures, so the big
    // date takes the deep one there.
    val figure = when {
        !dark -> pop.copy(alpha = if (finish == StandbyFinish.PAPER) 0.5f else 0.62f)
        popSeed != null -> buildSeedColorScheme(popSeed, false, PaletteStyle.VIBRANT).primary.copy(alpha = 0.85f)
        else -> main.tertiaryContainer
    }
    // A monochrome scheme turns its containers and fixed roles inside out
    // (dark's container is pale, light's fixed ink is white), so greys come
    // from the surface roles instead.
    val mono = colour.style == PaletteStyle.MONOCHROME
    val deep = when {
        mono -> main.surfaceContainerHighest
        colour.muted -> main.secondaryContainer
        else -> main.primaryContainer
    }
    return when (finish) {
        StandbyFinish.COLOUR -> StandbyPaint(
            page = if (colour.muted) main.secondaryFixedDim else main.inversePrimary,
            ink = if (mono) main.onSurface else main.onPrimaryFixed,
            headline = if (mono) main.onSurface else main.onPrimaryFixed,
            pop = pop,
            figure = figure,
            hand = main.surfaceContainerLowest,
            onInk = if (colour.muted) main.secondaryFixedDim else main.inversePrimary,
        )
        StandbyFinish.PAPER -> StandbyPaint(
            page = main.surface,
            ink = if (mono) main.primary else main.onPrimaryFixedVariant,
            headline = main.primary,
            pop = pop,
            figure = figure,
            hand = main.onSurface,
            onInk = main.onPrimary,
        )
        StandbyFinish.DEEP -> StandbyPaint(
            page = deep,
            ink = if (mono) main.onSurface else main.onPrimaryContainer,
            headline = pop,
            pop = pop,
            figure = figure,
            hand = main.onSurface,
            onInk = deep,
        )
        StandbyFinish.BLACK -> StandbyPaint(
            page = main.scrim,
            ink = main.primary,
            headline = main.primary,
            pop = pop,
            figure = figure,
            hand = main.onSurface,
            onInk = main.onPrimary,
        )
    }
}

/** [standbyPaint], easing from one choice, or one song's cover, to the next. */
@Composable
internal fun rememberStandbyPaint(colour: StandbyColour, finish: StandbyFinish, album: Color): StandbyPaint {
    // The cover only matters to Album: a new song must not rebuild the rest.
    val key = if (colour == StandbyColour.ALBUM) album else null
    val target = remember(colour, finish, key) { standbyPaint(colour, finish, album) }
    val spec = tween<Color>(PAINT_FADE_MS)
    val page by animateColorAsState(target.page, spec, label = "paintPage")
    val ink by animateColorAsState(target.ink, spec, label = "paintInk")
    val headline by animateColorAsState(target.headline, spec, label = "paintHeadline")
    val pop by animateColorAsState(target.pop, spec, label = "paintPop")
    val figure by animateColorAsState(target.figure, spec, label = "paintFigure")
    val hand by animateColorAsState(target.hand, spec, label = "paintHand")
    val onInk by animateColorAsState(target.onInk, spec, label = "paintOnInk")
    return StandbyPaint(page, ink, headline, pop, figure, hand, onInk)
}

/**
 * Hands [paint] to anything written against the theme, so the widgets and the
 * song capsule sit on a painted page without knowing it: text takes the ink,
 * containers a wash of it.
 */
@Composable
internal fun PaintedTheme(paint: StandbyPaint, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.painted(paint),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
    ) {
        CompositionLocalProvider(LocalContentColor provides paint.ink, content = content)
    }
}

private fun ColorScheme.painted(paint: StandbyPaint): ColorScheme = copy(
    primary = paint.ink,
    onPrimary = paint.onInk,
    tertiary = paint.pop,
    background = paint.page,
    surface = paint.page,
    onSurface = paint.ink,
    onSurfaceVariant = paint.ink.copy(alpha = 0.72f).compositeOver(paint.page),
    surfaceContainerHigh = paint.ink.copy(alpha = 0.12f).compositeOver(paint.page),
    surfaceContainerHighest = paint.ink.copy(alpha = 0.10f).compositeOver(paint.page),
)

private const val PAINT_FADE_MS = 450
