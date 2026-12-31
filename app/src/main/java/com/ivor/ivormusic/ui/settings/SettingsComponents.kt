package com.ivor.ivormusic.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.ivor.ivormusic.ui.components.LocalInSegmentedColumn
import com.ivor.ivormusic.ui.components.SegmentedColumn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.ivor.ivormusic.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared building blocks for the settings hub and its detail pages.
 *
 * These replace the dozen near-identical `Expressive*ToggleItem` composables the
 * settings screen used to carry, which differed from each other only by icon,
 * title and subtitle. Colors are resolved from the theme here instead of being
 * threaded in as parameters, because every call site passed the same three
 * roles - only the destructive rows ever wanted something else, and those say so
 * with [SettingsRowDefaults.destructiveTint].
 */

/**
 * What one hold-to-explain gesture surfaces: the row's own icon and title over
 * a longer explanation than a subtitle has room for.
 *
 * Rows do not host the dialog themselves - a dialog owned by a row dies with
 * the page transition (the same reason SettingsScreen hosts every other
 * dialog), so rows hand the request up through [LocalSettingsInfoSink] and the
 * screen shows one dialog for all of them.
 */
internal data class SettingsInfoData(
    val icon: ImageVector,
    val title: String,
    val text: String,
)

/**
 * Where a long-pressed row sends its explanation. Null when no host is around
 * (a row reused outside the settings screen), in which case the gesture simply
 * does not exist rather than crashing.
 */
internal val LocalSettingsInfoSink =
    staticCompositionLocalOf<((SettingsInfoData) -> Unit)?> { null }

/**
 * The dialog behind every hold-to-explain gesture, in the house dialog style:
 * icon box, centered title, one dismiss action.
 */
@Composable
internal fun SettingsInfoDialog(
    info: SettingsInfoData,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = info.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        },
        title = {
            Text(
                text = info.title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Text(
                text = info.text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.si_got_it), fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

object SettingsRowDefaults {
    /**
     * Tint for rows whose action is hard to take back (clear the cache, sign
     * out) or that report a problem the user has to leave the app to fix.
     */
    val destructiveTint: Color
        @Composable get() = MaterialTheme.colorScheme.error
}

@Composable
internal fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    // No entrance animation on purpose: these live in a LazyColumn, which
    // recomposes items as they scroll into view - any enter animation replays
    // on every scroll and makes the cards look like they're "loading".
    Column {
        Text(
            text = title,
            // The accent, not a grey: the headings are where a settings page
            // shows the palette it is wearing.
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, bottom = 10.dp)
        )
        content()
    }
}

/**
 * A card of settings rows, drawn as a Material 3 Expressive segmented list -
 * the Android 16 Settings look (see [SegmentedColumn]). Done here rather than
 * by giving every row its index and count, because the cards take arbitrary
 * content across a dozen pages.
 */
@Composable
internal fun SettingsCard(
    content: @Composable ColumnScope.() -> Unit
) {
    // The card used to pad everything 6dp; each segment keeps that inset
    // horizontally, so rows and the custom choosers, sliders and info blocks
    // inside cards sit exactly where they did.
    SegmentedColumn(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentInset = 6.dp,
        content = content
    )
}

