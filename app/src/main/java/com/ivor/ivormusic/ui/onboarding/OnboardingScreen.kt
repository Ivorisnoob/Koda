package com.ivor.ivormusic.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.data.KodaAvatar
import com.ivor.ivormusic.data.KodaAvatarColors
import com.ivor.ivormusic.data.KodaProfileCard
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.data.Profile
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.data.SessionManager
import com.ivor.ivormusic.ui.auth.YouTubeAuthDialog
import com.ivor.ivormusic.ui.components.PermissionState
import com.ivor.ivormusic.ui.components.rememberPermissionState
import com.ivor.ivormusic.ui.profile.ProfileAvatar
import com.ivor.ivormusic.ui.profile.hasKodaFace
import com.ivor.ivormusic.ui.settings.CloudSetupLayer
import com.ivor.ivormusic.ui.settings.CloudSheet
import com.ivor.ivormusic.ui.settings.CloudSheetPage
import com.ivor.ivormusic.ui.settings.pageSheet
import com.ivor.ivormusic.ui.settings.rememberCloudSetup
import com.ivor.ivormusic.ui.theme.SeededTheme
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay

/** The steps of the setup, in order. HELLO and HEY are the two big moments, with nothing to decide. */
private enum class Step { HELLO, YOU, CLOUD, WANT, LOOK, PLAYER, LIVE, FEEL, SOUND, HEY }

/**
 * Koda's welcome. The listener makes a face, and the pages are the colour of that face until they
 * pick a palette of their own on LOOK. A page asks one thing, and a row is there only when an
 * earlier answer makes it matter. How it should look: `m3-expressive` in Harsh's notes.
 */
