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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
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
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.luminance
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
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoHomeConfiguration
import com.ivor.ivormusic.data.VideoHomeDestination
import com.ivor.ivormusic.ui.player.PlayerStylePicker
import com.ivor.ivormusic.ui.player.VisualizerSettingsSection
import com.ivor.ivormusic.ui.theme.ThemeMode

/**
 * The settings detail pages. Each one owns a single category from the hub.
 *
 * What each group holds is in [SettingsGroup]; a setting has one page, and the
 * page is named for what it changes rather than for how it works.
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
    onColorPaletteChange: (String) -> Unit,
    onNavigateToColorPalette: () -> Unit,
    amoledTheme: Boolean,
    onAmoledThemeToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val palette = com.ivor.ivormusic.ui.theme.findPalette(colorPalette)
    val paletteName = palette?.name ?: stringResource(R.string.st_colour_wallpaper)

    SettingsDetailScaffold(title = stringResource(R.string.settings_theme_and_colors), onBack = onBack) {
        item {
            SettingsCard {
                val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                SettingsPreviewChoice(
                    icon = Icons.Rounded.Contrast,
                    title = stringResource(R.string.sp_theme),
                    subtitle = stringResource(R.string.st_theme_sub),
                    labels = listOf(
                        stringResource(R.string.st_theme_system),
                        stringResource(R.string.st_theme_light),
                        stringResource(R.string.st_theme_dark)
                    ),
                    selectedIndex = modes.indexOf(currentThemeMode),
                    onSelect = { onThemeModeChange(modes[it]) },
                    aspect = 1.05f
                ) { index -> ThemePreview(modes[index]) }
                SettingsToggleRow(
                    icon = Icons.Rounded.DarkMode,
                    title = stringResource(R.string.sp_amoled_black),
                    subtitle = stringResource(R.string.st_amoled_sub),
                    enabled = amoledTheme,
                    onToggle = onAmoledThemeToggle,
                    explanation = stringResource(R.string.si_amoled)
                )
            }
        }
        item {
            SettingsSection(title = stringResource(R.string.sp_colors)) {
                SettingsCard {
                    Column(Modifier.padding(vertical = 16.dp)) {
                        PaletteStrip(colorPalette, onColorPaletteChange, onNavigateToColorPalette)
                    }
                    SettingsRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.sp_color_palette),
                        subtitle = if (palette == null || colorPalette == "black" || colorPalette == "white") paletteName
                        else "$paletteName, ${stringResource(paletteStyle.labelRes)}",
                        onClick = onNavigateToColorPalette,
                        showChevron = true
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Home and navigation                                                 */
/* ------------------------------------------------------------------ */

