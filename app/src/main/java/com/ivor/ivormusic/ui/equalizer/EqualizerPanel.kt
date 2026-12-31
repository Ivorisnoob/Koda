package com.ivor.ivormusic.ui.equalizer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.equalizer.EqConfig
import com.ivor.ivormusic.data.equalizer.EqMath
import com.ivor.ivormusic.data.equalizer.EqPreset
import com.ivor.ivormusic.data.equalizer.EqSound
import com.ivor.ivormusic.data.equalizer.SavedEqCurve
import com.ivor.ivormusic.service.AudioOutput
import com.ivor.ivormusic.service.AudioOutputKind
import com.ivor.ivormusic.service.EqualizerControl
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.settings.SettingsCard
import com.ivor.ivormusic.ui.settings.SettingsControlRow
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.ui.settings.SettingsReveal
import com.ivor.ivormusic.ui.settings.SettingsRow
import com.ivor.ivormusic.ui.settings.SettingsSection
import com.ivor.ivormusic.ui.settings.SettingsToggleRow
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import java.util.UUID

/* ------------------------------------------------------------------ */
/* Where it opens                                                      */
/* ------------------------------------------------------------------ */

/** The equalizer in Settings, under Sound and quality. */
@Composable
internal fun EqualizerSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    remember(context) { EqualizerControl.start(context); true }
    SettingsDetailScaffold(title = stringResource(R.string.eq_title), onBack = onBack) {
        item { EqualizerEditorCard(curveHeight = 300.dp) }
        item { EqualizerPresets() }
        item { EqualizerHeadphones() }
        item { EqualizerOptions() }
    }
}

/**
 * The same equalizer over a player, so the song never has to be left. It
 * wears the player's palette, album colours included, on the page tone the
 * cards are made for.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqualizerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    remember(context) { EqualizerControl.start(context); true }
    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                stringResource(R.string.eq_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp),
            )
            EqualizerEditorCard(curveHeight = 250.dp)
            EqualizerPresets()
            EqualizerHeadphones()
            EqualizerOptions()
        }
    }
}

/** What is chosen, in a few words, for the rows that open the equalizer. */
@Composable
internal fun equalizerSummary(): String {
    val context = LocalContext.current
    remember(context) { EqualizerControl.start(context); true }
    val sound by EqualizerControl.sound.collectAsState()
    val config by EqualizerControl.config.collectAsState()
    if (!sound.enabled) return stringResource(R.string.eq_off)
    val curve = curveName(sound.bands, config)
    val headphone = sound.headphone?.name ?: return curve
    return if (sound.isFlat) headphone else stringResource(R.string.eq_summary_both, curve, headphone)
}

@Composable
private fun curveName(bands: List<Float>, config: EqConfig): String {
    config.saved.firstOrNull { it.bands == bands }?.let { return it.name }
    val preset = EqPreset.entries.firstOrNull { it.bands == bands }
    return stringResource(preset?.label ?: R.string.eq_custom)
}

private val EqPreset.label: Int
    get() = when (this) {
        EqPreset.FLAT -> R.string.eq_preset_flat
        EqPreset.BASS -> R.string.eq_preset_bass
        EqPreset.PUNCH -> R.string.eq_preset_punch
        EqPreset.WARM -> R.string.eq_preset_warm
        EqPreset.VOCAL -> R.string.eq_preset_vocal
        EqPreset.BRIGHT -> R.string.eq_preset_bright
        EqPreset.ELECTRONIC -> R.string.eq_preset_electronic
        EqPreset.ROCK -> R.string.eq_preset_rock
        EqPreset.ACOUSTIC -> R.string.eq_preset_acoustic
        EqPreset.QUIET -> R.string.eq_preset_quiet
        EqPreset.SPOKEN -> R.string.eq_preset_spoken
    }

private val AudioOutput.icon: ImageVector
    get() = when (kind) {
        AudioOutputKind.SPEAKER -> Icons.Rounded.Speaker
        AudioOutputKind.WIRED -> Icons.Rounded.Headphones
        AudioOutputKind.USB -> Icons.Rounded.Usb
        AudioOutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
        AudioOutputKind.OTHER -> Icons.Rounded.Devices
    }

