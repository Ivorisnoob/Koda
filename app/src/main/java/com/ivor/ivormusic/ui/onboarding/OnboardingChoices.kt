package com.ivor.ivormusic.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.ui.player.PlayerStylePreview
import com.ivor.ivormusic.ui.player.playerStyleCatalog
import com.ivor.ivormusic.ui.player.playerStyleLabel
import com.ivor.ivormusic.ui.player.playerStyleSubtitle
import com.ivor.ivormusic.ui.settings.SOUND_PRESETS
import com.ivor.ivormusic.ui.settings.VIDEO_PRESETS
import com.ivor.ivormusic.ui.settings.isXiaomiDevice
import com.ivor.ivormusic.ui.theme.APP_PALETTES
import com.ivor.ivormusic.ui.theme.AppPalette
import com.ivor.ivormusic.ui.theme.DYNAMIC_PALETTE_ID
import com.ivor.ivormusic.ui.theme.LocalAlbumTheming
import com.ivor.ivormusic.ui.theme.ThemeMode
import com.ivor.ivormusic.ui.theme.findPalette
import com.ivor.ivormusic.ui.theme.kodaColorScheme
import com.ivor.ivormusic.ui.theme.withTintedPages
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/** What the setup reads and changes. Everything here is the real setting, kept as it is touched. */
data class OnboardingSettings(
    val themeMode: ThemeMode,
    val onThemeMode: (ThemeMode) -> Unit,
    val pureBlack: Boolean,
    val onPureBlack: (Boolean) -> Unit,
    val palette: String,
    val onPalette: (String) -> Unit,
    val spotlightHome: Boolean,
    val onSpotlightHome: (Boolean) -> Unit,
    val playerStyle: PlayerStyle,
    val onPlayerStyle: (PlayerStyle) -> Unit,
    val localSongs: Boolean,
    val onLocalSongs: (Boolean) -> Unit,
    val deepScan: Boolean,
    val onDeepScan: (Boolean) -> Unit,
    /** Whether they want videos at all. Nothing else here mentions them until they do. */
    val videos: Boolean,
    val onVideos: (Boolean) -> Unit,
    val videoMode: Boolean,
    val onVideoMode: (Boolean) -> Unit,
    val modeSwitch: Boolean,
    val onModeSwitch: (Boolean) -> Unit,
    val shorts: Boolean,
    val onShorts: (Boolean) -> Unit,
    val sponsorBlock: Boolean,
    val onSponsorBlock: (Boolean) -> Unit,
    val movingCovers: Boolean,
    val onMovingCovers: (Boolean) -> Unit,
    val waveform: Boolean,
    val onWaveform: (Boolean) -> Unit,
    val coverColors: Boolean,
    val onCoverColors: (Boolean) -> Unit,
    /** How strongly touches are felt, as `HapticsLevel` stores it. */
    val haptics: String,
    val onHaptics: (String) -> Unit,
    val swipe: Boolean,
    val onSwipe: (Boolean) -> Unit,
    val swipeRight: String,
    val onSwipeRight: (String) -> Unit,
    val swipeLeft: String,
    val discord: Boolean,
    val onDiscord: (Boolean) -> Unit,
    val musicQuality: Pair<String, String>,
    val onMusicQuality: (wifi: String, mobile: String) -> Unit,
    val videoQuality: Pair<String, String>,
    val onVideoQuality: (wifi: String, mobile: String) -> Unit,
    val crossfade: Boolean,
    val onCrossfade: (Boolean) -> Unit,
)

// ---------------- What else is wanted ----------------

