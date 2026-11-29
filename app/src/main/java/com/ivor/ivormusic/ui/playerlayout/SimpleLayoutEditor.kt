package com.ivor.ivormusic.ui.playerlayout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutHistory
import com.ivor.ivormusic.data.playerlayout.LayoutPart
import com.ivor.ivormusic.data.playerlayout.LayoutParts
import com.ivor.ivormusic.data.playerlayout.LayoutPreset
import com.ivor.ivormusic.data.playerlayout.PlayerLayout
import com.ivor.ivormusic.data.playerlayout.PlayerLayoutPresets
import com.ivor.ivormusic.data.playerlayout.PlayerLayoutStore
import com.ivor.ivormusic.data.playerlayout.SnapRect
import com.ivor.ivormusic.ui.player.CustomPlayerCanvas
import com.ivor.ivormusic.ui.player.LayoutBlockPreview
import com.ivor.ivormusic.ui.player.LayoutBlocks
import com.ivor.ivormusic.ui.player.LayoutHost
import com.ivor.ivormusic.ui.player.LocalMotionArtwork
import com.ivor.ivormusic.ui.player.LocalPlayerMiniature
import com.ivor.ivormusic.ui.player.PlayerViewModel
import com.ivor.ivormusic.ui.player.areaInsetsPx
import com.ivor.ivormusic.ui.player.playerStyleLabel
import com.ivor.ivormusic.ui.player.rememberArtworkColorScheme
import com.ivor.ivormusic.ui.player.rememberLayoutInk
import com.ivor.ivormusic.util.rememberKodaHaptics

/** How tall a part's preview is; its width follows the part's shape. */
private val PART_TILE_HEIGHT = 96.dp