@Composable
fun OnboardingScreen(settings: OnboardingSettings, onFinish: () -> Unit) {
    val context = LocalContext.current
    // Signing in to Google can make another profile, so the active one is followed.
    val profileManager = remember { ProfileManager(context) }
    val profiles by profileManager.profiles.collectAsStateWithLifecycle()
    val activeProfileId by profileManager.activeProfileId.collectAsStateWithLifecycle()
    val profile = profiles.firstOrNull { it.id == activeProfileId } ?: profileManager.active()
    val store = remember { KodaProfileStore(context) }
    val cards by store.cards.collectAsStateWithLifecycle()
    val card = cards[profile.id] ?: KodaProfileCard()
    val cloud by KodaCloud.state.collectAsStateWithLifecycle()

    // A Google profile has its name and picture from Google, and a build without Koda Cloud has nothing to offer there.
    val steps = remember(profile.isLocal, cloud.isAvailable) {
        Step.entries.filter { (it != Step.YOU || profile.isLocal) && (it != Step.CLOUD || cloud.isAvailable) }
    }
    var step by rememberSaveable { mutableStateOf(Step.HELLO) }
    // By order and not by position: the step being shown can itself drop out of the list.
    val previous = steps.lastOrNull { it < step }
    val next = steps.firstOrNull { it > step }

    val sessionManager = remember { SessionManager(context) }
    var signIns by remember { mutableIntStateOf(0) }
    val isLoggedIn = remember(profile.id, profile.isLocal, signIns) { sessionManager.isLoggedIn() }
    val cloudSetup = rememberCloudSetup()
    var showAuthDialog by remember { mutableStateOf(false) }
    val songAccess = rememberPermissionState(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
    )
    val notifyAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
    } else null
    // Read here: the state object stays the same one, so a page holding only that would not redraw.
    val canReadSongs = songAccess.isGranted
    val canNotify = notifyAccess?.isGranted ?: true
    val askForSongs = rememberAsk(songAccess)
    val askToNotify = notifyAccess?.let { rememberAsk(it) } ?: {}
    // The deep scan reads folders itself, which Android 11 and up ask for on a page of their own.
    val withScanAccess = settings.copy(onDeepScan = { on ->
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
        }
        settings.onDeepScan(on)
    })

    // Back is the previous step; from the first one it leaves, as it always did.
    BackHandler(enabled = previous != null) { previous?.let { step = it } }

    val face = card.avatar ?: KodaAvatar.forSeed(profile.id)
    val seed = if (step < Step.LOOK && hasKodaFace(profile, card)) {
        Color(KodaAvatarColors[Math.floorMod(face.color, KodaAvatarColors.size)].blush)
    } else null

    SeededTheme(seed, settings.palette) {
        val motion = MaterialTheme.motionScheme
        val scheme = MaterialTheme.colorScheme
        val tone = scheme.tone(second = step.ordinal % 2 == 1)
        val page by animateColorAsState(tone.page, motion.defaultEffectsSpec(), label = "page")
        // Inside the theme: these open over the page, and are the page's colours.
        if (showAuthDialog) YouTubeAuthDialog(
            onDismiss = { showAuthDialog = false },
            onAuthSuccess = {
                signIns++
                showAuthDialog = false
            }
        )
        InColoursOf(tone) { CloudSetupLayer(cloudSetup, stepsInPage = true) }
        // Making, joining or recovering a Koda Cloud account is a page of the setup, after the one it was asked on.
        val sheet = cloudSetup.pageSheet
        CompositionLocalProvider(LocalTone provides tone, LocalContentColor provides tone.onPage) {
            BoxWithConstraints(Modifier.fillMaxSize().background(page)) {
                // Measured outside the insets, so the keyboard doesn't change the layout under a finger.
                val room = Room(width = maxWidth, height = maxHeight)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp, bottom = 16.dp)
                ) {
                    TopBar(at = steps.count { it <= step }, count = steps.size - 1, showing = step != Step.HEY, onSkip = onFinish,
                        onClose = sheet?.let { { cloudSetup.sheet = null } })
                    val slide = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                    val fade = motion.defaultEffectsSpec<Float>()
                    AnimatedContent(
                        Shown(step, sheet), label = "step",
                        contentKey = { it.step to it.sheet?.let { open -> open::class } },
                        transitionSpec = {
                            val way = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(slide) { it / 3 * way } + fadeIn(fade)) togetherWith
                                (slideOutHorizontally(slide) { -it / 3 * way } + fadeOut(fade))
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { (shown, open) ->
                        // Its own colours, so the page on its way out keeps them.
                        val own = scheme.tone(second = shown.ordinal % 2 == 1)
                        CompositionLocalProvider(LocalTone provides own, LocalContentColor provides own.onPage) {
                            if (open != null) InColoursOf(own) { CloudSheetPage(cloudSetup, open) } else when (shown) {
                                Step.HELLO -> Moment(
                                    room, stringResource(R.string.ob_hello), stringResource(R.string.ob_hello_line)
                                ) { size -> Cast(MaterialShapes.Cookie9Sided, size) { cast, _ -> AppMark(cast * 0.36f) } }

                                Step.YOU -> Page(
                                    room, stringResource(R.string.ob_you_title), null,
                                    hero = { YouHero(profile, card, it) }
                                ) { YouPage(profile, card, store, profileManager) }

                                Step.CLOUD -> Page(
                                    room, stringResource(R.string.ob_cloud_title),
                                    stringResource(if (cloud.hasAccount) R.string.ob_hint_friends_see else R.string.ob_cloud_line),
                                    hero = { CloudHero(profile, card, cloud.hasAccount, it) }
                                ) { CloudPage(isLoggedIn, cloudSetup) { showAuthDialog = true } }

                                Step.WANT -> Page(room, stringResource(R.string.ob_want_title), null) {
                                    WantPage(withScanAccess, canReadSongs, askForSongs)
                                }

                                Step.LOOK -> Page(room, stringResource(R.string.ob_look_title), null) { LookPage(settings) }

                                Step.PLAYER -> Page(
                                    room, stringResource(R.string.ob_player_title), stringResource(R.string.ob_player_line), wide = true
                                ) {
                                    val spare = room.height - if (room.beside) 260.dp else 440.dp
                                    PlayerCarousel(settings.playerStyle, spare.coerceIn(200.dp, 460.dp), settings.onPlayerStyle)
                                }

                                Step.LIVE -> Page(
                                    room, stringResource(R.string.ob_live_title), stringResource(R.string.ob_live_line)
                                ) { LivePage(settings) }

                                Step.FEEL -> Page(room, stringResource(R.string.ob_feel_title), null) { FeelPage(settings) }

                                Step.SOUND -> Page(room, stringResource(R.string.ob_sound_title), null) {
                                    SoundPage(settings, cloud.hasAccount, canNotify, askToNotify)
                                }

                                Step.HEY -> Hey(room, profile, card, onFinish)
                            }
                        }
                    }
                    // A step has its own button, so these make way for it.
                    if (step != Step.HEY) AnimatedVisibility(
                        visible = sheet == null,
                        enter = fadeIn(fade) + expandVertically(motion.defaultSpatialSpec()),
                        exit = fadeOut(fade) + shrinkVertically(motion.defaultSpatialSpec())
                    ) {
                        BottomButtons(
                            big = step == Step.HELLO && !room.short,
                            short = room.short,
                            label = stringResource(
                                when {
                                    step == Step.HELLO -> R.string.ob_lets_go
                                    step == Step.CLOUD && !cloud.hasAccount && !isLoggedIn -> R.string.ob_not_now
                                    step == Step.SOUND -> R.string.ob_done
                                    else -> R.string.ob_continue
                                }
                            ),
                            // Going on without Koda Cloud is fine, and is not the button to look at there.
                            quiet = step == Step.CLOUD && !cloud.hasAccount && !isLoggedIn,
                            onBack = previous?.let { { step = it } },
                            onNext = { next?.let { step = it } }
                        )
                    }
                }
            }
        }
    }
}

