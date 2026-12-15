package com.ivor.ivormusic.ui.settings
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R
import kotlin.math.roundToInt

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.ivor.ivormusic.data.NetworkPolicy
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import com.ivor.ivormusic.data.CacheManager
import com.ivor.ivormusic.data.MotionArtworkQuality
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.data.SessionManager
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoHomeConfiguration
import com.ivor.ivormusic.data.VideoHomeDestination
import com.ivor.ivormusic.ui.player.PlayerStylePicker
import com.ivor.ivormusic.ui.player.VisualizerSettingsSection
import com.ivor.ivormusic.ui.theme.ThemeMode

/**
 * The settings detail pages. Each one owns a single category from the hub.
 *
 * The re-sort matters as much as the split: video quality used to sit under
 * "Content Mode" while music quality sat under "Playback", so the same decision
 * lived in two places. Both now live on [PlaybackSettingsPage] behind one
 * Wi-Fi/mobile switch.
 */

/* ------------------------------------------------------------------ */
/* Account                                                             */
/* ------------------------------------------------------------------ */

// The Account page lives in AccountSettings.kt.

/* ------------------------------------------------------------------ */
/* Appearance                                                          */
/* ------------------------------------------------------------------ */

@Composable
internal fun AppearanceSettingsPage(
    paletteStyle: com.ivor.ivormusic.ui.theme.PaletteStyle,
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    colorPalette: String,
    onNavigateToColorPalette: () -> Unit,
    amoledTheme: Boolean,
    onAmoledThemeToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val paletteName = if (colorPalette == ThemePreferences.DEFAULT_COLOR_PALETTE) {
        "Dynamic (from wallpaper)"
    } else {
        com.ivor.ivormusic.ui.theme.findPalette(colorPalette)?.name ?: "Dynamic"
    }

    // Colours only. The app icon, display size, Home layout and touch
    // feedback that used to share this page each have a row of their own on
    // the Customization page.
    SettingsDetailScaffold(title = stringResource(R.string.settings_theme_and_colors), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_theme)) {
                SettingsCard {
                    ExpressiveThemeSelectGroup(
                        currentMode = currentThemeMode,
                        onModeSelected = onThemeModeChange,
                        textColor = MaterialTheme.colorScheme.onBackground,
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.sp_color_palette),
                        subtitle = if (colorPalette == ThemePreferences.DEFAULT_COLOR_PALETTE ||
                            colorPalette == "black" || colorPalette == "white") paletteName
                        else "$paletteName · ${stringResource(paletteStyle.labelRes)}",
                        onClick = onNavigateToColorPalette,
                        showChevron = true
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Contrast,
                        title = stringResource(R.string.sp_amoled_black),
                        subtitle = if (amoledTheme) {
                            "Pure black backgrounds in dark theme"
                        } else {
                            "Standard dark backgrounds"
                        },
                        enabled = amoledTheme,
                        onToggle = onAmoledThemeToggle,
                        explanation = stringResource(R.string.si_amoled)
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Home and navigation                                                 */
/* ------------------------------------------------------------------ */

@Composable
internal fun HomeNavigationSettingsPage(
    spotlightHome: Boolean,
    onSpotlightHomeToggle: (Boolean) -> Unit,
    nonExpressiveNavigationBar: Boolean,
    onNonExpressiveNavigationBarToggle: (Boolean) -> Unit,
    rotateWithDevice: Boolean,
    onRotateWithDeviceToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    // Read and written through the page's own preferences, as the mini
    // player's page does: Home holds an instance of its own and follows the
    // stored value.
    val navContext = androidx.compose.ui.platform.LocalContext.current
    val navPrefs = remember(navContext) { ThemePreferences(navContext) }
    val navigation = navPrefs.homeNavigation.collectAsState().value
    SettingsDetailScaffold(title = stringResource(R.string.sp_home_and_navigation), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.cz_section_opening)) {
                SettingsCard {
                    val tabs = com.ivor.ivormusic.data.StartTab.entries
                    SettingsChoiceRow(
                        icon = Icons.Rounded.Home,
                        title = stringResource(R.string.cz_start_screen),
                        subtitle = stringResource(R.string.cz_start_screen_sub),
                        labels = listOf(
                            stringResource(R.string.cz_start_last),
                            stringResource(R.string.tab_home),
                            stringResource(R.string.tab_search),
                            stringResource(R.string.tab_library)
                        ),
                        selectedIndex = tabs.indexOf(navigation.startTab),
                        onSelect = { navPrefs.setHomeNavigation(navigation.copy(startTab = tabs[it])) }
                    )
                    val modes = com.ivor.ivormusic.data.StartMode.entries
                    SettingsChoiceRow(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(R.string.cz_start_mode),
                        subtitle = stringResource(R.string.cz_start_mode_sub),
                        labels = listOf(
                            stringResource(R.string.cz_start_last),
                            stringResource(R.string.cz_start_mode_music),
                            stringResource(R.string.cz_start_mode_video)
                        ),
                        selectedIndex = modes.indexOf(navigation.startMode),
                        onSelect = { navPrefs.setHomeNavigation(navigation.copy(startMode = modes[it])) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Keyboard,
                        title = stringResource(R.string.cz_search_keyboard),
                        subtitle = stringResource(R.string.cz_search_keyboard_sub),
                        enabled = navigation.searchOpensKeyboard,
                        onToggle = {
                            navPrefs.setHomeNavigation(navigation.copy(searchOpensKeyboard = it))
                        }
                    )
                }
            }
        }

        // What music Home and the Library show (#373). Your playlists, and
        // the last Library tab left on, cannot be switched off.
        item {
            SettingsSection(title = stringResource(R.string.cz_section_home_sections)) {
                SettingsCard {
                    com.ivor.ivormusic.data.HomeSection.entries.forEach { section ->
                        val (icon, title) = when (section) {
                            com.ivor.ivormusic.data.HomeSection.SPEED_DIAL ->
                                Icons.Rounded.Apps to stringResource(R.string.home_section_speed_dial)
                            com.ivor.ivormusic.data.HomeSection.RECENT_ALBUMS ->
                                Icons.Rounded.Album to stringResource(R.string.home_section_recent_albums)
                            com.ivor.ivormusic.data.HomeSection.ARTISTS ->
                                Icons.Rounded.Person to stringResource(R.string.cz_home_section_artists)
                            com.ivor.ivormusic.data.HomeSection.MIXES ->
                                Icons.AutoMirrored.Rounded.QueueMusic to stringResource(R.string.home_section_mixes)
                            com.ivor.ivormusic.data.HomeSection.JUMP_BACK_IN ->
                                Icons.Rounded.History to stringResource(R.string.home_section_jump_back_in)
                        }
                        SettingsToggleRow(
                            icon = icon,
                            title = title,
                            subtitle = stringResource(R.string.cz_home_section_sub),
                            enabled = navigation.shows(section),
                            onToggle = { show ->
                                val hidden = navigation.hiddenHomeSections.toMutableSet()
                                if (show) hidden.remove(section) else hidden.add(section)
                                navPrefs.setHomeNavigation(navigation.copy(hiddenHomeSections = hidden))
                            }
                        )
                    }
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.cz_section_library_tabs)) {
                SettingsCard {
                    val tabs = com.ivor.ivormusic.ui.library.LibraryTab.entries
                    val shown = tabs.count { it.name !in navigation.hiddenLibraryTabs }
                    tabs.forEach { tab ->
                        val visible = tab.name !in navigation.hiddenLibraryTabs
                        SettingsToggleRow(
                            icon = Icons.Rounded.LibraryMusic,
                            title = stringResource(tab.labelRes),
                            subtitle = stringResource(R.string.cz_library_tab_sub),
                            enabled = visible,
                            // The last tab showing stays on.
                            available = !(visible && shown == 1),
                            onToggle = { show ->
                                val hidden = navigation.hiddenLibraryTabs.toMutableSet()
                                if (show) hidden.remove(tab.name) else hidden.add(tab.name)
                                if (hidden.size < tabs.size) {
                                    navPrefs.setHomeNavigation(navigation.copy(hiddenLibraryTabs = hidden))
                                }
                            }
                        )
                    }
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.cz_section_top_bar)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.WavingHand,
                        title = stringResource(R.string.cz_top_bar_greeting),
                        subtitle = stringResource(R.string.cz_top_bar_greeting_sub),
                        enabled = navigation.showGreeting,
                        onToggle = { navPrefs.setHomeNavigation(navigation.copy(showGreeting = it)) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.cz_top_bar_downloads),
                        subtitle = stringResource(R.string.cz_top_bar_downloads_sub),
                        enabled = navigation.alwaysShowDownloads,
                        onToggle = {
                            navPrefs.setHomeNavigation(navigation.copy(alwaysShowDownloads = it))
                        }
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.cz_section_home_layout)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Home,
                        title = stringResource(R.string.sp_spotlight_home),
                        subtitle = if (spotlightHome) {
                            "Shortcut grid, quick picks and artwork shelves"
                        } else {
                            "Classic Home with a hero and carousels"
                        },
                        enabled = spotlightHome,
                        onToggle = onSpotlightHomeToggle,
                        explanation = stringResource(R.string.si_spotlight)
                    )
                    // The toggle alone changed the whole Home screen blind.
                    // These schematics show what each layout is before it is
                    // chosen, and tapping one is the same choice as the switch.
                    PreviewToggleCards(
                        leftLabel = stringResource(R.string.sp_home_classic),
                        rightLabel = stringResource(R.string.sp_home_spotlight),
                        rightSelected = spotlightHome,
                        onSelect = onSpotlightHomeToggle,
                        leftPreview = { HomeClassicPreview() },
                        rightPreview = { HomeSpotlightPreview() }
                    )

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.Rounded.Dashboard,
                        title = stringResource(R.string.sp_non_expressive_nav),
                        subtitle = if (nonExpressiveNavigationBar) {
                            "Standard Material 3 bar with fixed labels"
                        } else {
                            "Expressive floating navigation"
                        },
                        enabled = nonExpressiveNavigationBar,
                        onToggle = onNonExpressiveNavigationBarToggle,
                        explanation = stringResource(R.string.si_nav_bar)
                    )
                    PreviewToggleCards(
                        leftLabel = stringResource(R.string.sp_nav_floating),
                        rightLabel = stringResource(R.string.sp_nav_standard),
                        rightSelected = nonExpressiveNavigationBar,
                        onSelect = onNonExpressiveNavigationBarToggle,
                        leftPreview = { NavFloatingPreview() },
                        rightPreview = { NavStandardPreview() }
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.cz_section_nav_bar)) {
                SettingsCard {
                    val labelChoices = com.ivor.ivormusic.data.NavTabLabels.entries
                    SettingsChoiceRow(
                        icon = Icons.Rounded.Dashboard,
                        title = stringResource(R.string.cz_tab_labels),
                        subtitle = stringResource(R.string.cz_tab_labels_sub),
                        labels = listOf(
                            stringResource(R.string.cz_tab_labels_auto),
                            stringResource(R.string.cz_tab_labels_always),
                            stringResource(R.string.cz_tab_labels_selected),
                            stringResource(R.string.cz_tab_labels_never)
                        ),
                        selectedIndex = labelChoices.indexOf(navigation.tabLabels),
                        onSelect = {
                            navPrefs.setHomeNavigation(navigation.copy(tabLabels = labelChoices[it]))
                        }
                    )
                    // Only the floating bar hides; the standard one is
                    // pinned, so the switch has nothing to do there.
                    SettingsToggleRow(
                        icon = Icons.Rounded.VerticalAlignBottom,
                        title = stringResource(R.string.cz_bar_hides),
                        subtitle = stringResource(
                            if (nonExpressiveNavigationBar) R.string.cz_bar_hides_unavailable
                            else R.string.cz_bar_hides_sub
                        ),
                        enabled = navigation.barHidesOnScroll && !nonExpressiveNavigationBar,
                        onToggle = { navPrefs.setHomeNavigation(navigation.copy(barHidesOnScroll = it)) },
                        available = !nonExpressiveNavigationBar
                    )
                }
            }
        }

        item {
            val context = androidx.compose.ui.platform.LocalContext.current
            val drawBesideCutout = navPrefs.drawBesideCutout.collectAsState().value
            SettingsSection(title = stringResource(R.string.sp_display_section)) {
                SettingsCard {
                    // Phones only. A large screen always follows the device
                    // (AppOrientation), so the switch would do nothing there.
                    if (!com.ivor.ivormusic.ui.theme.AppOrientation.isLargeScreen(context)) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.ScreenRotation,
                            title = stringResource(R.string.sp_rotate_with_device),
                            subtitle = stringResource(
                                if (rotateWithDevice) R.string.sp_rotate_with_device_on
                                else R.string.sp_rotate_with_device_off
                            ),
                            enabled = rotateWithDevice,
                            onToggle = onRotateWithDeviceToggle,
                            explanation = stringResource(R.string.si_rotate_with_device)
                        )
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.Fullscreen,
                        title = stringResource(R.string.sp_draw_beside_cutout),
                        subtitle = stringResource(
                            if (drawBesideCutout) R.string.sp_draw_beside_cutout_on
                            else R.string.sp_draw_beside_cutout_off
                        ),
                        enabled = drawBesideCutout,
                        onToggle = navPrefs::setDrawBesideCutout,
                        explanation = stringResource(R.string.si_draw_beside_cutout)
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Gestures and feedback                                               */
/* ------------------------------------------------------------------ */

@Composable
internal fun GesturesSettingsPage(
    hapticsLevel: String,
    onHapticsLevelChange: (String) -> Unit,
    playlistSwipeEnabled: Boolean,
    onPlaylistSwipeEnabledToggle: (Boolean) -> Unit,
    playlistSwipeStartAction: String,
    onPlaylistSwipeStartActionChange: (String) -> Unit,
    playlistSwipeEndAction: String,
    onPlaylistSwipeEndActionChange: (String) -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_gestures), onBack = onBack) {
        // Haptics respond to every touch in the app - drags, toggles, the nav
        // bar - so they sit with the gestures rather than with playback.
        item {
            SettingsSection(title = stringResource(R.string.sp_touch_feedback)) {
                SettingsCard {
                    HapticsLevelSelector(
                        hapticsLevel = hapticsLevel,
                        onHapticsLevelChange = onHapticsLevelChange
                    )
                }
            }
        }

        // The music player's cover. Read and written here rather than
        // threaded through SettingsScreen, like the newer pages.
        item {
            val context = LocalContext.current
            val prefs = remember(context) { ThemePreferences(context) }
            val coverSeek by prefs.coverDoubleTapSeek.collectAsState()
            SettingsSection(title = stringResource(R.string.sp_music_player_gestures)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = stringResource(R.string.sp_cover_double_tap_seek),
                        subtitle = stringResource(R.string.sp_cover_double_tap_seek_sub),
                        enabled = coverSeek,
                        onToggle = prefs::setCoverDoubleTapSeek,
                    )
                }
            }
        }

        // Swipe actions apply to every playlist song list - local, YouTube
        // and saved.
        item {
            SettingsSection(title = stringResource(R.string.sp_playlist_songs)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = stringResource(R.string.sp_playlist_swipe),
                        subtitle = if (playlistSwipeEnabled) {
                            stringResource(R.string.sp_playlist_swipe_sub_on)
                        } else {
                            stringResource(R.string.sp_playlist_swipe_sub_off)
                        },
                        enabled = playlistSwipeEnabled,
                        onToggle = onPlaylistSwipeEnabledToggle,
                        explanation = stringResource(R.string.si_playlist_swipe)
                    )

                    AnimatedVisibility(
                        visible = playlistSwipeEnabled,
                        enter = fadeIn(tween(200)) + slideInVertically(
                            initialOffsetY = { -it / 4 },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                        ),
                        exit = fadeOut(tween(150))
                    ) {
                        Column {
                            SettingsDivider()
                            PlaylistSwipeActionSelector(
                                title = stringResource(R.string.sp_playlist_swipe_right),
                                selected = playlistSwipeStartAction,
                                onSelect = onPlaylistSwipeStartActionChange
                            )
                            SettingsDivider()
                            PlaylistSwipeActionSelector(
                                title = stringResource(R.string.sp_playlist_swipe_left),
                                selected = playlistSwipeEndAction,
                                onSelect = onPlaylistSwipeEndActionChange
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Appearance previews                                                 */
/* ------------------------------------------------------------------ */

/**
 * Two schematic option cards under a layout toggle. Tapping a card commits the
 * choice, so the preview is a control rather than an illustration; the switch
 * above stays because a switch is what settings muscle memory reaches for.
 */
@Composable
private fun PreviewToggleCards(
    leftLabel: String,
    rightLabel: String,
    rightSelected: Boolean,
    onSelect: (Boolean) -> Unit,
    leftPreview: @Composable () -> Unit,
    rightPreview: @Composable () -> Unit,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PreviewOptionCard(
            label = leftLabel,
            selected = !rightSelected,
            onClick = { if (rightSelected) { haptics.confirm(); onSelect(false) } },
            modifier = Modifier.weight(1f),
            preview = leftPreview
        )
        PreviewOptionCard(
            label = rightLabel,
            selected = rightSelected,
            onClick = { if (!rightSelected) { haptics.confirm(); onSelect(true) } },
            modifier = Modifier.weight(1f),
            preview = rightPreview
        )
    }
}

@Composable
private fun PreviewOptionCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        },
        label = "previewBorder"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(2.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.78f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                preview()
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

/** A thin schematic text line for the preview cards. */
@Composable
private fun PreviewLine(widthFraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(5.dp)
            .clip(RoundedCornerShape(2.5.dp))
            .background(color)
    )
}

@Composable
private fun HomeClassicPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        PreviewLine(0.5f, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        // The hero, the classic Home's signature.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        )
        repeat(2) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (row == 0) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSpotlightPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        PreviewLine(0.5f, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        // The shortcut grid.
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(1.dp))
        // Artwork shelves.
        repeat(2) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (row == 0) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun NavPreviewContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
        PreviewLine(0.55f, line)
        PreviewLine(0.9f, line)
        PreviewLine(0.75f, line)
        PreviewLine(0.85f, line)
    }
}

@Composable
private fun NavDots(tint: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(4) { index ->
            Box(
                modifier = Modifier
                    .size(if (index == 0) 5.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (index == 0) tint else tint.copy(alpha = 0.45f))
            )
        }
    }
}

