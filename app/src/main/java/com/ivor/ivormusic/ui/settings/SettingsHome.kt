package com.ivor.ivormusic.ui.settings

import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.CloudOff
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.BuildConfig
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.UI_SCALE_DEFAULT
import com.ivor.ivormusic.ui.player.PlayerStyleTile
import com.ivor.ivormusic.ui.player.playerStyleCatalog
import com.ivor.ivormusic.ui.profile.ActiveProfileAvatar
import com.ivor.ivormusic.ui.settings.SettingsGroup.Companion.isOnlyVideos
import com.ivor.ivormusic.ui.theme.APP_PALETTES
import com.ivor.ivormusic.ui.theme.AppPalette
import com.ivor.ivormusic.ui.theme.DYNAMIC_PALETTE_ID
import com.ivor.ivormusic.ui.theme.ThemeMode
import com.ivor.ivormusic.ui.theme.findPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The front of Settings, in two halves.
 *
 * Basics is the dozen things most people come here to change, as controls
 * rather than as ways in: nothing on it needs a second page. All settings is
 * everything, behind eight groups named for what they change. A setting on
 * Basics is the same stored value as the one on its page, never a copy.
 *
 * A phone shows one half at a time under a switch. A window wide enough for two
 * panes gives the groups a slim sidebar with Basics first, and the page beside
 * it on the same ground.
 */

/** A setting small enough to sit in its group's own list, with no page to open. */
internal enum class SettingsExtra { DISCORD, TIME_LIMIT, BATTERY, ANDROID_AUTO, REPORT_BUG, ABOUT }

/** One card of a group: rows to its pages, then the settings that have none. */
internal class SettingsGroupSection(
    @StringRes val title: Int?,
    val pages: List<SettingsPage>,
    val extras: List<SettingsExtra> = emptyList(),
)

/** The eight groups behind All settings, in the order they are listed. */
internal enum class SettingsGroup(
    val page: SettingsPage,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val icon: ImageVector,
    val sections: List<SettingsGroupSection>,
) {
    LOOK(
        SettingsPage.GROUP_LOOK, R.string.st_group_look, R.string.st_group_look_sub, Icons.Rounded.Palette,
        listOf(
            SettingsGroupSection(null, listOf(
                    SettingsPage.APPEARANCE, SettingsPage.DISPLAY_SIZE,
                    SettingsPage.APP_ICON, SettingsPage.FESTIVE_SNOW
                ))
        )
    ),
    HOME(
        SettingsPage.GROUP_HOME, R.string.st_group_home, R.string.st_group_home_sub, Icons.Rounded.Home,
        listOf(
            SettingsGroupSection(null, listOf(
                    SettingsPage.HOME_NAVIGATION, SettingsPage.NAVIGATION,
                    SettingsPage.DISCOVERY, SettingsPage.VIDEO_HOME
                ))
        )
    ),
    MUSIC(
        SettingsPage.GROUP_MUSIC, R.string.st_group_music, R.string.st_group_music_sub, Icons.Rounded.PlayCircle,
        listOf(
            SettingsGroupSection(R.string.st_section_players, listOf(
                    SettingsPage.PLAYER, SettingsPage.PLAYER_MENU, SettingsPage.MINI_PLAYER,
                    SettingsPage.STANDBY, SettingsPage.GESTURES
                )),
            SettingsGroupSection(R.string.st_section_lyrics, listOf(SettingsPage.LYRICS, SettingsPage.LYRICS_APPEARANCE))
        )
    ),
    VIDEO(
        SettingsPage.GROUP_VIDEO, R.string.st_group_video, R.string.st_group_video_sub, Icons.Rounded.SmartDisplay,
        listOf(
            SettingsGroupSection(R.string.st_section_watching, listOf(
                    SettingsPage.VIDEO_PLAYER, SettingsPage.VIDEO_QUALITY,
                    SettingsPage.SPONSORBLOCK, SettingsPage.VIDEO_SHADERS
                )),
            SettingsGroupSection(R.string.st_section_lists, listOf(
                    SettingsPage.VIDEO_FEED, SettingsPage.SHORTS,
                    SettingsPage.SUBSCRIPTIONS
                ))
        )
    ),
    SOUND(
        SettingsPage.GROUP_SOUND, R.string.st_group_sound, R.string.st_group_sound_sub, Icons.Rounded.GraphicEq,
        listOf(
            SettingsGroupSection(null, listOf(SettingsPage.EQUALIZER, SettingsPage.PLAYBACK, SettingsPage.LOSSLESS))
        )
    ),
    DOWNLOADS(
        SettingsPage.GROUP_DOWNLOADS, R.string.st_group_downloads, R.string.st_group_downloads_sub, Icons.Rounded.Download,
        listOf(
            SettingsGroupSection(null, listOf(
                    SettingsPage.DOWNLOADS, SettingsPage.STORAGE,
                    SettingsPage.LOCAL_LIBRARY
                ))
        )
    ),
    ACCOUNT(
        SettingsPage.GROUP_ACCOUNT, R.string.st_group_account, R.string.st_group_account_sub, Icons.Rounded.AccountCircle,
        listOf(
            SettingsGroupSection(null, listOf(SettingsPage.ACCOUNT, SettingsPage.KODA_CLOUD, SettingsPage.BACKUP)),
            SettingsGroupSection(R.string.st_section_connected, listOf(SettingsPage.LASTFM, SettingsPage.LISTENBRAINZ), listOf(SettingsExtra.DISCORD))
        )
    ),
    APP(
        SettingsPage.GROUP_APP, R.string.st_group_app, R.string.st_group_app_sub, Icons.Rounded.Info,
        listOf(
            SettingsGroupSection(null, listOf(SettingsPage.NOTIFICATIONS, SettingsPage.PROXY), listOf(SettingsExtra.TIME_LIMIT)),
            SettingsGroupSection(R.string.st_section_running, emptyList(), listOf(SettingsExtra.BATTERY, SettingsExtra.ANDROID_AUTO)),
            SettingsGroupSection(R.string.st_section_help, emptyList(), listOf(SettingsExtra.REPORT_BUG, SettingsExtra.ABOUT))
        )
    );

    val pages: List<SettingsPage> get() = sections.flatMap { it.pages }

    companion object {
        /** Subscriptions is not one: artists are followed through it. */
        private val VIDEO_PAGES = setOf(
            SettingsPage.VIDEO_HOME, SettingsPage.VIDEO_PLAYER, SettingsPage.VIDEO_QUALITY, SettingsPage.VIDEO_FEED,
            SettingsPage.VIDEO_SHADERS, SettingsPage.SPONSORBLOCK, SettingsPage.SHORTS
        )

        /** The pages that go away with videos. Before Android 16, new uploads are all Notifications has. */
        val SettingsPage.isOnlyVideos: Boolean
            get() = this in VIDEO_PAGES || (this == SettingsPage.NOTIFICATIONS && !ThemePreferences.SUPPORTS_LIVE_UPDATES)

        /** The groups to list. */
        fun shown(videos: Boolean): List<SettingsGroup> = if (videos) entries else entries - VIDEO

        fun of(page: SettingsPage): SettingsGroup? = entries.firstOrNull { it.page == page || page in it.pages }
    }
}