/**
 * The simple editor, where a custom player starts: the player as it is, cut
 * into the parts a listener would name (album art, song info, seek bar,
 * controls, the top bar, the extra buttons), and for the part picked, that
 * part as each of the nine players draws it. A pick swaps the part whole.
 *
 * Nothing here can be moved, resized or removed, so nothing can be put out
 * of reach: a swapped part keeps the other player's own arrangement and is
 * fitted into the room the old one had ([LayoutParts.withPartFrom]). Placing
 * pieces freely is Advanced mode ([PlayerLayoutEditor]), one button away and
 * handed this draft; its Cancel comes back here.
 *
 * Every player is read off the real thing in the background as the editor
 * opens ([StyleCaptureQueue]), the one being edited first, so its parts are
 * the real pieces on this phone. A new layout waits for its own player.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SimpleLayoutEditor(
    request: LayoutEditorRequest,
    viewModel: PlayerViewModel,
    /** Leaves the editor, with the layout it saved, or null when nothing was. */
    onClose: (savedId: String?) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val haptics = rememberKodaHaptics()
    val store = remember(context) { PlayerLayoutStore(context) }
    val prefs = remember(context) { ThemePreferences(context) }
    val ambientBackground by prefs.ambientBackground.collectAsState()
    val artworkColors by prefs.playerArtworkColors.collectAsState()
    val song by viewModel.currentSong.collectAsState()

    val edit = request as? LayoutEditorRequest.Edit
    val new = request as? LayoutEditorRequest.New
    val existing = remember(request) {
        edit?.let { e -> store.layouts.value.firstOrNull { it.id == e.layoutId } }
    }
    val startPreset = new?.preset ?: LayoutPreset.CLASSIC
    val presetNames = LayoutPreset.entries.associateWith { it.label() }

    /** A new layout is named after what it started from. */
    fun nameFor(preset: LayoutPreset, id: String?): String = uniqueLayoutName(
        presetNames.getValue(preset),
        store.layouts.value.filter { it.id != id }.map { it.name }
    )

    // Null while a new layout waits for its own player to be read.
    var draft by remember(request) {
        mutableStateOf(
            edit?.draft ?: new?.draft ?: existing ?: startPreset.takeUnless { it.isCaptured }?.let { preset ->
                PlayerLayoutPresets.build(preset, nameFor(preset, null))
            }
        )
    }
    // A new layout is named after what it started from until someone names it.
    var renamed by remember(request) { mutableStateOf(existing != null || new?.draft != null) }
    val history = remember(request) { LayoutHistory() }
    var historyVersion by remember { mutableIntStateOf(0) }
    var selectedPart by remember(request) { mutableStateOf<LayoutPart?>(null) }
    var showStartFrom by remember(request) { mutableStateOf(new?.choose == true && new.draft == null) }
    var showBackground by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val dirty = existing == null || draft != existing

    fun commit(updated: PlayerLayout) {
        val before = draft ?: return
        if (updated == before) return
        history.record(before)
        draft = updated
        historyVersion++
    }

    // Every player, read off the real thing, the one being edited first.
    // Read again for a new song, since a title's length moves the pieces.
    val captured = remember(song?.id) { mutableStateMapOf<LayoutPreset, List<LayoutBlock>>() }
    val queue = remember(song?.id) {
        val players = LayoutPreset.entries.filter { it.isCaptured }
        listOf(startPreset).filter { it in players } + players.filter { it != startPreset }
    }

    val geometry = rememberPlayerCanvasGeometry()
    val canvasSize = geometry.size
    val safeArea = geometry.safeArea
    val insets = areaInsetsPx(safeArea, direction, density)
    val areaWidthPx = with(density) { canvasSize.width.toPx() } - insets.left - insets.right
    val areaHeightPx = with(density) { canvasSize.height.toPx() } - insets.top - insets.bottom
    val areaWidthDp = with(density) { areaWidthPx.toDp() }
    val areaHeightDp = with(density) { areaHeightPx.toDp() }
    val aspect = if (areaHeightPx > 0f) areaWidthPx / areaHeightPx else 0f

    val playerScheme = rememberArtworkColorScheme(
        enabled = artworkColors,
        albumArtUri = song?.albumArtUri?.toString() ?: song?.thumbnailUrl,
        base = MaterialTheme.colorScheme
    )
    val host = remember(viewModel) {
        LayoutHost(
            viewModel = viewModel,
            interactive = false,
            onAction = {},
            onArtistClick = {},
            lyricsOpen = false,
            sleepTimerActive = false,
            swipeToSkip = null,
        )
    }

    val current = draft
    val parts = remember(current) { current?.let { LayoutParts.partsOf(it.blocks) } ?: emptyMap() }
    val part = selectedPart?.takeIf { it in parts } ?: parts.keys.firstOrNull()

    fun save() {
        val layout = draft ?: return
        store.save(layout.copy(name = layout.name.ifBlank { nameFor(startPreset, layout.id) }))
        store.setActive(layout.id)
        prefs.setPlayerStyle(PlayerStyle.CUSTOM)
        haptics.confirm()
        onClose(layout.id)
    }

    fun openAdvanced() {
        val layout = draft ?: return
        val back = when (request) {
            is LayoutEditorRequest.Edit -> request.copy(draft = layout)
            is LayoutEditorRequest.New -> request.copy(draft = layout, choose = false)
            else -> request
        }
        PlayerLayoutEditorBus.open(
            LayoutEditorRequest.Advanced(
                layoutId = existing?.id,
                draft = layout,
                back = back,
                fromGallery = request.fromGallery,
            )
        )
    }

    fun startFrom(preset: LayoutPreset, blocks: List<LayoutBlock>) {
        val base = draft
        val fresh = blocks.map { it.copy(id = PlayerLayout.newId()) }
        val name = if (renamed && base != null) base.name else nameFor(preset, base?.id)
        val updated = (base ?: PlayerLayout(id = PlayerLayout.newId(), name = name)).copy(
            name = name,
            background = PlayerLayoutPresets.backgroundFor(preset),
            blocks = fresh,
        )
        if (base == null) draft = updated else commit(updated)
    }

    BackHandler {
        when {
            dirty -> confirmDiscard = true
            else -> onClose(null)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // The players being read, under the editor's opaque surface: never
        // seen, never touched.
        StyleCaptureQueue(
            presets = queue,
            viewModel = viewModel,
            canvasSize = canvasSize,
            safeArea = safeArea,
            playerScheme = playerScheme,
            ambientBackground = ambientBackground,
            onCaptured = { preset, blocks ->
                if (blocks.isNotEmpty()) captured[preset] = blocks
                // A new layout starts as its own player once that is read.
                if (draft == null && preset == startPreset) {
                    startFrom(preset, blocks.ifEmpty { PlayerLayoutPresets.build(preset, "").blocks })
                }
            }
        )
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                SimpleTopBar(
                    name = current?.name.orEmpty(),
                    canUndo = historyVersion >= 0 && history.canUndo,
                    canRedo = historyVersion >= 0 && history.canRedo,
                    canSave = current != null,
                    onCancel = { if (dirty) confirmDiscard = true else onClose(null) },
                    onRename = { if (current != null) showRename = true },
                    onUndo = { draft?.let { d -> history.undo(d)?.let { draft = it; historyVersion++ } } },
                    onRedo = { draft?.let { d -> history.redo(d)?.let { draft = it; historyVersion++ } } },
                    onDone = ::save,
                )

                // The player, with its parts outlined; a tap picks one.
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val scale = minOf(maxWidth / canvasSize.width, maxHeight / canvasSize.height)
                    if (current == null) {
                        LoadingIndicator()
                    } else {
                        Box(
                            modifier = Modifier
                                .requiredSize(canvasSize)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    shape = RoundedCornerShape(32.dp / scale)
                                    clip = true
                                }
                        ) {
                            MaterialTheme(colorScheme = playerScheme) {
                                CompositionLocalProvider(
                                    LocalMotionArtwork provides null,
                                    LocalPlayerMiniature provides true,
                                ) {
                                    CustomPlayerCanvas(
                                        layout = current,
                                        host = host,
                                        safeArea = safeArea,
                                        ambientBackground = ambientBackground,
                                    )
                                }
                            }
                            PartOverlay(
                                parts = parts,
                                selected = part,
                                insetsLeft = insets.left,
                                insetsTop = insets.top,
                                areaWidth = areaWidthPx,
                                areaHeight = areaHeightPx,
                                lineScale = scale,
                                onPick = { picked ->
                                    if (picked != part) haptics.subtle()
                                    selectedPart = picked
                                }
                            )
                        }
                    }
                }

                SimpleFoot(
                    parts = parts.keys.toList(),
                    selected = part,
                    onSelect = { selectedPart = it; haptics.subtle() },
                    onTemplates = { showStartFrom = true },
                    onBackground = { if (current != null) showBackground = true },
                    onAdvanced = ::openAdvanced,
                    advancedEnabled = current != null,
                ) {
                    val mine = part?.let { parts[it] }
                    if (current == null || part == null || mine == null) {
                        Text(
                            text = stringResource(
                                if (current == null) R.string.cpl_simple_loading else R.string.cpl_simple_empty
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 24.dp)
                        )
                    } else {
                        val inUse = LayoutParts.skinOf(mine)?.style
                        PartChoices(
                            part = part,
                            players = queue.sortedBy { it.ordinal },
                            captured = captured,
                            inUse = inUse,
                            background = current.background,
                            host = host,
                            playerScheme = playerScheme,
                            areaSize = DpSize(areaWidthDp, areaHeightDp),
                            onPick = { preset ->
                                val source = captured[preset] ?: return@PartChoices
                                LayoutParts.withPartFrom(current, part, source, aspect)?.let {
                                    commit(it)
                                    haptics.confirm()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showStartFrom) {
        StartFromSheet(
            current = if (draft == null || !renamed) startPreset else null,
            captured = captured,
            onPick = { preset ->
                val ready = captured[preset]
                startFrom(preset, ready ?: PlayerLayoutPresets.build(preset, "").blocks)
                selectedPart = null
                showStartFrom = false
                haptics.confirm()
            },
            onDismiss = { showStartFrom = false }
        )
    }
    if (showBackground) {
        current?.let { layout ->
            BackgroundSheet(
                selected = layout.background,
                onSelect = { commit(layout.copy(background = it)) },
                onDismiss = { showBackground = false }
            )
        }
    }
    if (showRename) {
        current?.let { layout ->
            RenameLayoutDialog(
                name = layout.name,
                onRename = { name ->
                    commit(layout.copy(name = name))
                    renamed = true
                    showRename = false
                },
                onDismiss = { showRename = false }
            )
        }
    }
    if (confirmDiscard) {
        DiscardLayoutDialog(
            onDiscard = {
                confirmDiscard = false
                onClose(null)
            },
            onDismiss = { confirmDiscard = false }
        )
    }
}

/**
 * Every part's outline over the player, the picked one filled in, and the
 * tap that picks one. Drawn in the player's own pixels inside its scaled
 * box, so line widths are divided by [lineScale] to read the same on screen.
 * Where parts overlap (Hero's buttons on its cover), the smallest under the
 * finger wins, since the big one has plenty of room to be tapped elsewhere.
 */
@Composable
private fun PartOverlay(
    parts: Map<LayoutPart, List<LayoutBlock>>,
    selected: LayoutPart?,
    insetsLeft: Float,
    insetsTop: Float,
    areaWidth: Float,
    areaHeight: Float,
    lineScale: Float,
    onPick: (LayoutPart) -> Unit,
) {
    val rects = remember(parts, areaWidth, areaHeight, insetsLeft, insetsTop) {
        parts.mapValues { (_, blocks) ->
            val b = LayoutParts.boundsOf(blocks)
            SnapRect(
                insetsLeft + b.left * areaWidth,
                insetsTop + b.top * areaHeight,
                insetsLeft + b.right * areaWidth,
                insetsTop + b.bottom * areaHeight,
            )
        }
    }
    val scheme = MaterialTheme.colorScheme
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(rects) {
                detectTapGestures { at ->
                    rects.entries
                        .filter { (_, r) -> at.x in r.left..r.right && at.y in r.top..r.bottom }
                        .minByOrNull { (_, r) -> r.width * r.height }
                        ?.let { onPick(it.key) }
                }
            }
    ) {
        val pad = 6.dp.toPx() / lineScale
        val corner = CornerRadius(14.dp.toPx() / lineScale)
        rects.forEach { (p, r) ->
            val topLeft = Offset(r.left - pad, r.top - pad)
            val size = Size(r.width + pad * 2, r.height + pad * 2)
            if (p == selected) {
                drawRoundRect(scheme.primary.copy(alpha = 0.14f), topLeft, size, corner)
                drawRoundRect(scheme.primary, topLeft, size, corner, style = Stroke(3.dp.toPx() / lineScale))
            } else {
                drawRoundRect(
                    Color.White.copy(alpha = 0.55f), topLeft, size, corner,
                    style = Stroke(1.5.dp.toPx() / lineScale)
                )
            }
        }
    }
}

/** Cancel on one side, Done on the other, the layout's name between. */
@Composable
private fun SimpleTopBar(
    name: String,
    canUndo: Boolean,
    canRedo: Boolean,
    canSave: Boolean,
    onCancel: () -> Unit,
    onRename: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cpl_cancel)) }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                onClick = onRename,
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (name.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cpl_rename),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        IconButton(onClick = onUndo, enabled = canUndo) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.cpl_undo))
        }
        IconButton(onClick = onRedo, enabled = canRedo) {
            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = stringResource(R.string.cpl_redo))
        }
        Spacer(Modifier.width(4.dp))
        Button(onClick = onDone, enabled = canSave) { Text(stringResource(R.string.cpl_done)) }
    }
}

