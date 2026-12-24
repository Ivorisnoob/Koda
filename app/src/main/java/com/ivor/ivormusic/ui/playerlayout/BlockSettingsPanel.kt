package com.ivor.ivormusic.ui.playerlayout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.playerlayout.BlockSetting
import com.ivor.ivormusic.data.playerlayout.ButtonLook
import com.ivor.ivormusic.data.playerlayout.lookGroups
import com.ivor.ivormusic.data.playerlayout.workingSettings
import com.ivor.ivormusic.data.playerlayout.BlockShape
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutGround
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutBlockKind
import com.ivor.ivormusic.data.playerlayout.LayoutSkin
import com.ivor.ivormusic.data.playerlayout.LayoutTextAlign
import com.ivor.ivormusic.data.playerlayout.LayoutTextSize
import com.ivor.ivormusic.ui.player.LayoutBlockPreview
import com.ivor.ivormusic.ui.player.LayoutHost
import com.ivor.ivormusic.ui.player.LocalPlayerMiniature
import com.ivor.ivormusic.ui.player.PlayerViewModel
import com.ivor.ivormusic.ui.player.icon
import com.ivor.ivormusic.ui.player.playerStyleLabel
import com.ivor.ivormusic.ui.player.rememberLayoutInk

/** How tall a style preview is; its width follows the block's shape. */
private val STYLE_TILE_HEIGHT = 84.dp

/**
 * One block's settings, docked under the player rather than over it, so the
 * block stays in sight and every choice lands on it while the panel is open.
 *
 * One page, most wanted first: what the block does, then how it looks (the
 * players' own pieces, drawn for real), then its colour; shape, sizes and the
 * switches wait under More. Each choice is one undo step.
 */