/** Two large answers, and under them only what those answers bring up. */
@Composable
internal fun WantPage(
    settings: OnboardingSettings,
    canReadSongs: Boolean,
    onAskForSongs: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        WantTile(
            Icons.Rounded.SmartDisplay, MaterialShapes.Cookie4Sided, stringResource(R.string.ob_want_videos),
            stringResource(R.string.ob_want_videos_sub), settings.videos, Modifier.weight(1f)
        ) {
            val on = !settings.videos
            settings.onVideos(on)
            // The way over to them from Home.
            if (on && !settings.modeSwitch) settings.onModeSwitch(true)
        }
        WantTile(
            Icons.Rounded.Folder, MaterialShapes.Clover4Leaf, stringResource(R.string.ob_want_files),
            stringResource(R.string.ob_want_files_sub), settings.localSongs, Modifier.weight(1f)
        ) {
            val on = !settings.localSongs
            settings.onLocalSongs(on)
            if (on && !canReadSongs) onAskForSongs()
        }
    }
    AnimatedVisibility(visible = settings.videos) {
        JoinedRows(Modifier.padding(bottom = 12.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.st_mode), style = MaterialTheme.typography.titleMediumEmphasized)
                Choices(
                    listOf(stringResource(R.string.st_mode_music), stringResource(R.string.st_mode_video)),
                    selected = if (settings.videoMode) 1 else 0, onCard = true
                ) { settings.onVideoMode(it == 1) }
            }
            // Off until asked for: a feed made to be endless is something to opt in to.
            SwitchRow(
                Icons.Rounded.Bolt, stringResource(R.string.sp_shorts),
                stringResource(if (settings.shorts) R.string.ob_shorts_on else R.string.st_shorts_sub),
                settings.shorts, settings.onShorts
            )
            SwitchRow(
                Icons.Rounded.FastForward, stringResource(R.string.sb_title), stringResource(R.string.ob_sponsor_sub),
                settings.sponsorBlock, settings.onSponsorBlock
            )
        }
    }
    val needsAccess = settings.localSongs && !canReadSongs
    // Only the phones that hide music from Android's own index need the deep scan.
    val offersScan = settings.localSongs && canReadSongs && (settings.deepScan || remember { isXiaomiDevice() })
    AnimatedVisibility(visible = needsAccess || offersScan) {
        JoinedRows(Modifier.padding(bottom = 12.dp)) {
            if (needsAccess) JoinedRow(Icons.Rounded.Folder, stringResource(R.string.ob_music_access), stringResource(R.string.ob_music_access_sub)) {
                AllowButton(onAskForSongs)
            }
            if (offersScan) SwitchRow(
                Icons.Rounded.TravelExplore, stringResource(R.string.sp_high_compat_scanning),
                stringResource(R.string.sp_high_compat_scanning_sub), settings.deepScan, settings.onDeepScan
            )
        }
    }
}

@Composable
private fun AllowButton(onClick: () -> Unit) {
    val tone = LocalTone.current
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.buttonColors(containerColor = tone.pop, contentColor = tone.onPop),
        modifier = Modifier.heightIn(min = 48.dp)
    ) { Text(stringResource(R.string.ob_allow)) }
}

@Composable
private fun WantTile(
    icon: ImageVector, shape: RoundedPolygon, title: String, subtitle: String, on: Boolean, modifier: Modifier, onClick: () -> Unit
) {
    val tone = LocalTone.current
    val turn by animateFloatAsState(if (on) 90f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "wantTurn")
    BigTile(on, onClick, modifier.heightIn(min = 224.dp), isSwitch = true, padding = PaddingValues(horizontal = 14.dp, vertical = 22.dp)) {
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }.clip(shape.toShape())
                    .background(if (on) tone.popSoft else tone.page)
            )
            Icon(
                if (on) Icons.Rounded.Check else icon, contentDescription = null,
                tint = if (on) tone.onPopSoft else tone.onPage, modifier = Modifier.size(48.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Text(
            subtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = LocalContentColor.current.copy(alpha = 0.8f), modifier = Modifier.padding(top = 4.dp)
        )
    }
}

// ---------------- Colours ----------------

/** Theme, colour and Home, each shown rather than described. The page is the preview. */
@Composable
internal fun LookPage(settings: OnboardingSettings) {
    ThemeTiles(settings)
    // Black pages are only a choice while the pages are dark.
    AnimatedVisibility(visible = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f) {
        JoinedRows(Modifier.padding(bottom = 8.dp)) {
            SwitchRow(
                Icons.Rounded.DarkMode, stringResource(R.string.sp_amoled_black), stringResource(R.string.st_amoled_sub),
                settings.pureBlack, settings.onPureBlack
            )
        }
    }
    Heading(stringResource(R.string.st_colour), findPalette(settings.palette)?.name ?: stringResource(R.string.st_colour_wallpaper))
    PaletteRow(settings.palette, settings.onPalette)
    // The two layouts are of the music Home, which someone who opens on videos hardly sees.
    if (!settings.videoMode) {
        Heading(stringResource(R.string.ob_look_home), null)
        HomeTiles(settings.spotlightHome, settings.onSpotlightHome)
    }
}