/** What Home looks like and holds. Moving between the tabs is [NavigationSettingsPage]. */
@Composable
internal fun HomeNavigationSettingsPage(
    spotlightHome: Boolean,
    onSpotlightHomeToggle: (Boolean) -> Unit,
    localOnlyMode: Boolean,
    onLocalOnlyModeToggle: (Boolean) -> Unit,
    onVideosToggle: (Boolean) -> Unit,
    videoMode: Boolean,
    onVideoModeToggle: (Boolean) -> Unit,
    homeModeToggleEnabled: Boolean,
    onHomeModeToggleChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    // Read and written through the page's own preferences, as the mini
    // player's page does: Home holds an instance of its own and follows the
    // stored value.
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val navigation = prefs.homeNavigation.collectAsState().value
    SettingsDetailScaffold(title = stringResource(R.string.st_home_screen), onBack = onBack) {
        item {
            SettingsCard {
                SettingsPreviewChoice(
                    icon = Icons.Rounded.Home,
                    title = stringResource(R.string.st_home_layout),
                    subtitle = stringResource(
                        if (spotlightHome) R.string.st_home_layout_spotlight else R.string.st_home_layout_classic
                    ),
                    labels = listOf(stringResource(R.string.sp_home_classic), stringResource(R.string.sp_home_spotlight)),
                    selectedIndex = if (spotlightHome) 1 else 0,
                    onSelect = { onSpotlightHomeToggle(it == 1) },
                    explanation = stringResource(R.string.si_spotlight)
                ) { index -> if (index == 0) HomeClassicPreview() else HomeSpotlightPreview() }
                // Your playlists always show (#373).
                val sections = com.ivor.ivormusic.data.HomeSection.entries
                SettingsChipsRow(
                    icon = Icons.Rounded.Apps,
                    title = stringResource(R.string.cz_section_home_sections),
                    subtitle = stringResource(R.string.st_home_sections_sub),
                    labels = sections.map { section ->
                        stringResource(
                            when (section) {
                                com.ivor.ivormusic.data.HomeSection.SPEED_DIAL -> R.string.home_section_speed_dial
                                com.ivor.ivormusic.data.HomeSection.RECENT_ALBUMS -> R.string.home_section_recent_albums
                                com.ivor.ivormusic.data.HomeSection.ARTISTS -> R.string.cz_home_section_artists
                                com.ivor.ivormusic.data.HomeSection.MIXES -> R.string.home_section_mixes
                                com.ivor.ivormusic.data.HomeSection.JUMP_BACK_IN -> R.string.home_section_jump_back_in
                            }
                        )
                    },
                    isSelected = { navigation.shows(sections[it]) },
                    onClick = { index ->
                        val hidden = navigation.hiddenHomeSections.toMutableSet()
                        if (!hidden.remove(sections[index])) hidden.add(sections[index])
                        prefs.setHomeNavigation(navigation.copy(hiddenHomeSections = hidden))
                    }
                )
                // Only Classic draws the covers with names round them.
                SettingsReveal(visible = !spotlightHome) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.TextFields,
                        title = stringResource(R.string.cz_mix_names),
                        subtitle = stringResource(R.string.cz_mix_names_sub),
                        enabled = navigation.mixNames,
                        onToggle = { prefs.setHomeNavigation(navigation.copy(mixNames = it)) }
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.st_section_mode)) {
                SettingsCard {
                    SettingsReveal(visible = !localOnlyMode) { VideosSwitchRow(onVideosToggle) }
                    SettingsReveal(visible = !localOnlyMode && LocalVideosOn.current) {
                        SettingsChoiceRow(
                            icon = if (videoMode) Icons.Rounded.VideoLibrary else Icons.Rounded.MusicNote,
                            title = stringResource(R.string.sp_content_mode),
                            subtitle = stringResource(R.string.st_mode_sub),
                            labels = listOf(stringResource(R.string.st_mode_music), stringResource(R.string.st_mode_video)),
                            selectedIndex = if (videoMode) 1 else 0,
                            onSelect = { onVideoModeToggle(it == 1) }
                        )
                    }
                    SettingsReveal(visible = !localOnlyMode && LocalVideosOn.current) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.ToggleOn,
                            title = stringResource(R.string.sp_home_mode_toggle),
                            subtitle = stringResource(R.string.st_home_mode_toggle_sub),
                            enabled = homeModeToggleEnabled,
                            onToggle = onHomeModeToggleChange,
                            explanation = stringResource(R.string.si_home_mode_toggle)
                        )
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.CloudOff,
                        title = stringResource(R.string.sp_local_only),
                        subtitle = stringResource(R.string.st_local_only_sub),
                        enabled = localOnlyMode,
                        onToggle = onLocalOnlyModeToggle,
                        explanation = stringResource(R.string.si_local_only)
                    )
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
                        onToggle = { prefs.setHomeNavigation(navigation.copy(showGreeting = it)) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.cz_top_bar_downloads),
                        subtitle = stringResource(R.string.cz_top_bar_downloads_sub),
                        enabled = navigation.alwaysShowDownloads,
                        onToggle = { prefs.setHomeNavigation(navigation.copy(alwaysShowDownloads = it)) }
                    )
                }
            }
        }
    }
}