/**
 * The panel under the player: the parts to pick between, the looks of the
 * picked one, and the three ways out of picking parts: a whole player to
 * start from, the background, and Advanced mode.
 */
@Composable
private fun SimpleFoot(
    parts: List<LayoutPart>,
    selected: LayoutPart?,
    onSelect: (LayoutPart) -> Unit,
    onTemplates: () -> Unit,
    onBackground: () -> Unit,
    onAdvanced: () -> Unit,
    advancedEnabled: Boolean,
    choices: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (parts.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(parts) { part ->
                        val isSelected = part == selected
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelect(part) },
                            label = { Text(part.label(), maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = part.icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                                )
                            },
                            shape = CircleShape,
                        )
                    }
                }
            }
            choices()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(onClick = onTemplates, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Rounded.AutoAwesomeMosaic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cpl_templates), maxLines = 1)
                }
                FilledTonalButton(onClick = onBackground, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cpl_background), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onAdvanced,
                    enabled = advancedEnabled,
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cpl_advanced), maxLines = 1)
                }
            }
        }
    }
}

/**
 * The picked part as each player draws it, read off that player on this
 * phone and drawn by its own pieces on the layout's background. Players
 * without the part are left out; players still being read show a spinner.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PartChoices(
    part: LayoutPart,
    players: List<LayoutPreset>,
    captured: Map<LayoutPreset, List<LayoutBlock>>,
    inUse: PlayerStyle?,
    background: com.ivor.ivormusic.data.playerlayout.LayoutBackground,
    host: LayoutHost,
    playerScheme: ColorScheme,
    areaSize: DpSize,
    onPick: (LayoutPreset) -> Unit,
) {
    // Each player's version of the part, or null while that player is read.
    val options = players.mapNotNull { preset ->
        val blocks = captured[preset]
        when {
            blocks == null -> preset to null
            else -> LayoutParts.partsOf(blocks)[part]?.let { preset to it }
        }
    }
    val listState = rememberLazyListState()
    val selectedIndex = options.indexOfFirst { it.first.style == inUse }
    LaunchedEffect(part) {
        if (selectedIndex > 0) listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = part,
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        label = "PartChoices"
    ) { _ ->
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(options, key = { it.first.id }) { (preset, blocks) ->
                val label = preset.style?.let { playerStyleLabel(it) } ?: preset.label()
                if (blocks == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(PART_TILE_HEIGHT, PART_TILE_HEIGHT)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator(modifier = Modifier.size(36.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                } else {
                    PartTile(
                        blocks = blocks,
                        label = label,
                        selected = preset.style == inUse,
                        background = background,
                        host = host,
                        playerScheme = playerScheme,
                        areaSize = areaSize,
                        onClick = { if (preset.style != inUse) onPick(preset) }
                    )
                }
            }
        }
    }
}

/** One player's version of a part, drawn by its own pieces, cut out of its player and fitted to a tile. */
@Composable
private fun PartTile(
    blocks: List<LayoutBlock>,
    label: String,
    selected: Boolean,
    background: com.ivor.ivormusic.data.playerlayout.LayoutBackground,
    host: LayoutHost,
    playerScheme: ColorScheme,
    areaSize: DpSize,
    onClick: () -> Unit,
) {
    val bounds = remember(blocks) { LayoutParts.boundsOf(blocks) }
    // The part laid out on its own, at the size it has in its player.
    val partSize = DpSize(
        (areaSize.width * bounds.width).coerceAtLeast(1.dp),
        (areaSize.height * bounds.height).coerceAtLeast(1.dp)
    )
    val normalized = remember(blocks) {
        blocks.map { b ->
            b.copy(
                x = (b.x - bounds.left) / bounds.width.coerceAtLeast(1e-4f),
                y = (b.y - bounds.top) / bounds.height.coerceAtLeast(1e-4f),
                width = b.width / bounds.width.coerceAtLeast(1e-4f),
                height = b.height / bounds.height.coerceAtLeast(1e-4f),
            )
        }
    }
    // Wide parts get wide tiles, so a row of controls is not drawn as a speck.
    val tileWidth = (PART_TILE_HEIGHT * (partSize.width / partSize.height)).coerceIn(PART_TILE_HEIGHT, 200.dp)
    val fit = minOf(tileWidth / partSize.width, PART_TILE_HEIGHT / partSize.height) * 0.86f
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (selected) 22.dp else 16.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(tileWidth, PART_TILE_HEIGHT)
                .clip(shape)
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            MaterialTheme(colorScheme = playerScheme) {
                val ink = rememberLayoutInk(background)
                Box(Modifier.matchParentSize().background(ink.field))
                Box(
                    modifier = Modifier
                        .requiredSize(partSize)
                        .graphicsLayer {
                            scaleX = fit
                            scaleY = fit
                        }
                ) {
                    CompositionLocalProvider(
                        LocalPlayerMiniature provides true,
                        LocalMotionArtwork provides null,
                    ) {
                        LayoutBlocks(blocks = normalized, safeArea = PaddingValues(0.dp)) { block ->
                            LayoutBlockPreview(block = block, host = host, ink = ink)
                        }
                    }
                }
            }
            // Over the preview, so the pieces under it never take the touch.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(role = Role.RadioButton, onClick = onClick)
                    .semantics { contentDescription = label }
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun LayoutPart.label(): String = stringResource(
    when (this) {
        LayoutPart.TOP_BAR -> R.string.cpl_part_top_bar
        LayoutPart.ART -> R.string.cpl_part_art
        LayoutPart.INFO -> R.string.cpl_part_info
        LayoutPart.SEEK -> R.string.cpl_part_seek
        LayoutPart.CONTROLS -> R.string.cpl_part_controls
        LayoutPart.EXTRAS -> R.string.cpl_part_extras
    }
)

private fun LayoutPart.icon(): ImageVector = when (this) {
    LayoutPart.TOP_BAR -> Icons.Rounded.ExpandMore
    LayoutPart.ART -> Icons.Rounded.Album
    LayoutPart.INFO -> Icons.Rounded.Title
    LayoutPart.SEEK -> Icons.Rounded.LinearScale
    LayoutPart.CONTROLS -> Icons.Rounded.PlayCircle
    LayoutPart.EXTRAS -> Icons.Rounded.MoreHoriz
}
