package com.ivor.ivormusic.ui.settings
import com.ivor.ivormusic.R

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivor.ivormusic.ui.components.SearchEmptyState
import com.ivor.ivormusic.ui.components.SearchField
import com.ivor.ivormusic.util.MatchField
import com.ivor.ivormusic.util.fuzzyScore

/**
 * Settings search.
 *
 * The screen carries about fifty individual settings, and people do not know
 * what they are called - they know what they want. So the index carries
 * synonyms alongside each title ("offline" finds Local Only, "battery" finds
 * the OEM fix, "data saver" finds music quality), and the matcher tolerates
 * partial words, transposed words and typos rather than demanding the exact
 * string.
 *
 * Each entry owns an [action] instead of just a destination, so results that
 * are really a picker (music quality, subscribe target) can open that picker
 * directly rather than dropping you on a page to hunt for the row.
 */
internal data class SettingsSearchEntry(
    val id: String,
    val title: String,
    /** Where it lives, shown under the result so the location is learnable. */
    val category: String,
    val icon: ImageVector,
    /** Extra words people actually type. Never shown. */
    val keywords: List<String> = emptyList(),
    val action: () -> Unit
) {
    /** Left out while videos are off. An entry for a new video setting needs an id that starts with "video_", or a place here. */
    val isAboutVideos: Boolean get() = id.startsWith("video_") || id in ABOUT_VIDEOS
}

private val ABOUT_VIDEOS = setOf(
    "sponsorblock", "prefer_hdr", "frame_interpolation", "content_mode", "home_toggle", "start_mode", "timed_comments",
    "shorts", "shorts_buttons", "shorts_hard_block", "return_dislike", "show_related_videos", "inline_previews",
    "upload_notifications", "mode_profiles", "watch_history", "eq_videos", "cache_videos", "cache_shorts", "clear_video_cache",
    "clear_shorts_cache", "cache_keep_for", "cache_video_room", "preload_shorts"
)

/* ------------------------------------------------------------------ */
/* Matching                                                            */
/* ------------------------------------------------------------------ */

/**
 * Scores a whole query against an entry, or null when it does not match.
 *
 * The matcher itself lives in [com.ivor.ivormusic.util.fuzzyScore], shared
 * with channel search. All that belongs here is the weighting: a title hit is
 * worth far more than the same hit in a synonym, and a synonym more than the
 * page it happens to sit on.
 */
internal fun scoreSettingsEntry(query: String, entry: SettingsSearchEntry): Int? =
    fuzzyScore(
        query,
        MatchField(entry.title, weight = 3),
        MatchField(entry.keywords.joinToString(" "), weight = 2),
        MatchField(entry.category, weight = 1)
    )

/** Best matches first, capped so the list stays scannable. */
internal fun searchSettings(
    query: String,
    entries: List<SettingsSearchEntry>,
    limit: Int = 12
): List<SettingsSearchEntry> {
    if (query.isBlank()) return emptyList()
    return entries
        .mapNotNull { entry -> scoreSettingsEntry(query, entry)?.let { entry to it } }
        .sortedByDescending { it.second }
        .take(limit)
        .map { it.first }
}

/* ------------------------------------------------------------------ */
/* The index                                                           */
/* ------------------------------------------------------------------ */

/**
 * Every setting the screen owns, with the words people reach for.
 *
 * The synonym lists are the working part. "Battery" is the word for the OEM
 * fix, "offline" is the word for Local Only, "bitrate" is the word for music
 * quality - none of those appear in the titles.
 */