/** Where Koda opens, the bar that moves between the tabs, and the Library's own tabs. */
@Composable
internal fun NavigationSettingsPage(
    nonExpressiveNavigationBar: Boolean,
    onNonExpressiveNavigationBarToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val navigation = prefs.homeNavigation.collectAsState().value
    SettingsDetailScaffold(title = stringResource(R.string.sp_navigation), onBack = onBack) {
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
                        onSelect = { prefs.setHomeNavigation(navigation.copy(startTab = tabs[it])) }
                    )
                    val modes = com.ivor.ivormusic.data.StartMode.entries
                    if (LocalVideosOn.current) SettingsChoiceRow(
                        icon = Icons.Rounded.VideoLibrary,
                        title = stringResource(R.string.cz_start_mode),
                        subtitle = stringResource(R.string.cz_start_mode_sub),
                        labels = listOf(
                            stringResource(R.string.cz_start_last),
                            stringResource(R.string.cz_start_mode_music),
                            stringResource(R.string.cz_start_mode_video)
                        ),
                        selectedIndex = modes.indexOf(navigation.startMode),
                        onSelect = { prefs.setHomeNavigation(navigation.copy(startMode = modes[it])) }
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.cz_section_nav_bar)) {
                SettingsCard {
                    SettingsPreviewChoice(
                        icon = Icons.Rounded.Dashboard,
                        title = stringResource(R.string.st_nav_style),
                        subtitle = stringResource(
                            if (nonExpressiveNavigationBar) R.string.st_nav_style_standard else R.string.st_nav_style_floating
                        ),
                        labels = listOf(stringResource(R.string.sp_nav_floating), stringResource(R.string.sp_nav_standard)),
                        selectedIndex = if (nonExpressiveNavigationBar) 1 else 0,
                        onSelect = { onNonExpressiveNavigationBarToggle(it == 1) },
                        explanation = stringResource(R.string.si_nav_bar)
                    ) { index -> if (index == 0) NavFloatingPreview() else NavStandardPreview() }
                    SettingsToggleRow(
                        icon = Icons.Rounded.Dashboard,
                        title = stringResource(R.string.beta_liquid_nav),
                        subtitle = stringResource(
                            if (nonExpressiveNavigationBar) R.string.beta_liquid_nav_unavailable
                            else R.string.beta_liquid_nav_sub
                        ),
                        enabled = navigation.joinsMiniPlayer && !nonExpressiveNavigationBar,
                        onToggle = { prefs.setHomeNavigation(navigation.copy(joinsMiniPlayer = it)) },
                        available = !nonExpressiveNavigationBar
                    )
                    val labelChoices = com.ivor.ivormusic.data.NavTabLabels.entries
                    SettingsChoiceRow(
                        icon = Icons.Rounded.TextFields,
                        title = stringResource(R.string.cz_tab_labels),
                        subtitle = stringResource(R.string.cz_tab_labels_sub),
                        labels = listOf(
                            stringResource(R.string.cz_tab_labels_auto),
                            stringResource(R.string.cz_tab_labels_always),
                            stringResource(R.string.cz_tab_labels_selected),
                            stringResource(R.string.cz_tab_labels_never)
                        ),
                        selectedIndex = labelChoices.indexOf(navigation.tabLabels),
                        onSelect = { prefs.setHomeNavigation(navigation.copy(tabLabels = labelChoices[it])) }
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
                        onToggle = { prefs.setHomeNavigation(navigation.copy(barHidesOnScroll = it)) },
                        available = !nonExpressiveNavigationBar
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.tab_library)) {
                SettingsCard {
                    // Genres only exist for the device library (as in
                    // LibraryMainScreen), so they're neither listed nor
                    // counted as the last tab showing for YouTube's.
                    val localLibrary by prefs.loadLocalSongs.collectAsState()
                    val tabs = com.ivor.ivormusic.ui.library.LibraryTab.entries.filter {
                        localLibrary || it != com.ivor.ivormusic.ui.library.LibraryTab.Genres
                    }
                    val shown = tabs.count { it.name !in navigation.hiddenLibraryTabs }
                    SettingsChipsRow(
                        icon = Icons.Rounded.LibraryMusic,
                        title = stringResource(R.string.cz_section_library_tabs),
                        subtitle = stringResource(R.string.st_library_tabs_sub),
                        labels = tabs.map { stringResource(it.labelRes) },
                        isSelected = { tabs[it].name !in navigation.hiddenLibraryTabs },
                        // The last tab showing stays on.
                        isAvailable = { !(tabs[it].name !in navigation.hiddenLibraryTabs && shown == 1) },
                        onClick = { index ->
                            val hidden = navigation.hiddenLibraryTabs.toMutableSet()
                            if (!hidden.remove(tabs[index].name)) hidden.add(tabs[index].name)
                            if (tabs.any { it.name !in hidden }) {
                                prefs.setHomeNavigation(navigation.copy(hiddenLibraryTabs = hidden))
                            }
                        }
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Search and recommendations                                          */
/* ------------------------------------------------------------------ */

@Composable
internal fun DiscoverySettingsPage(
    contentRegion: String,
    onShowContentRegion: () -> Unit,
    showRecentSearches: Boolean,
    onShowRecentSearchesToggle: (Boolean) -> Unit,
    onNavigateToNotInterested: () -> Unit,
    onNavigateToTaste: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val navigation = prefs.homeNavigation.collectAsState().value
    SettingsDetailScaffold(title = stringResource(R.string.st_discovery), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_recommendations)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Favorite,
                        title = stringResource(R.string.taste_settings_title),
                        subtitle = stringResource(R.string.taste_settings_sub),
                        onClick = onNavigateToTaste,
                        showChevron = true,
                        explanation = stringResource(R.string.si_taste)
                    )
                    SettingsRow(
                        icon = Icons.Rounded.NotInterested,
                        title = stringResource(R.string.sp_not_recommended),
                        subtitle = stringResource(
                            if (LocalVideosOn.current) R.string.sp_not_recommended_sub else R.string.sp_not_recommended_sub_music
                        ),
                        onClick = onNavigateToNotInterested,
                        showChevron = true,
                        explanation = stringResource(R.string.si_not_interested)
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Public,
                        title = stringResource(R.string.sp_content_region),
                        subtitle = contentRegionLabel(contentRegion),
                        onClick = onShowContentRegion,
                        showChevron = true
                    )
                }
            }
        }
        item {
            SettingsSection(title = stringResource(R.string.tab_search)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.sp_show_recent_searches),
                        subtitle = stringResource(R.string.sp_show_recent_searches_sub),
                        enabled = showRecentSearches,
                        onToggle = onShowRecentSearchesToggle,
                        explanation = stringResource(R.string.si_recent_searches)
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Keyboard,
                        title = stringResource(R.string.cz_search_keyboard),
                        subtitle = stringResource(R.string.cz_search_keyboard_sub),
                        enabled = navigation.searchOpensKeyboard,
                        onToggle = { prefs.setHomeNavigation(navigation.copy(searchOpensKeyboard = it)) }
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
    playlistSwipeEnabled: Boolean,
    onPlaylistSwipeEnabledToggle: (Boolean) -> Unit,
    playlistSwipeStartAction: String,
    onPlaylistSwipeStartActionChange: (String) -> Unit,
    playlistSwipeEndAction: String,
    onPlaylistSwipeEndActionChange: (String) -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.settings_gestures), onBack = onBack) {
        // The music player's cover. Read and written here rather than
        // threaded through SettingsScreen, like the newer pages.
        item {
            val context = LocalContext.current
            val prefs = remember(context) { ThemePreferences(context) }
            val coverSeek by prefs.coverDoubleTapSeek.collectAsState()
            SettingsSection(title = stringResource(R.string.st_section_in_player)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.TouchApp,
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
                        subtitle = stringResource(
                            if (playlistSwipeEnabled) R.string.sp_playlist_swipe_sub_on
                            else R.string.sp_playlist_swipe_sub_off
                        ),
                        enabled = playlistSwipeEnabled,
                        onToggle = onPlaylistSwipeEnabledToggle,
                        explanation = stringResource(R.string.si_playlist_swipe)
                    )
                    SettingsReveal(visible = playlistSwipeEnabled) {
                        PlaylistSwipeActionSelector(
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            title = stringResource(R.string.sp_playlist_swipe_right),
                            selected = playlistSwipeStartAction,
                            onSelect = onPlaylistSwipeStartActionChange
                        )
                    }
                    SettingsReveal(visible = playlistSwipeEnabled) {
                        PlaylistSwipeActionSelector(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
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

/* ------------------------------------------------------------------ */
/* Choices drawn as previews                                           */
/* ------------------------------------------------------------------ */

/**
 * A choice better seen than read: a drawing of each answer under the setting's
 * heading, and tapping one picks it. On a wide page the drawings keep a phone's
 * size instead of growing with the pane.
 */
@Composable
internal fun SettingsPreviewChoice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    explanation: String? = null,
    aspect: Float = 0.78f,
    preview: @Composable (Int) -> Unit,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val wide = LocalSettingsWide.current
    SettingsControlRow(icon, title, subtitle, explanation = explanation, besideWhenWide = true) { modifier ->
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            labels.forEachIndexed { index, label ->
                PreviewOptionCard(
                    label = label,
                    selected = index == selectedIndex,
                    onClick = {
                        if (index != selectedIndex) {
                            haptics.confirm()
                            onSelect(index)
                        }
                    },
                    modifier = if (wide) Modifier.width(if (labels.size > 2) 124.dp else 148.dp) else Modifier.weight(1f),
                    aspect = aspect,
                    preview = { preview(index) }
                )
            }
        }
    }
}

/** A page in light, in dark, or half of each, in the colours the app is wearing. */
@Composable
private fun ThemePreview(mode: ThemeMode) {
    val scheme = MaterialTheme.colorScheme
    val darkNow = scheme.background.luminance() < 0.5f
    // The scheme only carries the theme in use; its inverse pair is the other one.
    val (dark, onDark) = if (darkNow) scheme.surfaceContainerLowest to scheme.onSurface
    else scheme.inverseSurface to scheme.inverseOnSurface
    val (light, onLight) = if (darkNow) scheme.inverseSurface to scheme.inverseOnSurface
    else scheme.surfaceContainerLowest to scheme.onSurface
    Row(Modifier.fillMaxSize()) {
        val halves = when (mode) {
            ThemeMode.LIGHT -> listOf(light to onLight)
            ThemeMode.DARK -> listOf(dark to onDark)
            ThemeMode.SYSTEM -> listOf(light to onLight, dark to onDark)
        }
        halves.forEach { (ground, ink) ->
            Column(
                Modifier.weight(1f).fillMaxSize().background(ground).padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PreviewLine(0.6f, ink.copy(alpha = 0.7f))
                PreviewLine(0.9f, ink.copy(alpha = 0.3f))
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.fillMaxWidth().height(16.dp).clip(CircleShape)
                        .background(if ((ground == dark) == darkNow) scheme.primary else scheme.inversePrimary)
                )
            }
        }
    }
}

@Composable
private fun PreviewOptionCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspect: Float = 0.78f,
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
                    .aspectRatio(aspect)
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

/** How strongly the app answers a touch. Every touch in it, so it sits with the display. */
@Composable
internal fun HapticsLevelRow(
    hapticsLevel: String,
    onHapticsLevelChange: (String) -> Unit,
) {
    val levels = listOf("off", "subtle", "balanced", "expressive")
    SettingsChoiceRow(
        icon = Icons.Rounded.Vibration,
        title = stringResource(R.string.sp_haptics),
        subtitle = stringResource(
            when (hapticsLevel) {
                "off" -> R.string.sp_haptics_sub_off
                "subtle" -> R.string.sp_haptics_sub_subtle
                "expressive" -> R.string.sp_haptics_sub_expressive
                else -> R.string.sp_haptics_sub_balanced
            }
        ),
        labels = listOf(
            stringResource(R.string.haptic_level_off),
            stringResource(R.string.haptic_level_subtle),
            stringResource(R.string.haptic_level_balanced),
            stringResource(R.string.haptic_level_rich)
        ),
        selectedIndex = levels.indexOf(hapticsLevel),
        onSelect = { onHapticsLevelChange(levels[it]) }
    )
}

/** The listener's own moving covers. Reading a picture beside a song takes all files access from Android 13. */
@Composable
private fun LocalMotionCoversRow() {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val enabled by prefs.localMotionCovers.collectAsState()
    SettingsToggleRow(
        icon = Icons.Rounded.Folder,
        title = stringResource(R.string.sp_local_motion),
        subtitle = stringResource(R.string.sp_local_motion_sub),
        enabled = enabled,
        onToggle = { on ->
            prefs.setLocalMotionCovers(on)
            if (on && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                !android.os.Environment.isExternalStorageManager()
            ) runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                        .apply { data = Uri.parse("package:${context.packageName}") }
                )
            }
        },
        explanation = stringResource(R.string.si_local_motion)
    )
}

