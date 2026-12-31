package com.ivor.ivormusic.data

import android.content.Context
import android.content.SharedPreferences
import com.ivor.ivormusic.ui.theme.ThemeMode
import com.ivor.ivormusic.ui.theme.PaletteStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Stable destinations in Video mode's bottom navigation. Persist [storageId], never the ordinal. */
enum class VideoHomeDestination(val tabId: Int, val storageId: String) {
    HOME(0, "home"),
    SEARCH(1, "search"),
    SUBSCRIPTIONS(2, "subscriptions"),
    LIBRARY(3, "library");

    companion object {
        val defaultOrder: List<VideoHomeDestination> = entries.toList()

        fun fromStorageId(value: String): VideoHomeDestination? =
            entries.firstOrNull { it.storageId == value }
    }
}

/** One atomic snapshot so navigation never observes a new order with an old visibility set. */
data class VideoHomeConfiguration(
    val recommendationsEnabled: Boolean = true,
    val destinationOrder: List<VideoHomeDestination> = VideoHomeDestination.defaultOrder,
    val visibleDestinations: Set<VideoHomeDestination> = VideoHomeDestination.entries.toSet(),
) {
    val orderedVisibleDestinations: List<VideoHomeDestination>
        get() = destinationOrder.filter { it in visibleDestinations }
}

/**
 * Manages app preferences (theme, local songs toggle, etc.).
 */