@Composable
private fun outputName(output: AudioOutput): String = output.name.ifBlank {
    stringResource(
        when (output.kind) {
            AudioOutputKind.SPEAKER -> R.string.eq_output_speaker
            AudioOutputKind.WIRED -> R.string.eq_output_wired
            AudioOutputKind.USB -> R.string.eq_output_usb
            AudioOutputKind.BLUETOOTH -> R.string.eq_output_bluetooth
            AudioOutputKind.OTHER -> R.string.eq_output_other
        }
    )
}

/* ------------------------------------------------------------------ */
/* The curve                                                           */
/* ------------------------------------------------------------------ */

/**
 * What is playing where, the switch, the line, and the three things done to
 * it. Bending the line while the equalizer is off switches it on: reaching for
 * the sound is asking to hear it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EqualizerEditorCard(curveHeight: Dp) {
    val sound by EqualizerControl.sound.collectAsState()
    val config by EqualizerControl.config.collectAsState()
    val output by EqualizerControl.output.collectAsState()
    val haptics = rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    var naming by remember { mutableStateOf(false) }
    // Never left comparing by a sheet that closed under the finger.
    DisposableEffect(Unit) { onDispose { EqualizerControl.compare(false) } }

    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val badge by animateColorAsState(
                    if (sound.enabled) scheme.primary else scheme.surfaceContainerHighest, label = "eqBadge"
                )
                Box(
                    Modifier.size(46.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(badge),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        output.icon, contentDescription = null, modifier = Modifier.size(22.dp),
                        tint = if (sound.enabled) scheme.onPrimary else scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (sound.enabled) curveName(sound.bands, config) else stringResource(R.string.eq_off),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        outputName(output),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                val switchName = stringResource(R.string.eq_title)
                Switch(
                    checked = sound.enabled,
                    onCheckedChange = {
                        haptics.toggle(it)
                        EqualizerControl.set(sound.copy(enabled = it))
                    },
                    thumbContent = if (sound.enabled) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(SwitchDefaults.IconSize)) }
                    } else null,
                    modifier = Modifier.semantics { contentDescription = switchName },
                )
            }
            Spacer(Modifier.height(10.dp))
            EqualizerCurve(
                bands = sound.bands,
                headphone = sound.headphone,
                enabled = sound.enabled,
                onChange = { EqualizerControl.preview(EqualizerControl.sound.value.copy(bands = it, enabled = true)) },
                onCommit = { EqualizerControl.set(EqualizerControl.sound.value.copy(bands = it, enabled = true)) },
                modifier = Modifier.fillMaxWidth().height(curveHeight),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompareButton(
                    enabled = sound.enabled && (!sound.isFlat || sound.headphone != null),
                    modifier = Modifier.weight(1.6f),
                )
                EditorButton(
                    Icons.Rounded.RestartAlt, stringResource(R.string.eq_reset), enabled = !sound.isFlat,
                    modifier = Modifier.weight(1f),
                ) {
                    haptics.confirm()
                    EqualizerControl.set(sound.copy(bands = EqSound.FLAT_BANDS))
                }
                val known = sound.isFlat || config.saved.any { it.bands == sound.bands } ||
                    EqPreset.entries.any { it.bands == sound.bands }
                EditorButton(
                    Icons.Rounded.Add, stringResource(R.string.eq_save), enabled = !known, modifier = Modifier.weight(1f),
                ) { naming = true }
            }
        }
    }

    if (naming) {
        CurveNameDialog(
            initial = stringResource(R.string.eq_my_sound, config.saved.size + 1),
            onDismiss = { naming = false },
            onName = { name ->
                naming = false
                haptics.confirm()
                EqualizerControl.setConfig(
                    EqualizerControl.config.value.let {
                        it.copy(saved = it.saved + SavedEqCurve(UUID.randomUUID().toString(), name, sound.bands))
                    }
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorButton(
    icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = modifier.height(48.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Held down it plays the song as it was recorded, at the same loudness; let go and the sound is back. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CompareButton(enabled: Boolean, modifier: Modifier = Modifier) {
    val haptics = rememberKodaHaptics()
    val source = remember { MutableInteractionSource() }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        source.interactions.collect { event ->
            val now = when (event) {
                is PressInteraction.Press -> true
                is PressInteraction.Release, is PressInteraction.Cancel -> false
                else -> return@collect
            }
            held = now
            haptics.toggle(!now)
            EqualizerControl.compare(now)
        }
    }
    Button(
        onClick = {},
        enabled = enabled,
        interactionSource = source,
        shapes = ButtonDefaults.shapes(),
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = modifier.height(48.dp),
    ) {
        Text(
            stringResource(if (held) R.string.eq_comparing else R.string.eq_compare),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CurveNameDialog(
    initial: String, onDismiss: () -> Unit, onName: (String) -> Unit, onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (onDelete == null) R.string.eq_save_title else R.string.eq_edit_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                singleLine = true,
                label = { Text(stringResource(R.string.eq_name)) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(onClick = { onName(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.eq_save))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.eq_delete), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            }
        },
    )
}

/* ------------------------------------------------------------------ */
/* Presets                                                             */
/* ------------------------------------------------------------------ */