@Composable
internal fun buildSettingsSearchIndex(
    onOpenPage: (SettingsPage) -> Unit,
    onOpenQualityPicker: (QualityDialogTarget) -> Unit,
    onOpenRoutingPicker: (SubscriptionDialogTarget) -> Unit,
    onShowAbout: () -> Unit,
    onShowShortsButtons: () -> Unit,
    onShowContentRegion: () -> Unit,
    onOpenFolderExclusion: () -> Unit,
    onNavigateToColorPalette: () -> Unit,
    onNavigateToSubscriptions: () -> Unit,
    onNavigateToNotInterested: () -> Unit,
    onNavigateToTaste: () -> Unit,
    onNavigateToBackup: () -> Unit,
    onNavigateToReportBug: () -> Unit,
    onNavigateToTimeLimit: () -> Unit,
    onNavigateToUpdate: () -> Unit,
    supportsLiveUpdates: Boolean
): List<SettingsSearchEntry> = buildList {
    fun entry(
        id: String,
        title: String,
        category: String,
        icon: ImageVector,
        keywords: List<String>,
        action: () -> Unit
    ) = add(SettingsSearchEntry(id, title, category, icon, keywords, action))

    entry(
        "lyrics_providers", stringResource(R.string.lyrics_settings_title), "Lyrics", Icons.Rounded.MusicNote,
        listOf("ignore battery optimizations", "lyrics", "providers", "priority", "order", "karaoke", "synced", "plain text", "offline", "YouLyPlus", "BetterLyrics", "LRCLIB", "KuGou", "Unison")
    ) { onOpenPage(SettingsPage.LYRICS) }
    entry(
        "lyrics_appearance", stringResource(R.string.lyrics_look_title), stringResource(R.string.st_group_music), Icons.Rounded.MusicNote,
        listOf("lyric font", "weight", "text size", "line spacing", "case", "karaoke", "accent", "dim", "blur", "glow", "cascade", "scroll", "instrumental", "duet")
    ) { onOpenPage(SettingsPage.LYRICS_APPEARANCE) }
    entry(
        "lyrics_alignment", stringResource(R.string.lyrics_alignment), stringResource(R.string.lyrics_settings_title), Icons.Rounded.MusicNote,
        listOf("lyrics", "align", "alignment", "left", "centre", "center", "centered", "justify", "layout")
    ) { onOpenPage(SettingsPage.LYRICS_APPEARANCE) }
    entry(
        "lyrics_romanized", stringResource(R.string.lyrics_romanized), stringResource(R.string.lyrics_settings_title), Icons.Rounded.MusicNote,
        listOf("lyrics", "romanized", "romanised", "romaji", "pinyin", "phonetic", "transliterate", "japanese", "korean", "chinese", "hindi")
    ) { onOpenPage(SettingsPage.LYRICS_APPEARANCE) }

    entry("lastfm_fill_album", stringResource(R.string.lastfm_fill_album), "Last.fm", Icons.Rounded.History,
        listOf("album", "missing album", "scrobble album", "fill in", "metadata")) { onOpenPage(SettingsPage.LASTFM) }
    entry("lastfm", stringResource(R.string.lastfm_title), "Last.fm", Icons.Rounded.History,
        listOf("lastfm", "last.fm", "scrobble", "scrobbling", "sync", "api key", "login", "listening history")) {
        onOpenPage(SettingsPage.LASTFM)
    }
    entry("listenbrainz", stringResource(R.string.listenbrainz_title), "ListenBrainz", Icons.Rounded.Headphones,
        listOf("listenbrainz", "listen brainz", "musicbrainz", "metabrainz", "scrobble", "scrobbling", "listens",
            "token", "user token", "listening history")) {
        onOpenPage(SettingsPage.LISTENBRAINZ)
    }

    // Account
    entry(
        "account", stringResource(R.string.settings_account), "Account", Icons.Rounded.AccountCircle,
        listOf("sign in", "signin", "login", "google", "youtube", "profile", "connect")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "watch_history", stringResource(R.string.sp_save_watch_history), "Account", Icons.Rounded.CheckCircle,
        listOf("history", "watched", "incognito", "private", "tracking")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "sync_threshold", stringResource(R.string.sp_sync_threshold), "Account", Icons.Rounded.Timer,
        listOf("sync", "threshold", "history", "seconds", "count", "play", "report", "youtube")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "separate_settings", stringResource(R.string.ac_separate_settings), "Account", Icons.Rounded.Tune,
        listOf("profile", "account", "settings", "separate", "own", "each", "shared")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "mode_profiles", stringResource(R.string.ac_mode_profiles), "Account", Icons.Rounded.SwitchAccount,
        listOf("profile", "account", "music mode", "video mode", "separate", "different", "two accounts")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "cookies", stringResource(R.string.sp_replace_session_cookies), "Account", Icons.Rounded.Cookie,
        listOf("cookie", "session", "token", "auth", "stale", "expired")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "sign_out", stringResource(R.string.sign_out), "Account", Icons.AutoMirrored.Rounded.Logout,
        listOf("logout", "log out", "disconnect", "remove account")
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "koda_cloud", stringResource(R.string.cloud_title), "Koda Cloud", Icons.Rounded.Cloud,
        listOf("cloud", "sync", "devices", "pair", "iphone", "mac", "windows", "recovery", "encrypted", "end-to-end")
    ) { onOpenPage(SettingsPage.KODA_CLOUD) }
    // Only where there are any to have: its card is on that page.
    if (com.ivor.ivormusic.ui.friends.rememberHasFriends()) entry(
        "koda_cloud_friends", stringResource(R.string.friends_title), stringResource(R.string.cloud_title), Icons.Rounded.Groups,
        listOf("friends", "listen together", "watch together", "blend", "shared playlist", "username", "privacy", "hide activity")
    ) { onOpenPage(SettingsPage.KODA_CLOUD) }

    // Customization
    entry(
        "video_player_gestures", stringResource(R.string.cz_video_player), stringResource(R.string.st_group_video), Icons.Rounded.PlayCircle,
        listOf(
            "video", "gesture", "swipe", "brightness", "volume", "hold", "long press", "2x", "speed up",
            "fast forward", "disable gestures", "accidental"
        )
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_double_tap_pause", stringResource(R.string.cz_video_double_tap_pause), stringResource(R.string.cz_video_player), Icons.Rounded.PlayCircle,
        listOf("double tap", "double-tap", "middle", "centre", "center", "pause", "play", "tap to pause")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_hold_rate", stringResource(R.string.cz_video_hold_rate), stringResource(R.string.cz_video_player), Icons.Rounded.PlayCircle,
        listOf("hold speed", "long press speed", "2x", "3x", "4x", "boost", "speed up")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_controls_hide", stringResource(R.string.cz_video_controls_hide), stringResource(R.string.cz_video_player), Icons.Rounded.PlayCircle,
        listOf("controls", "auto hide", "hide delay", "timeout", "buttons disappear", "overlay")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_centre_buttons", stringResource(R.string.cz_video_centre), stringResource(R.string.cz_video_player), Icons.Rounded.SkipNext,
        listOf(
            "skip", "previous", "next", "next video", "previous video", "centre", "center",
            "transport", "10 seconds", "rewind", "forward"
        )
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_skip_amount", stringResource(R.string.cz_video_skip_amount), stringResource(R.string.cz_video_player), Icons.Rounded.PlayCircle,
        listOf("skip", "seek", "double tap", "5 seconds", "10 seconds", "15 seconds", "30 seconds", "rewind", "forward")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_time_display", stringResource(R.string.cz_video_time_display), stringResource(R.string.cz_video_player), Icons.Rounded.Schedule,
        listOf("time", "elapsed", "remaining", "duration", "time left", "total", "timestamp")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_chrome_buttons", stringResource(R.string.st_player_buttons), stringResource(R.string.cz_video_player), Icons.Rounded.PlayCircle,
        listOf(
            "captions", "subtitles", "cc", "fullscreen", "lock", "screen lock",
            "picture in picture", "pip", "speed", "playback speed", "hide button"
        )
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_skip_silence", stringResource(R.string.vpc_skip_silence), stringResource(R.string.cz_video_player), Icons.Rounded.GraphicEq,
        listOf("silence", "quiet", "pauses", "gaps", "faster", "podcast", "lecture", "trim")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "video_pip_actions", stringResource(R.string.sp_pip_buttons), stringResource(R.string.cz_video_player), Icons.Rounded.PictureInPictureAlt,
        listOf(
            "pip", "picture in picture", "floating", "mini window", "next", "previous", "skip", "seek"
        )
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "standby", stringResource(R.string.standby_title), stringResource(R.string.st_group_music), Icons.Rounded.Bedtime,
        listOf(
            "standby", "stand by", "bedside", "nightstand", "clock", "desk", "dock", "charging",
            "full screen", "fullscreen", "lyrics", "screensaver", "night", "dim", "always on"
        )
    ) { onOpenPage(SettingsPage.STANDBY) }
    entry(
        "festive_snow", stringResource(R.string.festive_snow_title), stringResource(R.string.st_group_look), Icons.Rounded.AcUnit,
        listOf(
            "snow", "snowflakes", "festive", "christmas", "xmas", "holiday", "holidays", "winter",
            "december", "seasonal", "tilt", "decoration"
        )
    ) { onOpenPage(SettingsPage.FESTIVE_SNOW) }
    entry(
        "standby_suggest", stringResource(R.string.cz_standby_suggest), stringResource(R.string.standby_title), Icons.Rounded.BatteryChargingFull,
        listOf("charging", "charger", "suggest", "offer", "sideways", "landscape", "set down")
    ) { onOpenPage(SettingsPage.STANDBY) }
    entry(
        "video_shaders", stringResource(R.string.sp_video_shaders), stringResource(R.string.st_group_video), Icons.Rounded.AutoAwesome,
        listOf(
            "shader", "shaders", "effects", "filter", "filters", "look", "preset", "presets",
            "vivid", "clarity", "film", "cinematic", "noir", "black and white", "anime", "neon",
            "dream", "vintage", "vhs", "crt", "retro", "pixel", "comic", "sketch", "night vision"
        )
    ) { onOpenPage(SettingsPage.VIDEO_SHADERS) }
    entry(
        "video_shaders_picture", stringResource(R.string.sp_video_shaders_picture), stringResource(R.string.sp_video_shaders), Icons.Rounded.Contrast,
        listOf(
            "sharpen", "sharpness", "upscale", "upscaling", "cas", "enhance", "detail",
            "brightness", "highlights", "highlight", "contrast", "saturation", "colour", "color", "picture"
        )
    ) { onOpenPage(SettingsPage.VIDEO_SHADERS) }
    entry(
        "video_shaders_custom", stringResource(R.string.sp_video_shaders_custom), stringResource(R.string.sp_video_shaders), Icons.Rounded.Code,
        listOf(
            "custom shader", "glsl", "code", "fragment shader", "editor", "write", "programmable",
            "my shaders", "rename shader", "duplicate shader", "delete shader", "export shader", "share shader"
        )
    ) { onOpenPage(SettingsPage.VIDEO_SHADERS) }
    entry(
        "video_shaders_new", stringResource(R.string.vs_custom_new), stringResource(R.string.sp_video_shaders), Icons.Rounded.Code,
        listOf("add shader", "create shader", "glsl", "template")
    ) { onOpenPage(SettingsPage.VIDEO_SHADERS) }
    entry(
        "video_shaders_import", stringResource(R.string.vs_custom_import), stringResource(R.string.sp_video_shaders), Icons.Rounded.Code,
        listOf("import shader", "load shader", "glsl", "frag", "file")
    ) { onOpenPage(SettingsPage.VIDEO_SHADERS) }
    entry(
        "video_feed", stringResource(R.string.cz_video_feed), stringResource(R.string.st_group_video), Icons.Rounded.PlayCircle,
        listOf(
            "feed", "home feed", "subscriptions feed", "what to show", "filter feed", "hide from feed",
            "video home"
        )
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_posts", stringResource(R.string.cz_feed_posts), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("community posts", "posts", "polls", "hide posts", "channel posts")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_shorts", stringResource(R.string.cz_feed_shorts), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("shorts shelf", "shorts row", "hide shorts", "shorts on home")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_explore", stringResource(R.string.cz_feed_explore), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("explore", "trending", "hype", "topics", "gaming", "news", "sports", "music videos", "categories")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_people", stringResource(R.string.cz_feed_people), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("people", "faces", "channels on home", "hide people", "avatars")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_time", stringResource(R.string.cz_feed_time), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("time", "length", "duration", "10 minutes", "half an hour", "short videos")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_elsewhere", stringResource(R.string.cz_feed_elsewhere), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("continue watching", "carry on watching", "resume", "other device", "youtube web")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_restricted", stringResource(R.string.cz_feed_hide_restricted), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("paid", "members only", "membership", "rent", "buy", "movies", "hide paid", "premium")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_live", stringResource(R.string.cz_feed_live), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("live", "live streams", "hide live", "streaming now")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "video_feed_watched", stringResource(R.string.cz_feed_hide_watched_home), stringResource(R.string.cz_video_feed), Icons.Rounded.PlayCircle,
        listOf("watched", "hide watched", "already seen", "seen videos", "unwatched only")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "search_keyboard", stringResource(R.string.cz_search_keyboard), stringResource(R.string.st_discovery), Icons.Rounded.Dashboard,
        listOf("keyboard", "search keyboard", "auto focus", "autofocus", "keyboard pops up", "search opens")
    ) { onOpenPage(SettingsPage.DISCOVERY) }
    entry(
        "home_sections", stringResource(R.string.cz_section_home_sections), stringResource(R.string.st_home_screen), Icons.Rounded.Dashboard,
        listOf("speed dial", "home sections", "hide artists", "hide mixes", "jump back in", "recent albums", "shortcuts", "remove from home")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "library_tabs", stringResource(R.string.cz_section_library_tabs), stringResource(R.string.sp_navigation), Icons.Rounded.Dashboard,
        listOf("library tabs", "hide artists", "hide albums", "only playlists", "library sections")
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "mix_names", stringResource(R.string.cz_mix_names), stringResource(R.string.st_home_screen), Icons.Rounded.Dashboard,
        listOf("your mix", "text", "song name", "cover", "artwork", "collage", "ring", "home")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "top_bar_greeting", stringResource(R.string.cz_top_bar_greeting), stringResource(R.string.st_home_screen), Icons.Rounded.Dashboard,
        listOf("greeting", "good morning", "hello", "top bar", "header", "home bar")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "top_bar_downloads", stringResource(R.string.cz_top_bar_downloads), stringResource(R.string.st_home_screen), Icons.Rounded.Dashboard,
        listOf("downloads button", "top bar", "download icon", "home bar", "always show")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "start_screen", stringResource(R.string.cz_start_screen), stringResource(R.string.sp_navigation), Icons.Rounded.Dashboard,
        listOf("start", "startup", "launch", "open on", "default tab", "first screen", "start page", "start mode", "music mode", "video mode")
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "start_mode", stringResource(R.string.cz_start_mode), stringResource(R.string.sp_navigation), Icons.Rounded.VideoLibrary,
        listOf("open in", "startup", "launch", "music mode", "video mode")
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "beta_liquid_nav", stringResource(R.string.beta_liquid_nav), stringResource(R.string.sp_navigation), Icons.Rounded.Dashboard,
        listOf("navigation bar", "merge", "join", "liquid", "island", "dock", "mini player", "bottom bar", "beta")
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "bar_hides", stringResource(R.string.cz_bar_hides), stringResource(R.string.sp_navigation), Icons.Rounded.Dashboard,
        listOf("navigation bar", "hide bar", "scroll", "bottom bar", "auto hide")
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "nav_tab_labels", stringResource(R.string.cz_tab_labels), stringResource(R.string.sp_navigation), Icons.Rounded.Dashboard,
        listOf("labels", "tab names", "text", "icons only", "navigation bar", "nav bar", "hide on scroll", "always show", "pinned")
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "basics", stringResource(R.string.st_basics), stringResource(R.string.settings_title), Icons.Rounded.Palette,
        listOf(
            "customize", "customise", "customization", "customisation", "personalize", "personalise",
            "look", "feel", "appearance", "style", "layout", "design", "simple", "basics"
        )
    ) { onOpenPage(SettingsPage.HUB) }
    entry(
        "theme", stringResource(R.string.sp_theme), stringResource(R.string.settings_theme_and_colors), Icons.Rounded.Contrast,
        listOf("dark", "light", "system", "night", "day", "mode")
    ) { onOpenPage(SettingsPage.APPEARANCE) }
    entry(
        "palette", stringResource(R.string.sp_color_palette), stringResource(R.string.settings_theme_and_colors), Icons.Rounded.Palette,
        listOf("colour", "accent", "dynamic", "material you", "monet", "wallpaper", "scheme")
    ) { onNavigateToColorPalette() }
    entry(
        "palette_style", stringResource(R.string.palette_style_title), stringResource(R.string.settings_theme_and_colors), Icons.Rounded.Palette,
        listOf("vibrant", "vibrancy", "expressive", "tonal spot", "fruit salad", "monochrome", "color", "colour", "saturation")
    ) { onNavigateToColorPalette() }
    // "Too big" and "too small" are the words people actually arrive with,
    // and neither appears in the title - the whole reason the synonym list
    // exists. "Font size" and "zoom" are here because they are what the
    // setting is called on other platforms.
    // "Sponsor" and "skip ads" are what people type; the brand name is what
    // they type if they already know it exists. Both have to hit.
    entry(
        "sponsorblock", stringResource(R.string.sb_title), stringResource(R.string.st_group_video), Icons.Rounded.MoneyOff,
        listOf(
            "sponsor", "sponsorblock", "skip ads", "ads", "advert", "promo",
            "segments", "intro", "outro", "self promo", "sponsors", "skip"
        )
    ) { onOpenPage(SettingsPage.SPONSORBLOCK) }
    entry(
        "app_icon", stringResource(R.string.sp_app_icon), stringResource(R.string.settings_appearance), Icons.Rounded.AutoAwesome,
        listOf(
            "icon", "app icon", "launcher icon", "home screen icon", "logo",
            "shortcut icon", "alternate icon", "icon color", "icon colour",
            "icon style", "custom icon", "change icon", "app logo"
        )
    ) { onOpenPage(SettingsPage.APP_ICON) }
    entry(
        "display_size", stringResource(R.string.sp_display_size), stringResource(R.string.st_display_touch), Icons.Rounded.FormatSize,
        listOf(
            "ui scale", "scale", "zoom", "font size", "text size", "bigger",
            "smaller", "too big", "too small", "density", "dpi", "compact",
            "shrink", "enlarge", "layout size", "interface size"
        )
    ) { onOpenPage(SettingsPage.DISPLAY_SIZE) }
    entry(
        "amoled", stringResource(R.string.sp_amoled_black), stringResource(R.string.settings_theme_and_colors), Icons.Rounded.Contrast,
        listOf("amoled black", "oled", "pure black", "true black", "battery saving", "deep dark")
    ) { onOpenPage(SettingsPage.APPEARANCE) }
    entry(
        "ambient", stringResource(R.string.sp_ambient_background), stringResource(R.string.settings_player), Icons.Rounded.Palette,
        listOf("album art", "artwork", "background", "blur", "glow")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "spotlight_home", stringResource(R.string.st_home_layout), stringResource(R.string.st_home_screen), Icons.Rounded.Dashboard,
        listOf("spotlight", "classic",
            "home", "home screen", "layout", "shortcuts", "grid", "shelves",
            "quick picks", "spotify", "feed", "classic home"
        )
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "non_expressive_navigation_bar", stringResource(R.string.st_nav_style), stringResource(R.string.sp_navigation), Icons.Rounded.Dashboard,
        listOf("non-expressive", "floating", "standard",
            "navigation", "navbar", "nav bar", "short navigation bar", "compact",
            "classic", "floating", "expressive"
        )
    ) { onOpenPage(SettingsPage.NAVIGATION) }
    entry(
        "rotate_with_device", stringResource(R.string.sp_rotate_with_device), stringResource(R.string.st_display_touch), Icons.Rounded.ScreenRotation,
        listOf(
            "rotate", "rotation", "landscape", "portrait", "orientation",
            "sideways", "turn", "auto rotate", "lock"
        )
    ) { onOpenPage(SettingsPage.DISPLAY_SIZE) }
    entry(
        "draw_beside_cutout", stringResource(R.string.sp_draw_beside_cutout), stringResource(R.string.st_display_touch), Icons.Rounded.Fullscreen,
        listOf(
            "notch", "cutout", "camera", "punch hole", "safe area", "full screen",
            "fullscreen", "edge", "landscape", "overlap", "island"
        )
    ) { onOpenPage(SettingsPage.DISPLAY_SIZE) }

    // Player
    entry(
        "player_style", stringResource(R.string.st_player_style), stringResource(R.string.settings_player), Icons.Rounded.PlayCircle,
        listOf(
            "layout", "skin", "look", "classic", "gesture", "editorial", "canvas",
            "poster", "bento", "sticker", "morph", "dial"
        )
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "artwork_colors", stringResource(R.string.sp_album_art_colors), stringResource(R.string.settings_player), Icons.Rounded.Palette,
        listOf("artwork", "colour", "buttons", "tint", "cover")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "mini_player", stringResource(R.string.sp_mini_player), stringResource(R.string.settings_player), Icons.Rounded.PlayCircle,
        listOf(
            "mini player", "miniplayer", "pill", "bubble", "bar", "buttons", "previous", "next",
            "like", "shuffle", "repeat", "close", "swipe", "gesture", "skip", "dismiss",
            "cover", "spin", "morph", "color", "colour", "neutral", "accent", "shrink"
        )
    ) { onOpenPage(SettingsPage.MINI_PLAYER) }
    entry(
        "mini_player_progress", stringResource(R.string.sp_mini_progress), stringResource(R.string.sp_mini_player), Icons.Rounded.PlayCircle,
        listOf("mini player", "progress", "bar", "fill", "ring", "outline", "cover", "pill")
    ) { onOpenPage(SettingsPage.MINI_PLAYER) }

    entry(
        "motion_artwork", stringResource(R.string.sp_motion_artwork), stringResource(R.string.settings_player), Icons.Rounded.PlayCircle,
        listOf("animated", "motion", "cover", "artwork", "apple music", "canvas")
    ) { onOpenPage(SettingsPage.PLAYER) }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) entry(
        "motion_artwork_files", stringResource(R.string.sp_local_motion), stringResource(R.string.settings_player), Icons.Rounded.PlayCircle,
        listOf("animated", "motion", "cover", "webp", "local", "files", "folder", "cover.webp", "offline")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "motion_artwork_wifi", stringResource(R.string.sp_motion_artwork_wifi), stringResource(R.string.settings_player), Icons.Rounded.Wifi,
        listOf("motion", "artwork", "wifi", "wi-fi", "mobile", "data")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "motion_artwork_quality", stringResource(R.string.sp_motion_artwork_quality), stringResource(R.string.settings_player), Icons.Rounded.HighQuality,
        listOf("motion", "artwork", "quality", "resolution", "hd", "1080", "4k", "data", "canvas", "cover")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "waveform_seek_bar", stringResource(R.string.sp_waveform), stringResource(R.string.settings_player), Icons.Rounded.GraphicEq,
        listOf("waveform", "wave", "seek", "seekbar", "progress", "scrubber", "amplitude", "loudness", "bar")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "visualizer", stringResource(R.string.sp_visualizer), stringResource(R.string.settings_player), Icons.Rounded.GraphicEq,
        listOf(
            "visualizer", "visualiser", "bars", "wave", "spectrum", "fft",
            "dance", "animated", "reactive", "equalizer", "eq"
        )
    ) { onOpenPage(SettingsPage.PLAYER) }

    entry(
        "player_menu", stringResource(R.string.pm_title), stringResource(R.string.st_group_music), Icons.Rounded.MoreVert,
        listOf("menu", "options", "buttons", "hide", "reorder", "rearrange", "customise", "customize", "three dots", "crowded")
    ) { onOpenPage(SettingsPage.PLAYER_MENU) }

    // Equalizer
    entry(
        "equalizer", stringResource(R.string.eq_title), stringResource(R.string.st_group_sound), Icons.Rounded.Equalizer,
        listOf("eq", "equaliser", "bass", "treble", "sound", "preset", "boost", "vocal", "tone", "frequency")
    ) { onOpenPage(SettingsPage.EQUALIZER) }
    entry(
        "eq_headphones", stringResource(R.string.eq_section_headphones), stringResource(R.string.eq_title), Icons.Rounded.Headphones,
        listOf("autoeq", "headphone", "earbuds", "correction", "harman", "profile")
    ) { onOpenPage(SettingsPage.EQUALIZER) }
    entry(
        "eq_auto_level", stringResource(R.string.eq_auto_level), stringResource(R.string.eq_title), Icons.Rounded.Equalizer,
        listOf("preamp", "clipping", "distortion", "gain", "level")
    ) { onOpenPage(SettingsPage.EQUALIZER) }
    entry(
        "eq_per_output", stringResource(R.string.eq_per_output), stringResource(R.string.eq_title), Icons.Rounded.Headphones,
        listOf("bluetooth", "speaker", "device", "output", "wired", "car")
    ) { onOpenPage(SettingsPage.EQUALIZER) }
    entry(
        "eq_videos", stringResource(R.string.eq_videos), stringResource(R.string.eq_title), Icons.Rounded.Equalizer,
        listOf("video", "youtube", "equalizer")
    ) { onOpenPage(SettingsPage.EQUALIZER) }

    // Playback and quality
    entry(
        "crossfade", stringResource(R.string.sp_song_transitions), stringResource(R.string.settings_playback_and_quality), Icons.Rounded.GraphicEq,
        listOf("crossfade",
            "fade", "blend", "transition", "overlap", "gapless", "automix",
            "automatic", "manual", "smart transition"
        )
    ) { onOpenPage(SettingsPage.PLAYBACK) }
    entry(
        "normalizevolume", stringResource(R.string.sp_normalise_volume), stringResource(R.string.settings_playback_and_quality),
        Icons.Rounded.VolumeUp,
        // Both spellings, and the words people actually type when one song is
        // twice as loud as the last.
        listOf(
            "normalise", "normalize", "loudness", "volume", "levelling", "leveling",
            "replaygain", "gain", "too loud", "quiet", "even out"
        )
    ) { onOpenPage(SettingsPage.PLAYBACK) }
    entry(
        "autoqueue", stringResource(R.string.sp_auto_load_queue), stringResource(R.string.settings_playback_and_quality),
        Icons.AutoMirrored.Rounded.QueueMusic,
        listOf("auto-load queue", "queue", "autoplay", "radio", "recommended", "keep playing", "endless")
    ) { onOpenPage(SettingsPage.PLAYBACK) }
    entry(
        "queue_skip_recent", stringResource(R.string.sp_queue_skip_recent), stringResource(R.string.settings_playback_and_quality),
        Icons.AutoMirrored.Rounded.QueueMusic,
        listOf("repeat", "repeating", "same songs", "already played", "heard", "duplicates", "radio", "autoplay", "queue")
    ) { onOpenPage(SettingsPage.PLAYBACK) }
    entry(
        "stop_when_cleared", stringResource(R.string.sp_stop_when_cleared), stringResource(R.string.settings_playback_and_quality),
        Icons.Rounded.ClearAll,
        listOf("recents", "recent apps", "swipe away", "close app", "exit", "background", "keep playing", "stop music", "kill")
    ) { onOpenPage(SettingsPage.PLAYBACK) }
    entry(
        "pitch_control", stringResource(R.string.sp_pitch_control), stringResource(R.string.settings_playback_and_quality),
        Icons.Rounded.GraphicEq,
        listOf("pitch", "key", "semitone", "transpose", "karaoke", "tune", "lower", "higher")
    ) { onOpenPage(SettingsPage.PLAYBACK) }
    entry(
        "music_history", stringResource(R.string.sp_save_listening_history), stringResource(R.string.settings_account), Icons.Rounded.History,
        listOf(
            "history", "listening", "recently played", "played", "log", "track",
            "incognito", "private", "pause history", "clear history", "stats"
        )
    ) { onOpenPage(SettingsPage.ACCOUNT) }
    entry(
        "discord_presence", stringResource(R.string.sp_discord_presence), stringResource(R.string.st_group_account), Icons.Rounded.Public,
        listOf("discord rich presence",
            "discord", "rich presence", "rpc", "now playing", "status",
            "listening to", "profile", "integration"
        )
    ) { onOpenPage(SettingsPage.GROUP_ACCOUNT) }
    entry(
        "music_q_wifi", stringResource(R.string.sp_music_quality_wifi), stringResource(R.string.settings_playback_and_quality),
        Icons.Rounded.MusicNote,
        listOf("bitrate", "audio", "sound", "data saver", "high", "normal", "kbps")
    ) { onOpenQualityPicker(QualityDialogTarget.MUSIC_WIFI) }
    entry(
        "music_q_mobile", stringResource(R.string.sp_music_quality_mobile), stringResource(R.string.settings_playback_and_quality),
        Icons.Rounded.SignalCellularAlt,
        listOf("bitrate", "audio", "cellular", "data saver", "roaming", "kbps")
    ) { onOpenQualityPicker(QualityDialogTarget.MUSIC_MOBILE) }
    entry(
        "video_q_wifi", stringResource(R.string.sp_video_quality_wifi), stringResource(R.string.sp_video_quality), Icons.Rounded.VideoLibrary,
        listOf("resolution", "1080p", "720p", "480p", "360p", "240p", "144p", "4k", "2160", "data saver", "default quality")
    ) { onOpenQualityPicker(QualityDialogTarget.VIDEO_WIFI) }
    entry(
        "video_q_mobile", stringResource(R.string.sp_video_quality_mobile), stringResource(R.string.sp_video_quality), Icons.Rounded.SignalCellularAlt,
        listOf("resolution", "cellular", "data", "1080p", "720p", "480p", "360p", "240p", "144p", "data saver", "roaming")
    ) { onOpenQualityPicker(QualityDialogTarget.VIDEO_MOBILE) }
    entry(
        "prefer_hdr", stringResource(R.string.sp_prefer_hdr), stringResource(R.string.sp_video_quality), Icons.Rounded.HdrOn,
        listOf("hdr", "hdr10", "high dynamic range", "10 bit", "bt2020", "vp9 profile 2")
    ) { onOpenPage(SettingsPage.VIDEO_QUALITY) }
    entry(
        "frame_interpolation", stringResource(R.string.sp_frame_interpolation), stringResource(R.string.sp_video_quality), Icons.Rounded.Animation,
        listOf(
            "frame interpolation", "motion smoothing", "smooth", "60fps", "60 fps", "fps",
            "90fps", "90 fps", "120fps", "120 fps", "high refresh rate", "hz",
            "frame rate", "memc", "judder", "soap opera"
        )
    ) { onOpenPage(SettingsPage.VIDEO_QUALITY) }
    entry(
        "video_brightness", stringResource(R.string.sp_remember_brightness), stringResource(R.string.cz_video_player), Icons.Rounded.BrightnessMedium,
        listOf(
            "brightness", "dim", "slider", "fullscreen", "gesture", "reset",
            "system brightness"
        )
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    // Lives on Appearance now: haptics answer every touch in the app, not
    // playback, so both the row and this entry moved.
    entry(
        "haptics", stringResource(R.string.sp_haptics), stringResource(R.string.st_display_touch), Icons.Rounded.Vibration,
        listOf("touch feedback",
            "haptics", "vibration", "vibrate", "feedback", "touch", "buzz",
            "rumble", "feel", "silent"
        )
    ) { onOpenPage(SettingsPage.DISPLAY_SIZE) }
    entry(
        "upload_notifications", "Notify about new uploads", "Notifications",
        Icons.Rounded.NotificationsActive,
        listOf(
            "upload", "new video", "subscription notification", "background check",
            "channel alert", "notify me"
        )
    ) { onOpenPage(SettingsPage.NOTIFICATIONS) }
    // Content and feeds
    entry(
        "local_only", stringResource(R.string.sp_local_only), stringResource(R.string.st_home_screen), Icons.Rounded.CloudOff,
        listOf("offline", "airplane", "no internet", "disable youtube", "private", "data off")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "videos", stringResource(R.string.st_group_video), stringResource(R.string.st_home_screen), Icons.Rounded.SmartDisplay,
        listOf("video mode", "youtube videos", "watch", "shorts", "turn on videos", "turn off videos", "music only")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "content_mode", stringResource(R.string.sp_content_mode), stringResource(R.string.st_home_screen), Icons.Rounded.VideoLibrary,
        listOf("content mode", "video mode", "music mode", "switch", "youtube videos")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "home_toggle", stringResource(R.string.sp_home_mode_toggle), stringResource(R.string.st_home_screen), Icons.Rounded.ToggleOn,
        listOf("home screen mode toggle", "home", "header", "switcher", "quick toggle")
    ) { onOpenPage(SettingsPage.HOME_NAVIGATION) }
    entry(
        "video_home_feed", stringResource(R.string.vhc_recommendations), stringResource(R.string.vhc_title), Icons.Rounded.Recommend,
        listOf("recommendations", "suggestions", "disable home feed", "turn off feed", "video home")
    ) { onOpenPage(SettingsPage.VIDEO_HOME) }
    entry(
        "video_home_destinations", stringResource(R.string.vhc_navigation_section), stringResource(R.string.vhc_title), Icons.Rounded.Dashboard,
        listOf("tabs", "order", "rearrange", "hide home", "hide search", "hide subscriptions", "hide library")
    ) { onOpenPage(SettingsPage.VIDEO_HOME) }
    entry(
        "timed_comments", stringResource(R.string.sp_timed_comments), stringResource(R.string.cz_video_player), Icons.AutoMirrored.Rounded.Comment,
        listOf("comments", "seek bar", "timeline", "timestamps")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "shorts", stringResource(R.string.st_show_shorts), stringResource(R.string.sp_shorts), Icons.Rounded.Bolt,
        listOf("shorts",
            "shorts", "reels", "short videos", "hide shorts", "home feed",
            "normal player", "standard player", "swipe player", "vertical"
        )
    ) { onOpenPage(SettingsPage.SHORTS) }
    entry(
        "shorts_buttons", stringResource(R.string.sp_shorts_buttons), stringResource(R.string.sp_shorts), Icons.Rounded.Visibility,
        listOf("hide buttons", "like", "share", "overlay", "actions")
    ) { onShowShortsButtons() }
    entry(
        "shorts_hard_block", stringResource(R.string.sp_shorts_hard_block), stringResource(R.string.sp_shorts), Icons.Rounded.Block,
        listOf(
            "block shorts", "remove shorts", "no shorts", "disable shorts", "kill shorts",
            "hide shorts everywhere", "reels", "channel shorts tab"
        )
    ) { onOpenPage(SettingsPage.SHORTS) }
    entry(
        "subscription_refresh", stringResource(R.string.sp_subs_refresh), stringResource(R.string.settings_subscriptions),
        Icons.Rounded.Schedule,
        listOf("refresh", "reload", "interval", "manual refresh", "subscriptions feed", "every restart", "pull to refresh")
    ) { onOpenPage(SettingsPage.SUBSCRIPTIONS) }
    entry(
        "return_dislike", stringResource(R.string.sp_return_dislike), stringResource(R.string.cz_video_player), Icons.Rounded.ThumbDown,
        listOf("dislikes", "ryd", "return youtube dislike", "thumbs down", "dislike count")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "content_region", stringResource(R.string.sp_content_region), stringResource(R.string.st_discovery), Icons.Rounded.Public,
        listOf(
            "region", "country", "location", "locale", "trending", "local content",
            "recommendations region", "gl", "wrong country"
        )
    ) { onShowContentRegion() }
    entry(
        "show_recent_searches", stringResource(R.string.sp_show_recent_searches), stringResource(R.string.st_discovery), Icons.Rounded.Search,
        listOf("recent", "history", "suggestions", "search bar", "past queries", "hide")
    ) { onOpenPage(SettingsPage.DISCOVERY) }
    entry(
        "video_list_layout", stringResource(R.string.sp_video_layout), stringResource(R.string.cz_video_feed), Icons.Rounded.ViewList,
        listOf("compact", "grid", "cards", "video", "home", "small", "thumbnail", "list", "layout", "density")
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "show_related_videos", stringResource(R.string.sp_show_related_videos), stringResource(R.string.cz_video_player), Icons.Rounded.Recommend,
        listOf("related", "suggested", "up next", "recommendations", "distraction", "hide")
    ) { onOpenPage(SettingsPage.VIDEO_PLAYER) }
    entry(
        "inline_previews", stringResource(R.string.sp_inline_previews), stringResource(R.string.cz_video_feed), Icons.Rounded.SmartDisplay,
        listOf(
            "preview", "previews", "autoplay", "auto play", "hover", "card",
            "inline", "silent", "thumbnail", "motion"
        )
    ) { onOpenPage(SettingsPage.VIDEO_FEED) }
    entry(
        "not_interested", stringResource(R.string.sp_not_recommended), stringResource(R.string.st_discovery), Icons.Rounded.NotInterested,
        listOf(
            "blocked", "hidden", "not interested", "blocklist", "dont recommend",
            "blocked channels", "unhide"
        )
    ) { onNavigateToNotInterested() }
    entry(
        "taste", stringResource(R.string.taste_settings_title), stringResource(R.string.st_discovery), Icons.Rounded.Favorite,
        listOf(
            "taste", "artists", "genres", "favourite", "favorite", "recommendations",
            "follow", "following", "swipe", "personalize", "for you", "onboarding"
        )
    ) { onNavigateToTaste() }

    // Subscriptions
    entry(
        "manage_subs", stringResource(R.string.sp_manage_subscriptions), "Subscriptions", Icons.Rounded.Subscriptions,
        listOf(
            "import", "export", "opml", "takeout", "newpipe", "pipepipe", "groups",
            "channels", "follow", "backup"
        )
    ) { onNavigateToSubscriptions() }
    entry(
        "subs_source", stringResource(R.string.sp_subscriptions_shown), "Subscriptions", Icons.Rounded.FilterList,
        listOf("source", "feed", "which", "local", "account", "merged")
    ) { onOpenRoutingPicker(SubscriptionDialogTarget.SOURCE) }
    entry(
        "subs_target", stringResource(R.string.sp_subscribe_saves_to), "Subscriptions", Icons.Rounded.BookmarkAdd,
        listOf("target", "where", "device", "account", "save subscriptions")
    ) { onOpenRoutingPicker(SubscriptionDialogTarget.TARGET) }
    entry(
        "fast_subs", stringResource(R.string.sp_fast_refresh), "Subscriptions", Icons.Rounded.Bolt,
        listOf("rss", "refresh", "speed", "data usage", "feed slow", "duration badges")
    ) { onOpenPage(SettingsPage.SUBSCRIPTIONS) }

    // Storage
    entry(
        "private_downloads", stringResource(R.string.sp_private_downloads), stringResource(R.string.sp_downloads), Icons.Rounded.Security,
        listOf(
            "hidden", "hide files", "file manager", "downloads folder", "app only",
            "private storage", "gallery", "album art", "thumbnail"
        )
    ) { onOpenPage(SettingsPage.DOWNLOADS) }
    entry(
        "download_music_quality", stringResource(R.string.sp_download_music_quality), stringResource(R.string.sp_downloads), Icons.Rounded.GraphicEq,
        listOf(
            "download quality", "bitrate", "kbps", "aac", "data saver", "file size",
            "offline quality", "song download"
        )
    ) { onOpenPage(SettingsPage.DOWNLOADS) }
    entry(
        "download_lyrics", stringResource(R.string.sp_download_lyrics), stringResource(R.string.sp_downloads), Icons.Rounded.GraphicEq,
        listOf("lyrics", "lrc", "offline lyrics", "download lyrics", "synced lyrics")
    ) { onOpenPage(SettingsPage.DOWNLOADS) }
    entry(
        "download_lyrics_files", stringResource(R.string.sp_download_lyrics_files), stringResource(R.string.sp_downloads), Icons.Rounded.GraphicEq,
        listOf("lrc", "lrc files", "lyrics files", "sidecar", "documents", "other players", "poweramp")
    ) { onOpenPage(SettingsPage.DOWNLOADS) }
    entry(
        "cache_music", stringResource(R.string.sp_cache_music), stringResource(R.string.sp_cache), Icons.Rounded.Save,
        listOf("cache", "store", "replay", "offline songs", "music", "buffer")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_size", stringResource(R.string.sp_max_cache_size), stringResource(R.string.sp_cache), Icons.Rounded.Folder,
        listOf("size", "limit", "storage", "space", "mb", "gb", "how much")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "clear_cache", stringResource(R.string.ca_songs), stringResource(R.string.sp_cache), Icons.Rounded.FolderOff,
        listOf("clear", "delete", "free space", "wipe", "clean", "reset storage")
    ) { onOpenPage(SettingsPage.STORAGE) }

    entry(
        "cache_videos", stringResource(R.string.sp_cache_videos), stringResource(R.string.sp_cache), Icons.Rounded.Videocam,
        listOf("cache", "cache videos", "buffer", "preload", "playback")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_shorts", stringResource(R.string.sp_cache_shorts), stringResource(R.string.sp_cache), Icons.Rounded.PlayCircle,
        listOf("cache", "cache shorts", "buffer", "preload", "playback")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "playback_preload", stringResource(R.string.sp_playback_preload), stringResource(R.string.sp_cache), Icons.Rounded.SkipNext,
        listOf("preload", "prefetch", "automatic", "upcoming", "next song", "shorts", "buffer")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "clear_video_cache", stringResource(R.string.ca_videos), stringResource(R.string.sp_cache), Icons.Rounded.FolderOff,
        listOf("clear", "video", "cache", "free space", "temporary")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "clear_shorts_cache", stringResource(R.string.ca_shorts), stringResource(R.string.sp_cache), Icons.Rounded.FolderOff,
        listOf("clear", "shorts", "cache", "free space", "temporary")
    ) { onOpenPage(SettingsPage.STORAGE) }

    entry(
        "cache_pictures", stringResource(R.string.ca_pictures), stringResource(R.string.sp_cache), Icons.Rounded.Image,
        listOf("clear", "thumbnails", "covers", "images", "free space")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_which", stringResource(R.string.ca_which), stringResource(R.string.sp_cache), Icons.Rounded.Favorite,
        listOf("liked only", "liked songs", "cache", "which songs")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_long", stringResource(R.string.ca_long), stringResource(R.string.sp_cache), Icons.Rounded.Timer,
        listOf("long songs", "mixes", "podcast", "length", "cache")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_unfinished", stringResource(R.string.ca_unfinished), stringResource(R.string.sp_cache), Icons.Rounded.Tune,
        listOf("partial", "half", "skipped", "incomplete", "cache")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_liked_last", stringResource(R.string.ca_liked_last), stringResource(R.string.sp_cache), Icons.Rounded.Favorite,
        listOf("protect", "liked", "evict", "cache")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_keep_for", stringResource(R.string.ca_keep_for), stringResource(R.string.sp_cache), Icons.Rounded.Timer,
        listOf("video cache", "how long", "day", "week", "expire")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_video_room", stringResource(R.string.ca_video_room), stringResource(R.string.sp_cache), Icons.Rounded.Folder,
        listOf("video cache size", "limit", "storage")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "preload_count", stringResource(R.string.ca_ahead_count), stringResource(R.string.sp_cache), Icons.Rounded.SkipNext,
        listOf("preload", "prefetch", "how many", "upcoming")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "preload_much", stringResource(R.string.ca_ahead_much), stringResource(R.string.sp_cache), Icons.Rounded.SkipNext,
        listOf("preload", "whole song", "offline", "prefetch")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "preload_shorts", stringResource(R.string.ca_ahead_shorts), stringResource(R.string.sp_cache), Icons.Rounded.SkipNext,
        listOf("preload", "shorts", "prefetch")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "preload_wifi", stringResource(R.string.ca_ahead_wifi), stringResource(R.string.sp_cache), Icons.Rounded.Wifi,
        listOf("preload", "mobile data", "data saver", "metered", "wifi")
    ) { onOpenPage(SettingsPage.STORAGE) }
    entry(
        "cache_picture_room", stringResource(R.string.ca_picture_room), stringResource(R.string.sp_cache), Icons.Rounded.Folder,
        listOf("image cache", "thumbnails", "limit", "size")
    ) { onOpenPage(SettingsPage.STORAGE) }

    // Backup and restore. Three entries rather than one, because people arrive
    // at this from opposite directions - "back up" before a new phone, and
    // "restore" or "transfer" after one - and neither word finds the other.
    entry(
        "backup", stringResource(R.string.bk_create), stringResource(R.string.settings_backup_and_restore), Icons.Rounded.SettingsBackupRestore,
        listOf(
            "backup", "back up", "export", "save everything", "new phone",
            "transfer", "move", "migrate", "copy"
        )
    ) { onNavigateToBackup() }
    entry(
        "restore", stringResource(R.string.bk_restore), stringResource(R.string.settings_backup_and_restore), Icons.Rounded.Restore,
        listOf(
            "restore", "import", "recover", "reinstall", "lost", "bring back",
            "old phone", "transfer"
        )
    ) { onNavigateToBackup() }
    entry(
        "backup_playlists", stringResource(R.string.bk_hold_2), stringResource(R.string.settings_backup_and_restore), Icons.Rounded.Save,
        listOf(
            "playlists", "liked songs", "stats", "history", "keep", "protect",
            "lose", "wipe", "uninstall"
        )
    ) { onNavigateToBackup() }
    entry(
        "scheduled_backup", stringResource(R.string.bk_scheduled_title), stringResource(R.string.settings_backup_and_restore), Icons.Rounded.Schedule,
        listOf(
            "scheduled", "automatic", "schedule", "daily", "auto backup", "timer",
            "recurring", "auto", "nightly", "retention"
        )
    ) { onNavigateToBackup() }

    // Notifications - only where the platform can promote an ongoing notification
    if (supportsLiveUpdates) {
        entry(
            "live_download", stringResource(R.string.sp_live_download_updates), "Notifications", Icons.Rounded.Bolt,
            listOf("notification", "status bar", "chip", "download progress", "live update")
        ) { onOpenPage(SettingsPage.NOTIFICATIONS) }
        entry(
            "live_playback", stringResource(R.string.sp_live_playback_updates), "Notifications", Icons.Rounded.GraphicEq,
            listOf("notification", "now playing", "status bar", "chip", "live update")
        ) { onOpenPage(SettingsPage.NOTIFICATIONS) }
    }

    // Local library
    entry(
        "local_songs", stringResource(R.string.sp_load_local_songs), stringResource(R.string.st_device_songs), Icons.Rounded.Folder,
        listOf("load local songs", "device", "files", "mp3", "sd card", "my music", "scan", "offline")
    ) { onOpenPage(SettingsPage.LOCAL_LIBRARY) }
    entry(
        "excluded_folders", stringResource(R.string.sp_excluded_folders), stringResource(R.string.st_device_songs), Icons.Rounded.FolderOff,
        listOf("excluded folders", "exclude", "ignore", "hide folder", "ringtones", "whatsapp", "recordings")
    ) { onOpenFolderExclusion() }
    entry(
        "playlist_swipe", stringResource(R.string.sp_playlist_swipe), stringResource(R.string.settings_gestures), Icons.Rounded.SwapHoriz,
        listOf("swipe", "gesture", "dismiss", "remove song", "quick action", "playlist row", "swipe right", "swipe left", "play", "queue", "add to queue", "options")
    ) { onOpenPage(SettingsPage.GESTURES) }
    entry(
        "editorial_one_row", stringResource(R.string.sp_editorial_one_row), "Player", Icons.Rounded.SkipNext,
        listOf("editorial", "previous", "next", "play", "buttons", "one row", "single line", "controls", "layout")
    ) { onOpenPage(SettingsPage.PLAYER) }
    entry(
        "cover_double_tap_seek", stringResource(R.string.sp_cover_double_tap_seek), "Gestures", Icons.Rounded.SwapHoriz,
        listOf("seek", "skip ahead", "rewind", "fast forward", "10 seconds", "double tap", "cover", "artwork", "jump")
    ) { onOpenPage(SettingsPage.GESTURES) }

    // System: proxy
    entry(
        "proxy", stringResource(R.string.proxy_title), stringResource(R.string.st_group_app), Icons.Rounded.VpnLock,
        listOf(
            "proxy", "socks", "socks5", "socks 5", "http proxy", "https proxy", "proxy server",
            "vpn", "region", "country", "blocked", "not available in your country", "geo",
            "geoblock", "unblock", "privacy", "hide ip", "ip address", "anonymous", "tor",
            "shadowsocks", "network", "connection", "add proxy", "test proxy", "proxy list"
        )
    ) { onOpenPage(SettingsPage.PROXY) }
    entry(
        "proxy_fallback", stringResource(R.string.proxy_fallback), "Proxy", Icons.Rounded.Block,
        listOf("proxy down", "proxy offline", "kill switch", "killswitch", "leak", "go direct", "block")
    ) { onOpenPage(SettingsPage.PROXY) }
    entry(
        "proxy_bypass", stringResource(R.string.proxy_bypass), "Proxy", Icons.Rounded.Lan,
        listOf("bypass", "exclude", "direct", "no proxy", "local network", "lan", "home server", "koda cloud")
    ) { onOpenPage(SettingsPage.PROXY) }
    entry(
        "proxy_paste", stringResource(R.string.proxy_paste), "Proxy", Icons.Rounded.ContentPaste,
        listOf("import proxies", "paste proxy", "proxy link", "socks link", "bulk", "list of proxies")
    ) { onOpenPage(SettingsPage.PROXY) }

    // Advanced
    entry(
        "lossless", stringResource(R.string.lossless_title), stringResource(R.string.st_group_sound), Icons.Rounded.GraphicEq,
        listOf(
            "lossless", "flac", "hi-res", "hires", "hi res", "cd quality", "24-bit", "24 bit",
            "audiophile", "bit perfect", "server", "lossless server", "lossless download",
            "lossless streaming", "high quality", "best quality", "audio quality",
            "kept songs", "lossless cache", "offline lossless", "verify quality", "spectrum",
            "servers", "add server", "lossless servers", "backup server", "server order",
            "server priority", "test server", "what is a lossless server"
        )
    ) { onOpenPage(SettingsPage.LOSSLESS) }
    entry(
        "compat_scan", stringResource(R.string.sp_high_compat_scanning), stringResource(R.string.st_device_songs), Icons.Rounded.Security,
        listOf("high compatibility scanning", "advanced",
            "mediastore", "hyperos", "miui", "xiaomi", "redmi", "poco",
            "missing music", "songs not showing", "scan"
        )
    ) { onOpenPage(SettingsPage.LOCAL_LIBRARY) }
    entry(
        "battery", stringResource(R.string.sp_ignore_battery), stringResource(R.string.st_group_app), Icons.Rounded.FlashOn,
        listOf("advanced",
            "battery", "background", "playback stops", "killed", "doze",
            "optimisation", "keep alive"
        )
    ) { onOpenPage(SettingsPage.GROUP_APP) }
    entry(
        "android_auto", stringResource(R.string.sp_android_auto), stringResource(R.string.st_group_app), Icons.Rounded.DirectionsCar,
        listOf(
            "auto", "car", "vehicle", "android auto", "sideload", "unknown sources",
            "not showing in car", "play store"
        )
    ) { onOpenPage(SettingsPage.GROUP_APP) }
    entry(
        "report_bug", stringResource(R.string.sp_report_bug), stringResource(R.string.st_group_app), Icons.Rounded.BugReport,
        listOf(
            "bug report", "crash", "logs", "logcat", "feedback", "problem",
            "not working", "broken", "error", "diagnostics", "telegram"
        )
    ) { onNavigateToReportBug() }
    entry(
        "time_limit", stringResource(R.string.sp_daily_time_limit), stringResource(R.string.st_group_app), Icons.Rounded.Bedtime,
        listOf(
            "screen time", "usage", "app lock", "lock", "limit", "focus",
            "digital wellbeing", "parental", "hours", "listening time"
        )
    ) { onNavigateToTimeLimit() }

    // About
    entry(
        "announcements", stringResource(R.string.announcements_title), stringResource(R.string.us_title), Icons.Rounded.Info,
        listOf("announcements", "news", "notice", "message", "christmas", "from the developer", "notes")
    ) { onNavigateToUpdate() }
    entry(
        "about", stringResource(R.string.settings_section_about), stringResource(R.string.settings_section_about), Icons.Rounded.Info,
        listOf("version", "update", "changelog", "github", "licence", "build")
    ) { onShowAbout() }
}

/* ------------------------------------------------------------------ */
/* UI                                                                  */
/* ------------------------------------------------------------------ */

@Composable
internal fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    SearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = stringResource(R.string.ss_search_settings),
        modifier = modifier
    )
}

@Composable
internal fun SettingsSearchResultRow(
    entry: SettingsSearchEntry,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "resultScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = entry.category,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Shown when a query matches nothing - names the query so it reads as an answer. */
@Composable
internal fun SettingsSearchEmptyState(query: String) {
    SearchEmptyState(
        title = "No settings match \"$query\"",
        hint = "Try a shorter word, or what the setting does rather than its name."
    )
}