class ThemePreferences(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    private val _lyricsConfiguration = MutableStateFlow(readLyricsConfiguration())
    val lyricsConfiguration: StateFlow<LyricsConfiguration> = _lyricsConfiguration.asStateFlow()

    fun readLyricsConfiguration(): LyricsConfiguration = LyricsConfiguration(
        providerOrder = prefs.getString(KEY_LYRICS_PROVIDER_ORDER, null)?.split(",")
            ?: LyricsConfiguration.DEFAULT_ORDER,
        disabledProviders = prefs.getStringSet(KEY_LYRICS_DISABLED_PROVIDERS, emptySet()).orEmpty().toSet(),
        remoteEnabled = prefs.getBoolean(KEY_LYRICS_REMOTE_ENABLED, true),
        preferSynced = prefs.getBoolean(KEY_LYRICS_PREFER_SYNCED, true),
        allowPlainText = prefs.getBoolean(KEY_LYRICS_ALLOW_PLAIN_TEXT, true)
    ).normalized()

    fun setLyricsConfiguration(value: LyricsConfiguration) {
        val normalized = value.normalized()
        prefs.edit()
            .putString(KEY_LYRICS_PROVIDER_ORDER, normalized.providerOrder.joinToString(","))
            .putStringSet(KEY_LYRICS_DISABLED_PROVIDERS, normalized.disabledProviders)
            .putBoolean(KEY_LYRICS_REMOTE_ENABLED, normalized.remoteEnabled)
            .putBoolean(KEY_LYRICS_PREFER_SYNCED, normalized.preferSynced)
            .putBoolean(KEY_LYRICS_ALLOW_PLAIN_TEXT, normalized.allowPlainText)
            .apply()
        _lyricsConfiguration.value = normalized
    }

    private val _themeMode = MutableStateFlow(getThemeModePreference())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _amoledTheme = MutableStateFlow(getAmoledThemePreference())
    val amoledTheme: StateFlow<Boolean> = _amoledTheme.asStateFlow()

    private val _colorPalette = MutableStateFlow(getColorPalettePreference())
    val colorPalette: StateFlow<String> = _colorPalette.asStateFlow()

    private val _paletteStyle = MutableStateFlow(getPaletteStylePreference())
    val paletteStyle: StateFlow<PaletteStyle> = _paletteStyle.asStateFlow()

    private val _appIcon = MutableStateFlow(getAppIconPreference())
    val appIcon: StateFlow<String> = _appIcon.asStateFlow()

    private val _loadLocalSongs = MutableStateFlow(getLoadLocalSongsPreference())
    val loadLocalSongs: StateFlow<Boolean> = _loadLocalSongs.asStateFlow()
    
    private val _ambientBackground = MutableStateFlow(getAmbientBackgroundPreference())
    val ambientBackground: StateFlow<Boolean> = _ambientBackground.asStateFlow()

    private val _motionArtwork = MutableStateFlow(getMotionArtworkPreference())
    val motionArtwork: StateFlow<Boolean> = _motionArtwork.asStateFlow()
    private val _motionArtworkWifiOnly = MutableStateFlow(getMotionArtworkWifiOnlyPreference())
    val motionArtworkWifiOnly: StateFlow<Boolean> = _motionArtworkWifiOnly.asStateFlow()
    /** Animated `cover.webp` files kept beside the songs. */
    private val _localMotionCovers = MutableStateFlow(prefs.getBoolean(KEY_LOCAL_MOTION_COVERS, false))
    val localMotionCovers: StateFlow<Boolean> = _localMotionCovers.asStateFlow()
    private val _motionArtworkQuality = MutableStateFlow(getMotionArtworkQualityPreference())
    val motionArtworkQuality: StateFlow<MotionArtworkQuality> = _motionArtworkQuality.asStateFlow()
    private val _waveformSeekBar = MutableStateFlow(getWaveformSeekBarPreference())
    val waveformSeekBar: StateFlow<Boolean> = _waveformSeekBar.asStateFlow()

    private val _playerArtworkColors = MutableStateFlow(getPlayerArtworkColorsPreference())
    val playerArtworkColors: StateFlow<Boolean> = _playerArtworkColors.asStateFlow()

    private val _artworkColorsWholeApp = MutableStateFlow(getArtworkColorsWholeAppPreference())
    val artworkColorsWholeApp: StateFlow<Boolean> = _artworkColorsWholeApp.asStateFlow()

    private val _miniPlayerProgress = MutableStateFlow(getMiniPlayerProgressPreference())
    val miniPlayerProgress: StateFlow<MiniPlayerProgress> = _miniPlayerProgress.asStateFlow()

    private val _videoGestures = MutableStateFlow(readVideoGestures())
    val videoGestures: StateFlow<VideoGestureCustomization> = _videoGestures.asStateFlow()

    private val _videoShaders = MutableStateFlow(readVideoShaders())
    val videoShaders: StateFlow<VideoShaderCustomization> = _videoShaders.asStateFlow()

    private val _videoFeed = MutableStateFlow(readVideoFeed())
    val videoFeed: StateFlow<VideoFeedCustomization> = _videoFeed.asStateFlow()

    private val _homeNavigation = MutableStateFlow(readHomeNavigation())
    val homeNavigation: StateFlow<HomeNavigationCustomization> = _homeNavigation.asStateFlow()

    private val _miniPlayerCustomization = MutableStateFlow(readMiniPlayerCustomization())
    val miniPlayerCustomization: StateFlow<MiniPlayerCustomization> =
        _miniPlayerCustomization.asStateFlow()

    /**
     * A double tap on the left or right of the music player's cover jumps back
     * or forward ten seconds (#381). On by default; off gives a single tap on
     * the cover its answer at once, without waiting to see if a second follows.
     */
    private val _coverDoubleTapSeek = MutableStateFlow(prefs.getBoolean(KEY_COVER_DOUBLE_TAP_SEEK, true))
    val coverDoubleTapSeek: StateFlow<Boolean> = _coverDoubleTapSeek.asStateFlow()

    fun setCoverDoubleTapSeek(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_COVER_DOUBLE_TAP_SEEK, enabled).apply()
        _coverDoubleTapSeek.value = enabled
    }

    /**
     * The Editorial player keeps Previous, Play and Next on one row however
     * much room it has. Off (the default), it uses its original two-row
     * layout, with Previous beside the progress line, and moves to one row
     * only where the screen is wide enough for that to look right.
     */
    private val _editorialOneRow = MutableStateFlow(prefs.getBoolean(KEY_EDITORIAL_ONE_ROW, false))
    val editorialOneRow: StateFlow<Boolean> = _editorialOneRow.asStateFlow()

    fun setEditorialOneRow(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EDITORIAL_ONE_ROW, enabled).apply()
        _editorialOneRow.value = enabled
    }
    
    /** Whether Koda has videos at all. Off, nothing in Settings mentions them but the switch itself. */
    private val _videosEnabled = MutableStateFlow(areVideosEnabled(context))
    val videosEnabled: StateFlow<Boolean> = _videosEnabled.asStateFlow()

    private val _videoMode = MutableStateFlow(getVideoModePreference())
    val videoMode: StateFlow<Boolean> = _videoMode.asStateFlow()

    private val _homeModeToggleEnabled = MutableStateFlow(getHomeModeToggleEnabledPreference())
    val homeModeToggleEnabled: StateFlow<Boolean> = _homeModeToggleEnabled.asStateFlow()

    private val _videoHomeConfiguration = MutableStateFlow(getVideoHomeConfiguration())
    val videoHomeConfiguration: StateFlow<VideoHomeConfiguration> =
        _videoHomeConfiguration.asStateFlow()

    private val _playerStyle = MutableStateFlow(getPlayerStylePreference())
    val playerStyle: StateFlow<PlayerStyle> = _playerStyle.asStateFlow()
    
    private val _saveVideoHistory = MutableStateFlow(getSaveVideoHistoryPreference())
    val saveVideoHistory: StateFlow<Boolean> = _saveVideoHistory.asStateFlow()

    private val _saveMusicHistory = MutableStateFlow(getSaveMusicHistoryPreference())
    val saveMusicHistory: StateFlow<Boolean> = _saveMusicHistory.asStateFlow()

    private val _youTubeSyncThresholdSeconds = MutableStateFlow(getYouTubeSyncThresholdSeconds())
    val youTubeSyncThresholdSeconds: StateFlow<Int> = _youTubeSyncThresholdSeconds.asStateFlow()

    private val _liveDownloadUpdates = MutableStateFlow(getLiveDownloadUpdatesPreference())
    val liveDownloadUpdates: StateFlow<Boolean> = _liveDownloadUpdates.asStateFlow()

    private val _livePlaybackUpdates = MutableStateFlow(getLivePlaybackUpdatesPreference())
    val livePlaybackUpdates: StateFlow<Boolean> = _livePlaybackUpdates.asStateFlow()

    private val _timedCommentsEnabled = MutableStateFlow(getTimedCommentsEnabledPreference())
    val timedCommentsEnabled: StateFlow<Boolean> = _timedCommentsEnabled.asStateFlow()

    private val _returnDislike = MutableStateFlow(prefs.getBoolean(KEY_RETURN_DISLIKE, false))
    val returnDislike: StateFlow<Boolean> = _returnDislike.asStateFlow()

    private val _shortsEnabled = MutableStateFlow(getShortsEnabledPreference())
    val shortsEnabled: StateFlow<Boolean> = _shortsEnabled.asStateFlow()

    /** Whether Shorts are removed from every surface; see [isShortsHardBlocked]. */
    private val _shortsHardBlock = MutableStateFlow(prefs.getBoolean(KEY_SHORTS_HARD_BLOCK, false))
    val shortsHardBlock: StateFlow<Boolean> = _shortsHardBlock.asStateFlow()

    /** The chosen content region's ISO code, or "" to follow the device. */
    private val _contentRegion = MutableStateFlow(prefs.getString(KEY_CONTENT_REGION, "").orEmpty())
    val contentRegion: StateFlow<String> = _contentRegion.asStateFlow()

    private val _shortsHiddenActions = MutableStateFlow(getShortsHiddenActionsPreference())
    val shortsHiddenActions: StateFlow<Set<String>> = _shortsHiddenActions.asStateFlow()

    private val _videoQualityWifi = MutableStateFlow(getVideoQualityWifiPreference())
    val videoQualityWifi: StateFlow<String> = _videoQualityWifi.asStateFlow()

    private val _videoQualityMobile = MutableStateFlow(getVideoQualityMobilePreference())
    val videoQualityMobile: StateFlow<String> = _videoQualityMobile.asStateFlow()

    private val _preferHdr = MutableStateFlow(getPreferHdrPreference())
    val preferHdr: StateFlow<Boolean> = _preferHdr.asStateFlow()

    private val _frameInterpolation = MutableStateFlow(isFrameInterpolationEnabled())
    val frameInterpolation: StateFlow<Boolean> = _frameInterpolation.asStateFlow()

    private val _frameInterpolationPlayerOn = MutableStateFlow(isFrameInterpolationPlayerOn())
    val frameInterpolationPlayerOn: StateFlow<Boolean> = _frameInterpolationPlayerOn.asStateFlow()

    private val _frameInterpolationMaxFps = MutableStateFlow(getFrameInterpolationMaxFps())
    val frameInterpolationMaxFps: StateFlow<Int> = _frameInterpolationMaxFps.asStateFlow()

    private val _captionTextSize = MutableStateFlow(getCaptionTextSizePreference())
    val captionTextSize: StateFlow<Float> = _captionTextSize.asStateFlow()

    private val _captionTextColor = MutableStateFlow(getCaptionTextColorPreference())
    val captionTextColor: StateFlow<CaptionTextColor> = _captionTextColor.asStateFlow()

    private val _captionBackground = MutableStateFlow(getCaptionBackgroundPreference())
    val captionBackground: StateFlow<CaptionBackground> = _captionBackground.asStateFlow()

    // Captions on/off and the chosen language ride the same persistence as the
    // style above, so a user who watches everything subtitled does not have to
    // tap CC again on every video.
    private val _captionsEnabled = MutableStateFlow(prefs.getBoolean(KEY_CAPTIONS_ENABLED, false))
    val captionsEnabled: StateFlow<Boolean> = _captionsEnabled.asStateFlow()


    private val _musicQualityWifi = MutableStateFlow(getMusicQualityWifiPreference())
    val musicQualityWifi: StateFlow<String> = _musicQualityWifi.asStateFlow()

    private val _musicQualityMobile = MutableStateFlow(getMusicQualityMobilePreference())
    val musicQualityMobile: StateFlow<String> = _musicQualityMobile.asStateFlow()

    private val _spotlightHome = MutableStateFlow(getSpotlightHomePreference())
    val spotlightHome: StateFlow<Boolean> = _spotlightHome.asStateFlow()

    private val _uiScale = MutableStateFlow(getUiScalePreference())
    val uiScale: StateFlow<Float> = _uiScale.asStateFlow()

    private val _sponsorBlockEnabled = MutableStateFlow(getSponsorBlockEnabledPreference())
    val sponsorBlockEnabled: StateFlow<Boolean> = _sponsorBlockEnabled.asStateFlow()

    private val _sponsorBlockActions = MutableStateFlow(getSponsorBlockActionsPreference())
    val sponsorBlockActions: StateFlow<Map<SponsorCategory, SegmentAction>> =
        _sponsorBlockActions.asStateFlow()

    private val _sponsorBlockShowOnSeekBar =
        MutableStateFlow(getSponsorBlockShowOnSeekBarPreference())
    val sponsorBlockShowOnSeekBar: StateFlow<Boolean> =
        _sponsorBlockShowOnSeekBar.asStateFlow()

    private val _sponsorBlockNotice = MutableStateFlow(getSponsorBlockNoticePreference())
    val sponsorBlockNotice: StateFlow<Boolean> = _sponsorBlockNotice.asStateFlow()

    private val _sponsorBlockMinDurationMs =
        MutableStateFlow(getSponsorBlockMinDurationPreference())
    val sponsorBlockMinDurationMs: StateFlow<Long> = _sponsorBlockMinDurationMs.asStateFlow()

    private val _nonExpressiveNavigationBar =
        MutableStateFlow(getNonExpressiveNavigationBarPreference())
    val nonExpressiveNavigationBar: StateFlow<Boolean> =
        _nonExpressiveNavigationBar.asStateFlow()

    private val _rotateWithDevice = MutableStateFlow(getRotateWithDevicePreference())
    val rotateWithDevice: StateFlow<Boolean> = _rotateWithDevice.asStateFlow()

    /**
     * Whether pages may draw beside the camera cutout when the window is on
     * its side. Off keeps them clear of it; see MainActivity, where turning it
     * on takes the cutout out of the insets every page pads for.
     */
    private val _drawBesideCutout = MutableStateFlow(prefs.getBoolean(KEY_DRAW_BESIDE_CUTOUT, false))
    val drawBesideCutout: StateFlow<Boolean> = _drawBesideCutout.asStateFlow()

    fun setDrawBesideCutout(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DRAW_BESIDE_CUTOUT, enabled).apply()
        _drawBesideCutout.value = enabled
    }

    private val _subscriptionSource = MutableStateFlow(getSubscriptionSourcePreference())
    val subscriptionSource: StateFlow<String> = _subscriptionSource.asStateFlow()

    private val _subscribeTarget = MutableStateFlow(getSubscribeTargetPreference())
    val subscribeTarget: StateFlow<String> = _subscribeTarget.asStateFlow()

    private val _subscriptionRefresh = MutableStateFlow(prefs.getInt(KEY_SUBS_REFRESH_MINUTES, SUBS_REFRESH_ON_OPEN))
    val subscriptionRefresh: StateFlow<Int> = _subscriptionRefresh.asStateFlow()

    private val _fastSubscriptionFeed = MutableStateFlow(getFastSubscriptionFeedPreference())
    val fastSubscriptionFeed: StateFlow<Boolean> = _fastSubscriptionFeed.asStateFlow()
    
    private val _excludedFolders = MutableStateFlow(getExcludedFoldersPreference())
    val excludedFolders: StateFlow<Set<String>> = _excludedFolders.asStateFlow()
    
    // Cache Settings
    private val _cacheEnabled = MutableStateFlow(getCacheEnabledPreference())
    val cacheEnabled: StateFlow<Boolean> = _cacheEnabled.asStateFlow()

    private val _videoCacheEnabled = MutableStateFlow(getVideoCacheEnabledPreference())
    val videoCacheEnabled: StateFlow<Boolean> = _videoCacheEnabled.asStateFlow()

    private val _shortsCacheEnabled = MutableStateFlow(getShortsCacheEnabledPreference())
    val shortsCacheEnabled: StateFlow<Boolean> = _shortsCacheEnabled.asStateFlow()

    // Off by default: a Short loops until it is swiped, the way it always has.
    private val _shortsAutoAdvance = MutableStateFlow(prefs.getBoolean(KEY_SHORTS_AUTO_ADVANCE, false))
    val shortsAutoAdvance: StateFlow<Boolean> = _shortsAutoAdvance.asStateFlow()

    private val _playbackPreloadEnabled = MutableStateFlow(getPlaybackPreloadEnabledPreference())
    val playbackPreloadEnabled: StateFlow<Boolean> = _playbackPreloadEnabled.asStateFlow()
    
    private val _maxCacheSizeMb = MutableStateFlow(getMaxCacheSizeMbPreference())
    val maxCacheSizeMb: StateFlow<Long> = _maxCacheSizeMb.asStateFlow()
    
    private val _stopWhenCleared = MutableStateFlow(prefs.getBoolean(KEY_STOP_WHEN_CLEARED, false))
    val stopWhenCleared: StateFlow<Boolean> = _stopWhenCleared.asStateFlow()

    /** What the player's menu holds and in what order; the menu and its editor each hold an instance. */
    private val _playerMenu = MutableStateFlow(readPlayerMenu())
    val playerMenu: StateFlow<PlayerMenuCustomization> = _playerMenu.asStateFlow()

    // Pitch: a control offered in the player's menu only when this is on.
    private val _pitchControlEnabled = MutableStateFlow(prefs.getBoolean(KEY_PITCH_CONTROL, false))
    val pitchControlEnabled: StateFlow<Boolean> = _pitchControlEnabled.asStateFlow()

    // Queue Settings
    private val _autoLoadQueue = MutableStateFlow(getAutoLoadQueuePreference())
    private val _queueSkipRecent = MutableStateFlow(prefs.getBoolean(KEY_QUEUE_SKIP_RECENT, false))
    /** Radio and auto-queue leave out songs heard in the last day. Off by default. */
    val queueSkipRecent: StateFlow<Boolean> = _queueSkipRecent.asStateFlow()
    val autoLoadQueue: StateFlow<Boolean> = _autoLoadQueue.asStateFlow()

    // Crossfade Settings
    private val _crossfadeEnabled = MutableStateFlow(getCrossfadeEnabledPreference())
    val crossfadeEnabled: StateFlow<Boolean> = _crossfadeEnabled.asStateFlow()

    private val _crossfadeAuto = MutableStateFlow(getCrossfadeAutoPreference())
    val crossfadeAuto: StateFlow<Boolean> = _crossfadeAuto.asStateFlow()
    
    private val _crossfadeDurationMs = MutableStateFlow(getCrossfadeDurationPreference())
    val crossfadeDurationMs: StateFlow<Int> = _crossfadeDurationMs.asStateFlow()

    private val _normalizeVolume = MutableStateFlow(getNormalizeVolumePreference())
    val normalizeVolume: StateFlow<Boolean> = _normalizeVolume.asStateFlow()

    private val _discordPresence = MutableStateFlow(getDiscordPresencePreference())
    val discordPresence: StateFlow<Boolean> = _discordPresence.asStateFlow()

    private val _rememberVideoBrightness =
        MutableStateFlow(getRememberVideoBrightness())
    val rememberVideoBrightness: StateFlow<Boolean> = _rememberVideoBrightness.asStateFlow()

    private val _pipButtons = MutableStateFlow(getPipButtons())
    /** [PIP_BUTTONS_VIDEOS] or [PIP_BUTTONS_SEEK]: what flanks play/pause in PiP. */
    val pipButtons: StateFlow<String> = _pipButtons.asStateFlow()

    private val _hapticsLevel = MutableStateFlow(getHapticsLevelPreference())
    val hapticsLevel: StateFlow<String> = _hapticsLevel.asStateFlow()

    private val _uploadNotificationsEnabled =
        MutableStateFlow(getUploadNotificationsEnabledPreference())
    val uploadNotificationsEnabled: StateFlow<Boolean> = _uploadNotificationsEnabled.asStateFlow()

    private val _oemFixEnabled = MutableStateFlow(getOemFixEnabledPreference())
    val oemFixEnabled: StateFlow<Boolean> = _oemFixEnabled.asStateFlow()

    private val _manualScanEnabled = MutableStateFlow(getManualScanEnabledPreference())
    val manualScanEnabled: StateFlow<Boolean> = _manualScanEnabled.asStateFlow()

    private val _privateDownloadsEnabled =
        MutableStateFlow(getPrivateDownloadsEnabledPreference())
    val privateDownloadsEnabled: StateFlow<Boolean> =
        _privateDownloadsEnabled.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow(getOnboardingCompletedPreference())
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    private val _localOnlyMode = MutableStateFlow(getLocalOnlyModePreference())
    val localOnlyMode: StateFlow<Boolean> = _localOnlyMode.asStateFlow()

    private val _timeLimitEnabled = MutableStateFlow(getTimeLimitEnabledPreference())
    val timeLimitEnabled: StateFlow<Boolean> = _timeLimitEnabled.asStateFlow()

    private val _timeLimitBudgets = MutableStateFlow(getTimeLimitBudgetsPreference())
    val timeLimitBudgets: StateFlow<Set<String>> = _timeLimitBudgets.asStateFlow()

    private val _librarySortOption = MutableStateFlow(getLibrarySortOptionPreference())
    val librarySortOption: StateFlow<String> = _librarySortOption.asStateFlow()

    private val _libraryTab = MutableStateFlow(getLibraryTabPreference())
    val libraryTab: StateFlow<String> = _libraryTab.asStateFlow()

    // The Artists and Albums tabs' own sort orders, LibraryGroupSort names.
    private val _libraryArtistSort = MutableStateFlow(prefs.getString(KEY_LIBRARY_ARTIST_SORT, null))
    val libraryArtistSort: StateFlow<String?> = _libraryArtistSort.asStateFlow()
    private val _libraryAlbumSort = MutableStateFlow(prefs.getString(KEY_LIBRARY_ALBUM_SORT, null))
    val libraryAlbumSort: StateFlow<String?> = _libraryAlbumSort.asStateFlow()
    // The Genres tab's, a LibraryGroupSort name like the two above.
    private val _libraryGenreSort = MutableStateFlow(prefs.getString(KEY_LIBRARY_GENRE_SORT, null))
    val libraryGenreSort: StateFlow<String?> = _libraryGenreSort.asStateFlow()
    // The Playlists tab's, a LibraryPlaylistSort name.
    private val _libraryPlaylistSort = MutableStateFlow(prefs.getString(KEY_LIBRARY_PLAYLIST_SORT, null))
    val libraryPlaylistSort: StateFlow<String?> = _libraryPlaylistSort.asStateFlow()
    // Playlist ids in the listener's own order, for the Custom sort. Ids that
    // are not listed right now stay in it: another profile's account playlists
    // come back to their places when that profile does.
    private val _libraryPlaylistOrder = MutableStateFlow(readLibraryPlaylistOrder())
    val libraryPlaylistOrder: StateFlow<List<String>> = _libraryPlaylistOrder.asStateFlow()
    // Favourite playlists, newest favourite first: they lead the Playlists tab
    // whatever its sort. Device-wide like the order above, and kept for ids not
    // listed right now for the same reason.
    private val _favoritePlaylists = MutableStateFlow(readFavoritePlaylists())
    val favoritePlaylists: StateFlow<List<String>> = _favoritePlaylists.asStateFlow()

    // The Subscriptions feed's own controls. Persisted for the reason the
    // Library sort is: they were held in composition state, and the tab lives
    // inside Home's AnimatedContent, so leaving the tab disposed the state and
    // the feed came back on "Any time" every time. A filter that forgets is
    // worse than no filter, because the user has to re-check it constantly.
    private val _subscriptionFeedPeriod = MutableStateFlow(getSubscriptionFeedPeriodPreference())
    val subscriptionFeedPeriod: StateFlow<String> = _subscriptionFeedPeriod.asStateFlow()

    private val _subscriptionFeedOrder = MutableStateFlow(getSubscriptionFeedOrderPreference())
    val subscriptionFeedOrder: StateFlow<String> = _subscriptionFeedOrder.asStateFlow()

    private val _hideWatchedInFeed = MutableStateFlow(getHideWatchedInFeedPreference())
    val hideWatchedInFeed: StateFlow<Boolean> = _hideWatchedInFeed.asStateFlow()

    // Standby: whether Koda offers it when the phone is set down charging, and
    // whether it dims itself when left alone.
    private val _standbySuggest = MutableStateFlow(getStandbySuggestPreference())
    val standbySuggest: StateFlow<Boolean> = _standbySuggest.asStateFlow()

    private val _standbyDim = MutableStateFlow(getStandbyDimPreference())
    val standbyDim: StateFlow<Boolean> = _standbyDim.asStateFlow()

    // Festive snow on Home from December 1 to January 6 (FestiveSeason), and
    // whether it drifts the way the phone leans. Both on unless turned off.
    private val _festiveSnow = MutableStateFlow(getFestiveSnowPreference())
    val festiveSnow: StateFlow<Boolean> = _festiveSnow.asStateFlow()

    private val _festiveSnowTilt = MutableStateFlow(getFestiveSnowTiltPreference())
    val festiveSnowTilt: StateFlow<Boolean> = _festiveSnowTilt.asStateFlow()

    // Lyrics are set from the start edge by default, as most music apps set
    // them; centred is the choice. Stored as "centred" so the default is false.
    private val _lyricsCentered = MutableStateFlow(getLyricsCenteredPreference())
    val lyricsCentered: StateFlow<Boolean> = _lyricsCentered.asStateFlow()
    private val _lyricsRomanized = MutableStateFlow(getLyricsRomanizedPreference())
    val lyricsRomanized: StateFlow<Boolean> = _lyricsRomanized.asStateFlow()
    private val _lyricsLook = MutableStateFlow(readLyricsLook())
    /** How synced lyrics look and move; see [LyricsCustomization]. */
    val lyricsLook: StateFlow<LyricsCustomization> = _lyricsLook.asStateFlow()

    // Two ways the app suggests things you did not ask for. Stated as what is
    // shown rather than what is hidden, so the switch position and the sentence
    // agree - a toggle called "Hide X" that is on when X is visible is the
    // reliable way to make somebody flip it twice.
    private val _showRecentSearches = MutableStateFlow(getShowRecentSearchesPreference())
    val showRecentSearches: StateFlow<Boolean> = _showRecentSearches.asStateFlow()

    private val _showRelatedVideos = MutableStateFlow(getShowRelatedVideosPreference())
    val showRelatedVideos: StateFlow<Boolean> = _showRelatedVideos.asStateFlow()

    private val _inlinePreviews = MutableStateFlow(getInlinePreviewsPreference())
    val inlinePreviews: StateFlow<Boolean> = _inlinePreviews.asStateFlow()

    private val _videoListLayout = MutableStateFlow(getVideoListLayoutPreference())
    val videoListLayout: StateFlow<String> = _videoListLayout.asStateFlow()

    private val _compactVideoHome = MutableStateFlow(getCompactVideoHomePreference())
    val compactVideoHome: StateFlow<Boolean> = _compactVideoHome.asStateFlow()

    // Swipe actions on playlist song rows. Each direction names its own
    // action so a right swipe can play while a left swipe removes - or
    // either can be off. "remove" only arms where the playlist is editable.
    private val _playlistSwipeEnabled = MutableStateFlow(getPlaylistSwipeEnabledPreference())
    val playlistSwipeEnabled: StateFlow<Boolean> = _playlistSwipeEnabled.asStateFlow()

    private val _playlistSwipeStartAction = MutableStateFlow(getPlaylistSwipeStartActionPreference())
    val playlistSwipeStartAction: StateFlow<String> = _playlistSwipeStartAction.asStateFlow()

    private val _playlistSwipeEndAction = MutableStateFlow(getPlaylistSwipeEndActionPreference())
    val playlistSwipeEndAction: StateFlow<String> = _playlistSwipeEndAction.asStateFlow()

    // Every screen/service news up its own ThemePreferences (no DI), so a setter
    // called on one instance must still reach the flows of every other instance.
    // All instances share the same process-wide SharedPreferences object, so a
    // change listener gives us that propagation. Must be a field: SharedPreferences
    // only holds listeners weakly and would otherwise garbage-collect it. R8 sees
    // a field nothing reads, so proguard-rules.pro keeps it.
    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_LYRICS_PROVIDER_ORDER, KEY_LYRICS_DISABLED_PROVIDERS, KEY_LYRICS_REMOTE_ENABLED, KEY_LYRICS_PREFER_SYNCED, KEY_LYRICS_ALLOW_PLAIN_TEXT ->
                _lyricsConfiguration.value = readLyricsConfiguration()
            KEY_THEME_MODE -> _themeMode.value = getThemeModePreference()
            KEY_AMOLED_THEME -> _amoledTheme.value = getAmoledThemePreference()
            KEY_COLOR_PALETTE -> _colorPalette.value = getColorPalettePreference()
            KEY_APP_ICON -> _appIcon.value = getAppIconPreference()
            KEY_PALETTE_STYLE -> _paletteStyle.value = getPaletteStylePreference()
            KEY_LOAD_LOCAL_SONGS -> _loadLocalSongs.value = getLoadLocalSongsPreference()
            KEY_AMBIENT_BACKGROUND -> _ambientBackground.value = getAmbientBackgroundPreference()
            KEY_MOTION_ARTWORK -> _motionArtwork.value = getMotionArtworkPreference()
            KEY_LOCAL_MOTION_COVERS -> _localMotionCovers.value = prefs.getBoolean(KEY_LOCAL_MOTION_COVERS, false)
            KEY_MOTION_ARTWORK_WIFI_ONLY -> _motionArtworkWifiOnly.value = getMotionArtworkWifiOnlyPreference()
            KEY_MOTION_ARTWORK_QUALITY -> _motionArtworkQuality.value = getMotionArtworkQualityPreference()
            KEY_WAVEFORM_SEEK_BAR -> _waveformSeekBar.value = getWaveformSeekBarPreference()
            KEY_PLAYER_ARTWORK_COLORS -> _playerArtworkColors.value = getPlayerArtworkColorsPreference()
            KEY_ARTWORK_COLORS_WHOLE_APP ->
                _artworkColorsWholeApp.value = getArtworkColorsWholeAppPreference()
            KEY_MINI_PLAYER_PROGRESS -> _miniPlayerProgress.value = getMiniPlayerProgressPreference()
            KEY_COVER_DOUBLE_TAP_SEEK ->
                _coverDoubleTapSeek.value = prefs.getBoolean(KEY_COVER_DOUBLE_TAP_SEEK, true)
            KEY_EDITORIAL_ONE_ROW ->
                _editorialOneRow.value = prefs.getBoolean(KEY_EDITORIAL_ONE_ROW, false)
            KEY_MINI_PLAYER_BUTTONS, KEY_MINI_PLAYER_COVER_TAP, KEY_MINI_PLAYER_COVER_MOTION,
            KEY_MINI_PLAYER_SWIPE_SKIP, KEY_MINI_PLAYER_SWIPE_DISMISS, KEY_MINI_PLAYER_SHRINK,
            KEY_MINI_PLAYER_COLOR, KEY_MINI_PLAYER_SECOND_LINE, KEY_MINI_PLAYER_LONG_PRESS ->
                _miniPlayerCustomization.value = readMiniPlayerCustomization()
            KEY_VIDEO_HOLD_SPEED, KEY_VIDEO_BRIGHTNESS_SWIPE, KEY_VIDEO_VOLUME_SWIPE,
            KEY_VIDEO_HOLD_SPEED_RATE, KEY_VIDEO_CONTROLS_HIDE_SECONDS,
            KEY_VIDEO_CENTRE_BUTTONS, KEY_VIDEO_SKIP_SECONDS, KEY_VIDEO_TIME_DISPLAY,
            KEY_VIDEO_DOUBLE_TAP_PAUSE,
            KEY_VIDEO_SHOW_CAPTIONS, KEY_VIDEO_SHOW_FULLSCREEN, KEY_VIDEO_SHOW_SCREEN_LOCK,
            KEY_VIDEO_SHOW_PIP_BUTTON, KEY_VIDEO_SHOW_SPEED_SHORTCUT, KEY_VIDEO_SKIP_SILENCE ->
                _videoGestures.value = readVideoGestures()
            KEY_VIDEO_SHADERS_ENABLED, KEY_VIDEO_SHADER_PRESET, KEY_VIDEO_SHADERS_SHARPNESS,
            KEY_VIDEO_SHADERS_CONTRAST, KEY_VIDEO_SHADERS_BRIGHTNESS,
            KEY_VIDEO_SHADERS_SATURATION, KEY_VIDEO_SHADERS_HIGHLIGHTS,
            KEY_VIDEO_SHADERS_CUSTOM_CODE, KEY_VIDEO_SHADER_CUSTOM_LIST,
            KEY_VIDEO_SHADER_LAYERS, KEY_VIDEO_SHADER_SAVED_LOOKS ->
                _videoShaders.value = readVideoShaders()
            KEY_VIDEO_FEED_POSTS, KEY_VIDEO_FEED_LIVE, KEY_VIDEO_FEED_HIDE_WATCHED_HOME,
            KEY_VIDEO_FEED_EXPLORE, KEY_VIDEO_FEED_HIDE_RESTRICTED,
            KEY_VIDEO_FEED_PEOPLE, KEY_VIDEO_FEED_TIME, KEY_VIDEO_FEED_ELSEWHERE ->
                _videoFeed.value = readVideoFeed()
            KEY_START_TAB, KEY_START_MODE, KEY_NAV_TAB_LABELS, KEY_NAV_BAR_HIDES_ON_SCROLL, KEY_LIQUID_NAVIGATION,
            KEY_HOME_GREETING, KEY_HOME_ALWAYS_DOWNLOADS, KEY_SEARCH_OPENS_KEYBOARD,
            KEY_HOME_HIDDEN_SECTIONS, KEY_LIBRARY_HIDDEN_TABS, KEY_HOME_MIX_NAMES ->
                _homeNavigation.value = readHomeNavigation()
            KEY_VIDEOS_ENABLED -> _videosEnabled.value = areVideosEnabled(appContext)
            KEY_VIDEO_MODE -> _videoMode.value = getVideoModePreference()
            KEY_HOME_MODE_TOGGLE_ENABLED -> _homeModeToggleEnabled.value = getHomeModeToggleEnabledPreference()
            KEY_VIDEO_RECOMMENDATIONS_ENABLED,
            KEY_VIDEO_HOME_DESTINATION_ORDER,
            KEY_VIDEO_HOME_VISIBLE_DESTINATIONS ->
                _videoHomeConfiguration.value = getVideoHomeConfiguration()
            KEY_PLAYER_STYLE -> _playerStyle.value = getPlayerStylePreference()
            KEY_SAVE_VIDEO_HISTORY -> _saveVideoHistory.value = getSaveVideoHistoryPreference()
            KEY_SAVE_MUSIC_HISTORY -> _saveMusicHistory.value = getSaveMusicHistoryPreference()
            KEY_YOUTUBE_SYNC_THRESHOLD -> _youTubeSyncThresholdSeconds.value = getYouTubeSyncThresholdSeconds()
            KEY_LIVE_DOWNLOAD_UPDATES -> _liveDownloadUpdates.value = getLiveDownloadUpdatesPreference()
            KEY_LIVE_PLAYBACK_UPDATES -> _livePlaybackUpdates.value = getLivePlaybackUpdatesPreference()
            KEY_TIMED_COMMENTS_ENABLED -> _timedCommentsEnabled.value = getTimedCommentsEnabledPreference()
            KEY_SHORTS_ENABLED -> _shortsEnabled.value = getShortsEnabledPreference()
            KEY_RETURN_DISLIKE -> _returnDislike.value = prefs.getBoolean(KEY_RETURN_DISLIKE, false)
            KEY_CONTENT_REGION -> _contentRegion.value = prefs.getString(KEY_CONTENT_REGION, "").orEmpty()
            KEY_SHORTS_HARD_BLOCK -> _shortsHardBlock.value = prefs.getBoolean(KEY_SHORTS_HARD_BLOCK, false)
            KEY_SHORTS_HIDDEN_ACTIONS -> _shortsHiddenActions.value = getShortsHiddenActionsPreference()
            KEY_VIDEO_QUALITY_WIFI -> _videoQualityWifi.value = getVideoQualityWifiPreference()
            KEY_VIDEO_QUALITY_MOBILE -> _videoQualityMobile.value = getVideoQualityMobilePreference()
            KEY_PREFER_HDR -> _preferHdr.value = getPreferHdrPreference()
            KEY_FRAME_INTERPOLATION -> _frameInterpolation.value = isFrameInterpolationEnabled()
            KEY_FRAME_INTERPOLATION_PLAYER_ON -> _frameInterpolationPlayerOn.value = isFrameInterpolationPlayerOn()
            KEY_FRAME_INTERPOLATION_MAX_FPS -> _frameInterpolationMaxFps.value = getFrameInterpolationMaxFps()
            KEY_CAPTION_TEXT_SIZE -> _captionTextSize.value = getCaptionTextSizePreference()
            KEY_CAPTION_TEXT_COLOR -> _captionTextColor.value = getCaptionTextColorPreference()
            KEY_CAPTION_BACKGROUND -> _captionBackground.value = getCaptionBackgroundPreference()
            KEY_MUSIC_QUALITY_WIFI -> _musicQualityWifi.value = getMusicQualityWifiPreference()
            KEY_MUSIC_QUALITY_MOBILE -> _musicQualityMobile.value = getMusicQualityMobilePreference()
            KEY_SPOTLIGHT_HOME -> _spotlightHome.value = getSpotlightHomePreference()
            KEY_UI_SCALE -> _uiScale.value = getUiScalePreference()
            KEY_SPONSORBLOCK_ENABLED ->
                _sponsorBlockEnabled.value = getSponsorBlockEnabledPreference()
            KEY_SPONSORBLOCK_ACTIONS ->
                _sponsorBlockActions.value = getSponsorBlockActionsPreference()
            KEY_SPONSORBLOCK_SEEKBAR ->
                _sponsorBlockShowOnSeekBar.value = getSponsorBlockShowOnSeekBarPreference()
            KEY_SPONSORBLOCK_NOTICE ->
                _sponsorBlockNotice.value = getSponsorBlockNoticePreference()
            KEY_SPONSORBLOCK_MIN_DURATION ->
                _sponsorBlockMinDurationMs.value = getSponsorBlockMinDurationPreference()
            KEY_NON_EXPRESSIVE_NAVIGATION_BAR ->
                _nonExpressiveNavigationBar.value = getNonExpressiveNavigationBarPreference()
            KEY_ROTATE_WITH_DEVICE -> _rotateWithDevice.value = getRotateWithDevicePreference()
            KEY_DRAW_BESIDE_CUTOUT ->
                _drawBesideCutout.value = prefs.getBoolean(KEY_DRAW_BESIDE_CUTOUT, false)
            KEY_SUBSCRIPTION_SOURCE -> _subscriptionSource.value = getSubscriptionSourcePreference()
            KEY_SUBSCRIBE_TARGET -> _subscribeTarget.value = getSubscribeTargetPreference()
            KEY_FAST_SUBSCRIPTION_FEED -> _fastSubscriptionFeed.value = getFastSubscriptionFeedPreference()
            KEY_SUBS_REFRESH_MINUTES -> _subscriptionRefresh.value = prefs.getInt(KEY_SUBS_REFRESH_MINUTES, SUBS_REFRESH_ON_OPEN)
            KEY_EXCLUDED_FOLDERS, KEY_SCAN_KODA_MUSIC_FOLDER -> _excludedFolders.value = getExcludedFoldersPreference()
            KEY_CACHE_ENABLED -> _cacheEnabled.value = getCacheEnabledPreference()
            KEY_VIDEO_CACHE_ENABLED -> _videoCacheEnabled.value = getVideoCacheEnabledPreference()
            KEY_SHORTS_CACHE_ENABLED -> _shortsCacheEnabled.value = getShortsCacheEnabledPreference()
            KEY_SHORTS_AUTO_ADVANCE -> _shortsAutoAdvance.value = prefs.getBoolean(KEY_SHORTS_AUTO_ADVANCE, false)
            KEY_PLAYBACK_PRELOAD_ENABLED -> _playbackPreloadEnabled.value = getPlaybackPreloadEnabledPreference()
            KEY_MAX_CACHE_SIZE_MB -> _maxCacheSizeMb.value = getMaxCacheSizeMbPreference()
            KEY_AUTO_LOAD_QUEUE -> _autoLoadQueue.value = getAutoLoadQueuePreference()
            KEY_QUEUE_SKIP_RECENT -> _queueSkipRecent.value = prefs.getBoolean(KEY_QUEUE_SKIP_RECENT, false)
            KEY_STOP_WHEN_CLEARED -> _stopWhenCleared.value = prefs.getBoolean(KEY_STOP_WHEN_CLEARED, false)
            KEY_PLAYER_MENU_ORDER, KEY_PLAYER_MENU_HIDDEN -> _playerMenu.value = readPlayerMenu()
            KEY_PITCH_CONTROL -> _pitchControlEnabled.value = prefs.getBoolean(KEY_PITCH_CONTROL, false)
            KEY_CROSSFADE_ENABLED -> _crossfadeEnabled.value = getCrossfadeEnabledPreference()
            KEY_CROSSFADE_AUTO -> _crossfadeAuto.value = getCrossfadeAutoPreference()
            KEY_CROSSFADE_DURATION -> _crossfadeDurationMs.value = getCrossfadeDurationPreference()
            KEY_NORMALIZE_VOLUME -> _normalizeVolume.value = getNormalizeVolumePreference()
            KEY_DISCORD_PRESENCE -> _discordPresence.value = getDiscordPresencePreference()
            KEY_REMEMBER_VIDEO_BRIGHTNESS ->
                _rememberVideoBrightness.value = getRememberVideoBrightness()
            KEY_PIP_BUTTONS -> _pipButtons.value = getPipButtons()
            KEY_HAPTICS_LEVEL -> _hapticsLevel.value = getHapticsLevelPreference()
            KEY_UPLOAD_NOTIFICATIONS_ENABLED ->
                _uploadNotificationsEnabled.value = getUploadNotificationsEnabledPreference()
            KEY_OEM_FIX_ENABLED -> _oemFixEnabled.value = getOemFixEnabledPreference()
            KEY_MANUAL_SCAN_ENABLED -> _manualScanEnabled.value = getManualScanEnabledPreference()
            KEY_PRIVATE_DOWNLOADS ->
                _privateDownloadsEnabled.value = getPrivateDownloadsEnabledPreference()
            KEY_ONBOARDING_COMPLETED -> _onboardingCompleted.value = getOnboardingCompletedPreference()
            KEY_LOCAL_ONLY_MODE -> _localOnlyMode.value = getLocalOnlyModePreference()
            KEY_TIME_LIMIT_ENABLED -> _timeLimitEnabled.value = getTimeLimitEnabledPreference()
            KEY_TIME_LIMIT_BUDGETS -> _timeLimitBudgets.value = getTimeLimitBudgetsPreference()
            KEY_LIBRARY_SORT_OPTION -> _librarySortOption.value = getLibrarySortOptionPreference()
            KEY_LIBRARY_TAB -> _libraryTab.value = getLibraryTabPreference()
            KEY_LIBRARY_ARTIST_SORT -> _libraryArtistSort.value = prefs.getString(KEY_LIBRARY_ARTIST_SORT, null)
            KEY_LIBRARY_ALBUM_SORT -> _libraryAlbumSort.value = prefs.getString(KEY_LIBRARY_ALBUM_SORT, null)
            KEY_LIBRARY_GENRE_SORT -> _libraryGenreSort.value = prefs.getString(KEY_LIBRARY_GENRE_SORT, null)
            KEY_LIBRARY_PLAYLIST_SORT -> _libraryPlaylistSort.value = prefs.getString(KEY_LIBRARY_PLAYLIST_SORT, null)
            KEY_LIBRARY_PLAYLIST_ORDER -> _libraryPlaylistOrder.value = readLibraryPlaylistOrder()
            KEY_FAVORITE_PLAYLISTS -> _favoritePlaylists.value = readFavoritePlaylists()
            KEY_SUBSCRIPTION_FEED_PERIOD ->
                _subscriptionFeedPeriod.value = getSubscriptionFeedPeriodPreference()
            KEY_SUBSCRIPTION_FEED_ORDER ->
                _subscriptionFeedOrder.value = getSubscriptionFeedOrderPreference()
            KEY_HIDE_WATCHED_IN_FEED -> _hideWatchedInFeed.value = getHideWatchedInFeedPreference()
            KEY_STANDBY_SUGGEST -> _standbySuggest.value = getStandbySuggestPreference()
            KEY_STANDBY_DIM -> _standbyDim.value = getStandbyDimPreference()
            KEY_FESTIVE_SNOW -> _festiveSnow.value = getFestiveSnowPreference()
            KEY_FESTIVE_SNOW_TILT -> _festiveSnowTilt.value = getFestiveSnowTiltPreference()
            KEY_LYRICS_CENTERED -> _lyricsCentered.value = getLyricsCenteredPreference()
            KEY_LYRICS_ROMANIZED -> _lyricsRomanized.value = getLyricsRomanizedPreference()
            in LYRICS_LOOK_KEYS -> _lyricsLook.value = readLyricsLook()
            KEY_SHOW_RECENT_SEARCHES -> _showRecentSearches.value = getShowRecentSearchesPreference()
            KEY_SHOW_RELATED_VIDEOS -> _showRelatedVideos.value = getShowRelatedVideosPreference()
            KEY_INLINE_PREVIEWS -> _inlinePreviews.value = getInlinePreviewsPreference()
            KEY_COMPACT_VIDEO_HOME -> _compactVideoHome.value = getCompactVideoHomePreference()
            KEY_VIDEO_LIST_LAYOUT -> _videoListLayout.value = getVideoListLayoutPreference()
            KEY_PLAYLIST_SWIPE_ENABLED -> _playlistSwipeEnabled.value = getPlaylistSwipeEnabledPreference()
            KEY_PLAYLIST_SWIPE_START_ACTION -> _playlistSwipeStartAction.value = getPlaylistSwipeStartActionPreference()
            KEY_PLAYLIST_SWIPE_END_ACTION -> _playlistSwipeEndAction.value = getPlaylistSwipeEndActionPreference()
        }
    }

    init {
        migrateLoadLocalSongsDefault()
        settleVideosDefault()
        prefs.registerOnSharedPreferenceChangeListener(prefChangeListener)
    }

    /**
     * Preserve the old `load_local_songs = true` default for installs that
     * predate it becoming false.
     *
     * The Settings toggle is the *only* writer of that key - onboarding never
     * touches it - so an existing user who simply never opened that screen has
     * no stored value and has been running on the old default. Flipping the
     * default alone would empty their library on update with no explanation.
     *
     * `onboarding_completed` is the signal for "this install existed before
     * now", and it cannot be read lazily inside the getter: a fresh user who
     * finishes onboarding would then start reporting true, which is exactly
     * the behaviour this change exists to remove. So it is resolved once,
     * behind its own marker, and written down.
     */
    private fun migrateLoadLocalSongsDefault() {
        if (prefs.contains(KEY_LOAD_LOCAL_SONGS_DEFAULT_MIGRATED)) return
        val isExistingInstall = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        prefs.edit().apply {
            if (isExistingInstall && !prefs.contains(KEY_LOAD_LOCAL_SONGS)) {
                putBoolean(KEY_LOAD_LOCAL_SONGS, true)
            }
            putBoolean(KEY_LOAD_LOCAL_SONGS_DEFAULT_MIGRATED, true)
        }.apply()
    }

    /**
     * Videos are off for a new install and stay on for one that had them. Written
     * down once for the reason above: finishing onboarding must not turn them on.
     */
    private fun settleVideosDefault() {
        if (prefs.contains(KEY_VIDEOS_ENABLED)) return
        prefs.edit().putBoolean(KEY_VIDEOS_ENABLED, areVideosEnabled(appContext)).apply()
    }

    companion object {
        private const val KEY_LYRICS_PROVIDER_ORDER = "lyrics_provider_order"
        private const val KEY_LYRICS_DISABLED_PROVIDERS = "lyrics_disabled_providers"
        private const val KEY_LYRICS_REMOTE_ENABLED = "lyrics_remote_enabled"
        private const val KEY_LYRICS_PREFER_SYNCED = "lyrics_prefer_synced"
        private const val KEY_LYRICS_ALLOW_PLAIN_TEXT = "lyrics_allow_plain_text"
        internal const val PREFS_NAME = "ivor_music_theme_prefs"
        private const val KEY_THEME_MODE = "theme_mode_enum"
        private const val KEY_OLD_DARK_MODE = "dark_mode" // For migration
        private const val KEY_AMOLED_THEME = "amoled_theme"
        private const val KEY_COLOR_PALETTE = "color_palette"
        const val KEY_APP_ICON = "app_icon"
        const val DEFAULT_APP_ICON = "default"
        private const val KEY_PALETTE_STYLE = "palette_style"
        /** Default palette id: wallpaper-based dynamic color (Android 12+). */
        const val DEFAULT_COLOR_PALETTE = "dynamic"
        private const val KEY_LOAD_LOCAL_SONGS = "load_local_songs"
        /** One-shot marker for [migrateLoadLocalSongsDefault]. */
        private const val KEY_LOAD_LOCAL_SONGS_DEFAULT_MIGRATED =
            "load_local_songs_default_migrated"
        private const val KEY_AMBIENT_BACKGROUND = "ambient_background"
        private const val KEY_MOTION_ARTWORK = "motion_artwork"
        private const val KEY_LOCAL_MOTION_COVERS = "motion_artwork_local_files"
        private const val KEY_MOTION_ARTWORK_WIFI_ONLY = "motion_artwork_wifi_only"
        private const val KEY_MOTION_ARTWORK_QUALITY = "motion_artwork_quality"
        private const val KEY_WAVEFORM_SEEK_BAR = "waveform_seek_bar"
        private const val KEY_PLAYER_ARTWORK_COLORS = "player_artwork_colors"
        private const val KEY_ARTWORK_COLORS_WHOLE_APP = "artwork_colors_whole_app"
        private const val KEY_MINI_PLAYER_PROGRESS = "mini_player_progress"
        private const val KEY_VIDEO_HOLD_SPEED = "video_gesture_hold_speed"
        private const val KEY_VIDEO_BRIGHTNESS_SWIPE = "video_gesture_brightness"
        private const val KEY_VIDEO_VOLUME_SWIPE = "video_gesture_volume"
        private const val KEY_START_TAB = "start_tab"
        private const val KEY_START_MODE = "start_mode"
        private const val KEY_NAV_TAB_LABELS = "nav_tab_labels"
        private const val KEY_NAV_BAR_HIDES_ON_SCROLL = "nav_bar_hides_on_scroll"
        /**
         * Not the key it had as a beta feature ("beta_liquid_navigation"):
         * saving any Home or navigation setting wrote that one as off, so it
         * cannot say who chose off and who never saw it.
         */
        private const val KEY_LIQUID_NAVIGATION = "liquid_navigation"
        private const val KEY_VIDEO_HOLD_SPEED_RATE = "video_gesture_hold_speed_rate"
        private const val KEY_VIDEO_CONTROLS_HIDE_SECONDS = "video_controls_hide_seconds"
        /** Frozen stored id. One of [VideoCentreButtons.id]. */
        private const val KEY_VIDEO_CENTRE_BUTTONS = "video_centre_buttons"
        /** Frozen stored int. One of [VideoGestureCustomization.SKIP_SECONDS]. */
        private const val KEY_VIDEO_SKIP_SECONDS = "video_skip_seconds"
        /** Frozen stored id. One of [VideoTimeDisplay.id]. */
        private const val KEY_VIDEO_TIME_DISPLAY = "video_time_display"
        private const val KEY_VIDEO_DOUBLE_TAP_PAUSE = "video_double_tap_middle_pause"
        private const val KEY_VIDEO_SHOW_CAPTIONS = "video_show_captions"
        private const val KEY_VIDEO_SHOW_FULLSCREEN = "video_show_fullscreen"
        private const val KEY_VIDEO_SHOW_SCREEN_LOCK = "video_show_screen_lock"
        private const val KEY_VIDEO_SHOW_PIP_BUTTON = "video_show_pip_button"
        private const val KEY_VIDEO_SHOW_SPEED_SHORTCUT = "video_show_speed_shortcut"
        private const val KEY_VIDEO_SKIP_SILENCE = "video_skip_silence"
        private const val KEY_VIDEO_FEED_POSTS = "video_feed_posts"
        private const val KEY_VIDEO_FEED_LIVE = "video_feed_live"
        private const val KEY_VIDEO_FEED_HIDE_WATCHED_HOME = "video_feed_hide_watched_home"
        private const val KEY_VIDEO_FEED_EXPLORE = "video_feed_explore"
        private const val KEY_VIDEO_FEED_PEOPLE = "video_feed_people"
        private const val KEY_VIDEO_FEED_TIME = "video_feed_time_picker"
        private const val KEY_VIDEO_FEED_ELSEWHERE = "video_feed_watched_elsewhere"
        private const val KEY_VIDEO_FEED_HIDE_RESTRICTED = "video_feed_hide_restricted"
        private const val KEY_HOME_GREETING = "home_top_bar_greeting"
        private const val KEY_HOME_ALWAYS_DOWNLOADS = "home_top_bar_always_downloads"
        private const val KEY_SEARCH_OPENS_KEYBOARD = "search_opens_keyboard"
        private const val KEY_HOME_HIDDEN_SECTIONS = "home_hidden_sections"
        private const val KEY_LIBRARY_HIDDEN_TABS = "library_hidden_tabs"
        private const val KEY_COVER_DOUBLE_TAP_SEEK = "cover_double_tap_seek"
        private const val KEY_EDITORIAL_ONE_ROW = "editorial_one_row"

        /**
         * How long the video controls stay up, as a fresh read: the player
         * asks at the moment it starts the timer, through no instance of its own.
         */
        fun videoControlsHideMs(context: Context): Long {
            val seconds = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_VIDEO_CONTROLS_HIDE_SECONDS, 4)
            return seconds.takeIf { it in VideoGestureCustomization.CONTROLS_HIDE_SECONDS }
                ?.times(1000L) ?: 4000L
        }

        /**
         * How far a skip moves, as a fresh read. The player, the double-tap
         * gesture, the notification and the PiP window all ask at the moment
         * they skip, so a change applies without rebuilding the player.
         */
        fun videoSeekStepMs(context: Context): Long {
            val seconds = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_VIDEO_SKIP_SECONDS, 10)
            return seconds.takeIf { it in VideoGestureCustomization.SKIP_SECONDS }
                ?.times(1000L) ?: 10_000L
        }

        private const val KEY_MINI_PLAYER_BUTTONS = "mini_player_buttons"
        private const val KEY_MINI_PLAYER_COVER_TAP = "mini_player_cover_tap"
        private const val KEY_MINI_PLAYER_COVER_MOTION = "mini_player_cover_motion"
        private const val KEY_MINI_PLAYER_SWIPE_SKIP = "mini_player_swipe_skip"
        private const val KEY_MINI_PLAYER_SWIPE_DISMISS = "mini_player_swipe_dismiss"
        private const val KEY_MINI_PLAYER_SHRINK = "mini_player_shrink"
        private const val KEY_MINI_PLAYER_COLOR = "mini_player_color"
        private const val KEY_MINI_PLAYER_SECOND_LINE = "mini_player_second_line"
        private const val KEY_MINI_PLAYER_LONG_PRESS = "mini_player_long_press"
        private const val KEY_VIDEOS_ENABLED = "videos_enabled"
        private const val KEY_VIDEO_MODE = "video_mode"
        private const val KEY_LAST_MUSIC_TAB = "last_music_tab"
        private const val KEY_LAST_VIDEO_TAB = "last_video_tab"
        private const val KEY_HOME_MODE_TOGGLE_ENABLED = "home_mode_toggle_enabled"
        private const val KEY_VIDEO_RECOMMENDATIONS_ENABLED =
            "video_recommendations_enabled"
        private const val KEY_VIDEO_HOME_DESTINATION_ORDER =
            "video_home_destination_order"
        private const val KEY_VIDEO_HOME_VISIBLE_DESTINATIONS =
            "video_home_visible_destinations"
        private const val KEY_PLAYER_STYLE = "player_style"
        private const val KEY_SAVE_VIDEO_HISTORY = "save_video_history"
        private const val KEY_SAVE_MUSIC_HISTORY = "save_music_history"
        private const val KEY_YOUTUBE_SYNC_THRESHOLD = "youtube_sync_threshold_seconds"

        /** The sync thresholds offered, in seconds; the last is the default Koda always used. */
        val YOUTUBE_SYNC_THRESHOLDS = listOf(3, 5, 10, 15)
        const val DEFAULT_YOUTUBE_SYNC_THRESHOLD_SECONDS = 15
        private const val KEY_LIVE_DOWNLOAD_UPDATES = "live_download_updates"

        /**
         * Live Updates (promoted ongoing notifications) are an Android 16 / API 36
         * feature. Below that the setting is meaningless and should not be shown.
         */
        val SUPPORTS_LIVE_UPDATES: Boolean =
            android.os.Build.VERSION.SDK_INT >= 36

        /**
         * Fresh read for the notification helper, which runs off a plain Context
         * rather than holding a ThemePreferences instance. Always false where the
         * platform cannot promote, so callers need only check this one thing.
         */
        fun isLiveDownloadUpdatesEnabled(context: Context): Boolean =
            SUPPORTS_LIVE_UPDATES &&
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_LIVE_DOWNLOAD_UPDATES, true)

        private const val KEY_LIVE_PLAYBACK_UPDATES = "live_playback_updates"

        /**
         * Fresh read for the media button receiver: whether a last-played song
         * is stored, which playback resumption falls back to when no queue was
         * saved.
         */
        fun hasLastPlayedSong(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_SONG_ID, null) != null

        /**
         * Fresh read for the playback service and its notification provider,
         * which run off a plain Context. Unlike downloads this defaults to
         * OFF: a Live Update for playback is a persistent status bar chip for
         * the whole song, which is a lot of chrome to hand someone who did not
         * ask for it.
         */
        fun isLivePlaybackUpdatesEnabled(context: Context): Boolean =
            SUPPORTS_LIVE_UPDATES &&
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_LIVE_PLAYBACK_UPDATES, false)
        private const val KEY_TIMED_COMMENTS_ENABLED = "timed_comments_enabled"
        private const val KEY_SHORTS_ENABLED = "shorts_enabled"
        private const val KEY_CONTENT_REGION = "content_region"
        private const val KEY_SHORTS_HARD_BLOCK = "shorts_hard_block"
        private const val KEY_RETURN_DISLIKE = "return_dislike"

        /**
         * Whether Shorts are gone from the whole app: the Shorts experience is
         * off *and* the user asked for them fully blocked. Off alone only
         * hides the Home shelf and plays any Short found elsewhere in the
         * ordinary player; blocked also drops the channel page's Shorts tab
         * and shelves and NewPipe-flagged Shorts from video search - the
         * surfaces that know what a Short is, kept light on purpose. The switch only
         * exists while Shorts are off, so a stale true under Shorts-on is
         * ignored rather than trusted. Static fresh read for the same reason
         * as [resolveContentRegion].
         */
        fun isShortsHardBlocked(context: Context): Boolean {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return !prefs.getBoolean(KEY_SHORTS_ENABLED, false) &&
                prefs.getBoolean(KEY_SHORTS_HARD_BLOCK, false)
        }

        /**
         * The country YouTube should rank for: the chosen region, else the
         * device's, else US. A static fresh read, because every repository
         * instance builds its own request context and the setting is changed
         * from the settings screen's own instance.
         *
         * Only the country follows the user. The language stays English on
         * purpose: parsers read English UI text (view counts, shelf names), and
         * a translated response would break them silently. [verified September
         * 2026] `gl` alone moves signed-out search and feeds (13 of 27 results
         * shared US vs IN, against 20 of 27 for two US calls); signed-in feeds
         * are ranked by the account and do not move with it.
         */
        fun resolveContentRegion(context: Context): String {
            val chosen = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CONTENT_REGION, "").orEmpty()
            if (chosen.length == 2) return chosen
            return deviceRegion() ?: "US"
        }

        /** The device's country as an ISO alpha-2 code, or null when it has none. */
        fun deviceRegion(): String? =
            java.util.Locale.getDefault().country.uppercase()
                .takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } }
        private const val KEY_SHORTS_HIDDEN_ACTIONS = "shorts_hidden_actions"

        /** Ids for the Shorts action-rail buttons that can be hidden. */
        const val SHORTS_ACTION_LIKE = "like"
        const val SHORTS_ACTION_DISLIKE = "dislike"
        const val SHORTS_ACTION_COMMENTS = "comments"
        const val SHORTS_ACTION_SHARE = "share"
        const val SHORTS_ACTION_NOT_INTERESTED = "not_interested"

        /**
         * Legacy single video-quality key, superseded by the per-network pair
         * below. Kept only as a migration source: a value stored here by an
         * older version seeds both network variants on first read.
         */
        private const val KEY_DEFAULT_VIDEO_QUALITY = "default_video_quality"

        private const val KEY_VIDEO_QUALITY_WIFI = "video_quality_wifi"
        private const val KEY_VIDEO_QUALITY_MOBILE = "video_quality_mobile"
        private const val KEY_PREFER_HDR = "prefer_hdr_video"
        private const val KEY_VIDEO_SHADERS_ENABLED = "video_shaders_enabled"
        private const val KEY_VIDEO_SHADER_PRESET = "video_shader_preset"
        private const val KEY_VIDEO_SHADER_LAYERS = "video_shader_layers"
        private const val KEY_VIDEO_SHADER_SAVED_LOOKS = "video_shader_saved_looks"
        private const val KEY_VIDEO_SHADERS_SHARPNESS = "video_shaders_sharpness"
        private const val KEY_VIDEO_SHADERS_CONTRAST = "video_shaders_contrast"
        private const val KEY_VIDEO_SHADERS_BRIGHTNESS = "video_shaders_brightness"
        private const val KEY_VIDEO_SHADERS_SATURATION = "video_shaders_saturation"
        private const val KEY_VIDEO_SHADERS_HIGHLIGHTS = "video_shaders_highlights"
        private const val KEY_VIDEO_SHADERS_CUSTOM_CODE = "video_shaders_custom_code"
        private const val KEY_VIDEO_SHADER_CUSTOM_LIST = "video_shader_custom_list"
        private const val KEY_FRAME_INTERPOLATION = "video_frame_interpolation"
        private const val KEY_FRAME_INTERPOLATION_MAX_FPS = "video_frame_interpolation_max_fps"
        private const val KEY_FRAME_INTERPOLATION_PLAYER_ON = "video_frame_interpolation_player_on"
        private const val KEY_CAPTION_TEXT_SIZE = "caption_text_size"
        private const val KEY_CAPTION_TEXT_COLOR = "caption_text_color"
        private const val KEY_CAPTION_BACKGROUND = "caption_background"
        private const val KEY_CAPTIONS_ENABLED = "captions_enabled"
        private const val KEY_CAPTION_LANGUAGE_CODE = "caption_language_code"
        private const val KEY_CAPTION_TRANSLATION_LANGUAGE = "caption_translation_language"

        /** Sentinel meaning "highest available quality". */
        const val VIDEO_QUALITY_AUTO = "auto"

        /** Smooth motion's output caps. Frozen: stored as they are. */
        const val FRAME_INTERPOLATION_FPS_LOW = 60
        const val FRAME_INTERPOLATION_FPS_HIGH = 120

        /** Quality labels offered in Settings, best first. */
        val VIDEO_QUALITY_OPTIONS = listOf(
            VIDEO_QUALITY_AUTO, "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p",
            "144p"
        )
        private const val DEFAULT_VIDEO_QUALITY_WIFI = "1080p"
        private const val DEFAULT_VIDEO_QUALITY_MOBILE = "720p"

        /** Fresh read used by both video players at stream-resolution time. */
        fun isPreferHdrEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_PREFER_HDR, false)

        // ---------------- Subscriptions ----------------

        private const val KEY_SUBSCRIPTION_SOURCE = "subscription_source"
        private const val KEY_SUBSCRIBE_TARGET = "subscribe_target"
        private const val KEY_FAST_SUBSCRIPTION_FEED = "fast_subscription_feed"
        private const val KEY_SUBS_REFRESH_MINUTES = "subscription_refresh_minutes"
        private const val KEY_VIDEO_LIST_LAYOUT = "video_list_layout"
        const val VIDEO_LAYOUT_CARDS = "cards"
        const val VIDEO_LAYOUT_COMPACT = "compact"
        const val VIDEO_LAYOUT_GRID = "grid"
        const val SUBS_REFRESH_ON_OPEN = 0
        const val SUBS_REFRESH_MANUAL = -1
        val SUBS_REFRESH_OPTIONS = listOf(SUBS_REFRESH_ON_OPEN, 60, 360, 720, 1440, SUBS_REFRESH_MANUAL)

        /**
         * Show whichever subscriptions exist - the device's, the account's, or
         * both merged. The default, because a user who has imported a list
         * *and* signed in wants both, and picking one for them silently hides
         * channels they explicitly added.
         */
        const val SUBSCRIPTIONS_AUTO = "auto"

        /** Device-local subscriptions only, even when signed in. */
        const val SUBSCRIPTIONS_LOCAL = "local"

        /** The signed-in YouTube account's subscriptions only. */
        const val SUBSCRIPTIONS_YOUTUBE = "youtube"

        /** Subscribe writes to both stores at once (subscribe target only). */
        const val SUBSCRIPTIONS_BOTH = "both"

        val SUBSCRIPTION_SOURCE_OPTIONS = listOf(
            SUBSCRIPTIONS_AUTO, SUBSCRIPTIONS_LOCAL, SUBSCRIPTIONS_YOUTUBE
        )

        val SUBSCRIBE_TARGET_OPTIONS = listOf(
            SUBSCRIPTIONS_AUTO, SUBSCRIPTIONS_LOCAL, SUBSCRIPTIONS_YOUTUBE, SUBSCRIPTIONS_BOTH
        )

        private const val KEY_MUSIC_QUALITY_WIFI = "music_quality_wifi"
        private const val KEY_MUSIC_QUALITY_MOBILE = "music_quality_mobile"

        /** Music stream quality values: best available bitrate. */
        const val MUSIC_QUALITY_HIGH = "high"

        /** Music stream quality values: balanced, around 128 kbps. */
        const val MUSIC_QUALITY_NORMAL = "normal"

        /** Music stream quality values: smallest available stream. */
        const val MUSIC_QUALITY_LOW = "low"

        /** Music quality values offered in Settings, best first. */
        val MUSIC_QUALITY_OPTIONS = listOf(
            MUSIC_QUALITY_HIGH, MUSIC_QUALITY_NORMAL, MUSIC_QUALITY_LOW
        )

        /**
         * Highest bitrate matches the app's historical pick, so both network
         * defaults preserve existing behavior until the user chooses otherwise.
         */
        private const val DEFAULT_MUSIC_QUALITY = MUSIC_QUALITY_HIGH

        /**
         * Whether the active network is metered (mobile data, metered
         * hotspots). Drives which half of every per-network quality pair
         * applies. Unknown network state reads as unmetered so quality
         * degrades gracefully to the Wi-Fi choice rather than silently
         * capping streams.
         */
        fun isNetworkMetered(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager ?: return false
            return cm.isActiveNetworkMetered
        }

        /**
         * Static fresh read of the music quality for the current network, for
         * the stream-resolution layer which only holds a Context (same
         * pattern as [isLocalOnly]).
         */
        fun currentMusicQuality(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = if (isNetworkMetered(context)) KEY_MUSIC_QUALITY_MOBILE else KEY_MUSIC_QUALITY_WIFI
            return prefs.getString(key, DEFAULT_MUSIC_QUALITY) ?: DEFAULT_MUSIC_QUALITY
        }

        private const val KEY_DOWNLOAD_MUSIC_QUALITY = "download_music_quality"
        private const val KEY_DOWNLOAD_MUSIC_LYRICS = "download_music_lyrics"
        private const val KEY_DOWNLOAD_LYRICS_FILES = "download_lyrics_files_beside_songs"

        /** Music download quality: the best AAC stream, about 128 kbps. Stored, so frozen. */
        const val DOWNLOAD_MUSIC_QUALITY_HIGH = "high"

        /** Music download quality: the smallest AAC stream, about 48 kbps. Stored, so frozen. */
        const val DOWNLOAD_MUSIC_QUALITY_SAVER = "saver"

        /**
         * Music download quality: FLAC from the listener's lossless server
         * (`data/lossless/`). Carried on a request and written to the failed
         * downloads file, so frozen; never stored here as the default - that
         * lives with the server's settings, so forgetting the server cannot
         * leave every download asking for a server that is gone.
         */
        const val DOWNLOAD_MUSIC_QUALITY_LOSSLESS = "lossless"

        /**
         * The quality a music download uses when nobody picked one for it: a
         * playlist row, a retry, a download started without the sheet.
         *
         * Downloads used to follow the *streaming* quality of whichever
         * network happened to be active, so a song saved on mobile data with
         * streaming set to Low was kept at 48 kbps for good with nothing
         * saying so. Until a choice is stored this still answers the way that
         * rule did, so an existing installation keeps its behaviour.
         */
        fun currentDownloadMusicQuality(context: Context): String {
            val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_DOWNLOAD_MUSIC_QUALITY, null)
            if (stored == DOWNLOAD_MUSIC_QUALITY_HIGH || stored == DOWNLOAD_MUSIC_QUALITY_SAVER) {
                return stored
            }
            return if (currentMusicQuality(context) == MUSIC_QUALITY_LOW) {
                DOWNLOAD_MUSIC_QUALITY_SAVER
            } else {
                DOWNLOAD_MUSIC_QUALITY_HIGH
            }
        }

        fun setDownloadMusicQuality(context: Context, quality: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_DOWNLOAD_MUSIC_QUALITY, quality).apply()
        }

        /** Whether a music download fetches and keeps the song's lyrics. On by default. */
        fun saveLyricsWithDownloads(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_DOWNLOAD_MUSIC_LYRICS, true)

        fun setSaveLyricsWithDownloads(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_DOWNLOAD_MUSIC_LYRICS, enabled).apply()
        }

        /**
         * Whether a downloaded song's lyrics are also published as a `.lrc` file
         * beside it in Downloads/Koda/Music, for other players that read
         * sidecar files. Off by default: Android files a text file as a
         * document, so every one of them turned up under Documents in the
         * Files app. Koda's own copy is private either way, and the lyrics are
         * embedded in the M4A for other players regardless.
         */
        fun saveLyricsFilesBesideSongs(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_DOWNLOAD_LYRICS_FILES, false)

        fun setSaveLyricsFilesBesideSongs(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_DOWNLOAD_LYRICS_FILES, enabled).apply()
        }

        /**
         * Spotlight: the alternative music Home, built from a shortcut grid,
         * paged quick picks and artwork shelves (see
         * ui/home/SpotlightHomeContent.kt). A boolean rather than a home-style
         * enum on purpose - PlayerStyle's constants are persisted by name and are
         * therefore frozen forever, and there is no third Home planned.
         */
        private const val KEY_SPOTLIGHT_HOME = "spotlight_home"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_SPONSORBLOCK_ENABLED = "sponsorblock_enabled"
        private const val KEY_SPONSORBLOCK_ACTIONS = "sponsorblock_actions"
        private const val KEY_SPONSORBLOCK_SEEKBAR = "sponsorblock_seekbar"
        private const val KEY_SPONSORBLOCK_NOTICE = "sponsorblock_notice"
        private const val KEY_SPONSORBLOCK_MIN_DURATION = "sponsorblock_min_duration"
        private const val KEY_NON_EXPRESSIVE_NAVIGATION_BAR =
            "non_expressive_navigation_bar"
        private const val KEY_ROTATE_WITH_DEVICE = "rotate_with_device"
        private const val KEY_DRAW_BESIDE_CUTOUT = "draw_beside_cutout"

        /**
         * Default quality for video downloads, one of [VIDEO_QUALITY_OPTIONS].
         * Set from the download sheet's "remember" toggle rather than the
         * Settings screen, so like the video session state below it has no
         * StateFlow — the sheet and the download worker both read it fresh.
         */
        private const val KEY_DOWNLOAD_VIDEO_QUALITY = "download_video_quality"

        /**
         * App-only download storage. Off preserves Koda's existing public
         * Downloads/Koda behavior; callers fresh-read this when a transfer
         * starts so separate ThemePreferences instances cannot go stale.
         */
        private const val KEY_PRIVATE_DOWNLOADS = "private_downloads"

        fun usePrivateDownloadStorage(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_PRIVATE_DOWNLOADS, false)

        /**
         * Static fresh read of the download quality for DownloadRepository,
         * which runs off a plain Context (same pattern as [isLocalOnly]).
         * Defaults to [VIDEO_QUALITY_AUTO]: best available, the historical
         * download behavior.
         */
        fun currentDownloadVideoQuality(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_DOWNLOAD_VIDEO_QUALITY, VIDEO_QUALITY_AUTO)
                ?: VIDEO_QUALITY_AUTO

        /**
         * Static fresh read of the active palette id, for the playlist cover
         * generator. It runs when a playlist is created or renamed, long after
         * the Settings screen changed the palette through its own
         * ThemePreferences instance, and instance StateFlows do not cross.
         */
        fun currentColorPalette(context: Context): String =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_COLOR_PALETTE, DEFAULT_COLOR_PALETTE)
                ?: DEFAULT_COLOR_PALETTE

        /**
         * Video player session state that outlives a single video. Unlike the
         * settings above these have no Settings UI and no StateFlow: nothing
         * observes them reactively, they are read once when the player starts
         * and written when the user changes them in the player itself.
         */
        private const val KEY_VIDEO_REPEAT = "video_repeat"
        private const val KEY_VIDEO_AUTOPLAY = "video_autoplay"
        private const val KEY_VIDEO_BRIGHTNESS = "video_brightness"
        private const val KEY_VIDEO_PLAYBACK_SPEED = "video_playback_speed"

        /** Stored brightness sentinel meaning "never set, follow the system". */
        const val VIDEO_BRIGHTNESS_UNSET = -1f

        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_SCAN_KODA_MUSIC_FOLDER = "scan_koda_music_folder"
        internal const val KEY_CACHE_ENABLED = "cache_enabled"
        private const val KEY_VIDEO_CACHE_ENABLED = "video_cache_enabled"
        private const val KEY_SHORTS_CACHE_ENABLED = "shorts_cache_enabled"
        private const val KEY_SHORTS_AUTO_ADVANCE = "shorts_auto_advance"
        internal const val KEY_PLAYBACK_PRELOAD_ENABLED = "playback_preload_enabled"

        /**
         * Read a switch without holding an instance.
         *
         * These are asked at decision time from a service, a data source
         * factory and a prefetch loop, none of which owns a [ThemePreferences]
         * and all of which must see a change on the next load rather than on
         * the next process. Null-safe on purpose: the JVM unit tests run
         * against a stubbed Context whose getSharedPreferences returns null,
         * and a caching switch is never worth taking playback down with it.
         */
        private fun switch(context: Context, key: String, default: Boolean): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.getBoolean(key, default) ?: default

        fun isVideoCacheEnabled(context: Context): Boolean =
            switch(context, KEY_VIDEO_CACHE_ENABLED, true)

        fun isShortsCacheEnabled(context: Context): Boolean =
            switch(context, KEY_SHORTS_CACHE_ENABLED, true)

        fun isPlaybackPreloadEnabled(context: Context): Boolean =
            switch(context, KEY_PLAYBACK_PRELOAD_ENABLED, true) && preloadNetworkAllowed(context)

        /** Shorts read ahead on their own switch; see [CacheChoices.preloadShorts]. */
        fun isShortsPreloadEnabled(context: Context): Boolean =
            CacheChoices.read(context).preloadShorts && preloadNetworkAllowed(context)

        private fun preloadNetworkAllowed(context: Context): Boolean =
            !CacheChoices.read(context).preloadWifiOnly || !isNetworkMetered(context)

        private const val KEY_MAX_CACHE_SIZE_MB = "max_cache_size_mb"
        private const val KEY_AUTO_LOAD_QUEUE = "auto_load_queue"
        private const val KEY_QUEUE_SKIP_RECENT = "queue_skip_recently_played"
        private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
        private const val KEY_CROSSFADE_AUTO = "crossfade_auto"
        private const val KEY_CROSSFADE_DURATION = "crossfade_duration"
        private const val KEY_PLAYBACK_SHUFFLE = "playback_shuffle"
        private const val KEY_PLAYBACK_REPEAT_MODE = "playback_repeat_mode"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PITCH_CONTROL = "pitch_control_enabled"
        private const val KEY_STOP_WHEN_CLEARED = "stop_when_cleared"
        private const val KEY_PLAYER_MENU_ORDER = "player_menu_order"
        private const val KEY_PLAYER_MENU_HIDDEN = "player_menu_hidden"
        private const val KEY_HOME_MIX_NAMES = "home_mix_names"
        private const val KEY_PLAYBACK_PITCH = "playback_pitch_semitones"

        /** An octave either way: past that a voice is a cartoon, not a key change. */
        const val MIN_PITCH_SEMITONES = -12
        const val MAX_PITCH_SEMITONES = 12

        /** The pitch factor for a shift of [semitones], equal-tempered. */
        fun pitchFactor(semitones: Int): Float =
            Math.pow(2.0, semitones / 12.0).toFloat()
        private const val KEY_SLEEP_TIMER_ENDS_AT = "sleep_timer_ends_at"
        private const val KEY_SLEEP_TIMER_END_OF_TRACK = "sleep_timer_end_of_track"

        /**
         * Playback speed bounds for music, as a rate where 1f is the recorded
         * speed. The floor is Media3's, not a taste call: DefaultAudioSink
         * constrains PlaybackParameters to 0.1f..8f, so a smaller rate is
         * clamped by the sink while the player keeps reporting the value it
         * was given - the audio would run at 10% while the position clock
         * extrapolated at 5%, drifting the seek bar away from what is
         * audible. [verified September 2026 against media3 1.11.0 bytecode:
         * DefaultAudioSink.MIN_PLAYBACK_SPEED = 0.1f, applied through
         * Util.constrainValue in setPlaybackParameters.]
         */
        const val MIN_PLAYBACK_SPEED = 0.1f
        /** Media3's ceiling, from the same constrainValue call as the floor. */
        const val MAX_PLAYBACK_SPEED = 8f
        const val DEFAULT_PLAYBACK_SPEED = 1f

        private const val MIN_CROSSFADE_DURATION_MS = 1_000
        private const val MAX_CROSSFADE_DURATION_MS = 15_000
        private const val KEY_NORMALIZE_VOLUME = "normalize_volume"
        private const val KEY_DISCORD_PRESENCE = "discord_presence"
        private const val KEY_REMEMBER_VIDEO_BRIGHTNESS = "remember_video_brightness"
        private const val KEY_PIP_BUTTONS = "pip_buttons"

        /**
         * PiP side buttons. Stored values are frozen: "videos" is previous and
         * next when there is somewhere to go, and a skip otherwise (the
         * behaviour before the setting existed); "seek" is skip back and
         * forward always. The skip distance is [videoSeekStepMs].
         */
        const val PIP_BUTTONS_VIDEOS = "videos"
        const val PIP_BUTTONS_SEEK = "seek"

        /** Fresh read for callers outside the settings flows (an explicit PiP entry). */
        fun pipButtonsSeekOnly(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PIP_BUTTONS, PIP_BUTTONS_VIDEOS) == PIP_BUTTONS_SEEK
        private const val KEY_HAPTICS_LEVEL = "haptics_level"
        private const val KEY_UPLOAD_NOTIFICATIONS_ENABLED = "upload_notifications_enabled"
        private const val KEY_OEM_FIX_ENABLED = "oem_fix_enabled"
        private const val KEY_MANUAL_SCAN_ENABLED = "manual_scan_enabled"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_LOCAL_ONLY_MODE = "local_only_mode"

        private const val KEY_TIME_LIMIT_ENABLED = "time_limit_enabled"
        private const val KEY_TIME_LIMIT_BUDGETS = "time_limit_budgets"

        /** 5 hours a day, every day - the seed when the limiter is first enabled. */
        val DEFAULT_TIME_LIMIT_BUDGETS: Set<String> =
            (0..6).map { "$it=${AppTimeLimit.DEFAULT_DAILY_MINUTES}" }.toSet()

        private const val KEY_REPORT_VERBOSE_LOGS = "report_verbose_logs"

        private const val KEY_LIBRARY_SORT_OPTION = "library_sort_option"
        private const val KEY_LIBRARY_TAB = "library_tab"
        private const val KEY_LIBRARY_ARTIST_SORT = "library_artist_sort"
        private const val KEY_PLAYLIST_TRACK_SORT_PREFIX = "playlist_track_sort_"
        private const val KEY_LIBRARY_PLAYLIST_SORT = "library_playlist_sort"
        private const val KEY_LIBRARY_PLAYLIST_ORDER = "library_playlist_order"
        private const val KEY_FAVORITE_PLAYLISTS = "favorite_playlists"
        private const val KEY_LIBRARY_ALBUM_SORT = "library_album_sort"
        private const val KEY_LIBRARY_GENRE_SORT = "library_genre_sort"
        private const val KEY_SUBSCRIPTION_FEED_PERIOD = "subscription_feed_period"
        private const val KEY_SUBSCRIPTION_FEED_ORDER = "subscription_feed_order"
        private const val KEY_HIDE_WATCHED_IN_FEED = "hide_watched_in_feed"
        private const val KEY_STANDBY_SUGGEST = "standby_suggest_charging"
        private const val KEY_STANDBY_DIM = "standby_dim_idle"
        private const val KEY_FESTIVE_SNOW = "festive_snow"
        private const val KEY_FESTIVE_SNOW_TILT = "festive_snow_tilt"
        private const val KEY_ICON_BEFORE_CHRISTMAS = "icon_before_christmas"
        private const val KEY_STYLE_BEFORE_CHRISTMAS = "icon_style_before_christmas"
        private const val KEY_FESTIVE_ICON_SEASON = "festive_icon_season"
        private const val KEY_FESTIVE_ICON_AUTO = "festive_icon_auto"
        private const val KEY_FESTIVE_ICON_NOTICE = "festive_icon_notice"
        private const val KEY_STANDBY_FACE = "standby_face"
        private const val KEY_STANDBY_STACK_PREFIX = "standby_stack_"
        private const val KEY_STANDBY_LOOK_PREFIX = "standby_look_"
        private const val KEY_LYRICS_CENTERED = "lyrics_centered"
        private const val KEY_LYRICS_ROMANIZED = "lyrics_romanized"
        // The lyrics look (LyricsCustomization); stored values are the enums' ids.
        private const val KEY_LYRICS_LOOK_FONT = "lyrics_look_font"
        private const val KEY_LYRICS_LOOK_WEIGHT = "lyrics_look_weight"
        private const val KEY_LYRICS_LOOK_SIZE = "lyrics_look_size"
        private const val KEY_LYRICS_LOOK_SPACING = "lyrics_look_spacing"
        private const val KEY_LYRICS_LOOK_HIGHLIGHT = "lyrics_look_highlight"
        private const val KEY_LYRICS_LOOK_DIM = "lyrics_look_dim"
        private const val KEY_LYRICS_LOOK_BLUR = "lyrics_look_blur"
        private const val KEY_LYRICS_LOOK_WORD_MOTION = "lyrics_look_word_motion"
        private const val KEY_LYRICS_LOOK_GLOW = "lyrics_look_glow"
        private const val KEY_LYRICS_LOOK_SCROLL = "lyrics_look_scroll"
        private const val KEY_LYRICS_LOOK_REST = "lyrics_look_rest"
        private const val KEY_LYRICS_LOOK_DOTS = "lyrics_look_interlude_dots"
        private const val KEY_LYRICS_LOOK_DEPTH = "lyrics_look_depth_scale"
        private const val KEY_LYRICS_LOOK_UPPERCASE = "lyrics_look_uppercase"
        private const val KEY_LYRICS_LOOK_DUET = "lyrics_look_duet_sides"
        private val LYRICS_LOOK_KEYS = setOf(
            KEY_LYRICS_LOOK_FONT, KEY_LYRICS_LOOK_WEIGHT, KEY_LYRICS_LOOK_SIZE,
            KEY_LYRICS_LOOK_SPACING, KEY_LYRICS_LOOK_HIGHLIGHT, KEY_LYRICS_LOOK_DIM,
            KEY_LYRICS_LOOK_BLUR, KEY_LYRICS_LOOK_WORD_MOTION, KEY_LYRICS_LOOK_GLOW,
            KEY_LYRICS_LOOK_SCROLL, KEY_LYRICS_LOOK_REST, KEY_LYRICS_LOOK_DOTS,
            KEY_LYRICS_LOOK_DEPTH, KEY_LYRICS_LOOK_UPPERCASE, KEY_LYRICS_LOOK_DUET,
        )
        private const val KEY_SHOW_RECENT_SEARCHES = "show_recent_searches"
        private const val KEY_SHOW_RELATED_VIDEOS = "show_related_videos"
        private const val KEY_INLINE_PREVIEWS = "inline_previews"
        private const val KEY_COMPACT_VIDEO_HOME = "compact_video_home"
        private const val KEY_PLAYLIST_SWIPE_ENABLED = "playlist_swipe_enabled"
        private const val KEY_PLAYLIST_SWIPE_START_ACTION = "playlist_swipe_start_action"
        private const val KEY_PLAYLIST_SWIPE_END_ACTION = "playlist_swipe_end_action"

        /** Swipe actions a playlist row direction can take. "off" arms nothing. */
        const val PLAYLIST_SWIPE_ACTION_OFF = "off"
        const val PLAYLIST_SWIPE_ACTION_REMOVE = "remove"
        const val PLAYLIST_SWIPE_ACTION_PLAY = "play"
        const val PLAYLIST_SWIPE_ACTION_QUEUE = "queue"
        const val PLAYLIST_SWIPE_ACTION_OPTIONS = "options"

        /**
         * Fallback sort order for the Library's All tab. Mirrors the name of
         * LibrarySortOption.Title, which lives in the UI layer because it
         * carries an icon.
         */
        private const val LIBRARY_SORT_DEFAULT = "Title"

        /**
         * Fallback tab for the Library. Mirrors the name of LibraryTab.All,
         * which lives in the UI layer because it carries a label.
         */
        private const val LIBRARY_TAB_DEFAULT = "All"

        /**
         * Fresh read of whether videos are on. With nothing stored (an older
         * backup just restored), an install past onboarding is one that had them.
         */
        fun areVideosEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).run {
                getBoolean(KEY_VIDEOS_ENABLED, getBoolean(KEY_ONBOARDING_COMPLETED, false))
            }

        /** Fresh read of the mode Koda is in, for code that only holds a Context. */
        fun isVideoMode(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_VIDEO_MODE, false)

        /** Fresh read for code that measures songs outside playback. */
        fun isWaveformSeekBar(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_WAVEFORM_SEEK_BAR, false)

        /**
         * Static fresh read of the local-only preference for network layers
         * that only hold a Context (OkHttp interceptors, repositories) — no
         * ThemePreferences instance or flow subscription needed.
         */
        fun isLocalOnly(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_LOCAL_ONLY_MODE, false)

        /**
         * Static fresh read for the orientation policy, which is applied from
         * the video watch page as well as MainActivity and must not trust a
         * flow held by some other instance.
         */
        fun isRotateWithDevice(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ROTATE_WITH_DEVICE, false)

        private const val KEY_LAST_SONG_ID = "last_song_id"
        private const val KEY_LAST_SONG_TITLE = "last_song_title"
        private const val KEY_LAST_SONG_ARTIST = "last_song_artist"
        private const val KEY_LAST_SONG_ALBUM = "last_song_album"
        private const val KEY_LAST_SONG_ARTWORK = "last_song_artwork"
        private const val KEY_LAST_SONG_DURATION = "last_song_duration"
        private const val KEY_LAST_SONG_ALBUM_ID = "last_song_album_id"
        private const val KEY_LAST_SONG_RELEASE_YEAR = "last_song_release_year"
        private const val KEY_LAST_SONG_RELEASE_TYPE = "last_song_release_type"
    }
    
    // --- Last Played Song ---
    
    /**
     * Save the last played song for restoration.
     */
    fun saveLastPlayedSong(song: Song) {
        prefs.edit()
            .putString(KEY_LAST_SONG_ID, song.id)
            .putString(KEY_LAST_SONG_TITLE, song.title)
            .putString(KEY_LAST_SONG_ARTIST, song.artist)
            .putString(KEY_LAST_SONG_ALBUM, song.album)
            .putString(KEY_LAST_SONG_ARTWORK, song.thumbnailUrl ?: song.albumArtUri?.toString() ?: "")
            .putLong(KEY_LAST_SONG_DURATION, song.duration)
            .putString(KEY_LAST_SONG_ALBUM_ID, song.albumId)
            .putInt(KEY_LAST_SONG_RELEASE_YEAR, song.releaseYear ?: 0)
            .putString(KEY_LAST_SONG_RELEASE_TYPE, song.releaseType?.name)
            .apply()
    }
    
    /**
     * Get the last played song, or null if none.
     */
    fun getLastPlayedSong(): Song? {
        val id = prefs.getString(KEY_LAST_SONG_ID, null) ?: return null
        val artwork = prefs.getString(KEY_LAST_SONG_ARTWORK, "") ?: ""
        return Song(
            id = id,
            title = prefs.getString(KEY_LAST_SONG_TITLE, "Unknown") ?: "Unknown",
            artist = prefs.getString(KEY_LAST_SONG_ARTIST, "Unknown Artist") ?: "Unknown Artist",
            album = prefs.getString(KEY_LAST_SONG_ALBUM, "") ?: "",
            thumbnailUrl = artwork.ifEmpty { null },
            duration = prefs.getLong(KEY_LAST_SONG_DURATION, 0L),
            albumId = prefs.getString(KEY_LAST_SONG_ALBUM_ID, null),
            releaseYear = prefs.getInt(KEY_LAST_SONG_RELEASE_YEAR, 0).takeIf { it in 1900..2099 },
            releaseType = MusicReleaseType.entries.firstOrNull { it.name == prefs.getString(KEY_LAST_SONG_RELEASE_TYPE, null) },
            source = SongSource.YOUTUBE
        )
    }
    
    /**
     * Clear the last played song.
     */
    fun clearLastPlayedSong() {
        prefs.edit()
            .remove(KEY_LAST_SONG_ID)
            .remove(KEY_LAST_SONG_TITLE)
            .remove(KEY_LAST_SONG_ARTIST)
            .remove(KEY_LAST_SONG_ALBUM)
            .remove(KEY_LAST_SONG_ARTWORK)
            .remove(KEY_LAST_SONG_DURATION)
            .remove(KEY_LAST_SONG_ALBUM_ID)
            .remove(KEY_LAST_SONG_RELEASE_YEAR)
            .remove(KEY_LAST_SONG_RELEASE_TYPE)
            .apply()
    }

    private fun getThemeModePreference(): ThemeMode {
        if (prefs.contains(KEY_THEME_MODE)) {
            val modeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
            return try {
                ThemeMode.valueOf(modeName ?: ThemeMode.SYSTEM.name)
            } catch (e: IllegalArgumentException) {
                ThemeMode.SYSTEM
            }
        }
        
        if (prefs.contains(KEY_OLD_DARK_MODE)) {
            val oldDarkMode = prefs.getBoolean(KEY_OLD_DARK_MODE, true)
            return if (oldDarkMode) ThemeMode.DARK else ThemeMode.LIGHT
        }
        
        return ThemeMode.SYSTEM
    }

    /**
     * Get the stored AMOLED theme preference. Defaults to false.
     */
    private fun getAmoledThemePreference(): Boolean {
        return prefs.getBoolean(KEY_AMOLED_THEME, false)
    }

    /**
     * Save AMOLED theme preference and update the flow.
     */
    fun setAmoledTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED_THEME, enabled).apply()
        _amoledTheme.value = enabled
    }

    /**
     * Get the stored color palette id. Defaults to "dynamic" (wallpaper color)
     * to preserve the app's historical dynamic-color behavior.
     */
    private fun getColorPalettePreference(): String {
        return prefs.getString(KEY_COLOR_PALETTE, DEFAULT_COLOR_PALETTE) ?: DEFAULT_COLOR_PALETTE
    }

    private fun getPaletteStylePreference(): PaletteStyle =
        PaletteStyle.fromStorageId(prefs.getString(KEY_PALETTE_STYLE, null))

    fun setPaletteStyle(style: PaletteStyle) {
        prefs.edit().putString(KEY_PALETTE_STYLE, style.storageId).apply()
        _paletteStyle.value = style
    }

    fun setColorPalette(paletteId: String) {
        prefs.edit().putString(KEY_COLOR_PALETTE, paletteId).apply()
        _colorPalette.value = paletteId
    }

    fun getAppIconPreference(): String {
        return prefs.getString(KEY_APP_ICON, DEFAULT_APP_ICON) ?: DEFAULT_APP_ICON
    }

    fun setAppIcon(iconId: String) {
        prefs.edit().putString(KEY_APP_ICON, iconId).apply()
        _appIcon.value = iconId
    }

    /**
     * Get the stored load local songs preference. Defaults to **false**.
     *
     * Off by default because turning it on is what makes `HomeScreen` ask for
     * the audio permission, and it asked on first render - so someone who
     * skipped onboarding entirely was met by a system permission dialog before
     * they had done anything, for a feature they had never asked for. Koda is
     * a YouTube client first; the device library is opt-in from
     * Settings, and turning it on is what should trigger the request.
     *
     * Only the default moved, and [migrateLoadLocalSongsDefault] keeps
     * existing installs on the old `true`: the Settings toggle is the only
     * writer of this key, so an upgrading user who never opened that screen
     * has nothing stored and would otherwise find their library emptied.
     */
    private fun getLoadLocalSongsPreference(): Boolean {
        return prefs.getBoolean(KEY_LOAD_LOCAL_SONGS, false)
    }
    
    /**
     * Get the stored ambient background preference. Defaults to true.
     */
    private fun getAmbientBackgroundPreference(): Boolean {
        return prefs.getBoolean(KEY_AMBIENT_BACKGROUND, true)
    }

    /**
     * Save theme mode preference and update the flow.
     */
    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    /**
     * Save load local songs preference and update the flow.
     */
    fun setLoadLocalSongs(load: Boolean) {
        prefs.edit().putBoolean(KEY_LOAD_LOCAL_SONGS, load).apply()
        _loadLocalSongs.value = load
    }

    /**
     * Toggle load local songs setting.
     */
    fun toggleLoadLocalSongs() {
        setLoadLocalSongs(!_loadLocalSongs.value)
    }
    
    /**
     * Save ambient background preference and update the flow.
     */
    fun setAmbientBackground(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMBIENT_BACKGROUND, enabled).apply()
        _ambientBackground.value = enabled
    }

    private fun getMotionArtworkPreference(): Boolean = prefs.getBoolean(KEY_MOTION_ARTWORK, false)
    private fun getMotionArtworkWifiOnlyPreference(): Boolean = prefs.getBoolean(KEY_MOTION_ARTWORK_WIFI_ONLY, true)

    fun setMotionArtwork(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOTION_ARTWORK, enabled).apply()
        _motionArtwork.value = enabled
    }

    fun setLocalMotionCovers(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_MOTION_COVERS, enabled).apply()
        _localMotionCovers.value = enabled
    }

    fun setMotionArtworkWifiOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOTION_ARTWORK_WIFI_ONLY, enabled).apply()
        _motionArtworkWifiOnly.value = enabled
    }

    /** Unknown names fall back to the default, so an older and a newer build cannot poison each other. */
    private fun getMotionArtworkQualityPreference(): MotionArtworkQuality =
        MotionArtworkQuality.fromName(prefs.getString(KEY_MOTION_ARTWORK_QUALITY, null))

    fun setMotionArtworkQuality(quality: MotionArtworkQuality) {
        prefs.edit().putString(KEY_MOTION_ARTWORK_QUALITY, quality.name).apply()
        _motionArtworkQuality.value = quality
    }

    /**
     * Off by default: it changes the shape of the seek bar in every player style, and the
     * envelope behind it is only measured while it is on, so leaving it off costs nothing.
     */
    private fun getWaveformSeekBarPreference(): Boolean = prefs.getBoolean(KEY_WAVEFORM_SEEK_BAR, false)

    fun setWaveformSeekBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAVEFORM_SEEK_BAR, enabled).apply()
        _waveformSeekBar.value = enabled
    }

    /** Expanded player buttons take their colors from the cover by default. */
    private fun getPlayerArtworkColorsPreference(): Boolean {
        return prefs.getBoolean(KEY_PLAYER_ARTWORK_COLORS, true)
    }

    /**
     * Save the album-art player colors preference and update the flow.
     */
    fun setPlayerArtworkColors(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_ARTWORK_COLORS, enabled).apply()
        _playerArtworkColors.value = enabled
    }

    /**
     * How far album colours reach while they are on: the whole app in music
     * mode (the default), or the player and album pages only.
     *
     * The second half of a three-way choice whose first half is the switch
     * above (Off / Player / Whole app). Two booleans rather than one new
     * value so that everyone who had album colours off keeps them off, and
     * every existing reader of that switch still means what it meant.
     */
    private fun getArtworkColorsWholeAppPreference(): Boolean =
        prefs.getBoolean(KEY_ARTWORK_COLORS_WHOLE_APP, true)

    fun setArtworkColorsWholeApp(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ARTWORK_COLORS_WHOLE_APP, enabled).apply()
        _artworkColorsWholeApp.value = enabled
    }

    /**
     * Which of the mini player's two progress readouts are drawn. Read by the
     * pill and written by its Settings row through their own instances; the
     * flow follows the stored value across them.
     */
    private fun getMiniPlayerProgressPreference(): MiniPlayerProgress =
        MiniPlayerProgress.fromId(prefs.getString(KEY_MINI_PLAYER_PROGRESS, null))

    fun setMiniPlayerProgress(progress: MiniPlayerProgress) {
        prefs.edit().putString(KEY_MINI_PLAYER_PROGRESS, progress.id).apply()
        _miniPlayerProgress.value = progress
    }

    /**
     * The mini player's buttons, gestures and look, as one snapshot. Read by
     * the pill and by Home (which owns the bubble) and written by the Settings
     * page, each through its own instance.
     *
     * The buttons are a comma-separated list of ids. Nothing stored is the
     * default pair; an empty string is a deliberate choice of no buttons.
     */
    private fun readMiniPlayerCustomization(): MiniPlayerCustomization {
        val storedButtons = prefs.getString(KEY_MINI_PLAYER_BUTTONS, null)
        return MiniPlayerCustomization(
            buttons = storedButtons
                ?.split(',')
                ?.mapNotNull { MiniPlayerButton.fromId(it.trim()) }
                ?.distinct()
                ?: MiniPlayerCustomization.DEFAULT_BUTTONS,
            coverTap = MiniCoverTap.fromId(prefs.getString(KEY_MINI_PLAYER_COVER_TAP, null)),
            coverMotion = MiniCoverMotion.fromId(prefs.getString(KEY_MINI_PLAYER_COVER_MOTION, null)),
            swipeToSkip = prefs.getBoolean(KEY_MINI_PLAYER_SWIPE_SKIP, true),
            swipeToDismiss = prefs.getBoolean(KEY_MINI_PLAYER_SWIPE_DISMISS, true),
            shrink = MiniPlayerShrink.fromId(prefs.getString(KEY_MINI_PLAYER_SHRINK, null)),
            color = MiniPlayerColor.fromId(prefs.getString(KEY_MINI_PLAYER_COLOR, null)),
            secondLine = MiniSecondLine.fromId(prefs.getString(KEY_MINI_PLAYER_SECOND_LINE, null)),
            longPress = MiniLongPress.fromId(prefs.getString(KEY_MINI_PLAYER_LONG_PRESS, null)),
        )
    }

    fun setMiniPlayerCustomization(customization: MiniPlayerCustomization) {
        prefs.edit()
            .putString(KEY_MINI_PLAYER_BUTTONS, customization.orderedButtons.joinToString(",") { it.id })
            .putString(KEY_MINI_PLAYER_COVER_TAP, customization.coverTap.id)
            .putString(KEY_MINI_PLAYER_COVER_MOTION, customization.coverMotion.id)
            .putBoolean(KEY_MINI_PLAYER_SWIPE_SKIP, customization.swipeToSkip)
            .putBoolean(KEY_MINI_PLAYER_SWIPE_DISMISS, customization.swipeToDismiss)
            .putString(KEY_MINI_PLAYER_SHRINK, customization.shrink.id)
            .putString(KEY_MINI_PLAYER_COLOR, customization.color.id)
            .putString(KEY_MINI_PLAYER_SECOND_LINE, customization.secondLine.id)
            .putString(KEY_MINI_PLAYER_LONG_PRESS, customization.longPress.id)
            .apply()
        _miniPlayerCustomization.value = customization
    }
    
    /**
     * Toggle ambient background setting.
     */
    fun toggleAmbientBackground() {
        setAmbientBackground(!_ambientBackground.value)
    }
    
    /**
     * Get the stored video mode preference. Defaults to false (Music mode).
     */
    private fun getVideoModePreference(): Boolean {
        return prefs.getBoolean(KEY_VIDEO_MODE, false)
    }
    
    /**
     * Save video mode preference and update the flow.
     */
    fun setVideoMode(enabled: Boolean) {
        if (enabled && !areVideosEnabled(appContext)) return
        prefs.edit().putBoolean(KEY_VIDEO_MODE, enabled).apply()
        _videoMode.value = enabled
        // Last, so whatever resets for the other profile reads the new mode.
        ModeAccounts.modeChanged(appContext, enabled)
    }
    
    /** The rest of the video settings keep their values, for when videos come back. */
    fun setVideosEnabled(enabled: Boolean) {
        if (!enabled && getVideoModePreference()) setVideoMode(false)
        prefs.edit().putBoolean(KEY_VIDEOS_ENABLED, enabled).apply()
        _videosEnabled.value = enabled
    }

    /**
     * Toggle video mode setting.
     */
    fun toggleVideoMode() {
        setVideoMode(!_videoMode.value)
    }

    /** Which of the video player's gestures are on. Read by the player's gesture surface. */
    private fun readVideoGestures(): VideoGestureCustomization = VideoGestureCustomization(
        holdToSpeedUp = prefs.getBoolean(KEY_VIDEO_HOLD_SPEED, true),
        brightnessSwipe = prefs.getBoolean(KEY_VIDEO_BRIGHTNESS_SWIPE, true),
        volumeSwipe = prefs.getBoolean(KEY_VIDEO_VOLUME_SWIPE, true),
        holdSpeed = prefs.getFloat(KEY_VIDEO_HOLD_SPEED_RATE, 2f)
            .takeIf { it in VideoGestureCustomization.HOLD_SPEEDS } ?: 2f,
        controlsHideSeconds = prefs.getInt(KEY_VIDEO_CONTROLS_HIDE_SECONDS, 4)
            .takeIf { it in VideoGestureCustomization.CONTROLS_HIDE_SECONDS } ?: 4,
        centreButtons = VideoCentreButtons.fromId(prefs.getString(KEY_VIDEO_CENTRE_BUTTONS, null)),
        skipSeconds = prefs.getInt(KEY_VIDEO_SKIP_SECONDS, 10)
            .takeIf { it in VideoGestureCustomization.SKIP_SECONDS } ?: 10,
        doubleTapMiddleToPause = prefs.getBoolean(KEY_VIDEO_DOUBLE_TAP_PAUSE, false),
        timeDisplay = VideoTimeDisplay.fromId(prefs.getString(KEY_VIDEO_TIME_DISPLAY, null)),
        showCaptions = prefs.getBoolean(KEY_VIDEO_SHOW_CAPTIONS, true),
        showFullscreen = prefs.getBoolean(KEY_VIDEO_SHOW_FULLSCREEN, true),
        showScreenLock = prefs.getBoolean(KEY_VIDEO_SHOW_SCREEN_LOCK, true),
        showPipButton = prefs.getBoolean(KEY_VIDEO_SHOW_PIP_BUTTON, false),
        showSpeedShortcut = prefs.getBoolean(KEY_VIDEO_SHOW_SPEED_SHORTCUT, false),
        skipSilence = prefs.getBoolean(KEY_VIDEO_SKIP_SILENCE, false),
    )

    fun setVideoGestures(customization: VideoGestureCustomization) {
        prefs.edit()
            .putBoolean(KEY_VIDEO_HOLD_SPEED, customization.holdToSpeedUp)
            .putBoolean(KEY_VIDEO_BRIGHTNESS_SWIPE, customization.brightnessSwipe)
            .putBoolean(KEY_VIDEO_VOLUME_SWIPE, customization.volumeSwipe)
            .putFloat(KEY_VIDEO_HOLD_SPEED_RATE, customization.holdSpeed)
            .putInt(KEY_VIDEO_CONTROLS_HIDE_SECONDS, customization.controlsHideSeconds)
            .putString(KEY_VIDEO_CENTRE_BUTTONS, customization.centreButtons.id)
            .putInt(KEY_VIDEO_SKIP_SECONDS, customization.skipSeconds)
            .putBoolean(KEY_VIDEO_DOUBLE_TAP_PAUSE, customization.doubleTapMiddleToPause)
            .putString(KEY_VIDEO_TIME_DISPLAY, customization.timeDisplay.id)
            .putBoolean(KEY_VIDEO_SHOW_CAPTIONS, customization.showCaptions)
            .putBoolean(KEY_VIDEO_SHOW_FULLSCREEN, customization.showFullscreen)
            .putBoolean(KEY_VIDEO_SHOW_SCREEN_LOCK, customization.showScreenLock)
            .putBoolean(KEY_VIDEO_SHOW_PIP_BUTTON, customization.showPipButton)
            .putBoolean(KEY_VIDEO_SHOW_SPEED_SHORTCUT, customization.showSpeedShortcut)
            .putBoolean(KEY_VIDEO_SKIP_SILENCE, customization.skipSilence)
            .apply()
        _videoGestures.value = customization
    }

    /**
     * The video shader stage: whether players are built with it, the look and
     * the picture sliders. Written by the Video shaders page and the player's
     * settings panel; the player reads it fresh when it is built.
     */
    fun readVideoShaders(): VideoShaderCustomization {
        // The stack, or the single look an install from before stacks stored.
        val layers = if (prefs.contains(KEY_VIDEO_SHADER_LAYERS)) {
            ShaderLayer.decode(prefs.getString(KEY_VIDEO_SHADER_LAYERS, null))
        } else {
            VideoShaderPreset.fromId(prefs.getString(KEY_VIDEO_SHADER_PRESET, null))
                .takeIf { it != VideoShaderPreset.NONE }
                ?.let { listOf(ShaderLayer(it)) }
                .orEmpty()
        }
        val custom = resolveCustomShaders(
            storedList = prefs.getString(KEY_VIDEO_SHADER_CUSTOM_LIST, null),
            legacySource = prefs.getString(KEY_VIDEO_SHADERS_CUSTOM_CODE, null),
            layers = layers,
            looks = decodeSavedShaderLooks(prefs.getString(KEY_VIDEO_SHADER_SAVED_LOOKS, null))
        )
        return VideoShaderCustomization(
            masterEnabled = prefs.getBoolean(KEY_VIDEO_SHADERS_ENABLED, false),
            layers = custom.layers,
            customShaders = custom.shaders,
            savedLooks = custom.looks,
            sharpness = prefs.getFloat(KEY_VIDEO_SHADERS_SHARPNESS, VideoShaderCustomization.SHARPNESS_OFF)
                .coerceIn(VideoShaderCustomization.SHARPNESS_RANGE),
            contrast = prefs.getFloat(KEY_VIDEO_SHADERS_CONTRAST, VideoShaderCustomization.NEUTRAL_CONTRAST)
                .coerceIn(VideoShaderCustomization.CONTRAST_RANGE),
            brightness = prefs.getFloat(KEY_VIDEO_SHADERS_BRIGHTNESS, VideoShaderCustomization.NEUTRAL_BRIGHTNESS)
                .coerceIn(VideoShaderCustomization.BRIGHTNESS_RANGE),
            highlights = prefs.getFloat(KEY_VIDEO_SHADERS_HIGHLIGHTS, VideoShaderCustomization.NEUTRAL_HIGHLIGHTS)
                .coerceIn(VideoShaderCustomization.HIGHLIGHTS_RANGE),
            saturation = prefs.getFloat(KEY_VIDEO_SHADERS_SATURATION, VideoShaderCustomization.NEUTRAL_SATURATION)
                .coerceIn(VideoShaderCustomization.SATURATION_RANGE)
        )
    }

    fun setVideoShaders(customization: VideoShaderCustomization) {
        prefs.edit()
            .putBoolean(KEY_VIDEO_SHADERS_ENABLED, customization.masterEnabled)
            // The first look is still written under the old key, so a backup
            // restored on a build from before stacks keeps one of them.
            .putString(KEY_VIDEO_SHADER_PRESET, customization.activePreset.id)
            .putString(KEY_VIDEO_SHADER_LAYERS, ShaderLayer.encode(customization.layers))
            .putString(KEY_VIDEO_SHADER_SAVED_LOOKS, encodeSavedShaderLooks(customization.savedLooks))
            .putFloat(KEY_VIDEO_SHADERS_SHARPNESS, customization.sharpness)
            .putFloat(KEY_VIDEO_SHADERS_CONTRAST, customization.contrast)
            .putFloat(KEY_VIDEO_SHADERS_BRIGHTNESS, customization.brightness)
            .putFloat(KEY_VIDEO_SHADERS_SATURATION, customization.saturation)
            .putFloat(KEY_VIDEO_SHADERS_HIGHLIGHTS, customization.highlights)
            // One of them under the old key too, for the same older builds.
            .putString(KEY_VIDEO_SHADERS_CUSTOM_CODE, customization.legacyCustomSource)
            .putString(KEY_VIDEO_SHADER_CUSTOM_LIST, encodeCustomShaders(customization.customShaders))
            .apply()
        _videoShaders.value = customization
    }

    /** What the video feeds show. Read by the feeds, written by the Video feed page. */
    private fun readVideoFeed(): VideoFeedCustomization = VideoFeedCustomization(
        showPosts = prefs.getBoolean(KEY_VIDEO_FEED_POSTS, true),
        showLive = prefs.getBoolean(KEY_VIDEO_FEED_LIVE, true),
        hideWatchedOnHome = prefs.getBoolean(KEY_VIDEO_FEED_HIDE_WATCHED_HOME, false),
        showExplore = prefs.getBoolean(KEY_VIDEO_FEED_EXPLORE, true),
        hideRestricted = prefs.getBoolean(KEY_VIDEO_FEED_HIDE_RESTRICTED, false),
        showPeople = prefs.getBoolean(KEY_VIDEO_FEED_PEOPLE, true),
        showTimePicker = prefs.getBoolean(KEY_VIDEO_FEED_TIME, true),
        showWatchedElsewhere = prefs.getBoolean(KEY_VIDEO_FEED_ELSEWHERE, true),
    )

    fun setVideoFeed(customization: VideoFeedCustomization) {
        prefs.edit()
            .putBoolean(KEY_VIDEO_FEED_POSTS, customization.showPosts)
            .putBoolean(KEY_VIDEO_FEED_LIVE, customization.showLive)
            .putBoolean(KEY_VIDEO_FEED_HIDE_WATCHED_HOME, customization.hideWatchedOnHome)
            .putBoolean(KEY_VIDEO_FEED_EXPLORE, customization.showExplore)
            .putBoolean(KEY_VIDEO_FEED_HIDE_RESTRICTED, customization.hideRestricted)
            .putBoolean(KEY_VIDEO_FEED_PEOPLE, customization.showPeople)
            .putBoolean(KEY_VIDEO_FEED_TIME, customization.showTimePicker)
            .putBoolean(KEY_VIDEO_FEED_ELSEWHERE, customization.showWatchedElsewhere)
            .apply()
        _videoFeed.value = customization
    }

    /**
     * How Koda opens and how its navigation bar behaves. Read by Home and
     * written by the Settings page, each through its own instance.
     */
    private fun readHomeNavigation(): HomeNavigationCustomization = HomeNavigationCustomization(
        startTab = StartTab.fromId(prefs.getString(KEY_START_TAB, null)),
        startMode = StartMode.fromId(prefs.getString(KEY_START_MODE, null)),
        tabLabels = NavTabLabels.fromId(prefs.getString(KEY_NAV_TAB_LABELS, null)),
        barHidesOnScroll = prefs.getBoolean(KEY_NAV_BAR_HIDES_ON_SCROLL, true),
        joinsMiniPlayer = prefs.getBoolean(KEY_LIQUID_NAVIGATION, true),
        showGreeting = prefs.getBoolean(KEY_HOME_GREETING, true),
        mixNames = prefs.getBoolean(KEY_HOME_MIX_NAMES, true),
        alwaysShowDownloads = prefs.getBoolean(KEY_HOME_ALWAYS_DOWNLOADS, false),
        searchOpensKeyboard = prefs.getBoolean(KEY_SEARCH_OPENS_KEYBOARD, true),
        hiddenHomeSections = HomeSection.fromIds(prefs.getString(KEY_HOME_HIDDEN_SECTIONS, null)),
        hiddenLibraryTabs = prefs.getString(KEY_LIBRARY_HIDDEN_TABS, null).orEmpty()
            .split(',').filterTo(LinkedHashSet()) { it.isNotBlank() },
    )

    fun setHomeNavigation(customization: HomeNavigationCustomization) {
        prefs.edit()
            .putString(KEY_START_TAB, customization.startTab.id)
            .putString(KEY_START_MODE, customization.startMode.id)
            .putString(KEY_NAV_TAB_LABELS, customization.tabLabels.id)
            .putBoolean(KEY_NAV_BAR_HIDES_ON_SCROLL, customization.barHidesOnScroll)
            .putBoolean(KEY_LIQUID_NAVIGATION, customization.joinsMiniPlayer)
            .putBoolean(KEY_HOME_GREETING, customization.showGreeting)
            .putBoolean(KEY_HOME_MIX_NAMES, customization.mixNames)
            .putBoolean(KEY_HOME_ALWAYS_DOWNLOADS, customization.alwaysShowDownloads)
            .putBoolean(KEY_SEARCH_OPENS_KEYBOARD, customization.searchOpensKeyboard)
            .putString(KEY_HOME_HIDDEN_SECTIONS, customization.hiddenHomeSections.joinToString(",") { it.id })
            .putString(KEY_LIBRARY_HIDDEN_TABS, customization.hiddenLibraryTabs.joinToString(","))
            .apply()
        _homeNavigation.value = customization
    }

    /**
     * Put Koda in the mode the user asked it to open in. Called once, by a
     * fresh launch from the launcher, and never while Local only is on, where
     * video mode has nothing to show.
     */
    fun applyStartMode() {
        if (getLocalOnlyModePreference()) return
        when (readHomeNavigation().startMode) {
            StartMode.LAST -> Unit
            StartMode.MUSIC -> if (getVideoModePreference()) setVideoMode(false)
            StartMode.VIDEO -> if (!getVideoModePreference()) setVideoMode(true)
        }
    }

    /**
     * The tab Home opens on: the user's chosen start screen, or the last one
     * they were on. The Library sits at a different index in each mode.
     */
    fun getStartHomeTab(videoMode: Boolean): Int = when (readHomeNavigation().startTab) {
        StartTab.LAST -> getLastHomeTab(videoMode)
        StartTab.HOME -> 0
        StartTab.SEARCH -> 1
        StartTab.LIBRARY -> if (videoMode) VideoHomeDestination.LIBRARY.tabId else 2
    }

    /** Root Home destination restored after Koda is recreated. */
    fun getLastHomeTab(videoMode: Boolean): Int {
        val key = if (videoMode) KEY_LAST_VIDEO_TAB else KEY_LAST_MUSIC_TAB
        val lastValidTab = if (videoMode) 3 else 2
        return prefs.getInt(key, 0).coerceIn(0, lastValidTab)
    }

    /** Music and video keep separate positions because their tab sets differ. */
    fun setLastHomeTab(videoMode: Boolean, tab: Int) {
        val key = if (videoMode) KEY_LAST_VIDEO_TAB else KEY_LAST_MUSIC_TAB
        val lastValidTab = if (videoMode) 3 else 2
        prefs.edit().putInt(key, tab.coerceIn(0, lastValidTab)).apply()
    }

    /**
     * Get the stored home mode toggle preference. Defaults to true (the
     * music/video switch is shown in the Home screen top bar).
     */
    private fun getHomeModeToggleEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_HOME_MODE_TOGGLE_ENABLED, true)
    }

    /**
     * Save home mode toggle preference and update the flow.
     */
    fun setHomeModeToggleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HOME_MODE_TOGGLE_ENABLED, enabled).apply()
        _homeModeToggleEnabled.value = enabled
    }

    private fun getVideoHomeConfiguration(): VideoHomeConfiguration {
        val defaults = VideoHomeDestination.defaultOrder
        val storedOrder = prefs.getString(KEY_VIDEO_HOME_DESTINATION_ORDER, null)
            ?.split(',')
            .orEmpty()
            .mapNotNull(VideoHomeDestination::fromStorageId)
            .distinct()
        val order = storedOrder + defaults.filterNot { it in storedOrder }

        val visible = prefs.getStringSet(KEY_VIDEO_HOME_VISIBLE_DESTINATIONS, null)
            ?.mapNotNull(VideoHomeDestination::fromStorageId)
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: defaults.toSet()

        return VideoHomeConfiguration(
            recommendationsEnabled = prefs.getBoolean(KEY_VIDEO_RECOMMENDATIONS_ENABLED, true),
            destinationOrder = order,
            visibleDestinations = visible,
        )
    }

    /** Hide the network recommendation feed without removing Home itself. */
    fun setVideoRecommendationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIDEO_RECOMMENDATIONS_ENABLED, enabled).apply()
        _videoHomeConfiguration.value = getVideoHomeConfiguration()
    }

    /** Fresh read for HomeViewModel's fetch and pagination gates. */
    fun areVideoRecommendationsEnabled(): Boolean =
        getVideoHomeConfiguration().recommendationsEnabled

    /** Keep at least one destination visible so the navigation shell remains usable. */
    fun setVideoHomeDestinationVisible(destination: VideoHomeDestination, visible: Boolean) {
        val current = getVideoHomeConfiguration().visibleDestinations
        val updated = if (visible) current + destination else current - destination
        if (updated.isEmpty()) return
        prefs.edit().putStringSet(
            KEY_VIDEO_HOME_VISIBLE_DESTINATIONS,
            updated.mapTo(mutableSetOf()) { it.storageId }
        ).apply()
        _videoHomeConfiguration.value = getVideoHomeConfiguration()
    }

    /** Move one destination by one place; hidden destinations keep their relative order. */
    fun moveVideoHomeDestination(destination: VideoHomeDestination, delta: Int) {
        if (delta == 0) return
        val order = getVideoHomeConfiguration().destinationOrder.toMutableList()
        val from = order.indexOf(destination)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, order.lastIndex)
        if (to == from) return
        order.add(to, order.removeAt(from))
        prefs.edit().putString(
            KEY_VIDEO_HOME_DESTINATION_ORDER,
            order.joinToString(",") { it.storageId }
        ).apply()
        _videoHomeConfiguration.value = getVideoHomeConfiguration()
    }

    /**
     * Get the stored player style preference. Defaults to EDITORIAL.
     *
     * The fallback in the catch is the same constant as the default on purpose:
     * an unreadable stored value should land where a fresh install does, not on
     * a different style than the one someone who never chose would get.
     */
    private fun getPlayerStylePreference(): PlayerStyle {
        val styleName = prefs.getString(KEY_PLAYER_STYLE, PlayerStyle.EDITORIAL.name)
        return try {
            PlayerStyle.valueOf(styleName ?: PlayerStyle.EDITORIAL.name)
        } catch (e: IllegalArgumentException) {
            PlayerStyle.EDITORIAL
        }
    }
    
    /**
     * Save player style preference and update the flow.
     */
    fun setPlayerStyle(style: PlayerStyle) {
        prefs.edit().putString(KEY_PLAYER_STYLE, style.name).apply()
        _playerStyle.value = style
    }
    
    /**
     * Get the stored save video history preference. Defaults to true (save history).
     */
    private fun getSaveVideoHistoryPreference(): Boolean {
        return prefs.getBoolean(KEY_SAVE_VIDEO_HISTORY, true)
    }
    
    /**
     * Fresh read of the save-history preference straight from SharedPreferences.
     * ViewModels hold their own ThemePreferences instances, so their StateFlow
     * copy goes stale when the toggle is flipped through another instance
     * (e.g. the settings screen) — use this at decision time instead.
     */
    fun isSaveVideoHistoryEnabled(): Boolean = getSaveVideoHistoryPreference()

    /**
     * Save video history preference and update the flow.
     */
    fun setSaveVideoHistory(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_VIDEO_HISTORY, enabled).apply()
        _saveVideoHistory.value = enabled
    }
    
    /**
     * Toggle save video history setting.
     */
    fun toggleSaveVideoHistory() {
        setSaveVideoHistory(!_saveVideoHistory.value)
    }

    /**
     * Whether songs that play are written to the local listening history.
     *
     * Separate from [getSaveVideoHistoryPreference], which governs the YouTube
     * account's watch history: this one is device-local, works signed out, and
     * feeds the listening history screen, the recently-played rail, the Library
     * "Most played" sort and the taste profile behind recommendations. Turning
     * it off stops all of those growing; it does not erase what is already
     * recorded, which is what Clear history is for.
     */
    private fun getSaveMusicHistoryPreference(): Boolean {
        return prefs.getBoolean(KEY_SAVE_MUSIC_HISTORY, true)
    }

    /**
     * Fresh read of the listening-history preference. Same reasoning as
     * [isSaveVideoHistoryEnabled]: PlayerViewModel holds its own
     * ThemePreferences and decides at playback time, long after the settings
     * screen wrote through a different instance.
     */
    fun isSaveMusicHistoryEnabled(): Boolean = getSaveMusicHistoryPreference()

    fun setSaveMusicHistory(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_MUSIC_HISTORY, enabled).apply()
        _saveMusicHistory.value = enabled
    }

    /**
     * The sync threshold: how long a song has to be heard, or a video played,
     * before it goes to the signed-in account's YouTube history (issue #382).
     * The default of 15 seconds is what songs always waited; videos and Shorts
     * keep their own shorter waits (10 and 5 seconds) unless this is shorter
     * still. A fresh read, for the service and the video player at decision
     * time; an unknown stored value falls back to the default.
     */
    fun getYouTubeSyncThresholdSeconds(): Int =
        prefs.getInt(KEY_YOUTUBE_SYNC_THRESHOLD, DEFAULT_YOUTUBE_SYNC_THRESHOLD_SECONDS)
            .takeIf { it in YOUTUBE_SYNC_THRESHOLDS } ?: DEFAULT_YOUTUBE_SYNC_THRESHOLD_SECONDS

    fun getYouTubeSyncThresholdMs(): Long = getYouTubeSyncThresholdSeconds() * 1_000L

    fun setYouTubeSyncThresholdSeconds(seconds: Int) {
        val value = seconds.takeIf { it in YOUTUBE_SYNC_THRESHOLDS } ?: DEFAULT_YOUTUBE_SYNC_THRESHOLD_SECONDS
        prefs.edit().putInt(KEY_YOUTUBE_SYNC_THRESHOLD, value).apply()
        _youTubeSyncThresholdSeconds.value = value
    }

    /**
     * Whether download progress may ask to be promoted to a Live Update.
     * Defaults on, but is inert below API 36 (see [SUPPORTS_LIVE_UPDATES]).
     */
    private fun getLiveDownloadUpdatesPreference(): Boolean {
        return SUPPORTS_LIVE_UPDATES && prefs.getBoolean(KEY_LIVE_DOWNLOAD_UPDATES, true)
    }

    fun setLiveDownloadUpdates(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_DOWNLOAD_UPDATES, enabled).apply()
        _liveDownloadUpdates.value = enabled && SUPPORTS_LIVE_UPDATES
    }

    /**
     * Whether music playback may ask to be promoted to a Live Update. Off by
     * default - see [isLivePlaybackUpdatesEnabled] - and inert below API 36.
     */
    private fun getLivePlaybackUpdatesPreference(): Boolean {
        return SUPPORTS_LIVE_UPDATES && prefs.getBoolean(KEY_LIVE_PLAYBACK_UPDATES, false)
    }

    fun setLivePlaybackUpdates(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_PLAYBACK_UPDATES, enabled).apply()
        _livePlaybackUpdates.value = enabled && SUPPORTS_LIVE_UPDATES
    }

    /**
     * Get the stored Shorts experience preference. Defaults to false: the Home
     * shelf stays hidden and Shorts found elsewhere use the ordinary video
     * player until the user deliberately opts into the endless swipe player.
     */
    private fun getShortsEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_SHORTS_ENABLED, false)
    }

    /**
     * Fresh read of the Shorts preference straight from SharedPreferences —
     * ViewModels hold their own ThemePreferences instances, so their StateFlow
     * copy goes stale when the toggle flips through the settings screen.
     */
    fun isShortsEnabled(): Boolean = getShortsEnabledPreference()

    /**
     * Save the Home shelf / swipe-player preference and update the flow.
     */
    fun setShortsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHORTS_ENABLED, enabled).apply()
        _shortsEnabled.value = enabled
    }

    fun setShortsHardBlock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHORTS_HARD_BLOCK, enabled).apply()
        _shortsHardBlock.value = enabled
    }

    /** "" follows the device; otherwise an ISO 3166 alpha-2 code. */
    fun setContentRegion(code: String) {
        val value = code.trim().uppercase().takeIf { it.length == 2 }.orEmpty()
        prefs.edit().putString(KEY_CONTENT_REGION, value).apply()
        _contentRegion.value = value
    }

    /**
     * Get the Shorts action buttons the user chose to hide (ids from
     * SHORTS_ACTION_OPTIONS). Defaults to empty: all buttons visible.
     */
    private fun getShortsHiddenActionsPreference(): Set<String> {
        return prefs.getStringSet(KEY_SHORTS_HIDDEN_ACTIONS, emptySet()) ?: emptySet()
    }

    /**
     * Save which Shorts action buttons are hidden and update the flow.
     */
    fun setShortsHiddenActions(hidden: Set<String>) {
        prefs.edit().putStringSet(KEY_SHORTS_HIDDEN_ACTIONS, hidden).apply()
        _shortsHiddenActions.value = hidden
    }

    /**
     * Get the stored timed comments preference. Defaults to false (off).
     */
    private fun getTimedCommentsEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_TIMED_COMMENTS_ENABLED, false)
    }

    /**
     * Save timed comments preference and update the flow.
     */
    fun isReturnDislikeEnabled(): Boolean = prefs.getBoolean(KEY_RETURN_DISLIKE, false)

    fun setReturnDislike(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RETURN_DISLIKE, enabled).apply()
        _returnDislike.value = enabled
    }

    fun setTimedCommentsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TIMED_COMMENTS_ENABLED, enabled).apply()
        _timedCommentsEnabled.value = enabled
    }
    
    /**
     * Get the stored Wi-Fi (unmetered) video quality. Falls back to the
     * legacy single-quality key so an upgrade keeps the user's old choice,
     * then to 1080p, matching the player's historical hardcoded pick.
     */
    private fun getVideoQualityWifiPreference(): String {
        return prefs.getString(KEY_VIDEO_QUALITY_WIFI, null)
            ?: prefs.getString(KEY_DEFAULT_VIDEO_QUALITY, null)
            ?: DEFAULT_VIDEO_QUALITY_WIFI
    }

    /**
     * Get the stored mobile-data (metered) video quality. A legacy
     * single-quality choice seeds this too — the split must not silently
     * change what an existing user sees — and only fresh installs get the
     * data-friendlier 720p default.
     */
    private fun getVideoQualityMobilePreference(): String {
        return prefs.getString(KEY_VIDEO_QUALITY_MOBILE, null)
            ?: prefs.getString(KEY_DEFAULT_VIDEO_QUALITY, null)
            ?: DEFAULT_VIDEO_QUALITY_MOBILE
    }

    /**
     * Fresh read of the default video quality for the current network,
     * straight from SharedPreferences. The video player VMs hold their own
     * ThemePreferences instances, so their StateFlow copies go stale when
     * Settings changes a value — use this at playback time instead.
     */
    fun getDefaultVideoQuality(): String =
        if (isNetworkMetered(appContext)) getVideoQualityMobilePreference()
        else getVideoQualityWifiPreference()

    /**
     * Save the Wi-Fi video quality preference and update the flow.
     */
    fun setVideoQualityWifi(quality: String) {
        prefs.edit().putString(KEY_VIDEO_QUALITY_WIFI, quality).apply()
        _videoQualityWifi.value = quality
    }

    /**
     * Save the mobile-data video quality preference and update the flow.
     */
    fun setVideoQualityMobile(quality: String) {
        prefs.edit().putString(KEY_VIDEO_QUALITY_MOBILE, quality).apply()
        _videoQualityMobile.value = quality
    }

    private fun getPreferHdrPreference(): Boolean =
        prefs.getBoolean(KEY_PREFER_HDR, false)

    fun isPreferHdrEnabled(): Boolean = getPreferHdrPreference()

    fun setPreferHdr(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PREFER_HDR, enabled).apply()
        _preferHdr.value = enabled
    }

    /**
     * Smooth motion (video frame interpolation) is available: the player is
     * built with its effect graph and its settings panel shows the switch
     * ([isFrameInterpolationPlayerOn]). Off by default and only ever turned on
     * through its warning dialog; read fresh by the video player.
     */
    fun isFrameInterpolationEnabled(): Boolean =
        prefs.getBoolean(KEY_FRAME_INTERPOLATION, false)

    /** Turning it on here also turns the player's switch on, so it starts working at once. */
    fun setFrameInterpolation(enabled: Boolean) {
        prefs.edit().apply {
            putBoolean(KEY_FRAME_INTERPOLATION, enabled)
            if (enabled) putBoolean(KEY_FRAME_INTERPOLATION_PLAYER_ON, true)
        }.apply()
        _frameInterpolation.value = enabled
        if (enabled) _frameInterpolationPlayerOn.value = true
    }

    /**
     * The switch in the video player's settings panel: whether an available
     * Smooth motion draws frames. Changes take effect within a poll, without
     * rebuilding the player; read fresh by the video player.
     */
    fun isFrameInterpolationPlayerOn(): Boolean =
        prefs.getBoolean(KEY_FRAME_INTERPOLATION_PLAYER_ON, true)

    fun setFrameInterpolationPlayerOn(on: Boolean) {
        prefs.edit().putBoolean(KEY_FRAME_INTERPOLATION_PLAYER_ON, on).apply()
        _frameInterpolationPlayerOn.value = on
    }

    /**
     * The most Smooth motion may output: 60 or 120 (frozen stored values).
     * The screen's own fastest mode caps it further, so 120 on a 90 Hz phone
     * means 90. Read fresh by the video player.
     */
    fun getFrameInterpolationMaxFps(): Int =
        if (prefs.getInt(KEY_FRAME_INTERPOLATION_MAX_FPS, FRAME_INTERPOLATION_FPS_HIGH) <= FRAME_INTERPOLATION_FPS_LOW) {
            FRAME_INTERPOLATION_FPS_LOW
        } else {
            FRAME_INTERPOLATION_FPS_HIGH
        }

    fun setFrameInterpolationMaxFps(fps: Int) {
        val stored = if (fps <= FRAME_INTERPOLATION_FPS_LOW) FRAME_INTERPOLATION_FPS_LOW else FRAME_INTERPOLATION_FPS_HIGH
        prefs.edit().putInt(KEY_FRAME_INTERPOLATION_MAX_FPS, stored).apply()
        _frameInterpolationMaxFps.value = stored
    }

    private fun getCaptionTextSizePreference(): Float =
        captionTextScaleFromStored(prefs.all[KEY_CAPTION_TEXT_SIZE])

    private fun getCaptionTextColorPreference(): CaptionTextColor =
        prefs.getString(KEY_CAPTION_TEXT_COLOR, null)
            ?.let { stored -> CaptionTextColor.entries.firstOrNull { it.name == stored } }
            ?: CaptionTextColor.WHITE

    private fun getCaptionBackgroundPreference(): CaptionBackground =
        prefs.getString(KEY_CAPTION_BACKGROUND, null)
            ?.let { stored -> CaptionBackground.entries.firstOrNull { it.name == stored } }
            ?: CaptionBackground.TRANSLUCENT

    fun setCaptionTextSize(size: Float) {
        val safeSize = size.coerceIn(CAPTION_TEXT_SCALE_MIN, CAPTION_TEXT_SCALE_MAX)
        prefs.edit().putFloat(KEY_CAPTION_TEXT_SIZE, safeSize).apply()
        _captionTextSize.value = safeSize
    }

    fun setCaptionTextColor(color: CaptionTextColor) {
        prefs.edit().putString(KEY_CAPTION_TEXT_COLOR, color.name).apply()
        _captionTextColor.value = color
    }

    fun setCaptionBackground(background: CaptionBackground) {
        prefs.edit().putString(KEY_CAPTION_BACKGROUND, background.name).apply()
        _captionBackground.value = background
    }

    fun setCaptionsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAPTIONS_ENABLED, enabled).apply()
        _captionsEnabled.value = enabled
    }

    /** Fresh pref read for non-composable decision points (ViewModel workers). */
    fun isCaptionsEnabled(): Boolean = prefs.getBoolean(KEY_CAPTIONS_ENABLED, false)

    fun getCaptionLanguageCode(): String? = prefs.getString(KEY_CAPTION_LANGUAGE_CODE, null)

    /** The language captions were last auto-translated into; it leads that menu. */
    fun getCaptionTranslationLanguage(): String? = prefs.getString(KEY_CAPTION_TRANSLATION_LANGUAGE, null)

    fun setCaptionTranslationLanguage(languageCode: String) {
        prefs.edit().putString(KEY_CAPTION_TRANSLATION_LANGUAGE, languageCode).apply()
    }

    fun setCaptionLanguageCode(languageCode: String?) {
        if (languageCode == null) {
            prefs.edit().remove(KEY_CAPTION_LANGUAGE_CODE).apply()
        } else {
            prefs.edit().putString(KEY_CAPTION_LANGUAGE_CODE, languageCode).apply()
        }
    }

    // ---------------- Subscriptions ----------------

    private fun getSubscriptionSourcePreference(): String =
        prefs.getString(KEY_SUBSCRIPTION_SOURCE, SUBSCRIPTIONS_AUTO) ?: SUBSCRIPTIONS_AUTO

    private fun getSubscribeTargetPreference(): String =
        prefs.getString(KEY_SUBSCRIBE_TARGET, SUBSCRIPTIONS_AUTO) ?: SUBSCRIPTIONS_AUTO

    private fun getFastSubscriptionFeedPreference(): Boolean =
        prefs.getBoolean(KEY_FAST_SUBSCRIPTION_FEED, true)

    /** Which subscription lists the Subscriptions tab shows. */
    fun setSubscriptionSource(source: String) {
        prefs.edit().putString(KEY_SUBSCRIPTION_SOURCE, source).apply()
        _subscriptionSource.value = source
    }

    /** Where a Subscribe tap writes: device, YouTube account, or both. */
    fun setSubscribeTarget(target: String) {
        prefs.edit().putString(KEY_SUBSCRIBE_TARGET, target).apply()
        _subscribeTarget.value = target
    }

    /**
     * Fast refresh builds the local feed from each channel's Atom feed:
     * roughly a twentieth of the data, exact upload times, but no duration or
     * live badge. Off means a full channel fetch per channel, which restores
     * those at a real cost on a large subscription list.
     */
    fun subscriptionRefreshMinutes(): Int = prefs.getInt(KEY_SUBS_REFRESH_MINUTES, SUBS_REFRESH_ON_OPEN)

    fun setSubscriptionRefreshMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_SUBS_REFRESH_MINUTES, minutes).apply()
        _subscriptionRefresh.value = minutes
    }

    fun setFastSubscriptionFeed(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FAST_SUBSCRIPTION_FEED, enabled).apply()
        _fastSubscriptionFeed.value = enabled
    }

    /** Fresh read for ViewModels deciding at tap time. */
    fun currentSubscribeTarget(): String = getSubscribeTargetPreference()

    /** Fresh read for ViewModels deciding at refresh time. */
    fun currentSubscriptionSource(): String = getSubscriptionSourcePreference()

    /** Fresh read for ViewModels deciding at refresh time. */
    fun isFastSubscriptionFeedEnabled(): Boolean = getFastSubscriptionFeedPreference()

    // ---------------- Bug reporting ----------------

    /**
     * Whether the bug reporter's log filter offers "everything" (debug-level
     * lines) or stops at warnings. Sheet-persisted like download video quality
     * rather than a settings page row: it belongs to the report flow, and the
     * choice only ever matters inside it.
     */
    fun getReportVerboseLogs(): Boolean = prefs.getBoolean(KEY_REPORT_VERBOSE_LOGS, false)

    fun setReportVerboseLogs(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REPORT_VERBOSE_LOGS, enabled).apply()
    }

    private fun getMusicQualityWifiPreference(): String {
        return prefs.getString(KEY_MUSIC_QUALITY_WIFI, DEFAULT_MUSIC_QUALITY)
            ?: DEFAULT_MUSIC_QUALITY
    }

    private fun getMusicQualityMobilePreference(): String {
        return prefs.getString(KEY_MUSIC_QUALITY_MOBILE, DEFAULT_MUSIC_QUALITY)
            ?: DEFAULT_MUSIC_QUALITY
    }

    /**
     * Save the Wi-Fi music quality preference and update the flow.
     */
    fun setMusicQualityWifi(quality: String) {
        prefs.edit().putString(KEY_MUSIC_QUALITY_WIFI, quality).apply()
        _musicQualityWifi.value = quality
    }

    /**
     * Save the mobile-data music quality preference and update the flow.
     */
    fun setMusicQualityMobile(quality: String) {
        prefs.edit().putString(KEY_MUSIC_QUALITY_MOBILE, quality).apply()
        _musicQualityMobile.value = quality
    }

    private fun getSpotlightHomePreference(): Boolean {
        return prefs.getBoolean(KEY_SPOTLIGHT_HOME, false)
    }

    /**
     * Save the Spotlight home opt-in and update the flow. Off by default: the
     * classic Home stays what an upgrading user and a first run both get.
     */
    fun setSpotlightHome(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPOTLIGHT_HOME, enabled).apply()
        _spotlightHome.value = enabled
    }

    private fun getUiScalePreference(): Float =
        uiScaleFromStored(prefs.all[KEY_UI_SCALE])

    /**
     * Off until asked for. This is the only third-party service the app
     * contacts, so it is not something to switch on for someone.
     */
    private fun getSponsorBlockEnabledPreference(): Boolean =
        prefs.getBoolean(KEY_SPONSORBLOCK_ENABLED, false)

    private fun getSponsorBlockActionsPreference(): Map<SponsorCategory, SegmentAction> =
        decodeSegmentActions(prefs.getString(KEY_SPONSORBLOCK_ACTIONS, null))

    private fun getSponsorBlockShowOnSeekBarPreference(): Boolean =
        prefs.getBoolean(KEY_SPONSORBLOCK_SEEKBAR, true)

    private fun getSponsorBlockNoticePreference(): Boolean =
        prefs.getBoolean(KEY_SPONSORBLOCK_NOTICE, true)

    private fun getSponsorBlockMinDurationPreference(): Long =
        prefs.getLong(KEY_SPONSORBLOCK_MIN_DURATION, 0L)
            .coerceIn(0L, SPONSORBLOCK_MAX_MIN_DURATION_MS)

    fun setSponsorBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_ENABLED, enabled).apply()
        _sponsorBlockEnabled.value = enabled
    }

    fun setSponsorBlockAction(category: SponsorCategory, action: SegmentAction) {
        val updated = _sponsorBlockActions.value.toMutableMap().apply { put(category, action) }
        prefs.edit().putString(KEY_SPONSORBLOCK_ACTIONS, encodeSegmentActions(updated)).apply()
        _sponsorBlockActions.value = updated
    }

    fun resetSponsorBlockActions() {
        val defaults = SponsorCategory.defaultActions()
        prefs.edit().putString(KEY_SPONSORBLOCK_ACTIONS, encodeSegmentActions(defaults)).apply()
        _sponsorBlockActions.value = defaults
    }

    fun setSponsorBlockShowOnSeekBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_SEEKBAR, enabled).apply()
        _sponsorBlockShowOnSeekBar.value = enabled
    }

    fun setSponsorBlockNotice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_NOTICE, enabled).apply()
        _sponsorBlockNotice.value = enabled
    }

    fun setSponsorBlockMinDurationMs(durationMs: Long) {
        val safe = durationMs.coerceIn(0L, SPONSORBLOCK_MAX_MIN_DURATION_MS)
        prefs.edit().putLong(KEY_SPONSORBLOCK_MIN_DURATION, safe).apply()
        _sponsorBlockMinDurationMs.value = safe
    }

    /** Fresh read for the player, which must not use this instance's stale flow. */
    fun isSponsorBlockEnabled(): Boolean = getSponsorBlockEnabledPreference()

    fun sponsorBlockActionsNow(): Map<SponsorCategory, SegmentAction> =
        getSponsorBlockActionsPreference()

    /**
     * Save the interface scale and update the flow.
     *
     * Coerced on the way in as well as on the way out: the slider is the only
     * writer today, but a restored backup carries whatever the device that
     * wrote it allowed, and a value outside the range would reach
     * [androidx.compose.ui.unit.Density] unchecked.
     */
    fun setUiScale(scale: Float) {
        val safeScale = scale.coerceIn(UI_SCALE_MIN, UI_SCALE_MAX)
        prefs.edit().putFloat(KEY_UI_SCALE, safeScale).apply()
        _uiScale.value = safeScale
    }

    private fun getNonExpressiveNavigationBarPreference(): Boolean {
        return prefs.getBoolean(KEY_NON_EXPRESSIVE_NAVIGATION_BAR, false)
    }

    /**
     * Opt into Material 3's standard non-expressive navigation bar. The existing
     * expressive floating toolbar remains the default for new and upgrading
     * users, and this preference intentionally is not part of onboarding.
     */
    fun setNonExpressiveNavigationBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NON_EXPRESSIVE_NAVIGATION_BAR, enabled).apply()
        _nonExpressiveNavigationBar.value = enabled
    }

    /**
     * Whether a phone turns the app with the device. Off by default so an
     * upgrading install stays portrait as it always was; large screens rotate
     * regardless (see `ui/theme/WindowLayout.kt`), because Android 16 ignores
     * orientation locks there anyway and a tablet held sideways is its normal
     * posture rather than an accident. The system rotation lock still wins.
     */
    private fun getRotateWithDevicePreference(): Boolean =
        prefs.getBoolean(KEY_ROTATE_WITH_DEVICE, false)

    fun setRotateWithDevice(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ROTATE_WITH_DEVICE, enabled).apply()
        _rotateWithDevice.value = enabled
    }

    /**
     * Default quality for video downloads. See [currentDownloadVideoQuality]
     * for the semantics; this instance pair serves the download sheet, which
     * preselects from it and writes it back through its "remember" toggle.
     */
    fun getDownloadVideoQuality(): String =
        prefs.getString(KEY_DOWNLOAD_VIDEO_QUALITY, VIDEO_QUALITY_AUTO) ?: VIDEO_QUALITY_AUTO

    fun setDownloadVideoQuality(quality: String) {
        prefs.edit().putString(KEY_DOWNLOAD_VIDEO_QUALITY, quality).apply()
    }

    private fun getPrivateDownloadsEnabledPreference(): Boolean =
        prefs.getBoolean(KEY_PRIVATE_DOWNLOADS, false)

    fun setPrivateDownloadsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVATE_DOWNLOADS, enabled).apply()
        _privateDownloadsEnabled.value = enabled
    }

    /**
     * Whether the video player loops the current video (repeat) instead of
     * auto-playing the next related one. Sticks across videos and app
     * restarts. Defaults to off, i.e. auto-play.
     */
    fun isVideoRepeatEnabled(): Boolean = prefs.getBoolean(KEY_VIDEO_REPEAT, false)

    fun setVideoRepeatEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIDEO_REPEAT, enabled).apply()
    }

    /**
     * Whether a finished video may advance to the next playlist or related
     * item. Defaults to on to preserve the player's historical behaviour.
     * Loop is governed by the same end-of-video master switch in the player,
     * so disabling autoplay also disables repeat there.
     */
    fun isVideoAutoplayEnabled(): Boolean = prefs.getBoolean(KEY_VIDEO_AUTOPLAY, true)

    fun setVideoAutoplayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIDEO_AUTOPLAY, enabled).apply()
    }

    /**
     * The video playback rate the user last picked in the player sheet,
     * re-applied to the next video instead of resetting to 1x. Stored like
     * repeat/autoplay: read once when a video starts, written when the user
     * changes it in the player itself, so there is no Settings UI for it.
     * Live broadcasts always play at 1x and never overwrite the stored value.
     */
    fun getVideoPlaybackSpeed(): Float =
        prefs.getFloat(KEY_VIDEO_PLAYBACK_SPEED, 1f).coerceIn(0.25f, MAX_PLAYBACK_SPEED)

    fun setVideoPlaybackSpeed(speed: Float) {
        prefs.edit()
            .putFloat(KEY_VIDEO_PLAYBACK_SPEED, speed.coerceIn(0.25f, MAX_PLAYBACK_SPEED))
            .apply()
    }

    /**
     * Screen brightness (0..1) the user last dialed in with the fullscreen
     * brightness drag, re-applied the next time a video goes fullscreen.
     * [VIDEO_BRIGHTNESS_UNSET] means it was never set, so the window should
     * keep following the system brightness.
     */
    fun getVideoBrightness(): Float =
        prefs.getFloat(KEY_VIDEO_BRIGHTNESS, VIDEO_BRIGHTNESS_UNSET)

    fun setVideoBrightness(value: Float) {
        prefs.edit().putFloat(KEY_VIDEO_BRIGHTNESS, value.coerceIn(0f, 1f)).apply()
    }

    /**
     * Whether the fullscreen brightness drag should carry over to the next
     * fullscreen video (default). Off, every video reopens at the system
     * brightness and the gesture's level dies with the surface. The stored
     * level itself is kept either way so turning the setting back on restores
     * what the user last dialed in.
     */
    fun getRememberVideoBrightness(): Boolean =
        prefs.getBoolean(KEY_REMEMBER_VIDEO_BRIGHTNESS, true)

    fun setRememberVideoBrightness(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMEMBER_VIDEO_BRIGHTNESS, enabled).apply()
        _rememberVideoBrightness.value = enabled
    }

    fun getPipButtons(): String =
        prefs.getString(KEY_PIP_BUTTONS, PIP_BUTTONS_VIDEOS)
            ?.takeIf { it == PIP_BUTTONS_VIDEOS || it == PIP_BUTTONS_SEEK }
            ?: PIP_BUTTONS_VIDEOS

    fun setPipButtons(value: String) {
        if (value != PIP_BUTTONS_VIDEOS && value != PIP_BUTTONS_SEEK) return
        prefs.edit().putString(KEY_PIP_BUTTONS, value).apply()
        _pipButtons.value = value
    }

    /**
     * Touch feedback intensity for the whole app - one of the values
     * [com.ivor.ivormusic.util.HapticsLevel] writes via [toPref]. Every
     * haptic in the app routes through it, so this is the single switch.
     */
    private fun getHapticsLevelPreference(): String =
        prefs.getString(KEY_HAPTICS_LEVEL, com.ivor.ivormusic.util.HapticsLevel.DEFAULT)
            ?: com.ivor.ivormusic.util.HapticsLevel.DEFAULT

    fun setHapticsLevel(value: String) {
        prefs.edit().putString(KEY_HAPTICS_LEVEL, value).apply()
        _hapticsLevel.value = value
    }

    /**
     * Whether the background check may notify about new uploads from channels
     * followed on this device. Off by default: it is a battery-and-attention
     * commitment, and its periodic work is canceled while this is false.
     */
    fun getUploadNotificationsEnabled(): Boolean =
        // The uploads are videos, so nothing is checked for while those are off.
        areVideosEnabled(appContext) && getUploadNotificationsEnabledPreference()

    private fun getUploadNotificationsEnabledPreference(): Boolean =
        prefs.getBoolean(KEY_UPLOAD_NOTIFICATIONS_ENABLED, false)

    fun setUploadNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UPLOAD_NOTIFICATIONS_ENABLED, enabled).apply()
        _uploadNotificationsEnabled.value = enabled
    }

    /**
     * The folders left out of the device library.
     *
     * Koda's own music folder is one of them until the listener brings it back: its songs are
     * in the library as downloads already, and a scan finds the same files again under ids of
     * their own, so each was listed twice. Kept as a switch rather than written into the
     * stored set, so it also holds for somebody who chose folders before it existed, and for a
     * backup from then.
     */
    private fun getExcludedFoldersPreference(): Set<String> {
        val chosen = prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet()) ?: emptySet()
        return if (prefs.getBoolean(KEY_SCAN_KODA_MUSIC_FOLDER, false)) chosen
        else chosen + DownloadMediaType.MUSIC.sharedFolder
    }
    
    /**
     * Save excluded folders preference and update the flow.
     */
    fun setExcludedFolders(folders: Set<String>) {
        val own = DownloadMediaType.MUSIC.sharedFolder
        prefs.edit()
            .putStringSet(KEY_EXCLUDED_FOLDERS, folders - own)
            .putBoolean(KEY_SCAN_KODA_MUSIC_FOLDER, own !in folders)
            .apply()
        _excludedFolders.value = folders
    }
    
    /**
     * Add a folder to the excluded list.
     */
    fun addExcludedFolder(folderPath: String) {
        val current = _excludedFolders.value.toMutableSet()
        current.add(folderPath)
        setExcludedFolders(current)
    }
    
    fun removeExcludedFolder(folderPath: String) {
        val current = _excludedFolders.value.toMutableSet()
        current.remove(folderPath)
        setExcludedFolders(current)
    }
    
    // --- Cache Settings ---
    
    private fun getCacheEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_CACHE_ENABLED, true)
    }
    
    fun setCacheEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CACHE_ENABLED, enabled).apply()
        _cacheEnabled.value = enabled
    }
    
    private fun getVideoCacheEnabledPreference(): Boolean = prefs.getBoolean(KEY_VIDEO_CACHE_ENABLED, true)

    fun setVideoCacheEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIDEO_CACHE_ENABLED, enabled).apply()
        _videoCacheEnabled.value = enabled
    }

    private fun getShortsCacheEnabledPreference(): Boolean = prefs.getBoolean(KEY_SHORTS_CACHE_ENABLED, true)

    fun setShortsCacheEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHORTS_CACHE_ENABLED, enabled).apply()
        _shortsCacheEnabled.value = enabled
    }

    fun setShortsAutoAdvance(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHORTS_AUTO_ADVANCE, enabled).apply()
        _shortsAutoAdvance.value = enabled
    }

    private fun getPlaybackPreloadEnabledPreference(): Boolean = prefs.getBoolean(KEY_PLAYBACK_PRELOAD_ENABLED, true)

    fun setPlaybackPreloadEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYBACK_PRELOAD_ENABLED, enabled).apply()
        _playbackPreloadEnabled.value = enabled
    }

    private fun getMaxCacheSizeMbPreference(): Long {
        return prefs.getLong(KEY_MAX_CACHE_SIZE_MB, CacheManager.DEFAULT_CACHE_SIZE_MB)
            .coerceIn(CacheManager.MIN_CACHE_SIZE_MB, CacheManager.MAX_CACHE_SIZE_MB)
    }
    
    fun setMaxCacheSizeMb(sizeMb: Long) {
        // Clamped here rather than at the settings slider, because a restored
        // backup and a build with a different ceiling both write through this
        // one setter and neither passes a slider stop.
        val clamped = sizeMb.coerceIn(
            CacheManager.MIN_CACHE_SIZE_MB,
            CacheManager.MAX_CACHE_SIZE_MB
        )
        prefs.edit().putLong(KEY_MAX_CACHE_SIZE_MB, clamped).apply()
        _maxCacheSizeMb.value = clamped
    }
    
    // --- Queue Settings ---

    private fun getAutoLoadQueuePreference(): Boolean {
        return prefs.getBoolean(KEY_AUTO_LOAD_QUEUE, true)
    }

    /**
     * Fresh read of the auto-load-queue preference straight from
     * SharedPreferences — the player VM's StateFlow copy goes stale when the
     * toggle is flipped through the settings screen's own instance.
     */
    fun isAutoLoadQueueEnabled(): Boolean = getAutoLoadQueuePreference()

    fun setAutoLoadQueue(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_LOAD_QUEUE, enabled).apply()
        _autoLoadQueue.value = enabled
    }

    /** Fresh read, for the player deciding what to add: see [isAutoLoadQueueEnabled]. */
    fun isQueueSkipRecentEnabled(): Boolean = prefs.getBoolean(KEY_QUEUE_SKIP_RECENT, false)

    fun setQueueSkipRecent(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_QUEUE_SKIP_RECENT, enabled).apply()
        _queueSkipRecent.value = enabled
    }

    // --- Pitch ---

    /** Fresh read: whether the pitch control is offered, and so whether a stored pitch applies. */
    private fun readPlayerMenu(): PlayerMenuCustomization = PlayerMenuCustomization(
        order = PlayerMenuCustomization.orderFromIds(prefs.getString(KEY_PLAYER_MENU_ORDER, null)),
        hidden = PlayerMenuCustomization.itemsFromIds(prefs.getString(KEY_PLAYER_MENU_HIDDEN, null)).toSet(),
    )

    fun setPlayerMenu(menu: PlayerMenuCustomization) {
        prefs.edit()
            .putString(KEY_PLAYER_MENU_ORDER, menu.order.joinToString(",") { it.id })
            .putString(KEY_PLAYER_MENU_HIDDEN, menu.hidden.joinToString(",") { it.id })
            .apply()
        _playerMenu.value = menu
    }

    /** Read fresh by the service at the moment the app is swiped away. */
    fun isStopWhenCleared(): Boolean = prefs.getBoolean(KEY_STOP_WHEN_CLEARED, false)

    fun setStopWhenCleared(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STOP_WHEN_CLEARED, enabled).apply()
        _stopWhenCleared.value = enabled
    }

    fun isPitchControlEnabled(): Boolean = prefs.getBoolean(KEY_PITCH_CONTROL, false)

    /**
     * Turning the control off also puts the pitch back to normal: a shift the
     * listener can no longer see or undo would sound like a broken song.
     */
    fun setPitchControlEnabled(enabled: Boolean) {
        prefs.edit().apply {
            putBoolean(KEY_PITCH_CONTROL, enabled)
            if (!enabled) putInt(KEY_PLAYBACK_PITCH, 0)
        }.apply()
        _pitchControlEnabled.value = enabled
    }

    /** The stored pitch shift in semitones, whether or not the control is on. */
    fun getPlaybackPitchSemitones(): Int =
        prefs.getInt(KEY_PLAYBACK_PITCH, 0).coerceIn(MIN_PITCH_SEMITONES, MAX_PITCH_SEMITONES)

    fun setPlaybackPitchSemitones(semitones: Int) {
        prefs.edit()
            .putInt(KEY_PLAYBACK_PITCH, semitones.coerceIn(MIN_PITCH_SEMITONES, MAX_PITCH_SEMITONES))
            .apply()
    }

    // --- Crossfade Settings ---

    private fun getCrossfadeEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_CROSSFADE_ENABLED, true)
    }
    
    fun setCrossfadeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CROSSFADE_ENABLED, enabled).apply()
        _crossfadeEnabled.value = enabled
    }
    
    fun toggleCrossfadeEnabled() {
        setCrossfadeEnabled(!_crossfadeEnabled.value)
    }

    private fun getCrossfadeAutoPreference(): Boolean {
        return prefs.getBoolean(KEY_CROSSFADE_AUTO, true)
    }

    fun setCrossfadeAuto(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CROSSFADE_AUTO, enabled).apply()
        _crossfadeAuto.value = enabled
    }
    
    private fun getCrossfadeDurationPreference(): Int {
        return prefs.getInt(KEY_CROSSFADE_DURATION, 3000)
            .coerceIn(MIN_CROSSFADE_DURATION_MS, MAX_CROSSFADE_DURATION_MS)
    }
    
    fun setCrossfadeDuration(durationMs: Int) {
        val bounded = durationMs.coerceIn(MIN_CROSSFADE_DURATION_MS, MAX_CROSSFADE_DURATION_MS)
        prefs.edit().putInt(KEY_CROSSFADE_DURATION, bounded).apply()
        _crossfadeDurationMs.value = bounded
    }

    // --- Durable playback modes ---

    fun isPlaybackShuffleEnabled(): Boolean = prefs.getBoolean(KEY_PLAYBACK_SHUFFLE, false)

    fun setPlaybackShuffle(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYBACK_SHUFFLE, enabled).apply()
    }

    fun getPlaybackRepeatMode(): Int = prefs.getInt(
        KEY_PLAYBACK_REPEAT_MODE,
        androidx.media3.common.Player.REPEAT_MODE_OFF
    ).takeIf {
        it == androidx.media3.common.Player.REPEAT_MODE_OFF ||
            it == androidx.media3.common.Player.REPEAT_MODE_ONE ||
            it == androidx.media3.common.Player.REPEAT_MODE_ALL
    } ?: androidx.media3.common.Player.REPEAT_MODE_OFF

    fun setPlaybackRepeatMode(mode: Int) {
        prefs.edit().putInt(KEY_PLAYBACK_REPEAT_MODE, mode).apply()
    }

    /**
     * The music playback rate, shared by both crossfade engines. Read fresh by
     * MusicService rather than collected: it is written from the player's
     * overflow sheet through the UI's own ThemePreferences instance, and the
     * service applies the live value from the session command that carries it.
     */
    fun getPlaybackSpeed(): Float =
        prefs.getFloat(KEY_PLAYBACK_SPEED, DEFAULT_PLAYBACK_SPEED)
            .coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)

    fun setPlaybackSpeed(speed: Float) {
        prefs.edit()
            .putFloat(
                KEY_PLAYBACK_SPEED,
                speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
            )
            .apply()
    }

    fun getSleepTimerEndsAt(): Long = prefs.getLong(KEY_SLEEP_TIMER_ENDS_AT, 0L)

    fun isSleepTimerEndOfTrack(): Boolean =
        prefs.getBoolean(KEY_SLEEP_TIMER_END_OF_TRACK, false)

    fun saveSleepTimer(endsAt: Long, endOfTrack: Boolean) {
        prefs.edit()
            .putLong(KEY_SLEEP_TIMER_ENDS_AT, endsAt)
            .putBoolean(KEY_SLEEP_TIMER_END_OF_TRACK, endOfTrack)
            .apply()
    }

    fun clearSleepTimer() {
        prefs.edit()
            .remove(KEY_SLEEP_TIMER_ENDS_AT)
            .remove(KEY_SLEEP_TIMER_END_OF_TRACK)
            .apply()
    }

    /**
     * Even out the volume between tracks, using the loudness YouTube already
     * measured for each one (see `TrackLoudnessStore`).
     *
     * On by default, as it is in every player that offers it. The correction
     * only ever attenuates, so the effect on an existing install is that the
     * loudest masters stop jumping out - not that anything gets louder than it
     * was.
     */
    private fun getNormalizeVolumePreference(): Boolean {
        return prefs.getBoolean(KEY_NORMALIZE_VOLUME, true)
    }

    fun setNormalizeVolume(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NORMALIZE_VOLUME, enabled).apply()
        _normalizeVolume.value = enabled
    }

    /**
     * Show what is playing on the user's Discord profile through the Discord
     * app's own RPC service (see `presence/`). No account, token or extra
     * permission is involved.
     *
     * Off by default: it puts what someone is listening to on a public
     * profile, so it only ever starts because they turned it on.
     */
    private fun getDiscordPresencePreference(): Boolean {
        return prefs.getBoolean(KEY_DISCORD_PRESENCE, false)
    }

    fun setDiscordPresence(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DISCORD_PRESENCE, enabled).apply()
        _discordPresence.value = enabled
    }

    private fun getOemFixEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_OEM_FIX_ENABLED, false)
    }

    fun setOemFixEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OEM_FIX_ENABLED, enabled).apply()
        _oemFixEnabled.value = enabled
    }

    private fun getManualScanEnabledPreference(): Boolean {
        return prefs.getBoolean(KEY_MANUAL_SCAN_ENABLED, false)
    }

    fun setManualScanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MANUAL_SCAN_ENABLED, enabled).apply()
        _manualScanEnabled.value = enabled
    }

    /**
     * Get the stored local-only preference. Defaults to false: YouTube
     * features work normally until the user opts into offline-only use.
     */
    private fun getLocalOnlyModePreference(): Boolean {
        return prefs.getBoolean(KEY_LOCAL_ONLY_MODE, false)
    }

    /**
     * Fresh read of the local-only preference straight from SharedPreferences —
     * ViewModels hold their own ThemePreferences instances, so their StateFlow
     * copy goes stale when the toggle flips through the settings screen.
     */
    fun isLocalOnlyModeEnabled(): Boolean = getLocalOnlyModePreference()

    /**
     * Save local-only preference and update the flow.
     */
    fun setLocalOnlyMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_ONLY_MODE, enabled).apply()
        _localOnlyMode.value = enabled
    }

    // ---------------- Daily time limit ----------------
    //
    // The enforcement side (usage accrual, lock evaluation) lives in
    // [AppTimeLimit]; this is only where the user's choices are kept.

    private fun getTimeLimitEnabledPreference(): Boolean =
        prefs.getBoolean(KEY_TIME_LIMIT_ENABLED, false)

    /** Fresh read for the activity's lock ticker deciding at tick time. */
    fun isTimeLimitEnabled(): Boolean = getTimeLimitEnabledPreference()

    fun setTimeLimitEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TIME_LIMIT_ENABLED, enabled).apply()
        _timeLimitEnabled.value = enabled
    }

    /**
     * Per-weekday budgets as "day=minutes" entries, day 0 = Monday .. 6 =
     * Sunday. A day absent from the set, or stored 0, means unlimited.
     */
    private fun getTimeLimitBudgetsPreference(): Set<String> {
        val stored = prefs.getStringSet(KEY_TIME_LIMIT_BUDGETS, null)
        return stored ?: DEFAULT_TIME_LIMIT_BUDGETS
    }

    fun getTimeLimitBudgets(): Set<String> = getTimeLimitBudgetsPreference()

    fun setTimeLimitBudgets(budgets: Set<String>) {
        val canonical = AppTimeLimit.parseBudgets(budgets)
            .map { (day, minutes) -> "$day=$minutes" }
            .toSet()
        prefs.edit().putStringSet(KEY_TIME_LIMIT_BUDGETS, canonical).apply()
        _timeLimitBudgets.value = canonical
    }

    /** Replace one weekday's value without leaving an ambiguous duplicate entry. */
    fun setTimeLimitBudget(day: Int, minutes: Int) {
        require(day in 0..6) { "Weekday must be in 0..6" }
        require(minutes >= 0) { "Budget cannot be negative" }
        val updated = AppTimeLimit.parseBudgets(getTimeLimitBudgetsPreference()).toMutableMap()
        updated[day] = minutes
        setTimeLimitBudgets(updated.map { (storedDay, storedMinutes) ->
            "$storedDay=$storedMinutes"
        }.toSet())
    }

    /** One budget applied to all seven days - the onboarding preset path. */
    fun setAllTimeLimitBudgets(minutesPerDay: Int) {
        setTimeLimitBudgets((0..6).map { "$it=$minutesPerDay" }.toSet())
    }

    /**
     * Get the stored Library sort order, held as a LibrarySortOption name.
     * The caller maps it back to the enum and is responsible for the unknown
     * case, so a sort option dropped in a later version degrades to the
     * default instead of throwing on launch.
     */
    private fun getLibrarySortOptionPreference(): String {
        return prefs.getString(KEY_LIBRARY_SORT_OPTION, LIBRARY_SORT_DEFAULT)
            ?: LIBRARY_SORT_DEFAULT
    }

    /**
     * Save the Library sort order and update the flow. Pass a
     * LibrarySortOption name; existing constants are frozen, since renaming
     * one would silently reset every user's stored choice.
     */
    fun setLibrarySortOption(optionName: String) {
        prefs.edit().putString(KEY_LIBRARY_SORT_OPTION, optionName).apply()
        _librarySortOption.value = optionName
    }

    /**
     * Get the open Library tab, held as a LibraryTab name. Same contract as
     * the sort order: the caller maps it back to the enum and owns the unknown
     * case, so a tab dropped in a later version degrades to All rather than
     * throwing on launch.
     */
    private fun getLibraryTabPreference(): String {
        return prefs.getString(KEY_LIBRARY_TAB, LIBRARY_TAB_DEFAULT) ?: LIBRARY_TAB_DEFAULT
    }

    /**
     * Save the open Library tab and update the flow. Pass a LibraryTab name;
     * existing constants are frozen, since renaming one would silently reset
     * every user's stored choice.
     */
    fun setLibraryTab(tabName: String) {
        prefs.edit().putString(KEY_LIBRARY_TAB, tabName).apply()
        _libraryTab.value = tabName
    }

    /** Pass a LibraryGroupSort name; the constants are frozen like the other sorts. */
    fun setLibraryArtistSort(sortName: String) {
        prefs.edit().putString(KEY_LIBRARY_ARTIST_SORT, sortName).apply()
        _libraryArtistSort.value = sortName
    }

    fun setLibraryAlbumSort(sortName: String) {
        prefs.edit().putString(KEY_LIBRARY_ALBUM_SORT, sortName).apply()
        _libraryAlbumSort.value = sortName
    }

    fun setLibraryGenreSort(sortName: String) {
        prefs.edit().putString(KEY_LIBRARY_GENRE_SORT, sortName).apply()
        _libraryGenreSort.value = sortName
    }

    fun setLibraryPlaylistSort(sortName: String) {
        prefs.edit().putString(KEY_LIBRARY_PLAYLIST_SORT, sortName).apply()
        _libraryPlaylistSort.value = sortName
    }

    private fun readLibraryPlaylistOrder(): List<String> {
        val stored = prefs.getString(KEY_LIBRARY_PLAYLIST_ORDER, null) ?: return emptyList()
        return try {
            val ids = org.json.JSONArray(stored)
            List(ids.length()) { ids.getString(it) }
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }

    private fun readFavoritePlaylists(): List<String> {
        val stored = prefs.getString(KEY_FAVORITE_PLAYLISTS, null) ?: return emptyList()
        return try {
            val ids = org.json.JSONArray(stored)
            List(ids.length()) { ids.getString(it) }
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }

    /** Favourites [id] (it goes to the front) or, when it already is one, takes it off. */
    fun toggleFavoritePlaylist(id: String) {
        val current = _favoritePlaylists.value
        val next = if (id in current) current - id else listOf(id) + current
        prefs.edit().putString(KEY_FAVORITE_PLAYLISTS, org.json.JSONArray(next).toString()).apply()
        _favoritePlaylists.value = next
    }

    /** Puts [ids] first, in that order, and keeps every id not listed after them. */
    fun setLibraryPlaylistOrder(ids: List<String>) {
        val order = (ids + _libraryPlaylistOrder.value).distinct()
        prefs.edit().putString(KEY_LIBRARY_PLAYLIST_ORDER, org.json.JSONArray(order).toString()).apply()
        _libraryPlaylistOrder.value = order
    }

    /**
     * How one playlist's tracks are shown, kept per playlist the way other
     * players keep it: "Name:asc" or "Name:desc", a PlaylistTrackSort name and
     * a direction, both frozen. Null for a playlist never sorted, which shows
     * its own order. Read once when the page opens, so no flow; in this store
     * so backups carry it with the other sorts.
     */
    fun getPlaylistTrackSort(playlistId: String): String? =
        prefs.getString(KEY_PLAYLIST_TRACK_SORT_PREFIX + playlistId, null)

    /** Null clears it, so a playlist put back in its own order leaves no key. */
    fun setPlaylistTrackSort(playlistId: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(KEY_PLAYLIST_TRACK_SORT_PREFIX + playlistId)
            else putString(KEY_PLAYLIST_TRACK_SORT_PREFIX + playlistId, value)
        }.apply()
    }

    private fun getSubscriptionFeedPeriodPreference(): String =
        prefs.getString(KEY_SUBSCRIPTION_FEED_PERIOD, "") ?: ""

    /**
     * Store the feed's age filter by enum name. Matched by name rather than
     * ordinal at the call site, so a period removed in a later version falls
     * back to "Any time" instead of throwing.
     */
    fun setSubscriptionFeedPeriod(periodName: String) {
        prefs.edit().putString(KEY_SUBSCRIPTION_FEED_PERIOD, periodName).apply()
        _subscriptionFeedPeriod.value = periodName
    }

    private fun getSubscriptionFeedOrderPreference(): String =
        prefs.getString(KEY_SUBSCRIPTION_FEED_ORDER, "") ?: ""

    fun setSubscriptionFeedOrder(orderName: String) {
        prefs.edit().putString(KEY_SUBSCRIPTION_FEED_ORDER, orderName).apply()
        _subscriptionFeedOrder.value = orderName
    }

    private fun getHideWatchedInFeedPreference(): Boolean =
        prefs.getBoolean(KEY_HIDE_WATCHED_IN_FEED, false)

    fun setHideWatchedInFeed(hide: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_WATCHED_IN_FEED, hide).apply()
        _hideWatchedInFeed.value = hide
    }

    private fun getStandbySuggestPreference(): Boolean =
        prefs.getBoolean(KEY_STANDBY_SUGGEST, true)

    fun setStandbySuggest(suggest: Boolean) {
        prefs.edit().putBoolean(KEY_STANDBY_SUGGEST, suggest).apply()
        _standbySuggest.value = suggest
    }

    private fun getStandbyDimPreference(): Boolean =
        prefs.getBoolean(KEY_STANDBY_DIM, true)

    fun setStandbyDim(dim: Boolean) {
        prefs.edit().putBoolean(KEY_STANDBY_DIM, dim).apply()
        _standbyDim.value = dim
    }

    private fun getFestiveSnowPreference(): Boolean =
        prefs.getBoolean(KEY_FESTIVE_SNOW, true)

    fun setFestiveSnow(on: Boolean) {
        prefs.edit().putBoolean(KEY_FESTIVE_SNOW, on).apply()
        _festiveSnow.value = on
    }

    private fun getFestiveSnowTiltPreference(): Boolean =
        prefs.getBoolean(KEY_FESTIVE_SNOW_TILT, true)

    fun setFestiveSnowTilt(on: Boolean) {
        prefs.edit().putBoolean(KEY_FESTIVE_SNOW_TILT, on).apply()
        _festiveSnowTilt.value = on
    }

    /**
     * The icon the Christmas switch replaced, so turning it off can put it
     * back: a preset id (`AppIcon.id`, frozen) and the saved style that was
     * standing in for the mark, if one was. Both null when nothing is owed.
     */
    fun getIconBeforeChristmas(): Pair<String?, String?> =
        prefs.getString(KEY_ICON_BEFORE_CHRISTMAS, null) to
            prefs.getString(KEY_STYLE_BEFORE_CHRISTMAS, null)

    /**
     * The festive season (the year its December falls in) whose Christmas icon
     * question is settled: Koda put the icon on by itself, or decided not to.
     * 0 when none has been. See `FestiveIcon`.
     */
    fun getFestiveIconSeason(): Int = prefs.getInt(KEY_FESTIVE_ICON_SEASON, 0)

    fun setFestiveIconSeason(season: Int) {
        prefs.edit().putInt(KEY_FESTIVE_ICON_SEASON, season).apply()
    }

    /**
     * The Christmas icon on the launcher was put there by Koda, not by the
     * listener, so Koda takes it off after the season. Any icon the listener
     * picks clears it: their choice is theirs to keep.
     */
    fun isFestiveIconAuto(): Boolean = prefs.getBoolean(KEY_FESTIVE_ICON_AUTO, false)

    fun setFestiveIconAuto(auto: Boolean) {
        prefs.edit().putBoolean(KEY_FESTIVE_ICON_AUTO, auto).apply()
    }

    /**
     * Koda is about to dress its icon: the season, the flag and the notice,
     * written to disk before the swap rather than after it. Some launchers
     * close the task an alias swap hits, and with it the process; a lazy write
     * lost then would leave a hat nobody remembers putting on, never taken off.
     * Called off the main thread (`FestiveIcon`), so `commit` costs nothing.
     */
    fun beginFestiveIconDress(season: Int) {
        prefs.edit()
            .putInt(KEY_FESTIVE_ICON_SEASON, season)
            .putBoolean(KEY_FESTIVE_ICON_AUTO, true)
            .putBoolean(KEY_FESTIVE_ICON_NOTICE, true)
            .commit()
    }

    /** Whether the notice is owed, clearing it in the same breath so it is shown once. */
    fun takeFestiveIconNotice(): Boolean {
        if (!prefs.getBoolean(KEY_FESTIVE_ICON_NOTICE, false)) return false
        prefs.edit().remove(KEY_FESTIVE_ICON_NOTICE).apply()
        return true
    }

    fun setIconBeforeChristmas(presetId: String?, styleId: String?) {
        prefs.edit().apply {
            if (presetId == null) remove(KEY_ICON_BEFORE_CHRISTMAS)
            else putString(KEY_ICON_BEFORE_CHRISTMAS, presetId)
            if (styleId == null) remove(KEY_STYLE_BEFORE_CHRISTMAS)
            else putString(KEY_STYLE_BEFORE_CHRISTMAS, styleId)
        }.apply()
    }

    /**
     * Standby's chosen face and what each widget stack was last left on, by
     * stored id (`StandbyFace.id`, `StandbyWidget.id`: frozen). Read once
     * when Standby opens and written as the listener swipes, so no flow.
     */
    fun getStandbyFace(): String? = prefs.getString(KEY_STANDBY_FACE, null)

    fun setStandbyFace(id: String) {
        prefs.edit().putString(KEY_STANDBY_FACE, id).apply()
    }

    /** One of Standby's look choices (clock style, colour, background), by frozen id. */
    fun getStandbyLook(key: String): String? = prefs.getString("$KEY_STANDBY_LOOK_PREFIX$key", null)

    fun setStandbyLook(key: String, id: String) {
        prefs.edit().putString("$KEY_STANDBY_LOOK_PREFIX$key", id).apply()
    }

    fun getStandbyStackWidget(stack: Int): String? = prefs.getString("$KEY_STANDBY_STACK_PREFIX$stack", null)

    fun setStandbyStackWidget(stack: Int, id: String) {
        prefs.edit().putString("$KEY_STANDBY_STACK_PREFIX$stack", id).apply()
    }

    private fun getLyricsCenteredPreference(): Boolean =
        prefs.getBoolean(KEY_LYRICS_CENTERED, false)

    fun setLyricsCentered(centered: Boolean) {
        prefs.edit().putBoolean(KEY_LYRICS_CENTERED, centered).apply()
        _lyricsCentered.value = centered
    }

    private fun getLyricsRomanizedPreference(): Boolean =
        prefs.getBoolean(KEY_LYRICS_ROMANIZED, false)

    fun setLyricsRomanized(romanized: Boolean) {
        prefs.edit().putBoolean(KEY_LYRICS_ROMANIZED, romanized).apply()
        _lyricsRomanized.value = romanized
    }

    private fun readLyricsLook(): LyricsCustomization {
        val defaults = LyricsCustomization.Default
        return LyricsCustomization(
            font = LyricsFont.fromId(prefs.getString(KEY_LYRICS_LOOK_FONT, null)),
            weight = LyricsWeight.fromId(prefs.getString(KEY_LYRICS_LOOK_WEIGHT, null)),
            size = LyricsTextSize.fromId(prefs.getString(KEY_LYRICS_LOOK_SIZE, null)),
            spacing = LyricsLineSpacing.fromId(prefs.getString(KEY_LYRICS_LOOK_SPACING, null)),
            highlight = LyricsHighlight.fromId(prefs.getString(KEY_LYRICS_LOOK_HIGHLIGHT, null)),
            dim = LyricsDim.fromId(prefs.getString(KEY_LYRICS_LOOK_DIM, null)),
            blur = prefs.getBoolean(KEY_LYRICS_LOOK_BLUR, defaults.blur),
            wordMotion = prefs.getBoolean(KEY_LYRICS_LOOK_WORD_MOTION, defaults.wordMotion),
            glow = prefs.getBoolean(KEY_LYRICS_LOOK_GLOW, defaults.glow),
            scroll = LyricsScroll.fromId(prefs.getString(KEY_LYRICS_LOOK_SCROLL, null)),
            rest = LyricsRestPosition.fromId(prefs.getString(KEY_LYRICS_LOOK_REST, null)),
            interludeDots = prefs.getBoolean(KEY_LYRICS_LOOK_DOTS, defaults.interludeDots),
            depthScale = prefs.getBoolean(KEY_LYRICS_LOOK_DEPTH, defaults.depthScale),
            uppercase = prefs.getBoolean(KEY_LYRICS_LOOK_UPPERCASE, defaults.uppercase),
            duetSides = prefs.getBoolean(KEY_LYRICS_LOOK_DUET, defaults.duetSides),
        )
    }

    fun setLyricsLook(look: LyricsCustomization) {
        prefs.edit()
            .putString(KEY_LYRICS_LOOK_FONT, look.font.id)
            .putString(KEY_LYRICS_LOOK_WEIGHT, look.weight.id)
            .putString(KEY_LYRICS_LOOK_SIZE, look.size.id)
            .putString(KEY_LYRICS_LOOK_SPACING, look.spacing.id)
            .putString(KEY_LYRICS_LOOK_HIGHLIGHT, look.highlight.id)
            .putString(KEY_LYRICS_LOOK_DIM, look.dim.id)
            .putBoolean(KEY_LYRICS_LOOK_BLUR, look.blur)
            .putBoolean(KEY_LYRICS_LOOK_WORD_MOTION, look.wordMotion)
            .putBoolean(KEY_LYRICS_LOOK_GLOW, look.glow)
            .putString(KEY_LYRICS_LOOK_SCROLL, look.scroll.id)
            .putString(KEY_LYRICS_LOOK_REST, look.rest.id)
            .putBoolean(KEY_LYRICS_LOOK_DOTS, look.interludeDots)
            .putBoolean(KEY_LYRICS_LOOK_DEPTH, look.depthScale)
            .putBoolean(KEY_LYRICS_LOOK_UPPERCASE, look.uppercase)
            .putBoolean(KEY_LYRICS_LOOK_DUET, look.duetSides)
            .apply()
        _lyricsLook.value = look
    }

    private fun getShowRecentSearchesPreference(): Boolean =
        prefs.getBoolean(KEY_SHOW_RECENT_SEARCHES, true)

    fun setShowRecentSearches(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_RECENT_SEARCHES, show).apply()
        _showRecentSearches.value = show
    }

    // Falls back to the old Home-only compact switch so existing choices carry over.
    private fun getVideoListLayoutPreference(): String =
        prefs.getString(KEY_VIDEO_LIST_LAYOUT, null)
            ?: if (prefs.getBoolean(KEY_COMPACT_VIDEO_HOME, false)) VIDEO_LAYOUT_COMPACT else VIDEO_LAYOUT_CARDS

    fun setVideoListLayout(layout: String) {
        prefs.edit().putString(KEY_VIDEO_LIST_LAYOUT, layout).apply()
        _videoListLayout.value = layout
    }

    private fun getCompactVideoHomePreference(): Boolean =
        prefs.getBoolean(KEY_COMPACT_VIDEO_HOME, false)

    fun setCompactVideoHome(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_COMPACT_VIDEO_HOME, enabled).apply()
        _compactVideoHome.value = enabled
    }

    private fun getShowRelatedVideosPreference(): Boolean =
        prefs.getBoolean(KEY_SHOW_RELATED_VIDEOS, true)

    fun setShowRelatedVideos(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_RELATED_VIDEOS, show).apply()
        _showRelatedVideos.value = show
    }

    /**
     * Whether a video card plays a silent preview when you rest on it.
     *
     * **Off by default, and deliberately so.** It spends data and battery on
     * something nobody asked for, on a screen people scroll past, and a feed
     * that starts moving on its own is a different product from one that does
     * not. Someone who wants it can say so.
     */
    private fun getInlinePreviewsPreference(): Boolean =
        prefs.getBoolean(KEY_INLINE_PREVIEWS, false)

    fun setInlinePreviews(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INLINE_PREVIEWS, enabled).apply()
        _inlinePreviews.value = enabled
    }

    private fun getPlaylistSwipeEnabledPreference(): Boolean =
        prefs.getBoolean(KEY_PLAYLIST_SWIPE_ENABLED, true)

    fun setPlaylistSwipeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYLIST_SWIPE_ENABLED, enabled).apply()
        _playlistSwipeEnabled.value = enabled
    }

    private fun getPlaylistSwipeStartActionPreference(): String =
        prefs.getString(KEY_PLAYLIST_SWIPE_START_ACTION, PLAYLIST_SWIPE_ACTION_PLAY)
            ?: PLAYLIST_SWIPE_ACTION_PLAY

    fun setPlaylistSwipeStartAction(action: String) {
        prefs.edit().putString(KEY_PLAYLIST_SWIPE_START_ACTION, action).apply()
        _playlistSwipeStartAction.value = action
    }

    private fun getPlaylistSwipeEndActionPreference(): String =
        prefs.getString(KEY_PLAYLIST_SWIPE_END_ACTION, PLAYLIST_SWIPE_ACTION_REMOVE)
            ?: PLAYLIST_SWIPE_ACTION_REMOVE

    fun setPlaylistSwipeEndAction(action: String) {
        prefs.edit().putString(KEY_PLAYLIST_SWIPE_END_ACTION, action).apply()
        _playlistSwipeEndAction.value = action
    }

    private fun getOnboardingCompletedPreference(): Boolean {
        return prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
        _onboardingCompleted.value = completed
    }
}