@Composable
private fun NavFloatingPreview() {
    Box(modifier = Modifier.fillMaxSize()) {
        NavPreviewContent()
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .fillMaxWidth(0.7f)
                .height(16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            NavDots(MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun NavStandardPreview() {
    Box(modifier = Modifier.fillMaxSize()) {
        NavPreviewContent()
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(18.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            NavDots(MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The haptics dial, extracted so Appearance can host it. It lived on the
 * Playback page, but haptics answer every touch in the app - it was the one
 * setting there that had nothing to do with playback.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HapticsLevelSelector(
    hapticsLevel: String,
    onHapticsLevelChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = stringResource(R.string.sp_haptics),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        val levelSubtitle = when (hapticsLevel) {
            "off" -> stringResource(R.string.sp_haptics_sub_off)
            "subtle" -> stringResource(R.string.sp_haptics_sub_subtle)
            "expressive" -> stringResource(R.string.sp_haptics_sub_expressive)
            else -> stringResource(R.string.sp_haptics_sub_balanced)
        }
        Text(
            text = levelSubtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
        val levels = listOf("off", "subtle", "balanced", "expressive")
        val labels = listOf(
            stringResource(R.string.haptic_level_off),
            stringResource(R.string.haptic_level_subtle),
            stringResource(R.string.haptic_level_balanced),
            stringResource(R.string.haptic_level_rich)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                ButtonGroupDefaults.ConnectedSpaceBetween
            ),
        ) {
            levels.forEachIndexed { index, value ->
                ToggleButton(
                    checked = hapticsLevel == value,
                    onCheckedChange = { onHapticsLevelChange(value) },
                    modifier = Modifier.weight(1f),
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        levels.lastIndex ->
                            ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(labels[index], maxLines = 1)
                }
            }
        }
    }
}

/**
 * Which rung of Apple's ladder a cover is drawn from. A segmented control rather than a
 * dialog for the reason Spotlight's filter row is one: four mutually exclusive settings of
 * the same dial, which M3 Expressive draws as connected [ToggleButton]s.
 *
 * The subtitle names the resolution and the data cost of the selected tier, because the
 * difference between them is bytes rather than anything visible in the row itself.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MotionArtworkQualitySelector(
    quality: MotionArtworkQuality,
    onQualityChange: (MotionArtworkQuality) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = stringResource(R.string.sp_motion_artwork_quality),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(
                when (quality) {
                    MotionArtworkQuality.SAVER -> R.string.sp_motion_artwork_quality_sub_saver
                    MotionArtworkQuality.BALANCED -> R.string.sp_motion_artwork_quality_sub_balanced
                    MotionArtworkQuality.HIGH -> R.string.sp_motion_artwork_quality_sub_high
                    MotionArtworkQuality.MAXIMUM -> R.string.sp_motion_artwork_quality_sub_maximum
                }
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
        val tiers = MotionArtworkQuality.entries
        val labels = listOf(
            stringResource(R.string.motion_quality_saver),
            stringResource(R.string.motion_quality_balanced),
            stringResource(R.string.motion_quality_high),
            stringResource(R.string.motion_quality_maximum)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                ButtonGroupDefaults.ConnectedSpaceBetween
            ),
        ) {
            tiers.forEachIndexed { index, tier ->
                ToggleButton(
                    checked = quality == tier,
                    onCheckedChange = { onQualityChange(tier) },
                    modifier = Modifier.weight(1f),
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        tiers.lastIndex ->
                            ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(labels[index], maxLines = 1)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Player                                                              */
/* ------------------------------------------------------------------ */

@Composable
internal fun PlayerSettingsPage(
    playerStyle: PlayerStyle,
    onPlayerStyleChange: (PlayerStyle) -> Unit,
    playerArtworkColors: Boolean,
    onPlayerArtworkColorsToggle: (Boolean) -> Unit,
    motionArtwork: Boolean,
    onMotionArtworkToggle: (Boolean) -> Unit,
    motionArtworkWifiOnly: Boolean,
    onMotionArtworkWifiOnlyToggle: (Boolean) -> Unit,
    motionArtworkQuality: MotionArtworkQuality,
    onMotionArtworkQualityChange: (MotionArtworkQuality) -> Unit,
    waveformSeekBar: Boolean,
    onWaveformSeekBarToggle: (Boolean) -> Unit,
    ambientBackground: Boolean,
    onAmbientBackgroundToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_player), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_style)) {
                SettingsCard {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(R.string.sp_style_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        PlayerStylePicker(
                            currentStyle = playerStyle,
                            onStyleSelected = onPlayerStyleChange
                        )
                    }
                }
            }
        }

        item {
            SettingsNotice(
                icon = Icons.Rounded.Info,
                text = stringResource(R.string.sp_style_switch_hint),
            )
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_motion_artwork)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.PlayCircle,
                        title = stringResource(R.string.sp_motion_artwork),
                        subtitle = stringResource(R.string.sp_motion_artwork_sub),
                        enabled = motionArtwork,
                        onToggle = onMotionArtworkToggle,
                        explanation = stringResource(R.string.si_motion_artwork)
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Wifi,
                        title = stringResource(R.string.sp_motion_artwork_wifi),
                        subtitle = stringResource(R.string.sp_motion_artwork_wifi_sub),
                        enabled = motionArtworkWifiOnly,
                        onToggle = onMotionArtworkWifiOnlyToggle
                    )
                    if (motionArtwork) {
                        SettingsDivider()
                        MotionArtworkQualitySelector(
                            quality = motionArtworkQuality,
                            onQualityChange = onMotionArtworkQualityChange,
                        )
                    }
                }
            }
        }
        item {
            SettingsNotice(
                icon = Icons.Rounded.Info,
                text = stringResource(R.string.si_motion_artwork)
            )
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_colors)) {
                SettingsCard {
                    AlbumColorsScopeRow(
                        albumColors = playerArtworkColors,
                        onAlbumColorsChange = onPlayerArtworkColorsToggle
                    )
                    SettingsDivider()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.sp_ambient_background),
                        subtitle = if (ambientBackground) {
                            "Dynamic colors from album art"
                        } else {
                            "Solid background"
                        },
                        enabled = ambientBackground,
                        onToggle = onAmbientBackgroundToggle,
                        explanation = stringResource(R.string.si_ambient)
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_waveform)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.sp_waveform),
                        subtitle = stringResource(R.string.sp_waveform_sub),
                        enabled = waveformSeekBar,
                        onToggle = onWaveformSeekBarToggle,
                        explanation = stringResource(R.string.si_waveform)
                    )
                }
            }
        }

        // Editorial only, so it is offered only while Editorial is the style.
        // Read and written here rather than threaded through SettingsScreen,
        // like the newer pages.
        if (playerStyle == PlayerStyle.EDITORIAL) {
            item {
                val context = LocalContext.current
                val prefs = remember(context) { ThemePreferences(context) }
                val oneRow by prefs.editorialOneRow.collectAsState()
                SettingsSection(title = stringResource(R.string.sp_style)) {
                    SettingsCard {
                        SettingsToggleRow(
                            icon = Icons.Rounded.SkipNext,
                            title = stringResource(R.string.sp_editorial_one_row),
                            subtitle = stringResource(R.string.sp_editorial_one_row_sub),
                            enabled = oneRow,
                            onToggle = prefs::setEditorialOneRow,
                        )
                    }
                }
            }
        }

        item {
            VisualizerSettingsSection()
        }
    }
}