@Composable
internal fun Heading(title: String, value: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.Black, modifier = Modifier.semantics { heading() })
        if (value != null) Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
    }
}

@Composable
private fun ThemeTiles(settings: OnboardingSettings) {
    val context = LocalContext.current
    val style = LocalAlbumTheming.current.style
    fun scheme(dark: Boolean) = kodaColorScheme(context, dark, settings.palette, amoledDark = dark && settings.pureBlack, paletteStyle = style)
        .let { if (dark && settings.pureBlack) it else it.withTintedPages(dark) }
    val light = remember(settings.palette, style) { scheme(false) }
    val dark = remember(settings.palette, style, settings.pureBlack) { scheme(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).selectableGroup()) {
        listOf(
            ThemeMode.LIGHT to R.string.st_theme_light, ThemeMode.DARK to R.string.st_theme_dark, ThemeMode.SYSTEM to R.string.ob_theme_phone
        ).forEach { (mode, label) ->
            PreviewTile(mode == settings.themeMode, { settings.onThemeMode(mode) }, Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(PreviewShape)) {
                    TinyPage(if (mode == ThemeMode.DARK) dark else light)
                    if (mode == ThemeMode.SYSTEM) TinyPage(dark, Modifier.clip(LowerHalf))
                }
                Text(
                    stringResource(label), style = MaterialTheme.typography.titleSmallEmphasized, textAlign = TextAlign.Center,
                    maxLines = 2, modifier = Modifier.padding(vertical = 10.dp)
                )
            }
        }
    }
}

private val PreviewShape = RoundedCornerShape(20.dp)

/** A tile round a small picture, its corners following the picture's so that neither cuts the other. */
@Composable
private fun PreviewTile(chosen: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    BigTile(chosen, onClick, modifier, padding = PaddingValues(8.dp), round = 28.dp, square = 20.dp, content = content)

/** The two Homes as blocks and not as screenshots, so they never go out of date. */
@Composable
private fun HomeTiles(spotlight: Boolean, onSpotlight: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().selectableGroup()) {
        listOf(
            Triple(false, R.string.hs_classic, R.string.hs_classic_desc),
            Triple(true, R.string.sp_spotlight_home, R.string.hs_spotlight_desc)
        ).forEach { (value, title, line) ->
            PreviewTile(value == spotlight, { onSpotlight(value) }, Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.15f).clip(PreviewShape)) { TinyHome(value) }
                Text(
                    stringResource(title), style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp)
                )
                // Two lines each, always, so the pair stays level.
                Text(
                    stringResource(line), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 8.dp)
                )
            }
        }
    }
}

/** Classic is one large picture over a row of cards; Spotlight is a grid to reach for, over a shelf. */
@Composable
private fun TinyHome(spotlight: Boolean) {
    val colors = MaterialTheme.colorScheme
    @Composable
    fun ColumnScope.Blocks(count: Int, share: Float, color: Color, corner: Dp) = Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().weight(share)
    ) {
        repeat(count) { Box(Modifier.weight(1f).fillMaxHeight().background(color, RoundedCornerShape(corner))) }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize().background(colors.background).padding(10.dp)
    ) {
        if (spotlight) {
            Blocks(2, 1f, colors.primaryContainer, 8.dp)
            Blocks(2, 1f, colors.primaryContainer, 8.dp)
            Blocks(3, 1.5f, colors.tertiaryContainer, 8.dp)
        } else {
            Blocks(1, 2f, colors.primaryContainer, 12.dp)
            Blocks(3, 1.4f, colors.tertiaryContainer, 8.dp)
        }
    }
}