@Composable
internal fun BlockSettingsPanel(
    block: LayoutBlock,
    background: LayoutGround,
    viewModel: PlayerViewModel,
    playerScheme: ColorScheme,
    /** The player's safe area at its real size, so previews are drawn at the block's own size. */
    areaSize: DpSize,
    onChange: (LayoutBlock) -> Unit,
    /** Every step of a slider being dragged; [onPreviewDone] when it is let go. */
    onPreview: (LayoutBlock) -> Unit,
    onPreviewDone: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The block each id last showed, so the page fading out keeps its own.
    val seen = remember { mutableMapOf<String, LayoutBlock>() }
    seen[block.id] = block
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        AnimatedContent(
            targetState = block.id,
            transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
            label = "BlockSettingsPage"
        ) { id ->
            val shown = if (id == block.id) block else seen[id] ?: block
            PanelPage(
                block = shown,
                background = background,
                viewModel = viewModel,
                playerScheme = playerScheme,
                areaSize = areaSize,
                onChange = onChange,
                onPreview = onPreview,
                onPreviewDone = onPreviewDone,
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun PanelPage(
    block: LayoutBlock,
    background: LayoutGround,
    viewModel: PlayerViewModel,
    playerScheme: ColorScheme,
    areaSize: DpSize,
    onChange: (LayoutBlock) -> Unit,
    onPreview: (LayoutBlock) -> Unit,
    onPreviewDone: () -> Unit,
    onClose: () -> Unit,
) {
    var showMore by remember(block.id) { mutableStateOf(false) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Only what changes this block as it is drawn now; a player's own pieces
    // keep that player's sizes, colours and shapes.
    val works = block.workingSettings()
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
    val previews = PreviewContext(background, host, playerScheme, areaSize)
    Column(modifier = Modifier.fillMaxSize()) {
        // The block's name, and the way out.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (block.kind == LayoutBlockKind.BUTTON) block.action.icon() else block.kind.icon(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = block.editorLabel(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FilledTonalIconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cpl_close_settings))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // The panel scrolls: a plain column clips what is past its
                // height with nothing logged.
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = navBottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // What it does comes first: it is why most people tap a block.
            if (BlockSetting.ACTION in works && block.kind == LayoutBlockKind.BUTTON) {
                Padded {
                    ConfigSection(stringResource(R.string.cpl_cfg_action)) {
                        ActionGrid(
                            actions = LayoutAction.forButtons,
                            selected = block.action,
                            onSelect = { onChange(block.copy(action = it)) }
                        )
                    }
                }
            }
            if (BlockSetting.ACTION in works && block.kind == LayoutBlockKind.COVER) {
                Padded {
                    ConfigSection(stringResource(R.string.cpl_cfg_tap)) {
                        ActionGrid(
                            actions = LayoutAction.forCover,
                            selected = block.action,
                            onSelect = { onChange(block.copy(action = it)) }
                        )
                    }
                }
            }

            // What it is made of, for a piece of the user's own.
            when (block.kind) {
                LayoutBlockKind.TEXT -> Padded { TextPieceSection(block, onChange) }
                LayoutBlockKind.PHOTO -> Padded { PhotoPieceSection(block, onChange) }
                LayoutBlockKind.STICKER -> Padded { StickerSection(block, onChange) }
                LayoutBlockKind.SVG -> Padded { SvgPieceSection(block, onChange) }
                else -> Unit
            }

            // How it looks: every player's piece, drawn for real. No player
            // has a version of something the user made.
            if (OFFERED_SKINS.size > 1 && !block.kind.isOwn) {
                PreviewRow(
                    title = stringResource(R.string.cpl_cfg_skin),
                    block = block,
                    options = OFFERED_SKINS.map { skin ->
                        block.copy(skin = skin) to
                            (skin.style?.let { playerStyleLabel(it) } ?: stringResource(R.string.cpl_skin_koda))
                    },
                    selected = OFFERED_SKINS.indexOf(block.skin),
                    previews = previews,
                    onPick = { index -> onChange(block.copy(skin = OFFERED_SKINS[index])) },
                )
            }
            SkinNote(block = block, works = works, onChange = onChange)

            // Only the looks that draw differently here.
            val looks = block.lookGroups()
            if (looks.size > 1) {
                PreviewRow(
                    title = stringResource(R.string.cpl_cfg_look),
                    block = block,
                    options = looks.map { group -> block.copy(look = group.first()) to group.first().label() },
                    selected = looks.indexOfFirst { block.look in it },
                    previews = previews,
                    onPick = { index ->
                        if (block.look !in looks[index]) onChange(block.copy(look = looks[index].first()))
                    },
                )
            }

            if (BlockSetting.TEXT_SIZE in works) {
                Padded {
                    ConfigSection(stringResource(R.string.cpl_cfg_size)) {
                        ChoiceChips(
                            options = LayoutTextSize.entries,
                            selected = block.textSize,
                            label = {
                                stringResource(
                                    when (it) {
                                        LayoutTextSize.SMALL -> R.string.cpl_size_small
                                        LayoutTextSize.MEDIUM -> R.string.cpl_size_medium
                                        LayoutTextSize.LARGE -> R.string.cpl_size_large
                                        LayoutTextSize.HUGE -> R.string.cpl_size_huge
                                    }
                                )
                            },
                            onSelect = { onChange(block.copy(textSize = it)) }
                        )
                    }
                }
            }
            if (BlockSetting.ALIGN in works) {
                Padded {
                    ConfigSection(stringResource(R.string.cpl_cfg_align)) {
                        ChoiceChips(
                            options = LayoutTextAlign.entries,
                            selected = block.align,
                            label = {
                                stringResource(
                                    when (it) {
                                        LayoutTextAlign.START -> R.string.cpl_align_start
                                        LayoutTextAlign.CENTER -> R.string.cpl_align_center
                                        LayoutTextAlign.END -> R.string.cpl_align_end
                                    }
                                )
                            },
                            onSelect = { onChange(block.copy(align = it)) }
                        )
                    }
                }
            }
            if (BlockSetting.COLOR in works || BlockSetting.INK in works) {
                Padded { ColorSection(block, themed = BlockSetting.COLOR in works, onChange = onChange) }
            }

            // A cover's or a card's shape is what it is for; a button's waits under More.
            val shapes = when (block.kind) {
                LayoutBlockKind.UP_NEXT -> listOf(BlockShape.SQUARE, BlockShape.ROUNDED, BlockShape.ROUND)
                else -> BlockShape.entries
            }
            val shapeUpFront = block.kind == LayoutBlockKind.COVER || block.kind == LayoutBlockKind.PANEL ||
                block.kind.isOwn
            if (BlockSetting.SHAPE in works && shapeUpFront) Padded { ShapeSection(block, onChange, shapes) }

            when (block.kind) {
                LayoutBlockKind.LYRICS -> Padded { ConfigNote(stringResource(R.string.cpl_cfg_lyrics_note)) }
                LayoutBlockKind.VISUALIZER -> Padded { ConfigNote(stringResource(R.string.cpl_cfg_visualizer_note)) }
                else -> Unit
            }

            Padded { EffectsSection(block, onChange, onPreview, onPreviewDone) }

            val toggles = toggleRows(block, works, onChange)
            val shapeInMore = BlockSetting.SHAPE in works && !shapeUpFront
            if (block.kind.isOwn) {
                Padded {
                    ConfigSection(stringResource(R.string.cpl_cfg_tap)) {
                        ActionGrid(
                            actions = LayoutAction.forOwn,
                            selected = block.action,
                            onSelect = { onChange(block.copy(action = it)) }
                        )
                    }
                }
                if (block.kind == LayoutBlockKind.SVG) Padded { SecondSvgSection(block, onChange) }
            }
            if (toggles.isNotEmpty() || shapeInMore) {
                Padded {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        MoreRow(open = showMore, onToggle = { showMore = !showMore })
                        AnimatedVisibility(
                            visible = showMore,
                            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                                fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                            exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                                fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                                if (shapeInMore) ShapeSection(block, onChange, shapes)
                                if (toggles.isNotEmpty()) ConfigToggles { toggles.forEach { it() } }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The switches this block has that do something where it is, as rows to draw. */
@Composable
private fun toggleRows(
    block: LayoutBlock,
    works: Set<BlockSetting>,
    onChange: (LayoutBlock) -> Unit,
): List<@Composable () -> Unit> = buildList {
    val detail = when (block.kind) {
        LayoutBlockKind.TITLE -> R.string.cpl_cfg_show_artist
        LayoutBlockKind.SCRUBBER -> R.string.cpl_cfg_show_times
        LayoutBlockKind.TRANSPORT -> R.string.cpl_cfg_transport_toggles
        else -> null
    }
    if (detail != null && BlockSetting.DETAIL in works) add {
        ConfigToggle(
            title = stringResource(detail),
            checked = block.showDetail,
            onChange = { onChange(block.copy(showDetail = it)) }
        )
    }
    if (BlockSetting.MOTION in works) {
        when (block.kind) {
            LayoutBlockKind.COVER -> add {
                ConfigToggle(
                    title = stringResource(R.string.cpl_cfg_spin),
                    checked = block.motion,
                    onChange = { onChange(block.copy(motion = it)) }
                )
            }
            LayoutBlockKind.SCRUBBER -> add {
                ConfigToggle(
                    title = stringResource(R.string.cpl_cfg_wave),
                    checked = block.motion,
                    onChange = { onChange(block.copy(motion = it)) }
                )
            }
            else -> Unit
        }
    }
    if (BlockSetting.FADE in works) add {
        ConfigToggle(
            title = stringResource(R.string.cpl_cfg_fade),
            checked = block.fade,
            onChange = { onChange(block.copy(fade = it)) }
        )
    }
    if (BlockSetting.SWIPE in works && (block.kind == LayoutBlockKind.COVER || block.kind == LayoutBlockKind.TITLE)) add {
        ConfigToggle(
            title = stringResource(R.string.cpl_cfg_swipe),
            checked = block.swipeToSkip,
            onChange = { onChange(block.copy(swipeToSkip = it)) }
        )
    }
}

/**
 * When a player's look decides something Koda's own block would let you set,
 * says what, and offers Koda's look in one tap. Better than settings that do
 * nothing when tapped.
 */
@Composable
private fun SkinNote(block: LayoutBlock, works: Set<BlockSetting>, onChange: (LayoutBlock) -> Unit) {
    val style = block.skin.style ?: return
    val missing = block.copy(skin = LayoutSkin.KODA).workingSettings() - works - BlockSetting.ACTION
    if (missing.isEmpty()) return
    val names = missing.sortedBy { it.ordinal }.map { settingName(it, block.kind) }
    val list = when (names.size) {
        1 -> names[0]
        else -> stringResource(R.string.cpl_list_and, names.dropLast(1).joinToString(", "), names.last())
    }
    val scheme = MaterialTheme.colorScheme
    Padded {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cpl_skin_sets, playerStyleLabel(style), list),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { onChange(block.copy(skin = LayoutSkin.KODA)) }) {
                    Text(stringResource(R.string.cpl_switch_koda), color = scheme.onSecondaryContainer, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun settingName(setting: BlockSetting, kind: LayoutBlockKind): String = stringResource(
    when (setting) {
        BlockSetting.ACTION -> R.string.cpl_cfg_action
        BlockSetting.LOOK -> R.string.cpl_set_look
        BlockSetting.COLOR -> R.string.cpl_set_color
        BlockSetting.INK -> R.string.cpl_set_ink
        BlockSetting.SHAPE -> R.string.cpl_set_shape
        BlockSetting.TEXT_SIZE -> R.string.cpl_set_text_size
        BlockSetting.ALIGN -> R.string.cpl_set_align
        BlockSetting.DETAIL -> when (kind) {
            LayoutBlockKind.TITLE -> R.string.cpl_set_artist
            LayoutBlockKind.SCRUBBER -> R.string.cpl_set_times
            else -> R.string.cpl_set_toggles
        }
        BlockSetting.MOTION -> if (kind == LayoutBlockKind.SCRUBBER) R.string.cpl_set_wave else R.string.cpl_set_spin
        BlockSetting.FADE -> R.string.cpl_set_fade
        BlockSetting.SWIPE -> R.string.cpl_set_swipe
    }
)

@Composable
private fun ButtonLook.label(): String = stringResource(
    when (this) {
        ButtonLook.FILLED -> R.string.cpl_look_filled
        ButtonLook.TONAL -> R.string.cpl_look_tonal
        ButtonLook.OUTLINED -> R.string.cpl_look_outlined
        ButtonLook.PLAIN -> R.string.cpl_look_plain
    }
)

/** What every preview in the panel is drawn with. */
private class PreviewContext(
    val background: LayoutGround,
    val host: LayoutHost,
    val playerScheme: ColorScheme,
    val areaSize: DpSize,
)

/**
 * A row of the block drawn several ways on the layout's own background, a
 * tap taking that way. Drawn by the real pieces, so what is picked is what
 * lands on the screen.
 */
@Composable
private fun PreviewRow(
    title: String,
    block: LayoutBlock,
    options: List<Pair<LayoutBlock, String>>,
    selected: Int,
    previews: PreviewContext,
    onPick: (Int) -> Unit,
) {
    val blockSize = DpSize(
        (previews.areaSize.width * block.width).coerceAtLeast(1.dp),
        (previews.areaSize.height * block.height).coerceAtLeast(1.dp)
    )
    // Wide blocks get wide tiles, so a row of controls is not drawn as a speck.
    val tileWidth = (STYLE_TILE_HEIGHT * (blockSize.width / blockSize.height)).coerceIn(STYLE_TILE_HEIGHT, 168.dp)
    val tileSize = DpSize(tileWidth, STYLE_TILE_HEIGHT)
    val fit = minOf(tileSize.width / blockSize.width, tileSize.height / blockSize.height) * 0.86f
    val listState = rememberLazyListState()
    // Open on the choice the block has, not the first one.
    LaunchedEffect(block.id) {
        if (selected > 0) listState.scrollToItem((selected - 1).coerceAtLeast(0))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(options.size) { index ->
                val (option, label) = options[index]
                StyleTile(
                    block = option,
                    label = label,
                    selected = index == selected,
                    background = previews.background,
                    host = previews.host,
                    playerScheme = previews.playerScheme,
                    tileSize = tileSize,
                    blockSize = blockSize,
                    fit = fit,
                    onClick = { if (index != selected) onPick(index) }
                )
            }
        }
    }
}

@Composable
private fun Padded(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) { content() }
}

/** "More options", with a chevron that turns over as it opens. */
@Composable
private fun MoreRow(open: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "MoreChevron"
    )
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(if (open) R.string.cpl_fewer_options else R.string.cpl_more_options),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = turn }
            )
        }
    }
}

@Composable
private fun StyleTile(
    block: LayoutBlock,
    label: String,
    selected: Boolean,
    background: LayoutGround,
    host: LayoutHost,
    playerScheme: ColorScheme,
    tileSize: DpSize,
    blockSize: DpSize,
    fit: Float,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (selected) 22.dp else 16.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(tileSize.width, tileSize.height)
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
                        .requiredSize(blockSize)
                        .graphicsLayer {
                            scaleX = fit
                            scaleY = fit
                        }
                ) {
                    CompositionLocalProvider(LocalPlayerMiniature provides true) {
                        LayoutBlockPreview(block = block, host = host, ink = ink)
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