/* ------------------------------------------------------------------ */
/* Playback and quality                                                */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlaybackSettingsPage(
    crossfadeEnabled: Boolean,
    onCrossfadeEnabledToggle: (Boolean) -> Unit,
    crossfadeAuto: Boolean,
    onCrossfadeAutoChange: (Boolean) -> Unit,
    crossfadeDurationMs: Int,
    onCrossfadeDurationChange: (Int) -> Unit,
    normalizeVolume: Boolean,
    onNormalizeVolumeToggle: (Boolean) -> Unit,
    discordPresence: Boolean,
    onDiscordPresenceToggle: (Boolean) -> Unit,
    rememberVideoBrightness: Boolean,
    onRememberVideoBrightnessToggle: (Boolean) -> Unit,
    pipButtons: String,
    onPipButtonsChange: (String) -> Unit,
    autoLoadQueue: Boolean,
    onAutoLoadQueueToggle: (Boolean) -> Unit,
    saveMusicHistory: Boolean,
    onSaveMusicHistoryToggle: (Boolean) -> Unit,
    musicQualityWifi: String,
    musicQualityMobile: String,
    videoQualityWifi: String,
    videoQualityMobile: String,
    preferHdr: Boolean,
    onPreferHdrToggle: (Boolean) -> Unit,
    frameInterpolation: Boolean,
    onFrameInterpolationToggle: (Boolean) -> Unit,
    frameInterpolationMaxFps: Int,
    onFrameInterpolationMaxFpsChange: (Int) -> Unit,
    onOpenQualityPicker: (QualityDialogTarget) -> Unit,
    onBack: () -> Unit
) {
    // Which network the quality rows below are talking about. Reframing the
    // whole block beats four near-identical rows that each name their network
    // in the title.
    var showingWifi by remember { mutableStateOf(true) }

    SettingsDetailScaffold(title = stringResource(R.string.settings_playback_and_quality), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_playback)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.sp_song_transitions),
                        subtitle = when {
                            !crossfadeEnabled -> "Songs change without an overlap"
                            crossfadeAuto -> "AutoMix adapts to each song, up to 15s"
                            else -> "Always overlap by ${crossfadeDurationMs / 1000}s"
                        },
                        onClick = {
                            if (crossfadeEnabled) {
                                onCrossfadeEnabledToggle(false)
                            } else {
                                onCrossfadeAutoChange(true)
                                onCrossfadeEnabledToggle(true)
                            }
                        },
                        explanation = stringResource(R.string.si_crossfade),
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val selectedIndex = when {
                            !crossfadeEnabled -> 0
                            crossfadeAuto -> 1
                            else -> 2
                        }
                        val labels = listOf(
                            stringResource(R.string.haptic_level_off),
                            stringResource(R.string.sp_crossfade_automix),
                            stringResource(R.string.sp_crossfade_manual)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(
                                ButtonGroupDefaults.ConnectedSpaceBetween
                            ),
                        ) {
                            labels.forEachIndexed { index, label ->
                                ToggleButton(
                                    checked = selectedIndex == index,
                                    onCheckedChange = {
                                        when (index) {
                                            0 -> onCrossfadeEnabledToggle(false)
                                            1 -> {
                                                onCrossfadeAutoChange(true)
                                                onCrossfadeEnabledToggle(true)
                                            }
                                            2 -> {
                                                onCrossfadeAutoChange(false)
                                                onCrossfadeEnabledToggle(true)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        labels.lastIndex ->
                                            ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    },
                                    colors = ToggleButtonDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                ) {
                                    Text(label)
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = crossfadeEnabled && !crossfadeAuto,
                            enter = fadeIn(tween(200)) + slideInVertically(
                                initialOffsetY = { -it / 4 },
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            ),
                            exit = fadeOut(tween(150))
                        ) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                Text(
                                    text = "Duration: ${crossfadeDurationMs / 1000}s",
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Slider(
                                    value = crossfadeDurationMs.toFloat(),
                                    onValueChange = { onCrossfadeDurationChange(it.toInt()) },
                                    valueRange = 1000f..15000f,
                                    steps = 13,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.Rounded.VolumeUp,
                        title = stringResource(R.string.sp_normalise_volume),
                        // Says what it does to the sound rather than naming the
                        // mechanism: nobody is looking for "loudness
                        // normalisation to -14 LKFS", they are looking for the
                        // reason one song is twice as loud as the last.
                        subtitle = stringResource(R.string.sp_normalise_volume_sub),
                        enabled = normalizeVolume,
                        onToggle = onNormalizeVolumeToggle,
                        explanation = stringResource(R.string.si_normalize)
                    )

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = stringResource(R.string.sp_auto_load_queue),
                        subtitle = stringResource(R.string.sp_auto_load_queue_sub),
                        enabled = autoLoadQueue,
                        onToggle = onAutoLoadQueueToggle,
                        explanation = stringResource(R.string.si_auto_queue)
                    )

                    SettingsDivider()

                    // Reads and writes its own snapshot, like Pitch below: the
                    // player reads the preference fresh when it adds songs.
                    val queueContext = androidx.compose.ui.platform.LocalContext.current
                    val queuePrefs = androidx.compose.runtime.remember(queueContext) {
                        com.ivor.ivormusic.data.ThemePreferences(queueContext)
                    }
                    val skipRecent by queuePrefs.queueSkipRecent.collectAsState()
                    SettingsToggleRow(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.sp_queue_skip_recent),
                        subtitle = stringResource(R.string.sp_queue_skip_recent_sub),
                        enabled = skipRecent,
                        onToggle = queuePrefs::setQueueSkipRecent
                    )

                    SettingsDivider()

                    // Reads and writes its own snapshot, as the newer pages do,
                    // rather than threading through SettingsScreen: the player
                    // and the service follow the preference live.
                    val pitchContext = androidx.compose.ui.platform.LocalContext.current
                    val pitchPrefs = androidx.compose.runtime.remember(pitchContext) {
                        com.ivor.ivormusic.data.ThemePreferences(pitchContext)
                    }
                    val pitchControl by pitchPrefs.pitchControlEnabled.collectAsState()
                    SettingsToggleRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.sp_pitch_control),
                        subtitle = stringResource(R.string.sp_pitch_control_sub),
                        enabled = pitchControl,
                        onToggle = pitchPrefs::setPitchControlEnabled,
                        explanation = stringResource(R.string.si_pitch_control)
                    )

                    SettingsDivider()

                    // Device-local, and not the same switch as "Save Watch
                    // History" on the Account page - that one governs the
                    // YouTube account's history. The subtitle spells out what
                    // stops growing, because this feeds four other surfaces.
                    SettingsToggleRow(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.sp_save_listening_history),
                        subtitle = if (saveMusicHistory) {
                            "Songs you play are logged on this device"
                        } else {
                            "Paused: new plays are not recorded"
                        },
                        enabled = saveMusicHistory,
                        onToggle = onSaveMusicHistoryToggle,
                        explanation = stringResource(R.string.si_music_history)
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_integrations)) {
                SettingsCard {
                    // Shows what is playing on the user's Discord profile
                    // through the Discord app itself. Needs no account in
                    // Koda - it publishes as the Koda application - so the
                    // copy says exactly that.
                    SettingsToggleRow(
                        icon = Icons.Rounded.Public,
                        title = stringResource(R.string.sp_discord_presence),
                        subtitle = if (discordPresence) {
                            stringResource(R.string.sp_discord_presence_sub_on)
                        } else {
                            stringResource(R.string.sp_discord_presence_sub_off)
                        },
                        enabled = discordPresence,
                        onToggle = onDiscordPresenceToggle,
                        explanation = stringResource(R.string.si_discord)
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_streaming_quality)) {
                SettingsCard {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HighQuality,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.sp_quality_per_network),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.sp_quality_network_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val networkOptions = listOf(
                            true to Pair(Icons.Rounded.Wifi, stringResource(R.string.wifi)),
                            false to Pair(Icons.Rounded.SignalCellularAlt, stringResource(R.string.mobile_data)),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(
                                ButtonGroupDefaults.ConnectedSpaceBetween
                            ),
                        ) {
                            networkOptions.forEachIndexed { index, (wifi, presentation) ->
                                ToggleButton(
                                    checked = showingWifi == wifi,
                                    onCheckedChange = { showingWifi = wifi },
                                    modifier = Modifier.weight(1f),
                                    shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        networkOptions.lastIndex ->
                                            ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    },
                                    colors = ToggleButtonDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = presentation.first,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(presentation.second)
                                }
                            }
                        }
                    }

                    SettingsDivider()

                    SettingsRow(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.sp_music_quality),
                        subtitle = musicQualityLabel(
                            if (showingWifi) musicQualityWifi else musicQualityMobile
                        ),
                        onClick = {
                            onOpenQualityPicker(
                                if (showingWifi) QualityDialogTarget.MUSIC_WIFI
                                else QualityDialogTarget.MUSIC_MOBILE
                            )
                        },
                        showChevron = true
                    )

                    SettingsDivider()

                    SettingsRow(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(R.string.sp_video_quality),
                        subtitle = videoQualityLabel(
                            if (showingWifi) videoQualityWifi else videoQualityMobile
                        ),
                        onClick = {
                            onOpenQualityPicker(
                                if (showingWifi) QualityDialogTarget.VIDEO_WIFI
                                else QualityDialogTarget.VIDEO_MOBILE
                            )
                        },
                        showChevron = true
                    )

                    SettingsDivider()

                    // Only GLES 3.2 GPUs run Smooth motion's engine, and there is
                    // no lesser one, so on any other phone it is off whatever the
                    // stored setting says (a backup from another phone).
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val interpolationSupported = remember(context) {
                        com.ivor.ivormusic.service.FrameInterpolationSupport.isSupported(context)
                    }

                    SettingsToggleRow(
                        icon = Icons.Rounded.HdrOn,
                        title = stringResource(R.string.sp_prefer_hdr),
                        // The HDR ladder is withheld while Smooth motion is on,
                        // so the row says why an enabled switch does nothing.
                        subtitle = stringResource(
                            if (frameInterpolation && interpolationSupported && preferHdr) {
                                R.string.sp_prefer_hdr_sub_blocked
                            } else {
                                R.string.sp_prefer_hdr_sub
                            }
                        ),
                        enabled = preferHdr,
                        onToggle = onPreferHdrToggle,
                        explanation = stringResource(R.string.si_hdr)
                    )

                    SettingsDivider()

                    // Turning it on goes through a warning dialog hosted by
                    // SettingsScreen; turning it off is immediate. Unsupported
                    // phones get the row disabled, saying why.
                    SettingsToggleRow(
                        icon = Icons.Rounded.Animation,
                        title = stringResource(R.string.sp_frame_interpolation),
                        subtitle = stringResource(
                            when {
                                !interpolationSupported -> R.string.sp_frame_interpolation_sub_unsupported
                                frameInterpolation -> R.string.sp_frame_interpolation_sub_on
                                else -> R.string.sp_frame_interpolation_sub_off
                            }
                        ),
                        enabled = frameInterpolation && interpolationSupported,
                        onToggle = onFrameInterpolationToggle,
                        explanation = stringResource(R.string.si_frame_interpolation),
                        available = interpolationSupported
                    )

                    AnimatedVisibility(
                        visible = frameInterpolation && interpolationSupported,
                        enter = fadeIn(tween(200)) + slideInVertically(
                            initialOffsetY = { -it / 4 },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                        ),
                        exit = fadeOut(tween(150))
                    ) {
                        FrameInterpolationRateChoice(
                            maxFps = frameInterpolationMaxFps,
                            onMaxFpsChange = onFrameInterpolationMaxFpsChange
                        )
                    }
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_video_section)) {
                SettingsCard {
                    // The fullscreen brightness drag. Default keeps the
                    // behaviour the player has always had; off means every
                    // fullscreen video reopens at the system level.
                    SettingsToggleRow(
                        icon = Icons.Rounded.BrightnessMedium,
                        title = stringResource(R.string.sp_remember_brightness),
                        subtitle = if (rememberVideoBrightness) {
                            "Videos reopen at the brightness you last set"
                        } else {
                            "Videos reopen at the system brightness"
                        },
                        enabled = rememberVideoBrightness,
                        onToggle = onRememberVideoBrightnessToggle,
                        explanation = stringResource(R.string.si_brightness)
                    )

                    SettingsDivider()

                    PipButtonsSetting(value = pipButtons, onChange = onPipButtonsChange)
                }
            }
        }
    }
}

