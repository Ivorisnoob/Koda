package com.ivor.ivormusic.ui.onboarding
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.animateColorAsState
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.ivor.ivormusic.data.PlayerStyle
import com.ivor.ivormusic.ui.components.rememberPermissionState
import com.ivor.ivormusic.ui.home.HomeStylePicker
import com.ivor.ivormusic.ui.player.PlayerStylePicker
import com.ivor.ivormusic.data.SessionManager
import com.ivor.ivormusic.ui.auth.YouTubeAuthDialog
import com.ivor.ivormusic.ui.theme.ThemeMode
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

private const val ONBOARDING_PAGE_COUNT = 7

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    loadLocalSongs: Boolean,
    onLoadLocalSongsToggle: (Boolean) -> Unit,
    ambientBackground: Boolean,
    onAmbientBackgroundToggle: (Boolean) -> Unit,
    videoMode: Boolean,
    onVideoModeToggle: (Boolean) -> Unit,
    homeModeToggleEnabled: Boolean = true,
    onHomeModeToggleEnabledChange: (Boolean) -> Unit = {},
    shortsEnabled: Boolean = false,
    onShortsEnabledToggle: (Boolean) -> Unit = {},
    spotlightHome: Boolean = false,
    onSpotlightHomeChange: (Boolean) -> Unit = {},
    playerStyle: PlayerStyle,
    onPlayerStyleChange: (PlayerStyle) -> Unit,
    crossfadeEnabled: Boolean,
    onCrossfadeEnabledToggle: (Boolean) -> Unit,
    manualScanEnabled: Boolean,
    onManualScanEnabledToggle: (Boolean) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })
    val sessionManager = remember { SessionManager(context) }
    var isLoggedIn by remember { mutableStateOf(sessionManager.isLoggedIn()) }
    var showAuthDialog by remember { mutableStateOf(false) }

    val storagePermissionState = rememberPermissionState(
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    )
    val notificationPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        null
    }

    if (showAuthDialog) {
        YouTubeAuthDialog(
            onDismiss = { showAuthDialog = false },
            onAuthSuccess = {
                isLoggedIn = true
                showAuthDialog = false
            }
        )
    }

    val isLastPage = pagerState.currentPage == ONBOARDING_PAGE_COUNT - 1
    fun goTo(page: Int) {
        scope.launch { pagerState.animateScrollToPage(page) }
    }

    // Back is the previous step; from the first one it leaves, as it always did.
    BackHandler(enabled = pagerState.currentPage > 0) { goTo(pagerState.currentPage - 1) }

    val pages: @Composable (Modifier) -> Unit = { pagerModifier ->
        HorizontalPager(
            state = pagerState,
            modifier = pagerModifier,
            pageSpacing = 24.dp,
            beyondViewportPageCount = 1,
            verticalAlignment = Alignment.Top
        ) { page ->
            val pageOffset =
                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            Box(
                modifier = Modifier.graphicsLayer {
                    val fraction = 1f - pageOffset.absoluteValue.coerceIn(0f, 1f)
                    alpha = 0.3f + 0.7f * fraction
                    val scale = 0.94f + 0.06f * fraction
                    scaleX = scale
                    scaleY = scale
                }
            ) {
                when (page) {
                    0 -> WelcomePage()
                    1 -> LibraryPage(
                        loadLocalSongs = loadLocalSongs,
                        onLoadLocalSongsToggle = onLoadLocalSongsToggle,
                        storagePermissionGranted = storagePermissionState.isGranted,
                        onRequestStoragePermission = { storagePermissionState.launchPermissionRequest() }
                    )
                    2 -> YouTubePage(
                        isLoggedIn = isLoggedIn,
                        onConnectYouTube = { showAuthDialog = true }
                    )
                    3 -> VideoModePage(
                        videoMode = videoMode,
                        shortsEnabled = shortsEnabled,
                        onShortsEnabledToggle = onShortsEnabledToggle,
                        onVideoModeToggle = onVideoModeToggle,
                        homeModeToggleEnabled = homeModeToggleEnabled,
                        onHomeModeToggleEnabledChange = onHomeModeToggleEnabledChange
                    )
                    4 -> LookAndFeelPage(
                        currentThemeMode = currentThemeMode,
                        onThemeModeChange = onThemeModeChange,
                        ambientBackground = ambientBackground,
                        onAmbientBackgroundToggle = onAmbientBackgroundToggle,
                        spotlightHome = spotlightHome,
                        onSpotlightHomeChange = onSpotlightHomeChange,
                        playerStyle = playerStyle,
                        onPlayerStyleChange = onPlayerStyleChange
                    )
                    5 -> FinalTouchesPage(
                        crossfadeEnabled = crossfadeEnabled,
                        onCrossfadeEnabledToggle = onCrossfadeEnabledToggle,
                        notificationPermissionGranted = notificationPermissionState?.isGranted ?: true,
                        onRequestNotificationPermission = { notificationPermissionState?.launchPermissionRequest() },
                        manualScanEnabled = manualScanEnabled,
                        onManualScanEnabledToggle = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }
                            onManualScanEnabledToggle(enabled)
                        }
                    )
                    else -> AppTimeLimitPage()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // A tablet, or a phone on its side: the shape stands beside the page
        // instead of taking the height the page needs.
        val beside = maxWidth >= 700.dp
        val short = maxHeight < 640.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 16.dp)
        ) {
            OnboardingTopBar(
                pagerState = pagerState,
                showSkip = !isLastPage,
                onBack = { goTo(pagerState.currentPage - 1) },
                onSkip = onFinish
            )
            if (beside) {
                Row(
                    modifier = Modifier.weight(1f).padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    Box(Modifier.weight(0.38f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        OnboardingHero(pagerState, firstSize = 200.dp, size = 200.dp)
                    }
                    pages(Modifier.weight(0.62f).fillMaxHeight())
                }
            } else {
                Spacer(Modifier.height(if (short) 8.dp else 20.dp))
                OnboardingHero(
                    pagerState = pagerState,
                    firstSize = if (short) 96.dp else 168.dp,
                    size = if (short) 64.dp else 96.dp
                )
                Spacer(Modifier.height(if (short) 12.dp else 20.dp))
                pages(Modifier.weight(1f).fillMaxWidth())
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { if (isLastPage) onFinish() else goTo(pagerState.currentPage + 1) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                Text(
                    text = if (isLastPage) stringResource(R.string.ob_start_listening) else stringResource(R.string.ob_continue),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isLastPage) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null
                )
            }
        }
    }
}

