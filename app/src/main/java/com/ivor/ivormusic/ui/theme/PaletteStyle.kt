// Color utility APIs are library-group scoped in the pinned Material AAR.
// Keep the dependency pinned and verify role/contrast tests when updating it.
@file:Suppress("RestrictedApi")

package com.ivor.ivormusic.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeExpressive
import com.google.android.material.color.utilities.SchemeFruitSalad
import com.google.android.material.color.utilities.SchemeMonochrome
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.SchemeVibrant
import com.ivor.ivormusic.R

/** Persist stable ids, never ordinals; unknown restored values use the calm default. */
enum class PaletteStyle(val storageId: String, @param:StringRes val labelRes: Int) {
    TONAL_SPOT("tonal_spot", R.string.palette_style_tonal_spot),
    VIBRANT("vibrant", R.string.palette_style_vibrant),
    EXPRESSIVE("expressive", R.string.palette_style_expressive),
    FRUIT_SALAD("fruit_salad", R.string.palette_style_fruit_salad),
    MONOCHROME("monochrome", R.string.palette_style_monochrome);

    companion object {
        fun fromStorageId(value: String?): PaletteStyle =
            entries.firstOrNull { it.storageId == value } ?: TONAL_SPOT
    }
}

/**
 * Material 1.12 exposes roles through MaterialDynamicColors, not DynamicScheme
 * getters. Resolve every Compose role, including fixed roles and the surface
 * ramp, so neither default purple nor an unrelated neutral base can leak in.
 * Verified against the pinned AAR, September 2026.
 */
internal fun buildSeedColorScheme(seed: Color, dark: Boolean, style: PaletteStyle): ColorScheme {
    val source = Hct.fromInt(seed.toArgb())
    val scheme = when (style) {
        PaletteStyle.TONAL_SPOT -> SchemeTonalSpot(source, dark, 0.0)
        PaletteStyle.VIBRANT -> SchemeVibrant(source, dark, 0.0)
        PaletteStyle.EXPRESSIVE -> SchemeExpressive(source, dark, 0.0)
        PaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(source, dark, 0.0)
        PaletteStyle.MONOCHROME -> SchemeMonochrome(source, dark, 0.0)
    }
    val roles = MaterialDynamicColors()
    fun DynamicColor.color(): Color = Color(getArgb(scheme))
    return lightColorScheme(
        primary = roles.primary().color(),
        onPrimary = roles.onPrimary().color(),
        primaryContainer = roles.primaryContainer().color(),
        onPrimaryContainer = roles.onPrimaryContainer().color(),
        inversePrimary = roles.inversePrimary().color(),
        secondary = roles.secondary().color(),
        onSecondary = roles.onSecondary().color(),
        secondaryContainer = roles.secondaryContainer().color(),
        onSecondaryContainer = roles.onSecondaryContainer().color(),
        tertiary = roles.tertiary().color(),
        onTertiary = roles.onTertiary().color(),
        tertiaryContainer = roles.tertiaryContainer().color(),
        onTertiaryContainer = roles.onTertiaryContainer().color(),
        background = roles.background().color(),
        onBackground = roles.onBackground().color(),
        surface = roles.surface().color(),
        onSurface = roles.onSurface().color(),
        surfaceVariant = roles.surfaceVariant().color(),
        onSurfaceVariant = roles.onSurfaceVariant().color(),
        surfaceTint = roles.surfaceTint().color(),
        inverseSurface = roles.inverseSurface().color(),
        inverseOnSurface = roles.inverseOnSurface().color(),
        error = roles.error().color(),
        onError = roles.onError().color(),
        errorContainer = roles.errorContainer().color(),
        onErrorContainer = roles.onErrorContainer().color(),
        outline = roles.outline().color(),
        outlineVariant = roles.outlineVariant().color(),
        scrim = roles.scrim().color(),
        surfaceBright = roles.surfaceBright().color(),
        surfaceDim = roles.surfaceDim().color(),
        surfaceContainer = roles.surfaceContainer().color(),
        surfaceContainerHigh = roles.surfaceContainerHigh().color(),
        surfaceContainerHighest = roles.surfaceContainerHighest().color(),
        surfaceContainerLow = roles.surfaceContainerLow().color(),
        surfaceContainerLowest = roles.surfaceContainerLowest().color(),
        primaryFixed = roles.primaryFixed().color(),
        primaryFixedDim = roles.primaryFixedDim().color(),
        onPrimaryFixed = roles.onPrimaryFixed().color(),
        onPrimaryFixedVariant = roles.onPrimaryFixedVariant().color(),
        secondaryFixed = roles.secondaryFixed().color(),
        secondaryFixedDim = roles.secondaryFixedDim().color(),
        onSecondaryFixed = roles.onSecondaryFixed().color(),
        onSecondaryFixedVariant = roles.onSecondaryFixedVariant().color(),
        tertiaryFixed = roles.tertiaryFixed().color(),
        tertiaryFixedDim = roles.tertiaryFixedDim().color(),
        onTertiaryFixed = roles.onTertiaryFixed().color(),
        onTertiaryFixedVariant = roles.onTertiaryFixedVariant().color(),
    ).withContainersOnPageSide(dark)
}