/**
 * What flanks play/pause in the picture-in-picture window. Android lays out
 * three actions on a phone, so the choice is what the two side slots do, not
 * how many there are. Drawn like the song-transitions control: a row that
 * says what the window will show, over a connected button group.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PipButtonsSetting(value: String, onChange: (String) -> Unit) {
    val seek = value == com.ivor.ivormusic.data.ThemePreferences.PIP_BUTTONS_SEEK
    SettingsRow(
        icon = Icons.Rounded.PictureInPictureAlt,
        title = stringResource(R.string.sp_pip_buttons),
        subtitle = stringResource(
            if (seek) R.string.sp_pip_buttons_seek_sub else R.string.sp_pip_buttons_videos_sub
        ),
        onClick = {
            onChange(
                if (seek) com.ivor.ivormusic.data.ThemePreferences.PIP_BUTTONS_VIDEOS
                else com.ivor.ivormusic.data.ThemePreferences.PIP_BUTTONS_SEEK
            )
        },
        explanation = stringResource(R.string.si_pip_buttons),
    )
    val options = listOf(
        com.ivor.ivormusic.data.ThemePreferences.PIP_BUTTONS_VIDEOS to
            stringResource(R.string.sp_pip_buttons_videos),
        com.ivor.ivormusic.data.ThemePreferences.PIP_BUTTONS_SEEK to
            stringResource(R.string.sp_pip_buttons_seek)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, (key, label) ->
            ToggleButton(
                checked = value == key,
                onCheckedChange = { onChange(key) },
                modifier = Modifier.weight(1f),
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(label)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Content and feeds                                                   */
/* ------------------------------------------------------------------ */