/** Back, how far along you are, and the way out. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OnboardingTopBar(
    pagerState: PagerState,
    showSkip: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit
) {
    val step = stringResource(R.string.ob_step, pagerState.currentPage + 1, ONBOARDING_PAGE_COUNT)
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedVisibility(visible = pagerState.currentPage > 0) {
            FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
        }
        Row(
            modifier = Modifier.weight(1f).semantics { contentDescription = step },
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(ONBOARDING_PAGE_COUNT) { index ->
                val current = index == pagerState.currentPage
                val weight by animateFloatAsState(
                    targetValue = if (current) 2.4f else 1f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "stepWidth"
                )
                val color by animateColorAsState(
                    targetValue = if (index <= pagerState.currentPage) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "stepColor"
                )
                // The spring overshoots, and a weight may not reach zero.
                Box(
                    Modifier
                        .weight(weight.coerceAtLeast(0.5f))
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
        AnimatedVisibility(visible = showSkip) {
            TextButton(onClick = onSkip) { Text(stringResource(R.string.ob_skip)) }
        }
    }
}

/** What stands for each page: the shape and the icon it settles into. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val PAGE_MARKS: List<Pair<RoundedPolygon, ImageVector>> = listOf(
    MaterialShapes.Cookie9Sided to Icons.Rounded.MusicNote,
    MaterialShapes.Circle to Icons.Rounded.Folder,
    MaterialShapes.Flower to Icons.Rounded.CloudSync,
    MaterialShapes.Arch to Icons.Rounded.Videocam,
    MaterialShapes.Diamond to Icons.Rounded.Palette,
    MaterialShapes.Pill to Icons.Rounded.Tune,
    MaterialShapes.SoftBurst to Icons.Rounded.Bedtime,
)

/**
 * One shape for the whole setup, morphing from each page's into the next under
 * the finger. It moves only when the pages do, so nothing animates while
 * someone is reading. [firstSize] is its size on the welcome page.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OnboardingHero(pagerState: PagerState, firstSize: Dp, size: Dp) {
    val position = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, PAGE_MARKS.lastIndex.toFloat())
    val from = position.toInt().coerceAtMost(PAGE_MARKS.lastIndex - 1)
    val fraction = position - from
    val morph = remember(from) { Morph(PAGE_MARKS[from].first, PAGE_MARKS[from + 1].first) }
    val shown = lerp(firstSize, size, position.coerceIn(0f, 1f))
    Box(modifier = Modifier.size(shown), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(MorphShape(morph, fraction))
                .background(MaterialTheme.colorScheme.primaryContainer)
        )
        Icon(
            imageVector = PAGE_MARKS[if (fraction < 0.5f) from else from + 1].second,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .size(shown * 0.4f)
                // Gone at the half way point, where one icon becomes the next.
                .graphicsLayer { alpha = (fraction - 0.5f).absoluteValue * 2f }
        )
    }
}

// ---------------- Pages ----------------

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WelcomePage() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.ob_welcome_title),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.ob_welcome_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                FeatureRow(
                    icon = Icons.Rounded.CloudSync,
                    shape = MaterialShapes.Flower,
                    title = stringResource(R.string.ob_feat_stream_title),
                    subtitle = stringResource(R.string.ob_feat_stream_sub)
                )
                FeatureRow(
                    icon = Icons.Rounded.Folder,
                    shape = MaterialShapes.Circle,
                    title = stringResource(R.string.ob_feat_local_title),
                    subtitle = stringResource(R.string.ob_feat_local_sub)
                )
                FeatureRow(
                    icon = Icons.Rounded.Palette,
                    shape = MaterialShapes.SoftBurst,
                    title = stringResource(R.string.ob_feat_custom_title),
                    subtitle = stringResource(R.string.ob_feat_custom_sub)
                )
            }
        }
    }
}

@Composable
private fun LibraryPage(
    loadLocalSongs: Boolean,
    onLoadLocalSongsToggle: (Boolean) -> Unit,
    storagePermissionGranted: Boolean,
    onRequestStoragePermission: () -> Unit
) {
    OnboardingPageScaffold(
        title = stringResource(R.string.ob_page_your_music),
        body = stringResource(R.string.ob_page_your_music_body)
    ) {
        SettingSwitchRow(
            icon = Icons.Rounded.Folder,
            title = stringResource(R.string.ob_scan_device_audio),
            subtitle = stringResource(R.string.ob_scan_device_audio_sub),
            checked = loadLocalSongs,
            onCheckedChange = onLoadLocalSongsToggle
        )

        AnimatedVisibility(visible = loadLocalSongs) {
            PermissionRow(
                icon = Icons.Rounded.Album,
                title = stringResource(R.string.ob_music_access),
                subtitle = if (storagePermissionGranted) {
                    stringResource(R.string.ob_audio_access_allowed)
                } else {
                    stringResource(R.string.ob_audio_access_needed)
                },
                granted = storagePermissionGranted,
                actionLabel = stringResource(R.string.ob_allow),
                onAction = onRequestStoragePermission
            )
        }

        HintText(stringResource(R.string.ob_hint_only_audio))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun YouTubePage(
    isLoggedIn: Boolean,
    onConnectYouTube: () -> Unit
) {
    OnboardingPageScaffold(
        title = stringResource(R.string.settings_section_youtube_music),
        body = stringResource(R.string.ob_page_ytmusic_body)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isLoggedIn) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.secondaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLoggedIn) Icons.Rounded.Check else Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = if (isLoggedIn) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Column {
                        Text(
                            text = if (isLoggedIn) stringResource(R.string.ob_account_connected) else stringResource(R.string.ob_not_connected),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isLoggedIn) {
                                stringResource(R.string.ob_recs_ready)
                            } else {
                                stringResource(R.string.ob_optional_sign_in_later)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isLoggedIn) {
                    Button(
                        onClick = onConnectYouTube,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(stringResource(R.string.sp_connect_youtube_music))
                    }
                }
            }
        }

        HintText(stringResource(R.string.ob_hint_session_secure))
    }
}

@Composable
private fun VideoModePage(
    videoMode: Boolean,
    onVideoModeToggle: (Boolean) -> Unit,
    homeModeToggleEnabled: Boolean,
    onHomeModeToggleEnabledChange: (Boolean) -> Unit,
    shortsEnabled: Boolean,
    onShortsEnabledToggle: (Boolean) -> Unit
) {
    OnboardingPageScaffold(
        title = stringResource(R.string.ob_page_video_mode),
        body = stringResource(R.string.ob_page_video_mode_body)
    ) {
        SettingSwitchRow(
            icon = Icons.Rounded.Videocam,
            title = stringResource(R.string.ob_enable_video_mode),
            subtitle = stringResource(R.string.ob_enable_video_mode_sub),
            checked = videoMode,
            onCheckedChange = onVideoModeToggle
        )

        SettingSwitchRow(
            icon = Icons.Rounded.ToggleOn,
            title = stringResource(R.string.ob_home_switch),
            subtitle = stringResource(R.string.ob_home_switch_sub),
            checked = homeModeToggleEnabled,
            onCheckedChange = onHomeModeToggleEnabledChange
        )

        SettingSwitchRow(
            icon = Icons.Rounded.Bolt,
            title = stringResource(R.string.sp_shorts),
            subtitle = stringResource(R.string.ob_shorts_sub),
            checked = shortsEnabled,
            onCheckedChange = onShortsEnabledToggle
        )

        ShortsWarningCard()

        HintText(stringResource(R.string.ob_off_hint))
    }
}

/**
 * Deliberate friction before enabling the Shorts swipe player: endless
 * short-form feeds are engineered to be compulsive, so Koda ships it off and
 * warns before the user opts in.
 */