/**
 * Icon + title/subtitle row that opens something else - a dialog, a page, an
 * Android settings screen. [showChevron] is for the ones that navigate; leave it
 * off for rows that act in place.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
    showChevron: Boolean = false,
    /** Long-press explanation. Null keeps the row a plain tap target. */
    explanation: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "rowScale"
    )
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val infoSink = LocalSettingsInfoSink.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .settingsJumpTarget(title)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.subtle()
                    onClick()
                },
                onLongClick = if (explanation != null && infoSink != null) {
                    {
                        haptics.longPress()
                        infoSink(SettingsInfoData(icon, title, explanation))
                    }
                } else null
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsRowIcon(icon = icon, tint = tint)

        Spacer(modifier = Modifier.width(16.dp))

        SettingsRowText(title, subtitle, Modifier.weight(1f), titleColor)

        if (showChevron) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Icon + title/subtitle row with a switch. The whole row is the hit target, not
 * just the switch. An unavailable row (the phone cannot do it) is drawn
 * disabled and ignores taps; its long-press explanation still works, and the
 * subtitle is where it should say why.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
    /** Long-press explanation. Null keeps the row a plain toggle. */
    explanation: String? = null,
    available: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "toggleScale"
    )
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val infoSink = LocalSettingsInfoSink.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .settingsJumpTarget(title)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (available) {
                        haptics.toggle(!enabled)
                        onToggle(!enabled)
                    }
                },
                onLongClick = if (explanation != null && infoSink != null) {
                    {
                        haptics.longPress()
                        infoSink(SettingsInfoData(icon, title, explanation))
                    }
                } else null
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Material's disabled content: 38% of the colour it would have had.
        val contentAlpha = if (available) 1f else 0.38f
        SettingsRowIcon(
            icon = icon,
            tint = tint.copy(alpha = tint.alpha * contentAlpha),
            on = enabled
        )

        Spacer(modifier = Modifier.width(16.dp))

        SettingsRowText(title, subtitle, Modifier.weight(1f).padding(end = 12.dp), alpha = contentAlpha)

        Switch(
            checked = enabled,
            onCheckedChange = {
                haptics.toggle(it)
                onToggle(it)
            },
            enabled = available,
            thumbContent = if (enabled) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
            } else null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = tint,
                checkedIconColor = tint,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                uncheckedBorderColor = Color.Transparent,
                checkedBorderColor = Color.Transparent
            )
        )
    }
}