@Composable
internal fun ContentSettingsPage(
    localOnlyMode: Boolean,
    onLocalOnlyModeToggle: (Boolean) -> Unit,
    videoMode: Boolean,
    onVideoModeToggle: (Boolean) -> Unit,
    homeModeToggleEnabled: Boolean,
    onHomeModeToggleChange: (Boolean) -> Unit,
    timedCommentsEnabled: Boolean,
    onTimedCommentsToggle: (Boolean) -> Unit,
    shortsEnabled: Boolean,
    onShortsEnabledToggle: (Boolean) -> Unit,
    shortsHardBlock: Boolean,
    onShortsHardBlockToggle: (Boolean) -> Unit,
    returnDislike: Boolean,
    onReturnDislikeToggle: (Boolean) -> Unit,
    contentRegion: String,
    onShowContentRegion: () -> Unit,
    shortsHiddenActions: Set<String>,
    onShowShortsButtons: () -> Unit,
    showRecentSearches: Boolean,
    onShowRecentSearchesToggle: (Boolean) -> Unit,
    showRelatedVideos: Boolean,
    onShowRelatedVideosToggle: (Boolean) -> Unit,
    inlinePreviews: Boolean,
    onInlinePreviewsToggle: (Boolean) -> Unit,
    compactVideoHome: Boolean,
    onCompactVideoHomeToggle: (Boolean) -> Unit,
    onNavigateToNotInterested: () -> Unit,
    onNavigateToTaste: () -> Unit,
    onNavigateToVideoHome: () -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_content_and_feeds), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_mode)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.CloudOff,
                        title = stringResource(R.string.sp_local_only),
                        subtitle = if (localOnlyMode) {
                            "Offline: device library only, no internet"
                        } else {
                            "YouTube features enabled"
                        },
                        enabled = localOnlyMode,
                        onToggle = onLocalOnlyModeToggle,
                        explanation = stringResource(R.string.si_local_only)
                    )

                    // Everything below is about YouTube content, which local-only
                    // mode switches off wholesale.
                    AnimatedVisibility(
                        visible = !localOnlyMode,
                        enter = fadeIn(tween(200)) + slideInVertically(
                            initialOffsetY = { -it / 4 },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                        ),
                        exit = fadeOut(tween(150))
                    ) {
                        Column {
                            SettingsDivider()
                            ExpressiveVideoModeToggleItem(
                                enabled = videoMode,
                                onToggle = onVideoModeToggle,
                                textColor = MaterialTheme.colorScheme.onBackground,
                                secondaryTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                accentColor = MaterialTheme.colorScheme.primary
                            )
                            SettingsDivider()
                            SettingsToggleRow(
                                icon = Icons.Rounded.ToggleOn,
                                title = stringResource(R.string.sp_home_mode_toggle),
                                subtitle = if (homeModeToggleEnabled) {
                                    "Switch music and video from the Home header"
                                } else {
                                    "Change the mode here in Settings only"
                                },
                                enabled = homeModeToggleEnabled,
                                onToggle = onHomeModeToggleChange,
                                explanation = stringResource(R.string.si_home_mode_toggle)
                            )
                        }
                    }
                }
            }
        }

        if (!localOnlyMode) {
            item {
                SettingsSection(title = stringResource(R.string.cat_videos)) {
                    SettingsCard {
                        SettingsRow(
                            icon = Icons.Rounded.Dashboard,
                            title = stringResource(R.string.vhc_title),
                            subtitle = stringResource(R.string.vhc_summary),
                            onClick = onNavigateToVideoHome,
                            showChevron = true,
                        )

                        SettingsDivider()

                        SettingsToggleRow(
                            icon = Icons.AutoMirrored.Rounded.Comment,
                            title = stringResource(R.string.sp_timed_comments),
                            subtitle = if (timedCommentsEnabled) {
                                "Comments appear on the seek bar where they were posted"
                            } else {
                                "Comments stay in the comment sheet"
                            },
                            enabled = timedCommentsEnabled,
                            onToggle = onTimedCommentsToggle,
                            explanation = stringResource(R.string.si_timed_comments)
                        )

                        SettingsDivider()

                        SettingsToggleRow(
                            icon = Icons.Rounded.ThumbDown,
                            title = stringResource(R.string.sp_return_dislike),
                            subtitle = stringResource(R.string.sp_return_dislike_sub),
                            enabled = returnDislike,
                            onToggle = onReturnDislikeToggle,
                            explanation = stringResource(R.string.si_return_dislike)
                        )

                        SettingsDivider()

                        SettingsToggleRow(
                            icon = Icons.Rounded.Bolt,
                            title = stringResource(R.string.sp_shorts),
                            subtitle = if (shortsEnabled) {
                                stringResource(R.string.sp_shorts_enabled_sub)
                            } else {
                                stringResource(R.string.sp_shorts_disabled_sub)
                            },
                            enabled = shortsEnabled,
                            onToggle = onShortsEnabledToggle,
                            explanation = stringResource(R.string.si_shorts)
                        )

                        // The stronger form of "off": off alone hides the shelf
                        // and plays Shorts found elsewhere as ordinary videos;
                        // this removes them from every list. Offered only while
                        // Shorts are off, because with them on it would contradict
                        // the switch above.
                        AnimatedVisibility(
                            visible = !shortsEnabled,
                            enter = fadeIn(tween(200)) + slideInVertically(
                                initialOffsetY = { -it / 4 },
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            ),
                            exit = fadeOut(tween(150))
                        ) {
                            Column {
                                SettingsDivider()
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Block,
                                    title = stringResource(R.string.sp_shorts_hard_block),
                                    subtitle = if (shortsHardBlock) {
                                        stringResource(R.string.sp_shorts_hard_block_on)
                                    } else {
                                        stringResource(R.string.sp_shorts_hard_block_off)
                                    },
                                    enabled = shortsHardBlock,
                                    onToggle = onShortsHardBlockToggle,
                                    explanation = stringResource(R.string.si_shorts_hard_block)
                                )
                            }
                        }

                        // Action-rail choices only apply to the dedicated swipe player.
                        AnimatedVisibility(
                            visible = shortsEnabled,
                            enter = fadeIn(tween(200)) + slideInVertically(
                                initialOffsetY = { -it / 4 },
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            ),
                            exit = fadeOut(tween(150))
                        ) {
                            Column {
                                SettingsDivider()
                                SettingsRow(
                                    icon = Icons.Rounded.Visibility,
                                    title = stringResource(R.string.sp_shorts_buttons),
                                    subtitle = if (shortsHiddenActions.isEmpty()) {
                                        "All buttons shown"
                                    } else {
                                        "${shortsHiddenActions.size} hidden"
                                    },
                                    onClick = onShowShortsButtons,
                                    showChevron = true
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSection(title = stringResource(R.string.sp_recommendations)) {
                    SettingsCard {
                        SettingsRow(
                            icon = Icons.Rounded.Public,
                            title = stringResource(R.string.sp_content_region),
                            subtitle = contentRegionLabel(contentRegion),
                            onClick = onShowContentRegion,
                            showChevron = true
                        )

                        SettingsDivider()

                        // Both are worded as what is shown, so the switch
                        // position and the sentence agree. They sit above the
                        // blocklist row because they are the blunt version of
                        // the same wish: less of what was not asked for.
                        SettingsToggleRow(
                            icon = Icons.Rounded.Search,
                            title = stringResource(R.string.sp_show_recent_searches),
                            subtitle = stringResource(R.string.sp_show_recent_searches_sub),
                            enabled = showRecentSearches,
                            onToggle = onShowRecentSearchesToggle,
                            explanation = stringResource(R.string.si_recent_searches)
                        )

                        SettingsDivider()

                        VideoListLayoutChooser()

                        SettingsDivider()

                        SettingsToggleRow(
                            icon = Icons.Rounded.Recommend,
                            title = stringResource(R.string.sp_show_related_videos),
                            subtitle = stringResource(R.string.sp_show_related_videos_sub),
                            enabled = showRelatedVideos,
                            onToggle = onShowRelatedVideosToggle,
                            explanation = stringResource(R.string.si_related_videos)
                        )

                        SettingsDivider()

                        SettingsToggleRow(
                            icon = Icons.Rounded.SmartDisplay,
                            title = stringResource(R.string.sp_inline_previews),
                            subtitle = stringResource(R.string.sp_inline_previews_sub),
                            enabled = inlinePreviews,
                            onToggle = onInlinePreviewsToggle,
                            explanation = stringResource(R.string.si_inline_previews)
                        )

                        SettingsDivider()

                        SettingsRow(
                            icon = Icons.Rounded.NotInterested,
                            title = stringResource(R.string.sp_not_recommended),
                            subtitle = stringResource(R.string.sp_not_recommended_sub),
                            onClick = onNavigateToNotInterested,
                            showChevron = true,
                            explanation = stringResource(R.string.si_not_interested)
                        )

                        SettingsDivider()

                        // The other half of the same question: what to
                        // recommend, beside what not to.
                        SettingsRow(
                            icon = Icons.Rounded.Favorite,
                            title = stringResource(R.string.taste_settings_title),
                            subtitle = stringResource(R.string.taste_settings_sub),
                            onClick = onNavigateToTaste,
                            showChevron = true,
                            explanation = stringResource(R.string.si_taste)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Album colours as one three-way choice: Off, the player and album pages, or
 * the whole app in music mode.
 *
 * It is stored as the switch it used to be plus how far it reaches
 * (`ThemePreferences.artworkColorsWholeApp`), so an install that had it off
 * stays off. The reach is read and written here through a local
 * `ThemePreferences`: its flow follows the stored value across instances, and
 * the root theme reads the same key.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AlbumColorsScopeRow(albumColors: Boolean, onAlbumColorsChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val prefs = androidx.compose.runtime.remember(context) { ThemePreferences(context) }
    val wholeApp = prefs.artworkColorsWholeApp.collectAsState().value
    val selected = when {
        !albumColors -> 0
        wholeApp -> 2
        else -> 1
    }
    val labels = listOf(
        stringResource(R.string.sp_album_colors_off),
        stringResource(R.string.sp_album_colors_player),
        stringResource(R.string.sp_album_colors_app)
    )
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            androidx.compose.foundation.layout.Spacer(Modifier.width(16.dp))
            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sp_album_art_colors),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.sp_album_art_colors_scope_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween
            )
        ) {
            labels.forEachIndexed { index, label ->
                androidx.compose.material3.ToggleButton(
                    checked = selected == index,
                    onCheckedChange = {
                        when (index) {
                            0 -> onAlbumColorsChange(false)
                            1 -> {
                                prefs.setArtworkColorsWholeApp(false)
                                onAlbumColorsChange(true)
                            }
                            else -> {
                                prefs.setArtworkColorsWholeApp(true)
                                onAlbumColorsChange(true)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = settingsChoiceButtonColors(),
                    shapes = when (index) {
                        0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                        labels.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                ) {
                    Text(text = label, maxLines = 1)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Video Home                                                         */
/* ------------------------------------------------------------------ */

@Composable
internal fun VideoHomeSettingsPage(
    configuration: VideoHomeConfiguration,
    onRecommendationsEnabledChange: (Boolean) -> Unit,
    onDestinationVisibleChange: (VideoHomeDestination, Boolean) -> Unit,
    onMoveDestination: (VideoHomeDestination, Int) -> Unit,
    onBack: () -> Unit,
) {
    SettingsDetailScaffold(title = stringResource(R.string.vhc_title), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.vhc_feed_section)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Recommend,
                        title = stringResource(R.string.vhc_recommendations),
                        subtitle = stringResource(R.string.vhc_recommendations_sub),
                        enabled = configuration.recommendationsEnabled,
                        onToggle = onRecommendationsEnabledChange,
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.vhc_navigation_section)) {
                SettingsCard {
                    configuration.destinationOrder.forEachIndexed { index, destination ->
                        if (index > 0) SettingsDivider()
                        VideoHomeDestinationRow(
                            destination = destination,
                            visible = destination in configuration.visibleDestinations,
                            canHide = configuration.visibleDestinations.size > 1,
                            canMoveUp = index > 0,
                            canMoveDown = index < configuration.destinationOrder.lastIndex,
                            onVisibleChange = { visible ->
                                onDestinationVisibleChange(destination, visible)
                            },
                            onMoveUp = { onMoveDestination(destination, -1) },
                            onMoveDown = { onMoveDestination(destination, 1) },
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.vhc_navigation_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

/**
 * One destination, with its two independent controls.
 *
 * The switch is the primary action and the whole row drives it, matching every
 * other toggle row in Settings. Reordering is a pair of small steppers rather
 * than a drag handle: this list is four rows inside a `LazyColumn` item, so a
 * drag would need the queue's frame-loop machinery for a gesture that is at
 * most three steps - and the steppers are reachable with a screen reader, which
 * a drag is not.
 *
 * Hidden destinations stay in the list and stay movable, so the order the
 * viewer sets survives switching one back on.
 */
@Composable
private fun VideoHomeDestinationRow(
    destination: VideoHomeDestination,
    visible: Boolean,
    canHide: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onVisibleChange: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val title = when (destination) {
        VideoHomeDestination.HOME -> stringResource(R.string.tab_home)
        VideoHomeDestination.SEARCH -> stringResource(R.string.tab_search)
        VideoHomeDestination.SUBSCRIPTIONS -> stringResource(R.string.tab_subs)
        VideoHomeDestination.LIBRARY -> stringResource(R.string.tab_library)
    }
    val icon = when (destination) {
        VideoHomeDestination.HOME -> Icons.Rounded.Home
        VideoHomeDestination.SEARCH -> Icons.Rounded.Search
        VideoHomeDestination.SUBSCRIPTIONS -> Icons.Rounded.Subscriptions
        VideoHomeDestination.LIBRARY -> Icons.Rounded.VideoLibrary
    }
    // The last visible destination cannot be hidden, so its row is not a toggle
    // either - a row that animates a press and then does nothing reads as a bug.
    val canToggle = !visible || canHide
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val contentTint = if (visible) {
        MaterialTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = canToggle) {
                haptics.toggle(!visible)
                onVisibleChange(!visible)
            }
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (visible) MaterialTheme.colorScheme.primary else contentTint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentTint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        DestinationStepper(
            icon = Icons.Rounded.ArrowUpward,
            contentDescription = stringResource(R.string.vhc_move_up, title),
            enabled = canMoveUp,
            onClick = onMoveUp,
        )
        DestinationStepper(
            icon = Icons.Rounded.ArrowDownward,
            contentDescription = stringResource(R.string.vhc_move_down, title),
            enabled = canMoveDown,
            onClick = onMoveDown,
        )
        Spacer(Modifier.width(4.dp))
        Switch(
            checked = visible,
            onCheckedChange = { onVisibleChange(it) },
            enabled = canToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                uncheckedBorderColor = Color.Transparent,
                checkedBorderColor = Color.Transparent,
            ),
        )
    }
}

/**
 * A reorder step, drawn narrower than a default [IconButton] because two of
 * them plus a switch and a label share one row on a phone. The size modifier is
 * applied before Material's own `minimumInteractiveComponentSize`, so the
 * visual ripple shrinks while the touch target stays the full 48dp.
 */
@Composable
private fun DestinationStepper(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    IconButton(
        onClick = {
            haptics.subtle()
            onClick()
        },
        enabled = enabled,
        modifier = Modifier.size(40.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
        )
    }
}

/* ------------------------------------------------------------------ */
/* Subscriptions                                                       */
/* ------------------------------------------------------------------ */

@Composable
internal fun SubscriptionsSettingsPage(
    subscriptionSource: String,
    subscribeTarget: String,
    fastSubscriptionFeed: Boolean,
    onFastSubscriptionFeedToggle: (Boolean) -> Unit,
    subscriptionRefresh: Int,
    onSubscriptionRefreshChange: (Int) -> Unit,
    onNavigateToSubscriptions: () -> Unit,
    onOpenRoutingPicker: (SubscriptionDialogTarget) -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_subscriptions), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.section_channels)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Subscriptions,
                        title = stringResource(R.string.sp_manage_subscriptions),
                        subtitle = stringResource(R.string.sp_manage_subscriptions_sub),
                        onClick = onNavigateToSubscriptions,
                        showChevron = true
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_where_they_live)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.FilterList,
                        title = stringResource(R.string.sp_subscriptions_shown),
                        subtitle = subscriptionSourceLabel(subscriptionSource),
                        onClick = { onOpenRoutingPicker(SubscriptionDialogTarget.SOURCE) },
                        showChevron = true,
                        explanation = stringResource(R.string.si_subs_source)
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Rounded.BookmarkAdd,
                        title = stringResource(R.string.sp_subscribe_saves_to),
                        subtitle = subscribeTargetLabel(subscribeTarget),
                        onClick = { onOpenRoutingPicker(SubscriptionDialogTarget.TARGET) },
                        showChevron = true,
                        explanation = stringResource(R.string.si_subs_target)
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_feed)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = stringResource(R.string.sp_fast_refresh),
                        subtitle = if (fastSubscriptionFeed) {
                            stringResource(R.string.sp_fast_refresh_on)
                        } else {
                            stringResource(R.string.sp_fast_refresh_off)
                        },
                        enabled = fastSubscriptionFeed,
                        onToggle = onFastSubscriptionFeedToggle,
                        explanation = stringResource(R.string.si_fast_refresh)
                    )
                    SettingsDivider()
                    SubscriptionRefreshChooser(selected = subscriptionRefresh, onSelect = onSubscriptionRefreshChange)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Storage and cache                                                   */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StorageSettingsPage(
    privateDownloadsEnabled: Boolean,
    onPrivateDownloadsEnabledToggle: (Boolean) -> Unit,
    cacheEnabled: Boolean,
    onCacheEnabledToggle: (Boolean) -> Unit,
    videoCacheEnabled: Boolean,
    onVideoCacheEnabledToggle: (Boolean) -> Unit,
    shortsCacheEnabled: Boolean,
    onShortsCacheEnabledToggle: (Boolean) -> Unit,
    playbackPreloadEnabled: Boolean,
    onPlaybackPreloadEnabledToggle: (Boolean) -> Unit,
    maxCacheSizeMb: Long,
    onMaxCacheSizeMbChange: (Long) -> Unit,
    currentCacheSize: Long,
    onClearCacheClick: () -> Unit,
    onClearVideoCacheClick: () -> Unit,
    onClearShortsCacheClick: () -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_storage_and_cache), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_downloads)) {
                SettingsCard {
                    // Android 8 and 9 cannot publish to Downloads/Koda without a
                    // storage permission (DownloadStorage), so downloads there
                    // are always private and the row says so.
                    val sharedDownloads =
                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                    SettingsToggleRow(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.sp_private_downloads),
                        subtitle = when {
                            !sharedDownloads -> stringResource(R.string.sp_private_downloads_always)
                            privateDownloadsEnabled -> stringResource(R.string.sp_private_downloads_on)
                            else -> stringResource(R.string.sp_private_downloads_off)
                        },
                        enabled = privateDownloadsEnabled || !sharedDownloads,
                        onToggle = onPrivateDownloadsEnabledToggle,
                        explanation = stringResource(R.string.si_private_downloads),
                        available = sharedDownloads
                    )
                    // The defaults the music download sheet opens on, and what
                    // a download started without it uses. Read and written
                    // here directly, like the newer Customization pages,
                    // rather than threaded through SettingsScreen.
                    val downloadContext = androidx.compose.ui.platform.LocalContext.current
                    var downloadQuality by remember {
                        mutableStateOf(ThemePreferences.currentDownloadMusicQuality(downloadContext))
                    }
                    var downloadLyrics by remember {
                        mutableStateOf(ThemePreferences.saveLyricsWithDownloads(downloadContext))
                    }
                    val downloadQualities = listOf(
                        ThemePreferences.DOWNLOAD_MUSIC_QUALITY_HIGH,
                        ThemePreferences.DOWNLOAD_MUSIC_QUALITY_SAVER
                    )
                    SettingsChoiceRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.sp_download_music_quality),
                        subtitle = stringResource(R.string.sp_download_music_quality_sub),
                        labels = listOf(
                            stringResource(R.string.sd_quality_high),
                            stringResource(R.string.sd_quality_saver)
                        ),
                        selectedIndex = downloadQualities.indexOf(downloadQuality),
                        onSelect = {
                            downloadQuality = downloadQualities[it]
                            ThemePreferences.setDownloadMusicQuality(downloadContext, downloadQuality)
                        }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Lyrics,
                        title = stringResource(R.string.sp_download_lyrics),
                        subtitle = stringResource(R.string.sp_download_lyrics_sub),
                        enabled = downloadLyrics,
                        onToggle = {
                            downloadLyrics = it
                            ThemePreferences.setSaveLyricsWithDownloads(downloadContext, it)
                        }
                    )
                    // Public .lrc files are what other players read beside a
                    // song; off, Koda keeps its copy private. Meaningless when
                    // lyrics are not saved or downloads are private anyway.
                    var lyricsFilesBeside by remember {
                        mutableStateOf(ThemePreferences.saveLyricsFilesBesideSongs(downloadContext))
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.Lyrics,
                        title = stringResource(R.string.sp_download_lyrics_files),
                        subtitle = stringResource(R.string.sp_download_lyrics_files_sub),
                        enabled = lyricsFilesBeside,
                        onToggle = {
                            lyricsFilesBeside = it
                            ThemePreferences.setSaveLyricsFilesBesideSongs(downloadContext, it)
                        },
                        explanation = stringResource(R.string.si_download_lyrics_files),
                        available = downloadLyrics && sharedDownloads && !privateDownloadsEnabled
                    )
                }
                SettingsFootnote(
                    icon = Icons.Rounded.Visibility,
                    text = stringResource(R.string.sp_private_downloads_note)
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_cache)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Save,
                        title = stringResource(R.string.sp_cache_music),
                        subtitle = stringResource(R.string.sp_cache_music_sub),
                        enabled = cacheEnabled,
                        onToggle = onCacheEnabledToggle,
                        explanation = stringResource(R.string.si_cache_music)
                    )

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.Rounded.Videocam,
                        title = stringResource(R.string.sp_cache_videos),
                        subtitle = stringResource(R.string.sp_cache_videos_sub),
                        enabled = videoCacheEnabled,
                        onToggle = onVideoCacheEnabledToggle,
                        explanation = stringResource(R.string.si_cache_videos)
                    )

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.Rounded.PlayCircle,
                        title = stringResource(R.string.sp_cache_shorts),
                        subtitle = stringResource(R.string.sp_cache_shorts_sub),
                        enabled = shortsCacheEnabled,
                        onToggle = onShortsCacheEnabledToggle,
                        explanation = stringResource(R.string.si_cache_shorts)
                    )

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.Rounded.SkipNext,
                        title = stringResource(R.string.sp_playback_preload),
                        subtitle = stringResource(R.string.sp_playback_preload_sub),
                        enabled = playbackPreloadEnabled,
                        onToggle = onPlaybackPreloadEnabledToggle,
                        explanation = stringResource(R.string.si_preload)
                    )

                    SettingsDivider()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.sp_local_cache),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = CacheManager.formatSize(currentCacheSize),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp
                                )
                            }
                        }
                    }

                    MaxCacheSizeSlider(
                        maxCacheSizeMb = maxCacheSizeMb,
                        onMaxCacheSizeMbChange = onMaxCacheSizeMbChange
                    )
                }
                SettingsFootnote(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.sp_playback_cache_note)
                )
            }
        }

        item {
            SettingsCard {
                SettingsRow(
                    icon = Icons.Rounded.FolderOff,
                    title = stringResource(R.string.sp_clear_cache),
                    subtitle = stringResource(R.string.sp_clear_cache_sub),
                    onClick = onClearCacheClick,
                    tint = SettingsRowDefaults.destructiveTint,
                    titleColor = SettingsRowDefaults.destructiveTint
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.FolderOff,
                    title = stringResource(R.string.sp_clear_video_cache),
                    subtitle = stringResource(R.string.sp_clear_video_cache_sub),
                    onClick = onClearVideoCacheClick,
                    tint = SettingsRowDefaults.destructiveTint,
                    titleColor = SettingsRowDefaults.destructiveTint
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.FolderOff,
                    title = stringResource(R.string.sp_clear_shorts_cache),
                    subtitle = stringResource(R.string.sp_clear_shorts_cache_sub),
                    onClick = onClearShortsCacheClick,
                    tint = SettingsRowDefaults.destructiveTint,
                    titleColor = SettingsRowDefaults.destructiveTint
                )
            }
        }
    }
}