/**
 * Ceiling for the "ignore very short segments" filter. Two seconds is already
 * past the point where a skip is less disruptive than the segment, and a
 * larger value would start hiding the sponsor reads the feature exists for.
 */
const val SPONSORBLOCK_MAX_MIN_DURATION_MS = 2_000L

/* ------------------------------------------------------------------ */
/* Interface scale                                                     */
/* ------------------------------------------------------------------ */

/**
 * How far the whole interface may shrink, matching the smallest stop on the
 * platform's own Display size control. It is a floor rather than a preference:
 * the scale multiplies every dp in the app, so 0.85 already takes a 48dp touch
 * target down to the physical size of 40.8dp, and going further would put the
 * app's controls under the minimum a finger can reliably hit. Someone who
 * needs smaller still can stack the system Display size setting underneath,
 * which is their explicit choice rather than one Koda made for them.
 */
const val UI_SCALE_MIN = 0.85f

const val UI_SCALE_DEFAULT = 1f

/**
 * The ceiling is deliberately nearer the default than the floor is. Growing
 * the interface is what the system font and display size settings already do
 * well, and Koda's layouts have far less slack upward - see the bottom-sheet
 * ceiling in VideoOptionsSheet, which scaling up eats into.
 */
const val UI_SCALE_MAX = 1.15f

