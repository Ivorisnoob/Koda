package com.ivor.ivormusic.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ShaderLayer
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoShaderPreset
import com.ivor.ivormusic.ui.video.CustomShaderDialogs
import com.ivor.ivormusic.ui.video.CustomShaderRows
import com.ivor.ivormusic.ui.video.ShaderPictureSliders
import com.ivor.ivormusic.ui.video.icon
import com.ivor.ivormusic.ui.video.rememberCustomShaderActions
import com.ivor.ivormusic.util.rememberKodaHaptics

/**
 * Video shaders: the switch that builds players with the shader stage, and,
 * once it is on, the preset, the picture sliders and the custom shaders.
 *
 * Read and written through the page's own `ThemePreferences`, as the video
 * player's page is. The player follows the stored value, so a preset chosen
 * here reaches a video still open in the mini player; only the switch itself
 * waits for the next video, which is what the note under it says.
 */
@Composable
internal fun VideoShaderSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val prefs = remember(context) { ThemePreferences(context) }
    val shaders by prefs.videoShaders.collectAsState()
    val customShaders = rememberCustomShaderActions(shaders, prefs::setVideoShaders)
    CustomShaderDialogs(shaders, customShaders)

    SettingsDetailScaffold(
        title = stringResource(R.string.sp_video_shaders),
        onBack = onBack
    ) {
        item {
            SettingsCard {
                SettingsToggleRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.sp_video_shaders),
                    subtitle = stringResource(
                        if (shaders.masterEnabled) {
                            R.string.sp_video_shaders_sub_on
                        } else {
                            R.string.sp_video_shaders_sub_off
                        }
                    ),
                    enabled = shaders.masterEnabled,
                    onToggle = { prefs.setVideoShaders(shaders.copy(masterEnabled = it)) },
                    explanation = stringResource(R.string.si_video_shaders)
                )
            }
            SettingsFootnote(
                icon = Icons.Rounded.Info,
                text = stringResource(R.string.sp_video_shaders_note)
            )
        }

        if (shaders.masterEnabled) {
            item {
                SettingsSection(title = stringResource(R.string.sp_video_shaders_presets)) {
                    // Two to a row, a row as tall as its taller tile, so a
                    // description that wraps at a large font is never cut.
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.ivor.ivormusic.ui.video.ShaderCombineHint(settings = shaders)
                        (VideoShaderPreset.entries - VideoShaderPreset.CUSTOM).chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { preset ->
                                    val position = shaders.layers.indexOfFirst { it.preset == preset }
                                    val selected = if (preset == VideoShaderPreset.NONE) {
                                        shaders.layers.isEmpty()
                                    } else {
                                        position >= 0
                                    }
                                    val stacks = preset != VideoShaderPreset.NONE
                                    PresetTile(
                                        preset = preset,
                                        selected = selected,
                                        order = if (shaders.isCombined && position >= 0) position + 1 else null,
                                        onClick = {
                                            if (!selected || shaders.isCombined) {
                                                haptics.confirm()
                                                customShaders.apply { it.withOnly(preset) }
                                            }
                                        },
                                        onLongClickLabel = if (stacks) {
                                            stringResource(
                                                if (position >= 0) R.string.vs_layer_remove else R.string.vs_layer_add
                                            )
                                        } else {
                                            null
                                        },
                                        onLongClick = if (stacks) {
                                            {
                                                if (shaders.canAdd(ShaderLayer(preset))) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    customShaders.apply { it.withToggled(ShaderLayer(preset)) }
                                                } else {
                                                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (shaders.showsStrengths) {
                item {
                    SettingsCard {
                        // Nothing to draw a drag on here: stored on release.
                        com.ivor.ivormusic.ui.video.ShaderLayerStrengths(
                            settings = shaders,
                            onPreview = {},
                            onChange = prefs::setVideoShaders,
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, end = 14.dp, bottom = 6.dp)
                        )
                    }
                }
            }

            if (shaders.savedLooks.isNotEmpty() || shaders.isEffectActive) {
                item {
                    com.ivor.ivormusic.ui.video.SavedShaderLooks(
                        settings = shaders,
                        onChange = prefs::setVideoShaders,
                        onApply = { look -> customShaders.apply { it.applying(look) } },
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.sp_video_shaders_picture)) {
                    SettingsCard {
                        Column(modifier = Modifier.padding(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 6.dp)) {
                            // Nothing to draw a drag on here, so only the
                            // release is stored and the player picks it up.
                            ShaderPictureSliders(
                                settings = shaders,
                                onPreview = {},
                                onChange = prefs::setVideoShaders
                            )
                            TextButton(
                                onClick = {
                                    haptics.confirm()
                                    prefs.setVideoShaders(shaders.withNeutralPicture())
                                },
                                enabled = !shaders.isPictureNeutral,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.vs_reset_picture),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.sp_video_shaders_custom)) {
                    SettingsCard { CustomShaderRows(shaders, customShaders) }
                    SettingsFootnote(
                        icon = Icons.Rounded.Info,
                        text = stringResource(R.string.vs_custom_sub)
                    )
                }
            }
        }
    }
}

/**
 * A preset on the Video shaders page: its icon, its name and what it does.
 *
 * The chosen one fills with the accent and squares off, the selection the
 * player's tiles use, and the badge under its icon blooms from a circle into a
 * cookie. The badge is morphed in the draw phase, so choosing a preset redraws
 * two tiles and recomposes nothing around them.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PresetTile(
    preset: VideoShaderPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Where the look sits in a stack, 1 first; null when it is not in one. */
    order: Int? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "presetTilePress"
    )
    val corner by animateDpAsState(
        targetValue = if (selected) 18.dp else 28.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "presetTileCorner"
    )
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "presetTileContainer"
    )
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val badge by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "presetTileBadge"
    )
    val glyph by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "presetTileGlyph"
    )
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val bloom by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "presetTileBloom"
    )

    val tileShape = RoundedCornerShape(corner)
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(tileShape)
            .semantics { this.selected = selected }
            .combinedClickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel
            ),
        shape = tileShape,
        color = container,
        contentColor = content
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = 40f * bloom
                            // The spring overshoots; a morph is only defined from 0 to 1.
                            shape = BadgeMorph(morph, bloom.coerceIn(0f, 1f))
                            clip = true
                        }
                        .background(badge)
                )
                Icon(
                    imageVector = preset.icon,
                    contentDescription = null,
                    tint = glyph,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                // In a stack the tile names its place in it.
                text = if (order != null) "$order. ${stringResource(preset.titleRes)}" else stringResource(preset.titleRes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(preset.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    LocalContentColor.current.copy(alpha = 0.82f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/** A [Morph] between two unit-square Material shapes, stretched to the badge. */
private class BadgeMorph(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress).asComposePath()
        val matrix = Matrix()
        matrix.scale(size.width, size.height)
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/** The shader stage in a word, for the Customization row that opens this page. */
@Composable
internal fun videoShadersSummary(): String {
    val context = LocalContext.current
    val shaders by remember(context) { ThemePreferences(context) }.videoShaders.collectAsState()
    return if (!shaders.masterEnabled) {
        stringResource(R.string.cz_video_shaders_off)
    } else {
        com.ivor.ivormusic.ui.video.shaderLookName(shaders)
    }
}