/**
 * The cache ceiling, as one continuous choice rather than four preset buttons.
 *
 * Four connected buttons could only ever offer four sizes, and the top one was
 * 2 GB - which is a whole rotation of songs for someone who listens offline on
 * a commute and nothing at all for someone with a 512 GB phone. A slider spans
 * 256 MB to 10 GB in steps people actually think in, and says the cost of the
 * choice out loud rather than refusing it: past [CacheManager.LARGE_CACHE_WARNING_MB]
 * it explains that the space is real, and it names the device's free space when
 * the chosen ceiling is more than the volume can give.
 *
 * The value is previewed while dragging and written on release, for the reason
 * the display-size slider does the same: a commit per step reaches
 * [CacheManager.setMaxCacheSize], which trims spans off a live cache, so
 * dragging from 10 GB to 256 MB would evict on the way past every stop.
 */
@Composable
private fun MaxCacheSizeSlider(
    maxCacheSizeMb: Long,
    onMaxCacheSizeMbChange: (Long) -> Unit
) {
    val context = LocalContext.current
    // Stops people think in: two below a gigabyte, then whole gigabytes. A raw
    // continuous range would let someone land on 3,417 MB, which is a number
    // nobody chose.
    val stops = remember {
        listOf(256L, 512L) + (1..10).map { it * 1024L }
    }
    val storedIndex = remember(maxCacheSizeMb, stops) {
        stops.indices.minByOrNull { kotlin.math.abs(stops[it] - maxCacheSizeMb) } ?: 1
    }
    // Keyed on the stored value so an external change (a restore, a reset)
    // moves the thumb instead of leaving it on a stale preview.
    var sliderIndex by remember(storedIndex) { mutableStateOf(storedIndex.toFloat()) }
    val selectedMb = stops[sliderIndex.roundToInt().coerceIn(stops.indices)]

    val freeBytes = remember { CacheManager.availableSpaceBytes(context) }
    val selectedBytes = selectedMb * 1024L * 1024L
    val exceedsFreeSpace = freeBytes in 0 until selectedBytes

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.sp_max_cache_size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = cacheStopLabel(selectedMb),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Slider(
            value = sliderIndex,
            onValueChange = { sliderIndex = it },
            onValueChangeFinished = {
                onMaxCacheSizeMbChange(stops[sliderIndex.roundToInt().coerceIn(stops.indices)])
            },
            valueRange = 0f..(stops.lastIndex).toFloat(),
            steps = stops.size - 2,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cacheStopLabel(stops.first()),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = cacheStopLabel(stops.last()),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
        }

        // Two different things to say, and the space one wins: being told the
        // device cannot hold what was just chosen matters more than being told
        // a large cache is large.
        val warning = when {
            exceedsFreeSpace -> stringResource(
                R.string.sp_cache_size_low_space,
                CacheManager.formatSize(freeBytes)
            )
            selectedMb >= CacheManager.LARGE_CACHE_WARNING_MB -> stringResource(
                R.string.sp_cache_size_large_warning,
                cacheStopLabel(selectedMb)
            )
            else -> null
        }
        // Held across the exit animation: reading the null straight through
        // would blank the line for the frames the row spends collapsing.
        var lastWarning by remember { mutableStateOf("") }
        LaunchedEffect(warning) { if (warning != null) lastWarning = warning }

        AnimatedVisibility(
            visible = warning != null,
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ),
            exit = fadeOut(tween(140)) + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = warning ?: lastWarning,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

/** Whole gigabytes read as gigabytes; the two sub-gigabyte stops as megabytes. */
private fun cacheStopLabel(sizeMb: Long): String =
    if (sizeMb >= 1024L && sizeMb % 1024L == 0L) "${sizeMb / 1024L} GB" else "$sizeMb MB"

/* ------------------------------------------------------------------ */
/* Notifications                                                       */
/* ------------------------------------------------------------------ */

@Composable
internal fun NotificationsSettingsPage(
    liveDownloadUpdates: Boolean,
    onLiveDownloadUpdatesToggle: (Boolean) -> Unit,
    livePlaybackUpdates: Boolean,
    onLivePlaybackUpdatesToggle: (Boolean) -> Unit,
    canPostPromoted: Boolean,
    uploadNotificationsEnabled: Boolean,
    onUploadNotificationsToggle: (Boolean) -> Unit,
    canPostNotifications: Boolean,
    onOpenAppNotificationSettings: () -> Unit,
    followedChannels: List<com.ivor.ivormusic.data.LocalSubscription>,
    mutedChannelIds: Set<String>,
    onChannelMutedChange: (String, Boolean) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_notifications), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_new_uploads)) {
                SettingsCard {
                    // Off by default and opt-in here: it is a battery-and-
                    // attention commitment the user has to ask for.
                    SettingsToggleRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.sp_notify_new_uploads),
                        subtitle = if (uploadNotificationsEnabled) {
                            stringResource(R.string.sp_notify_new_uploads_on)
                        } else {
                            stringResource(R.string.sp_notify_new_uploads_off)
                        },
                        enabled = uploadNotificationsEnabled,
                        onToggle = onUploadNotificationsToggle,
                        explanation = stringResource(R.string.si_upload_notifications)
                    )

                    // On but unable to post is worse than off: it looks like a
                    // quiet week. Uploads wait for the permission rather than
                    // being skipped, so this row is the whole fix.
                    if (uploadNotificationsEnabled && !canPostNotifications) {
                        SettingsDivider()
                        SettingsRow(
                            icon = Icons.Rounded.Security,
                            title = stringResource(R.string.sp_notifications_blocked),
                            subtitle = stringResource(R.string.sp_notifications_blocked_sub),
                            onClick = onOpenAppNotificationSettings,
                            tint = SettingsRowDefaults.destructiveTint,
                            titleColor = SettingsRowDefaults.destructiveTint,
                            showChevron = true
                        )
                    }
                }
            }
        }

        if (uploadNotificationsEnabled && followedChannels.isNotEmpty()) {
            item {
                SettingsSection(title = stringResource(R.string.sp_channels)) {
                    SettingsCard {
                        Text(
                            text = stringResource(R.string.sp_choose_notifiers),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                        followedChannels.forEachIndexed { index, channel ->
                            if (index > 0) SettingsDivider()
                            val muted = channel.channelId in mutedChannelIds
                            SettingsToggleRow(
                                icon = Icons.Rounded.Subscriptions,
                                title = channel.name,
                                subtitle = if (muted) {
                                    stringResource(R.string.sp_muted)
                                } else {
                                    stringResource(R.string.sp_notifying)
                                },
                                enabled = !muted,
                                onToggle = { onChannelMutedChange(channel.channelId, !muted) }
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_live_updates)) {                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = stringResource(R.string.sp_live_download_updates),
                        subtitle = stringResource(R.string.sp_live_download_updates_sub),
                        enabled = liveDownloadUpdates,
                        onToggle = onLiveDownloadUpdatesToggle,
                        explanation = stringResource(R.string.si_live_download)
                    )

                    SettingsDivider()

                    SettingsToggleRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.sp_live_playback_updates),
                        subtitle = stringResource(R.string.sp_live_playback_updates_sub),
                        enabled = livePlaybackUpdates,
                        onToggle = onLivePlaybackUpdatesToggle,
                        explanation = stringResource(R.string.si_live_playback)
                    )

                    // Promotion is a request the system can refuse. When the
                    // user has revoked it at the OS level the toggles above are
                    // a lie, so surface the way to fix it.
                    if ((liveDownloadUpdates || livePlaybackUpdates) && !canPostPromoted) {
                        SettingsDivider()
                        SettingsRow(
                            icon = Icons.Rounded.Security,
                            title = stringResource(R.string.sp_blocked_by_system),
                            subtitle = stringResource(R.string.sp_blocked_by_system_sub),
                            onClick = onOpenSystemSettings,
                            tint = SettingsRowDefaults.destructiveTint,
                            titleColor = SettingsRowDefaults.destructiveTint,
                            showChevron = true
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Local library                                                       */
/* ------------------------------------------------------------------ */

@Composable
internal fun LocalLibrarySettingsPage(
    loadLocalSongs: Boolean,
    onLoadLocalSongsToggle: (Boolean) -> Unit,
    excludedFolderCount: Int,
    onOpenFolderExclusion: () -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_local_library), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_device_music)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Folder,
                        title = stringResource(R.string.sp_load_local_songs),
                        subtitle = if (loadLocalSongs) {
                            "Shows songs from your device"
                        } else {
                            "YouTube Music only"
                        },
                        enabled = loadLocalSongs,
                        onToggle = onLoadLocalSongsToggle,
                        explanation = stringResource(R.string.si_load_local_songs)
                    )

                    AnimatedVisibility(
                        visible = loadLocalSongs,
                        enter = fadeIn(tween(200)) + slideInVertically(
                            initialOffsetY = { -it / 4 },
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                        ),
                        exit = fadeOut(tween(150))
                    ) {
                        Column {
                            SettingsDivider()
                            SettingsRow(
                                icon = Icons.Rounded.FolderOff,
                                title = stringResource(R.string.sp_excluded_folders),
                                subtitle = if (excludedFolderCount == 0) {
                                    "All folders included"
                                } else {
                                    "$excludedFolderCount folder" +
                                        "${if (excludedFolderCount == 1) "" else "s"} excluded"
                                },
                                onClick = onOpenFolderExclusion,
                                showChevron = true
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One swipe direction's action, as a connected button group - the same
 * control the haptics level uses, so the choice reads as a setting rather
 * than a navigation.
 */
@Composable
private fun PlaylistSwipeActionSelector(
    title: String,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(12.dp))
        val actions = listOf(
            com.ivor.ivormusic.data.ThemePreferences.PLAYLIST_SWIPE_ACTION_OFF,
            com.ivor.ivormusic.data.ThemePreferences.PLAYLIST_SWIPE_ACTION_REMOVE,
            com.ivor.ivormusic.data.ThemePreferences.PLAYLIST_SWIPE_ACTION_PLAY,
            com.ivor.ivormusic.data.ThemePreferences.PLAYLIST_SWIPE_ACTION_QUEUE,
            com.ivor.ivormusic.data.ThemePreferences.PLAYLIST_SWIPE_ACTION_OPTIONS,
        )
        val labels = listOf(
            stringResource(R.string.swipe_action_off),
            stringResource(R.string.swipe_action_remove),
            stringResource(R.string.swipe_action_play),
            stringResource(R.string.swipe_action_queue),
            stringResource(R.string.swipe_action_options),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                ButtonGroupDefaults.ConnectedSpaceBetween
            ),
        ) {
            actions.forEachIndexed { index, value ->
                ToggleButton(
                    checked = selected == value,
                    onCheckedChange = { onSelect(value) },
                    modifier = Modifier.weight(1f),
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        actions.lastIndex ->
                            ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(labels[index], maxLines = 1)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Advanced                                                            */
/* ------------------------------------------------------------------ */

@Composable
internal fun AdvancedSettingsPage(
    manualScanEnabled: Boolean,
    onManualScanEnabledToggle: (Boolean) -> Unit,
    onReportBug: () -> Unit,
    onOpenTimeLimit: () -> Unit,
    onOpenAutoHelp: () -> Unit,
    onOpenLossless: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    // The row says what the lossless page holds, as every way in does. Read
    // off the main thread: the store is encrypted.
    val lossless by androidx.compose.runtime.produceState<com.ivor.ivormusic.data.lossless.LosslessConfig?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.ivor.ivormusic.data.lossless.LosslessSettings.read(context) }.getOrNull()
        }
    }

    SettingsDetailScaffold(title = stringResource(R.string.settings_advanced), onBack = onBack) {
        item {
            val mode by NetworkPolicy.mode.collectAsState()
            val debug by NetworkPolicy.diagnostics.collectAsState()
            val events by NetworkPolicy.events.collectAsState()
            SettingsSection(title = "Network Protocol") {
                SettingsCard {
                    NetworkPolicy.Mode.entries.forEach { choice ->
                        SettingsRow(
                            icon = Icons.Rounded.Info,
                            title = choice.label,
                            subtitle = if (mode == choice) "Selected" else "Use for new connections",
                            onClick = { NetworkPolicy.save(context, choice) }
                        )
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.Info,
                        title = "Network diagnostics",
                        subtitle = "In memory until disabled or app exits. If a family is unavailable, choose Automatic.",
                        enabled = debug,
                        onToggle = NetworkPolicy::enable
                    )
                    if (debug) SettingsNotice(
                        icon = Icons.Rounded.Info,
                        text = events.joinToString("\n").ifEmpty { "Waiting for requests" },
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        item {
            SettingsSection(title = stringResource(R.string.lossless_section_audio)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.lossless_title),
                        subtitle = losslessSummary(lossless),
                        onClick = onOpenLossless,
                        showChevron = true,
                        explanation = stringResource(R.string.lossless_explanation)
                    )
                }
            }
        }

        // The old screen showed this section to everyone. It only means
        // anything on the OEMs that break background playback and MediaStore,
        // so lead with why it is here.
        if (isXiaomiDevice()) {
            item {
                SettingsNotice(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.sp_xiaomi_notice),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_wellbeing)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Bedtime,
                        title = stringResource(R.string.sp_daily_time_limit),
                        subtitle = stringResource(R.string.sp_daily_time_limit_sub),
                        onClick = onOpenTimeLimit,
                        showChevron = true,
                        explanation = stringResource(R.string.si_time_limit)
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_feedback)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.BugReport,
                        title = stringResource(R.string.sp_report_bug),
                        subtitle = stringResource(R.string.sp_report_bug_sub),
                        onClick = onReportBug,
                        tint = MaterialTheme.colorScheme.primary,
                        showChevron = true
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_compatibility)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.sp_high_compat_scanning),
                        subtitle = stringResource(R.string.sp_high_compat_scanning_sub),
                        explanation = stringResource(R.string.si_compat_scan),
                        enabled = manualScanEnabled,
                        onToggle = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                if (!android.os.Environment.isExternalStorageManager()) {
                                    val intent = Intent(
                                        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
                                    ).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                }
                            }
                            onManualScanEnabledToggle(enabled)
                        }
                    )

                    SettingsDivider()

                    SettingsRow(
                        icon = Icons.Rounded.FlashOn,
                        title = stringResource(R.string.sp_ignore_battery),
                        subtitle = stringResource(R.string.sp_ignore_battery_sub),
                        explanation = stringResource(R.string.si_battery),
                        onClick = {
                            val packageName = context.packageName
                            val intent = Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                            ).apply {
                                data = Uri.parse("package:$packageName")
                            }
                            try {
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                // Fallback for HyperOS/Restrictive OEMs: Open App Info
                                // From here user can manually set "No restrictions" in Battery saver
                                try {
                                    val appInfoIntent = Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                                    ).apply {
                                        data = Uri.parse("package:$packageName")
                                    }
                                    context.startActivity(appInfoIntent)
                                } catch (e2: Exception) {
                                    // Absolute fallback
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    )
                                }
                            }
                        },
                        tint = MaterialTheme.colorScheme.tertiary,
                        showChevron = true
                    )

                    SettingsDivider()

                    // The Auto sideload wall is the one Auto problem no code
                    // can fix, and it fails silently: Auto simply never lists
                    // Koda. Saying so converts a "the app is broken" into a
                    // solvable toggle.
                    SettingsRow(
                        icon = Icons.Rounded.DirectionsCar,
                        title = "Android Auto",
                        subtitle = "Koda missing from your car? Start here",
                        onClick = onOpenAutoHelp,
                        showChevron = true
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Shared bits                                                         */
/* ------------------------------------------------------------------ */

/** Inline explanatory banner - used for empty states and device-specific advice. */
@Composable
internal fun SettingsNotice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tint.copy(alpha = 0.1f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                color = tint,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** Quiet supporting copy that belongs to the setting above it, not a separate alert. */
@Composable
internal fun SettingsFootnote(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 17.sp
        )
    }
}