/** The stops the slider snaps to, and the only values ever written. */
val UI_SCALE_STEPS: List<Float> =
    listOf(0.85f, 0.90f, 0.95f, 1.00f, 1.05f, 1.10f, 1.15f)

/**
 * Read the stored scale, tolerating anything. Kept outside SharedPreferences
 * so it is deterministic and unit-testable without an Android Context, the
 * same way [captionTextScaleFromStored] is.
 */
internal fun uiScaleFromStored(stored: Any?): Float = when (stored) {
    is Number -> stored.toFloat()
    else -> UI_SCALE_DEFAULT
}.coerceIn(UI_SCALE_MIN, UI_SCALE_MAX)

/** Snaps an arbitrary slider position onto the nearest stop. */
fun nearestUiScaleStep(value: Float): Float =
    UI_SCALE_STEPS.minByOrNull { kotlin.math.abs(it - value) } ?: UI_SCALE_DEFAULT

const val CAPTION_TEXT_SCALE_MIN = 0.75f
const val CAPTION_TEXT_SCALE_DEFAULT = 1f

/** Twice the former Large preset (1.25x), for high-density displays. */
const val CAPTION_TEXT_SCALE_MAX = 2.5f

/**
 * Read both the new float and the three names written by Koda 4.6. Keeping the
 * conversion outside SharedPreferences makes the migration deterministic and
 * unit-testable without an Android Context.
 */