/**
 * The colours of a connected choice button on a settings card.
 *
 * [scar] Never leave a `ToggleButton` on a card to its defaults. The default
 * unselected container is a surface tone, and the card under it is one too, so
 * the unselected buttons vanish into the row and only the chosen one reads as
 * a button. Unselected is a tenth of the accent, which shows on every card
 * tone, light, dark and AMOLED; selected is the full accent.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun settingsChoiceButtonColors() = androidx.compose.material3.ToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
    checkedContainerColor = MaterialTheme.colorScheme.tertiary,
    contentColor = MaterialTheme.colorScheme.onSurface,
    checkedContentColor = MaterialTheme.colorScheme.onTertiary
)

/** The name of a setting over the line that explains it, the same on every row. */
@Composable
private fun SettingsRowText(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
    alpha: Float = 1f,
) {
    Column(modifier) {
        Text(
            text = title,
            color = titleColor.copy(alpha = titleColor.alpha * alpha),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (subtitle.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

/**
 * True on a page wide enough for a setting's name and its choices to share a
 * line. Set by [SettingsDetailScaffold] from the page's own width, so it is the
 * pane that counts and not the window.
 */
internal val LocalSettingsWide = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Icon, title and subtitle for a setting whose control is not a switch, with
 * [control] under it, or beside it on a wide page when [besideWhenWide]. The
 * heading is what a search jumps to and what a hold explains.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    explanation: String? = null,
    besideWhenWide: Boolean = false,
    control: @Composable (Modifier) -> Unit,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val infoSink = LocalSettingsInfoSink.current
    val hold = if (explanation != null && infoSink != null) Modifier.combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
        onLongClick = {
            haptics.longPress()
            infoSink(SettingsInfoData(icon, title, explanation))
        }
    ) else Modifier
    val outer = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .settingsJumpTarget(title)
        .then(hold)
        .padding(horizontal = 16.dp, vertical = 14.dp)
    val heading: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            SettingsRowIcon(icon = icon, tint = tint)
            Spacer(modifier = Modifier.width(16.dp))
            SettingsRowText(title, subtitle, Modifier.weight(1f))
        }
    }
    if (besideWhenWide && LocalSettingsWide.current) {
        Row(outer, verticalAlignment = Alignment.CenterVertically) {
            heading(Modifier.weight(1f))
            Spacer(modifier = Modifier.width(24.dp))
            control(Modifier)
        }
    } else {
        Column(outer) {
            heading(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
            control(Modifier.fillMaxWidth())
        }
    }
}

/**
 * A setting with a handful of answers, all on show: icon, title and subtitle
 * over one row of connected buttons, or beside it on a wide page. For two to
 * four short labels; five or more go in [SettingsChipsRow].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
    explanation: String? = null,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val wide = LocalSettingsWide.current
    SettingsControlRow(icon, title, subtitle, tint, explanation, besideWhenWide = true) { modifier ->
        Row(
            modifier = if (wide) Modifier.width((labels.size * 112).coerceAtMost(400).dp) else modifier,
            horizontalArrangement = Arrangement.spacedBy(
                androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween
            )
        ) {
            labels.forEachIndexed { index, label ->
                androidx.compose.material3.ToggleButton(
                    checked = selectedIndex == index,
                    onCheckedChange = {
                        if (selectedIndex != index) {
                            haptics.confirm()
                            onSelect(index)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    // Four labels on a narrow phone need the room the default
                    // padding takes.
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    colors = settingsChoiceButtonColors(),
                    shapes = when (index) {
                        0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                        labels.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                ) {
                    Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Several short answers that wrap onto as many lines as they need: a set of
 * things to show or hide, or one choice out of five or more. A run of switches
 * that differ only by name reads better as one of these.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsChipsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    labels: List<String>,
    isSelected: (Int) -> Boolean,
    onClick: (Int) -> Unit,
    explanation: String? = null,
    isAvailable: (Int) -> Boolean = { true },
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    SettingsControlRow(icon, title, subtitle, explanation = explanation) { modifier ->
        androidx.compose.foundation.layout.FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            labels.forEachIndexed { index, label ->
                val selected = isSelected(index)
                androidx.compose.material3.ToggleButton(
                    checked = selected,
                    onCheckedChange = {
                        haptics.confirm()
                        onClick(index)
                    },
                    enabled = isAvailable(index),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    colors = settingsChoiceButtonColors(),
                ) {
                    if (selected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(text = label, maxLines = 1)
                }
            }
        }
    }
}

/** Whether videos are on. While they are off, a page leaves out every row about them. */
internal val LocalVideosOn = androidx.compose.runtime.compositionLocalOf { true }

/** The switch for videos, the same one on Basics and on the Home screen page. */
@Composable
internal fun VideosSwitchRow(onToggle: (Boolean) -> Unit) {
    SettingsToggleRow(
        icon = Icons.Rounded.SmartDisplay,
        title = stringResource(R.string.st_group_video),
        subtitle = stringResource(R.string.st_videos_sub),
        enabled = LocalVideosOn.current,
        onToggle = onToggle,
        explanation = stringResource(R.string.si_videos)
    )
}

/** A row that belongs to the switch above it and only exists while that is on. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsReveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
            expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
            shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec())
    ) { content() }
}

/**
 * The 48dp tinted icon box every settings row leads with. [shape] lets the hub
 * give each category a die-cut identity (the player-style-wheel language);
 * detail rows keep the default squircle so pages read calmer than the hub.
 */
@Composable
private fun SettingsRowIcon(
    icon: ImageVector,
    tint: Color,
    shape: Shape = RoundedCornerShape(14.dp),
    /** For a switch: the tile fills with the accent while on and goes quiet while off. */
    on: Boolean? = null
) {
    // A solid tonal tile rather than the tint at 12%: a filled container
    // carries the palette where a wash barely shows it. The tint names the
    // role, and the tile takes that role's container pair; anything else
    // (a brand colour, a muted row) keeps the wash it had.
    val scheme = MaterialTheme.colorScheme
    val solid = tint.copy(alpha = 1f)
    val (container, glyph) = when {
        on == false -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        on == true && solid == scheme.primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        else -> when (solid) {
            scheme.primary, scheme.secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
            scheme.tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            scheme.error -> scheme.errorContainer to scheme.onErrorContainer
            else -> solid.copy(alpha = 0.12f) to solid
        }
    }
    // A disabled row arrives with its tint faded; the tile fades with it.
    val fade = tint.alpha
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(container.copy(alpha = container.alpha * fade)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = glyph.copy(alpha = glyph.alpha * fade),
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
internal fun SettingsDivider() {
    // Inside a segmented card the gap is the separator; drawing nothing also
    // measures to nothing, so the card skips this child entirely.
    if (LocalInSegmentedColumn.current) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    )
}

/**
 * One category on the settings hub. [value] is the live state of whatever lives
 * inside, so the hub can be read without opening every page - that is the whole
 * point of splitting the screen up, and a row without it is a worse version of
 * the flat list it replaced.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsHubRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
    iconShape: Shape = RoundedCornerShape(14.dp),
    /** Long press explains what the category holds without opening it. */
    explanation: String? = null,
    /**
     * The category open in the detail pane beside the hub, on a window wide
     * enough for both. Never true on a phone, where the page covers the hub.
     */
    selected: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "hubScale"
    )
    val selectedFill by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "hubSelected"
    )
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val infoSink = LocalSettingsInfoSink.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .background(selectedFill)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = if (explanation != null && infoSink != null) {
                    {
                        haptics.longPress()
                        infoSink(SettingsInfoData(icon, title, explanation))
                    }
                } else null
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsRowIcon(icon = icon, tint = tint, shape = iconShape)

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * False while a top-level page is drawn in the detail pane beside the hub:
 * there is nothing to go back to when the list is on screen next to it, and an
 * arrow that only re-selects the first category reads as broken. Nested pages
 * (everything under Customization) keep theirs, which returns to their parent.
 */