/** Everything under the line from the top right corner to the bottom left. */
private val LowerHalf = GenericShape { size, _ ->
    moveTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

@Composable
private fun TinyPage(scheme: ColorScheme, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxSize().background(scheme.background).padding(8.dp)
    ) {
        Box(Modifier.fillMaxWidth().weight(1.5f).background(scheme.primaryContainer, RoundedCornerShape(12.dp)))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            listOf(scheme.tertiaryContainer, scheme.surfaceContainer, scheme.secondaryContainer).forEach {
                Box(Modifier.weight(1f).fillMaxHeight().background(it, RoundedCornerShape(6.dp)))
            }
        }
        Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.7f).height(8.dp).background(scheme.primary, CircleShape))
    }
}

/** Every palette, the wallpaper's first. The chosen one is the odd shape out. */
@Composable
private fun PaletteRow(selected: String, onSelect: (String) -> Unit) {
    val choices = remember { listOf<AppPalette?>(null) + APP_PALETTES }
    val at = choices.indexOfFirst { it != null && it.id == selected }.coerceAtLeast(0)
    val haptics = rememberKodaHaptics()
    val wallpaper = stringResource(R.string.st_colour_wallpaper)
    val tone = LocalTone.current
    LazyRow(
        state = rememberLazyListState(initialFirstVisibleItemIndex = (at - 1).coerceAtLeast(0)),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(80.dp).selectableGroup()
    ) {
        itemsIndexed(choices, key = { _, palette -> palette?.id ?: DYNAMIC_PALETTE_ID }) { index, palette ->
            val chosen = index == at
            val size by animateDpAsState(if (chosen) 80.dp else 60.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "swatch")
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(size.coerceAtLeast(48.dp))
                    .clip(if (chosen) MaterialShapes.Cookie9Sided.toShape() else CircleShape)
                    .background(tone.popSoft)
                    .then(if (palette == null) Modifier else Modifier.drawBehind { drawPalette(palette) })
                    .selectable(chosen, role = Role.RadioButton) {
                        haptics.confirm()
                        onSelect(palette?.id ?: DYNAMIC_PALETTE_ID)
                    }
                    .semantics { contentDescription = palette?.name ?: wallpaper }
            ) {
                if (chosen) Box(Modifier.size(34.dp).clip(CircleShape).background(cardColor), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                }
                else if (palette == null) Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = tone.onPopSoft)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPalette(palette: AppPalette) {
    val half = Size(size.width / 2, size.height * 0.4f)
    drawRect(palette.seedPrimary)
    drawRect(palette.seedSecondary, Offset(0f, size.height * 0.6f), half)
    drawRect(palette.seedTertiary, Offset(size.width / 2, size.height * 0.6f), half)
}

// ---------------- The player ----------------

/** One large player at a time, swiped through like covers. The one in the middle is the one chosen. */
@Composable
internal fun PlayerCarousel(current: PlayerStyle, height: Dp, onPick: (PlayerStyle) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val pick by rememberUpdatedState(onPick)
    val chosen by rememberUpdatedState(current)
    val pager = rememberPagerState(playerStyleCatalog.indexOfFirst { it.style == current }.coerceAtLeast(0)) { playerStyleCatalog.size }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.distinctUntilChanged().collect { page ->
            val style = playerStyleCatalog[page].style
            if (style != chosen) {
                haptics.tick()
                pick(style)
            }
        }
    }
    val tone = LocalTone.current
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        // Kept shorter than the player, so it shows as a flower behind it.
        HeroShape(playerStyleCatalog[pager.currentPage].polygon, tone.main, pager.currentPage, Modifier.size(height * 0.86f))
        BoxWithConstraints {
            val width = height * (100f / 164f)
            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(width),
                pageSpacing = 4.dp,
                contentPadding = PaddingValues(horizontal = ((maxWidth - width) / 2).coerceAtLeast(0.dp)),
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxWidth().height(height).selectableGroup()
            ) { page ->
                val info = playerStyleCatalog[page]
                val name = playerStyleLabel(info.style)
                PlayerStylePreview(
                    info.style,
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val away = (page - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(-1.5f, 1.5f)
                            val scale = 1f - 0.24f * away.absoluteValue.coerceAtMost(1f)
                            scaleX = scale
                            scaleY = scale
                            rotationZ = away * 7f
                            translationY = away.absoluteValue * 14.dp.toPx()
                        }
                        .clip(RoundedCornerShape(height * 0.08f))
                        .clickable(role = Role.RadioButton) { scope.launch { pager.animateScrollToPage(page) } }
                        .semantics { contentDescription = name }
                )
            }
        }
    }
    val motion = MaterialTheme.motionScheme
    val pop = motion.defaultSpatialSpec<Float>()
    val fade = motion.fastEffectsSpec<Float>()
    AnimatedContent(
        playerStyleCatalog[pager.currentPage].style,
        transitionSpec = { (scaleIn(pop, initialScale = 0.8f) + fadeIn(fade)) togetherWith fadeOut(fade) },
        contentAlignment = Alignment.Center,
        label = "playerName",
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    ) { style ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(playerStyleLabel(style), style = MaterialTheme.typography.headlineLargeEmphasized, fontWeight = FontWeight.Black)
            Text(playerStyleSubtitle(style), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

// ---------------- Sound ----------------

@Composable
internal fun SoundPage(
    settings: OnboardingSettings,
    withFriends: Boolean,
    canNotify: Boolean,
    onAskToNotify: () -> Unit
) {
    val labels = listOf(
        stringResource(R.string.st_quality_saver), stringResource(R.string.st_quality_balanced), stringResource(R.string.st_quality_best)
    )
    val sound = if (settings.musicQuality.first == settings.musicQuality.second) SOUND_PRESETS.indexOf(settings.musicQuality.first) else -1
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            BigTile(
                index == sound, { settings.onMusicQuality(SOUND_PRESETS[index], SOUND_PRESETS[index]) }, Modifier.weight(1f),
                padding = PaddingValues(horizontal = 6.dp, vertical = 20.dp)
            ) {
                Bars(count = 3 + index * 2, tall = 0.4f + index * 0.3f, playing = index == sound)
                Text(
                    label, style = MaterialTheme.typography.titleMediumEmphasized, fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center, minLines = 2, maxLines = 2, modifier = Modifier.padding(top = 14.dp)
                )
            }
        }
    }
    // Stays, ticked, once allowed here; never shown to someone who already had.
    val askToNotify = rememberSaveable { !canNotify }
    JoinedRows(Modifier.padding(bottom = 12.dp)) {
        if (settings.videos) Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.HighQuality, contentDescription = null, modifier = Modifier.size(26.dp))
                Text(stringResource(R.string.st_video_quality), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            Choices(labels, VIDEO_PRESETS.indexOf(settings.videoQuality), onCard = true) {
                settings.onVideoQuality(VIDEO_PRESETS[it].first, VIDEO_PRESETS[it].second)
            }
        }
        SwitchRow(
            Icons.Rounded.SwapHoriz, stringResource(R.string.ob_crossfade), stringResource(R.string.ob_crossfade_sub),
            settings.crossfade, settings.onCrossfade
        )
        if (askToNotify) JoinedRow(
            Icons.Rounded.NotificationsActive, stringResource(R.string.settings_notifications),
            stringResource(
                if (settings.videos) { if (withFriends) R.string.ob_notify_friends else R.string.ob_notify_downloads }
                else if (withFriends) R.string.ob_notify_friends_music else R.string.ob_notify_downloads_music
            )
        ) {
            if (canNotify) Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.cd_granted), tint = LocalTone.current.pop)
            else AllowButton(onAskToNotify)
        }
    }
}

/** A little level meter: more bars, and taller, for better sound. The chosen one jumps up. */
@Composable
private fun Bars(count: Int, tall: Float, playing: Boolean) {
    val color = LocalContentColor.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(88.dp).clearAndSetSemantics { }
    ) {
        repeat(count) { index ->
            // Tallest in the middle, with every other one a little shorter.
            val middle = 1f - ((index - (count - 1) / 2f).absoluteValue / count)
            val rest = tall * middle * (if (index % 2 == 0) 1f else 0.72f)
            val height by animateFloatAsState(
                if (playing) rest else rest * 0.55f,
                androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 180f + index * 60f), label = "bar"
            )
            Box(Modifier.width(7.dp).fillMaxHeight(height.coerceIn(0.08f, 1f)).background(color, CircleShape))
        }
    }
}

/** One line under a title, in the page's own ink. */
@Composable
internal fun Line(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = modifier.padding(horizontal = 8.dp))
}