/* ------------------------------------------------------------------ */
/* The phone's front page                                              */
/* ------------------------------------------------------------------ */

/** Search, the switch between the two halves, and whichever half is chosen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsFrontPage(
    showAll: Boolean,
    onShowAllChange: (Boolean) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchEntries: List<SettingsSearchEntry>,
    accountName: String,
    accountRefreshKey: Int,
    onOpenPage: (SettingsPage) -> Unit,
    onShowAbout: () -> Unit,
    onBackClick: () -> Unit,
    basics: @Composable () -> Unit,
) {
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    // One each, so switching over and back returns to the same place.
    val basicsList = rememberLazyListState()
    val allList = rememberLazyListState()
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.settings_title),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineMedium
                )
            },
            navigationIcon = { Box(Modifier.padding(start = 8.dp)) { SettingsBackButton(onBackClick) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsSearchField(query = searchQuery, onQueryChange = onSearchQueryChange)
            if (searchQuery.isBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    listOf(R.string.st_basics to Icons.Rounded.ToggleOn, R.string.st_all to Icons.Rounded.Tune)
                        .forEachIndexed { index, (label, icon) ->
                            val selected = showAll == (index == 1)
                            ToggleButton(
                                checked = selected,
                                onCheckedChange = {
                                    if (!selected) {
                                        haptics.confirm()
                                        onShowAllChange(index == 1)
                                    }
                                },
                                shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                                else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                colors = settingsChoiceButtonColors(),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(label),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                }
            }
        }
        LazyColumn(
            state = if (showAll) allList else basicsList,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 12.dp, bottom = SettingsMiniPlayerClearance
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            when {
                searchQuery.isNotBlank() -> item(key = "results") {
                    SettingsSearchResults(searchQuery, searchEntries)
                }
                !showAll -> item(key = "basics") { basics() }
                else -> {
                    item(key = "profile") {
                        SettingsProfileCard(
                            name = accountName,
                            refreshKey = accountRefreshKey,
                            selected = false,
                            onClick = { onOpenPage(SettingsPage.ACCOUNT) }
                        )
                    }
                    item(key = "groups") {
                        SettingsCard {
                            SettingsGroup.shown(LocalVideosOn.current).forEach { group ->
                                SettingsHubRow(
                                    icon = group.icon,
                                    title = stringResource(group.title),
                                    value = stringResource(group.summary),
                                    onClick = { onOpenPage(group.page) },
                                    tint = groupTint(group),
                                    iconShape = groupShape(group)
                                )
                            }
                        }
                    }
                    item(key = "about") {
                        SettingsCard { SettingsAboutRow(onShowAbout) }
                    }
                    item(key = "hint") { SettingsHoldHint() }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* The sidebar, on a window with room for two panes                    */