/** Every sound as a small picture of its own curve: the listener's first, then Koda's. */
@Composable
private fun EqualizerPresets() {
    val sound by EqualizerControl.sound.collectAsState()
    val config by EqualizerControl.config.collectAsState()
    val haptics = rememberKodaHaptics()
    var editing by remember { mutableStateOf<SavedEqCurve?>(null) }

    fun choose(bands: List<Float>) {
        haptics.confirm()
        EqualizerControl.set(sound.copy(bands = bands, enabled = true))
    }

    SettingsSection(title = stringResource(R.string.eq_section_presets)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(config.saved, key = { it.id }) { curve ->
                val selected = sound.enabled && curve.bands == sound.bands
                PresetCard(
                    name = curve.name, bands = curve.bands, selected = selected, mine = true,
                    onClick = { if (selected) editing = curve else choose(curve.bands) },
                    onLongClick = { haptics.longPress(); editing = curve },
                )
            }
            items(EqPreset.entries, key = { it.id }) { preset ->
                PresetCard(
                    name = stringResource(preset.label), bands = preset.bands,
                    // A saved copy of the same curve is the one that lights up.
                    selected = sound.enabled && preset.bands == sound.bands && config.saved.none { it.bands == sound.bands },
                    mine = false, onClick = { choose(preset.bands) },
                )
            }
        }
    }

    editing?.let { curve ->
        CurveNameDialog(
            initial = curve.name,
            onDismiss = { editing = null },
            onName = { name ->
                editing = null
                EqualizerControl.setConfig(EqualizerControl.config.value.let { c ->
                    c.copy(saved = c.saved.map { if (it.id == curve.id) it.copy(name = name) else it })
                })
            },
            onDelete = {
                editing = null
                haptics.confirm()
                EqualizerControl.setConfig(EqualizerControl.config.value.let { c ->
                    c.copy(saved = c.saved.filterNot { it.id == curve.id })
                })
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PresetCard(
    name: String, bands: List<Float>, selected: Boolean, mine: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        if (selected) 32.dp else 20.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "eqPresetCorner"
    )
    val container by animateColorAsState(if (selected) scheme.primary else scheme.surfaceContainer, label = "eqPreset")
    val ink = if (selected) scheme.onPrimary else scheme.onSurface
    val stroke = if (selected) scheme.onPrimary else if (mine) scheme.tertiary else scheme.primary
    Column(
        Modifier
            .size(width = 112.dp, height = 104.dp)
            .clip(RoundedCornerShape(corner))
            .background(container)
            .combinedClickable(
                role = Role.Button, onClick = onClick, onLongClick = onLongClick,
                onLongClickLabel = if (onLongClick != null) stringResource(R.string.eq_edit_title) else null,
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        MiniCurve(bands, stroke, Modifier.fillMaxWidth().weight(1f))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            // Tapping the chosen one of your own again opens it.
            if (mine && selected) Icon(Icons.Rounded.Edit, contentDescription = null, Modifier.size(14.dp), tint = ink)
        }
    }
}

private val MINI_FREQUENCIES = EqMath.logFrequencies(36)

@Composable
private fun MiniCurve(bands: List<Float>, color: Color, modifier: Modifier) {
    val points = remember(bands) { EqMath.response(EqMath.bandFilters(EqMath.solve(bands)), MINI_FREQUENCIES) }
    Canvas(modifier) {
        val inset = 2.dp.toPx()
        // The same scale on every card, so a bigger change looks bigger.
        fun y(db: Float) = size.height / 2 - (db / 10f).coerceIn(-1f, 1f) * (size.height / 2 - inset)
        drawLine(color.copy(alpha = 0.25f), Offset(0f, y(0f)), Offset(size.width, y(0f)), 1.dp.toPx(), StrokeCap.Round)
        val path = Path()
        points.forEachIndexed { i, db ->
            val x = inset + (size.width - 2 * inset) * i / (points.size - 1)
            if (i == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
        }
        drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/* ------------------------------------------------------------------ */
/* Headphones and options                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun EqualizerHeadphones() {
    val sound by EqualizerControl.sound.collectAsState()
    val output by EqualizerControl.output.collectAsState()
    var picking by remember { mutableStateOf(false) }
    SettingsSection(title = stringResource(R.string.eq_section_headphones)) {
        SettingsCard {
            val headphone = sound.headphone
            SettingsRow(
                icon = Icons.Rounded.Headphones,
                title = headphone?.name ?: stringResource(R.string.eq_headphone_choose),
                subtitle = when {
                    headphone == null && output.name.isNotBlank() ->
                        stringResource(R.string.eq_headphone_choose_connected, output.name)
                    headphone == null -> stringResource(R.string.eq_headphone_choose_sub)
                    headphone.source.isBlank() -> stringResource(R.string.eq_headphone_pasted)
                    else -> stringResource(R.string.eq_headphone_source, headphone.source)
                },
                onClick = { picking = true },
                showChevron = true,
            )
        }
    }
    if (picking) HeadphonePicker(
        current = sound.headphone,
        deviceName = output.name.takeIf { output.kind == AudioOutputKind.BLUETOOTH || output.kind == AudioOutputKind.USB }.orEmpty(),
        onDismiss = { picking = false },
        onChoose = { profile ->
            picking = false
            val now = EqualizerControl.sound.value
            EqualizerControl.set(now.copy(headphone = profile, enabled = now.enabled || profile != null))
        },
    )
}

@Composable
private fun EqualizerOptions() {
    val sound by EqualizerControl.sound.collectAsState()
    val config by EqualizerControl.config.collectAsState()
    val output by EqualizerControl.output.collectAsState()
    SettingsSection(title = stringResource(R.string.eq_section_options)) {
        SettingsCard {
            SettingsToggleRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = stringResource(R.string.eq_auto_level),
                subtitle = stringResource(R.string.eq_auto_level_sub),
                enabled = sound.autoLevel,
                onToggle = { EqualizerControl.set(sound.copy(autoLevel = it)) },
            )
            SettingsReveal(visible = !sound.autoLevel) {
                SettingsControlRow(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.eq_level),
                    subtitle = stringResource(R.string.eq_db, gainText(sound.level)),
                ) { modifier ->
                    Slider(
                        value = sound.level,
                        onValueChange = {
                            val value = if (abs(it) < 0.4f) 0f else (it * 2).roundToInt() / 2f
                            EqualizerControl.preview(EqualizerControl.sound.value.copy(level = value))
                        },
                        onValueChangeFinished = { EqualizerControl.set(EqualizerControl.sound.value) },
                        valueRange = EqSound.LEVEL_RANGE,
                        modifier = modifier,
                    )
                }
            }
            SettingsToggleRow(
                icon = Icons.Rounded.Devices,
                title = stringResource(R.string.eq_per_output),
                subtitle = if (config.perOutput) stringResource(R.string.eq_per_output_on, outputName(output))
                else stringResource(R.string.eq_per_output_sub),
                enabled = config.perOutput,
                onToggle = { EqualizerControl.setConfig(config.copy(perOutput = it)) },
            )
            if (com.ivor.ivormusic.ui.settings.LocalVideosOn.current) SettingsToggleRow(
                icon = Icons.Rounded.SmartDisplay,
                title = stringResource(R.string.eq_videos),
                subtitle = stringResource(R.string.eq_videos_sub),
                enabled = config.videos,
                onToggle = { EqualizerControl.setConfig(config.copy(videos = it)) },
            )
        }
    }
}