/**
 * Which rung of Apple's ladder a cover is drawn from. The subtitle names the
 * resolution and the data cost of the selected tier, because the difference
 * between them is bytes rather than anything visible in the row itself.
 */
@Composable
private fun MotionArtworkQualitySelector(
    quality: MotionArtworkQuality,
    onQualityChange: (MotionArtworkQuality) -> Unit,
) {
    val tiers = MotionArtworkQuality.entries
    SettingsChoiceRow(
        icon = Icons.Rounded.HighQuality,
        title = stringResource(R.string.sp_motion_artwork_quality),
        subtitle = stringResource(
            when (quality) {
                MotionArtworkQuality.SAVER -> R.string.sp_motion_artwork_quality_sub_saver
                MotionArtworkQuality.BALANCED -> R.string.sp_motion_artwork_quality_sub_balanced
                MotionArtworkQuality.HIGH -> R.string.sp_motion_artwork_quality_sub_high
                MotionArtworkQuality.MAXIMUM -> R.string.sp_motion_artwork_quality_sub_maximum
            }
        ),
        labels = listOf(
            stringResource(R.string.motion_quality_saver),
            stringResource(R.string.motion_quality_balanced),
            stringResource(R.string.motion_quality_high),
            stringResource(R.string.motion_quality_maximum)
        ),
        selectedIndex = tiers.indexOf(quality),
        onSelect = { onQualityChange(tiers[it]) }
    )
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
                        PlayerStylePicker(
                            currentStyle = playerStyle,
                            onStyleSelected = onPlayerStyleChange
                        )
                    }
                    // Editorial only, so it is offered only while Editorial is
                    // the style. Read and written here rather than threaded
                    // through SettingsScreen, like the newer pages.
                    SettingsReveal(visible = playerStyle == PlayerStyle.EDITORIAL) {
                        val context = LocalContext.current
                        val prefs = remember(context) { ThemePreferences(context) }
                        val oneRow by prefs.editorialOneRow.collectAsState()
                        SettingsToggleRow(
                            icon = Icons.Rounded.SkipNext,
                            title = stringResource(R.string.sp_editorial_one_row),
                            subtitle = stringResource(R.string.sp_editorial_one_row_sub),
                            enabled = oneRow,
                            onToggle = prefs::setEditorialOneRow,
                        )
                    }
                }
                SettingsFootnote(
                    icon = Icons.Rounded.TouchApp,
                    text = stringResource(R.string.sp_style_switch_hint)
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.sp_colors)) {
                SettingsCard {
                    AlbumColorsScopeRow(
                        albumColors = playerArtworkColors,
                        onAlbumColorsChange = onPlayerArtworkColorsToggle
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Gradient,
                        title = stringResource(R.string.sp_ambient_background),
                        subtitle = stringResource(R.string.st_ambient_sub),
                        enabled = ambientBackground,
                        onToggle = onAmbientBackgroundToggle,
                        explanation = stringResource(R.string.si_ambient)
                    )
                }
            }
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
                    // Always listed, so the search can still land on it.
                    SettingsToggleRow(
                        icon = Icons.Rounded.Wifi,
                        title = stringResource(R.string.sp_motion_artwork_wifi),
                        subtitle = stringResource(R.string.sp_motion_artwork_wifi_sub),
                        enabled = motionArtworkWifiOnly,
                        onToggle = onMotionArtworkWifiOnlyToggle
                    )
                    SettingsReveal(visible = motionArtwork) {
                        MotionArtworkQualitySelector(
                            quality = motionArtworkQuality,
                            onQualityChange = onMotionArtworkQualityChange,
                        )
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) LocalMotionCoversRow()
                }
                SettingsFootnote(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.si_motion_artwork)
                )
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.st_section_seek_bar)) {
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

        item {
            VisualizerSettingsSection()
        }
    }
}