/** A colourless scheme whose large fill is dark on a light page, or pale on a dark one. */
internal fun ColorScheme.hasInvertedContainers(dark: Boolean): Boolean {
    val fill = Hct.fromInt(primaryContainer.toArgb())
    return fill.chroma < COLOURLESS && (fill.tone > 50.0) == dark
}

/** This colour at another [chroma] and [tone]. HCT gives up chroma the screen can't show and never the tone. */
private fun Color.recoloured(hue: Double, chroma: Double, tone: Double = Hct.fromInt(toArgb()).tone): Color =
    Color(Hct.from(hue, chroma, tone).toInt())

private fun ColorScheme.surfacesIn(hue: Double, chroma: Double, dark: Boolean): ColorScheme = if (dark) copy(
    background = background.recoloured(hue, chroma, 10.0),
    surface = surface.recoloured(hue, chroma, 10.0),
    surfaceDim = surfaceDim.recoloured(hue, chroma),
    surfaceBright = surfaceBright.recoloured(hue, chroma, 22.0),
    surfaceContainerLowest = surfaceContainerLowest.recoloured(hue, chroma),
    surfaceContainerLow = surfaceContainerLow.recoloured(hue, chroma, 16.0),
    surfaceContainer = surfaceContainer.recoloured(hue, chroma, 22.0),
    surfaceContainerHigh = surfaceContainerHigh.recoloured(hue, chroma, 27.0),
    surfaceContainerHighest = surfaceContainerHighest.recoloured(hue, chroma, 32.0),
    surfaceVariant = surfaceVariant.recoloured(hue, chroma),
    outlineVariant = outlineVariant.recoloured(hue, chroma * 0.75, 34.0),
) else copy(
    background = background.recoloured(hue, chroma),
    surface = surface.recoloured(hue, chroma),
    surfaceDim = surfaceDim.recoloured(hue, chroma),
    surfaceBright = surfaceBright.recoloured(hue, chroma * 0.4),
    surfaceContainerLow = surfaceContainerLow.recoloured(hue, chroma * 0.7),
    surfaceContainer = surfaceContainer.recoloured(hue, chroma * 0.4),
    surfaceContainerHigh = surfaceContainerHigh.recoloured(hue, chroma),
    surfaceContainerHighest = surfaceContainerHighest.recoloured(hue, chroma),
    surfaceVariant = surfaceVariant.recoloured(hue, chroma),
    outlineVariant = outlineVariant.recoloured(hue, chroma),
)

/** How much of a palette its pages carry, from the chroma of its own large fill. */
private fun pageChroma(fill: Double, dark: Boolean): Double = if (dark) (fill * 0.66).coerceAtMost(28.0) else fill.coerceAtMost(16.0)

/**
 * The surfaces and container fills with the palette's colour in them.
 *
 * Only colourfulness is added. What can be read on what is a matter of tone,
 * and in the dark each surface keeps its tone or takes a darker one, so text is
 * never harder to read than it was. In the light the fills go from tone 90 to
 * 87, because so near white there is no colour to be had; every ink on them stays
 * over 4.5 to 1 (`PaletteColorSchemeTest`). A palette without colour (Black,
 * White, Monochrome) keeps its greys, except that in the dark a fill is never
 * deeper than tone 30: the cards here are at 24, and Black's fills, made for a
 * black page, sank into them. AMOLED never comes here.
 */
internal fun ColorScheme.withLivelySurfaces(dark: Boolean): ColorScheme {
    val fill = Hct.fromInt(primaryContainer.toArgb())
    if (fill.chroma < COLOURLESS) {
        if (!dark) return this
        fun Color.overCards(): Color {
            val now = Hct.fromInt(toArgb())
            return if (now.tone >= 30.0) this else recoloured(now.hue, now.chroma, 30.0)
        }
        return copy(
            primaryContainer = primaryContainer.overCards(),
            secondaryContainer = secondaryContainer.overCards(),
            tertiaryContainer = tertiaryContainer.overCards(),
        )
    }
    val own = Hct.fromInt(background.toArgb())
    // Next to grey a hue is noise; the palette's fill has a real one.
    val hue = if (own.chroma >= 4.0) own.hue else fill.hue
    fun Color.livelier(least: Double): Color {
        val now = Hct.fromInt(toArgb())
        return recoloured(now.hue, maxOf(now.chroma, least), if (dark) now.tone else minOf(now.tone, 87.0))
    }
    return surfacesIn(hue, pageChroma(fill.chroma, dark).coerceAtLeast(12.0), dark).copy(
        primaryContainer = primaryContainer.livelier(if (dark) 48.0 else 26.0),
        secondaryContainer = secondaryContainer.livelier(if (dark) 30.0 else 22.0),
        tertiaryContainer = tertiaryContainer.livelier(if (dark) 40.0 else 26.0),
    )
}

/**
 * The surfaces in [cover]'s colour, for a page whose accents are its cover's: one
 * album's buttons on another palette's coloured page would clash. A grey cover
 * makes calm pages; a colourless or pure black app keeps its own.
 */
internal fun ColorScheme.withSurfacesOf(cover: Color, dark: Boolean): ColorScheme {
    if (Hct.fromInt(background.toArgb()).chroma < 5.0) return this
    val seed = Hct.fromInt(cover.toArgb())
    return surfacesIn(seed.hue, pageChroma(seed.chroma, dark), dark)
}

private const val COLOURLESS = 8.0