/** What fills the page: a step of the setup, or what Koda Cloud opened from it. */
private data class Shown(val step: Step, val sheet: CloudSheet?) : Comparable<Shown> {
    override fun compareTo(other: Shown) = compareValuesBy(this, other, { it.step }, { it.sheet != null })
}

@Composable
internal fun InColoursOf(tone: Tone, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    MaterialTheme(remember(scheme, tone) { scheme.standingOn(tone) }, MaterialTheme.motionScheme, MaterialTheme.shapes, MaterialTheme.typography) {
        CompositionLocalProvider(LocalContentColor provides tone.onPage, content = content)
    }
}

/** Asks for [access]. Refused for good, Android ignores the question, so the way there is Koda's page in the phone's settings. */
@Composable
private fun rememberAsk(access: PermissionState): () -> Unit {
    val context = LocalContext.current
    var asked by rememberSaveable(access.permission) { mutableStateOf(false) }
    return {
        if (asked && !access.shouldShowRationale) context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        ) else access.launchPermissionRequest()
        asked = true
    }
}

/** The window the setup has. A tablet, or a phone on its side, puts the picture beside the choices. */
internal class Room(val width: Dp, val height: Dp) {
    val beside = width >= 700.dp
    val short = height < 640.dp
}

@Composable
internal fun TopBar(
    at: Int, count: Int, showing: Boolean, onSkip: () -> Unit, onClose: (() -> Unit)?, skip: String = stringResource(R.string.ob_skip)
) {
    val tone = LocalTone.current
    val motion = MaterialTheme.motionScheme
    val step = stringResource(R.string.ob_step, at.coerceAtMost(count), count)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 28.dp, end = 12.dp)
    ) {
        if (!showing) return@Row
        Row(Modifier.weight(1f).semantics { contentDescription = step }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) { index ->
                val here = index == at - 1
                val width by animateDpAsState(if (here) 32.dp else 10.dp, motion.fastSpatialSpec(), label = "dot")
                val color by animateColorAsState(
                    if (here) tone.main else tone.onPage.copy(alpha = if (index < at) 0.6f else 0.22f),
                    motion.fastEffectsSpec(), label = "dotColor"
                )
                // The spring dips under its target, and a size may not go below zero.
                Box(Modifier.size(width = width.coerceAtLeast(6.dp), height = 10.dp).background(color, CircleShape))
            }
        }
        if (onClose != null) IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, stringResource(R.string.cloud_close), tint = tone.onPage)
        } else TextButton(onClick = onSkip, colors = ButtonDefaults.textButtonColors(contentColor = tone.onPage)) {
            Text(skip, style = MaterialTheme.typography.titleSmallEmphasized)
        }
    }
}

