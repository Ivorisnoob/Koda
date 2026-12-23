package com.ivor.ivormusic.ui.settings

import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Recommend
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.VideoCentreButtons
import com.ivor.ivormusic.data.VideoGestureCustomization
import com.ivor.ivormusic.data.VideoTimeDisplay

/**
 * The video player's optional gestures, each with a switch.
 *
 * Read and written through the page's own `ThemePreferences`, as the mini
 * player's page is: the player's gesture surface holds an instance of its own
 * and follows the stored value, so a switch here reaches a video that is
 * already playing.
 */
@Composable
internal fun VideoPlayerSettingsPage(
    rememberBrightness: Boolean,
    onRememberBrightnessToggle: (Boolean) -> Unit,
    timedComments: Boolean,
    onTimedCommentsToggle: (Boolean) -> Unit,
    returnDislike: Boolean,
    onReturnDislikeToggle: (Boolean) -> Unit,
    showRelatedVideos: Boolean,
    onShowRelatedVideosToggle: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val gestures by prefs.videoGestures.collectAsState()
    val pipButtons by prefs.pipButtons.collectAsState()

    SettingsDetailScaffold(
        title = stringResource(R.string.cz_video_player),
        onBack = onBack
    ) {
        item {
            SettingsSection(title = stringResource(R.string.sp_mini_gestures)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.FastForward,
                        title = stringResource(R.string.cz_video_hold_speed),
                        subtitle = stringResource(R.string.cz_video_hold_speed_sub),
                        enabled = gestures.holdToSpeedUp,
                        onToggle = { prefs.setVideoGestures(gestures.copy(holdToSpeedUp = it)) }
                    )
                    val holdSpeeds = VideoGestureCustomization.HOLD_SPEEDS
                    SettingsChoiceRow(
                        icon = Icons.Rounded.Speed,
                        title = stringResource(R.string.cz_video_hold_rate),
                        subtitle = stringResource(R.string.cz_video_hold_rate_sub),
                        labels = holdSpeeds.map { stringResource(R.string.cz_video_hold_rate_value, it.toInt()) },
                        selectedIndex = holdSpeeds.indexOf(gestures.holdSpeed),
                        onSelect = { prefs.setVideoGestures(gestures.copy(holdSpeed = holdSpeeds[it])) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.LightMode,
                        title = stringResource(R.string.cz_video_brightness),
                        subtitle = stringResource(R.string.cz_video_brightness_sub),
                        enabled = gestures.brightnessSwipe,
                        onToggle = { prefs.setVideoGestures(gestures.copy(brightnessSwipe = it)) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.cz_video_volume),
                        subtitle = stringResource(R.string.cz_video_volume_sub),
                        enabled = gestures.volumeSwipe,
                        onToggle = { prefs.setVideoGestures(gestures.copy(volumeSwipe = it)) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.PlayCircle,
                        title = stringResource(R.string.cz_video_double_tap_pause),
                        subtitle = stringResource(R.string.cz_video_double_tap_pause_sub),
                        enabled = gestures.doubleTapMiddleToPause,
                        onToggle = { prefs.setVideoGestures(gestures.copy(doubleTapMiddleToPause = it)) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.BrightnessMedium,
                        title = stringResource(R.string.sp_remember_brightness),
                        subtitle = stringResource(
                            if (rememberBrightness) R.string.st_brightness_kept else R.string.st_brightness_system
                        ),
                        enabled = rememberBrightness,
                        onToggle = onRememberBrightnessToggle,
                        explanation = stringResource(R.string.si_brightness)
                    )
                }
                SettingsFootnote(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.cz_video_gestures_note)
                )
            }
        }
        item {
            SettingsSection(title = stringResource(R.string.cz_video_controls)) {
                SettingsCard {
                    val delays = VideoGestureCustomization.CONTROLS_HIDE_SECONDS
                    SettingsChoiceRow(
                        icon = Icons.Rounded.Timer,
                        title = stringResource(R.string.cz_video_controls_hide),
                        subtitle = stringResource(R.string.cz_video_controls_hide_sub),
                        labels = delays.map { stringResource(R.string.cz_video_controls_hide_value, it) },
                        selectedIndex = delays.indexOf(gestures.controlsHideSeconds),
                        onSelect = {
                            prefs.setVideoGestures(gestures.copy(controlsHideSeconds = delays[it]))
                        }
                    )
                    val centreChoices = VideoCentreButtons.entries
                    SettingsChoiceRow(
                        icon = Icons.Rounded.SkipNext,
                        title = stringResource(R.string.cz_video_centre),
                        subtitle = stringResource(R.string.cz_video_centre_sub),
                        labels = centreChoices.map { choice ->
                            stringResource(
                                when (choice) {
                                    VideoCentreButtons.SKIP -> R.string.cz_video_centre_skip
                                    VideoCentreButtons.PREVIOUS_NEXT -> R.string.cz_video_centre_videos
                                    VideoCentreButtons.BOTH -> R.string.cz_video_centre_both
                                }
                            )
                        },
                        selectedIndex = centreChoices.indexOf(gestures.centreButtons),
                        onSelect = {
                            prefs.setVideoGestures(gestures.copy(centreButtons = centreChoices[it]))
                        }
                    )
                    val skipSteps = VideoGestureCustomization.SKIP_SECONDS
                    SettingsChoiceRow(
                        icon = Icons.Rounded.FastForward,
                        title = stringResource(R.string.cz_video_skip_amount),
                        subtitle = stringResource(R.string.cz_video_skip_amount_sub),
                        labels = skipSteps.map { stringResource(R.string.cz_video_skip_amount_value, it) },
                        selectedIndex = skipSteps.indexOf(gestures.skipSeconds),
                        onSelect = {
                            prefs.setVideoGestures(gestures.copy(skipSeconds = skipSteps[it]))
                        }
                    )
                    val timeChoices = VideoTimeDisplay.entries
                    SettingsChoiceRow(
                        icon = Icons.Rounded.Schedule,
                        title = stringResource(R.string.cz_video_time_display),
                        subtitle = stringResource(R.string.cz_video_time_display_sub),
                        labels = timeChoices.map { choice ->
                            stringResource(
                                when (choice) {
                                    VideoTimeDisplay.ELAPSED_TOTAL -> R.string.cz_video_time_total
                                    VideoTimeDisplay.ELAPSED_REMAINING -> R.string.cz_video_time_left
                                    VideoTimeDisplay.ENDS_AT -> R.string.cz_video_time_ends
                                }
                            )
                        },
                        selectedIndex = timeChoices.indexOf(gestures.timeDisplay),
                        onSelect = {
                            prefs.setVideoGestures(gestures.copy(timeDisplay = timeChoices[it]))
                        }
                    )
                    val buttons = listOf(
                        R.string.st_button_captions to gestures.showCaptions,
                        R.string.st_button_fullscreen to gestures.showFullscreen,
                        R.string.st_button_lock to gestures.showScreenLock,
                        R.string.st_button_pip to gestures.showPipButton,
                        R.string.st_button_speed to gestures.showSpeedShortcut,
                    )
                    SettingsChipsRow(
                        icon = Icons.Rounded.Visibility,
                        title = stringResource(R.string.st_player_buttons),
                        subtitle = stringResource(R.string.st_player_buttons_sub),
                        labels = buttons.map { stringResource(it.first) },
                        isSelected = { buttons[it].second },
                        onClick = { index ->
                            val show = !buttons[index].second
                            prefs.setVideoGestures(
                                when (index) {
                                    0 -> gestures.copy(showCaptions = show)
                                    1 -> gestures.copy(showFullscreen = show)
                                    2 -> gestures.copy(showScreenLock = show)
                                    3 -> gestures.copy(showPipButton = show)
                                    else -> gestures.copy(showSpeedShortcut = show)
                                }
                            )
                        }
                    )
                    val pipChoices = listOf(
                        ThemePreferences.PIP_BUTTONS_VIDEOS,
                        ThemePreferences.PIP_BUTTONS_SEEK,
                    )
                    SettingsChoiceRow(
                        icon = Icons.Rounded.PictureInPictureAlt,
                        title = stringResource(R.string.sp_pip_buttons),
                        subtitle = stringResource(
                            if (pipButtons == ThemePreferences.PIP_BUTTONS_SEEK) {
                                R.string.sp_pip_buttons_seek_sub
                            } else {
                                R.string.sp_pip_buttons_videos_sub
                            }
                        ),
                        labels = listOf(
                            stringResource(R.string.sp_pip_buttons_videos),
                            stringResource(R.string.sp_pip_buttons_seek),
                        ),
                        selectedIndex = pipChoices.indexOf(pipButtons).coerceAtLeast(0),
                        onSelect = { prefs.setPipButtons(pipChoices[it]) }
                    )
                }
            }
        }
        item {
            SettingsSection(title = stringResource(R.string.st_section_around_video)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.vpc_skip_silence),
                        subtitle = stringResource(R.string.st_skip_silence_sub),
                        enabled = gestures.skipSilence,
                        onToggle = { prefs.setVideoGestures(gestures.copy(skipSilence = it)) },
                        explanation = stringResource(R.string.si_skip_silence)
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Recommend,
                        title = stringResource(R.string.sp_show_related_videos),
                        subtitle = stringResource(R.string.sp_show_related_videos_sub),
                        enabled = showRelatedVideos,
                        onToggle = onShowRelatedVideosToggle,
                        explanation = stringResource(R.string.si_related_videos)
                    )
                    SettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.Comment,
                        title = stringResource(R.string.sp_timed_comments),
                        subtitle = stringResource(R.string.st_timed_comments_sub),
                        enabled = timedComments,
                        onToggle = onTimedCommentsToggle,
                        explanation = stringResource(R.string.si_timed_comments)
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.ThumbDown,
                        title = stringResource(R.string.sp_return_dislike),
                        subtitle = stringResource(R.string.sp_return_dislike_sub),
                        enabled = returnDislike,
                        onToggle = onReturnDislikeToggle,
                        explanation = stringResource(R.string.si_return_dislike)
                    )
                }
            }
        }
    }
}

/** The video player's gestures in a few words, for the row that opens this page. */
@Composable
internal fun videoPlayerSummary(): String {
    val context = LocalContext.current
    val gestures by remember(context) { ThemePreferences(context) }.videoGestures.collectAsState()
    return when (val off = gestures.offCount) {
        0 -> stringResource(R.string.cz_video_gestures_all)
        3 -> stringResource(R.string.cz_video_gestures_none)
        else -> pluralStringResource(R.plurals.cz_video_gestures_some, off, off)
    }
}