internal fun captionTextScaleFromStored(stored: Any?): Float = when (stored) {
    is Number -> stored.toFloat()
    "SMALL" -> CAPTION_TEXT_SCALE_MIN
    "MEDIUM" -> CAPTION_TEXT_SCALE_DEFAULT
    "LARGE" -> 1.25f
    else -> CAPTION_TEXT_SCALE_DEFAULT
}.coerceIn(CAPTION_TEXT_SCALE_MIN, CAPTION_TEXT_SCALE_MAX)

/** Video-safe foreground choices, paired with the caption background. */
enum class CaptionTextColor {
    WHITE,
    YELLOW
}

/** Strength of the black caption plate drawn over the video frame. */
enum class CaptionBackground {
    NONE,
    TRANSLUCENT,
    SOLID
}

/**
 * Player UI Style options
 */
enum class PlayerStyle {
    /** Classic button-based player with play/pause/next/previous controls */
    CLASSIC,
    /** Gesture-based carousel player with swipe navigation */
    GESTURE,
    /** Two-tone magazine player with die-cut art and a word-pill transport */
    EDITORIAL,
    /** Kinetic type player where the title itself is the progress display */
    POSTER,
    /** Squish grid of flat tonal tiles with press physics */
    BENTO,
    /** Die-cut sticker with drag, peel and squash-and-stretch physics */
    STICKER,
    /** Living hero shape that cycles organic cuts while playing */
    MORPH,
    /** Rotary instrument: a tick-ring dial spun to scrub */
    DIAL,
    /** Full-bleed artwork over a tonal deck with an oversized play disc */
    HERO,
    /** A layout the user built themselves (`data/playerlayout/`) */
    CUSTOM
}