/**
 * Smooth motion's output cap, shown only while it is on. The screen's own
 * fastest mode caps it further, so the caption names that rate: a 90 Hz
 * phone on "Up to 120" plays at 90, and saying so beats a choice that
 * silently does nothing.
 */
@Composable
private fun FrameInterpolationRateChoice(
    maxFps: Int,
    onMaxFpsChange: (Int) -> Unit
) {
    val context = LocalContext.current
    val screenHz = remember(context) {
        val display = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                context.display
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
            }
        }.getOrNull()
        val mode = display?.mode
        display?.supportedModes
            ?.filter { mode == null || (it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight) }
            ?.maxOfOrNull { it.refreshRate }
            ?.let { kotlin.math.round(it).toInt() }
    }
    val options = listOf(
        ThemePreferences.FRAME_INTERPOLATION_FPS_LOW to stringResource(R.string.sp_frame_interpolation_rate_60),
        ThemePreferences.FRAME_INTERPOLATION_FPS_HIGH to stringResource(R.string.sp_frame_interpolation_rate_120),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            options.forEachIndexed { index, (fps, label) ->
                ToggleButton(
                    checked = maxFps == fps,
                    onCheckedChange = { onMaxFpsChange(fps) },
                    modifier = Modifier.weight(1f),
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(label)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (screenHz != null && screenHz > 0) {
                stringResource(
                    R.string.sp_frame_interpolation_rate_hint,
                    screenHz,
                    minOf(maxFps, screenHz).coerceAtLeast(ThemePreferences.FRAME_INTERPOLATION_FPS_LOW)
                )
            } else {
                stringResource(R.string.sp_frame_interpolation_rate_hint_unknown)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
