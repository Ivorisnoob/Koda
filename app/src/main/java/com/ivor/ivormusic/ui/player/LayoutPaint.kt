package com.ivor.ivormusic.ui.player

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.ivor.ivormusic.data.playerlayout.BackgroundPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The user's own colours in a custom layout: the one place the player draws a
// colour that is not from its scheme, because someone chose it.

/** Black or white, whichever reads better on a ground this bright. */
internal fun readableOn(luminance: Float): Color = if (luminance > 0.179f) Color.Black else Color.White

internal fun BackgroundPaint.gradientColors(scheme: ColorScheme): List<Color> =
    if (colors.isEmpty()) listOf(scheme.primaryContainer, scheme.tertiaryContainer) else colors.map(::Color)

/** The colours edge to edge at the paint's angle, whatever shape they fill. */
internal fun gradientBrush(colors: List<Color>, angle: Float): Brush {
    if (colors.size == 1) return SolidColor(colors.first())
    val turn = angle * PI.toFloat() / 180f
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val along = Offset(sin(turn), -cos(turn))
            val reach = along * ((abs(size.width * along.x) + abs(size.height * along.y)) / 2f)
            val middle = Offset(size.width / 2f, size.height / 2f)
            return LinearGradientShader(middle - reach, middle + reach, colors)
        }
    }
}

/**
 * The scheme with [own] where its accents were, so every piece that draws in
 * an accent, a player's own pieces included, takes the picked colour without
 * knowing it was picked. [solid] keeps containers the exact colour, for a
 * plate that is the colour and not a tint of it.
 */
internal fun ColorScheme.paintedWith(own: Color, solid: Boolean): ColorScheme {
    val onOwn = readableOn(own.luminance())
    val container = if (solid) own else lerp(surface, own, 0.38f)
    val onContainer = readableOn(container.luminance())
    return copy(
        primary = own,
        onPrimary = onOwn,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = own,
        onSecondary = onOwn,
        secondaryContainer = container,
        onSecondaryContainer = onContainer,
        tertiary = own,
        onTertiary = onOwn,
        tertiaryContainer = container,
        onTertiaryContainer = onContainer,
    )
}