/* ------------------------------------------------------------------ */
/* Playback and quality                                                */
/* ------------------------------------------------------------------ */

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
    autoLoadQueue: Boolean,
    onAutoLoadQueueToggle: (Boolean) -> Unit,
    musicQualityWifi: String,
    musicQualityMobile: String,
    onOpenQualityPicker: (QualityDialogTarget) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    // The queue and pitch switches read and write their own snapshot: the
    // player and the service follow the preference live.
    val prefs = remember(context) { ThemePreferences(context) }
    SettingsDetailScaffold(title = stringResource(R.string.settings_playback_and_quality), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_streaming_quality)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Wifi,
                        title = stringResource(R.string.sp_music_quality_wifi),
                        subtitle = musicQualityLabel(musicQualityWifi),
                        onClick = { onOpenQualityPicker(QualityDialogTarget.MUSIC_WIFI) },
                        showChevron = true
                    )
                    SettingsRow(
                        icon = Icons.Rounded.SignalCellularAlt,
                        title = stringResource(R.string.sp_music_quality_mobile),
                        subtitle = musicQualityLabel(musicQualityMobile),
                        onClick = { onOpenQualityPicker(QualityDialogTarget.MUSIC_MOBILE) },
                        showChevron = true
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.st_section_between_songs)) {
                SettingsCard {
                    SettingsChoiceRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = stringResource(R.string.sp_song_transitions),
                        subtitle = when {
                            !crossfadeEnabled -> stringResource(R.string.st_transitions_off)
                            crossfadeAuto -> stringResource(R.string.st_transitions_auto)
                            else -> stringResource(R.string.st_transitions_manual, crossfadeDurationMs / 1000)
                        },
                        labels = listOf(
                            stringResource(R.string.haptic_level_off),
                            stringResource(R.string.sp_crossfade_automix),
                            stringResource(R.string.sp_crossfade_manual)
                        ),
                        selectedIndex = when {
                            !crossfadeEnabled -> 0
                            crossfadeAuto -> 1
                            else -> 2
                        },
                        onSelect = { index ->
                            if (index > 0) onCrossfadeAutoChange(index == 1)
                            onCrossfadeEnabledToggle(index > 0)
                        },
                        explanation = stringResource(R.string.si_crossfade),
                    )
                    SettingsReveal(visible = crossfadeEnabled && !crossfadeAuto) {
                        SettingsControlRow(
                            icon = Icons.Rounded.Timer,
                            title = stringResource(R.string.st_transition_length),
                            subtitle = stringResource(R.string.st_seconds, crossfadeDurationMs / 1000)
                        ) { modifier ->
                            Slider(
                                value = crossfadeDurationMs.toFloat(),
                                onValueChange = { onCrossfadeDurationChange(it.toInt()) },
                                valueRange = 1000f..15000f,
                                steps = 13,
                                modifier = modifier
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.st_section_sound)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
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
                    val pitchControl by prefs.pitchControlEnabled.collectAsState()
                    SettingsToggleRow(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.sp_pitch_control),
                        subtitle = stringResource(R.string.sp_pitch_control_sub),
                        enabled = pitchControl,
                        onToggle = prefs::setPitchControlEnabled,
                        explanation = stringResource(R.string.si_pitch_control)
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.st_section_queue)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = stringResource(R.string.sp_auto_load_queue),
                        subtitle = stringResource(R.string.sp_auto_load_queue_sub),
                        enabled = autoLoadQueue,
                        onToggle = onAutoLoadQueueToggle,
                        explanation = stringResource(R.string.si_auto_queue)
                    )
                    val skipRecent by prefs.queueSkipRecent.collectAsState()
                    SettingsToggleRow(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.sp_queue_skip_recent),
                        subtitle = stringResource(R.string.sp_queue_skip_recent_sub),
                        enabled = skipRecent,
                        onToggle = prefs::setQueueSkipRecent
                    )
                }
            }
        }

        item {
            SettingsSection(title = stringResource(R.string.st_section_closing)) {
                SettingsCard {
                    val stopWhenCleared by prefs.stopWhenCleared.collectAsState()
                    SettingsToggleRow(
                        icon = Icons.Rounded.ClearAll,
                        title = stringResource(R.string.sp_stop_when_cleared),
                        subtitle = stringResource(R.string.sp_stop_when_cleared_sub),
                        enabled = stopWhenCleared,
                        onToggle = prefs::setStopWhenCleared,
                        explanation = stringResource(R.string.si_stop_when_cleared)
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Video quality                                                       */
/* ------------------------------------------------------------------ */

@Composable
internal fun VideoQualitySettingsPage(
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
    // Only GLES 3.2 GPUs run Smooth motion's engine, and there is no lesser
    // one, so on any other phone it is off whatever the stored setting says (a
    // backup from another phone).
    val context = LocalContext.current
    val interpolationSupported = remember(context) {
        com.ivor.ivormusic.service.FrameInterpolationSupport.isSupported(context)
    }
    SettingsDetailScaffold(title = stringResource(R.string.sp_video_quality), onBack = onBack) {
        item {
            SettingsSection(title = stringResource(R.string.sp_streaming_quality)) {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Rounded.Wifi,
                        title = stringResource(R.string.sp_video_quality_wifi),
                        subtitle = videoQualityLabel(videoQualityWifi),
                        onClick = { onOpenQualityPicker(QualityDialogTarget.VIDEO_WIFI) },
                        showChevron = true
                    )
                    SettingsRow(
                        icon = Icons.Rounded.SignalCellularAlt,
                        title = stringResource(R.string.sp_video_quality_mobile),
                        subtitle = videoQualityLabel(videoQualityMobile),
                        onClick = { onOpenQualityPicker(QualityDialogTarget.VIDEO_MOBILE) },
                        showChevron = true
                    )
                }
            }
        }
        item {
            SettingsSection(title = stringResource(R.string.st_section_picture)) {
                SettingsCard {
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
                    SettingsReveal(visible = frameInterpolation && interpolationSupported) {
                        FrameInterpolationRateChoice(
                            maxFps = frameInterpolationMaxFps,
                            onMaxFpsChange = onFrameInterpolationMaxFpsChange
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Shorts                                                              */
/* ------------------------------------------------------------------ */

@Composable
internal fun ShortsSettingsPage(
    shortsEnabled: Boolean,
    onShortsEnabledToggle: (Boolean) -> Unit,
    shortsHardBlock: Boolean,
    onShortsHardBlockToggle: (Boolean) -> Unit,
    shortsHiddenActions: Set<String>,
    onShowShortsButtons: () -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.sp_shorts), onBack = onBack) {
        item {
            SettingsCard {
                SettingsToggleRow(
                    icon = Icons.Rounded.Bolt,
                    title = stringResource(R.string.st_show_shorts),
                    subtitle = stringResource(
                        if (shortsEnabled) R.string.sp_shorts_enabled_sub else R.string.sp_shorts_disabled_sub
                    ),
                    enabled = shortsEnabled,
                    onToggle = onShortsEnabledToggle,
                    explanation = stringResource(R.string.si_shorts)
                )
                // The stronger form of "off": off alone hides the shelf and
                // plays Shorts found elsewhere as ordinary videos; this removes
                // them from every list. Only while Shorts are off, because with
                // them on it would contradict the switch above.
                SettingsToggleRow(
                    icon = Icons.Rounded.Block,
                    title = stringResource(R.string.sp_shorts_hard_block),
                    subtitle = stringResource(
                        when {
                            shortsEnabled -> R.string.st_shorts_block_unavailable
                            shortsHardBlock -> R.string.sp_shorts_hard_block_on
                            else -> R.string.sp_shorts_hard_block_off
                        }
                    ),
                    enabled = shortsHardBlock && !shortsEnabled,
                    onToggle = onShortsHardBlockToggle,
                    explanation = stringResource(R.string.si_shorts_hard_block),
                    available = !shortsEnabled
                )
                // Action-rail choices only apply to the dedicated swipe player.
                SettingsReveal(visible = shortsEnabled) {
                    SettingsRow(
                        icon = Icons.Rounded.Visibility,
                        title = stringResource(R.string.sp_shorts_buttons),
                        subtitle = if (shortsHiddenActions.isEmpty()) stringResource(R.string.st_shorts_buttons_all)
                        else stringResource(R.string.st_shorts_buttons_hidden, shortsHiddenActions.size),
                        onClick = onShowShortsButtons,
                        showChevron = true
                    )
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
@Composable
private fun AlbumColorsScopeRow(albumColors: Boolean, onAlbumColorsChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val wholeApp = prefs.artworkColorsWholeApp.collectAsState().value
    SettingsChoiceRow(
        icon = Icons.Rounded.Palette,
        title = stringResource(R.string.sp_album_art_colors),
        subtitle = stringResource(R.string.sp_album_art_colors_scope_sub),
        labels = listOf(
            stringResource(R.string.sp_album_colors_off),
            stringResource(R.string.sp_album_colors_player),
            stringResource(R.string.sp_album_colors_app)
        ),
        selectedIndex = when {
            !albumColors -> 0
            wholeApp -> 2
            else -> 1
        },
        onSelect = { index ->
            if (index > 0) prefs.setArtworkColorsWholeApp(index == 2)
            onAlbumColorsChange(index > 0)
        }
    )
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

@Composable
internal fun DownloadsSettingsPage(
    privateDownloadsEnabled: Boolean,
    onPrivateDownloadsEnabledToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    SettingsDetailScaffold(title = stringResource(R.string.sp_downloads), onBack = onBack) {
        item {
            Column {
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
    }
}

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
    // New uploads are new videos.
    val videos = LocalVideosOn.current
    SettingsDetailScaffold(title = stringResource(R.string.settings_notifications), onBack = onBack) {
        if (videos) item {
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

        if (videos && uploadNotificationsEnabled && followedChannels.isNotEmpty()) {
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

        // Android 16 draws these; below it the switches do nothing.
        if (ThemePreferences.SUPPORTS_LIVE_UPDATES) item {
            SettingsSection(title = stringResource(R.string.sp_live_updates)) {
                SettingsCard {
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
    manualScanEnabled: Boolean,
    onManualScanEnabledToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    SettingsDetailScaffold(title = stringResource(R.string.st_device_songs), onBack = onBack) {
        item {
            Column {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.sp_load_local_songs),
                        subtitle = stringResource(R.string.st_local_songs_sub),
                        enabled = loadLocalSongs,
                        onToggle = onLoadLocalSongsToggle,
                        explanation = stringResource(R.string.si_load_local_songs)
                    )
                    SettingsReveal(visible = loadLocalSongs) {
                        SettingsRow(
                            icon = Icons.Rounded.FolderOff,
                            title = stringResource(R.string.sp_excluded_folders),
                            subtitle = if (excludedFolderCount == 0) stringResource(R.string.st_folders_all)
                            else stringResource(R.string.st_folders_left_out, excludedFolderCount),
                            onClick = onOpenFolderExclusion,
                            showChevron = true
                        )
                    }
                    SettingsToggleRow(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.sp_high_compat_scanning),
                        subtitle = stringResource(R.string.sp_high_compat_scanning_sub),
                        explanation = stringResource(R.string.si_compat_scan),
                        enabled = manualScanEnabled,
                        onToggle = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                                !android.os.Environment.isExternalStorageManager()
                            ) {
                                context.startActivity(
                                    Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                                        .apply { data = Uri.parse("package:${context.packageName}") }
                                )
                            }
                            onManualScanEnabledToggle(enabled)
                        }
                    )
                }
                // Only on the phones whose media index leaves songs out.
                if (isXiaomiDevice()) SettingsFootnote(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.st_xiaomi_scan)
                )
            }
        }
    }
}

/** What one swipe direction does. Five answers, so they wrap rather than clip. */
@Composable
private fun PlaylistSwipeActionSelector(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val actions = listOf(
        ThemePreferences.PLAYLIST_SWIPE_ACTION_OFF to stringResource(R.string.swipe_action_off),
        ThemePreferences.PLAYLIST_SWIPE_ACTION_REMOVE to stringResource(R.string.swipe_action_remove),
        ThemePreferences.PLAYLIST_SWIPE_ACTION_PLAY to stringResource(R.string.swipe_action_play),
        ThemePreferences.PLAYLIST_SWIPE_ACTION_QUEUE to stringResource(R.string.swipe_action_queue),
        ThemePreferences.PLAYLIST_SWIPE_ACTION_OPTIONS to stringResource(R.string.swipe_action_options),
    )
    SettingsChipsRow(
        icon = icon,
        title = title,
        subtitle = stringResource(R.string.st_swipe_does),
        labels = actions.map { it.second },
        isSelected = { actions[it].first == selected },
        onClick = { onSelect(actions[it].first) }
    )
}

/* ------------------------------------------------------------------ */
/* Battery                                                             */
/* ------------------------------------------------------------------ */

/**
 * Asks Android to leave Koda running in the background. HyperOS and other
 * strict systems refuse the direct question, so it falls back to the app's own
 * page, where "No restrictions" can be picked by hand, and then to the list.
 */
internal fun requestIgnoreBattery(context: android.content.Context) {
    val app = Uri.parse("package:${context.packageName}")
    val ways = listOf(
        Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(app),
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(app),
        Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    )
    for (way in ways) if (runCatching { context.startActivity(way) }.isSuccess) return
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