/** Google's own welcome arrangement: one very large button, a narrow tall one beside it, squeezing each other when pressed. */
@Composable
internal fun BottomButtons(
    big: Boolean, short: Boolean, label: String, quiet: Boolean, onBack: (() -> Unit)?, onNext: () -> Unit, enabled: Boolean = true
) {
    val tone = LocalTone.current
    val haptics = rememberKodaHaptics()
    val motion = MaterialTheme.motionScheme
    val height by animateDpAsState(
        if (big) ButtonDefaults.LargeContainerHeight else if (short) ButtonDefaults.MediumContainerHeight else 76.dp,
        motion.defaultSpatialSpec(), label = "buttonHeight"
    )
    val fill by animateColorAsState(if (quiet) cardColor else tone.main, motion.fastEffectsSpec(), label = "button")
    val ink by animateColorAsState(
        if (quiet) MaterialTheme.colorScheme.onSurface else tone.onMain, motion.fastEffectsSpec(), label = "buttonInk"
    )
    val backTouch = remember { MutableInteractionSource() }
    val nextTouch = remember { MutableInteractionSource() }
    val shapes = ButtonDefaults.shapesFor(ButtonDefaults.LargeContainerHeight)
    ButtonGroup(
        overflowIndicator = {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 24.dp).padding(top = 12.dp).widthIn(max = 560.dp).fillMaxWidth()
            .height(height.coerceAtLeast(48.dp))
    ) {
        if (onBack != null) customItem(
            buttonGroupContent = {
                Button(
                    onClick = {
                        haptics.subtle()
                        onBack()
                    },
                    shapes = shapes,
                    colors = ButtonDefaults.buttonColors(containerColor = tone.popSoft, contentColor = tone.onPopSoft),
                    contentPadding = PaddingValues(0.dp),
                    interactionSource = backTouch,
                    modifier = Modifier.weight(0.27f).fillMaxHeight().animateWidth(backTouch)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back),
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            menuContent = {}
        )
        customItem(
            buttonGroupContent = {
                Button(
                    onClick = {
                        haptics.confirm()
                        onNext()
                    },
                    enabled = enabled,
                    shapes = shapes,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = fill, contentColor = ink,
                        disabledContainerColor = tone.onPage.copy(alpha = 0.12f), disabledContentColor = tone.onPage
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    interactionSource = nextTouch,
                    modifier = Modifier.weight(1f).fillMaxHeight().animateWidth(nextTouch)
                ) {
                    Text(
                        label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Black,
                        style = if (big) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.titleLargeEmphasized
                    )
                }
            },
            menuContent = {}
        )
    }
}

@Composable
private fun Title(text: String, style: TextStyle) {
    Text(
        text, style = style, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { heading() }
    )
}

/** A page of choices: what it is about large at the top, or beside them where there is the width. */
@Composable
internal fun Page(
    room: Room,
    title: String,
    line: String?,
    wide: Boolean = false,
    hero: (@Composable (size: Dp) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val head: @Composable ColumnScope.() -> Unit = {
        hero?.invoke(if (room.beside) (room.height * 0.42f).coerceIn(140.dp, 320.dp) else if (room.short) 150.dp else 212.dp)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp)
        ) {
            Title(title, if (room.short) MaterialTheme.typography.headlineLargeEmphasized else MaterialTheme.typography.displaySmallEmphasized)
            if (line != null) Line(line)
        }
    }
    // The player's row of covers runs to the edges; everything else keeps the margin.
    val body = Modifier.widthIn(max = 560.dp).fillMaxWidth().then(if (wide) Modifier else Modifier.padding(horizontal = 24.dp))
    // What scrolls goes out under the button softly instead of being cut in a line.
    val page = LocalTone.current.page
    val fade = Modifier.drawWithContent {
        drawContent()
        val top = size.height - 28.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(page.copy(alpha = 0f), page), startY = top), Offset(0f, top))
    }
    if (room.beside) Row(fade.fillMaxSize().semantics { paneTitle = title }, verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(0.44f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, content = head
        )
        Box(Modifier.weight(0.56f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(body.padding(bottom = 28.dp), content = content)
            }
        }
    } else Column(
        fade.fillMaxSize().verticalScroll(rememberScrollState()).semantics { paneTitle = title },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        head()
        Column(body.padding(bottom = 28.dp), content = content)
    }
}

/** One of the two big moments: a picture filling the page and a few very large words. */
@Composable
internal fun Moment(room: Room, title: String, line: String?, picture: @Composable (size: Dp) -> Unit) {
    val words: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            val type = MaterialTheme.typography
            Title(title, (if (room.short) type.displaySmallEmphasized else type.displayMediumEmphasized).copy(lineHeight = 1.05.em))
            if (line != null) Line(line)
        }
    }
    val pane = Modifier.fillMaxSize().semantics { paneTitle = title }
    if (room.beside) Row(pane, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { picture(520.dp) }
        Box(Modifier.weight(1f)) { words() }
    } else Column(pane) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { picture(460.dp) }
        words()
    }
}

/** They are in: their own face with everyone round it, and Koda opens by itself. */
@Composable
private fun Hey(room: Room, profile: Profile, card: KodaProfileCard, onFinish: () -> Unit) {
    val finish by rememberUpdatedState(onFinish)
    val haptics = rememberKodaHaptics()
    LaunchedEffect(Unit) {
        haptics.confirm()
        delay(1700)
        finish()
    }
    val name = profile.name.takeIf { it.isNotBlank() && it != ProfileManager.DEFAULT_LOCAL_NAME }
    val title = if (name != null) stringResource(R.string.ob_hey, name) else stringResource(R.string.ob_hey_plain)
    Moment(room, title, null) { size ->
        Cast(MaterialShapes.Sunny, size) { cast, onPoke ->
            Pokeable(cast * 0.42f, onPoke = onPoke) { modifier, life ->
                ProfileAvatar(profile = profile, card = card, modifier = modifier, life = life)
            }
        }
    }
}