internal val LocalSettingsDetailShowsBack = androidx.compose.runtime.compositionLocalOf { true }

/**
 * Room left under the last row of the hub and of every page, so it can scroll
 * clear of the floating mini player (and the navigation bar under it) instead
 * of sitting behind it. Reserved whether or not anything is playing: the mini
 * player can appear while a page is open, and the list should not jump when it
 * does. Matches the clearance other full-screen routes (Stats) use.
 */
internal val SettingsMiniPlayerClearance = 160.dp

/**
 * Chrome shared by every settings detail page: the back-to-hub bar plus the
 * scrolling body. Pages supply `item { }` blocks so long lists (the palette of
 * player styles, a folder list) still recycle.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsDetailScaffold(
    title: String,
    onBack: () -> Unit,
    /**
     * Drawn between the top bar and the list, and it does not scroll.
     *
     * For a page whose whole job is judging one thing while you change it - the
     * app icon, where the controls run past a screen and the preview is the
     * point - a header inside the list scrolls off exactly when it starts being
     * needed. Most pages want nothing here.
     */
    header: (@Composable () -> Unit)? = null,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    itemSpacing: androidx.compose.ui.unit.Dp = 20.dp,
    content: LazyListScope.() -> Unit
) {
    // Large at the top of the page and an ordinary bar once it scrolls. A page
    // with a pinned header keeps the ordinary bar: the header needs the room.
    val collapsing = header == null && LocalSettingsDetailShowsBack.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { listState.canScrollForward || listState.canScrollBackward }
    )
    var pageWidth by remember { mutableIntStateOf(0) }
    val wide = with(androidx.compose.ui.platform.LocalDensity.current) { pageWidth.toDp() } >= 640.dp
    CompositionLocalProvider(LocalSettingsWide provides wide) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { pageWidth = it.width }
            .then(if (collapsing) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier)
    ) {
        val barTitle: @Composable () -> Unit = {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val barBack: @Composable () -> Unit = {
            if (LocalSettingsDetailShowsBack.current) IconButton(
                onClick = onBack,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
        }
        val barColors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent
        )
        val barModifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
        if (collapsing) MediumFlexibleTopAppBar(
            title = barTitle, navigationIcon = barBack, colors = barColors,
            scrollBehavior = scrollBehavior, modifier = barModifier
        ) else TopAppBar(
            title = barTitle, navigationIcon = barBack, colors = barColors, modifier = barModifier
        )

        if (header != null) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                header()
            }
        }

        // A plain holder, not state: it changes on every layout and nothing
        // draws from it; only a search jump reads it.
        val listCoordinates = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
        SettingsJumpEffect(listState = listState, listCoordinates = { listCoordinates[0] })
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(Modifier.onGloballyPositioned { listCoordinates[0] = it }),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = SettingsMiniPlayerClearance
            ),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(itemSpacing)
        ) {
            content()
        }
    }
    }
}