/* ------------------------------------------------------------------ */

/**
 * The whole of Settings in one slim list: one line to a place, no second line
 * and no chevron, so all of it is in sight at once and the page beside it is
 * what the eye goes to.
 */
@Composable
internal fun SettingsSidebar(
    /** The page the open ones started from: a group, the profile, or Basics. */
    section: SettingsPage,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchEntries: List<SettingsSearchEntry>,
    accountName: String,
    accountRefreshKey: Int,
    onOpenProfile: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    onBackClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsBackButton(onBackClick)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.settings_title),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineSmall
            )
        }
        Box(Modifier.padding(start = 16.dp, end = 12.dp, bottom = 12.dp)) {
            SettingsSearchField(query = searchQuery, onQueryChange = onSearchQueryChange)
        }
        val groups = SettingsGroup.shown(LocalVideosOn.current)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (searchQuery.isNotBlank()) {
                item { SettingsSearchResults(searchQuery, searchEntries) }
            } else {
                item {
                    SettingsProfileCard(
                        name = accountName,
                        refreshKey = accountRefreshKey,
                        selected = section == SettingsPage.ACCOUNT,
                        onClick = onOpenProfile
                    )
                    Spacer(Modifier.height(10.dp))
                }
                item {
                    SidebarItem(
                        icon = Icons.Rounded.ToggleOn,
                        label = stringResource(R.string.st_basics),
                        selected = section == SettingsPage.HUB,
                        onClick = { onOpenPage(SettingsPage.HUB) }
                    )
                }
                item {
                    Text(
                        text = stringResource(R.string.st_all),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp)
                    )
                }
                items(groups) { group ->
                    SidebarItem(
                        icon = group.icon,
                        label = stringResource(group.title),
                        selected = section == group.page,
                        onClick = { onOpenPage(group.page) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    val spec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by animateColorAsState(
        if (selected) scheme.primary else scheme.primary.copy(alpha = 0f), spec, label = "sidebarFill"
    )
    val content by animateColorAsState(
        if (selected) scheme.onPrimary else scheme.onSurface, spec, label = "sidebarInk"
    )
    Surface(
        selected = selected,
        onClick = {
            if (!selected) haptics.subtle()
            onClick()
        },
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier.fillMaxWidth().height(50.dp)
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* A group                                                             */
/* ------------------------------------------------------------------ */

/** What is in a group: a row to a page, each showing what is chosen there now. */
@Composable
internal fun SettingsGroupPage(
    group: SettingsGroup,
    values: Map<SettingsPage, String>,
    onOpenPage: (SettingsPage) -> Unit,
    /** Local Only is on, which leaves a video setting nothing to act on. */
    localOnly: Boolean,
    extra: @Composable (SettingsExtra) -> Unit,
    onBack: () -> Unit,
) {
    val videos = LocalVideosOn.current
    SettingsDetailScaffold(title = stringResource(group.title), onBack = onBack) {
        if (localOnly && group == SettingsGroup.VIDEO) item {
            SettingsNotice(Icons.Rounded.CloudOff, stringResource(R.string.st_video_local_only))
        }
        items(group.sections) { section ->
            val rows: @Composable () -> Unit = {
                SettingsCard {
                    section.pages.filter { videos || !it.isOnlyVideos }.forEach { page ->
                        SettingsPageRow(page, values[page].orEmpty()) { onOpenPage(page) }
                    }
                    section.extras.forEach { extra(it) }
                }
            }
            if (section.title == null) rows()
            else SettingsSection(title = stringResource(section.title)) { rows() }
        }
        item { SettingsHoldHint() }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsPageRow(page: SettingsPage, value: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    when (page) {
        SettingsPage.APPEARANCE -> SettingsHubRow(
            Icons.Rounded.Palette, stringResource(R.string.settings_theme_and_colors), value, onClick,
            scheme.tertiary, MaterialShapes.Cookie9Sided.toShape(), stringResource(R.string.cz_info_theme)
        )
        SettingsPage.APP_ICON -> SettingsHubRow(
            Icons.Rounded.AutoAwesome, stringResource(R.string.sp_app_icon), value, onClick,
            scheme.tertiary, MaterialShapes.Sunny.toShape(), stringResource(R.string.si_app_icon)
        )
        SettingsPage.DISPLAY_SIZE -> SettingsHubRow(
            Icons.Rounded.FormatSize, stringResource(R.string.st_display_touch), value, onClick,
            scheme.tertiary, MaterialShapes.Pentagon.toShape(), stringResource(R.string.st_info_display)
        )
        SettingsPage.FESTIVE_SNOW -> SettingsHubRow(
            Icons.Rounded.AcUnit, stringResource(R.string.festive_snow_title), festiveSnowSummary(), onClick,
            scheme.primary, MaterialShapes.Flower.toShape(), stringResource(R.string.festive_snow_info)
        )
        SettingsPage.HOME_NAVIGATION -> SettingsHubRow(
            Icons.Rounded.Home, stringResource(R.string.st_home_screen), value, onClick,
            scheme.secondary, MaterialShapes.Cookie6Sided.toShape(), stringResource(R.string.st_info_home)
        )
        SettingsPage.NAVIGATION -> SettingsHubRow(
            Icons.Rounded.Dashboard, stringResource(R.string.sp_navigation), value, onClick,
            scheme.secondary, MaterialShapes.Pill.toShape(), stringResource(R.string.st_info_navigation)
        )
        SettingsPage.DISCOVERY -> SettingsHubRow(
            Icons.Rounded.Search, stringResource(R.string.st_discovery), value, onClick,
            scheme.secondary, MaterialShapes.Gem.toShape(), stringResource(R.string.st_info_discovery)
        )
        SettingsPage.VIDEO_HOME -> SettingsHubRow(
            Icons.Rounded.VideoLibrary, stringResource(R.string.vhc_title), stringResource(R.string.st_video_home_sub),
            onClick, scheme.secondary, MaterialShapes.Cookie4Sided.toShape()
        )
        SettingsPage.PLAYER -> SettingsHubRow(
            Icons.Rounded.PlayCircle, stringResource(R.string.settings_player), value, onClick,
            scheme.primary, MaterialShapes.Clover4Leaf.toShape(), stringResource(R.string.si_hub_player)
        )
        SettingsPage.PLAYER_MENU -> SettingsHubRow(
            Icons.Rounded.MoreVert, stringResource(R.string.pm_title),
            com.ivor.ivormusic.ui.player.playerMenuSummary(), onClick,
            scheme.primary, MaterialShapes.Cookie4Sided.toShape(), stringResource(R.string.pm_intro)
        )
        SettingsPage.EQUALIZER -> SettingsHubRow(
            Icons.Rounded.Equalizer, stringResource(R.string.eq_title),
            com.ivor.ivormusic.ui.equalizer.equalizerSummary(), onClick,
            scheme.primary, MaterialShapes.Cookie12Sided.toShape(), stringResource(R.string.eq_info)
        )
        SettingsPage.MINI_PLAYER -> SettingsHubRow(
            Icons.Rounded.PictureInPictureAlt, stringResource(R.string.sp_mini_player), miniPlayerSummary(), onClick,
            scheme.primary, MaterialShapes.Pill.toShape(), stringResource(R.string.cz_info_mini_player)
        )
        SettingsPage.LYRICS -> SettingsHubRow(
            Icons.Rounded.MusicNote, stringResource(R.string.lyrics_settings_title), value, onClick,
            scheme.tertiary, MaterialShapes.Cookie6Sided.toShape(), stringResource(R.string.lyrics_settings_intro)
        )
        SettingsPage.LYRICS_APPEARANCE -> SettingsHubRow(
            Icons.Rounded.TextFields, stringResource(R.string.lyrics_look_title), lyricsAppearanceSummary(), onClick,
            scheme.tertiary, MaterialShapes.Cookie9Sided.toShape()
        )
        SettingsPage.STANDBY -> SettingsHubRow(
            Icons.Rounded.Bedtime, stringResource(R.string.standby_title), standbySummary(), onClick,
            scheme.primary, MaterialShapes.Arch.toShape(), stringResource(R.string.cz_info_standby)
        )
        SettingsPage.GESTURES -> SettingsHubRow(
            Icons.Rounded.TouchApp, stringResource(R.string.settings_gestures), value, onClick,
            scheme.secondary, MaterialShapes.SoftBurst.toShape(), stringResource(R.string.cz_info_gestures)
        )
        SettingsPage.VIDEO_QUALITY -> SettingsHubRow(
            Icons.Rounded.HighQuality, stringResource(R.string.sp_video_quality), value, onClick,
            scheme.primary, MaterialShapes.Gem.toShape(), stringResource(R.string.st_info_video_quality)
        )
        SettingsPage.SHORTS -> SettingsHubRow(
            Icons.Rounded.Bolt, stringResource(R.string.sp_shorts), value, onClick,
            scheme.secondary, MaterialShapes.Pentagon.toShape(), stringResource(R.string.si_shorts)
        )
        SettingsPage.VIDEO_FEED -> SettingsHubRow(
            Icons.Rounded.Dashboard, stringResource(R.string.cz_video_feed), videoFeedSummary(), onClick,
            scheme.secondary, MaterialShapes.Cookie4Sided.toShape(), stringResource(R.string.cz_info_video_feed)
        )
        SettingsPage.VIDEO_PLAYER -> SettingsHubRow(
            Icons.Rounded.SmartDisplay, stringResource(R.string.cz_video_player), videoPlayerSummary(), onClick,
            scheme.primary, MaterialShapes.Clover4Leaf.toShape(), stringResource(R.string.cz_info_video_player)
        )
        SettingsPage.SUBSCRIPTIONS -> SettingsHubRow(
            Icons.Rounded.Subscriptions, stringResource(R.string.settings_subscriptions), value, onClick,
            scheme.secondary, MaterialShapes.Cookie6Sided.toShape(), stringResource(R.string.si_hub_subscriptions)
        )
        SettingsPage.SPONSORBLOCK -> SettingsHubRow(
            Icons.Rounded.MoneyOff, stringResource(R.string.sb_title), value, onClick,
            scheme.primary, MaterialShapes.Boom.toShape(), stringResource(R.string.si_hub_sponsorblock)
        )
        SettingsPage.VIDEO_SHADERS -> SettingsHubRow(
            Icons.Rounded.AutoAwesome, stringResource(R.string.sp_video_shaders), videoShadersSummary(), onClick,
            scheme.tertiary, MaterialShapes.Burst.toShape(), stringResource(R.string.si_video_shaders)
        )
        SettingsPage.PLAYBACK -> SettingsHubRow(
            Icons.Rounded.GraphicEq, stringResource(R.string.settings_playback_and_quality), value, onClick,
            scheme.secondary, MaterialShapes.SoftBurst.toShape(), stringResource(R.string.si_hub_playback)
        )
        SettingsPage.LOSSLESS -> {
            val context = LocalContext.current
            // Read off the main thread: the store is encrypted.
            val lossless by produceState<com.ivor.ivormusic.data.lossless.LosslessConfig?>(null) {
                this.value = withContext(Dispatchers.IO) {
                    runCatching { com.ivor.ivormusic.data.lossless.LosslessSettings.read(context) }.getOrNull()
                }
            }
            SettingsHubRow(
                Icons.Rounded.HighQuality, stringResource(R.string.lossless_title), losslessSummary(lossless), onClick,
                scheme.tertiary, MaterialShapes.Gem.toShape(), stringResource(R.string.lossless_explanation)
            )
        }
        SettingsPage.DOWNLOADS -> SettingsHubRow(
            Icons.Rounded.Download, stringResource(R.string.sp_downloads), value, onClick,
            scheme.primary, MaterialShapes.Pentagon.toShape(), stringResource(R.string.st_info_downloads)
        )
        SettingsPage.STORAGE -> SettingsHubRow(
            Icons.Rounded.Storage, stringResource(R.string.sp_cache), value, onClick,
            scheme.primary, MaterialShapes.Arch.toShape(), stringResource(R.string.st_info_cache)
        )
        SettingsPage.LOCAL_LIBRARY -> SettingsHubRow(
            Icons.Rounded.MusicNote, stringResource(R.string.st_device_songs), value, onClick,
            scheme.primary, MaterialShapes.Pentagon.toShape(), stringResource(R.string.si_hub_local_library)
        )
        SettingsPage.ACCOUNT -> SettingsHubRow(
            Icons.Rounded.AccountCircle, stringResource(R.string.settings_account), value, onClick,
            scheme.primary, MaterialShapes.Sunny.toShape(), stringResource(R.string.si_hub_profile)
        )
        SettingsPage.KODA_CLOUD -> KodaCloudHubRow(onClick)
        SettingsPage.LASTFM -> LastFmHubRow(onClick)
        SettingsPage.LISTENBRAINZ -> ListenBrainzHubRow(onClick)
        SettingsPage.BACKUP -> SettingsHubRow(
            Icons.Rounded.SettingsBackupRestore, stringResource(R.string.settings_backup_and_restore), value, onClick,
            scheme.primary, MaterialShapes.Clover8Leaf.toShape(), stringResource(R.string.si_hub_backup)
        )
        SettingsPage.NOTIFICATIONS -> SettingsHubRow(
            Icons.Rounded.Bolt, stringResource(R.string.settings_notifications), value, onClick,
            scheme.primary, MaterialShapes.Bun.toShape(),
            stringResource(if (LocalVideosOn.current) R.string.si_hub_notifications else R.string.si_hub_notifications_music)
        )
        SettingsPage.PROXY -> ProxyHubRow(onClick)
        SettingsPage.BETA -> SettingsHubRow(
            Icons.Rounded.Science, stringResource(R.string.beta_title), betaFeaturesSummary(), onClick,
            scheme.tertiary, MaterialShapes.SoftBurst.toShape(), stringResource(R.string.beta_note)
        )
        else -> Unit
    }
}

/* ------------------------------------------------------------------ */
/* Basics                                                              */
/* ------------------------------------------------------------------ */

/** The sound and video presets on Basics; each sets Wi-Fi and mobile data together. */
internal val SOUND_PRESETS = listOf(
    ThemePreferences.MUSIC_QUALITY_LOW, ThemePreferences.MUSIC_QUALITY_NORMAL, ThemePreferences.MUSIC_QUALITY_HIGH
)
internal val VIDEO_PRESETS = listOf(
    "480p" to "360p", "1080p" to "720p", ThemePreferences.VIDEO_QUALITY_AUTO to ThemePreferences.VIDEO_QUALITY_AUTO
)
private val SIZE_PRESETS = listOf(0.90f, UI_SCALE_DEFAULT, 1.10f)

/**
 * What most people come to Settings for, all of it changeable here. A value
 * set more finely on its own page (one quality for Wi-Fi and another for
 * mobile data, a size between two of these) leaves its row with nothing
 * selected and says so, rather than claiming the nearest answer.
 */
@Composable
internal fun SettingsBasics(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    colorPalette: String,
    onColorPaletteChange: (String) -> Unit,
    onMoreColors: () -> Unit,
    playerStyle: PlayerStyle,
    onPlayerStyleChange: (PlayerStyle) -> Unit,
    uiScale: Float,
    onUiScaleChange: (Float) -> Unit,
    appIconName: String,
    onOpenAppIcon: () -> Unit,
    localOnly: Boolean,
    onVideosChange: (Boolean) -> Unit,
    videoMode: Boolean,
    onVideoModeChange: (Boolean) -> Unit,
    musicQuality: Pair<String, String>,
    onMusicQualityChange: (wifi: String, mobile: String) -> Unit,
    videoQuality: Pair<String, String>,
    onVideoQualityChange: (wifi: String, mobile: String) -> Unit,
    crossfade: Boolean,
    onCrossfadeChange: (Boolean) -> Unit,
    shorts: Boolean,
    onShortsChange: (Boolean) -> Unit,
    uploadNotifications: Boolean,
    onUploadNotificationsChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val videos = LocalVideosOn.current
    // A search jump is looking for the row on the page it opened, and on a
    // phone these rows, some with the same names, are still composed under it.
    CompositionLocalProvider(LocalSettingsJump provides null) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SettingsSection(title = stringResource(R.string.st_basics_look)) {
            SettingsCard {
                SettingsChoiceRow(
                    icon = Icons.Rounded.Contrast,
                    title = stringResource(R.string.sp_theme),
                    subtitle = stringResource(R.string.st_theme_sub),
                    labels = listOf(
                        stringResource(R.string.st_theme_system),
                        stringResource(R.string.st_theme_light),
                        stringResource(R.string.st_theme_dark)
                    ),
                    selectedIndex = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK).indexOf(themeMode),
                    onSelect = { onThemeModeChange(listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)[it]) }
                )
                Column(Modifier.padding(vertical = 14.dp)) {
                    BasicsHeading(
                        title = stringResource(R.string.st_colour),
                        value = findPalette(colorPalette)?.name ?: stringResource(R.string.st_colour_wallpaper)
                    )
                    PaletteStrip(colorPalette, onColorPaletteChange, onMoreColors)
                }
                Column(Modifier.padding(vertical = 14.dp)) {
                    BasicsHeading(
                        title = stringResource(R.string.st_player_style),
                        value = stringResource(R.string.st_player_style_sub)
                    )
                    LazyRow(
                        state = rememberLazyListState(
                            initialFirstVisibleItemIndex =
                                playerStyleCatalog.indexOfFirst { it.style == playerStyle }.coerceAtLeast(0)
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(playerStyleCatalog, key = { it.style.name }) { info ->
                            PlayerStyleTile(
                                info = info,
                                selected = info.style == playerStyle,
                                onClick = { onPlayerStyleChange(info.style) },
                                modifier = Modifier.width(136.dp)
                            )
                        }
                    }
                }
                SettingsChoiceRow(
                    icon = Icons.Rounded.FormatSize,
                    title = stringResource(R.string.st_size),
                    subtitle = stringResource(R.string.st_size_sub, Math.round(uiScale * 100)),
                    labels = listOf(
                        stringResource(R.string.st_size_small),
                        stringResource(R.string.st_size_normal),
                        stringResource(R.string.st_size_large)
                    ),
                    selectedIndex = SIZE_PRESETS.indexOfFirst { kotlin.math.abs(it - uiScale) < 0.01f },
                    onSelect = { onUiScaleChange(SIZE_PRESETS[it]) }
                )
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.sp_app_icon),
                    subtitle = appIconName,
                    onClick = onOpenAppIcon,
                    showChevron = true
                )
            }
        }

        SettingsSection(title = stringResource(if (videos) R.string.st_basics_play else R.string.st_basics_listen)) {
            SettingsCard {
                // Local Only has no videos to turn on, and no mode to choose.
                if (!localOnly) VideosSwitchRow(onVideosChange)
                SettingsReveal(visible = videos && !localOnly) {
                    SettingsChoiceRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = stringResource(R.string.st_mode),
                        subtitle = stringResource(R.string.st_mode_sub),
                        labels = listOf(stringResource(R.string.st_mode_music), stringResource(R.string.st_mode_video)),
                        selectedIndex = if (videoMode) 1 else 0,
                        onSelect = { onVideoModeChange(it == 1) }
                    )
                }
                val presetLabels = listOf(
                    stringResource(R.string.st_quality_saver),
                    stringResource(R.string.st_quality_balanced),
                    stringResource(R.string.st_quality_best)
                )
                SettingsChoiceRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.st_sound_quality),
                    subtitle = if (musicQuality.first == musicQuality.second) stringResource(R.string.st_sound_quality_sub)
                    else stringResource(
                        R.string.st_quality_split, musicQualityLabel(musicQuality.first), musicQualityLabel(musicQuality.second)
                    ),
                    labels = presetLabels,
                    selectedIndex = if (musicQuality.first == musicQuality.second) SOUND_PRESETS.indexOf(musicQuality.first) else -1,
                    onSelect = { onMusicQualityChange(SOUND_PRESETS[it], SOUND_PRESETS[it]) }
                )
                SettingsReveal(visible = videos) {
                    SettingsChoiceRow(
                        icon = Icons.Rounded.HighQuality,
                        title = stringResource(R.string.st_video_quality),
                        subtitle = stringResource(
                            R.string.st_quality_split, videoQualityLabel(videoQuality.first), videoQualityLabel(videoQuality.second)
                        ),
                        labels = presetLabels,
                        selectedIndex = VIDEO_PRESETS.indexOf(videoQuality),
                        onSelect = { onVideoQualityChange(VIDEO_PRESETS[it].first, VIDEO_PRESETS[it].second) }
                    )
                }
                SettingsToggleRow(
                    icon = Icons.Rounded.SwapHoriz,
                    title = stringResource(R.string.ob_crossfade),
                    subtitle = stringResource(R.string.ob_crossfade_sub),
                    enabled = crossfade,
                    onToggle = onCrossfadeChange
                )
            }
        }

        SettingsSection(title = stringResource(R.string.st_basics_everyday)) {
            SettingsCard {
                SettingsReveal(visible = videos && !localOnly) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.SmartDisplay,
                        title = stringResource(R.string.sp_shorts),
                        subtitle = stringResource(R.string.st_shorts_sub),
                        enabled = shorts,
                        onToggle = onShortsChange
                    )
                }
                // The same static read and write as the Storage page's row.
                val options = listOf(
                    ThemePreferences.DOWNLOAD_MUSIC_QUALITY_SAVER, ThemePreferences.DOWNLOAD_MUSIC_QUALITY_HIGH
                )
                var download by remember { mutableStateOf(ThemePreferences.currentDownloadMusicQuality(context)) }
                SettingsChoiceRow(
                    icon = Icons.Rounded.Download,
                    title = stringResource(R.string.sp_download_music_quality),
                    subtitle = stringResource(R.string.sp_download_music_quality_sub),
                    labels = listOf(stringResource(R.string.sd_quality_saver), stringResource(R.string.sd_quality_high)),
                    selectedIndex = options.indexOf(download),
                    onSelect = {
                        download = options[it]
                        ThemePreferences.setDownloadMusicQuality(context, options[it])
                    }
                )
                SettingsReveal(visible = videos) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.sp_notify_new_uploads),
                        subtitle = stringResource(
                            if (uploadNotifications) R.string.sp_notify_new_uploads_on else R.string.sp_notify_new_uploads_off
                        ),
                        enabled = uploadNotifications,
                        onToggle = onUploadNotificationsChange,
                        explanation = stringResource(R.string.si_upload_notifications)
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun BasicsHeading(title: String, value: String) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** The wallpaper's colours, two palettes from each family, and the way to all of them. */
@Composable
internal fun PaletteStrip(selected: String, onSelect: (String) -> Unit, onMore: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val palettes = remember(selected) {
        val short = APP_PALETTES.groupBy { it.category }.values.flatMap { it.take(2) }
        val current = findPalette(selected)
        if (current == null || current in short) short else listOf(current) + short
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = DYNAMIC_PALETTE_ID) {
            Swatch(
                name = stringResource(R.string.st_colour_wallpaper),
                palette = null,
                selected = findPalette(selected) == null,
                onClick = { onSelect(DYNAMIC_PALETTE_ID) }
            )
        }
        items(palettes, key = { it.id }) { palette ->
            Swatch(palette.name, palette, palette.id == selected) { onSelect(palette.id) }
        }
        item(key = "more") {
            Surface(
                onClick = onMore,
                shape = CircleShape,
                color = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                modifier = Modifier.height(52.dp)
            ) {
                Box(Modifier.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.st_colour_more), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun Swatch(name: String, palette: AppPalette?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = com.ivor.ivormusic.util.rememberKodaHaptics()
    Surface(
        selected = selected,
        onClick = {
            haptics.confirm()
            onClick()
        },
        shape = if (selected) RoundedCornerShape(18.dp) else CircleShape,
        color = scheme.secondaryContainer,
        modifier = Modifier.size(52.dp).semantics { contentDescription = name }
    ) {
        Box(
            modifier = if (palette == null) Modifier else Modifier.drawBehind {
                drawRect(palette.seedPrimary)
                drawRect(palette.seedSecondary, Offset(0f, size.height * 0.6f), Size(size.width / 2, size.height * 0.4f))
                drawRect(
                    palette.seedTertiary, Offset(size.width / 2, size.height * 0.6f), Size(size.width / 2, size.height * 0.4f)
                )
            },
            contentAlignment = Alignment.Center
        ) {
            when {
                selected -> Box(
                    Modifier.size(26.dp).clip(CircleShape).background(scheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, null, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
                }
                palette == null -> Icon(
                    Icons.Rounded.AutoAwesome, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Shared pieces                                                       */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsBackButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onBackground
        ),
        modifier = Modifier.size(44.dp)
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
    }
}

@Composable
private fun SettingsProfileCard(name: String, refreshKey: Int, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = if (selected) scheme.primary else scheme.surfaceContainerHigh,
        contentColor = if (selected) scheme.onPrimary else scheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.runtime.key(refreshKey) { ActiveProfileAvatar(Modifier.size(44.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Their Koda Cloud name, for whoever has taken one.
                val friends by com.ivor.ivormusic.cloud.CloudFriends.state.collectAsState()
                val username = friends.friends.me.username.takeIf { friends.isOpen && friends.friends.ready }
                Text(
                    text = username?.let { "@$it" } ?: stringResource(R.string.st_profile_sub),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsSearchResults(query: String, entries: List<SettingsSearchEntry>) {
    val results = searchSettings(query, entries)
    if (results.isEmpty()) {
        SettingsSearchEmptyState(query = query)
        return
    }
    // Opening a result should put the keyboard away before the page slides in.
    val focusManager = LocalFocusManager.current
    val jump = LocalSettingsJump.current
    SettingsCard {
        results.forEach { entry ->
            SettingsSearchResultRow(
                entry = entry,
                onClick = {
                    focusManager.clearFocus()
                    jump?.request(entry.title)
                    entry.action()
                }
            )
        }
    }
}

@Composable
internal fun SettingsAboutRow(onShowAbout: () -> Unit) {
    SettingsRow(
        icon = Icons.Rounded.Info,
        title = stringResource(R.string.app_name),
        subtitle = stringResource(R.string.settings_version_subtitle, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
        onClick = onShowAbout,
        showChevron = true
    )
}

/** Teaches the hold-to-explain gesture where the rows that answer it are. A tip, not a banner. */
@Composable
private fun SettingsHoldHint() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.TouchApp, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.settings_hold_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun groupTint(group: SettingsGroup): Color = when (group) {
    SettingsGroup.LOOK, SettingsGroup.MUSIC, SettingsGroup.DOWNLOADS -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.primary
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun groupShape(group: SettingsGroup) = when (group) {
    SettingsGroup.LOOK -> MaterialShapes.Cookie9Sided
    SettingsGroup.HOME -> MaterialShapes.Cookie4Sided
    SettingsGroup.MUSIC -> MaterialShapes.Clover4Leaf
    SettingsGroup.VIDEO -> MaterialShapes.Gem
    SettingsGroup.SOUND -> MaterialShapes.SoftBurst
    SettingsGroup.DOWNLOADS -> MaterialShapes.Arch
    SettingsGroup.ACCOUNT -> MaterialShapes.Sunny
    SettingsGroup.APP -> MaterialShapes.Cookie12Sided
}.toShape()