@Composable
private fun ShortsWarningCard() {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = stringResource(R.string.ob_shorts_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LookAndFeelPage(
    currentThemeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    ambientBackground: Boolean,
    onAmbientBackgroundToggle: (Boolean) -> Unit,
    spotlightHome: Boolean,
    onSpotlightHomeChange: (Boolean) -> Unit,
    playerStyle: PlayerStyle,
    onPlayerStyleChange: (PlayerStyle) -> Unit
) {
    OnboardingPageScaffold(
        title = stringResource(R.string.ob_page_look_and_feel),
        body = stringResource(R.string.ob_look_and_feel_body)
    ) {
        val systemLabel = stringResource(R.string.theme_system)
        val darkLabel = stringResource(R.string.theme_dark)
        val lightLabel = stringResource(R.string.theme_light)
        ChoiceCard(title = stringResource(R.string.sp_theme)) {
            ConnectedChoiceGroup(
                options = listOf(
                    ThemeMode.SYSTEM to systemLabel,
                    ThemeMode.DARK to darkLabel,
                    ThemeMode.LIGHT to lightLabel
                ),
                selected = currentThemeMode,
                onSelect = onThemeModeChange
            )
        }

        SettingSwitchRow(
            icon = Icons.Rounded.Wallpaper,
            title = stringResource(R.string.ob_ambient_artwork),
            subtitle = stringResource(R.string.ob_ambient_artwork_sub),
            checked = ambientBackground,
            onCheckedChange = onAmbientBackgroundToggle
        )

        ChoiceCard(title = stringResource(R.string.ob_home_screen_card)) {
            Text(
                text = stringResource(R.string.ob_home_screen_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            HomeStylePicker(
                spotlightHome = spotlightHome,
                onSpotlightHomeChange = onSpotlightHomeChange
            )
        }

        ChoiceCard(title = stringResource(R.string.ob_player_style_card)) {
            Text(
                text = stringResource(R.string.ob_player_style_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            PlayerStylePicker(
                currentStyle = playerStyle,
                onStyleSelected = onPlayerStyleChange
            )
        }
    }
}

@Composable
private fun FinalTouchesPage(
    crossfadeEnabled: Boolean,
    onCrossfadeEnabledToggle: (Boolean) -> Unit,
    notificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    manualScanEnabled: Boolean,
    onManualScanEnabledToggle: (Boolean) -> Unit
) {
    OnboardingPageScaffold(
        title = stringResource(R.string.ob_page_final_touches),
        body = stringResource(R.string.ob_page_final_touches_body)
    ) {
        SettingSwitchRow(
            icon = Icons.Rounded.GraphicEq,
            title = stringResource(R.string.ob_crossfade),
            subtitle = stringResource(R.string.ob_crossfade_sub),
            checked = crossfadeEnabled,
            onCheckedChange = onCrossfadeEnabledToggle
        )

        PermissionRow(
            icon = Icons.Rounded.NotificationsActive,
            title = stringResource(R.string.ob_playback_notifications),
            subtitle = if (notificationPermissionGranted) {
                stringResource(R.string.ob_notif_ready)
            } else {
                stringResource(R.string.ob_notif_enable)
            },
            granted = notificationPermissionGranted,
            actionLabel = stringResource(R.string.ob_enable),
            onAction = onRequestNotificationPermission
        )

        SettingSwitchRow(
            icon = Icons.Rounded.PhoneAndroid,
            title = stringResource(R.string.ob_high_compat_scan),
            subtitle = stringResource(R.string.ob_high_compat_scan_sub),
            checked = manualScanEnabled,
            onCheckedChange = onManualScanEnabledToggle
        )
    }
}

/**
 * The last onboarding page: the optional daily time limit. Off by default;
 * enabling it here applies one budget to every weekday, and the per-day
 * editor lives in Settings > Advanced for anyone who wants finer control.
 *
 * Owns its [ThemePreferences] directly, like this screen already does for
 * SessionManager - nothing else needs to react to the choice while the page
 * is up.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppTimeLimitPage() {
    val context = LocalContext.current
    val prefs = remember { com.ivor.ivormusic.data.ThemePreferences(context) }
    var enabled by remember { mutableStateOf(prefs.isTimeLimitEnabled()) }
    var dailyMinutes by remember {
        val budgets =
            com.ivor.ivormusic.data.AppTimeLimit.parseBudgets(prefs.getTimeLimitBudgets())
        val uniform = budgets.values.distinct().singleOrNull()
        mutableStateOf(uniform ?: com.ivor.ivormusic.data.AppTimeLimit.DEFAULT_DAILY_MINUTES)
    }

    fun applyPreset(minutes: Int) {
        dailyMinutes = minutes
        prefs.setAllTimeLimitBudgets(minutes)
        if (!enabled) {
            enabled = true
            prefs.setTimeLimitEnabled(true)
        }
    }

    OnboardingPageScaffold(
        title = stringResource(R.string.ob_page_daily_limit),
        body = stringResource(R.string.ob_page_daily_limit_body)
    ) {
        SettingSwitchRow(
            icon = Icons.Rounded.Bedtime,
            title = stringResource(R.string.ob_limit_my_listening),
            subtitle = stringResource(R.string.ob_limit_my_listening_sub),
            checked = enabled,
            onCheckedChange = { on ->
                enabled = on
                prefs.setTimeLimitEnabled(on)
                if (on) prefs.setAllTimeLimitBudgets(dailyMinutes)
            }
        )

        AnimatedVisibility(visible = enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.ob_every_day),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 120, 180, 300, 480).forEach { minutes ->
                        FilterChip(
                            selected = dailyMinutes == minutes,
                            onClick = { applyPreset(minutes) },
                            label = {
                                Text(
                                    com.ivor.ivormusic.data.AppTimeLimit.formatBudget(minutes)
                                )
                            }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.ob_hint_weekday_hours),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------- Building blocks ----------------

@Composable
private fun OnboardingPageScaffold(
    title: String,
    body: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        content()
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    shape: RoundedPolygon,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(PolygonShape(shape))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tile by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "switchTile"
    )
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
        onClick = { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tile),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (granted) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.Check else icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = stringResource(R.string.cd_granted),
                    tint = MaterialTheme.colorScheme.primary
                )
            } else {
                FilledTonalButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun ChoiceCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ConnectedChoiceGroup(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, (value, label) ->
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = selected == value,
                onCheckedChange = { onSelect(value) },
                modifier = Modifier.weight(1f),
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = label,
                    fontWeight = if (selected == value) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun HintText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

// ---------------- Shapes ----------------

private class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = polygon.toPath().asComposePath()
        val matrix = Matrix()
        val bounds = polygon.calculateBounds()
        val boundsWidth = bounds[2] - bounds[0]
        val boundsHeight = bounds[3] - bounds[1]

        matrix.scale(size.width / boundsWidth, size.height / boundsHeight)
        matrix.translate(-bounds[0], -bounds[1])
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

private class MorphShape(
    private val morph: Morph,
    private val progress: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = morph.toPath(progress).asComposePath()
        val matrix = Matrix()
        val bounds = morph.calculateBounds()
        val boundsWidth = bounds[2] - bounds[0]
        val boundsHeight = bounds[3] - bounds[1]

        matrix.scale(size.width / boundsWidth, size.height / boundsHeight)
        matrix.translate(-bounds[0], -bounds[1])
        path.transform(matrix)
        return Outline.Generic(path)
    }
}
